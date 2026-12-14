package io.github.izuulo.umcm.gui;

import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.util.StringUtils;
import io.github.izuulo.umcm.core.apply.Verification;
import io.github.izuulo.umcm.core.report.EntryResult;
import io.github.izuulo.umcm.core.report.ImportReport;
import io.github.izuulo.umcm.core.report.Outcome;
import io.github.izuulo.umcm.gui.widgets.Row;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** Result of an import/restore: what was applied, verified, adjusted, skipped or rolled back, and why. */
public class GuiReport extends GuiRowListBase
{
	private final ImportReport report;
	private boolean showAll;

	public GuiReport(ImportReport report)
	{
		super(30);
		this.report = report;
		this.title = StringUtils.translate("umcm.gui.title.report", report.sourceName);
	}

	@Override
	public void initGui()
	{
		super.initGui();
		int x = 12;
		x = this.addBottomButton(x, this.showAll ? "umcm.gui.button.problems_only" : "umcm.gui.button.show_all", true, () -> {
			this.showAll = !this.showAll;
			this.requestRefresh();
		});
		if ("pending_restart".equals(this.report.status))
		{
			x = this.addBottomButton(x, "umcm.gui.button.quit_game", true, () -> GuiDetails.confirm(this,
				"Quit Minecraft now?\nStart it again to finish the import.", () -> net.minecraft.client.Minecraft.getInstance().stop()),
				"Close Minecraft; start it again to finish the import");
		}
		x = this.addBottomButton(x, "umcm.gui.button.manage", true, () -> {
			GuiManage gui = new GuiManage();
			gui.setParent(new GuiMainMenu());
			GuiBase.openGui(gui);
		});
		this.addBottomButton(x, "umcm.gui.button.done", true, this::back);
	}

	public static String statusText(String status)
	{
		return switch (status == null ? "" : status)
		{
			case "completed" -> TXT_GREEN + "completed";
			case "completed_with_errors" -> TXT_YELLOW + "completed with problems";
			case "pending_restart" -> TXT_GOLD + "restart required to finish";
			case "awaiting_verification" -> TXT_GOLD + "applied, verifying";
			case "failed" -> TXT_RED + "failed (rolled back)";
			default -> TXT_GRAY + status;
		};
	}

	@Override
	protected List<Row> buildRows()
	{
		List<Row> rows = new ArrayList<>();
		ImportReport r = this.report;
		rows.add(Row.header("Status: " + statusText(r.status) + TXT_RST, r.kind));
		Map<Outcome, Integer> counts = r.counts();
		StringBuilder sb = new StringBuilder();
		counts.forEach((o, n) -> sb.append(outcomeColor(o)).append(n).append(' ').append(o.name().toLowerCase().replace('_', ' ')).append(TXT_RST).append("  "));
		rows.add(Row.text(1, sb.toString(), "", List.of()));
		if ("pending_restart".equals(r.status))
		{
			rows.add(Row.text(1, color(TXT_GOLD, "Restart Minecraft to finish: the remaining files are applied at startup, before mods load."), "", List.of()));
		}
		for (String m : r.messages) rows.add(Row.text(1, color(TXT_YELLOW, m), "", List.of()));
		if (r.liveBackupId != null || r.launchBackupId != null)
		{
			rows.add(Row.text(1, color(TXT_GRAY, "Backup: " + (r.liveBackupId != null ? r.liveBackupId : "") + (r.launchBackupId != null ? " " + r.launchBackupId : "")
				+ "  (restore it from Manage Configurations)"), "", List.of()));
		}

		rows.add(Row.header(color(TXT_AQUA, this.showAll ? "All items" : "Items needing attention"), ""));
		List<EntryResult> entries = new ArrayList<>(r.entries);
		entries.sort(Comparator.comparing((EntryResult e) -> e.outcome == null ? 99 : e.outcome.ordinal()).thenComparing(e -> e.path == null ? "" : e.path));
		int shown = 0;
		for (EntryResult e : entries)
		{
			boolean problem = e.outcome == Outcome.FAILED || e.outcome == Outcome.ROLLED_BACK || e.outcome == Outcome.UNSUPPORTED
				|| e.outcome == Outcome.PENDING_RESTART || !e.warnings.isEmpty()
				|| e.verifications.stream().anyMatch(v -> v.status() != Verification.Status.VERIFIED);
			if (!this.showAll && !problem) continue;
			shown++;
			List<String> hover = new ArrayList<>();
			if (e.message != null) hover.add(e.message);
			hover.addAll(e.warnings);
			hover.addAll(e.notes);
			rows.add(Row.text(1, e.path, outcomeColor(e.outcome) + (e.outcome == null ? "?" : e.outcome.name().toLowerCase().replace('_', ' ')) + TXT_RST, hover));
			for (String w : e.warnings) rows.add(Row.text(2, color(TXT_YELLOW, w), "", List.of()));
			if (this.showAll) for (String n : e.notes) rows.add(Row.text(2, color(TXT_GRAY, n), "", List.of()));
			for (Verification v : e.verifications)
			{
				if (!this.showAll && v.status() == Verification.Status.VERIFIED) continue;
				String what = v.key() != null ? v.key() + ": " : "";
				rows.add(Row.text(2, verifColor(v.status()) + what + v.message() + TXT_RST, v.status().name().toLowerCase().replace('_', ' '), List.of()));
			}
		}
		if (shown == 0) rows.add(Row.text(1, color(TXT_GREEN, "Nothing needs attention. Every applied setting was verified."), "", List.of()));
		return rows;
	}

	static String outcomeColor(Outcome o)
	{
		if (o == null) return TXT_GRAY;
		return switch (o)
		{
			case APPLIED -> TXT_GREEN;
			case PENDING_RESTART -> TXT_GOLD;
			case SKIPPED, UNCHANGED -> TXT_GRAY;
			case UNSUPPORTED, FAILED, ROLLED_BACK -> TXT_RED;
		};
	}

	static String verifColor(Verification.Status s)
	{
		return switch (s)
		{
			case VERIFIED -> TXT_GREEN;
			case ADJUSTED -> TXT_YELLOW;
			case NOT_RECOGNIZED, UNVERIFIED -> TXT_GRAY;
			case FAILED -> TXT_RED;
		};
	}
}
