package io.github.izuulo.umcm.core.adapters;

import io.github.izuulo.umcm.core.discovery.ConfigAdapter;
import io.github.izuulo.umcm.core.discovery.DiscoveryContext;
import io.github.izuulo.umcm.core.model.Attribution;
import io.github.izuulo.umcm.core.model.Category;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Everything under {@code config/} (and Forge-style {@code defaultconfigs/}) that no other adapter claimed.
 * Files are transferred byte-for-byte, whatever their format (JSON, JSON5, TOML, properties, cfg, ini…),
 * and applied on the next launch, before mods read them. Ownership comes from the first path segment.
 */
public class GenericConfigAdapter implements ConfigAdapter
{
	public static final String ID = "generic";

	@Override
	public String id()
	{
		return ID;
	}

	@Override
	public int priority()
	{
		return 1000;
	}

	@Override
	public void discover(DiscoveryContext ctx) throws IOException
	{
		for (String dirName : new String[] {"config", "defaultconfigs"})
		{
			Path dir = ctx.instance().gameDir().resolve(dirName);
			for (Path file : ctx.walk(dir))
			{
				String first = dir.relativize(file).getName(0).toString();
				String owner = ctx.matcher().match(first);
				if (owner != null)
				{
					ctx.addFile(file, owner, Attribution.HEURISTIC, ID, Category.MOD_CONFIG);
				}
				else
				{
					ctx.addFile(file, null, Attribution.NONE, ID, Category.UNATTRIBUTED);
				}
			}
		}
	}
}
