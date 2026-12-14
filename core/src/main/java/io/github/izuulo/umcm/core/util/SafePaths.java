package io.github.izuulo.umcm.core.util;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/**
 * Validation of relative paths coming from (untrusted) export files. Every path that UMCM writes goes
 * through {@link #resolveForWrite}: it must be a clean forward-slash relative path, must stay inside the
 * game directory (also after resolving symlinks), and must not target code or world/launcher data.
 */
public final class SafePaths
{
	/** Top-level directories UMCM never writes into. */
	private static final List<String> DENIED_ROOTS = List.of(
		"mods/", "saves/", "logs/", "crash-reports/", "screenshots/", "resourcepacks/", "shaderpacks/",
		"texturepacks/", "versions/", "libraries/", "assets/", "natives/", "umcm/", ".fabric/", "debug/",
		"downloads/", "server-resource-packs/", "schematics/", "coremods/"
	);
	/** File extensions UMCM never writes anywhere (code / executables). */
	private static final List<String> DENIED_EXTENSIONS = List.of(
		".jar", ".class", ".exe", ".dll", ".so", ".dylib", ".jnilib", ".sh", ".bat", ".cmd", ".ps1",
		".command", ".app", ".msi", ".vbs", ".js", ".py"
	);
	/** Files with account, personal or launcher data. Never exported, never written. */
	public static final List<String> DENIED_FILES = List.of(
		"usercache.json", "usernamecache.json", "realms_persistence.json", "command_history.txt",
		"launcher_profiles.json", "launcher_profiles_microsoft_store.json", "launcher_accounts.json",
		"launcher_accounts_microsoft_store.json", "launcher_msa_credentials.bin",
		"launcher_msa_credentials_microsoft_store.bin", "launcher_settings.json", "clientid.txt", "clientid_v2.txt",
		"accounts.json", "instance.cfg", "mmc-pack.json"
	);

	private SafePaths() {}

	/** Returns null if valid, else a human-readable reason. */
	public static String checkRelative(String rel)
	{
		if (rel == null || rel.isEmpty()) return "empty path";
		if (rel.indexOf('\0') >= 0) return "contains NUL";
		if (rel.indexOf('\\') >= 0) return "contains backslash";
		if (rel.startsWith("/")) return "absolute path";
		if (rel.length() >= 2 && rel.charAt(1) == ':') return "drive-qualified path";
		if (rel.endsWith("/")) return "directory path";
		for (String seg : rel.split("/", -1))
		{
			if (seg.isEmpty()) return "empty path segment";
			if (seg.equals(".") || seg.equals("..")) return "relative segment '" + seg + "'";
		}
		String lower = rel.toLowerCase(Locale.ROOT);
		for (String root : DENIED_ROOTS)
		{
			if (lower.startsWith(root)) return "protected directory '" + root + "'";
		}
		for (String ext : DENIED_EXTENSIONS)
		{
			if (lower.endsWith(ext)) return "executable/code file type '" + ext + "'";
		}
		String name = lower.substring(lower.lastIndexOf('/') + 1);
		if (DENIED_FILES.contains(name)) return "account/launcher/personal data file";
		return null;
	}

	/**
	 * Resolves a validated relative path against the game dir for writing. Throws if the path is invalid
	 * or escapes the game directory through symlinks.
	 */
	public static Path resolveForWrite(Path gameDir, String rel) throws IOException
	{
		String problem = checkRelative(rel);
		if (problem != null)
		{
			throw new IOException("Refusing unsafe path '" + rel + "': " + problem);
		}
		Path root = gameDir.toAbsolutePath().normalize();
		Path target = root.resolve(rel).normalize();
		if (!target.startsWith(root))
		{
			throw new IOException("Refusing path outside the game directory: " + rel);
		}
		// Walk up to the nearest existing ancestor and check its real location (defeats symlink escapes).
		Path realRoot = Files.exists(root) ? root.toRealPath() : root;
		Path probe = target;
		while (probe != null && !Files.exists(probe, LinkOption.NOFOLLOW_LINKS))
		{
			probe = probe.getParent();
		}
		if (probe != null && !probe.toRealPath().startsWith(realRoot))
		{
			throw new IOException("Refusing path that resolves outside the game directory: " + rel);
		}
		if (Files.isSymbolicLink(target))
		{
			throw new IOException("Refusing to overwrite symbolic link: " + rel);
		}
		return target;
	}

	public static String toRel(Path gameDir, Path file)
	{
		return gameDir.toAbsolutePath().normalize().relativize(file.toAbsolutePath().normalize()).toString()
			.replace('\\', '/');
	}
}
