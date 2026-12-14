package io.github.izuulo.umcm.core.report;

import io.github.izuulo.umcm.core.UmcmPaths;
import io.github.izuulo.umcm.core.util.AtomicFiles;
import io.github.izuulo.umcm.core.util.Json;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Persistent record of one import (or restore). Saved to {@code umcm/reports/<id>.json} and updated when
 * staged parts are applied on the next launch, so the user always sees the final, verified outcome.
 */
public class ImportReport
{
	public String id;
	public String kind = "import";
	public String createdAt;
	public String sourceName;
	public String sourceMinecraftVersion;
	public String liveBackupId;
	public String launchBackupId;
	/** "in_progress", "pending_restart", "completed", "failed". */
	public String status;
	public List<String> messages = new ArrayList<>();
	public List<EntryResult> entries = new ArrayList<>();

	public Map<Outcome, Integer> counts()
	{
		Map<Outcome, Integer> m = new EnumMap<>(Outcome.class);
		for (EntryResult e : this.entries) m.merge(e.outcome, 1, Integer::sum);
		return m;
	}

	public Optional<EntryResult> entry(String entryId)
	{
		return this.entries.stream().filter(e -> e.entryId.equals(entryId)).findFirst();
	}

	public void save(UmcmPaths paths) throws IOException
	{
		AtomicFiles.writeString(paths.reports().resolve(this.id + ".json"), Json.GSON.toJson(this));
		AtomicFiles.writeString(paths.reports().resolve("latest.txt"), this.id);
	}

	public static Optional<ImportReport> load(UmcmPaths paths, String id) throws IOException
	{
		Path p = paths.reports().resolve(id + ".json");
		if (!Files.isRegularFile(p)) return Optional.empty();
		return Optional.ofNullable(Json.GSON.fromJson(Files.readString(p, StandardCharsets.UTF_8), ImportReport.class));
	}

	public static Optional<ImportReport> latest(UmcmPaths paths) throws IOException
	{
		Path p = paths.reports().resolve("latest.txt");
		if (!Files.isRegularFile(p)) return Optional.empty();
		return load(paths, Files.readString(p, StandardCharsets.UTF_8).trim());
	}
}
