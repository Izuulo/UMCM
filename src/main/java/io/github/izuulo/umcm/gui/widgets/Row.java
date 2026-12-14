package io.github.izuulo.umcm.gui.widgets;

import java.util.List;
import java.util.function.Consumer;

/**
 * One line in a UMCM list screen: a header, plain text, a checkbox toggle, or a clickable action.
 * Text may contain MaLiLib/vanilla formatting codes ({@code GuiBase.TXT_*}).
 */
public final class Row
{
	public final String text;
	public final String right;
	public final int indent;
	public final boolean header;
	public final List<String> hover;
	public final Consumer<Boolean> onToggle;
	public final Runnable onClick;
	public Boolean checked;
	/** Identity for keeping selection across refreshes (e.g. a file path or backup id). */
	public final Object key;

	private Row(String text, String right, int indent, boolean header, List<String> hover, Boolean checked,
				Consumer<Boolean> onToggle, Runnable onClick, Object key)
	{
		this.text = text;
		this.right = right == null ? "" : right;
		this.indent = indent;
		this.header = header;
		this.hover = hover == null ? List.of() : hover;
		this.checked = checked;
		this.onToggle = onToggle;
		this.onClick = onClick;
		this.key = key;
	}

	public static Row header(String text)
	{
		return new Row(text, null, 0, true, null, null, null, null, null);
	}

	public static Row header(String text, String right)
	{
		return new Row(text, right, 0, true, null, null, null, null, null);
	}

	public static Row text(int indent, String text, String right, List<String> hover)
	{
		return new Row(text, right, indent, false, hover, null, null, null, null);
	}

	public static Row toggle(int indent, String text, String right, boolean checked, Consumer<Boolean> onToggle, List<String> hover)
	{
		return new Row(text, right, indent, false, hover, checked, onToggle, null, null);
	}

	public static Row action(int indent, String text, String right, Object key, Runnable onClick, List<String> hover)
	{
		return new Row(text, right, indent, false, hover, null, null, onClick, key);
	}

	public static Row selectable(int indent, String text, String right, Object key, List<String> hover)
	{
		return new Row(text, right, indent, false, hover, null, null, null, key);
	}

	public boolean isToggle()
	{
		return this.checked != null && this.onToggle != null;
	}
}
