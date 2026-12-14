package io.github.izuulo.umcm;

import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class Reference
{
	public static final String MOD_ID = "umcm";
	public static final String MOD_NAME = "Universal Config Manager";
	public static final String MOD_VERSION = FabricLoader.getInstance().getModContainer(MOD_ID)
		.map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("dev");
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_NAME);

	private Reference() {}
}
