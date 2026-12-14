package io.github.izuulo.umcm.core.format;

import io.github.izuulo.umcm.core.model.Manifest;
import io.github.izuulo.umcm.core.util.Json;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public final class UmcmWriter
{
	public static final String MANIFEST = "manifest.json";

	private UmcmWriter() {}

	/** Writes the archive to a temp file, then moves it into place, so a failed export leaves nothing behind. */
	public static void write(Path out, Manifest manifest, Map<String, byte[]> payloads) throws IOException
	{
		Files.createDirectories(out.toAbsolutePath().getParent());
		Path tmp = Files.createTempFile(out.toAbsolutePath().getParent(), ".umcm-export", ".tmp");
		FileTime time = FileTime.from(Instant.parse(manifest.createdAt()));
		try
		{
			try (OutputStream os = Files.newOutputStream(tmp); ZipOutputStream zip = new ZipOutputStream(os, StandardCharsets.UTF_8))
			{
				zip.setComment("UMCM configuration export - format version " + manifest.formatVersion());
				put(zip, MANIFEST, Json.GSON.toJson(manifest).getBytes(StandardCharsets.UTF_8), time);
				for (var e : new TreeMap<>(payloads).entrySet())
				{
					put(zip, e.getKey(), e.getValue(), time);
				}
			}
			Files.move(tmp, out, StandardCopyOption.REPLACE_EXISTING);
		}
		finally
		{
			Files.deleteIfExists(tmp);
		}
	}

	private static void put(ZipOutputStream zip, String name, byte[] data, FileTime time) throws IOException
	{
		ZipEntry ze = new ZipEntry(name);
		ze.setLastModifiedTime(time);
		zip.putNextEntry(ze);
		zip.write(data);
		zip.closeEntry();
	}
}
