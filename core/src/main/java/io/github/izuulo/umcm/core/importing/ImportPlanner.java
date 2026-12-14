package io.github.izuulo.umcm.core.importing;

import io.github.izuulo.umcm.core.apply.ApplyMode;
import io.github.izuulo.umcm.core.discovery.AdapterRegistry;
import io.github.izuulo.umcm.core.discovery.ConfigAdapter;
import io.github.izuulo.umcm.core.format.UmcmArchive;
import io.github.izuulo.umcm.core.model.Category;
import io.github.izuulo.umcm.core.model.ExportEntry;
import io.github.izuulo.umcm.core.model.InstanceInfo;
import io.github.izuulo.umcm.core.model.Manifest;
import io.github.izuulo.umcm.core.model.ModInfo;
import io.github.izuulo.umcm.core.util.Hashing;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public final class ImportPlanner
{
	private ImportPlanner() {}

	public static ImportPlan plan(UmcmArchive archive, InstanceInfo instance, AdapterRegistry adapters, ImportOptions options)
	{
		Manifest m = archive.manifest();
		Map<String, ModInfo> installed = instance.modsById();
		Map<String, ModInfo> exported = new java.util.HashMap<>();
		if (m.mods() != null) for (ModInfo mod : m.mods()) if (mod != null && mod.id() != null) exported.put(mod.id(), mod);

		List<ImportPlan.PlannedEntry> planned = new ArrayList<>();
		for (ExportEntry e : m.entries())
		{
			planned.add(planEntry(e, archive, instance, adapters, options, installed, exported));
		}

		List<ImportPlan.ModStatus> mods = new ArrayList<>();
		Set<String> seen = new HashSet<>();
		for (ModInfo ex : exported.values())
		{
			seen.add(ex.id());
			ModInfo here = installed.get(ex.id());
			ImportPlan.Presence p = here == null ? ImportPlan.Presence.MISSING
				: (java.util.Objects.equals(here.version(), ex.version()) ? ImportPlan.Presence.SAME_VERSION : ImportPlan.Presence.DIFFERENT_VERSION);
			mods.add(new ImportPlan.ModStatus(ex.id(), ex.name(), ex.version(), here == null ? null : here.version(), p));
		}
		for (ModInfo here : instance.mods())
		{
			if (seen.add(here.id())) mods.add(new ImportPlan.ModStatus(here.id(), here.name(), null, here.version(), ImportPlan.Presence.ONLY_HERE));
		}
		mods.sort(java.util.Comparator.comparing(ImportPlan.ModStatus::modId));

		int src = m.source().dataVersion();
		ImportPlan.VersionRelation rel = src == instance.dataVersion() ? ImportPlan.VersionRelation.SAME
			: (src < instance.dataVersion() ? ImportPlan.VersionRelation.SOURCE_OLDER : ImportPlan.VersionRelation.SOURCE_NEWER);
		return new ImportPlan(archive, instance, options, rel, List.copyOf(planned), List.copyOf(mods));
	}

	private static ImportPlan.PlannedEntry planEntry(ExportEntry e, UmcmArchive archive, InstanceInfo instance, AdapterRegistry adapters,
													 ImportOptions options, Map<String, ModInfo> installed, Map<String, ModInfo> exported)
	{
		List<String> warnings = new ArrayList<>();
		Optional<ConfigAdapter> adapter = adapters.forImport(e, instance);
		if (adapter.isEmpty())
		{
			return new ImportPlan.PlannedEntry(e, ImportPlan.Action.UNSUPPORTED, null, null,
				"Entry type '" + e.type() + "' is not supported by this version of UMCM", warnings);
		}
		ConfigAdapter a = adapter.get();
		if (options.excludedEntryIds().contains(e.id()))
		{
			return skip(e, a, "Deselected", warnings);
		}
		Category cat = e.category() != null ? e.category() : Category.MOD_CONFIG;
		if (!options.categories().contains(cat))
		{
			return skip(e, a, "Category not selected: " + cat.description(), warnings);
		}
		boolean modOwned = e.owner() != null && !"minecraft".equals(e.owner());
		if (modOwned)
		{
			ModInfo here = installed.get(e.owner());
			ModInfo there = exported.get(e.owner());
			if (here == null)
			{
				if (!options.includeFilesOfMissingMods())
				{
					return skip(e, a, "Mod '" + e.owner() + "' is not installed", warnings);
				}
				warnings.add("Mod '" + e.owner() + "' is not installed; file written anyway");
			}
			else if (there != null && !java.util.Objects.equals(here.version(), there.version()))
			{
				warnings.add("Exported from " + e.owner() + " " + there.version() + ", installed " + here.version()
					+ "; the mod may migrate or reject some values");
			}
		}
		if (ExportEntry.TYPE_FILE.equals(e.type()))
		{
			Path target = instance.gameDir().resolve(e.path());
			try
			{
				if (Files.isRegularFile(target) && e.sha256().equalsIgnoreCase(Hashing.sha256(Files.readAllBytes(target))))
				{
					return new ImportPlan.PlannedEntry(e, ImportPlan.Action.UNCHANGED, null, a.id(), "Already identical", warnings);
				}
			}
			catch (IOException ex)
			{
				warnings.add("Could not read current file: " + ex.getMessage());
			}
		}
		ApplyMode mode = a.applyMode(e, instance);
		return new ImportPlan.PlannedEntry(e, ImportPlan.Action.APPLY, mode, a.id(),
			mode == ApplyMode.LIVE ? "Applied immediately" : "Applied on next launch (restart required)", warnings);
	}

	private static ImportPlan.PlannedEntry skip(ExportEntry e, ConfigAdapter a, String reason, List<String> warnings)
	{
		return new ImportPlan.PlannedEntry(e, ImportPlan.Action.SKIP, null, a.id(), reason, warnings);
	}
}
