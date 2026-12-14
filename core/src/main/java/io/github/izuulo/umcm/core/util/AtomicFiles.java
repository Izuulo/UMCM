package io.github.izuulo.umcm.core.util;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

public final class AtomicFiles
{
	private AtomicFiles() {}

	/** Writes to a temp sibling, then atomically moves it into place (falls back to a plain replace). */
	public static void write(Path target, byte[] data) throws IOException
	{
		Path parent = target.toAbsolutePath().getParent();
		Files.createDirectories(parent);
		Path tmp = Files.createTempFile(parent, "." + target.getFileName() + ".", ".umcm-tmp");
		try
		{
			Files.write(tmp, data);
			try
			{
				Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			}
			catch (AtomicMoveNotSupportedException e)
			{
				Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
			}
		}
		finally
		{
			Files.deleteIfExists(tmp);
		}
	}

	public static void writeString(Path target, String text) throws IOException
	{
		write(target, text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
	}
}
