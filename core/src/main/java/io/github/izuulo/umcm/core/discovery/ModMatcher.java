package io.github.izuulo.umcm.core.discovery;

import io.github.izuulo.umcm.core.model.ModInfo;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Heuristic attribution of a config file/directory name to an installed mod.
 * <p>
 * The name is split at word boundaries ('-', '_', '.', '+', ' ', and lower→upper camel-case transitions).
 * Every boundary prefix is normalized (lowercase alphanumerics) and looked up among the normalized mod ids,
 * {@code provides} aliases and display names. The longest match wins, so {@code sodium-extra-options}
 * resolves to {@code sodium-extra} rather than {@code sodium}, and only whole words match, so
 * {@code lithium} never claims {@code lithiumfoo}.
 */
public final class ModMatcher
{
	/** Ids that never own config files through name matching. */
	private static final Set<String> IGNORED_IDS = Set.of("minecraft", "java", "fabricloader", "mixinextras", "umcm");
	private static final int MIN_KEY_LENGTH = 3;

	private final Map<String, String> keyToModId = new HashMap<>();

	public ModMatcher(Iterable<ModInfo> mods)
	{
		// Insert ids last so they win over aliases/names on collisions.
		for (ModInfo mod : mods)
		{
			if (IGNORED_IDS.contains(mod.id())) continue;
			put(mod.name(), mod.id());
		}
		for (ModInfo mod : mods)
		{
			if (IGNORED_IDS.contains(mod.id())) continue;
			for (String alias : mod.aliases()) put(alias, mod.id());
		}
		for (ModInfo mod : mods)
		{
			if (IGNORED_IDS.contains(mod.id())) continue;
			put(mod.id(), mod.id());
		}
	}

	private void put(String raw, String modId)
	{
		if (raw == null) return;
		String key = normalize(raw);
		if (key.length() >= MIN_KEY_LENGTH)
		{
			this.keyToModId.put(key, modId);
		}
	}

	public static String normalize(String s)
	{
		StringBuilder sb = new StringBuilder(s.length());
		for (char c : s.toLowerCase(Locale.ROOT).toCharArray())
		{
			if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')) sb.append(c);
		}
		return sb.toString();
	}

	/** @return the owning mod id, or null if nothing matches. */
	public String match(String name)
	{
		String best = null;
		int bestLen = 0;
		for (int end = 1; end <= name.length(); end++)
		{
			if (!isBoundary(name, end)) continue;
			String key = normalize(name.substring(0, end));
			String id = this.keyToModId.get(key);
			if (id != null && key.length() > bestLen)
			{
				best = id;
				bestLen = key.length();
			}
		}
		return best;
	}

	private static boolean isBoundary(String s, int end)
	{
		if (end == s.length()) return true;
		char next = s.charAt(end);
		char prev = s.charAt(end - 1);
		if (next == '-' || next == '_' || next == '.' || next == '+' || next == ' ') return true;
		return Character.isLowerCase(prev) && Character.isUpperCase(next);
	}
}
