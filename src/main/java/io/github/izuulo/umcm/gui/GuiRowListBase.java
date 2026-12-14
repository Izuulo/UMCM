package io.github.izuulo.umcm.gui;

import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.gui.GuiListBase;
import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import fi.dy.masa.malilib.util.StringUtils;
import io.github.izuulo.umcm.gui.widgets.Row;
import io.github.izuulo.umcm.gui.widgets.WidgetRow;
import io.github.izuulo.umcm.gui.widgets.WidgetRowList;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Base for UMCM's list screens: a scrollable row list (Litematica/MaLiLib style) with a header area of
 * {@link #headerHeight()} px above it and a row of buttons along the bottom.
 */
public abstract class GuiRowListBase extends GuiListBase<Row, WidgetRow, WidgetRowList>
{
	private List<Row> rows = new ArrayList<>();
	private boolean dirty = true;

	protected GuiRowListBase(int listY)
	{
		super(10, listY);
	}

	/** Rebuild the rows from the screen's current state. */
	protected abstract List<Row> buildRows();

	/** Whether rows are selectable (single selection), e.g. for "act on selected" buttons. */
	protected boolean selectableRows()
	{
		return false;
	}

	@Override
	protected int getBrowserWidth()
	{
		return this.getScreenWidth() - 20;
	}

	@Override
	protected int getBrowserHeight()
	{
		return this.getScreenHeight() - this.getListY() - 36;
	}

	protected int getListY()
	{
		return 30;
	}

	@Override
	protected WidgetRowList createListWidget(int listX, int listY)
	{
		return new WidgetRowList(listX, listY, this.getBrowserWidth(), this.getBrowserHeight(), this::currentRows, this.selectableRows(), this::markDirty);
	}

	private Collection<Row> currentRows()
	{
		if (this.dirty)
		{
			this.rows = this.buildRows();
			this.dirty = false;
		}
		return this.rows;
	}

	public void markDirty()
	{
		this.dirty = true;
	}

	/** Rebuild rows and buttons on the next tick (never during a click on the list). */
	protected void requestRefresh()
	{
		this.refreshRequested = true;
	}

	private boolean refreshRequested;

	@Override
	public void tick()
	{
		super.tick();
		if (this.refreshRequested || this.dirty)
		{
			this.refreshRequested = false;
			this.dirty = true;
			this.initGui();
		}
	}

	/** Adds a bottom-row button at x; returns the x for the next one. */
	protected int addBottomButton(int x, String label, boolean enabled, Runnable action, String... hover)
	{
		String text = StringUtils.translate(label);
		int w = this.getStringWidth(text) + 16;
		ButtonGeneric b = new ButtonGeneric(x, this.getScreenHeight() - 26, w, 20, text, hover);
		b.setEnabled(enabled);
		this.addButton(b, (btn, mouse) -> {
			action.run();
			return true;
		});
		return x + w + 4;
	}

	protected void back()
	{
		GuiBase.openGui(this.getParent() != null ? this.getParent() : new GuiMainMenu());
	}

	protected static String color(String c, String s)
	{
		return c + s + GuiBase.TXT_RST;
	}
}
