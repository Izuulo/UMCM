package io.github.izuulo.umcm.gui;

import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.gui.Message;
import fi.dy.masa.malilib.util.StringUtils;
import io.github.izuulo.umcm.core.UmcmPaths;
import io.github.izuulo.umcm.gui.widgets.Row;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/** Pick a .umcm file: from umcm/exports (put files from another instance there), or drag &amp; drop one onto the window. */
public class GuiImportBrowser extends GuiRowListBase
{
	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());
	private final UmcmPaths paths = new UmcmPaths(FabricLoader.getInstance().getGameDir());

	public GuiImportBrowser()
	{
		super(44);
		this.title = StringUtils.translate("umcm.gui.title.import");
	}

	@Override
	protected int getListY()
	{
		return 44;
	}

	@Override
	public void initGui()
	{
		super.initGui();
		String hint = StringUtils.translate("umcm.gui.label.import_hint");
		this.addLabel(12, 28, this.getStringWidth(hint), 12, 0xFFC0C0C0, hint);
		int x = 12;
		x = this.addBottomButton(x, "umcm.gui.button.open_folder", true, () -> Folders.open(this.paths.exports()));
		x = this.addBottomButton(x, "umcm.gui.button.refresh", true, this::requestRefresh);
		this.addBottomButton(x, "umcm.gui.button.back", true, this::back);
	}

	@Override
	protected List<Row> buildRows()
	{
		List<Row> rows = new ArrayList<>();
		List<Path> files = new ArrayList<>();
		if (Files.isDirectory(this.paths.exports()))
		{
			try (Stream<Path> s = Files.list(this.paths.exports()))
			{
				s.filter(p -> p.getFileName().toString().endsWith(".umcm")).forEach(files::add);
			}
			catch (IOException e)
			{
				rows.add(Row.text(0, color(TXT_RED, "Cannot list " + this.paths.exports() + ": " + e.getMessage()), "", List.of()));
			}
		}
		files.sort(Comparator.comparing((Path p) -> p.toFile().lastModified()).reversed());
		if (files.isEmpty())
		{
			rows.add(Row.text(0, color(TXT_GRAY, "No .umcm files in umcm/exports yet. Copy one there, or drag & drop it onto this window."), "", List.of()));
		}
		for (Path f : files)
		{
			String when = DATE.format(java.time.Instant.ofEpochMilli(f.toFile().lastModified()));
			rows.add(Row.action(0, f.getFileName().toString(), when + "   " + GuiExport.size(f.toFile().length()), f,
				() -> this.open(f), List.of("Click to preview this export before importing")));
		}
		return rows;
	}

	private void open(Path file)
	{
		GuiImportPreview preview = GuiImportPreview.open(file, this);
		if (preview != null) GuiBase.openGui(preview);
	}

	@Override
	public boolean onMouseDropFiles(List<Path> dropped)
	{
		for (Path p : dropped)
		{
			if (p.getFileName().toString().endsWith(".umcm"))
			{
				this.open(p);
				return true;
			}
		}
		this.addGuiMessage(Message.MessageType.WARNING, 5000, "Drop a .umcm file to import it");
		return true;
	}
}
