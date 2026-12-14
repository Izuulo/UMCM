package io.github.izuulo.umcm.core.discovery;

import io.github.izuulo.umcm.core.model.Exclusion;
import io.github.izuulo.umcm.core.model.ExportEntry;
import io.github.izuulo.umcm.core.model.InstanceInfo;

import java.util.List;

public record DiscoveryResult(InstanceInfo instance, List<ExportEntry> entries, List<Exclusion> exclusions) {}
