package io.github.izuulo.umcm.gui;

import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.gui.GuiConfirmAction;
import fi.dy.masa.malilib.gui.Message;
import fi.dy.masa.malilib.interfaces.IConfirmationListener;
import fi.dy.masa.malilib.util.StringUtils;
import io.github.izuulo.umcm.Reference;
import io.github.izuulo.umcm.UmcmService;
import io.github.izuulo.umcm.config.UmcmConfigs;
import io.github.izuulo.umcm.core.Umcm;
import io.github.izuulo.umcm.core.UmcmPaths;
import io.github.izuulo.umcm.core.apply.BackupInfo;
import io.github.izuulo.umcm.core.apply.BackupManager;
import io.github.izuulo.umcm.core.apply.PendingStore;
import io.github.izuulo.umcm.core.importing.ImportExecutor;
import io.github.izuulo.umcm.core.report.ImportReport;
import io.github.izuulo.umcm.gui.widgets.Row;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/** Exports, automatic backups (restore / delete), the pending import (cancel), and the last report. */
public class GuiManage extends GuiRowListBase
{
	private final UmcmPaths paths = new UmcmPaths(FabricLoader.getInstance().getGameDir());

	public GuiManage()
	{
		super(30);
		this.title = StringUtils.translate("umcm.gui.title.manage");
	}

	@Override
	protected boolean selectableRows()
	{
		return true;
	}

	private Object selectedKey()
	{
		Row r = this.getListWidget() == null ? null : this.getListWidget().getLastSelectedEntry();
		return r == null ? null : r.key;
	}

	@Override
	public void initGui()
	{
		super.initGui();
		int x = 12;
		x = this.addBottomButton(x, "umcm.gui.button.restore_backup", true, this::restoreSelected, "Select a backup in the list first");
		x = this.addBottomButton(x, "umcm.gui.button.delete", true, this::deleteSelected, "Delete the selected backup or export");
		x = this.addBottomButton(x, "umcm.gui.button.last_report", true, () -> {
			try
			{
				ImportReport.latest(this.paths).ifPresentOrElse(r -> {
					GuiReport gui = new GuiReport(r);
					gui.setParent(this);
					GuiBase.openGui(gui);
				}, () -> this.addGuiMessage(Message.MessageType.INFO, 4000, "No import has been run yet"));
			}
			catch (Exception e)
			{
				this.addGuiMessage(Message.MessageType.ERROR, 8000, "Cannot read report: " + e.getMessage());
			}
		});
		x = this.addBottomButton(x, "umcm.gui.button.open_folder", true, () -> Folders.open(this.paths.root()));
		this.addBottomButton(x, "umcm.gui.button.back", true, this::back);
	}

	@Override
	protected List<Row> buildRows()
	{
		List<Row> rows = new ArrayList<>();
		try
		{
			PendingStore pending = new PendingStore(this.paths);
			var p = pending.read();
			if (p.isPresent())
			{
				rows.add(Row.header(color(TXT_GOLD, "Waiting for restart"), ""));
				rows.add(Row.action(1, "'" + p.get().label() + "': " + p.get().items().size() + " file(s)", color(TXT_RED, "click to cancel"), "pending", () -> {
					try
					{
						pending.clear();
						this.addGuiMessage(Message.MessageType.SUCCESS, 5000, "Pending import cancelled; nothing will be applied at restart.");
					}
					catch (Exception e)
					{
						this.addGuiMessage(Message.MessageType.ERROR, 8000, "Could not cancel: " + e.getMessage());
					}
				}, List.of("The live part of that import (if any) was already applied; restore its backup below to undo it.")));
			}

			List<BackupInfo> backups = new BackupManager(this.paths).list();
			rows.add(Row.header(color(TXT_AQUA, "Backups (" + backups.size() + ", keeping " + UmcmConfigs.Generic.BACKUP_RETENTION.getIntegerValue() + ")"), "taken automatically before every import"));
			for (BackupInfo b : backups)
			{
				rows.add(Row.selectable(1, b.label(), b.createdAt().replace('T', ' ').replaceAll("\\..*|Z", "") + " UTC   " + b.targets().size() + " file(s)",
					b, b.targets().stream().limit(12).map(t -> (t.existed() ? "restore " : "remove ") + t.path()).toList()));
			}

			rows.add(Row.header(color(TXT_AQUA, "Exports in umcm/exports"), ""));
			if (Files.isDirectory(this.paths.exports()))
			{
				try (Stream<Path> s = Files.list(this.paths.exports()))
				{
					s.filter(f -> f.getFileName().toString().endsWith(".umcm"))
						.sorted(Comparator.comparing((Path f) -> f.toFile().lastModified()).reversed())
						.forEach(f -> rows.add(Row.selectable(1, f.getFileName().toString(), GuiExport.size(f.toFile().length()), f, List.of())));
				}
			}
		}
		catch (Exception e)
		{
			rows.add(Row.text(0, color(TXT_RED, "Error: " + e.getMessage()), "", List.of()));
		}
		return rows;
	}

	private void restoreSelected()
	{
		if (!(this.selectedKey() instanceof BackupInfo b))
		{
			this.addGuiMessage(Message.MessageType.WARNING, 4000, "Select a backup first");
			return;
		}
		confirm("Restore backup '" + b.label() + "'?\nThe current state is backed up first, so this can be undone too.", () -> {
			try
			{
				Umcm umcm = UmcmService.create();
				ImportReport report = new ImportExecutor(umcm.paths(), umcm.adapters())
					.backupRetention(UmcmConfigs.Generic.BACKUP_RETENTION.getIntegerValue()).restore(b, umcm.instance());
				GuiReport gui = new GuiReport(report);
				gui.setParent(new GuiMainMenu());
				GuiBase.openGui(gui);
			}
			catch (Exception e)
			{
				Reference.LOGGER.error("Restore failed", e);
				GuiBase.openGui(this);
				this.addGuiMessage(Message.MessageType.ERROR, 15000, "Restore failed: " + e.getMessage());
			}
		});
	}

	private void deleteSelected()
	{
		Object key = this.selectedKey();
		if (key instanceof BackupInfo b)
		{
			confirm("Delete backup '" + b.label() + "'? It cannot be restored afterwards.", () -> {
				try
				{
					new BackupManager(this.paths).delete(b.id());
				}
				catch (Exception e)
				{
					this.addGuiMessage(Message.MessageType.ERROR, 8000, "Delete failed: " + e.getMessage());
				}
				GuiBase.openGui(this);
			});
		}
		else if (key instanceof Path f)
		{
			confirm("Delete export " + f.getFileName() + "?", () -> {
				try
				{
					Files.deleteIfExists(f);
				}
				catch (Exception e)
				{
					this.addGuiMessage(Message.MessageType.ERROR, 8000, "Delete failed: " + e.getMessage());
				}
				GuiBase.openGui(this);
			});
		}
		else
		{
			this.addGuiMessage(Message.MessageType.WARNING, 4000, "Select a backup or export first");
		}
	}

	private void confirm(String message, Runnable onConfirm)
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
		}, this, message));
	}
}
