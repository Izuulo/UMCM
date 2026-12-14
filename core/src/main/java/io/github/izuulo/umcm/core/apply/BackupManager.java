package io.github.izuulo.umcm.core.apply;

import io.github.izuulo.umcm.core.UmcmPaths;
import io.github.izuulo.umcm.core.util.AtomicFiles;
import io.github.izuulo.umcm.core.util.Hashing;
import io.github.izuulo.umcm.core.util.Json;
import io.github.izuulo.umcm.core.util.SafePaths;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

/** Snapshots of files before they are changed, and the ability to put them back. */
public final class BackupManager
{
	private static final DateTimeFormatter ID_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS").withZone(ZoneOffset.UTC);
	private static final AtomicInteger COUNTER = new AtomicInteger();

	private final UmcmPaths paths;

	public BackupManager(UmcmPaths paths)
	{
		this.paths = paths;
	}

	/** Copies the current state of every target. Throws (leaving no partial backup) if any copy fails. */
	public BackupInfo create(List<WriteOp> ops, String label) throws IOException
	{
		Instant now = Instant.now();
		String id = ID_FORMAT.format(now) + "-" + COUNTER.incrementAndGet();
		Path dir = this.paths.backups().resolve(id);
		Files.createDirectories(dir);
		try
		{
			List<BackupInfo.Target> targets = new ArrayList<>();
			for (WriteOp op : ops)
			{
				Path target = SafePaths.resolveForWrite(this.paths.gameDir(), op.path());
				if (Files.isRegularFile(target))
				{
					byte[] data = Files.readAllBytes(target);
					Path copy = dir.resolve("files").resolve(op.path());
					Files.createDirectories(copy.getParent());
					Files.write(copy, data);
					targets.add(new BackupInfo.Target(op.path(), true, Hashing.sha256(data), op.adapterId()));
				}
				else if (Files.exists(target))
				{
					throw new IOException("Target exists but is not a regular file: " + op.path());
				}
				else
				{
					targets.add(new BackupInfo.Target(op.path(), false, null, op.adapterId()));
				}
			}
			BackupInfo info = new BackupInfo(id, now.toString(), label, targets);
			AtomicFiles.writeString(dir.resolve("backup.json"), Json.GSON.toJson(info));
			return info;
		}
		catch (IOException | RuntimeException e)
		{
			deleteRecursively(dir);
			throw e;
		}
	}

	public Optional<BackupInfo> get(String id) throws IOException
	{
		Path json = this.paths.backups().resolve(id).resolve("backup.json");
		if (!Files.isRegularFile(json)) return Optional.empty();
		return Optional.of(Json.GSON.fromJson(Files.readString(json, StandardCharsets.UTF_8), BackupInfo.class));
	}

	/** Newest first. Unreadable backups are skipped. */
	public List<BackupInfo> list() throws IOException
	{
		List<BackupInfo> out = new ArrayList<>();
		if (!Files.isDirectory(this.paths.backups())) return out;
		try (DirectoryStream<Path> ds = Files.newDirectoryStream(this.paths.backups()))
		{
			for (Path d : ds)
			{
				try
				{
					this.get(d.getFileName().toString()).ifPresent(out::add);
				}
				catch (IOException | RuntimeException ignored)
				{
				}
			}
		}
		out.sort(Comparator.comparing(BackupInfo::createdAt).reversed());
		return out;
	}

	/** The write operations that put every target of a backup back to its saved state. */
	public List<WriteOp> restoreOps(BackupInfo info, java.util.function.Function<BackupInfo.Target, ApplyMode> modes) throws IOException
	{
		List<WriteOp> ops = new ArrayList<>();
		Path dir = this.paths.backups().resolve(info.id());
		for (BackupInfo.Target t : info.targets())
		{
			byte[] content = null;
			if (t.existed())
			{
				Path copy = dir.resolve("files").resolve(t.path());
				content = Files.readAllBytes(copy);
				if (t.sha256() != null && !t.sha256().equals(Hashing.sha256(content)))
				{
					throw new IOException("Backup copy of " + t.path() + " is corrupted (checksum mismatch)");
				}
			}
			ops.add(new WriteOp(t.path(), content, t.adapterId(), "restore:" + t.path(), modes.apply(t)));
		}
		return ops;
	}

	/** Restores files directly (used for transaction rollback and crash recovery). */
	public void restoreFiles(BackupInfo info) throws IOException
	{
		IOException first = null;
		for (WriteOp op : this.restoreOps(info, t -> ApplyMode.NEXT_LAUNCH))
		{
			try
			{
				Path target = SafePaths.resolveForWrite(this.paths.gameDir(), op.path());
				if (op.isDelete())
				{
					// exists() is false for paths whose parent is a file (ENOTDIR): nothing to delete then.
					if (Files.exists(target, java.nio.file.LinkOption.NOFOLLOW_LINKS)) Files.delete(target);
				}
				else
				{
					AtomicFiles.write(target, op.content());
				}
			}
			catch (IOException e)
			{
				if (first == null) first = e;
				else first.addSuppressed(e);
			}
		}
		if (first != null) throw first;
	}

	public void delete(String id) throws IOException
	{
		deleteRecursively(this.paths.backups().resolve(id));
	}

	/** Keeps the newest {@code keep} backups. */
	public void prune(int keep) throws IOException
	{
		List<BackupInfo> all = this.list();
		for (int i = Math.max(keep, 0); i < all.size(); i++) this.delete(all.get(i).id());
	}

	public static void deleteRecursively(Path dir) throws IOException
	{
		if (!Files.exists(dir)) return;
		try (Stream<Path> s = Files.walk(dir))
		{
			Iterator<Path> it = s.sorted(Comparator.reverseOrder()).iterator();
			while (it.hasNext()) Files.deleteIfExists(it.next());
		}
	}
}
