package io.github.izuulo.umcm.gui;

import fi.dy.masa.malilib.gui.GuiTextFieldGeneric;
import fi.dy.masa.malilib.gui.Message;
import fi.dy.masa.malilib.util.StringUtils;
import io.github.izuulo.umcm.Reference;
import io.github.izuulo.umcm.UmcmService;
import io.github.izuulo.umcm.config.UmcmConfigs;
import io.github.izuulo.umcm.core.Umcm;
import io.github.izuulo.umcm.core.discovery.DiscoveryResult;
import io.github.izuulo.umcm.core.export.ExportOptions;
import io.github.izuulo.umcm.core.export.ExportResult;
import io.github.izuulo.umcm.core.model.Category;
import io.github.izuulo.umcm.core.model.Exclusion;
import io.github.izuulo.umcm.core.model.ExportEntry;
import io.github.izuulo.umcm.gui.widgets.Row;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Export: name the export, choose categories (and individual files), review what was detected and what is
 * excluded (with reasons), then write one .umcm file.
 */
public class GuiExport extends GuiRowListBase
{
	private Umcm umcm;
	private DiscoveryResult discovery;
	private String error;
	private String name = "My setup " + LocalDate.now();
	private final Set<Category> categories = EnumSet.noneOf(Category.class);
	private final Set<String> excluded = new HashSet<>();
	private boolean showExcluded = true;
	/** The file written by the last successful export in this screen (for "Show in Folder"). */
	private java.nio.file.Path lastExport;

	public GuiExport()
	{
		super(LIST_Y);
		this.title = StringUtils.translate("umcm.gui.title.export");
		String saved = UmcmConfigs.Generic.EXPORT_DIRECTORY.getStringValue().trim();
		this.saveDir = saved.isEmpty() ? "" : saved;
		for (Category c : Category.values()) if (c.defaultIncluded()) this.categories.add(c);
		if (UmcmConfigs.Generic.EXPORT_SERVER_LIST.getBooleanValue()) this.categories.add(Category.SERVER_LIST);
		this.rediscover();
	}

	private static final int LIST_Y = 80;
	/** Folder typed/picked by the user; empty means the default umcm/exports. */
	private String saveDir = "";

	@Override
	protected int getListY()
	{
		return LIST_Y;
	}

	/** The folder the next export goes to. Relative paths are resolved against the game directory. */
	private java.nio.file.Path exportDir()
	{
		String s = this.saveDir.trim();
		if (s.isEmpty() || this.umcm == null) return new io.github.izuulo.umcm.core.UmcmPaths(net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir()).exports();
		if (s.startsWith("~")) s = System.getProperty("user.home") + s.substring(1);
		java.nio.file.Path p = java.nio.file.Path.of(s);
		return p.isAbsolute() ? p.normalize() : this.umcm.paths().gameDir().resolve(p).normalize();
	}

	private void setSaveDir(java.nio.file.Path dir)
	{
		this.saveDir = dir.toAbsolutePath().normalize().toString();
		this.requestRefresh();
	}

	private int smallButton(int x, int y, String key, String hover, Runnable action)
	{
		String text = StringUtils.translate(key);
		int w = this.getStringWidth(text) + 12;
		io.github.izuulo.umcm.compat.Buttons.add(this, new fi.dy.masa.malilib.gui.button.ButtonGeneric(x, y, w, 18, text, hover), () -> {
			action.run();
		});
		return x + w + 3;
	}

	private void rediscover()
	{
		try
		{
			this.umcm = UmcmService.create();
			this.discovery = this.umcm.discover();
			this.error = null;
		}
		catch (Exception e)
		{
			Reference.LOGGER.error("Discovery failed", e);
			this.error = String.valueOf(e.getMessage());
		}
		this.markDirty();
	}

	@Override
	public void initGui()
	{
		super.initGui();
		String nameLabel = StringUtils.translate("umcm.gui.label.export_name");
		String dirLabel = StringUtils.translate("umcm.gui.label.export_folder");
		int labelW = Math.max(this.getStringWidth(nameLabel), this.getStringWidth(dirLabel)) + 6;
		int x = 12 + labelW, y = 30;

		this.addLabel(12, y + 5, labelW, 12, COLOR_WHITE, nameLabel);
		GuiTextFieldGeneric field = new GuiTextFieldGeneric(x, y + 2, 220, 16, this.font);
		field.setMaxLength(80);
		field.setValue(this.name);
		this.addTextField(field, f -> {
			this.name = f.getValue();
			return true;
		});

		// Save-to row: path field + OS folder picker + quick picks
		y = 54;
		this.addLabel(12, y + 5, labelW, 12, COLOR_WHITE, dirLabel);
		int buttonsW = 0;
		for (String k : new String[] {"umcm.gui.button.browse", "umcm.gui.button.folder_exports", "umcm.gui.button.folder_downloads", "umcm.gui.button.folder_desktop"})
		{
			buttonsW += this.getStringWidth(StringUtils.translate(k)) + 15;
		}
		int fieldW = Math.max(120, this.getScreenWidth() - x - buttonsW - 16);
		GuiTextFieldGeneric dirField = new GuiTextFieldGeneric(x, y + 2, fieldW, 16, this.font);
		dirField.setMaxLength(1024);
		dirField.setValue(this.saveDir.isEmpty() ? this.exportDir().toString() : this.saveDir);
		this.addTextField(dirField, f -> {
			this.saveDir = f.getValue();
			return true;
		});
		int bx2 = x + fieldW + 6;
		bx2 = this.smallButton(bx2, y + 1, "umcm.gui.button.browse", "Choose a folder with your system's file browser",
			() -> SystemFiles.chooseFolder("Where should UMCM save the export?", this.exportDir(), this::setSaveDir,
				() -> this.addGuiMessage(Message.MessageType.WARNING, 8000, "No folder picker available on this system. Type or paste the folder path instead.")));
		bx2 = this.smallButton(bx2, y + 1, "umcm.gui.button.folder_exports", ".minecraft/umcm/exports (the default)", () -> {
			this.saveDir = "";
			this.requestRefresh();
		});
		bx2 = this.smallButton(bx2, y + 1, "umcm.gui.button.folder_downloads", SystemFiles.downloads().toString(), () -> this.setSaveDir(SystemFiles.downloads()));
		this.smallButton(bx2, y + 1, "umcm.gui.button.folder_desktop", SystemFiles.desktop().toString(), () -> this.setSaveDir(SystemFiles.desktop()));

		int bx = 12;
		bx = this.addBottomButton(bx, "umcm.gui.button.do_export", this.discovery != null, this::doExport, "Write the selected items into one .umcm file");
		if (this.lastExport != null)
		{
			java.nio.file.Path file = this.lastExport;
			bx = this.addBottomButton(bx, "umcm.gui.button.show_in_folder", true, () -> SystemFiles.revealFile(file),
				"Open the folder containing " + file.getFileName() + ", e.g. to send it to a friend");
		}
		bx = this.addBottomButton(bx, "umcm.gui.button.refresh", true, () -> {
			this.rediscover();
			this.requestRefresh();
		});
		bx = this.addBottomButton(bx, this.showExcluded ? "umcm.gui.button.hide_excluded" : "umcm.gui.button.show_excluded", true, () -> {
			this.showExcluded = !this.showExcluded;
			this.requestRefresh();
		});
		bx = this.addBottomButton(bx, "umcm.gui.button.open_export_folder", true, () -> SystemFiles.openFolder(this.exportDir()),
			"Open the folder exports are saved to");
		this.addBottomButton(bx, "umcm.gui.button.back", true, this::back);
	}

	@Override
	protected List<Row> buildRows()
	{
		List<Row> rows = new ArrayList<>();
		if (this.error != null)
		{
			rows.add(Row.text(0, color(TXT_RED, "Discovery failed: " + this.error), "", List.of()));
			return rows;
		}
		if (this.discovery == null) return rows;

		if (this.lastExport != null)
		{
			java.nio.file.Path file = this.lastExport;
			rows.add(Row.action(0, color(TXT_GREEN, "Exported: " + file.getFileName()), color(TXT_AQUA, "click to show in folder"), file,
				() -> SystemFiles.revealFile(file), List.of(file.toString(), "Copy this file to the other instance's umcm/exports folder,",
					"or anywhere on that computer (e.g. Downloads), then use Import Configuration there.")));
		}
		long selected = this.discovery.entries().stream().filter(this::isIncluded).count();
		rows.add(Row.header(color(TXT_AQUA, "Will export " + selected + " of " + this.discovery.entries().size() + " detected item(s)"),
			this.discovery.instance().mods().size() + " mods installed"));

		for (Category c : Category.values())
		{
			List<ExportEntry> inCat = this.discovery.entries().stream().filter(e -> e.category() == c).toList();
			if (inCat.isEmpty()) continue;
			boolean on = this.categories.contains(c);
			rows.add(Row.toggle(0, color(TXT_GOLD, c.description()), inCat.size() + " item(s)" + (c.defaultIncluded() ? "" : "  (optional)"), on,
				v -> {
					if (v) this.categories.add(c);
					else this.categories.remove(c);
				}, List.of("Include or exclude this whole category")));
			if (!on) continue;
			for (ExportEntry e : inCat)
			{
				boolean included = !this.excluded.contains(e.id());
				String owner = e.owner() == null ? color(TXT_GRAY, "unattributed") : e.owner();
				rows.add(Row.toggle(1, e.path(), owner + color(TXT_DARK_GRAY, "  " + attribution(e) + "  " + size(e.size())), included,
					v -> {
						if (v) this.excluded.remove(e.id());
						else this.excluded.add(e.id());
					}, List.of("Path: " + e.path(), "Owner: " + (e.owner() == null ? "(not matched to an installed mod)" : e.owner()),
						"Matched by: " + attribution(e), "Handled by adapter: " + e.adapter())));
			}
		}

		if (this.showExcluded && !this.discovery.exclusions().isEmpty())
		{
			rows.add(Row.header(color(TXT_RED, "Never exported (" + this.discovery.exclusions().size() + ")"), "for safety"));
			for (Exclusion x : this.discovery.exclusions())
			{
				rows.add(Row.text(1, color(TXT_GRAY, x.path()), color(TXT_RED, x.reason().description()),
					List.of(x.reason().description(), "Detail: " + x.detail(), "Copy it manually if you are sure it is safe to share.")));
			}
		}
		return rows;
	}

	private boolean isIncluded(ExportEntry e)
	{
		return this.categories.contains(e.category()) && !this.excluded.contains(e.id());
	}

	private void doExport()
	{
		try
		{
			java.nio.file.Path dir = this.exportDir();
			java.nio.file.Files.createDirectories(dir);
			ExportResult r = this.umcm.export(this.discovery, new ExportOptions(this.name, this.categories, this.excluded), dir);
			// Remember the folder for next time (empty = default).
			UmcmConfigs.Generic.EXPORT_DIRECTORY.setValueFromString(this.saveDir.trim().isEmpty() ? "" : dir.toString());
			new UmcmConfigs().save();
			this.lastExport = r.file();
			this.requestRefresh();
			this.addGuiMessage(Message.MessageType.SUCCESS, 10000, "Exported " + r.manifest().entries().size() + " item(s) to " + r.file());
			if (!r.failed().isEmpty())
			{
				this.addGuiMessage(Message.MessageType.WARNING, 15000, r.failed().size() + " item(s) could not be read: "
					+ r.failed().stream().map(f -> f.path() + " (" + f.error() + ")").limit(3).toList());
			}
		}
		catch (Exception e)
		{
			Reference.LOGGER.error("Export failed", e);
			this.addGuiMessage(Message.MessageType.ERROR, 15000, "Export failed: " + e.getMessage());
		}
	}

	static String attribution(ExportEntry e)
	{
		return e.attribution() == null ? "?" : e.attribution().name().toLowerCase();
	}

	static String size(long bytes)
	{
		return bytes < 1024 ? bytes + " B" : String.format("%.1f KiB", bytes / 1024.0);
	}
}
