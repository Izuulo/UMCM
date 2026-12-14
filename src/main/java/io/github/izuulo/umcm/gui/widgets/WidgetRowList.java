package io.github.izuulo.umcm.gui.widgets;

import fi.dy.masa.malilib.gui.widgets.WidgetListBase;

import java.util.Collection;
import java.util.function.Supplier;

public class WidgetRowList extends WidgetListBase<Row, WidgetRow>
{
	private final Supplier<Collection<Row>> rows;
	private final boolean selectable;
	private final Runnable onChanged;

	/**
	 * @param onChanged called (on the next frame, by the owning screen) after a toggle/click, so the screen can
	 *                  rebuild rows without mutating the widget list while it is being iterated
	 */
	public WidgetRowList(int x, int y, int width, int height, Supplier<Collection<Row>> rows, boolean selectable, Runnable onChanged)
	{
		super(x, y, width, height, null);
		this.rows = rows;
		this.selectable = selectable;
		this.onChanged = onChanged;
		this.browserEntryHeight = 16;
	}

	@Override
	protected Collection<Row> getAllEntries()
	{
		return this.rows.get();
	}

	@Override
	protected WidgetRow createListEntryWidget(int x, int y, int listIndex, boolean isOdd, Row entry)
	{
		return new WidgetRow(x, y, this.browserEntryWidth, this.getBrowserEntryHeightFor(entry), isOdd, entry, listIndex, this.selectable);
	}

	@Override
	protected boolean onEntryClicked(Row entry, int index)
	{
		super.onEntryClicked(entry, index);
		if (entry == null) return true;
		if (entry.isToggle())
		{
			entry.checked = !entry.checked;
			entry.onToggle.accept(entry.checked);
			this.onChanged.run();
		}
		else if (entry.onClick != null)
		{
			entry.onClick.run();
			this.onChanged.run();
		}
		return true;
	}
}
