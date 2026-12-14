package io.github.izuulo.umcm.gui.widgets;

import fi.dy.masa.malilib.gui.widgets.WidgetListEntryBase;
import fi.dy.masa.malilib.render.GuiContext;

/** Renders a {@link Row} in the striped style of MaLiLib/Litematica lists. */
public class WidgetRow extends WidgetListEntryBase<Row>
{
	private final boolean isOdd;
	private final boolean selectable;

	public WidgetRow(int x, int y, int width, int height, boolean isOdd, Row row, int listIndex, boolean selectable)
	{
		super(x, y, width, height, row, listIndex);
		this.isOdd = isOdd;
		this.selectable = selectable;
	}

	@Override
	public void render(GuiContext ctx, boolean selected)
	{
		Row row = this.entry;
		if (row == null) return;
		boolean hovered = this.isMouseOver(ctx.mouseX(), ctx.mouseY());

		if (row.header)
		{
			ctx.drawRect(this.x, this.y, this.width, this.height, 0xA0000000);
		}
		else if ((this.selectable && (selected || this.isSelected())) || (hovered && (row.isToggle() || row.onClick != null || this.selectable)))
		{
			ctx.drawRect(this.x, this.y, this.width, this.height, 0xA0707070);
		}
		else
		{
			ctx.drawRect(this.x, this.y, this.width, this.height, this.isOdd ? 0xA0101010 : 0xA0303030);
		}
		if (this.selectable && (selected || this.isSelected()))
		{
			ctx.drawOutline(this.x, this.y, this.width, this.height, 0xFF90D0F0);
		}

		int textX = this.x + 4 + row.indent * 10;
		int yOffset = (this.height - this.fontHeight) / 2 + 1;
		if (row.checked != null)
		{
			int bx = textX, by = this.y + (this.height - 9) / 2;
			int border = row.isToggle() ? 0xFFC0C0C0 : 0xFF606060;
			ctx.drawOutline(bx, by, 9, 9, border);
			if (row.checked) ctx.drawRect(bx + 2, by + 2, 5, 5, row.isToggle() ? 0xFF60E060 : 0xFF509050);
			textX += 13;
		}
		// Right column gets at most 45% of the row; the left text is shortened so the two never overlap.
		String right = fit(row.right, this.width * 45 / 100);
		int rightW = right.isEmpty() ? 0 : this.getStringWidth(right) + 12;
		String left = fit(row.text, this.x + this.width - 6 - rightW - textX);
		this.drawStringWithShadow(ctx, textX, this.y + yOffset, 0xFFFFFFFF, left);
		if (!right.isEmpty())
		{
			this.drawStringWithShadow(ctx, this.x + this.width - this.getStringWidth(right) - 6, this.y + yOffset, 0xFFB0B0B0, right);
		}
		super.render(ctx, selected);
	}

	/** Shortens text (formatting codes aware, via the font's width) to fit maxWidth, adding an ellipsis. */
	private String fit(String text, int maxWidth)
	{
		if (text.isEmpty() || this.getStringWidth(text) <= maxWidth) return text;
		String ell = "\u2026";
		int end = text.length();
		while (end > 0 && this.getStringWidth(text.substring(0, end) + ell) > maxWidth) end--;
		if (end > 0 && text.charAt(end - 1) == '\u00a7') end--; // never cut a formatting code in half
		return end <= 0 ? "" : text.substring(0, end) + ell;
	}

	@Override
	public void postRenderHovered(GuiContext ctx, boolean selected)
	{
		super.postRenderHovered(ctx, selected);
		if (this.entry == null) return;
		// Hover shows the full text when the row had to be shortened.
		java.util.List<String> lines = new java.util.ArrayList<>(this.entry.hover);
		if (lines.isEmpty() && this.getStringWidth(this.entry.text) + this.getStringWidth(this.entry.right) + 40 > this.width)
		{
			lines.add(this.entry.text);
			if (!this.entry.right.isEmpty()) lines.add(this.entry.right);
		}
		if (!lines.isEmpty()) ctx.drawHoverText(ctx.mouseX(), ctx.mouseY(), lines);
	}
}
