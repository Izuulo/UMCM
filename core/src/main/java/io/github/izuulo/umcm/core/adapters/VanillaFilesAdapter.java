package io.github.izuulo.umcm.core.adapters;

import io.github.izuulo.umcm.core.discovery.ConfigAdapter;
import io.github.izuulo.umcm.core.discovery.DiscoveryContext;
import io.github.izuulo.umcm.core.model.Attribution;
import io.github.izuulo.umcm.core.model.Category;

import java.nio.file.Files;
import java.nio.file.Path;

/** Optional vanilla files: the multiplayer server list and saved creative hotbars. Off by default. */
public class VanillaFilesAdapter implements ConfigAdapter
{
	public static final String ID = "vanilla-files";

	@Override
	public String id()
	{
		return ID;
	}

	@Override
	public int priority()
	{
		return 20;
	}

	@Override
	public void discover(DiscoveryContext ctx)
	{
		add(ctx, "servers.dat", Category.SERVER_LIST);
		add(ctx, "hotbar.nbt", Category.HOTBARS);
	}

	private void add(DiscoveryContext ctx, String name, Category category)
	{
		Path file = ctx.instance().gameDir().resolve(name);
		if (Files.isRegularFile(file))
		{
			ctx.addFile(file, "minecraft", Attribution.VANILLA, ID, category);
		}
	}
}
