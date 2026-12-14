package io.github.izuulo.umcm.runtime;

import io.github.izuulo.umcm.core.adapters.VanillaRuntime;
import io.github.izuulo.umcm.core.vanilla.OptionsFile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.datafix.DataFixTypes;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Applies vanilla options to the running game. Must be called on the render thread.
 * <p>
 * {@code Options.load()} re-reads options.txt; while the game runs, every changed {@code OptionInstance}
 * fires its update callback (GUI scale resize, volumes, render distance, …) and keybinds are re-resolved.
 * Language and resource packs are plain fields and are applied the way vanilla's own screens do it.
 */
public final class MinecraftVanillaRuntime implements VanillaRuntime
{
	private final Minecraft mc;

	public MinecraftVanillaRuntime(Minecraft mc)
	{
		this.mc = mc;
	}

	@Override
	public Map<String, String> upgrade(Map<String, String> options, int fromDataVersion)
	{
		CompoundTag tag = new CompoundTag();
		options.forEach(tag::putString);
		CompoundTag fixed = DataFixTypes.OPTIONS.updateToCurrentVersion(this.mc.getFixerUpper(), tag, fromDataVersion);
		Map<String, String> out = new LinkedHashMap<>();
		for (String key : fixed.keySet())
		{
			fixed.getString(key).ifPresent(v -> out.put(key, v));
		}
		return out;
	}

	@Override
	public Map<String, String> reloadAndSnapshot() throws Exception
	{
		Options options = this.mc.options;
		String oldLang = options.languageCode;
		List<String> oldPacks = new ArrayList<>(options.resourcePacks);

		options.load();

		boolean reload = false;
		if (!Objects.equals(oldLang, options.languageCode))
		{
			this.mc.getLanguageManager().setSelected(options.languageCode);
			reload = true;
		}
		if (!oldPacks.equals(options.resourcePacks))
		{
			this.mc.getResourcePackRepository().reload();
			options.loadSelectedResourcePacks(this.mc.getResourcePackRepository());
			reload = true;
		}
		if (reload)
		{
			this.mc.reloadResourcePacks();
		}

		// What the game now holds, serialized exactly as it would save it.
		options.save();
		return OptionsFile.parse(Files.readString(options.getFile().toPath(), StandardCharsets.UTF_8));
	}

	@Override
	public void saveToDisk()
	{
		this.mc.options.save();
	}
}
