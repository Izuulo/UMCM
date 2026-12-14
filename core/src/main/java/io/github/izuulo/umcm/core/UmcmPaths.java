package io.github.izuulo.umcm.core;

import java.nio.file.Path;

/** UMCM's own data directory layout: {@code <gameDir>/umcm/}. */
public record UmcmPaths(Path gameDir)
{
	public UmcmPaths
	{
		gameDir = gameDir.toAbsolutePath().normalize();
	}

	public Path root()
	{
		return this.gameDir.resolve("umcm");
	}

	public Path exports()
	{
		return this.root().resolve("exports");
	}

	public Path backups()
	{
		return this.root().resolve("backups");
	}

	public Path pending()
	{
		return this.root().resolve("pending");
	}

	public Path reports()
	{
		return this.root().resolve("reports");
	}

	public Path journal()
	{
		return this.root().resolve("journal.json");
	}
}
