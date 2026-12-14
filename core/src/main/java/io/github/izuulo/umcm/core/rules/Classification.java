package io.github.izuulo.umcm.core.rules;

import io.github.izuulo.umcm.core.model.Category;
import io.github.izuulo.umcm.core.model.ExclusionReason;

/** Result of classifying a path: excluded (with reason), re-categorized, or neither (both null). */
public record Classification(ExclusionReason exclusion, Category categoryOverride, String detail)
{
	public static final Classification NONE = new Classification(null, null, null);

	public static Classification excluded(ExclusionReason reason, String detail)
	{
		return new Classification(reason, null, detail);
	}

	public static Classification category(Category category, String detail)
	{
		return new Classification(null, category, detail);
	}
}
