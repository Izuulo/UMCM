package io.github.izuulo.umcm.core;

import io.github.izuulo.umcm.core.adapters.VanillaRuntime;
import io.github.izuulo.umcm.core.model.InstanceInfo;
import io.github.izuulo.umcm.core.model.Manifest;
import io.github.izuulo.umcm.core.model.ModInfo;
import io.github.izuulo.umcm.core.rules.Rules;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** A fake Minecraft instance in a temp directory. */
public final class TestInstance
{
	public static final int DATA_VERSION = 5136;

	public final Path dir;
	public final List<ModInfo> mods = new ArrayList<>();
	public int dataVersion = DATA_VERSION;
	public String minecraftVersion = "26.4";
	public VanillaRuntime runtime;

	public TestInstance(Path dir)
	{
		this.dir = dir;
	}

	public TestInstance mod(String id, String version)
	{
		this.mods.add(ModInfo.of(id, version));
		return this;
	}

	public TestInstance mod(ModInfo mod)
	{
		this.mods.add(mod);
		return this;
	}

	public TestInstance file(String rel, String content) throws IOException
	{
		Path p = this.dir.resolve(rel);
		Files.createDirectories(p.getParent());
		Files.writeString(p, content, StandardCharsets.UTF_8);
		return this;
	}

	public String read(String rel) throws IOException
	{
		return Files.readString(this.dir.resolve(rel), StandardCharsets.UTF_8);
	}

	public boolean exists(String rel)
	{
		return Files.exists(this.dir.resolve(rel));
	}

	public InstanceInfo info()
	{
		return new InstanceInfo(this.dir, this.minecraftVersion, this.dataVersion, "fabric", "0.20.1", this.mods);
	}

	public Umcm umcm()
	{
		return new Umcm(this.info(), Umcm.builtinAdapters(this.runtime), Rules.loadDefault(), new Manifest.Generator("umcm", "test"));
	}

	public UmcmPaths paths()
	{
		return new UmcmPaths(this.dir);
	}
}
