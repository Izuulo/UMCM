package io.github.izuulo.umcm.core.vanilla;

/** User-facing grouping of vanilla options, for selective import. */
public enum OptionGroup
{
	VIDEO("Video & graphics"),
	AUDIO("Music & sounds"),
	CONTROLS("Controls & keybinds"),
	CHAT("Chat"),
	ACCESSIBILITY("Accessibility"),
	LANGUAGE("Language & fonts"),
	RESOURCE_PACKS("Resource pack selection"),
	SKIN("Skin customization"),
	OTHER("Other preferences");

	private final String description;

	OptionGroup(String description)
	{
		this.description = description;
	}

	public String description()
	{
		return this.description;
	}
}
