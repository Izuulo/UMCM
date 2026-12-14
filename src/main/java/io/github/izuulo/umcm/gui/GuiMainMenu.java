package io.github.izuulo.umcm.gui;

import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import fi.dy.masa.malilib.render.GuiContext;
import fi.dy.masa.malilib.util.StringUtils;
import io.github.izuulo.umcm.Reference;
import io.github.izuulo.umcm.core.UmcmPaths;
import io.github.izuulo.umcm.core.apply.PendingStore;
import io.github.izuulo.umcm.core.report.ImportReport;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Entry screen in the usual MaLiLib main-menu layout: a column of menu buttons on the left and a second
 * column of shortcuts (the folders UMCM uses) on the right.
 */
public class GuiMainMenu extends GuiBase
{
	private final UmcmPaths paths = new UmcmPaths(FabricLoader.getInstance().getGameDir());
	private final List<String> status = new ArrayList<>();

	public GuiMainMenu()
	{
		this.title = StringUtils.translate("umcm.gui.title.main_menu", Reference.MOD_VERSION);
	}

	private enum Entry
	{
		EXPORT("umcm.gui.button.export", GuiExport::new),
		IMPORT("umcm.gui.button.import", GuiImportBrowser::new),
		MANAGE("umcm.gui.button.manage", GuiManage::new),
		COMPATIBILITY("umcm.gui.button.compatibility", GuiCompatibility::new),
		SETTINGS("umcm.gui.button.settings", GuiSettings::new);

		final String key;
		final Supplier<GuiBase> factory;

		Entry(String key, Supplier<GuiBase> factory)
		{
			this.key = key;
			this.factory = factory;
		}
	}

	private enum FolderEntry
	{
		EXPORTS("umcm.gui.button.open_exports_folder", UmcmPaths::exports),
		BACKUPS("umcm.gui.button.open_backups_folder", UmcmPaths::backups),
		ROOT("umcm.gui.button.open_umcm_folder", UmcmPaths::root),
		CONFIG("umcm.gui.button.open_config_folder", p -> p.gameDir().resolve("config"));

		final String key;
		final Function<UmcmPaths, Path> dir;

		FolderEntry(String key, Function<UmcmPaths, Path> dir)
		{
			this.key = key;
			this.dir = dir;
		}
	}

	@Override
	public void initGui()
	{
		super.initGui();
		int width = 0;
		for (Entry e : Entry.values()) width = Math.max(width, this.getStringWidth(StringUtils.translate(e.key)) + 30);
		int width2 = 0;
		for (FolderEntry f : FolderEntry.values()) width2 = Math.max(width2, this.getStringWidth(StringUtils.translate(f.key)) + 20);

		int x = 12, y = 44;
		for (Entry e : Entry.values())
		{
			ButtonGeneric b = new ButtonGeneric(x, y, width, 20, StringUtils.translate(e.key), StringUtils.translate(e.key + ".hover"));
			io.github.izuulo.umcm.compat.Buttons.add(this, b, () -> {
				GuiBase gui = e.factory.get();
				gui.setParent(this);
				GuiBase.openGui(gui);
			});
			y += e == Entry.IMPORT || e == Entry.COMPATIBILITY ? 32 : 22;
		}

		x += width + 20;
		y = 44;
		for (FolderEntry f : FolderEntry.values())
		{
			Path dir = f.dir.apply(this.paths);
			ButtonGeneric b = new ButtonGeneric(x, y, width2, 20, StringUtils.translate(f.key), dir.toString());
			io.github.izuulo.umcm.compat.Buttons.add(this, b, () -> {
				SystemFiles.openFolder(dir);
			});
			y += 22;
		}
		this.refreshStatus();
	}

	private void refreshStatus()
	{
		this.status.clear();
		try
		{
			new PendingStore(this.paths).read().ifPresent(p ->
				this.status.add(TXT_GOLD + "An import ('" + p.label() + "') will finish the next time you start the game." + TXT_RST));
			ImportReport.latest(this.paths).ifPresent(r -> this.status.add(TXT_GRAY + "Last " + r.kind + ": '" + r.sourceName + "' - "
				+ GuiReport.statusText(r.status) + TXT_GRAY + " (" + r.createdAt.replace('T', ' ').replaceAll("\\..*|Z", "") + " UTC)" + TXT_RST));
		}
		catch (Exception e)
		{
			this.status.add(TXT_RED + "Could not read UMCM state: " + e.getMessage() + TXT_RST);
		}
	}

	//? if >=26.4 {
	@Override
	protected void drawContents(GuiContext ctx)
	{
		this.drawText(ctx);
	}
	//?} else {
	/*@Override
	protected void drawContents(GuiContext ctx, int mouseX, int mouseY, float partialTicks)
	{
		this.drawText(ctx);
	}
	*///?}

	private void drawText(GuiContext ctx)
	{
		this.drawString(ctx, StringUtils.translate("umcm.gui.label.main_intro"), 12, 28, 0xFFB0B0B0);
		int y = this.getScreenHeight() - 12 - this.status.size() * 11;
		for (String s : this.status)
		{
			this.drawString(ctx, s, 12, y, COLOR_WHITE);
			y += 11;
		}
	}
}
