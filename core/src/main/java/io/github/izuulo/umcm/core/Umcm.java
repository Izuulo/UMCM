package io.github.izuulo.umcm.core;

import io.github.izuulo.umcm.core.adapters.DeclaredFilesAdapter;
import io.github.izuulo.umcm.core.adapters.GenericConfigAdapter;
import io.github.izuulo.umcm.core.adapters.RootFilesAdapter;
import io.github.izuulo.umcm.core.adapters.VanillaFilesAdapter;
import io.github.izuulo.umcm.core.adapters.VanillaOptionsAdapter;
import io.github.izuulo.umcm.core.adapters.VanillaRuntime;
import io.github.izuulo.umcm.core.discovery.AdapterRegistry;
import io.github.izuulo.umcm.core.discovery.Discovery;
import io.github.izuulo.umcm.core.discovery.DiscoveryResult;
import io.github.izuulo.umcm.core.export.ExportOptions;
import io.github.izuulo.umcm.core.export.ExportResult;
import io.github.izuulo.umcm.core.export.Exporter;
import io.github.izuulo.umcm.core.format.UmcmArchive;
import io.github.izuulo.umcm.core.format.UmcmFormatException;
import io.github.izuulo.umcm.core.format.UmcmReader;
import io.github.izuulo.umcm.core.importing.ImportExecutor;
import io.github.izuulo.umcm.core.importing.ImportOptions;
import io.github.izuulo.umcm.core.importing.ImportPlan;
import io.github.izuulo.umcm.core.importing.ImportPlanner;
import io.github.izuulo.umcm.core.model.InstanceInfo;
import io.github.izuulo.umcm.core.model.Manifest;
import io.github.izuulo.umcm.core.report.ImportReport;
import io.github.izuulo.umcm.core.rules.Rules;

import java.io.IOException;
import java.nio.file.Path;

/** Entry point to the engine: discover → export, and read → plan → execute. */
public final class Umcm
{
	private final InstanceInfo instance;
	private final AdapterRegistry adapters;
	private final Rules rules;
	private final UmcmPaths paths;
	private final Manifest.Generator generator;

	public Umcm(InstanceInfo instance, AdapterRegistry adapters, Rules rules, Manifest.Generator generator)
	{
		this.instance = instance;
		this.adapters = adapters;
		this.rules = rules;
		this.paths = new UmcmPaths(instance.gameDir());
		this.generator = generator;
	}

	/** The built-in adapters. Mod-specific ones are added by the caller. */
	public static AdapterRegistry builtinAdapters(VanillaRuntime vanillaRuntime)
	{
		return new AdapterRegistry()
			.register(new VanillaOptionsAdapter(vanillaRuntime))
			.register(new VanillaFilesAdapter())
			.register(new DeclaredFilesAdapter())
			.register(new GenericConfigAdapter())
			.register(new RootFilesAdapter());
	}

	public InstanceInfo instance()
	{
		return this.instance;
	}

	public AdapterRegistry adapters()
	{
		return this.adapters;
	}

	public UmcmPaths paths()
	{
		return this.paths;
	}

	public DiscoveryResult discover() throws IOException
	{
		return Discovery.run(this.instance, this.adapters.all(), this.rules);
	}

	public ExportResult export(DiscoveryResult discovery, ExportOptions options) throws IOException
	{
		return this.export(discovery, options, this.paths.exports());
	}

	/** Exports into any folder (created if missing). Existing files are never overwritten. */
	public ExportResult export(DiscoveryResult discovery, ExportOptions options, Path directory) throws IOException
	{
		return Exporter.export(discovery, this.adapters, options, directory, this.generator);
	}

	public UmcmArchive read(Path file) throws IOException, UmcmFormatException
	{
		return UmcmReader.read(file);
	}

	public ImportPlan plan(UmcmArchive archive, ImportOptions options)
	{
		return ImportPlanner.plan(archive, this.instance, this.adapters, options);
	}

	public ImportReport execute(ImportPlan plan, int backupRetention) throws IOException
	{
		return new ImportExecutor(this.paths, this.adapters).backupRetention(backupRetention).execute(plan);
	}
}
