package io.github.izuulo.umcm.core.importing;

import java.util.List;

/**
 * Bytes an adapter wants written for an entry, plus notes for the report (e.g. "skipped 3 keys") and the
 * setting keys being changed (for focused verification; empty = whole file).
 */
public record PreparedWrite(byte[] bytes, List<String> notes, List<String> keys)
{
	public PreparedWrite
	{
		notes = List.copyOf(notes);
		keys = keys == null ? List.of() : List.copyOf(keys);
	}

	public static PreparedWrite of(byte[] bytes)
	{
		return new PreparedWrite(bytes, List.of(), List.of());
	}
}
