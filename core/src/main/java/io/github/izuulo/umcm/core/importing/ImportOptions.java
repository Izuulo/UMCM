package io.github.izuulo.umcm.core.importing;

import io.github.izuulo.umcm.core.model.Category;
import io.github.izuulo.umcm.core.vanilla.OptionGroup;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;

/** What the user chose to import. */
public record ImportOptions(Set<Category> categories, Set<OptionGroup> optionGroups,
							boolean includeMachineSpecificOptions, boolean includeFilesOfMissingMods,
							Set<String> excludedEntryIds)
{
	public ImportOptions
	{
		categories = categories.isEmpty() ? EnumSet.noneOf(Category.class) : EnumSet.copyOf(categories);
		optionGroups = optionGroups.isEmpty() ? EnumSet.noneOf(OptionGroup.class) : EnumSet.copyOf(optionGroups);
		excludedEntryIds = Set.copyOf(excludedEntryIds);
	}

	public static ImportOptions defaults()
	{
		Set<Category> cats = Arrays.stream(Category.values()).filter(Category::defaultIncluded)
			.collect(Collectors.toCollection(() -> EnumSet.noneOf(Category.class)));
		return new ImportOptions(cats, EnumSet.allOf(OptionGroup.class), false, false, Set.of());
	}

	public ImportOptions withCategories(Set<Category> c)
	{
		return new ImportOptions(c, this.optionGroups, this.includeMachineSpecificOptions, this.includeFilesOfMissingMods, this.excludedEntryIds);
	}

	public ImportOptions withOptionGroups(Set<OptionGroup> g)
	{
		return new ImportOptions(this.categories, g, this.includeMachineSpecificOptions, this.includeFilesOfMissingMods, this.excludedEntryIds);
	}

	public ImportOptions withMachineSpecificOptions(boolean b)
	{
		return new ImportOptions(this.categories, this.optionGroups, b, this.includeFilesOfMissingMods, this.excludedEntryIds);
	}

	public ImportOptions withFilesOfMissingMods(boolean b)
	{
		return new ImportOptions(this.categories, this.optionGroups, this.includeMachineSpecificOptions, b, this.excludedEntryIds);
	}

	public ImportOptions withExcludedEntries(Set<String> ids)
	{
		return new ImportOptions(this.categories, this.optionGroups, this.includeMachineSpecificOptions, this.includeFilesOfMissingMods, ids);
	}
}
