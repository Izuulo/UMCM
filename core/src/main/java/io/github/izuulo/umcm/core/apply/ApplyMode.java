package io.github.izuulo.umcm.core.apply;

public enum ApplyMode
{
	/** Written now and reloaded into the running game by its adapter, then verified. */
	LIVE,
	/** Staged now; written on the next launch before mods read their configs, then verified. Restart required. */
	NEXT_LAUNCH
}
