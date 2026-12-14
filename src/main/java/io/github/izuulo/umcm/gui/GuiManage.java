package io.github.izuulo.umcm.gui;

import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.gui.Message;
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

/** Exports, automatic backups and the pending import. Click any item to see details and what you can do with it. */
public class GuiManage extends GuiRowListBase
{
	private final UmcmPaths paths = new UmcmPaths(FabricLoader.getInstance().getGameDir());

	public GuiManage()
	{
		super(30);
		this.title = StringUtils.translate("umcm.gui.title.manage");
	}

	@Override
	public void initGui()
	{
		super.initGui();
		int x = 12;
		x = this.addBottomButton(x, "umcm.gui.button.last_report", true, this::openLastReport, "What happened in the most recent import or restore");
		x = this.addBottomButton(x, "umcm.gui.button.open_backups_folder", true, () -> SystemFiles.openFolder(this.paths.backups()));
		x = this.addBottomButton(x, "umcm.gui.button.open_exports_folder", true, () -> SystemFiles.openFolder(this.paths.exports()));
		this.addBottomButton(x, "umcm.gui.button.back", true, this::back);
	}

	private void openLastReport()
	{
		try
		{
			ImportReport.latest(this.paths).ifPresentOrElse(r -> open(new GuiReport(r)),
				() -> this.addGuiMessage(Message.MessageType.INFO, 4000, "No import has been run yet"));
		}
		catch (Exception e)
		{
			this.addGuiMessage(Message.MessageType.ERROR, 8000, "Cannot read report: " + e.getMessage());
		}
	}

	private void open(GuiBase gui)
	{
		gui.setParent(this);
		GuiBase.openGui(gui);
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
				rows.add(Row.header(color(TXT_GOLD, "Waiting for a restart"), ""));
				rows.add(Row.action(1, "'" + p.get().label() + "': " + p.get().items().size() + " file(s) will be applied when the game starts",
					color(TXT_AQUA, "details"), "pending", () -> this.open(this.pendingDetails(pending, p.get())), List.of()));
			}

			List<BackupInfo> backups = new BackupManager(this.paths).list();
			rows.add(Row.header(color(TXT_AQUA, "Backups (" + backups.size() + ")"),
				"made automatically before every import; keeping " + UmcmConfigs.Generic.BACKUP_RETENTION.getIntegerValue()));
			if (backups.isEmpty()) rows.add(Row.text(1, color(TXT_GRAY, "None yet. One is created every time you import."), "", List.of()));
			for (BackupInfo b : backups)
			{
				rows.add(Row.action(1, "Before: " + b.label(), when(b.createdAt()) + "   " + b.targets().size() + " file(s)", b,
					() -> this.open(this.backupDetails(b)), List.of("Click to restore or delete")));
			}

			rows.add(Row.header(color(TXT_AQUA, "Exports in umcm/exports"), ""));
			List<Path> exports = new ArrayList<>();
			if (Files.isDirectory(this.paths.exports()))
			{
				try (Stream<Path> s = Files.list(this.paths.exports()))
				{
					s.filter(f -> f.getFileName().toString().endsWith(".umcm"))
						.sorted(Comparator.comparing((Path f) -> f.toFile().lastModified()).reversed()).forEach(exports::add);
				}
			}
			if (exports.isEmpty()) rows.add(Row.text(1, color(TXT_GRAY, "None yet. Use Export Configuration to create one."), "", List.of()));
			for (Path f : exports)
			{
				rows.add(Row.action(1, f.getFileName().toString(), GuiExport.size(f.toFile().length()), f,
					() -> this.open(this.exportDetails(f)), List.of("Click to import, show in folder or delete")));
			}
		}
		catch (Exception e)
		{
			rows.add(Row.text(0, color(TXT_RED, "Error: " + e.getMessage()), "", List.of()));
		}
		return rows;
	}

	private static String when(String iso)
	{
		return iso.replace('T', ' ').replaceAll("\\..*|Z", "") + " UTC";
	}

	private GuiDetails backupDetails(BackupInfo b)
	{
		Path dir = this.paths.backups().resolve(b.id());
		return new GuiDetails("Backup: " + b.label(), () -> {
			List<Row> rows = new ArrayList<>();
			rows.add(Row.header(color(TXT_AQUA, "Taken before: " + b.label()), when(b.createdAt())));
			rows.add(Row.text(1, color(TXT_GRAY, "Restoring puts these files back exactly as they were. Your current state is backed up first,"), "", List.of()));
			rows.add(Row.text(1, color(TXT_GRAY, "so a restore can be undone too."), "", List.of()));
			rows.add(Row.header(color(TXT_AQUA, b.targets().size() + " file(s)"), ""));
			for (BackupInfo.Target t : b.targets())
			{
				rows.add(Row.text(1, t.path(), t.existed() ? "restore saved copy" : color(TXT_YELLOW, "remove (did not exist before)"), List.of()));
			}
			return rows;
		}, List.of(
			new GuiDetails.Action("umcm.gui.button.restore_backup", "Put these files back the way they were", true,
				"Restore backup '" + b.label() + "'?\nYour current files are backed up first, so this can be undone.", () -> this.restore(b)),
			new GuiDetails.Action("umcm.gui.button.show_in_folder", dir.toString(), false, null, () -> SystemFiles.openFolder(dir)),
			new GuiDetails.Action("umcm.gui.button.delete", "Delete this backup permanently", true,
				"Delete backup '" + b.label() + "'? It cannot be restored afterwards.", () -> {
				try
				{
					new BackupManager(this.paths).delete(b.id());
				}
				catch (Exception e)
				{
					Reference.LOGGER.error("Deleting backup failed", e);
				}
				GuiBase.openGui(this);
			})));
	}

	private GuiDetails exportDetails(Path f)
	{
		return new GuiDetails("Export: " + f.getFileName(), () -> List.of(
			Row.header(color(TXT_AQUA, f.getFileName().toString()), GuiExport.size(f.toFile().length())),
			Row.text(1, color(TXT_GRAY, f.toString()), "", List.of()),
			Row.text(1, color(TXT_GRAY, "To use it in another instance: copy this file there (umcm/exports or Downloads), then Import Configuration."), "", List.of())
		), List.of(
			new GuiDetails.Action("umcm.gui.button.preview_import", "Preview importing this file into this instance", false, null, () -> {
				GuiImportPreview preview = GuiImportPreview.open(f, this);
				if (preview != null) GuiBase.openGui(preview);
			}),
			new GuiDetails.Action("umcm.gui.button.show_in_folder", "Open the folder with this file selected", false, null, () -> SystemFiles.revealFile(f)),
			new GuiDetails.Action("umcm.gui.button.delete", "Delete this export file", true, "Delete export " + f.getFileName() + "?", () -> {
				try
				{
					Files.deleteIfExists(f);
				}
				catch (Exception e)
				{
					Reference.LOGGER.error("Deleting export failed", e);
				}
				GuiBase.openGui(this);
			})));
	}

	private GuiDetails pendingDetails(PendingStore store, PendingStore.Pending p)
	{
		return new GuiDetails("Waiting for restart: " + p.label(), () -> {
			List<Row> rows = new ArrayList<>();
			rows.add(Row.header(color(TXT_GOLD, "These files are applied the next time you start Minecraft, before mods load."), ""));
			rows.add(Row.text(1, color(TXT_GRAY, "Settings that could be applied immediately (vanilla, MaLiLib mods) already were."), "", List.of()));
			for (PendingStore.Item i : p.items()) rows.add(Row.text(1, i.path(), "", List.of()));
			return rows;
		}, List.of(
			new GuiDetails.Action("umcm.gui.button.quit_game", "Close Minecraft now; start it again to finish the import", true,
				"Quit Minecraft now?\nStart it again to finish the import.", () -> net.minecraft.client.Minecraft.getInstance().stop()),
			new GuiDetails.Action("umcm.gui.button.cancel_pending", "Don't apply these files. Settings already applied stay; restore the backup to undo them.", true,
				"Cancel the pending part of '" + p.label() + "'?\nSettings that were already applied stay. Restore its backup to undo them.", () -> {
				try
				{
					store.clear();
				}
				catch (Exception e)
				{
					Reference.LOGGER.error("Cancelling pending import failed", e);
				}
				GuiBase.openGui(this);
			})));
	}

	private void restore(BackupInfo b)
	{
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
	}
}
