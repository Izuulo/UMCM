package io.github.izuulo.umcm.core.model;

/**
 * One item in an export.
 *
 * @param id       stable identifier, e.g. {@code file:config/examplemod.json} or {@code vanilla:options}
 * @param type     {@link #TYPE_FILE} or {@link #TYPE_VANILLA_OPTIONS}; unknown types are reported, not applied
 * @param path     target path relative to the game directory ('/' separated)
 * @param payload  location of the data inside the archive
 * @param owner    owning mod id, {@code "minecraft"} for vanilla, or null if unattributed
 */
public record ExportEntry(String id, String type, String path, String payload, String owner,
						  Attribution attribution, String adapter, Category category, long size, String sha256)
{
	public static final String TYPE_FILE = "file";
	public static final String TYPE_VANILLA_OPTIONS = "vanilla-options";

	public ExportEntry withPayloadInfo(long size, String sha256)
	{
		return new ExportEntry(this.id, this.type, this.path, this.payload, this.owner, this.attribution,
			this.adapter, this.category, size, sha256);
	}
}
