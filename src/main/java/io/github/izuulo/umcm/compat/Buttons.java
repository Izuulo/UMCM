package io.github.izuulo.umcm.compat;

import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.gui.button.ButtonBase;

/** Adds a button with a click action; MaLiLib 0.31 (26.4) changed the listener interface. */
public final class Buttons
{
	private Buttons() {}

	public static <T extends ButtonBase> T add(GuiBase gui, T button, Runnable action)
	{
		//? if >=26.4 {
		return gui.addButton(button, (b, mouseButton) -> {
			action.run();
			return true;
		});
		//?} else
		/*return gui.addButton(button, (b, mouseButton) -> action.run());*/
	}
}
