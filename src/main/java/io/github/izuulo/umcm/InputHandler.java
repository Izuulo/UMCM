package io.github.izuulo.umcm;

import fi.dy.masa.malilib.hotkeys.IHotkey;
import fi.dy.masa.malilib.hotkeys.IKeybindManager;
import fi.dy.masa.malilib.hotkeys.IKeybindProvider;
import io.github.izuulo.umcm.config.UmcmConfigs;

public final class InputHandler implements IKeybindProvider
{
	public static final InputHandler INSTANCE = new InputHandler();

	private InputHandler() {}

	@Override
	public void addKeysToMap(IKeybindManager manager)
	{
		for (IHotkey hotkey : UmcmConfigs.Generic.HOTKEYS) manager.addKeybindToMap(hotkey.getKeybind());
	}

	@Override
	public void addHotkeys(IKeybindManager manager)
	{
		manager.addHotkeysForCategory(Reference.MOD_NAME, "umcm.hotkeys.category.generic", UmcmConfigs.Generic.HOTKEYS);
	}
}
