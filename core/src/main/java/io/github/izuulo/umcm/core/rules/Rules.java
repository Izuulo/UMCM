package io.github.izuulo.umcm.core.rules;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.izuulo.umcm.core.model.Category;
import io.github.izuulo.umcm.core.model.ExclusionReason;
import io.github.izuulo.umcm.core.util.Glob;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Data-driven file classification, loaded from {@code /umcm/rules.json}. */
public final class Rules
{
	private final long maxFileSize;
	private final List<String> sensitiveNameContains;
	private final List<Glob> sensitiveGlobs;
	private final List<String> cacheSegmentContains;
	private final List<String> cacheSegments;
	private final List<String> cacheExtensions;
	private final List<Glob> cacheGlobs;
	private final List<Glob> machineGlobs;
	private final List<Glob> worldGlobs;

	private Rules(JsonObject root)
	{
		this.maxFileSize = root.has("maxFileSizeBytes") ? root.get("maxFileSizeBytes").getAsLong() : 4L << 20;
		JsonObject sensitive = obj(root, "sensitive");
		JsonObject cache = obj(root, "cache");
		this.sensitiveNameContains = strings(sensitive, "nameContains");
		this.sensitiveGlobs = globs(sensitive, "globs");
		this.cacheSegmentContains = strings(cache, "segmentContains");
		this.cacheSegments = strings(cache, "segments");
		this.cacheExtensions = strings(cache, "extensions");
		this.cacheGlobs = globs(cache, "globs");
		this.machineGlobs = globs(obj(root, "machineSpecific"), "globs");
		this.worldGlobs = globs(obj(root, "worldData"), "globs");
	}

	public static Rules parse(String json)
	{
		return new Rules(JsonParser.parseString(json).getAsJsonObject());
	}

	public static Rules loadDefault()
	{
		try (InputStream in = Rules.class.getResourceAsStream("/umcm/rules.json"))
		{
			if (in == null) throw new IllegalStateException("Missing /umcm/rules.json");
			return new Rules(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
		}
		catch (IOException e)
		{
			throw new IllegalStateException("Failed to load /umcm/rules.json", e);
		}
	}

	public long maxFileSize()
	{
		return this.maxFileSize;
	}

	/** Classifies a file by its relative path and size. Exclusions take precedence over re-categorization. */
	public Classification classify(String relPath, long size)
	{
		String lower = relPath.toLowerCase(Locale.ROOT);
		String name = lower.substring(lower.lastIndexOf('/') + 1);

		for (String s : this.sensitiveNameContains)
		{
			if (name.contains(s)) return Classification.excluded(ExclusionReason.SENSITIVE, "name contains '" + s + "'");
		}
		for (Glob g : this.sensitiveGlobs)
		{
			if (g.matches(lower)) return Classification.excluded(ExclusionReason.SENSITIVE, "matches " + g);
		}

		String[] segments = lower.split("/");
		for (int i = 0; i < segments.length - 1; i++)
		{
			String seg = segments[i];
			if (this.cacheSegments.contains(seg)) return Classification.excluded(ExclusionReason.CACHE, "in '" + seg + "' directory");
			for (String c : this.cacheSegmentContains)
			{
				if (seg.contains(c)) return Classification.excluded(ExclusionReason.CACHE, "in '" + seg + "' directory");
			}
		}
		for (String c : this.cacheSegmentContains)
		{
			if (name.contains(c)) return Classification.excluded(ExclusionReason.CACHE, "name contains '" + c + "'");
		}
		for (String ext : this.cacheExtensions)
		{
			if (name.endsWith(ext)) return Classification.excluded(ExclusionReason.CACHE, "'" + ext + "' file");
		}
		for (Glob g : this.cacheGlobs)
		{
			if (g.matches(lower)) return Classification.excluded(ExclusionReason.CACHE, "matches " + g);
		}
		if (size > this.maxFileSize)
		{
			return Classification.excluded(ExclusionReason.TOO_LARGE, size + " bytes > " + this.maxFileSize);
		}

		for (Glob g : this.machineGlobs)
		{
			if (g.matches(lower)) return Classification.category(Category.MACHINE_SPECIFIC, "matches " + g);
		}
		for (Glob g : this.worldGlobs)
		{
			if (g.matches(lower)) return Classification.category(Category.WORLD_DATA, "matches " + g);
		}
		return Classification.NONE;
	}

	private static JsonObject obj(JsonObject root, String key)
	{
		JsonElement e = root.get(key);
		return e != null && e.isJsonObject() ? e.getAsJsonObject() : new JsonObject();
	}

	private static List<String> strings(JsonObject o, String key)
	{
		List<String> out = new ArrayList<>();
		JsonElement e = o.get(key);
		if (e instanceof JsonArray arr)
		{
			arr.forEach(v -> out.add(v.getAsString().toLowerCase(Locale.ROOT)));
		}
		return List.copyOf(out);
	}

	private static List<Glob> globs(JsonObject o, String key)
	{
		return strings(o, key).stream().map(Glob::of).toList();
	}
}
