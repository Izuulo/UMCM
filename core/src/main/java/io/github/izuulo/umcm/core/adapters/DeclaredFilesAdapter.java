package io.github.izuulo.umcm.core.adapters;

import io.github.izuulo.umcm.core.discovery.ConfigAdapter;
import io.github.izuulo.umcm.core.discovery.DiscoveryContext;
import io.github.izuulo.umcm.core.model.Attribution;
import io.github.izuulo.umcm.core.model.Category;
import io.github.izuulo.umcm.core.model.ModInfo;
import io.github.izuulo.umcm.core.util.SafePaths;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Files a mod declares itself via {@code "custom": {"umcm": {"configFiles": ["config/foo.toml", "foo/"]}}}
 * in its fabric.mod.json. Lets mods with non-standard locations opt in without writing code.
 */
public class DeclaredFilesAdapter implements ConfigAdapter
{
	public static final String ID = "declared";

	@Override
	public String id()
	{
		return ID;
	}

	@Override
	public int priority()
	{
		return 80;
	}

	@Override
	public void discover(DiscoveryContext ctx) throws IOException
	{
		Path root = ctx.instance().gameDir();
		for (ModInfo mod : ctx.instance().mods())
		{
			for (String declared : mod.declaredConfigFiles())
			{
				String clean = declared.endsWith("/") ? declared.substring(0, declared.length() - 1) : declared;
				if (SafePaths.checkRelative(clean) != null) continue; // ignore unsafe declarations
				Path p = root.resolve(clean).normalize();
				if (!p.startsWith(root)) continue;
				if (Files.isDirectory(p))
				{
					for (Path f : ctx.walk(p)) ctx.addFile(f, mod.id(), Attribution.DECLARED, ID, Category.MOD_CONFIG);
				}
				else if (Files.isRegularFile(p))
				{
					ctx.addFile(p, mod.id(), Attribution.DECLARED, ID, Category.MOD_CONFIG);
				}
			}
		}
	}
}
