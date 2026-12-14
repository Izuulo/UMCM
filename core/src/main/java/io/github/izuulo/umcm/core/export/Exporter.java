package io.github.izuulo.umcm.core.export;

import com.google.gson.JsonObject;
import io.github.izuulo.umcm.core.discovery.AdapterRegistry;
import io.github.izuulo.umcm.core.discovery.ConfigAdapter;
import io.github.izuulo.umcm.core.discovery.DiscoveryResult;
import io.github.izuulo.umcm.core.format.UmcmWriter;
import io.github.izuulo.umcm.core.model.ExportEntry;
import io.github.izuulo.umcm.core.model.InstanceInfo;
import io.github.izuulo.umcm.core.model.Manifest;
import io.github.izuulo.umcm.core.util.Hashing;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class Exporter
{
	private Exporter() {}

	public static ExportResult export(DiscoveryResult discovery, AdapterRegistry adapters, ExportOptions options,
									  Path exportDir, Manifest.Generator generator) throws IOException
	{
		InstanceInfo inst = discovery.instance();
		List<ExportEntry> entries = new ArrayList<>();
		List<ExportEntry> notSelected = new ArrayList<>();
		List<ExportResult.Failure> failed = new ArrayList<>();
		Map<String, byte[]> payloads = new HashMap<>();

		for (ExportEntry e : discovery.entries())
		{
			if (!options.categories().contains(e.category()) || options.excludedEntryIds().contains(e.id()))
			{
				notSelected.add(e);
				continue;
			}
			ConfigAdapter adapter = adapters.get(e.adapter()).orElse(null);
			if (adapter == null)
			{
				failed.add(new ExportResult.Failure(e.path(), "adapter '" + e.adapter() + "' not available"));
				continue;
			}
			try
			{
				byte[] data = adapter.exportPayload(e, inst);
				payloads.put(e.payload(), data);
				entries.add(e.withPayloadInfo(data.length, Hashing.sha256(data)));
			}
			catch (IOException | RuntimeException ex)
			{
				failed.add(new ExportResult.Failure(e.path(), ex.getMessage()));
			}
		}

		Manifest manifest = new Manifest(Manifest.FORMAT_ID, Manifest.CURRENT_FORMAT_VERSION, options.name(),
			Instant.now().truncatedTo(ChronoUnit.SECONDS).toString(), generator,
			new Manifest.Source(inst.minecraftVersion(), inst.dataVersion(), new Manifest.Loader(inst.loaderId(), inst.loaderVersion())),
			inst.mods(), List.copyOf(entries), new JsonObject());
		Path out = uniqueFile(exportDir, options.name());
		UmcmWriter.write(out, manifest, payloads);
		return new ExportResult(out, manifest, List.copyOf(notSelected), discovery.exclusions(), List.copyOf(failed));
	}

	/** Never overwrites an existing export: appends -2, -3, … */
	static Path uniqueFile(Path dir, String name)
	{
		String base = sanitize(name);
		Path p = dir.resolve(base + ".umcm");
		for (int i = 2; Files.exists(p); i++) p = dir.resolve(base + "-" + i + ".umcm");
		return p;
	}

	public static String sanitize(String name)
	{
		String s = name == null ? "" : name.trim().replaceAll("[^A-Za-z0-9 ._()-]", "_").replaceAll("^[ .]+|[ .]+$", "");
		if (s.isEmpty()) s = "export";
		return s.length() > 80 ? s.substring(0, 80) : s;
	}
}
