package io.github.izuulo.umcm.api;

import io.github.izuulo.umcm.core.discovery.AdapterRegistry;

/**
 * Fabric entrypoint {@code "umcm"}: lets other mods contribute {@link io.github.izuulo.umcm.core.discovery.ConfigAdapter}s
 * (for settings that are not plain files, or need a live reload) without UMCM depending on them.
 * <pre>"entrypoints": {"umcm": ["com.example.MyUmcmAdapters"]}</pre>
 */
public interface UmcmAdapterProvider
{
	void registerAdapters(AdapterRegistry registry);
}
