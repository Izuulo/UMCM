package io.github.izuulo.umcm.core.adapters;

import java.util.Map;

/** Bridge to the running game for vanilla options; implemented by the Fabric mod, faked in tests. */
public interface VanillaRuntime
{
	/** Upgrades options exported from an older data version, using the game's own DataFixer. */
	Map<String, String> upgrade(Map<String, String> options, int fromDataVersion);

	/**
	 * Loads options.txt into the running game (applying side effects such as resource/language reloads) and
	 * returns the values the game now holds, as it would save them.
	 */
	Map<String, String> reloadAndSnapshot() throws Exception;

	/** Flushes in-memory options to options.txt (called before export so the file is current). */
	void saveToDisk();
}
