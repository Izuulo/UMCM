package io.github.izuulo.umcm.core.adapters;

import io.github.izuulo.umcm.core.discovery.ConfigAdapter;
import io.github.izuulo.umcm.core.discovery.DiscoveryContext;
import io.github.izuulo.umcm.core.model.Attribution;
import io.github.izuulo.umcm.core.model.Category;
import io.github.izuulo.umcm.core.util.SafePaths;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Config-like files some mods keep directly in the instance root (e.g. {@code igcalc_config.properties}).
 * Only files whose name matches an <b>installed</b> mod are picked up. Unattributed root files are never
 * swept in, since the root also holds launcher and personal data.
 */
public class RootFilesAdapter implements ConfigAdapter
{
	public static final String ID = "root-files";
	private static final Set<String> EXTENSIONS = Set.of(".json", ".json5", ".toml", ".properties", ".cfg", ".ini", ".txt", ".yml", ".yaml", ".conf");
	private static final Set<String> VANILLA = Set.of("options.txt", "optionsof.txt", "optionsshaders.txt", "servers.dat", "servers.dat_old", "hotbar.nbt");

	@Override
	public String id()
	{
		return ID;
	}

	@Override
	public int priority()
	{
		return 1100;
	}

	@Override
	public void discover(DiscoveryContext ctx) throws IOException
	{
		Path root = ctx.instance().gameDir();
		List<Path> files = new ArrayList<>();
		try (DirectoryStream<Path> ds = Files.newDirectoryStream(root))
		{
			for (Path p : ds)
			{
				if (Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS)) files.add(p);
			}
		}
		files.sort(null);
		for (Path file : files)
		{
			String name = file.getFileName().toString();
			String lower = name.toLowerCase(Locale.ROOT);
			if (VANILLA.contains(lower) || SafePaths.DENIED_FILES.contains(lower)) continue;
			if (lower.startsWith("launcher_") || lower.startsWith("hs_err_") || lower.startsWith("replay_pid")) continue;
			if (EXTENSIONS.stream().noneMatch(lower::endsWith)) continue;
			String owner = ctx.matcher().match(name);
			if (owner != null)
			{
				ctx.addFile(file, owner, Attribution.HEURISTIC, ID, Category.MOD_CONFIG);
			}
		}
	}
}
