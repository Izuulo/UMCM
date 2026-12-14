package io.github.izuulo.umcm.gui;

import fi.dy.masa.malilib.gui.GuiTextFieldGeneric;
import fi.dy.masa.malilib.gui.Message;
import fi.dy.masa.malilib.util.StringUtils;
import io.github.izuulo.umcm.Reference;
import io.github.izuulo.umcm.UmcmService;
import io.github.izuulo.umcm.config.UmcmConfigs;
import io.github.izuulo.umcm.core.Umcm;
import io.github.izuulo.umcm.core.discovery.DiscoveryResult;
import io.github.izuulo.umcm.core.export.ExportOptions;
import io.github.izuulo.umcm.core.export.ExportResult;
import io.github.izuulo.umcm.core.model.Category;
import io.github.izuulo.umcm.core.model.Exclusion;
import io.github.izuulo.umcm.core.model.ExportEntry;
import io.github.izuulo.umcm.gui.widgets.Row;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Export: name the export, choose categories (and individual files), review what was detected and what is
 * excluded (with reasons), then write one .umcm file.
 */
public class GuiExport extends GuiRowListBase
{
	private Umcm umcm;
	private DiscoveryResult discovery;
	private String error;
	private String name = "My setup " + LocalDate.now();
	private final Set<Category> categories = EnumSet.noneOf(Category.class);
	private final Set<String> excluded = new HashSet<>();
	private boolean showExcluded = true;

	public GuiExport()
	{
		super(56);
		this.title = StringUtils.translate("umcm.gui.title.export");
		for (Category c : Category.values()) if (c.defaultIncluded()) this.categories.add(c);
		if (UmcmConfigs.Generic.EXPORT_SERVER_LIST.getBooleanValue()) this.categories.add(Category.SERVER_LIST);
		this.rediscover();
	}

	@Override
	protected int getListY()
	{
		return 56;
	}

	private void rediscover()
	{
		try
		{
			this.umcm = UmcmService.create();
			this.discovery = this.umcm.discover();
			this.error = null;
		}
		catch (Exception e)
		{
			Reference.LOGGER.error("Discovery failed", e);
			this.error = String.valueOf(e.getMessage());
		}
		this.markDirty();
	}

	@Override
	public void initGui()
	{
		super.initGui();
		int x = 12, y = 30;
		String label = StringUtils.translate("umcm.gui.label.export_name");
		this.addLabel(x, y + 5, this.getStringWidth(label), 12, COLOR_WHITE, label);
		x += this.getStringWidth(label) + 6;
		GuiTextFieldGeneric field = new GuiTextFieldGeneric(x, y + 2, 220, 16, this.font);
		field.setMaxLength(80);
		field.setValue(this.name);
		this.addTextField(field, f -> {
			this.name = f.getValue();
			return true;
		});

		int bx = 12;
		bx = this.addBottomButton(bx, "umcm.gui.button.do_export", this.discovery != null, this::doExport);
		bx = this.addBottomButton(bx, "umcm.gui.button.refresh", true, () -> {
			this.rediscover();
			this.requestRefresh();
		});
		bx = this.addBottomButton(bx, this.showExcluded ? "umcm.gui.button.hide_excluded" : "umcm.gui.button.show_excluded", true, () -> {
			this.showExcluded = !this.showExcluded;
			this.requestRefresh();
		});
		bx = this.addBottomButton(bx, "umcm.gui.button.open_folder", true, () -> Folders.open(this.umcm.paths().exports()));
		this.addBottomButton(bx, "umcm.gui.button.back", true, this::back);
	}

	@Override
	protected List<Row> buildRows()
	{
		List<Row> rows = new ArrayList<>();
		if (this.error != null)
		{
			rows.add(Row.text(0, color(TXT_RED, "Discovery failed: " + this.error), "", List.of()));
			return rows;
		}
		if (this.discovery == null) return rows;

		long selected = this.discovery.entries().stream().filter(this::isIncluded).count();
		rows.add(Row.header(color(TXT_AQUA, "Will export " + selected + " of " + this.discovery.entries().size() + " detected item(s)"),
			this.discovery.instance().mods().size() + " mods installed"));

		for (Category c : Category.values())
		{
			List<ExportEntry> inCat = this.discovery.entries().stream().filter(e -> e.category() == c).toList();
			if (inCat.isEmpty()) continue;
			boolean on = this.categories.contains(c);
			rows.add(Row.toggle(0, color(TXT_GOLD, c.description()), inCat.size() + " item(s)" + (c.defaultIncluded() ? "" : "  (optional)"), on,
				v -> {
					if (v) this.categories.add(c);
					else this.categories.remove(c);
				}, List.of("Include or exclude this whole category")));
			if (!on) continue;
			for (ExportEntry e : inCat)
			{
				boolean included = !this.excluded.contains(e.id());
				String owner = e.owner() == null ? color(TXT_GRAY, "unattributed") : e.owner();
				rows.add(Row.toggle(1, e.path(), owner + color(TXT_DARK_GRAY, "  " + attribution(e) + "  " + size(e.size())), included,
					v -> {
						if (v) this.excluded.remove(e.id());
						else this.excluded.add(e.id());
					}, List.of("Path: " + e.path(), "Owner: " + (e.owner() == null ? "(not matched to an installed mod)" : e.owner()),
						"Matched by: " + attribution(e), "Handled by adapter: " + e.adapter())));
			}
		}

		if (this.showExcluded && !this.discovery.exclusions().isEmpty())
		{
			rows.add(Row.header(color(TXT_RED, "Never exported (" + this.discovery.exclusions().size() + ")"), "for safety"));
			for (Exclusion x : this.discovery.exclusions())
			{
				rows.add(Row.text(1, color(TXT_GRAY, x.path()), color(TXT_RED, x.reason().description()),
					List.of(x.reason().description(), "Detail: " + x.detail(), "Copy it manually if you are sure it is safe to share.")));
			}
		}
		return rows;
	}

	private boolean isIncluded(ExportEntry e)
	{
		return this.categories.contains(e.category()) && !this.excluded.contains(e.id());
	}

	private void doExport()
	{
		try
		{
			ExportResult r = this.umcm.export(this.discovery, new ExportOptions(this.name, this.categories, this.excluded));
			this.addGuiMessage(Message.MessageType.SUCCESS, 10000, "Exported " + r.manifest().entries().size() + " item(s) to " + r.file().getFileName()
				+ " (umcm/exports)");
			if (!r.failed().isEmpty())
			{
				this.addGuiMessage(Message.MessageType.WARNING, 15000, r.failed().size() + " item(s) could not be read: "
					+ r.failed().stream().map(f -> f.path() + " (" + f.error() + ")").limit(3).toList());
			}
		}
		catch (Exception e)
		{
			Reference.LOGGER.error("Export failed", e);
			this.addGuiMessage(Message.MessageType.ERROR, 15000, "Export failed: " + e.getMessage());
		}
	}

	static String attribution(ExportEntry e)
	{
		return e.attribution() == null ? "?" : e.attribution().name().toLowerCase();
	}

	static String size(long bytes)
	{
		return bytes < 1024 ? bytes + " B" : String.format("%.1f KiB", bytes / 1024.0);
	}
}
