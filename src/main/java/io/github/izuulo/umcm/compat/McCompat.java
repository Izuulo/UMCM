package io.github.izuulo.umcm.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** Small differences between the supported Minecraft versions, in one place. */
public final class McCompat
{
	private McCompat() {}

	/** The open screen ({@code mc.screen} until 26.1, {@code mc.gui.screen()} from 26.2). */
	public static Screen currentScreen(Minecraft mc)
	{
		//? if >=26.2 {
		return mc.gui.screen();
		//?} else
		/*return mc.screen;*/
	}
}
