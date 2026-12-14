package io.github.izuulo.umcm.core.importing;

import io.github.izuulo.umcm.core.model.InstanceInfo;
import io.github.izuulo.umcm.core.model.Manifest;

public record PrepareContext(InstanceInfo instance, Manifest manifest, ImportOptions options) {}
