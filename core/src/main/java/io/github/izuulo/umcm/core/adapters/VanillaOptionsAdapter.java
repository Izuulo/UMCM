package io.github.izuulo.umcm.core.adapters;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.izuulo.umcm.core.apply.ApplyMode;
import io.github.izuulo.umcm.core.apply.Verification;
import io.github.izuulo.umcm.core.apply.WriteOp;
import io.github.izuulo.umcm.core.discovery.ConfigAdapter;
import io.github.izuulo.umcm.core.discovery.DiscoveryContext;
import io.github.izuulo.umcm.core.importing.PrepareContext;
import io.github.izuulo.umcm.core.importing.PreparedWrite;
import io.github.izuulo.umcm.core.model.Attribution;
import io.github.izuulo.umcm.core.model.Category;
import io.github.izuulo.umcm.core.model.ExportEntry;
import io.github.izuulo.umcm.core.model.InstanceInfo;
import io.github.izuulo.umcm.core.util.Json;
import io.github.izuulo.umcm.core.vanilla.OptionsFile;
import io.github.izuulo.umcm.core.vanilla.VanillaOptionRules;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Vanilla {@code options.txt}. Exported as {@code vanilla/options.json} (data version plus key/value map, minus
 * instance state). Imported by merging the selected keys into the destination's options.txt (upgraded
 * through the game's DataFixer when the source is older), then applied live via {@code Options.load()}
 * and verified against what the game holds afterwards.
 */
public class VanillaOptionsAdapter implements ConfigAdapter
{
	public static final String ID = "vanilla-options";
	public static final String ENTRY_ID = "vanilla:options";
	public static final String PATH = "options.txt";

	private final VanillaRuntime runtime;

	/** @param runtime null when no game is running (tests, tools): then imports apply on next launch. */
	public VanillaOptionsAdapter(VanillaRuntime runtime)
	{
		this.runtime = runtime;
	}

	@Override
	public String id()
	{
		return ID;
	}

	@Override
	public int priority()
	{
		return 10;
	}

	@Override
	public void discover(DiscoveryContext ctx)
	{
		if (this.runtime != null) this.runtime.saveToDisk();
		Path file = ctx.instance().gameDir().resolve(PATH);
		if (Files.isRegularFile(file))
		{
			ctx.addEntry(new ExportEntry(ENTRY_ID, ExportEntry.TYPE_VANILLA_OPTIONS, PATH, "vanilla/options.json",
				"minecraft", Attribution.VANILLA, ID, Category.VANILLA_OPTIONS, 0, null));
		}
	}

	@Override
	public byte[] exportPayload(ExportEntry entry, InstanceInfo instance) throws IOException
	{
		String text = Files.readString(instance.gameDir().resolve(PATH), StandardCharsets.UTF_8);
		LinkedHashMap<String, String> all = OptionsFile.parse(text);
		int dataVersion = OptionsFile.dataVersion(all, instance.dataVersion());
		Map<String, String> kept = new TreeMap<>();
		all.forEach((k, v) -> {
			if (VanillaOptionRules.transfer(k) != VanillaOptionRules.Transfer.NEVER) kept.put(k, v);
		});
		JsonObject root = new JsonObject();
		root.addProperty("dataVersion", dataVersion);
		root.add("options", Json.GSON.toJsonTree(kept));
		return Json.GSON.toJson(root).getBytes(StandardCharsets.UTF_8);
	}

	@Override
	public boolean canImport(ExportEntry entry, InstanceInfo instance)
	{
		return ExportEntry.TYPE_VANILLA_OPTIONS.equals(entry.type());
	}

	@Override
	public ApplyMode applyMode(ExportEntry entry, InstanceInfo instance)
	{
		return this.runtime != null ? ApplyMode.LIVE : ApplyMode.NEXT_LAUNCH;
	}

	@Override
	public PreparedWrite prepare(ExportEntry entry, byte[] payload, PrepareContext ctx) throws IOException
	{
		JsonObject root;
		try
		{
			root = JsonParser.parseString(new String(payload, StandardCharsets.UTF_8)).getAsJsonObject();
		}
		catch (RuntimeException e)
		{
			throw new IOException("vanilla/options.json is not valid JSON: " + e.getMessage(), e);
		}
		int sourceVersion = root.has("dataVersion") ? root.get("dataVersion").getAsInt() : 0;
		JsonObject options = root.getAsJsonObject("options");
		if (options == null) throw new IOException("vanilla/options.json has no 'options' object");

		List<String> notes = new ArrayList<>();
		Map<String, String> selected = new LinkedHashMap<>();
		int machineSkipped = 0, groupSkipped = 0, neverSkipped = 0;
		for (var e : options.entrySet())
		{
			String key = e.getKey();
			if (key.equals(OptionsFile.VERSION_KEY)) { continue; }
			VanillaOptionRules.Transfer t = VanillaOptionRules.transfer(key);
			if (t == VanillaOptionRules.Transfer.NEVER) { neverSkipped++; continue; }
			if (t == VanillaOptionRules.Transfer.MACHINE_SPECIFIC && !ctx.options().includeMachineSpecificOptions()) { machineSkipped++; continue; }
			if (!ctx.options().optionGroups().contains(VanillaOptionRules.group(key))) { groupSkipped++; continue; }
			selected.put(key, e.getValue().getAsString());
		}
		if (machineSkipped > 0) notes.add("Kept this machine's value for " + machineSkipped + " hardware-specific setting(s) (fullscreen, resolution, sound device, …)");
		if (groupSkipped > 0) notes.add("Skipped " + groupSkipped + " setting(s) in deselected groups");
		if (neverSkipped > 0) notes.add("Ignored " + neverSkipped + " instance-state setting(s)");

		int destVersion = ctx.instance().dataVersion();
		if (sourceVersion < destVersion)
		{
			if (this.runtime != null)
			{
				selected = new LinkedHashMap<>(this.runtime.upgrade(selected, sourceVersion));
				// The DataFixer can add or rename keys (e.g. a new hardware option): filter again afterwards.
				selected.entrySet().removeIf(e -> !this.wanted(e.getKey(), ctx));
				notes.add("Upgraded from data version " + sourceVersion + " to " + destVersion + " with Minecraft's DataFixer");
			}
			else
			{
				notes.add("Exported from an older version (data version " + sourceVersion + "); not upgraded because the game is not running");
			}
		}
		else if (sourceVersion > destVersion)
		{
			notes.add("Exported from a newer Minecraft (data version " + sourceVersion + " > " + destVersion + "); settings this version does not know are ignored");
		}

		Path current = ctx.instance().gameDir().resolve(PATH);
		LinkedHashMap<String, String> merged = Files.isRegularFile(current)
			? OptionsFile.parse(Files.readString(current, StandardCharsets.UTF_8))
			: new LinkedHashMap<>();
		merged.remove(OptionsFile.VERSION_KEY);
		merged.putAll(selected);
		notes.add(selected.size() + " vanilla setting(s) selected");
		return new PreparedWrite(OptionsFile.serialize(destVersion, merged).getBytes(StandardCharsets.UTF_8), notes, List.copyOf(selected.keySet()));
	}

	private boolean wanted(String key, PrepareContext ctx)
	{
		VanillaOptionRules.Transfer t = VanillaOptionRules.transfer(key);
		if (t == VanillaOptionRules.Transfer.NEVER) return false;
		if (t == VanillaOptionRules.Transfer.MACHINE_SPECIFIC && !ctx.options().includeMachineSpecificOptions()) return false;
		return ctx.options().optionGroups().contains(VanillaOptionRules.group(key));
	}

	/** {@code "x"} and {@code x} are the same option value (options.txt values are lenient JSON). */
	static boolean sameValue(String a, String b)
	{
		return a.equals(b) || unquote(a).equals(unquote(b));
	}

	private static String unquote(String v)
	{
		String t = v.trim();
		if (t.length() >= 2 && t.startsWith("\"") && t.endsWith("\"")) return t.substring(1, t.length() - 1).replace("\\\"", "\"");
		return t;
	}

	@Override
	public List<Verification> afterLiveWrite(List<WriteOp> ops, InstanceInfo instance) throws Exception
	{
		List<Verification> out = new ArrayList<>();
		if (this.runtime == null) return out;
		Map<String, String> snapshot = this.runtime.reloadAndSnapshot();
		for (WriteOp op : ops)
		{
			if (op.isDelete()) continue;
			Map<String, String> written = OptionsFile.parse(new String(op.content(), StandardCharsets.UTF_8));
			written.remove(OptionsFile.VERSION_KEY);
			if (!op.keys().isEmpty()) written.keySet().retainAll(op.keys());
			int verified = 0;
			for (var e : written.entrySet())
			{
				String actual = snapshot.get(e.getKey());
				if (actual == null)
				{
					out.add(new Verification(op.entryId(), op.path(), e.getKey(), Verification.Status.NOT_RECOGNIZED,
						"Not recognized by this instance (e.g. keybind of a mod that is not installed, or a removed option)"));
				}
				else if (!sameValue(actual, e.getValue()))
				{
					out.add(new Verification(op.entryId(), op.path(), e.getKey(), Verification.Status.ADJUSTED,
						"Imported '" + e.getValue() + "' but the game now uses '" + actual + "'"));
				}
				else
				{
					verified++;
				}
			}
			out.add(new Verification(op.entryId(), op.path(), null, Verification.Status.VERIFIED,
				verified + " setting(s) confirmed active in the running game"));
		}
		return out;
	}
}
