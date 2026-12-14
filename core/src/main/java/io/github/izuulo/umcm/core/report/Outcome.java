package io.github.izuulo.umcm.core.report;

public enum Outcome
{
	/** Written and reloaded into the running game (see verifications for what actually took effect). */
	APPLIED,
	/** Staged; it will be written on the next launch, before mods load. Restart required. */
	PENDING_RESTART,
	/** Not applied, by choice or because it did not apply here (reason in message). */
	SKIPPED,
	/** Identical to what is already installed. */
	UNCHANGED,
	/** This UMCM cannot handle this kind of entry. */
	UNSUPPORTED,
	/** Failed; nothing from the same transaction was kept. */
	ROLLED_BACK,
	FAILED
}
