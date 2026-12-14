package io.github.izuulo.umcm.core.report;

import io.github.izuulo.umcm.core.apply.ApplyMode;
import io.github.izuulo.umcm.core.discovery.AdapterRegistry;
import io.github.izuulo.umcm.core.discovery.DiscoveryResult;
import io.github.izuulo.umcm.core.importing.ImportPlan;
import io.github.izuulo.umcm.core.model.Category;
import io.github.izuulo.umcm.core.model.Exclusion;
import io.github.izuulo.umcm.core.model.ExportEntry;
import io.github.izuulo.umcm.core.model.InstanceInfo;
import io.github.izuulo.umcm.core.model.ModInfo;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** Per-mod compatibility, either for this instance (export side) or for an import plan. */
public final class CompatibilityAnalyzer
{
	private CompatibilityAnalyzer() {}

	/** How well each installed mod's configuration can be exported from this instance. */
	public static List<ModCompat> forInstance(DiscoveryResult discovery, AdapterRegistry adapters)
	{
		InstanceInfo inst = discovery.instance();
		List<ModCompat> out = new ArrayList<>();
		for (ModInfo mod : inst.mods())
		{
			List<ExportEntry> mine = discovery.entries().stream().filter(e -> mod.id().equals(e.owner())).toList();
			List<Exclusion> excluded = discovery.exclusions().stream().filter(x -> mod.id().equals(x.owner())).toList();
			int live = 0, restart = 0, optional = 0;
			for (ExportEntry e : mine)
			{
				ApplyMode mode = adapters.get(e.adapter()).map(a -> a.applyMode(e, inst)).orElse(ApplyMode.NEXT_LAUNCH);
				if (mode == ApplyMode.LIVE) live++;
				else restart++;
				if (e.category() == Category.WORLD_DATA || e.category() == Category.MACHINE_SPECIFIC) optional++;
			}
			List<String> notes = new ArrayList<>();
			excluded.forEach(x -> notes.add(x.path() + ": excluded (" + x.reason().description() + ")"));
			if (optional > 0) notes.add(optional + " optional file(s) (world data / machine-specific), off by default");
			CompatLevel level = mine.isEmpty() ? (excluded.isEmpty() ? CompatLevel.NO_CONFIG_FOUND : CompatLevel.PARTIAL)
				: (!excluded.isEmpty() ? CompatLevel.PARTIAL : (live > 0 && restart == 0 ? CompatLevel.FULL : CompatLevel.STANDARD));
			out.add(new ModCompat(mod.id(), mod.name(), mod.version(), null, level, live, restart, excluded.size(), notes));
		}
		out.sort(Comparator.comparing((ModCompat c) -> c.level().ordinal()).thenComparing(ModCompat::modId));
		return out;
	}

	/** How each mod in an export maps onto this instance. */
	public static List<ModCompat> forPlan(ImportPlan plan)
	{
		List<ModCompat> out = new ArrayList<>();
		for (ImportPlan.ModStatus ms : plan.mods())
		{
			if (ms.presence() == ImportPlan.Presence.ONLY_HERE) continue;
			List<ImportPlan.PlannedEntry> mine = plan.entries().stream().filter(p -> ms.modId().equals(p.entry().owner())).toList();
			int live = (int) mine.stream().filter(p -> p.action() == ImportPlan.Action.APPLY && p.mode() == ApplyMode.LIVE).count();
			int restart = (int) mine.stream().filter(p -> p.action() == ImportPlan.Action.APPLY && p.mode() == ApplyMode.NEXT_LAUNCH).count();
			List<String> notes = new ArrayList<>();
			if (ms.presence() == ImportPlan.Presence.DIFFERENT_VERSION)
			{
				notes.add("Version mismatch: exported " + ms.exportedVersion() + ", installed " + ms.installedVersion());
			}
			mine.stream().filter(p -> p.action() != ImportPlan.Action.APPLY).forEach(p -> notes.add(p.entry().path() + ": " + p.reason()));
			CompatLevel level;
			if (ms.presence() == ImportPlan.Presence.MISSING) level = CompatLevel.MISSING;
			else if (mine.isEmpty()) level = CompatLevel.NO_CONFIG_FOUND;
			else if (live > 0 && restart == 0) level = CompatLevel.FULL;
			else level = CompatLevel.STANDARD;
			out.add(new ModCompat(ms.modId(), Objects.requireNonNullElse(ms.name(), ms.modId()), ms.installedVersion(),
				ms.exportedVersion(), level, live, restart, 0, notes));
		}
		out.sort(Comparator.comparing((ModCompat c) -> c.level().ordinal()).thenComparing(ModCompat::modId));
		return out;
	}
}
