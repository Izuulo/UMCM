package io.github.izuulo.umcm.core.apply;

import java.util.List;

/** Contents of {@code backups/<id>/backup.json}. */
public record BackupInfo(String id, String createdAt, String label, List<Target> targets)
{
	/** @param existed false means the file did not exist before, so restoring deletes it. */
	public record Target(String path, boolean existed, String sha256, String adapterId) {}
}
