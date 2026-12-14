package io.github.izuulo.umcm.core.model;

/** What kind of data an export entry holds. Used for export/import selection. */
public enum Category
{
	VANILLA_OPTIONS(true, "Vanilla settings (options.txt)"),
	MOD_CONFIG(true, "Mod configuration files"),
	UNATTRIBUTED(true, "Config files not matched to a mod"),
	SERVER_LIST(false, "Multiplayer server list (servers.dat)"),
	HOTBARS(false, "Saved creative hotbars (hotbar.nbt)"),
	WORLD_DATA(false, "Per-world / per-server mod data"),
	MACHINE_SPECIFIC(false, "Hardware / machine-specific files");

	private final boolean defaultIncluded;
	private final String description;

	Category(boolean defaultIncluded, String description)
	{
		this.defaultIncluded = defaultIncluded;
		this.description = description;
	}

	public boolean defaultIncluded()
	{
		return this.defaultIncluded;
	}

	public String description()
	{
		return this.description;
	}
}
