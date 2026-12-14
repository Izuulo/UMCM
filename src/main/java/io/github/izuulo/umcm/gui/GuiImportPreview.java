package io.github.izuulo.umcm.gui;

import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.gui.GuiConfirmAction;
import fi.dy.masa.malilib.gui.Message;
import fi.dy.masa.malilib.interfaces.IConfirmationListener;
import fi.dy.masa.malilib.util.StringUtils;
import io.github.izuulo.umcm.Reference;
import io.github.izuulo.umcm.UmcmService;
import io.github.izuulo.umcm.config.UmcmConfigs;
import io.github.izuulo.umcm.core.Umcm;
import io.github.izuulo.umcm.core.apply.ApplyMode;
import io.github.izuulo.umcm.core.apply.PendingStore;
import io.github.izuulo.umcm.core.format.UmcmArchive;
import io.github.izuulo.umcm.core.format.UmcmFormatException;
import io.github.izuulo.umcm.core.importing.ImportOptions;
import io.github.izuulo.umcm.core.importing.ImportPlan;
import io.github.izuulo.umcm.core.model.Category;
import io.github.izuulo.umcm.core.model.ExportEntry;
import io.github.izuulo.umcm.core.model.Manifest;
import io.github.izuulo.umcm.core.report.ImportReport;
import io.github.izuulo.umcm.core.vanilla.OptionGroup;
import io.github.izuulo.umcm.gui.widgets.Row;
import net.minecraft.client.gui.screens.Screen;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Preview of an import: source info, version relation, what will be applied live vs. after a restart, what
 * is skipped and why, with category / vanilla-group / per-file selection. Nothing is written until the user
 * confirms.
 */
public class GuiImportPreview extends GuiRowListBase
{
	private final Umcm umcm;
	private final UmcmArchive archive;
	private final Path file;
	private final Set<Category> categories = EnumSet.noneOf(Category.class);
	private final Set<OptionGroup> groups = EnumSet.allOf(OptionGroup.class);
	private final Set<String> excluded = new HashSet<>();
	private boolean machineSpecific;
	private boolean missingModFiles;
	private ImportPlan plan;

	private GuiImportPreview(Umcm umcm, UmcmArchive archive, Path file)
	{
		super(30);
		this.umcm = umcm;
		this.archive = archive;
		this.file = file;
		this.title = StringUtils.translate("umcm.gui.title.import_preview", file.getFileName().toString());
		for (Category c : Category.values()) if (c.defaultIncluded()) this.categories.add(c);
		this.machineSpecific = UmcmConfigs.Generic.IMPORT_MACHINE_SPECIFIC.getBooleanValue();
		this.replan();
	}

	/** Reads and validates the file; reports problems on the parent screen and returns null if unusable. */
	public static GuiImportPreview open(Path file, GuiBase parent)
	{
		try
		{
			Umcm umcm = UmcmService.create();
			UmcmArchive archive = umcm.read(file);
			GuiImportPreview gui = new GuiImportPreview(umcm, archive, file);
			gui.setParent(parent);
			return gui;
		}
		catch (UmcmFormatException e)
		{
			parent.addGuiMessage(Message.MessageType.ERROR, 15000, "Cannot import " + file.getFileName() + ": " + String.join("; ", e.problems().stream().limit(4).toList()));
		}
		catch (Exception e)
		{
			Reference.LOGGER.error("Reading {} failed", file, e);
			parent.addGuiMessage(Message.MessageType.ERROR, 15000, "Cannot read " + file.getFileName() + ": " + e.getMessage());
		}
		return null;
	}

	private ImportOptions options()
	{
		return new ImportOptions(this.categories, this.groups, this.machineSpecific, this.missingModFiles, this.excluded);
	}

	private void replan()
	{
		this.plan = this.umcm.plan(this.archive, this.options());
		this.markDirty();
	}

	@Override
	public void initGui()
	{
		super.initGui();
		long apply = this.plan.count(ImportPlan.Action.APPLY);
		int x = 12;
		x = this.addBottomButton(x, "umcm.gui.button.do_import", apply > 0, this::confirm,
			apply > 0 ? "Apply " + apply + " item(s). A backup is taken first." : "Nothing selected to apply");
		x = this.addBottomButton(x, "umcm.gui.button.compatibility", true, () -> {
			GuiCompatibility gui = new GuiCompatibility(this.plan);
			gui.setParent(this);
			GuiBase.openGui(gui);
		});
		this.addBottomButton(x, "umcm.gui.button.back", true, this::back);
	}

	@Override
	protected void back()
	{
		GuiBase.openGui(this.getParent() != null ? this.getParent() : new GuiImportBrowser());
	}

	@Override
	protected List<Row> buildRows()
	{
		this.plan = this.umcm.plan(this.archive, this.options());
		List<Row> rows = new ArrayList<>();
		Manifest m = this.archive.manifest();
		rows.add(Row.header(color(TXT_AQUA, "'" + m.name() + "'"), "created " + m.createdAt().replace('T', ' ').replace("Z", " UTC")));
		String rel = switch (this.plan.minecraftVersion())
		{
			case SAME -> color(TXT_GREEN, "same Minecraft version");
			case SOURCE_OLDER -> color(TXT_YELLOW, "older Minecraft: vanilla settings will be upgraded");
			case SOURCE_NEWER -> color(TXT_GOLD, "NEWER Minecraft: settings unknown to this version are ignored");
		};
		rows.add(Row.text(1, "From Minecraft " + m.source().minecraftVersion() + " (" + m.source().loader().id() + " " + m.source().loader().version() + ")", rel, List.of()));
		long missing = this.plan.mods().stream().filter(s -> s.presence() == ImportPlan.Presence.MISSING).count();
		long diff = this.plan.mods().stream().filter(s -> s.presence() == ImportPlan.Presence.DIFFERENT_VERSION).count();
		rows.add(Row.text(1, (m.mods() == null ? 0 : m.mods().size()) + " mods in export: " + color(missing > 0 ? TXT_GOLD : TXT_GREEN, missing + " missing here")
			+ ", " + color(diff > 0 ? TXT_YELLOW : TXT_GREEN, diff + " with a different version"), "see Compatibility", List.of()));
		for (String w : this.archive.warnings()) rows.add(Row.text(1, color(TXT_YELLOW, w), "", List.of()));

		long live = this.plan.entries().stream().filter(p -> p.action() == ImportPlan.Action.APPLY && p.mode() == ApplyMode.LIVE).count();
		long restart = this.plan.entries().stream().filter(p -> p.action() == ImportPlan.Action.APPLY && p.mode() == ApplyMode.NEXT_LAUNCH).count();
		rows.add(Row.header(color(TXT_AQUA, "Summary"), ""));
		rows.add(Row.text(1, color(TXT_GREEN, live + " applied immediately") + ", " + color(TXT_GOLD, restart + " applied on next launch (restart required)")
			+ ", " + color(TXT_GRAY, this.plan.count(ImportPlan.Action.UNCHANGED) + " already identical, " + this.plan.count(ImportPlan.Action.SKIP) + " skipped")
			+ (this.plan.count(ImportPlan.Action.UNSUPPORTED) > 0 ? ", " + color(TXT_RED, this.plan.count(ImportPlan.Action.UNSUPPORTED) + " unsupported") : ""), "", List.of(
			"Immediately: vanilla settings and MaLiLib mods (Litematica, Tweakeroo, …) are reloaded in the running game.",
			"Next launch: other mods only read their config at startup and may overwrite files written while running,",
			"so those files are applied by UMCM at the very start of the next launch, before mods load.")));

		rows.add(Row.header(color(TXT_AQUA, "Options"), ""));
		rows.add(Row.toggle(1, "Also import hardware-specific vanilla settings", "fullscreen, resolution, sound device, graphics backend", this.machineSpecific,
			v -> this.machineSpecific = v, List.of("Off: this machine keeps its own display/audio-device settings.")));
		rows.add(Row.toggle(1, "Write config files of mods that are not installed", "", this.missingModFiles,
			v -> this.missingModFiles = v, List.of("Useful if you will install those mods later.")));

		for (Category c : Category.values())
		{
			List<ImportPlan.PlannedEntry> inCat = this.plan.entries().stream().filter(p -> (p.entry().category() == null ? Category.MOD_CONFIG : p.entry().category()) == c).toList();
			if (inCat.isEmpty()) continue;
			boolean on = this.categories.contains(c);
			rows.add(Row.toggle(0, color(TXT_GOLD, c.description()), inCat.size() + " item(s)" + (c.defaultIncluded() ? "" : "  (optional)"), on, v -> {
				if (v) this.categories.add(c);
				else this.categories.remove(c);
			}, List.of()));
			if (!on) continue;
			if (c == Category.VANILLA_OPTIONS)
			{
				for (OptionGroup g : OptionGroup.values())
				{
					rows.add(Row.toggle(1, g.description(), "", this.groups.contains(g), v -> {
						if (v) this.groups.add(g);
						else this.groups.remove(g);
					}, List.of()));
				}
				continue;
			}
			for (ImportPlan.PlannedEntry p : inCat)
			{
				ExportEntry e = p.entry();
				List<String> hover = new ArrayList<>(List.of("Owner: " + (e.owner() == null ? "(unattributed)" : e.owner()), "Adapter: " + p.adapterId(), p.reason()));
				hover.addAll(p.warnings());
				if (p.action() == ImportPlan.Action.SKIP && this.excluded.contains(e.id()) || p.action() == ImportPlan.Action.APPLY)
				{
					rows.add(Row.toggle(1, e.path(), statusText(p), !this.excluded.contains(e.id()), v -> {
						if (v) this.excluded.remove(e.id());
						else this.excluded.add(e.id());
					}, hover));
				}
				else
				{
					rows.add(Row.text(1, color(TXT_GRAY, e.path()), statusText(p), hover));
				}
			}
		}
		return rows;
	}

	private static String statusText(ImportPlan.PlannedEntry p)
	{
		String warn = p.warnings().isEmpty() ? "" : color(TXT_YELLOW, " ⚠");
		return switch (p.action())
		{
			case APPLY -> (p.mode() == ApplyMode.LIVE ? color(TXT_GREEN, "apply now") : color(TXT_GOLD, "apply on restart")) + warn;
			case UNCHANGED -> color(TXT_GRAY, "identical");
			case SKIP -> color(TXT_GRAY, "skip: " + p.reason());
			case UNSUPPORTED -> color(TXT_RED, "unsupported");
		};
	}

	private void confirm()
	{
		List<String> lines = new ArrayList<>();
		long apply = this.plan.count(ImportPlan.Action.APPLY);
		lines.add("Apply " + apply + " item(s) from '" + this.archive.manifest().name() + "'?");
		lines.add("Existing settings will be OVERWRITTEN. A backup is taken first and can be restored from Manage Configurations.");
		if (this.plan.requiresRestart()) lines.add("Some items need a restart: they are applied at the start of the next launch.");
		try
		{
			if (new PendingStore(this.umcm.paths()).read().isPresent()) lines.add("This replaces the import that is already waiting for a restart.");
		}
		catch (Exception ignored)
		{
		}
		IConfirmationListener listener = new IConfirmationListener()
		{
			@Override
			public boolean onActionConfirmed()
			{
				GuiImportPreview.this.execute();
				return true;
			}

			@Override
			public boolean onActionCancelled()
			{
				return true;
			}
		};
		GuiBase.openGui(new GuiConfirmAction(340, "umcm.gui.title.confirm_import", listener, this, String.join("\n", lines)));
	}

	private void execute()
	{
		try
		{
			ImportReport report = this.umcm.execute(this.plan, UmcmConfigs.Generic.BACKUP_RETENTION.getIntegerValue());
			GuiReport gui = new GuiReport(report);
			gui.setParent(new GuiMainMenu());
			GuiBase.openGui(gui);
		}
		catch (Exception e)
		{
			Reference.LOGGER.error("Import failed", e);
			Screen s = this;
			GuiBase.openGui(s);
			this.addGuiMessage(Message.MessageType.ERROR, 20000, "Import failed: " + e.getMessage());
		}
	}
}
