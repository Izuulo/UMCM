package io.github.izuulo.umcm.core.report;

public enum CompatLevel
{
	/** Dedicated adapter: applied live and verified in the running game. */
	FULL,
	/** Config files found and transferred byte-exact; applied on next launch and verified after startup. */
	STANDARD,
	/** Some of the mod's files are excluded (secrets, caches, machine-specific, world data). */
	PARTIAL,
	/** Installed, but no config files were found (many mods have none). */
	NO_CONFIG_FOUND,
	/** In the export but not installed here. */
	MISSING
}
