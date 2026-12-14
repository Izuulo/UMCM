package io.github.izuulo.umcm.core.model;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Describes the Minecraft instance UMCM is running in (or exporting from). */
public record InstanceInfo(Path gameDir, String minecraftVersion, int dataVersion, String loaderId,
						   String loaderVersion, List<ModInfo> mods)
{
	public InstanceInfo
	{
		gameDir = gameDir.toAbsolutePath().normalize();
		mods = List.copyOf(mods);
	}

	public Map<String, ModInfo> modsById()
	{
		return this.mods.stream().collect(Collectors.toMap(ModInfo::id, Function.identity(), (a, b) -> a));
	}

	public Optional<ModInfo> mod(String id)
	{
		return this.mods.stream().filter(m -> m.id().equals(id)).findFirst();
	}

	public Path configDir()
	{
		return this.gameDir.resolve("config");
	}
}
