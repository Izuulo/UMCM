package io.github.izuulo.umcm.core.apply;

import java.util.List;

/**
 * A single file change. {@code content == null} means "delete" (used when restoring a backup of a file that
 * did not exist before). {@code keys} optionally lists the individual settings this write is meant to
 * change, so verification can focus on them.
 */
public record WriteOp(String path, byte[] content, String adapterId, String entryId, ApplyMode mode, List<String> keys)
{
	public WriteOp
	{
		keys = keys == null ? List.of() : List.copyOf(keys);
	}

	public WriteOp(String path, byte[] content, String adapterId, String entryId, ApplyMode mode)
	{
		this(path, content, adapterId, entryId, mode, List.of());
	}

	public boolean isDelete()
	{
		return this.content == null;
	}
}
