package io.github.izuulo.umcm.gui;

import fi.dy.masa.malilib.util.StringUtils;
import io.github.izuulo.umcm.Reference;
import io.github.izuulo.umcm.UmcmService;
import io.github.izuulo.umcm.core.Umcm;
import io.github.izuulo.umcm.core.UmcmPaths;
import io.github.izuulo.umcm.core.apply.Verification;
import io.github.izuulo.umcm.core.importing.ImportPlan;
import io.github.izuulo.umcm.core.report.CompatLevel;
import io.github.izuulo.umcm.core.report.CompatibilityAnalyzer;
import io.github.izuulo.umcm.core.report.EntryResult;
import io.github.izuulo.umcm.core.report.ImportReport;
import io.github.izuulo.umcm.core.report.ModCompat;
import io.github.izuulo.umcm.core.report.Outcome;
import io.github.izuulo.umcm.gui.widgets.Row;

import java.util.ArrayList;
import java.util.List;

/**
 * Per-mod compatibility: for this instance (what can be exported, and how), or for an import plan (missing
 * mods, version mismatches, live vs restart). Also lists problems from the last import.
 */
public class GuiCompatibility extends GuiRowListBase
{
	private final ImportPlan plan;
	private List<ModCompat> compat = List.of();
	private ImportReport lastReport;
	private String error;

	public GuiCompatibility()
	{
		this(null);
	}

	public GuiCompatibility(ImportPlan plan)
	{
		super(30);
		this.plan = plan;
		this.title = StringUtils.translate(plan == null ? "umcm.gui.title.compatibility" : "umcm.gui.title.compatibility_import");
		try
		{
			if (plan != null)
			{
				this.compat = CompatibilityAnalyzer.forPlan(plan);
			}
			else
			{
				Umcm umcm = UmcmService.create();
				this.compat = CompatibilityAnalyzer.forInstance(umcm.discover(), umcm.adapters());
				this.lastReport = ImportReport.latest(new UmcmPaths(umcm.instance().gameDir())).orElse(null);
			}
		}
		catch (Exception e)
		{
			Reference.LOGGER.error("Compatibility analysis failed", e);
			this.error = String.valueOf(e.getMessage());
		}
	}

	@Override
	public void initGui()
	{
		super.initGui();
		this.addBottomButton(12, "umcm.gui.button.back", true, this::back);
	}

	@Override
	protected List<Row> buildRows()
	{
		List<Row> rows = new ArrayList<>();
		if (this.error != null)
		{
			rows.add(Row.text(0, color(TXT_RED, "Analysis failed: " + this.error), "", List.of()));
			return rows;
		}
		for (CompatLevel level : CompatLevel.values())
		{
			List<ModCompat> inLevel = this.compat.stream().filter(c -> c.level() == level).toList();
			if (inLevel.isEmpty()) continue;
			rows.add(Row.header(levelColor(level) + levelTitle(level) + TXT_RST, inLevel.size() + " mod(s)"));
			for (ModCompat c : inLevel)
			{
				String right;
				if (level == CompatLevel.MISSING) right = "exported " + c.exportedVersion();
				else if (c.exportedVersion() != null && !c.exportedVersion().equals(c.installedVersion()))
					right = color(TXT_YELLOW, c.exportedVersion() + " → " + c.installedVersion());
				else right = c.installedVersion() == null ? "" : c.installedVersion();
				String counts = (c.liveEntries() > 0 ? color(TXT_GREEN, c.liveEntries() + " live") + " " : "")
					+ (c.restartEntries() > 0 ? color(TXT_GOLD, c.restartEntries() + " on restart") + " " : "")
					+ (c.excluded() > 0 ? color(TXT_RED, c.excluded() + " excluded") : "");
				rows.add(Row.text(1, c.name() + color(TXT_DARK_GRAY, " (" + c.modId() + ")") + "  " + counts, right, c.notes()));
			}
		}

		if (this.lastReport != null)
		{
			rows.add(Row.header(color(TXT_AQUA, "Last " + this.lastReport.kind + ": '" + this.lastReport.sourceName + "'"), GuiReport.statusText(this.lastReport.status)));
			int n = 0;
			for (EntryResult e : this.lastReport.entries)
			{
				for (Verification v : e.verifications)
				{
					if (v.status() == Verification.Status.VERIFIED) continue;
					rows.add(Row.text(1, GuiReport.verifColor(v.status()) + e.path + (v.key() != null ? " → " + v.key() : "") + TXT_RST,
						v.status().name().toLowerCase().replace('_', ' '), List.of(v.message())));
					n++;
				}
				if (e.outcome == Outcome.FAILED || e.outcome == Outcome.ROLLED_BACK || e.outcome == Outcome.PENDING_RESTART)
				{
					rows.add(Row.text(1, GuiReport.outcomeColor(e.outcome) + e.path + TXT_RST, e.outcome.name().toLowerCase().replace('_', ' '),
						e.message == null ? List.of() : List.of(e.message)));
					n++;
				}
			}
			if (n == 0) rows.add(Row.text(1, color(TXT_GREEN, "No failed, adjusted or pending settings."), "", List.of()));
		}
		return rows;
	}

	static String levelTitle(CompatLevel l)
	{
		return switch (l)
		{
			case FULL -> "Fully supported: applied live and verified";
			case STANDARD -> "Supported: config files, applied on restart and verified";
			case PARTIAL -> "Partially supported: some files excluded";
			case NO_CONFIG_FOUND -> "No configuration files found";
			case MISSING -> "Missing: in the export but not installed here";
		};
	}

	static String levelColor(CompatLevel l)
	{
		return switch (l)
		{
			case FULL -> TXT_GREEN;
			case STANDARD -> TXT_AQUA;
			case PARTIAL -> TXT_YELLOW;
			case NO_CONFIG_FOUND -> TXT_GRAY;
			case MISSING -> TXT_RED;
		};
	}
}
