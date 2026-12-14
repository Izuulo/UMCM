package io.github.izuulo.umcm.core.model;

public enum ExclusionReason
{
	SENSITIVE("May contain secrets / credentials"),
	CACHE("Cache, log or temporary data"),
	TOO_LARGE("Too large to be a config file"),
	UNSAFE_PATH("Unsafe or protected location"),
	UNREADABLE("Could not be read");

	private final String description;

	ExclusionReason(String description)
	{
		this.description = description;
	}

	public String description()
	{
		return this.description;
	}
}
