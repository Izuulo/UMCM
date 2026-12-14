package io.github.izuulo.umcm.gametest;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import fi.dy.masa.malilib.config.ConfigManager;
import fi.dy.masa.malilib.config.IConfigHandler;
import io.github.izuulo.umcm.UmcmService;
import io.github.izuulo.umcm.core.Umcm;
import io.github.izuulo.umcm.core.apply.Verification;
import io.github.izuulo.umcm.core.export.ExportOptions;
import io.github.izuulo.umcm.core.export.ExportResult;
import io.github.izuulo.umcm.core.importing.ImportOptions;
import io.github.izuulo.umcm.core.importing.ImportPlan;
import io.github.izuulo.umcm.core.report.EntryResult;
import io.github.izuulo.umcm.core.report.ImportReport;
import io.github.izuulo.umcm.core.report.Outcome;
import io.github.izuulo.umcm.core.util.Json;
import io.github.izuulo.umcm.gui.GuiCompatibility;
import io.github.izuulo.umcm.gui.GuiExport;
import io.github.izuulo.umcm.gui.GuiImportBrowser;
import io.github.izuulo.umcm.gui.GuiImportPreview;
import io.github.izuulo.umcm.gui.GuiMainMenu;
import io.github.izuulo.umcm.gui.GuiManage;
import io.github.izuulo.umcm.gui.GuiReport;
import io.github.izuulo.umcm.gui.GuiSettings;
import io.github.izuulo.umcm.mixin.ConfigManagerAccessor;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.sounds.SoundSource;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * End-to-end check in the real Minecraft client, with MaLiLib installed:
 * export → change settings → import → assert the running game and a MaLiLib config actually hold the imported values,
 * including after a world join/leave (when MaLiLib re-saves every config from memory).
 * Screenshots of every UMCM screen are written to the run directory for visual review.
 */
@SuppressWarnings("UnstableApiUsage")
public class UmcmClientGameTest implements FabricClientGameTest
{
	/** A MaLiLib-managed config present in every test instance: UMCM's own. */
	private static final String MALILIB_MOD = "umcm";
	private static final String MALILIB_FILE = "config/umcm.json";
	private static final String MALILIB_KEY = "exportServerListByDefault";

	private final List<String> log = new ArrayList<>();

	@Override
	public void runTest(ClientGameTestContext ctx)
	{
		ctx.waitForScreen(TitleScreen.class);
		try
		{
			this.run(ctx);
			this.log.add("RESULT: PASS");
		}
		catch (Error | RuntimeException t)
		{
			this.log.add("RESULT: FAIL " + t);
			throw t;
		}
		catch (Exception e)
		{
			this.log.add("RESULT: FAIL " + e);
			throw new RuntimeException(e);
		}
		finally
		{
			this.writeLog();
		}
	}

	private void run(ClientGameTestContext ctx) throws Exception
	{
		// ---- 1. Establish a known "source" state and export it ----
		String[] tweakKey = new String[1];
		Path exportFile = ctx.computeOnClient(mc -> {
			mc.options.renderDistance().set(10);
			mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(0.5);
			mc.options.keyJump.setKey(InputConstants.getKey("key.keyboard.space"));
			KeyMapping.resetMapping();
			mc.options.save();

			// A MaLiLib config: UMCM's own (config/umcm.json), applied live through the MaLiLib adapter.
			IConfigHandler malilibConfig = handler(MALILIB_MOD);
			malilibConfig.save();
			JsonObject root = readJson(MALILIB_FILE);
			tweakKey[0] = MALILIB_KEY;
			root.getAsJsonObject("Generic").addProperty(tweakKey[0], true);
			writeJson(MALILIB_FILE, root);
			malilibConfig.load();
			this.log.add("MaLiLib option under test: " + MALILIB_FILE + " Generic." + tweakKey[0]);

			Umcm umcm = UmcmService.create();
			ExportResult r = umcm.export(umcm.discover(), ExportOptions.defaults("gametest-source"));
			this.log.add("Exported " + r.manifest().entries().size() + " entries to " + r.file().getFileName()
				+ "; excluded " + r.excluded().size());
			check(r.manifest().entries().stream().anyMatch(e -> e.path().equals("options.txt")), "options.txt exported");
			check(r.manifest().entries().stream().anyMatch(e -> e.path().equals(MALILIB_FILE) && "malilib".equals(e.adapter())),
				MALILIB_FILE + " exported through the MaLiLib adapter");
			return r.file();
		});

		// ---- 2. Diverge from the exported state ----
		ctx.runOnClient(mc -> {
			mc.options.renderDistance().set(4);
			mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(1.0);
			mc.options.keyJump.setKey(InputConstants.getKey("key.keyboard.j"));
			KeyMapping.resetMapping();
			mc.options.save();
			JsonObject root = readJson(MALILIB_FILE);
			root.getAsJsonObject("Generic").addProperty(tweakKey[0], false);
			writeJson(MALILIB_FILE, root);
			handler(MALILIB_MOD).load();
		});

		// ---- 3. Screenshots of every screen ----
		ctx.setScreen(GuiMainMenu::new);
		ctx.waitTicks(3);
		ctx.takeScreenshot("umcm-01-main-menu");
		ctx.setScreen(GuiExport::new);
		ctx.waitTicks(3);
		ctx.takeScreenshot("umcm-02-export");
		ctx.setScreen(GuiImportBrowser::new);
		ctx.waitTicks(3);
		ctx.takeScreenshot("umcm-03-import-browser");
		ctx.setScreen(() -> GuiImportPreview.open(exportFile, new GuiImportBrowser()));
		ctx.waitTicks(3);
		ctx.takeScreenshot("umcm-04-import-preview");
		ctx.setScreen(GuiCompatibility::new);
		ctx.waitTicks(3);
		ctx.takeScreenshot("umcm-05-compatibility");
		ctx.setScreen(GuiSettings::new);
		ctx.waitTicks(3);
		ctx.takeScreenshot("umcm-06-settings");

		// ---- 4. Import and check the running game ----
		ImportReport report = ctx.computeOnClient(mc -> {
			Umcm umcm = UmcmService.create();
			ImportPlan plan = umcm.plan(umcm.read(exportFile), ImportOptions.defaults());
			return umcm.execute(plan, 10);
		});
		ctx.waitTicks(5);
		this.log.add("Import status: " + report.status + " " + report.counts());
		for (EntryResult e : report.entries)
		{
			for (Verification v : e.verifications)
			{
				if (v.status() != Verification.Status.VERIFIED) this.log.add("  " + v.status() + " " + e.path + " " + (v.key() == null ? "" : v.key() + " ") + v.message());
			}
		}

		ctx.runOnClient(mc -> {
			check(mc.options.renderDistance().get() == 10, "renderDistance live = 10 (was " + mc.options.renderDistance().get() + ")");
			check(Math.abs(mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).get() - 0.5) < 1e-6, "master volume live = 0.5");
			check(mc.options.keyJump.saveString().equals("key.keyboard.space"), "jump key live = space (was " + mc.options.keyJump.saveString() + ")");
			check(malilibValue(tweakKey[0]), "MaLiLib option Generic." + tweakKey[0] + " live = true");
		});
		check(entry(report, "options.txt").outcome == Outcome.APPLIED, "options.txt applied live");
		check(entry(report, MALILIB_FILE).outcome == Outcome.APPLIED, MALILIB_FILE + " applied live");
		check(entry(report, MALILIB_FILE).verifications.stream().allMatch(v -> v.status() == Verification.Status.VERIFIED),
			MALILIB_FILE + " verified");
		for (String key : List.of("renderDistance", "soundCategory_master", "key_key.jump"))
		{
			check(entry(report, "options.txt").verifications.stream().noneMatch(v -> key.equals(v.key())), key + " verified (no mismatch reported)");
		}

		ctx.setScreen(() -> new GuiReport(report));
		ctx.waitTicks(3);
		ctx.takeScreenshot("umcm-07-report");
		ctx.setScreen(GuiManage::new);
		ctx.waitTicks(3);
		ctx.takeScreenshot("umcm-08-manage");
		ctx.setScreen(() -> null);

		// ---- 4b. GUI Scale: UMCM screens must follow the vanilla "GUI Scale" option like every other screen ----
		ctx.getInput().resizeWindow(1920, 1080);
		ctx.waitTicks(5);
		int originalScale = ctx.computeOnClient(mc -> mc.options.guiScale().get());
		// Neutral, path-free value so the screenshots can be published.
		ctx.runOnClient(mc -> io.github.izuulo.umcm.config.UmcmConfigs.Generic.EXPORT_DIRECTORY.setValueFromString("~/Documents/Minecraft Setups"));
		for (int scale : new int[] {2, 3, 0})
		{
			ctx.runOnClient(mc -> mc.options.guiScale().set(scale));
			ctx.waitTicks(3);
			String tag = scale == 0 ? "auto" : String.valueOf(scale);
			for (var shot : List.<Map.Entry<String, java.util.function.Supplier<net.minecraft.client.gui.screens.Screen>>>of(
				Map.entry("main-menu", GuiMainMenu::new),
				Map.entry("export", GuiExport::new),
				Map.entry("import", GuiImportBrowser::new),
				Map.entry("import-preview", () -> GuiImportPreview.open(exportFile, new GuiImportBrowser())),
				Map.entry("report", () -> new GuiReport(report)),
				Map.entry("compatibility", GuiCompatibility::new),
				Map.entry("manage", GuiManage::new)))
			{
				ctx.setScreen(shot.getValue());
				ctx.waitTicks(3);
				ctx.runOnClient(mc -> {
					var window = mc.getWindow();
					var screen = io.github.izuulo.umcm.compat.McCompat.currentScreen(mc);
					int expected = scale == 0 ? window.calculateScale(0, mc.isEnforceUnicode()) : scale;
					check(window.getGuiScale() == expected, "GUI scale " + tag + " in effect for " + shot.getKey() + " (got " + window.getGuiScale() + ")");
					check(screen.width == window.getGuiScaledWidth() && screen.height == window.getGuiScaledHeight(),
						shot.getKey() + " laid out for the scaled size " + window.getGuiScaledWidth() + "x" + window.getGuiScaledHeight()
							+ " (screen is " + screen.width + "x" + screen.height + ")");
				});
				ctx.takeScreenshot("scale-" + tag + "-" + shot.getKey());
			}
			this.log.add("GUI scale " + tag + ": all UMCM screens follow the scaled window size");
		}
		ctx.runOnClient(mc -> {
			mc.options.guiScale().set(originalScale);
			io.github.izuulo.umcm.config.UmcmConfigs.Generic.EXPORT_DIRECTORY.setValueFromString("");
		});
		ctx.setScreen(() -> null);

		// ---- 5. World join/leave: MaLiLib reloads on join and re-saves on exit; the import must survive ----
		try (TestSingleplayerContext sp = ctx.worldBuilder().create())
		{
			// waitForChunksRender() times out under MoltenVK on macOS; joining + a few seconds of ticks is enough here.
			ctx.waitTicks(100);
			ctx.setScreen(GuiMainMenu::new);
			ctx.waitTicks(3);
			ctx.takeScreenshot("umcm-09-in-world");
			ctx.setScreen(() -> null);
			ctx.runOnClient(mc -> check(malilibValue(tweakKey[0]), "MaLiLib value still true after world join"));
		}
		ctx.runOnClient(mc -> {
			JsonObject root = readJson(MALILIB_FILE);
			check(root.getAsJsonObject("Generic").get(tweakKey[0]).getAsBoolean(), MALILIB_FILE + " still true after world exit save");
			check(mc.options.renderDistance().get() == 10, "renderDistance still 10 after world");
		});

		// ---- 6. Optional: import an export made by ANOTHER Minecraft version (set UMCM_CROSS_IMPORT=<file>) ----
		String cross = System.getenv("UMCM_CROSS_IMPORT");
		if (cross != null && !cross.isBlank())
		{
			Path crossFile = Path.of(cross);
			ctx.runOnClient(mc -> {
				mc.options.renderDistance().set(5);
				mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(0.9);
				mc.options.save();
			});
			ImportReport crossReport = ctx.computeOnClient(mc -> {
				Umcm umcm = UmcmService.create();
				ImportPlan plan = umcm.plan(umcm.read(crossFile), ImportOptions.defaults());
				this.log.add("Cross-version import from Minecraft " + plan.archive().manifest().source().minecraftVersion()
					+ " (data version " + plan.archive().manifest().source().dataVersion() + "): " + plan.minecraftVersion());
				check(plan.minecraftVersion() == ImportPlan.VersionRelation.SOURCE_OLDER, "export recognized as coming from an older Minecraft");
				return umcm.execute(plan, 10);
			});
			ctx.waitTicks(5);
			this.log.add("Cross-version import status: " + crossReport.status + " " + crossReport.counts());
			for (EntryResult e : crossReport.entries)
			{
				e.notes.forEach(n -> this.log.add("  note " + e.path + ": " + n));
				for (Verification v : e.verifications)
				{
					if (v.status() != Verification.Status.VERIFIED) this.log.add("  " + v.status() + " " + e.path + " " + (v.key() == null ? "" : v.key() + " ") + v.message());
				}
			}
			check(entry(crossReport, "options.txt").outcome == Outcome.APPLIED, "older options.txt applied live");
			check(entry(crossReport, "options.txt").notes.stream().anyMatch(n -> n.contains("DataFixer")), "older options upgraded with the DataFixer");
			ctx.runOnClient(mc -> {
				check(mc.options.renderDistance().get() == 10, "cross-version renderDistance = 10 (got " + mc.options.renderDistance().get() + ")");
				check(Math.abs(mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).get() - 0.5) < 1e-6, "cross-version master volume = 0.5");
				check(mc.options.keyJump.saveString().equals("key.keyboard.space"), "cross-version jump key = space");
			});
			this.log.add("Cross-version import verified on the live game");
		}
	}

	private static EntryResult entry(ImportReport r, String path)
	{
		return r.entries.stream().filter(e -> path.equals(e.path)).findFirst()
			.orElseThrow(() -> new AssertionError("no report entry for " + path));
	}

	private static IConfigHandler handler(String modId)
	{
		IConfigHandler h = ((ConfigManagerAccessor) ConfigManager.getInstance()).umcm$getConfigHandlers().get(modId);
		check(h != null, "MaLiLib handler for " + modId);
		return h;
	}

	/** The in-memory value, as the mod itself serializes it. */
	private static boolean malilibValue(String key)
	{
		handler(MALILIB_MOD).save();
		return readJson(MALILIB_FILE).getAsJsonObject("Generic").get(key).getAsBoolean();
	}

	private static Path game(String rel)
	{
		return FabricLoader.getInstance().getGameDir().resolve(rel);
	}

	private static JsonObject readJson(String rel)
	{
		try
		{
			return JsonParser.parseString(Files.readString(game(rel), StandardCharsets.UTF_8)).getAsJsonObject();
		}
		catch (Exception e)
		{
			throw new AssertionError("cannot read " + rel, e);
		}
	}

	private static void writeJson(String rel, JsonObject o)
	{
		try
		{
			Files.writeString(game(rel), Json.GSON.toJson(o), StandardCharsets.UTF_8);
		}
		catch (Exception e)
		{
			throw new AssertionError("cannot write " + rel, e);
		}
	}

	private static void check(boolean ok, String what)
	{
		if (!ok) throw new AssertionError("FAILED: " + what);
	}

	private void writeLog()
	{
		try
		{
			Files.writeString(game("umcm-gametest-result.txt"), String.join("\n", this.log) + "\n", StandardCharsets.UTF_8);
		}
		catch (Exception ignored)
		{
		}
	}
}
