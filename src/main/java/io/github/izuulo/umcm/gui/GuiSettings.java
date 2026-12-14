package io.github.izuulo.umcm.gui;

import fi.dy.masa.malilib.gui.GuiConfigsBase;
import io.github.izuulo.umcm.Reference;
import io.github.izuulo.umcm.config.UmcmConfigs;

import java.util.List;

/** Standard MaLiLib config screen, identical in look and behavior to Litematica/Tweakeroo settings. */
public class GuiSettings extends GuiConfigsBase
{
	public GuiSettings()
	{
		super(10, 30, Reference.MOD_ID, null, "umcm.gui.title.settings", Reference.MOD_VERSION);
	}

	@Override
	public List<ConfigOptionWrapper> getConfigs()
	{
		return ConfigOptionWrapper.createFor(UmcmConfigs.Generic.OPTIONS);
	}

	@Override
	protected int getConfigWidth()
	{
		return 120;
	}
}
