package io.github.izuulo.umcm;

import io.github.izuulo.umcm.adapters.MaLiLibAdapter;
import io.github.izuulo.umcm.api.UmcmAdapterProvider;
import io.github.izuulo.umcm.core.Umcm;
import io.github.izuulo.umcm.core.discovery.AdapterRegistry;
import io.github.izuulo.umcm.core.model.Manifest;
import io.github.izuulo.umcm.core.rules.Rules;
import io.github.izuulo.umcm.runtime.FabricInstance;
import io.github.izuulo.umcm.runtime.MinecraftVanillaRuntime;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

/** Builds the engine for the running game, with all built-in, MaLiLib and third-party adapters. */
public final class UmcmService
{
	private static Rules rules;

	private UmcmService() {}

	public static Umcm create()
	{
		AdapterRegistry adapters = Umcm.builtinAdapters(new MinecraftVanillaRuntime(Minecraft.getInstance()));
		adapters.register(new MaLiLibAdapter());
		for (var c : FabricLoader.getInstance().getEntrypointContainers("umcm", UmcmAdapterProvider.class))
		{
			try
			{
				c.getEntrypoint().registerAdapters(adapters);
			}
			catch (Throwable t)
			{
				Reference.LOGGER.error("Adapter provider from mod '{}' failed; continuing without it", c.getProvider().getMetadata().getId(), t);
			}
		}
		if (rules == null) rules = Rules.loadDefault();
		return new Umcm(FabricInstance.current(), adapters, rules, new Manifest.Generator(Reference.MOD_ID, Reference.MOD_VERSION));
	}
}
