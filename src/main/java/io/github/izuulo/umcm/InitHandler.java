package io.github.izuulo.umcm;

import fi.dy.masa.malilib.config.ConfigManager;
import fi.dy.masa.malilib.event.InputEventHandler;
import fi.dy.masa.malilib.event.TickHandler;
import fi.dy.masa.malilib.interfaces.IInitializationHandler;
import fi.dy.masa.malilib.registry.Registry;
import fi.dy.masa.malilib.util.data.ModInfo;
import io.github.izuulo.umcm.config.UmcmConfigs;
import io.github.izuulo.umcm.gui.GuiMainMenu;

public class InitHandler implements IInitializationHandler
{
	@Override
	public void registerModHandlers()
	{
		ConfigManager.getInstance().registerConfigHandler(Reference.MOD_ID, new UmcmConfigs());
		Registry.CONFIG_SCREEN.registerConfigScreenFactory(new ModInfo(Reference.MOD_ID, Reference.MOD_NAME, GuiMainMenu::new));
		InputEventHandler.getKeybindManager().registerKeybindProvider(InputHandler.INSTANCE);
		TickHandler.getInstance().registerClientTickHandler(new StartupNotifier());
		UmcmConfigs.Generic.OPEN_GUI.getKeybind().setCallback((action, key) -> {
			fi.dy.masa.malilib.gui.GuiBase.openGui(new GuiMainMenu());
			return true;
		});
	}
}
