package io.github.izuulo.umcm.core.report;

import io.github.izuulo.umcm.core.apply.Verification;

import java.util.ArrayList;
import java.util.List;

public class EntryResult
{
	public String entryId;
	public String path;
	public String owner;
	public String adapter;
	public Outcome outcome;
	public String message;
	/** SHA-256 of the bytes written (for post-launch verification of staged files). */
	public String writtenSha256;
	/** Informational details (e.g. "kept this machine's fullscreen setting"). */
	public List<String> notes = new ArrayList<>();
	/** Things the user should look at (e.g. mod version mismatch). */
	public List<String> warnings = new ArrayList<>();
	public List<Verification> verifications = new ArrayList<>();

	public EntryResult() {}

	public EntryResult(String entryId, String path, String owner, String adapter, Outcome outcome, String message)
	{
		this.entryId = entryId;
		this.path = path;
		this.owner = owner;
		this.adapter = adapter;
		this.outcome = outcome;
		this.message = message;
	}
}
