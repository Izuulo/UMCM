package io.github.izuulo.umcm.core;

import io.github.izuulo.umcm.core.discovery.ModMatcher;
import io.github.izuulo.umcm.core.model.Category;
import io.github.izuulo.umcm.core.model.ExclusionReason;
import io.github.izuulo.umcm.core.model.ModInfo;
import io.github.izuulo.umcm.core.rules.Rules;
import io.github.izuulo.umcm.core.util.Glob;
import io.github.izuulo.umcm.core.util.SafePaths;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RulesAndMatchingTest
{
	private final Rules rules = Rules.loadDefault();

	@Test
	void globs()
	{
		assertTrue(Glob.of("config/**/*_dim_*").matches("config/litematica/litematica_New World_dim_minecraft_overworld.json"));
		assertTrue(Glob.of("**/*.key").matches("config/a/b/c.key"));
		assertTrue(Glob.of("**/*.key").matches("x.key"));
		assertFalse(Glob.of("config/*.json").matches("config/a/b.json"));
		assertTrue(Glob.of("config/jei/world/**").matches("config/JEI/world/x/y.ini"));
	}

	@Test
	void classifiesRealWorldFiles()
	{
		// Observed in real instances (see docs/RESEARCH.md)
		assertEquals(ExclusionReason.SENSITIVE, this.rules.classify("config/mcto3d_secrets.json", 10).exclusion());
		assertEquals(ExclusionReason.SENSITIVE, this.rules.classify("config/twitmc/oauth.json", 10).exclusion());
		assertEquals(ExclusionReason.CACHE, this.rules.classify("config/mcef-modern/cache/data.bin", 10).exclusion());
		assertEquals(ExclusionReason.CACHE, this.rules.classify("config/mcef-modern/jcef/libcef.so", 10).exclusion());
		assertEquals(ExclusionReason.CACHE, this.rules.classify("config/schematicpreview_cache.json", 10).exclusion());
		assertEquals(ExclusionReason.TOO_LARGE, this.rules.classify("config/huge.json", 100L << 20).exclusion());
		assertEquals(Category.MACHINE_SPECIFIC, this.rules.classify("config/sodium-fingerprint.json", 10).categoryOverride());
		assertEquals(Category.WORLD_DATA, this.rules.classify("config/jei/world/server/bookmarks.ini", 10).categoryOverride());
		assertEquals(Category.WORLD_DATA, this.rules.classify("config/litematica/litematica_New World_dim_minecraft_overworld.json", 10).categoryOverride());
		var plain = this.rules.classify("config/litematica.json", 10);
		assertNull(plain.exclusion());
		assertNull(plain.categoryOverride());
		assertNull(this.rules.classify("config/MouseTweaks.cfg", 10).exclusion());
	}

	@Test
	void matchesModsByWordBoundaries()
	{
		ModMatcher m = new ModMatcher(List.of(
			ModInfo.of("sodium", "1"), ModInfo.of("sodium-extra", "1"), ModInfo.of("litematica", "1"),
			ModInfo.of("mousetweaks", "1"), ModInfo.of("distanthorizons", "1"), ModInfo.of("dynamic_fps", "1"),
			ModInfo.of("xaerominimap", "1"), ModInfo.of("lithium", "1"), ModInfo.of("iris", "1"),
			new ModInfo("fabric-api", "1", "Fabric API", List.of("fabric"), List.of()),
			new ModInfo("freelook", "1", "Free Look", List.of(), List.of()),
			ModInfo.of("autoclicker", "1"), ModInfo.of("minecraft", "26.4")));
		assertEquals("sodium-extra", m.match("sodium-extra-options.json"));
		assertEquals("sodium", m.match("sodium-options.json"));
		assertEquals("litematica", m.match("litematica.json"));
		assertEquals("litematica", m.match("litematica")); // directory
		assertEquals("mousetweaks", m.match("MouseTweaks.cfg"));
		assertEquals("distanthorizons", m.match("DistantHorizons.toml"));
		assertEquals("dynamic_fps", m.match("dynamic_fps.json"));
		assertEquals("xaerominimap", m.match("xaerominimap_entities.json"));
		assertEquals("iris", m.match("iris-excluded.json"));
		assertEquals("fabric-api", m.match("fabric"));
		assertEquals("freelook", m.match("freeLook.json"));
		assertEquals("autoclicker", m.match("auto-clicker-fabric.json"));
		assertNull(m.match("xaeropatreon.txt"));
		assertNull(m.match("lithiumfoo.json"), "only whole words match");
		assertNull(m.match("minecraft.json"), "vanilla id never claims mod files");
	}

	@Test
	void rejectsUnsafePaths()
	{
		for (String bad : List.of("../evil.txt", "config/../../x", "/etc/passwd", "C:/x", "config\\x.json", "mods/evil.jar",
			"config/evil.jar", "config/run.sh", "saves/world/level.dat", "usercache.json", "config//x", "config/./x", "", "umcm/journal.json"))
		{
			assertNotNull(SafePaths.checkRelative(bad), bad);
		}
		for (String ok : List.of("config/litematica.json", "options.txt", "config/jei/jei-client.ini", "servers.dat", "igcalc_config.properties"))
		{
			assertNull(SafePaths.checkRelative(ok), ok);
		}
	}
}
