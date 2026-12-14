package io.github.izuulo.umcm.gui.widgets;

import fi.dy.masa.malilib.gui.widgets.WidgetListEntryBase;
import fi.dy.masa.malilib.render.GuiContext;
import fi.dy.masa.malilib.render.RenderUtils;

import java.util.ArrayList;
import java.util.List;

/** Renders a {@link Row} in the striped style of MaLiLib lists. */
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

	// MaLiLib 0.31 (26.4) dropped the mouse coordinates from the render signatures.
	//? if >=26.4 {
	@Override
	public void render(GuiContext ctx, boolean selected)
	{
		this.renderRow(ctx, ctx.mouseX(), ctx.mouseY(), selected);
		super.render(ctx, selected);
	}

	@Override
	public void postRenderHovered(GuiContext ctx, boolean selected)
	{
		super.postRenderHovered(ctx, selected);
		this.renderHover(ctx, ctx.mouseX(), ctx.mouseY());
	}
	//?} else {
	/*@Override
	public void render(GuiContext ctx, int mouseX, int mouseY, boolean selected)
	{
		this.renderRow(ctx, mouseX, mouseY, selected);
		super.render(ctx, mouseX, mouseY, selected);
	}

	@Override
	public void postRenderHovered(GuiContext ctx, int mouseX, int mouseY, boolean selected)
	{
		super.postRenderHovered(ctx, mouseX, mouseY, selected);
		this.renderHover(ctx, mouseX, mouseY);
	}
	*///?}

	private void renderRow(GuiContext ctx, int mouseX, int mouseY, boolean selected)
	{
		Row row = this.entry;
		if (row == null) return;
		boolean hovered = this.isMouseOver(mouseX, mouseY);

		if (row.header)
		{
			RenderUtils.drawRect(ctx, this.x, this.y, this.width, this.height, 0xA0000000);
		}
		else if ((this.selectable && selected) || (hovered && (row.isToggle() || row.onClick != null || this.selectable)))
		{
			RenderUtils.drawRect(ctx, this.x, this.y, this.width, this.height, 0xA0707070);
		}
		else
		{
			RenderUtils.drawRect(ctx, this.x, this.y, this.width, this.height, this.isOdd ? 0xA0101010 : 0xA0303030);
		}
		if (this.selectable && selected)
		{
			RenderUtils.drawOutline(ctx, this.x, this.y, this.width, this.height, 0xFF90D0F0);
		}

		int textX = this.x + 4 + row.indent * 10;
		int yOffset = (this.height - this.fontHeight) / 2 + 1;
		if (row.checked != null)
		{
			int bx = textX, by = this.y + (this.height - 9) / 2;
			int border = row.isToggle() ? 0xFFC0C0C0 : 0xFF606060;
			RenderUtils.drawOutline(ctx, bx, by, 9, 9, border);
			if (row.checked) RenderUtils.drawRect(ctx, bx + 2, by + 2, 5, 5, row.isToggle() ? 0xFF60E060 : 0xFF509050);
			textX += 13;
		}
		// Right column gets at most 45% of the row; the left text is shortened so the two never overlap.
		String right = this.fit(row.right, this.width * 45 / 100);
		int rightW = right.isEmpty() ? 0 : this.getStringWidth(right) + 12;
		String left = this.fit(row.text, this.x + this.width - 6 - rightW - textX);
		this.drawStringWithShadow(ctx, textX, this.y + yOffset, 0xFFFFFFFF, left);
		if (!right.isEmpty())
		{
			this.drawStringWithShadow(ctx, this.x + this.width - this.getStringWidth(right) - 6, this.y + yOffset, 0xFFB0B0B0, right);
		}
	}

	private void renderHover(GuiContext ctx, int mouseX, int mouseY)
	{
		if (this.entry == null) return;
		// Hover shows the full text when the row had to be shortened.
		List<String> lines = new ArrayList<>(this.entry.hover);
		if (lines.isEmpty() && this.getStringWidth(this.entry.text) + this.getStringWidth(this.entry.right) + 40 > this.width)
		{
			lines.add(this.entry.text);
			if (!this.entry.right.isEmpty()) lines.add(this.entry.right);
		}
		if (!lines.isEmpty()) RenderUtils.drawHoverText(ctx, mouseX, mouseY, lines);
	}

	/** Shortens text (formatting-code aware, via the font's width) to fit maxWidth, adding an ellipsis. */
	private String fit(String text, int maxWidth)
	{
		if (text.isEmpty() || this.getStringWidth(text) <= maxWidth) return text;
		String ell = "…";
		int end = text.length();
		while (end > 0 && this.getStringWidth(text.substring(0, end) + ell) > maxWidth) end--;
		if (end > 0 && text.charAt(end - 1) == '§') end--; // never cut a formatting code in half
		return end <= 0 ? "" : text.substring(0, end) + ell;
	}
}
