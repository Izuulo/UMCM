package io.github.izuulo.umcm.core.util;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import java.util.Objects;

public final class Json
{
	public static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

	private Json() {}

	/**
	 * Semantic JSON comparison: true if both texts parse (leniently: comments, trailing commas, JSON5-ish)
	 * into equal trees. Returns null if either side is not JSON.
	 */
	public static Boolean semanticallyEqual(String a, String b)
	{
		try
		{
			JsonElement ea = JsonParser.parseString(a);
			JsonElement eb = JsonParser.parseString(b);
			return Objects.equals(ea, eb);
		}
		catch (RuntimeException e)
		{
			return null;
		}
	}
}
