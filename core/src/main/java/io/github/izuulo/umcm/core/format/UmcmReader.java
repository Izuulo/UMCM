package io.github.izuulo.umcm.core.format;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import io.github.izuulo.umcm.core.model.ExportEntry;
import io.github.izuulo.umcm.core.model.Manifest;
import io.github.izuulo.umcm.core.util.Hashing;
import io.github.izuulo.umcm.core.util.Json;
import io.github.izuulo.umcm.core.util.SafePaths;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipInputStream;

/**
 * Reads and fully validates a .umcm file before anything is applied. Validation covers the archive, the
 * manifest, the format version, path safety of every entry, payload presence/size/SHA-256, and duplicate
 * targets. Untrusted input is bounded (entry count, per-entry and total uncompressed size).
 */
public final class UmcmReader
{
	static final int MAX_ENTRIES = 20_000;
	static final long MAX_ENTRY_BYTES = 64L << 20;
	static final long MAX_TOTAL_BYTES = 512L << 20;

	private UmcmReader() {}

	public static UmcmArchive read(Path file) throws UmcmFormatException, IOException
	{
		if (!Files.isRegularFile(file)) throw new UmcmFormatException("File not found: " + file.getFileName());
		Map<String, byte[]> contents = new HashMap<>();
		try (InputStream in = Files.newInputStream(file); ZipInputStream zip = new ZipInputStream(in, StandardCharsets.UTF_8))
		{
			long total = 0;
			int count = 0;
			ZipEntry ze;
			while ((ze = zip.getNextEntry()) != null)
			{
				if (++count > MAX_ENTRIES) throw new UmcmFormatException("Too many entries in archive");
				if (ze.isDirectory()) continue;
				byte[] data = readBounded(zip, ze.getName());
				total += data.length;
				if (total > MAX_TOTAL_BYTES) throw new UmcmFormatException("Archive expands to more than " + (MAX_TOTAL_BYTES >> 20) + " MiB");
				if (contents.put(ze.getName(), data) != null) throw new UmcmFormatException("Duplicate archive entry: " + ze.getName());
			}
		}
		catch (ZipException | java.io.EOFException e)
		{
			throw new UmcmFormatException("Not a valid .umcm file (corrupted or not a ZIP archive): " + e.getMessage());
		}
		if (contents.isEmpty()) throw new UmcmFormatException("Not a valid .umcm file (empty or not a ZIP archive)");
		return validate(contents);
	}

	private static byte[] readBounded(InputStream in, String name) throws IOException, UmcmFormatException
	{
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		byte[] buf = new byte[16384];
		long n = 0;
		int r;
		while ((r = in.read(buf)) != -1)
		{
			n += r;
			if (n > MAX_ENTRY_BYTES) throw new UmcmFormatException("Archive entry too large: " + name);
			out.write(buf, 0, r);
		}
		return out.toByteArray();
	}

	static UmcmArchive validate(Map<String, byte[]> contents) throws UmcmFormatException
	{
		byte[] manifestBytes = contents.get(UmcmWriter.MANIFEST);
		if (manifestBytes == null) throw new UmcmFormatException("Missing manifest.json: this is not a UMCM export");

		JsonObject root;
		try
		{
			root = JsonParser.parseString(new String(manifestBytes, StandardCharsets.UTF_8)).getAsJsonObject();
		}
		catch (JsonParseException | IllegalStateException e)
		{
			throw new UmcmFormatException("manifest.json is not valid JSON: " + e.getMessage());
		}
		if (!root.has("format") || !Manifest.FORMAT_ID.equals(root.get("format").getAsString()))
		{
			throw new UmcmFormatException("manifest.json is not a UMCM manifest");
		}
		int version;
		try
		{
			version = root.get("formatVersion").getAsInt();
		}
		catch (RuntimeException e)
		{
			throw new UmcmFormatException("manifest.json has no valid formatVersion");
		}
		if (version < 1) throw new UmcmFormatException("Invalid formatVersion " + version);
		if (version > Manifest.CURRENT_FORMAT_VERSION)
		{
			throw new UmcmFormatException("This export uses format version " + version + ", but this UMCM only understands up to "
				+ Manifest.CURRENT_FORMAT_VERSION + ". Update UMCM to import it.");
		}

		Manifest manifest;
		try
		{
			manifest = Json.GSON.fromJson(root, Manifest.class);
		}
		catch (RuntimeException e)
		{
			throw new UmcmFormatException("manifest.json has an invalid structure: " + e.getMessage());
		}

		List<String> problems = new ArrayList<>();
		List<String> warnings = new ArrayList<>();
		if (manifest.source() == null) problems.add("manifest.json has no 'source' section");
		if (manifest.entries() == null) problems.add("manifest.json has no 'entries'");
		if (!problems.isEmpty()) throw new UmcmFormatException(problems);

		Map<String, byte[]> payloads = new HashMap<>();
		Set<String> ids = new HashSet<>();
		Set<String> targets = new HashSet<>();
		for (ExportEntry e : manifest.entries())
		{
			if (e == null) { problems.add("null entry"); continue; }
			String label = e.id() != null ? e.id() : String.valueOf(e.path());
			if (e.id() == null || e.id().isBlank()) problems.add("Entry without id (" + e.path() + ")");
			else if (!ids.add(e.id())) problems.add("Duplicate entry id: " + e.id());
			if (e.type() == null) problems.add(label + ": missing type");

			String unsafe = SafePaths.checkRelative(e.path());
			if (unsafe != null) problems.add(label + ": unsafe target path '" + e.path() + "' (" + unsafe + ")");
			else if (!targets.add(e.path())) problems.add("Two entries target the same file: " + e.path());

			if (e.payload() == null) { problems.add(label + ": missing payload reference"); continue; }
			byte[] data = contents.get(e.payload());
			if (data == null) { problems.add(label + ": payload '" + e.payload() + "' is missing (incomplete export)"); continue; }
			if (e.sha256() == null || !e.sha256().equalsIgnoreCase(Hashing.sha256(data)))
			{
				problems.add(label + ": content does not match its checksum (corrupted or modified)");
				continue;
			}
			if (e.size() != data.length) warnings.add(label + ": recorded size differs from content size");
			payloads.put(e.payload(), data);
		}
		if (!problems.isEmpty()) throw new UmcmFormatException(problems);
		for (String name : contents.keySet())
		{
			if (!name.equals(UmcmWriter.MANIFEST) && !payloads.containsKey(name)) warnings.add("Ignoring unreferenced archive entry: " + name);
		}
		return new UmcmArchive(manifest, Map.copyOf(payloads), List.copyOf(warnings));
	}
}
