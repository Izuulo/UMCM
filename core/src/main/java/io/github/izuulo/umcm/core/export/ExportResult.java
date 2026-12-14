package io.github.izuulo.umcm.core.export;

import io.github.izuulo.umcm.core.model.Exclusion;
import io.github.izuulo.umcm.core.model.ExportEntry;
import io.github.izuulo.umcm.core.model.Manifest;

import java.nio.file.Path;
import java.util.List;

/**
 * @param notSelected entries found but left out because their category was not selected
 * @param failed      entries that could not be read (path → error)
 */
public record ExportResult(Path file, Manifest manifest, List<ExportEntry> notSelected, List<Exclusion> excluded,
						   List<Failure> failed)
{
	public record Failure(String path, String error) {}
}
