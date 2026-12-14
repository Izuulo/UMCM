package io.github.izuulo.umcm.gui;

import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.gui.GuiTextFieldGeneric;
import fi.dy.masa.malilib.gui.Message;
import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import fi.dy.masa.malilib.util.StringUtils;
import io.github.izuulo.umcm.config.UmcmConfigs;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Pick a .umcm file to import. Lists exports found in the usual places (UMCM's exports folder, the configured
 * export folder, Downloads, Desktop), and also accepts any file via the system file picker, a typed/pasted
 * path, or drag &amp; drop onto the window.
 */
public class GuiImportBrowser extends GuiRowListBase
{
	private static final int LIST_Y = 56;
	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());
	private final UmcmPaths paths = new UmcmPaths(FabricLoader.getInstance().getGameDir());
	private String typedPath = "";

	public GuiImportBrowser()
	{
		super(LIST_Y);
		this.title = StringUtils.translate("umcm.gui.title.import");
	}

	@Override
	protected int getListY()
	{
		return LIST_Y;
	}

	@Override
	public void initGui()
	{
		super.initGui();
		int y = 30;
		String label = StringUtils.translate("umcm.gui.label.import_file");
		this.addLabel(12, y + 5, this.getStringWidth(label), 12, COLOR_WHITE, label);
		int x = 12 + this.getStringWidth(label) + 6;

		String browse = StringUtils.translate("umcm.gui.button.browse");
		String open = StringUtils.translate("umcm.gui.button.open_file");
		int buttonsW = this.getStringWidth(browse) + this.getStringWidth(open) + 30;
		int fieldW = Math.max(120, this.getScreenWidth() - x - buttonsW - 16);
		GuiTextFieldGeneric field = new GuiTextFieldGeneric(x, y + 2, fieldW, 16, this.font);
		field.setMaxLength(1024);
		field.setValue(this.typedPath);
		this.addTextField(field, f -> {
			this.typedPath = f.getValue();
			return true;
		});
		int bx = x + fieldW + 6;
		ButtonGeneric openBtn = new ButtonGeneric(bx, y + 1, this.getStringWidth(open) + 12, 18, open, "Preview the file at the path typed on the left");
		io.github.izuulo.umcm.compat.Buttons.add(this, openBtn, () -> {
			this.openTyped();
		});
		bx += openBtn.getWidth() + 3;
		ButtonGeneric browseBtn = new ButtonGeneric(bx, y + 1, this.getStringWidth(browse) + 12, 18, browse, "Pick a .umcm file with your system's file browser");
		io.github.izuulo.umcm.compat.Buttons.add(this, browseBtn, () -> {
			this.browse();
		});

		int x2 = 12;
		x2 = this.addBottomButton(x2, "umcm.gui.button.browse_file", true, this::browse, "Pick a .umcm file with your system's file browser");
		x2 = this.addBottomButton(x2, "umcm.gui.button.open_exports_folder", true, () -> SystemFiles.openFolder(this.paths.exports()),
			"Put .umcm files you receive here and they show up in this list");
		x2 = this.addBottomButton(x2, "umcm.gui.button.refresh", true, this::requestRefresh);
		this.addBottomButton(x2, "umcm.gui.button.back", true, this::back);
	}

	private void browse()
	{
		SystemFiles.chooseFile("Choose a UMCM export to import", SystemFiles.downloads(), "umcm", this::open,
			() -> this.addGuiMessage(Message.MessageType.WARNING, 8000, "No file picker available on this system. Paste the file's path into the field instead."));
	}

	private void openTyped()
	{
		String s = this.typedPath.trim();
		if (s.startsWith("\"") && s.endsWith("\"") && s.length() > 1) s = s.substring(1, s.length() - 1); // pasted "quoted path"
		if (s.startsWith("~")) s = System.getProperty("user.home") + s.substring(1);
		if (s.isEmpty())
		{
			this.addGuiMessage(Message.MessageType.INFO, 5000, "Type or paste the full path of a .umcm file first");
			return;
		}
		Path p = Path.of(s);
		if (!Files.isRegularFile(p))
		{
			this.addGuiMessage(Message.MessageType.ERROR, 8000, "No file at " + p);
			return;
		}
		this.open(p);
	}

	/** Where exports are usually found, in display order. */
	private Map<String, Path> sources()
	{
		Map<String, Path> m = new LinkedHashMap<>();
		String configured = UmcmConfigs.Generic.EXPORT_DIRECTORY.getStringValue().trim();
		if (!configured.isEmpty()) m.put("Your export folder", Path.of(configured));
		m.put("umcm/exports", this.paths.exports());
		m.put("Downloads", SystemFiles.downloads());
		m.put("Desktop", SystemFiles.desktop());
		return m;
	}

	@Override
	protected List<Row> buildRows()
	{
		List<Row> rows = new ArrayList<>();
		java.util.Set<Path> seen = new java.util.HashSet<>();
		int total = 0;
		for (Map.Entry<String, Path> src : this.sources().entrySet())
		{
			Path dir = src.getValue().toAbsolutePath().normalize();
			if (!seen.add(dir) || !Files.isDirectory(dir)) continue;
			List<Path> files = new ArrayList<>();
			try (Stream<Path> s = Files.list(dir))
			{
				s.filter(p -> p.getFileName().toString().toLowerCase().endsWith(".umcm") && Files.isRegularFile(p)).forEach(files::add);
			}
			catch (IOException e)
			{
				continue;
			}
			if (files.isEmpty()) continue;
			files.sort(Comparator.comparing((Path p) -> p.toFile().lastModified()).reversed());
			rows.add(Row.action(0, color(TXT_AQUA, src.getKey()), color(TXT_GRAY, "open folder"), dir, () -> SystemFiles.openFolder(dir), List.of(dir.toString())));
			for (Path f : files)
			{
				String when = DATE.format(java.time.Instant.ofEpochMilli(f.toFile().lastModified()));
				rows.add(Row.action(1, f.getFileName().toString(), when + "   " + GuiExport.size(f.toFile().length()), f,
					() -> this.open(f), List.of("Click to preview before importing. Nothing changes until you confirm.", f.toString())));
				total++;
			}
		}
		if (total == 0)
		{
			rows.add(Row.text(0, color(TXT_GRAY, "No .umcm files found in umcm/exports, Downloads or Desktop."), "", List.of()));
			rows.add(Row.text(0, color(TXT_GRAY, "Use Browse…, paste a path above, or drag & drop a .umcm file onto this window."), "", List.of()));
		}
		return rows;
	}

	private void open(Path file)
	{
		GuiImportPreview preview = GuiImportPreview.open(file, this);
		if (preview != null) GuiBase.openGui(preview);
	}

	// Drag & drop onto MaLiLib screens exists from MaLiLib 0.29 (26.2).
	//? if >=26.2 {
	@Override
	public boolean onMouseDropFiles(List<Path> dropped)
	{
		for (Path p : dropped)
		{
			if (p.getFileName().toString().toLowerCase().endsWith(".umcm"))
			{
				this.open(p);
				return true;
			}
		}
		this.addGuiMessage(Message.MessageType.WARNING, 5000, "Drop a .umcm file to import it");
		return true;
	}
	//?}
}
