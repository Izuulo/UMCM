package io.github.izuulo.umcm.core;

import io.github.izuulo.umcm.core.apply.Verification;
import io.github.izuulo.umcm.core.discovery.DiscoveryResult;
import io.github.izuulo.umcm.core.export.ExportOptions;
import io.github.izuulo.umcm.core.export.ExportResult;
import io.github.izuulo.umcm.core.format.UmcmArchive;
import io.github.izuulo.umcm.core.importing.ImportOptions;
import io.github.izuulo.umcm.core.importing.ImportPlan;
import io.github.izuulo.umcm.core.importing.PendingApplier;
import io.github.izuulo.umcm.core.model.Attribution;
import io.github.izuulo.umcm.core.model.Category;
import io.github.izuulo.umcm.core.model.ExclusionReason;
import io.github.izuulo.umcm.core.model.ExportEntry;
import io.github.izuulo.umcm.core.model.ModInfo;
import io.github.izuulo.umcm.core.report.CompatLevel;
import io.github.izuulo.umcm.core.report.CompatibilityAnalyzer;
import io.github.izuulo.umcm.core.report.EntryResult;
import io.github.izuulo.umcm.core.report.ImportReport;
import io.github.izuulo.umcm.core.report.ModCompat;
import io.github.izuulo.umcm.core.report.Outcome;
import io.github.izuulo.umcm.core.vanilla.OptionsFile;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** End-to-end export → import between two fake instances, without a running game (all NEXT_LAUNCH). */
class PipelineTest
{
	@TempDir Path tmp;
	TestInstance a;
	TestInstance b;

	static final String OPTIONS_A = """
		version:5136
		renderDistance:16
		guiScale:3
		fullscreen:true
		overrideWidth:2560
		soundDevice:"Some USB Headset"
		lastServer:secret.example.net
		soundCategory_master:0.42
		key_key.jump:key.keyboard.space
		key_key.blueprints.open:key.keyboard.m
		lang:de_de
		""";

	static final String OPTIONS_B = """
		version:5136
		renderDistance:8
		guiScale:2
		fullscreen:false
		overrideWidth:0
		soundDevice:""
		lastServer:mine.example.org
		soundCategory_master:1.0
		key_key.jump:key.keyboard.space
		lang:en_us
		""";

	@BeforeEach
	void setUp() throws Exception
	{
		this.a = new TestInstance(Files.createDirectories(this.tmp.resolve("a")))
			.mod("blueprints", "0.30.0").mod("sodium", "0.9.4").mod("sodium-extra", "0.8.3").mod("mousetweaks", "2.29")
			.mod("jei", "26.1").mod("mcto3d", "0.2.1").mod("igcalc", "1.0")
			.mod(new ModInfo("weirdmod", "1.0", "Weird Mod", List.of(), List.of("weird/settings.yml")))
			.file("options.txt", OPTIONS_A)
			.file("config/blueprints.json", "{\"Generic\": {\"x\": 1}}")
			.file("config/sodium-options.json", "{\"quality\": {\"weather\": \"FAST\"}}")
			.file("config/sodium-extra-options.json", "{\"a\": true}")
			.file("config/sodium-fingerprint.json", "{\"hw\": \"abc\"}")
			.file("config/MouseTweaks.cfg", "RMBTweak=1\n")
			.file("config/jei/jei-client.ini", "[a]\nb=c\n")
			.file("config/jei/world/server/bookmarks.ini", "x")
			.file("config/mcto3d_secrets.json", "{\"apiKey\": \"hunter2\"}")
			.file("config/mcef-modern/cache/blob.bin", "cache")
			.file("config/xaeropatreon.txt", "unattributed")
			.file("igcalc_config.properties", "a=b\n")
			.file("weird/settings.yml", "w: 1\n")
			.file("usercache.json", "[]")
			.file("servers.dat", "nbt");
		this.b = new TestInstance(Files.createDirectories(this.tmp.resolve("b")))
			.mod("blueprints", "0.30.0").mod("sodium", "0.9.5").mod("mousetweaks", "2.29").mod("jei", "26.1")
			.mod("igcalc", "1.0").mod("extramod", "1.0")
			.mod(new ModInfo("weirdmod", "1.0", "Weird Mod", List.of(), List.of("weird/settings.yml")))
			.file("options.txt", OPTIONS_B)
			.file("config/blueprints.json", "{\"Generic\": {\"x\": 0}}")
			.file("config/extramod.toml", "keep = true\n");
	}

	private ExportResult exportA(ExportOptions opts) throws Exception
	{
		Umcm umcm = this.a.umcm();
		return umcm.export(umcm.discover(), opts);
	}

	@Test
	void discoveryClassifiesAndAttributes() throws Exception
	{
		DiscoveryResult d = this.a.umcm().discover();
		Map<String, ExportEntry> byPath = d.entries().stream().collect(java.util.stream.Collectors.toMap(ExportEntry::path, e -> e));

		assertEquals(Category.VANILLA_OPTIONS, byPath.get("options.txt").category());
		assertEquals("sodium-extra", byPath.get("config/sodium-extra-options.json").owner());
		assertEquals("mousetweaks", byPath.get("config/MouseTweaks.cfg").owner());
		assertEquals(Category.MACHINE_SPECIFIC, byPath.get("config/sodium-fingerprint.json").category());
		assertEquals(Category.WORLD_DATA, byPath.get("config/jei/world/server/bookmarks.ini").category());
		assertEquals(Category.UNATTRIBUTED, byPath.get("config/xaeropatreon.txt").category());
		assertNull(byPath.get("config/xaeropatreon.txt").owner());
		assertEquals("igcalc", byPath.get("igcalc_config.properties").owner());
		assertEquals(Attribution.DECLARED, byPath.get("weird/settings.yml").attribution());
		assertEquals(Category.SERVER_LIST, byPath.get("servers.dat").category());
		assertFalse(byPath.containsKey("usercache.json"), "personal data never discovered");

		assertTrue(d.exclusions().stream().anyMatch(x -> x.path().equals("config/mcto3d_secrets.json") && x.reason() == ExclusionReason.SENSITIVE));
		assertTrue(d.exclusions().stream().anyMatch(x -> x.path().equals("config/mcef-modern/cache/blob.bin") && x.reason() == ExclusionReason.CACHE));

		List<ModCompat> compat = CompatibilityAnalyzer.forInstance(d, this.a.umcm().adapters());
		ModCompat mcto3d = compat.stream().filter(c -> c.modId().equals("mcto3d")).findFirst().orElseThrow();
		assertEquals(CompatLevel.PARTIAL, mcto3d.level(), "secret file excluded → partial");
	}

	@Test
	void exportNeverContainsSecretsOrInstanceState() throws Exception
	{
		ExportResult r = exportA(ExportOptions.defaults("My Setup"));
		assertEquals("My Setup.umcm", r.file().getFileName().toString());
		UmcmArchive arch = this.a.umcm().read(r.file());
		for (byte[] payload : arch.payloads().values())
		{
			String s = new String(payload);
			assertFalse(s.contains("hunter2"));
			assertFalse(s.contains("secret.example.net"), "lastServer is instance state");
		}
		assertTrue(arch.manifest().entries().stream().noneMatch(e -> e.category() == Category.SERVER_LIST), "optional category off by default");
		assertEquals(5136, arch.manifest().source().dataVersion());

		// A second export with the same name never overwrites the first
		ExportResult r2 = exportA(ExportOptions.defaults("My Setup"));
		assertEquals("My Setup-2.umcm", r2.file().getFileName().toString());
	}

	@Test
	void roundTripIntoDifferentInstance() throws Exception
	{
		ExportResult exp = exportA(ExportOptions.defaults("x"));
		Umcm umcmB = this.b.umcm();
		UmcmArchive arch = umcmB.read(exp.file());
		ImportPlan plan = umcmB.plan(arch, ImportOptions.defaults());

		assertTrue(plan.requiresRestart());
		assertEquals(ImportPlan.VersionRelation.SAME, plan.minecraftVersion());
		Map<String, ImportPlan.PlannedEntry> byPath = plan.entries().stream()
			.collect(java.util.stream.Collectors.toMap(p -> p.entry().path(), p -> p));
		assertEquals(ImportPlan.Action.SKIP, byPath.get("config/sodium-extra-options.json").action(), "mod missing in B");
		assertTrue(byPath.get("config/sodium-options.json").warnings().stream().anyMatch(w -> w.contains("0.9.4")), "version mismatch flagged");
		assertEquals(ImportPlan.Presence.MISSING, plan.mods().stream().filter(m -> m.modId().equals("sodium-extra")).findFirst().orElseThrow().presence());
		assertEquals(ImportPlan.Presence.ONLY_HERE, plan.mods().stream().filter(m -> m.modId().equals("extramod")).findFirst().orElseThrow().presence());

		ImportReport report = umcmB.execute(plan, 10);
		assertEquals("pending_restart", report.status);
		// Nothing changed yet: generic configs wait for the next launch
		assertEquals("{\"Generic\": {\"x\": 0}}", this.b.read("config/blueprints.json"));

		// --- simulated restart ---
		PendingApplier.StartupResult sr = PendingApplier.onStartup(this.b.paths());
		assertTrue(sr.report().isPresent());
		assertEquals("{\"Generic\": {\"x\": 1}}", this.b.read("config/blueprints.json"));
		assertEquals("RMBTweak=1\n", this.b.read("config/MouseTweaks.cfg"));
		assertEquals("[a]\nb=c\n", this.b.read("config/jei/jei-client.ini"));
		assertEquals("a=b\n", this.b.read("igcalc_config.properties"));
		assertEquals("w: 1\n", this.b.read("weird/settings.yml"));
		assertEquals("unattributed", this.b.read("config/xaeropatreon.txt"));
		assertFalse(this.b.exists("config/sodium-extra-options.json"), "missing mod's file not written");
		assertFalse(this.b.exists("config/sodium-fingerprint.json"), "machine-specific not imported by default");
		assertFalse(this.b.exists("config/jei/world/server/bookmarks.ini"), "world data not imported by default");
		assertEquals("keep = true\n", this.b.read("config/extramod.toml"), "unrelated files untouched");

		// Vanilla: portable keys transferred, machine-specific + instance state kept from B
		Map<String, String> opts = OptionsFile.parse(this.b.read("options.txt"));
		assertEquals("16", opts.get("renderDistance"));
		assertEquals("3", opts.get("guiScale"));
		assertEquals("0.42", opts.get("soundCategory_master"));
		assertEquals("de_de", opts.get("lang"));
		assertEquals("key.keyboard.m", opts.get("key_key.blueprints.open"));
		assertEquals("false", opts.get("fullscreen"));
		assertEquals("0", opts.get("overrideWidth"));
		assertEquals("\"\"", opts.get("soundDevice"));
		assertEquals("mine.example.org", opts.get("lastServer"));
		assertEquals("5136", opts.get("version"));

		// --- after mods started: verification ---
		this.b.file("config/MouseTweaks.cfg", "RMBTweak=0\n");                   // mod rejected a value
		this.b.file("config/blueprints.json", "{\n  \"Generic\": {\n    \"x\": 1\n  }\n}"); // reformatted only
		ImportReport verified = PendingApplier.verifyAfterStartup(this.b.paths()).orElseThrow();
		assertEquals("completed", verified.status);
		assertEquals(Verification.Status.VERIFIED, status(verified, "config/blueprints.json"));
		assertEquals(Verification.Status.ADJUSTED, status(verified, "config/MouseTweaks.cfg"));
		assertEquals(Verification.Status.VERIFIED, status(verified, "config/jei/jei-client.ini"));
		assertTrue(PendingApplier.verifyAfterStartup(this.b.paths()).isEmpty(), "verification runs once");
	}

	@Test
	void importIntoIdenticalInstanceIsUnchanged() throws Exception
	{
		ExportResult exp = exportA(ExportOptions.defaults("x"));
		Umcm umcm = this.a.umcm();
		ImportPlan plan = umcm.plan(umcm.read(exp.file()), ImportOptions.defaults());
		assertEquals(0, plan.entries().stream().filter(p -> p.action() == ImportPlan.Action.APPLY && !p.entry().type().equals(ExportEntry.TYPE_VANILLA_OPTIONS)).count());
		ImportReport report = umcm.execute(plan, 10);
		assertTrue(report.entries.stream().allMatch(e -> e.outcome == Outcome.UNCHANGED || e.outcome == Outcome.SKIPPED), report.entries.toString());
		assertEquals("completed", report.status);
		assertTrue(new io.github.izuulo.umcm.core.apply.PendingStore(this.a.paths()).read().isEmpty());
	}

	@Test
	void optionalCategoriesAndMissingModsCanBeIncluded() throws Exception
	{
		ExportOptions all = new ExportOptions("all", java.util.EnumSet.allOf(Category.class), java.util.Set.of());
		ExportResult exp = exportA(all);
		Umcm umcmB = this.b.umcm();
		ImportOptions opts = ImportOptions.defaults().withCategories(java.util.EnumSet.allOf(Category.class))
			.withFilesOfMissingMods(true).withMachineSpecificOptions(true);
		umcmB.execute(umcmB.plan(umcmB.read(exp.file()), opts), 10);
		PendingApplier.onStartup(this.b.paths());
		assertTrue(this.b.exists("config/sodium-extra-options.json"));
		assertTrue(this.b.exists("config/sodium-fingerprint.json"));
		assertTrue(this.b.exists("config/jei/world/server/bookmarks.ini"));
		assertEquals("nbt", this.b.read("servers.dat"));
		Map<String, String> o = OptionsFile.parse(this.b.read("options.txt"));
		assertEquals("true", o.get("fullscreen"));
		assertEquals("\"Some USB Headset\"", o.get("soundDevice"));
		assertEquals("mine.example.org", o.get("lastServer"), "instance state is never transferred");
	}

	@Test
	void optionGroupsSelectVanillaSubsets() throws Exception
	{
		ExportResult exp = exportA(ExportOptions.defaults("x"));
		Umcm umcmB = this.b.umcm();
		ImportOptions opts = ImportOptions.defaults().withOptionGroups(java.util.EnumSet.of(io.github.izuulo.umcm.core.vanilla.OptionGroup.AUDIO));
		umcmB.execute(umcmB.plan(umcmB.read(exp.file()), opts), 10);
		PendingApplier.onStartup(this.b.paths());
		Map<String, String> o = OptionsFile.parse(this.b.read("options.txt"));
		assertEquals("0.42", o.get("soundCategory_master"));
		assertEquals("8", o.get("renderDistance"), "video group not selected");
		assertEquals("en_us", o.get("lang"));
	}

	private static Verification.Status status(ImportReport r, String path)
	{
		EntryResult e = r.entries.stream().filter(x -> path.equals(x.path)).findFirst().orElseThrow();
		assertEquals(Outcome.APPLIED, e.outcome, path);
		return e.verifications.getLast().status();
	}
}
