package io.github.izuulo.umcm.core.model;

/** A file that discovery saw but will not export, with the reason. Always shown to the user. */
public record Exclusion(String path, String owner, ExclusionReason reason, String detail) {}
