package io.github.izuulo.umcm.mixin;

import fi.dy.masa.malilib.config.ConfigManager;
import fi.dy.masa.malilib.config.IConfigHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

/** MaLiLib keeps its per-mod config handlers private; UMCM needs them to reload imported configs live. */
@Mixin(value = ConfigManager.class, remap = false)
public interface ConfigManagerAccessor
{
	@Accessor("configHandlers")
	Map<String, IConfigHandler> umcm$getConfigHandlers();
}
