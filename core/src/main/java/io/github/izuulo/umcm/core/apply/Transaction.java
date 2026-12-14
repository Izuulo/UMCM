package io.github.izuulo.umcm.core.apply;

import io.github.izuulo.umcm.core.UmcmPaths;
import io.github.izuulo.umcm.core.util.AtomicFiles;
import io.github.izuulo.umcm.core.util.Json;
import io.github.izuulo.umcm.core.util.SafePaths;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * All-or-nothing application of a set of file writes:
 * <ol>
 *   <li>every target is validated and backed up (failure here changes nothing),</li>
 *   <li>a journal is written in state APPLYING,</li>
 *   <li>each file is written atomically (temp file + move),</li>
 *   <li>the journal is marked COMMITTED.</li>
 * </ol>
 * Any failure during step 3 restores all targets from the backup. If the process dies during step 3, the
 * next {@link #recoverIfNeeded} (called at startup) finds the APPLYING journal and rolls back.
 */
public final class Transaction
{
	private final UmcmPaths paths;
	private final BackupManager backups;

	public Transaction(UmcmPaths paths)
	{
		this.paths = paths;
		this.backups = new BackupManager(paths);
	}

	public BackupManager backups()
	{
		return this.backups;
	}

	/** @return the backup taken before writing (use it to undo the transaction later). */
	public BackupInfo apply(List<WriteOp> ops, String label) throws IOException
	{
		// Validate all paths up front so nothing is written if any is unsafe.
		for (WriteOp op : ops) SafePaths.resolveForWrite(this.paths.gameDir(), op.path());
		BackupInfo backup = this.backups.create(ops, label);
		String txId = UUID.randomUUID().toString();
		this.writeJournal(new Journal(txId, backup.id(), Journal.State.APPLYING, label));
		try
		{
			for (WriteOp op : ops)
			{
				Path target = SafePaths.resolveForWrite(this.paths.gameDir(), op.path());
				if (op.isDelete()) Files.deleteIfExists(target);
				else AtomicFiles.write(target, op.content());
			}
		}
		catch (IOException | RuntimeException e)
		{
			this.rollback(txId, backup, label, e);
		}
		this.writeJournal(new Journal(txId, backup.id(), Journal.State.COMMITTED, label));
		return backup;
	}

	/** Undo an already-committed transaction (e.g. its live reload failed). */
	public void rollback(BackupInfo backup, String label, Exception cause) throws TransactionException
	{
		this.rollback(UUID.randomUUID().toString(), backup, label, cause);
	}

	private void rollback(String txId, BackupInfo backup, String label, Exception cause) throws TransactionException
	{
		try
		{
			this.backups.restoreFiles(backup);
			this.writeJournal(new Journal(txId, backup.id(), Journal.State.ROLLED_BACK, label));
		}
		catch (IOException restoreFailure)
		{
			cause.addSuppressed(restoreFailure);
			throw new TransactionException("Applying '" + label + "' failed AND restoring the backup failed; backup " + backup.id()
				+ " is kept in umcm/backups for manual recovery: " + cause.getMessage(), cause, false);
		}
		throw new TransactionException("Applying '" + label + "' failed; all changes were rolled back: " + cause.getMessage(), cause, true);
	}

	/**
	 * Rolls back a transaction interrupted by a crash. Returns the journal that was recovered, if any.
	 */
	public Optional<Journal> recoverIfNeeded() throws IOException
	{
		Optional<Journal> journal = this.readJournal();
		if (journal.isEmpty() || journal.get().state() != Journal.State.APPLYING) return Optional.empty();
		Journal j = journal.get();
		Optional<BackupInfo> backup = this.backups.get(j.backupId());
		if (backup.isEmpty()) throw new IOException("Interrupted import found but its backup " + j.backupId() + " is missing");
		this.backups.restoreFiles(backup.get());
		this.writeJournal(new Journal(j.transactionId(), j.backupId(), Journal.State.ROLLED_BACK, j.label()));
		return journal;
	}

	public Optional<Journal> readJournal() throws IOException
	{
		Path p = this.paths.journal();
		if (!Files.isRegularFile(p)) return Optional.empty();
		try
		{
			return Optional.ofNullable(Json.GSON.fromJson(Files.readString(p, StandardCharsets.UTF_8), Journal.class));
		}
		catch (RuntimeException e)
		{
			throw new IOException("Corrupted journal " + p, e);
		}
	}

	private void writeJournal(Journal j) throws IOException
	{
		AtomicFiles.writeString(this.paths.journal(), Json.GSON.toJson(j));
	}
}
