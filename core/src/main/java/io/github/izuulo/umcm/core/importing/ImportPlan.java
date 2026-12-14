package io.github.izuulo.umcm.core.importing;

import io.github.izuulo.umcm.core.apply.ApplyMode;
import io.github.izuulo.umcm.core.format.UmcmArchive;
import io.github.izuulo.umcm.core.model.ExportEntry;
import io.github.izuulo.umcm.core.model.InstanceInfo;

import java.util.List;

/** What an import would do in this instance, computed before anything is written (the preview). */
public record ImportPlan(UmcmArchive archive, InstanceInfo instance, ImportOptions options,
						 VersionRelation minecraftVersion, List<PlannedEntry> entries, List<ModStatus> mods)
{
	public enum Action { APPLY, SKIP, UNCHANGED, UNSUPPORTED }

	public enum VersionRelation
	{
		SAME,
		/** Export is from an older Minecraft: vanilla options are upgraded with the game's DataFixer. */
		SOURCE_OLDER,
		/** Export is from a newer Minecraft: unknown settings are ignored by this version. */
		SOURCE_NEWER
	}

	public enum Presence { SAME_VERSION, DIFFERENT_VERSION, MISSING, ONLY_HERE }

	public record PlannedEntry(ExportEntry entry, Action action, ApplyMode mode, String adapterId, String reason, List<String> warnings)
	{
		public PlannedEntry
		{
			warnings = List.copyOf(warnings);
		}
	}

	public record ModStatus(String modId, String name, String exportedVersion, String installedVersion, Presence presence) {}

	public long count(Action action)
	{
		return this.entries.stream().filter(e -> e.action() == action).count();
	}

	public boolean requiresRestart()
	{
		return this.entries.stream().anyMatch(e -> e.action() == Action.APPLY && e.mode() == ApplyMode.NEXT_LAUNCH);
	}
}
