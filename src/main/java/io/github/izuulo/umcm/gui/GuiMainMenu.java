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

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** Entry screen, laid out like Litematica's main menu: one column of equally wide menu buttons. */
public class GuiMainMenu extends GuiBase
{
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

	@Override
	public void initGui()
	{
		super.initGui();
		int width = 0;
		for (Entry e : Entry.values()) width = Math.max(width, this.getStringWidth(StringUtils.translate(e.key)) + 30);

		int x = 12, y = 30;
		for (Entry e : Entry.values())
		{
			ButtonGeneric b = new ButtonGeneric(x, y, width, 20, StringUtils.translate(e.key), StringUtils.translate(e.key + ".hover"));
			this.addButton(b, (btn, mouse) -> {
				GuiBase gui = e.factory.get();
				gui.setParent(this);
				GuiBase.openGui(gui);
				return true;
			});
			y += e == Entry.IMPORT || e == Entry.COMPATIBILITY ? 32 : 22;
		}
		this.refreshStatus();
	}

	private void refreshStatus()
	{
		this.status.clear();
		UmcmPaths paths = new UmcmPaths(FabricLoader.getInstance().getGameDir());
		try
		{
			new PendingStore(paths).read().ifPresent(p ->
				this.status.add(TXT_GOLD + "A pending import ('" + p.label() + "') will be applied when the game restarts." + TXT_RST));
			ImportReport.latest(paths).ifPresent(r -> this.status.add(TXT_GRAY + "Last " + r.kind + ": '" + r.sourceName + "' — "
				+ GuiReport.statusText(r.status) + TXT_GRAY + " (" + r.createdAt.replace('T', ' ').replaceAll("\\..*|Z", "") + " UTC)" + TXT_RST));
		}
		catch (Exception e)
		{
			this.status.add(TXT_RED + "Could not read UMCM state: " + e.getMessage() + TXT_RST);
		}
		this.status.add(TXT_DARK_GRAY + "Data folder: " + paths.root() + TXT_RST);
	}

	@Override
	protected void drawContents(GuiContext ctx)
	{
		int y = this.getScreenHeight() - 12 - this.status.size() * 11;
		for (String s : this.status)
		{
			this.drawString(ctx, s, 12, y, COLOR_WHITE);
			y += 11;
		}
	}
}
