package io.github.izuulo.umcm.core.discovery;

import io.github.izuulo.umcm.core.model.Attribution;
import io.github.izuulo.umcm.core.model.Category;
import io.github.izuulo.umcm.core.model.Exclusion;
import io.github.izuulo.umcm.core.model.ExclusionReason;
import io.github.izuulo.umcm.core.model.ExportEntry;
import io.github.izuulo.umcm.core.model.InstanceInfo;
import io.github.izuulo.umcm.core.rules.Classification;
import io.github.izuulo.umcm.core.rules.Rules;
import io.github.izuulo.umcm.core.util.SafePaths;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Shared state for one discovery run. Adapters claim paths here. */
public final class DiscoveryContext
{
	private final InstanceInfo instance;
	private final Rules rules;
	private final ModMatcher matcher;
	private final Map<String, ExportEntry> entries = new LinkedHashMap<>();
	private final List<Exclusion> exclusions = new ArrayList<>();
	private final Set<String> claimed = new HashSet<>();

	DiscoveryContext(InstanceInfo instance, Rules rules)
	{
		this.instance = instance;
		this.rules = rules;
		this.matcher = new ModMatcher(instance.mods());
	}

	public InstanceInfo instance()
	{
		return this.instance;
	}

	public Rules rules()
	{
		return this.rules;
	}

	public ModMatcher matcher()
	{
		return this.matcher;
	}

	public boolean isClaimed(String relPath)
	{
		return this.claimed.contains(relPath);
	}

	/** Adds a non-file entry (e.g. vanilla options) as-is. */
	public void addEntry(ExportEntry entry)
	{
		this.claimed.add(entry.path());
		this.entries.put(entry.id(), entry);
	}

	/**
	 * Claims a regular file and, unless the rules exclude it, adds it as a file entry. Rule-based categories
	 * (machine-specific, world data) override {@code category}.
	 *
	 * @return true if the file was claimed (whether exported or excluded)
	 */
	public boolean addFile(Path file, String owner, Attribution attribution, String adapterId, Category category)
	{
		String rel = SafePaths.toRel(this.instance.gameDir(), file);
		if (this.claimed.contains(rel)) return false;
		this.claimed.add(rel);

		String unsafe = SafePaths.checkRelative(rel);
		if (unsafe != null)
		{
			this.exclusions.add(new Exclusion(rel, owner, ExclusionReason.UNSAFE_PATH, unsafe));
			return true;
		}
		long size;
		try
		{
			size = Files.size(file);
		}
		catch (IOException e)
		{
			this.exclusions.add(new Exclusion(rel, owner, ExclusionReason.UNREADABLE, e.getMessage()));
			return true;
		}
		Classification c = this.rules.classify(rel, size);
		if (c.exclusion() != null)
		{
			this.exclusions.add(new Exclusion(rel, owner, c.exclusion(), c.detail()));
			return true;
		}
		Category finalCategory = c.categoryOverride() != null ? c.categoryOverride() : category;
		String id = "file:" + rel;
		this.entries.put(id, new ExportEntry(id, ExportEntry.TYPE_FILE, rel, "files/" + rel, owner, attribution,
			adapterId, finalCategory, size, null));
		return true;
	}

	/** Regular files under {@code dir} (recursive, symlinks skipped), sorted for stable output. */
	public List<Path> walk(Path dir) throws IOException
	{
		List<Path> files = new ArrayList<>();
		if (!Files.isDirectory(dir, LinkOption.NOFOLLOW_LINKS)) return files;
		Files.walkFileTree(dir, new SimpleFileVisitor<>()
		{
			@Override
			public FileVisitResult visitFile(Path file, BasicFileAttributes attrs)
			{
				if (attrs.isRegularFile()) files.add(file);
				return FileVisitResult.CONTINUE;
			}

			@Override
			public FileVisitResult visitFileFailed(Path file, IOException exc)
			{
				String rel = SafePaths.toRel(DiscoveryContext.this.instance.gameDir(), file);
				DiscoveryContext.this.exclusions.add(new Exclusion(rel, null, ExclusionReason.UNREADABLE, String.valueOf(exc.getMessage())));
				return FileVisitResult.CONTINUE;
			}
		});
		files.sort(null);
		return files;
	}

	DiscoveryResult result()
	{
		return new DiscoveryResult(this.instance, List.copyOf(this.entries.values()), List.copyOf(this.exclusions));
	}
}
