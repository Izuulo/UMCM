package io.github.izuulo.umcm.core.model;

import java.util.List;

/**
 * An installed (or exported) mod.
 *
 * @param aliases other ids the mod provides ({@code provides} in fabric.mod.json); may be empty
 * @param declaredConfigFiles paths (relative to the game dir, '/' separated; a trailing '/' marks a
 *        directory) the mod declares through {@code custom.umcm.configFiles}; may be empty
 */
public record ModInfo(String id, String version, String name, List<String> aliases, List<String> declaredConfigFiles)
{
	public ModInfo
	{
		aliases = aliases == null ? List.of() : List.copyOf(aliases);
		declaredConfigFiles = declaredConfigFiles == null ? List.of() : List.copyOf(declaredConfigFiles);
	}

	public static ModInfo of(String id, String version)
	{
		return new ModInfo(id, version, id, List.of(), List.of());
	}
}
