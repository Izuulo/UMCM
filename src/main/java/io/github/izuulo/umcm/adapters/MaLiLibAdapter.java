package io.github.izuulo.umcm.adapters;

import fi.dy.masa.malilib.config.ConfigManager;
import fi.dy.masa.malilib.config.IConfigHandler;
import fi.dy.masa.malilib.event.InputEventHandler;
import io.github.izuulo.umcm.core.apply.ApplyMode;
import io.github.izuulo.umcm.core.apply.Verification;
import io.github.izuulo.umcm.core.apply.WriteOp;
import io.github.izuulo.umcm.core.discovery.ConfigAdapter;
import io.github.izuulo.umcm.core.discovery.DiscoveryContext;
import io.github.izuulo.umcm.core.model.Attribution;
import io.github.izuulo.umcm.core.model.Category;
import io.github.izuulo.umcm.core.model.ExportEntry;
import io.github.izuulo.umcm.core.model.InstanceInfo;
import io.github.izuulo.umcm.core.util.Json;
import io.github.izuulo.umcm.mixin.ConfigManagerAccessor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Mods built on MaLiLib (Litematica, Tweakeroo, MiniHUD, Item Scroller, …) register an {@link IConfigHandler}
 * and store their settings in {@code config/<modid>.json}. They also save their in-memory values back on world
 * exit, so a file written behind their back would be overwritten. This adapter therefore applies those files
 * live: write, then {@code handler.load()}; and verifies by {@code handler.save()} + semantic JSON comparison.
 * Per-world data in {@code config/<modid>/} is claimed as optional world data.
 */
public class MaLiLibAdapter implements ConfigAdapter
{
	public static final String ID = "malilib";

	@Override
	public String id()
	{
		return ID;
	}

	@Override
	public int priority()
	{
		return 50;
	}

	static Map<String, IConfigHandler> handlers()
	{
		return new TreeMap<>(((ConfigManagerAccessor) ConfigManager.getInstance()).umcm$getConfigHandlers());
	}

	static String mainFile(String modId)
	{
		return "config/" + modId + ".json";
	}

	@Override
	public void discover(DiscoveryContext ctx) throws IOException
	{
		Path gameDir = ctx.instance().gameDir();
		for (String modId : handlers().keySet())
		{
			if (ctx.instance().mod(modId).isEmpty()) continue;
			Path main = gameDir.resolve(mainFile(modId));
			if (Files.isRegularFile(main))
			{
				ctx.addFile(main, modId, Attribution.ADAPTER, ID, Category.MOD_CONFIG);
			}
			for (Path f : ctx.walk(gameDir.resolve("config").resolve(modId)))
			{
				ctx.addFile(f, modId, Attribution.ADAPTER, ID, Category.WORLD_DATA);
			}
		}
	}

	@Override
	public boolean canImport(ExportEntry entry, InstanceInfo instance)
	{
		return ExportEntry.TYPE_FILE.equals(entry.type()) && entry.owner() != null
			&& handlers().containsKey(entry.owner()) && instance.mod(entry.owner()).isPresent();
	}

	@Override
	public ApplyMode applyMode(ExportEntry entry, InstanceInfo instance)
	{
		return entry.path().equals(mainFile(entry.owner())) && handlers().containsKey(entry.owner()) ? ApplyMode.LIVE : ApplyMode.NEXT_LAUNCH;
	}

	@Override
	public List<Verification> afterLiveWrite(List<WriteOp> ops, InstanceInfo instance) throws Exception
	{
		Map<String, IConfigHandler> handlers = handlers();
		List<Verification> out = new ArrayList<>();
		for (WriteOp op : ops)
		{
			String modId = op.path().substring("config/".length(), op.path().length() - ".json".length());
			IConfigHandler handler = handlers.get(modId);
			if (handler == null)
			{
				out.add(new Verification(op.entryId(), op.path(), null, Verification.Status.UNVERIFIED, "No MaLiLib config handler for " + modId));
				continue;
			}
			handler.load();
			if (op.isDelete()) continue;
			// Round-trip: what the mod now holds in memory, serialized by the mod itself.
			handler.save();
			Path file = instance.gameDir().resolve(op.path());
			String saved = Files.readString(file, StandardCharsets.UTF_8);
			Boolean same = Json.semanticallyEqual(new String(op.content(), StandardCharsets.UTF_8), saved);
			if (Boolean.TRUE.equals(same))
			{
				out.add(new Verification(op.entryId(), op.path(), null, Verification.Status.VERIFIED, "Reloaded by " + modId + "; all values active"));
			}
			else
			{
				out.add(new Verification(op.entryId(), op.path(), null, Verification.Status.ADJUSTED,
					"Reloaded by " + modId + ", but it normalized or dropped some values (e.g. options this version does not have)"));
			}
		}
		InputEventHandler.getKeybindManager().updateUsedKeys();
		return out;
	}
}
