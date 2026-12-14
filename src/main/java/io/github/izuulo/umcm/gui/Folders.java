package io.github.izuulo.umcm.gui;

import fi.dy.masa.malilib.util.file_ops.FileOpener;
import io.github.izuulo.umcm.Reference;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

final class Folders
{
	private Folders() {}

	/** Opens a folder inside the game directory in the OS file manager (MaLiLib's sandbox-aware opener). */
	static void open(Path dir)
	{
		try
		{
			Files.createDirectories(dir);
		}
		catch (IOException e)
		{
			Reference.LOGGER.warn("Could not create {}", dir, e);
		}
		new FileOpener(FabricLoader.getInstance().getGameDir()).openPath(dir);
	}
}
