package io.github.izuulo.umcm.core.model;

import com.google.gson.JsonObject;

import java.util.List;

/** Top-level description of a .umcm file. See docs/ARCHITECTURE.md for the format. */
public record Manifest(String format, int formatVersion, String name, String createdAt, Generator generator,
					   Source source, List<ModInfo> mods, List<ExportEntry> entries, JsonObject extensions)
{
	public static final String FORMAT_ID = "umcm";
	/** Bumped only for breaking changes. Readers reject newer versions with a clear message. */
	public static final int CURRENT_FORMAT_VERSION = 1;

	public record Generator(String id, String version) {}

	public record Loader(String id, String version) {}

	public record Source(String minecraftVersion, int dataVersion, Loader loader) {}
}
