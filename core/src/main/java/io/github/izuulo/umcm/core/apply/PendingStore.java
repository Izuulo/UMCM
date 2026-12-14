package io.github.izuulo.umcm.core.apply;

import io.github.izuulo.umcm.core.UmcmPaths;
import io.github.izuulo.umcm.core.util.AtomicFiles;
import io.github.izuulo.umcm.core.util.Hashing;
import io.github.izuulo.umcm.core.util.Json;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Writes that must wait for the next launch (before mods read their configs). Only one pending set exists
 * at a time; staging a new one replaces the old (the user is asked first in the UI).
 */
public final class PendingStore
{
	private final UmcmPaths paths;

	public PendingStore(UmcmPaths paths)
	{
		this.paths = paths;
	}

	public record Pending(String reportId, String label, List<Item> items) {}

	/** {@code file} is the staged copy inside pending/, or null for a delete. */
	public record Item(String path, String file, String sha256, String adapterId, String entryId) {}

	public void stage(String reportId, String label, List<WriteOp> ops) throws IOException
	{
		this.clear();
		Path dir = this.paths.pending();
		Files.createDirectories(dir);
		List<Item> items = new ArrayList<>();
		int i = 0;
		for (WriteOp op : ops)
		{
			String file = null, sha = null;
			if (!op.isDelete())
			{
				file = "data/" + (i++);
				AtomicFiles.write(dir.resolve(file), op.content());
				sha = Hashing.sha256(op.content());
			}
			items.add(new Item(op.path(), file, sha, op.adapterId(), op.entryId()));
		}
		// pending.json is written last: a half-staged directory without it is ignored and cleaned.
		AtomicFiles.writeString(dir.resolve("pending.json"), Json.GSON.toJson(new Pending(reportId, label, items)));
	}

	public Optional<Pending> read() throws IOException
	{
		Path p = this.paths.pending().resolve("pending.json");
		if (!Files.isRegularFile(p)) return Optional.empty();
		try
		{
			return Optional.ofNullable(Json.GSON.fromJson(Files.readString(p, StandardCharsets.UTF_8), Pending.class));
		}
		catch (RuntimeException e)
		{
			throw new IOException("Corrupted pending import " + p, e);
		}
	}

	/** Loads the staged bytes back as write operations, checking each against its recorded hash. */
	public List<WriteOp> ops(Pending pending) throws IOException
	{
		List<WriteOp> ops = new ArrayList<>();
		for (Item item : pending.items())
		{
			byte[] content = null;
			if (item.file() != null)
			{
				content = Files.readAllBytes(this.paths.pending().resolve(item.file()));
				if (!Hashing.sha256(content).equals(item.sha256())) throw new IOException("Staged copy of " + item.path() + " is corrupted");
			}
			ops.add(new WriteOp(item.path(), content, item.adapterId(), item.entryId(), ApplyMode.NEXT_LAUNCH));
		}
		return ops;
	}

	public void clear() throws IOException
	{
		BackupManager.deleteRecursively(this.paths.pending());
	}
}
