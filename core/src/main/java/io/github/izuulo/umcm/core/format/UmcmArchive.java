package io.github.izuulo.umcm.core.format;

import io.github.izuulo.umcm.core.model.Manifest;

import java.util.List;
import java.util.Map;

/** A validated, fully loaded export: every payload is present and matches its SHA-256. */
public record UmcmArchive(Manifest manifest, Map<String, byte[]> payloads, List<String> warnings)
{
	public byte[] payload(String name)
	{
		return this.payloads.get(name);
	}
}
