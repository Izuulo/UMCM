package io.github.izuulo.umcm.core.export;

import io.github.izuulo.umcm.core.model.Category;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;

public record ExportOptions(String name, Set<Category> categories, Set<String> excludedEntryIds)
{
	public ExportOptions
	{
		categories = categories.isEmpty() ? EnumSet.noneOf(Category.class) : EnumSet.copyOf(categories);
		excludedEntryIds = Set.copyOf(excludedEntryIds);
	}

	public static ExportOptions defaults(String name)
	{
		return new ExportOptions(name, Arrays.stream(Category.values()).filter(Category::defaultIncluded)
			.collect(Collectors.toCollection(() -> EnumSet.noneOf(Category.class))), Set.of());
	}
}
