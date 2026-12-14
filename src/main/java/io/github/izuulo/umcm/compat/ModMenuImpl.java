package io.github.izuulo.umcm.compat;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import io.github.izuulo.umcm.gui.GuiMainMenu;

public class ModMenuImpl implements ModMenuApi
{
	@Override
	public ConfigScreenFactory<?> getModConfigScreenFactory()
	{
		return parent -> {
			GuiMainMenu gui = new GuiMainMenu();
			gui.setParent(parent);
			return gui;
		};
	}
}
