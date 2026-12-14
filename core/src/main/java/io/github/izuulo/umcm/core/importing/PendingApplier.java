package io.github.izuulo.umcm.core.importing;

import io.github.izuulo.umcm.core.UmcmPaths;
import io.github.izuulo.umcm.core.apply.BackupInfo;
import io.github.izuulo.umcm.core.apply.BackupManager;
import io.github.izuulo.umcm.core.apply.Journal;
import io.github.izuulo.umcm.core.apply.PendingStore;
import io.github.izuulo.umcm.core.apply.Transaction;
import io.github.izuulo.umcm.core.apply.TransactionException;
import io.github.izuulo.umcm.core.apply.Verification;
import io.github.izuulo.umcm.core.apply.WriteOp;
import io.github.izuulo.umcm.core.report.EntryResult;
import io.github.izuulo.umcm.core.report.ImportReport;
import io.github.izuulo.umcm.core.report.Outcome;
import io.github.izuulo.umcm.core.util.AtomicFiles;
import io.github.izuulo.umcm.core.util.Hashing;
import io.github.izuulo.umcm.core.util.Json;
import io.github.izuulo.umcm.core.util.SafePaths;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * Startup half of an import. Runs from Fabric's {@code preLaunch} entrypoint, before Minecraft loads
 * options.txt and before any mod initializer reads its config:
 * <ol>
 *   <li>roll back a transaction interrupted by a crash,</li>
 *   <li>apply staged writes in one transaction; on failure roll them back <i>and</i> restore the live part
 *       of the same import, so the instance ends up exactly as before the import,</li>
 *   <li>after startup, {@link #verifyAfterStartup} checks whether mods kept or rewrote the files.</li>
 * </ol>
 */
public final class PendingApplier
{
	public static final String AWAITING_VERIFICATION = "awaiting_verification";

	private PendingApplier() {}

	public record StartupResult(Optional<Journal> recoveredCrash, Optional<ImportReport> report) {}

	public static StartupResult onStartup(UmcmPaths paths) throws IOException
	{
		Transaction txn = new Transaction(paths);
		Optional<Journal> recovered = txn.recoverIfNeeded();
		PendingStore store = new PendingStore(paths);
		Optional<PendingStore.Pending> pending;
		try
		{
			pending = store.read();
		}
		catch (IOException e)
		{
			store.clear();
			return new StartupResult(recovered, Optional.empty());
		}
		if (pending.isEmpty())
		{
			if (Files.exists(paths.pending())) store.clear(); // half-staged leftovers
			return new StartupResult(recovered, Optional.empty());
		}

		PendingStore.Pending p = pending.get();
		ImportReport report = ImportReport.load(paths, p.reportId()).orElseGet(() -> {
			ImportReport r = new ImportReport();
			r.id = p.reportId();
			r.sourceName = p.label();
			return r;
		});
		recovered.ifPresent(j -> report.messages.add("Recovered from an interrupted operation ('" + j.label() + "'); its changes were rolled back."));

		try
		{
			List<WriteOp> ops = store.ops(p);
			BackupInfo backup = txn.apply(ops, p.label() + " (on launch)");
			report.launchBackupId = backup.id();
			Path verifyDir = verifyDir(paths);
			for (WriteOp op : ops)
			{
				if (!op.isDelete()) AtomicFiles.write(verifyDir.resolve(Hashing.sha256(op.content())), op.content());
				EntryResult r = entry(report, op);
				Path target = SafePaths.resolveForWrite(paths.gameDir(), op.path());
				boolean ok = op.isDelete() ? !Files.exists(target) : Hashing.sha256(Files.readAllBytes(target)).equals(Hashing.sha256(op.content()));
				r.outcome = ok ? Outcome.APPLIED : Outcome.FAILED;
				r.message = ok ? "Applied at launch, before mods loaded" : "File content differs right after writing";
				r.verifications.add(new Verification(op.entryId(), op.path(), null, Verification.Status.UNVERIFIED,
					"Written before mods loaded; checked again once the game has started"));
			}
			report.status = AWAITING_VERIFICATION;
		}
		catch (IOException e)
		{
			String msg = (e instanceof TransactionException te && te.rolledBack())
				? e.getMessage() : "Applying staged settings failed: " + e.getMessage();
			for (PendingStore.Item item : p.items())
			{
				EntryResult r = report.entry(item.entryId()).orElse(null);
				if (r != null)
				{
					r.outcome = Outcome.ROLLED_BACK;
					r.message = msg;
				}
			}
			// Restore the live half too, so the instance is fully back to its pre-import state.
			if (report.liveBackupId != null)
			{
				try
				{
					txn.backups().get(report.liveBackupId).ifPresent(b -> {
						try
						{
							txn.backups().restoreFiles(b);
						}
						catch (IOException ex)
						{
							throw new java.io.UncheckedIOException(ex);
						}
					});
					report.entries.stream().filter(r -> r.outcome == Outcome.APPLIED).forEach(r -> {
						r.outcome = Outcome.ROLLED_BACK;
						r.message = "Rolled back because the rest of the import failed at launch";
					});
				}
				catch (RuntimeException ex)
				{
					report.messages.add("Could not restore the settings applied before the restart; use backup " + report.liveBackupId + ": " + ex.getMessage());
				}
			}
			report.messages.add(msg);
			report.status = "failed";
		}
		finally
		{
			store.clear();
		}
		report.save(paths);
		return new StartupResult(recovered, Optional.of(report));
	}

	/**
	 * Once the game and all mods have started: did the mods keep the files we wrote? A byte-identical or
	 * semantically identical (JSON) file is VERIFIED; anything else means the mod rewrote it (normalized,
	 * migrated or rejected values) and is reported as ADJUSTED.
	 */
	public static Optional<ImportReport> verifyAfterStartup(UmcmPaths paths) throws IOException
	{
		Optional<ImportReport> latest = ImportReport.latest(paths);
		if (latest.isEmpty() || !AWAITING_VERIFICATION.equals(latest.get().status)) return Optional.empty();
		ImportReport report = latest.get();
		for (EntryResult r : report.entries)
		{
			if (r.outcome != Outcome.APPLIED || r.writtenSha256 == null) continue;
			if (r.verifications.stream().noneMatch(v -> v.status() == Verification.Status.UNVERIFIED)) continue;
			r.verifications.removeIf(v -> v.status() == Verification.Status.UNVERIFIED);
			Path target = paths.gameDir().resolve(r.path);
			if (!Files.isRegularFile(target))
			{
				r.verifications.add(new Verification(r.entryId, r.path, null, Verification.Status.FAILED, "The file was deleted after the game started"));
				continue;
			}
			byte[] now = Files.readAllBytes(target);
			if (Hashing.sha256(now).equals(r.writtenSha256))
			{
				r.verifications.add(new Verification(r.entryId, r.path, null, Verification.Status.VERIFIED, "Loaded by the game without changes"));
				continue;
			}
			Path written = verifyDir(paths).resolve(r.writtenSha256);
			Boolean same = Files.isRegularFile(written)
				? Json.semanticallyEqual(new String(Files.readAllBytes(written), StandardCharsets.UTF_8), new String(now, StandardCharsets.UTF_8))
				: null;
			if (Boolean.TRUE.equals(same))
			{
				r.verifications.add(new Verification(r.entryId, r.path, null, Verification.Status.VERIFIED,
					"Loaded by the mod; it re-saved the file in its own formatting with identical values"));
				continue;
			}
			r.verifications.add(new Verification(r.entryId, r.path, null, Verification.Status.ADJUSTED,
				"The mod rewrote this file after loading it; some values may have been normalized, migrated or rejected"));
		}
		report.status = report.entries.stream().anyMatch(e -> e.outcome == Outcome.FAILED) ? "completed_with_errors" : "completed";
		report.save(paths);
		BackupManager.deleteRecursively(verifyDir(paths));
		return Optional.of(report);
	}

	private static EntryResult entry(ImportReport report, WriteOp op)
	{
		return report.entry(op.entryId()).orElseGet(() -> {
			EntryResult r = new EntryResult(op.entryId(), op.path(), null, op.adapterId(), null, null);
			report.entries.add(r);
			return r;
		});
	}

	private static Path verifyDir(UmcmPaths paths)
	{
		return paths.root().resolve("verify");
	}
}
