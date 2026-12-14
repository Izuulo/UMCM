package io.github.izuulo.umcm.gui;

import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.gui.GuiConfirmAction;
import fi.dy.masa.malilib.interfaces.IConfirmationListener;
import io.github.izuulo.umcm.gui.widgets.Row;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** A details page for one item (backup, export, pending import): information rows plus its own action buttons. */
public class GuiDetails extends GuiRowListBase
{
	public record Action(String labelKey, String hover, boolean needsConfirm, String confirmText, Runnable run) {}

	private final Supplier<List<Row>> rows;
	private final List<Action> actions;

	public GuiDetails(String title, Supplier<List<Row>> rows, List<Action> actions)
	{
		super(30);
		this.title = title;
		this.rows = rows;
		this.actions = actions;
	}

	@Override
	protected List<Row> buildRows()
	{
		return new ArrayList<>(this.rows.get());
	}

	@Override
	public void initGui()
	{
		super.initGui();
		int x = 12;
		for (Action a : this.actions)
		{
			x = this.addBottomButton(x, a.labelKey(), true, () -> {
				if (a.needsConfirm()) confirm(this, a.confirmText(), a.run());
				else a.run().run();
			}, a.hover());
		}
		this.addBottomButton(x, "umcm.gui.button.back", true, this::back);
	}

	static void confirm(GuiBase parent, String message, Runnable onConfirm)
	{
		GuiBase.openGui(new GuiConfirmAction(320, "umcm.gui.title.confirm", new IConfirmationListener()
		{
			@Override
			public boolean onActionConfirmed()
			{
				onConfirm.run();
				return true;
			}

			@Override
			public boolean onActionCancelled()
			{
				return true;
			}
		}, parent, message));
	}
}
