package io.github.izuulo.umcm.core.report;

import java.util.List;

public record ModCompat(String modId, String name, String installedVersion, String exportedVersion, CompatLevel level,
						int liveEntries, int restartEntries, int excluded, List<String> notes) {}
