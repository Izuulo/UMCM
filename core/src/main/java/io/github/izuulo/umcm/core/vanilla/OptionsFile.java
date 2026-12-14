package io.github.izuulo.umcm.core.vanilla;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Parser/serializer for vanilla {@code options.txt}: one {@code key:value} per line, split at the first
 * ':' (same as {@code Options.OPTION_SPLITTER = Splitter.on(':').limit(2)}). The {@code version} key holds
 * the data version used by Mojang's DataFixer on load.
 */
public final class OptionsFile
{
	public static final String VERSION_KEY = "version";

	private OptionsFile() {}

	public static LinkedHashMap<String, String> parse(String text)
	{
		LinkedHashMap<String, String> map = new LinkedHashMap<>();
		for (String line : text.split("\r?\n"))
		{
			int idx = line.indexOf(':');
			if (idx <= 0) continue; // vanilla skips such lines too
			map.put(line.substring(0, idx), line.substring(idx + 1));
		}
		return map;
	}

	/** Serializes with the version line first, as vanilla does. */
	public static String serialize(int dataVersion, Map<String, String> options)
	{
		StringBuilder sb = new StringBuilder();
		sb.append(VERSION_KEY).append(':').append(dataVersion).append('\n');
		options.forEach((k, v) -> {
			if (!k.equals(VERSION_KEY)) sb.append(k).append(':').append(v).append('\n');
		});
		return sb.toString();
	}

	public static int dataVersion(Map<String, String> options, int fallback)
	{
		try
		{
			String v = options.get(VERSION_KEY);
			return v == null ? fallback : Integer.parseInt(v.trim());
		}
		catch (NumberFormatException e)
		{
			return fallback;
		}
	}
}
