package io.github.izuulo.umcm.core.apply;

/** Contents of {@code umcm/journal.json}: the in-flight transaction, used for crash recovery. */
public record Journal(String transactionId, String backupId, State state, String label)
{
	public enum State { APPLYING, COMMITTED, ROLLED_BACK }
}
