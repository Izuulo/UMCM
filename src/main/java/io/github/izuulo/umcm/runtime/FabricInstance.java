package io.github.izuulo.umcm.runtime;

import io.github.izuulo.umcm.core.model.InstanceInfo;
import io.github.izuulo.umcm.core.model.ModInfo;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.CustomValue;
import net.fabricmc.loader.api.metadata.ModMetadata;
import net.minecraft.SharedConstants;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/** Builds {@link InstanceInfo} from Fabric Loader's view of the running instance. */
public final class FabricInstance
{
	/** Platform pieces already described by the manifest's "source" section. */
	private static final Set<String> PLATFORM = Set.of("java", "minecraft", "fabricloader", "mixinextras");

	private FabricInstance() {}

	public static InstanceInfo current()
	{
		FabricLoader loader = FabricLoader.getInstance();
		List<ModInfo> mods = new ArrayList<>();
		for (ModContainer c : loader.getAllMods())
		{
			// Jar-in-jar libraries are implementation details of their parent mod.
			if (c.getContainingMod().isPresent()) continue;
			ModMetadata m = c.getMetadata();
			if (PLATFORM.contains(m.getId()) || "builtin".equals(m.getType())) continue;
			mods.add(new ModInfo(m.getId(), m.getVersion().getFriendlyString(), m.getName(),
				List.copyOf(m.getProvides()), declaredConfigFiles(m)));
		}
		mods.sort(Comparator.comparing(ModInfo::id));
		String loaderVersion = loader.getModContainer("fabricloader").map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("?");
		return new InstanceInfo(loader.getGameDir(), SharedConstants.getCurrentVersion().name(),
			SharedConstants.getCurrentVersion().dataVersion().version(), "fabric", loaderVersion, mods);
	}

	/** {@code "custom": {"umcm": {"configFiles": ["config/foo.toml", "foo/"]}}} */
	private static List<String> declaredConfigFiles(ModMetadata m)
	{
		List<String> out = new ArrayList<>();
		try
		{
			CustomValue v = m.getCustomValue("umcm");
			if (v != null && v.getType() == CustomValue.CvType.OBJECT)
			{
				CustomValue files = v.getAsObject().get("configFiles");
				if (files != null && files.getType() == CustomValue.CvType.ARRAY)
				{
					for (CustomValue f : files.getAsArray())
					{
						if (f.getType() == CustomValue.CvType.STRING) out.add(f.getAsString());
					}
				}
			}
		}
		catch (RuntimeException ignored)
		{
			// A malformed declaration must not break discovery for everything else.
		}
		return out;
	}
}
