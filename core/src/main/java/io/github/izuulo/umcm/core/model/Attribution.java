package io.github.izuulo.umcm.core.model;

/** How an entry was associated with its owning mod. Ordered from most to least reliable. */
public enum Attribution
{
	/** Minecraft's own files. */
	VANILLA,
	/** A dedicated adapter claimed the file (e.g. MaLiLib's registered config handlers). */
	ADAPTER,
	/** The mod declared the path in its fabric.mod.json ({@code custom.umcm.configFiles}). */
	DECLARED,
	/** File/directory name matched a mod id or name. */
	HEURISTIC,
	/** Not matched to any installed mod. */
	NONE
}
