package io.github.izuulo.umcm.core.importing;

import io.github.izuulo.umcm.core.UmcmPaths;
import io.github.izuulo.umcm.core.apply.ApplyMode;
import io.github.izuulo.umcm.core.apply.BackupInfo;
import io.github.izuulo.umcm.core.apply.PendingStore;
import io.github.izuulo.umcm.core.apply.Transaction;
import io.github.izuulo.umcm.core.apply.TransactionException;
import io.github.izuulo.umcm.core.apply.Verification;
import io.github.izuulo.umcm.core.apply.WriteOp;
import io.github.izuulo.umcm.core.discovery.AdapterRegistry;
import io.github.izuulo.umcm.core.discovery.ConfigAdapter;
import io.github.izuulo.umcm.core.model.Attribution;
import io.github.izuulo.umcm.core.model.Category;
import io.github.izuulo.umcm.core.model.ExportEntry;
import io.github.izuulo.umcm.core.model.InstanceInfo;
import io.github.izuulo.umcm.core.report.EntryResult;
import io.github.izuulo.umcm.core.report.ImportReport;
import io.github.izuulo.umcm.core.report.Outcome;
import io.github.izuulo.umcm.core.util.Hashing;
import io.github.izuulo.umcm.core.util.SafePaths;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Executes an {@link ImportPlan} (or a backup restore):
 * LIVE writes go through one {@link Transaction} and are reloaded/verified by their adapters; a failure in
 * either step rolls back every live write and aborts the whole import. NEXT_LAUNCH writes are staged and
 * applied by {@link PendingApplier} at the next startup.
 */
public final class ImportExecutor
{
	private static final DateTimeFormatter ID_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC);

	private final UmcmPaths paths;
	private final AdapterRegistry adapters;
	private final Transaction transaction;
	private final PendingStore pending;
	private int backupRetention = 10;

	public ImportExecutor(UmcmPaths paths, AdapterRegistry adapters)
	{
		this.paths = paths;
		this.adapters = adapters;
		this.transaction = new Transaction(paths);
		this.pending = new PendingStore(paths);
	}

	public ImportExecutor backupRetention(int keep)
	{
		this.backupRetention = keep;
		return this;
	}

	public ImportReport execute(ImportPlan plan) throws IOException
	{
		ImportReport report = newReport("import", plan.archive().manifest().name());
		report.sourceMinecraftVersion = plan.archive().manifest().source().minecraftVersion();
		report.messages.addAll(plan.archive().warnings());
		switch (plan.minecraftVersion())
		{
			case SOURCE_OLDER -> report.messages.add("Exported from an older Minecraft (" + report.sourceMinecraftVersion + "); vanilla settings are upgraded automatically.");
			case SOURCE_NEWER -> report.messages.add("Exported from a newer Minecraft (" + report.sourceMinecraftVersion + "); settings unknown to this version are ignored.");
			default -> {}
		}

		PrepareContext ctx = new PrepareContext(plan.instance(), plan.archive().manifest(), plan.options());
		Map<String, ConfigAdapter> adapterOf = new LinkedHashMap<>();
		List<WriteOp> live = new ArrayList<>();
		List<WriteOp> staged = new ArrayList<>();

		for (ImportPlan.PlannedEntry pe : plan.entries())
		{
			ExportEntry e = pe.entry();
			EntryResult r = new EntryResult(e.id(), e.path(), e.owner(), pe.adapterId(), null, pe.reason());
			r.warnings.addAll(pe.warnings());
			report.entries.add(r);
			switch (pe.action())
			{
				case SKIP -> r.outcome = Outcome.SKIPPED;
				case UNCHANGED -> r.outcome = Outcome.UNCHANGED;
				case UNSUPPORTED -> r.outcome = Outcome.UNSUPPORTED;
				case APPLY ->
				{
					ConfigAdapter a = this.adapters.get(pe.adapterId()).orElseThrow();
					try
					{
						PreparedWrite pw = a.prepare(e, plan.archive().payload(e.payload()), ctx);
						r.notes.addAll(pw.notes());
						if (sameAsCurrent(plan.instance(), e.path(), pw.bytes()))
						{
							r.outcome = Outcome.UNCHANGED;
							r.message = "Already identical";
							continue;
						}
						WriteOp op = new WriteOp(e.path(), pw.bytes(), a.id(), e.id(), pe.mode(), pw.keys());
						r.writtenSha256 = Hashing.sha256(pw.bytes());
						adapterOf.put(e.id(), a);
						(pe.mode() == ApplyMode.LIVE ? live : staged).add(op);
					}
					catch (IOException | RuntimeException ex)
					{
						r.outcome = Outcome.FAILED;
						r.message = "Could not prepare: " + ex.getMessage();
					}
				}
			}
		}

		this.run(report, plan.instance(), live, staged, adapterOf, "Import of '" + report.sourceName + "'");
		return report;
	}

	/** Restores a backup through the same transactional machinery (and backs up the current state first). */
	public ImportReport restore(BackupInfo backup, InstanceInfo instance) throws IOException
	{
		ImportReport report = newReport("restore", backup.label());
		List<WriteOp> ops = this.transaction.backups().restoreOps(backup, t -> {
			ExportEntry probe = probeEntry(t.path(), t.adapterId());
			return this.adapters.forImport(probe, instance).map(a -> a.applyMode(probe, instance)).orElse(ApplyMode.NEXT_LAUNCH);
		});
		Map<String, ConfigAdapter> adapterOf = new LinkedHashMap<>();
		List<WriteOp> live = new ArrayList<>();
		List<WriteOp> staged = new ArrayList<>();
		for (WriteOp op : ops)
		{
			EntryResult r = new EntryResult(op.entryId(), op.path(), null, op.adapterId(), null, op.isDelete() ? "Remove (did not exist before)" : "Restore");
			report.entries.add(r);
			if (sameAsCurrent(instance, op.path(), op.content()))
			{
				r.outcome = Outcome.UNCHANGED;
				continue;
			}
			ExportEntry probe = probeEntry(op.path(), op.adapterId());
			adapterOf.put(op.entryId(), this.adapters.forImport(probe, instance).orElseThrow());
			if (op.content() != null) r.writtenSha256 = Hashing.sha256(op.content());
			(op.mode() == ApplyMode.LIVE ? live : staged).add(op);
		}
		this.run(report, instance, live, staged, adapterOf, "Restore of backup " + backup.id());
		return report;
	}

	private void run(ImportReport report, InstanceInfo instance, List<WriteOp> live, List<WriteOp> staged,
					 Map<String, ConfigAdapter> adapterOf, String label) throws IOException
	{
		boolean liveOk = true;
		if (!live.isEmpty())
		{
			liveOk = this.applyLive(report, instance, live, adapterOf, label);
		}
		if (!staged.isEmpty())
		{
			if (liveOk)
			{
				this.pending.stage(report.id, label, staged);
				for (WriteOp op : staged)
				{
					EntryResult r = report.entry(op.entryId()).orElseThrow();
					r.outcome = Outcome.PENDING_RESTART;
					r.message = "Will be applied on next launch, before mods load";
				}
			}
			else
			{
				for (WriteOp op : staged)
				{
					EntryResult r = report.entry(op.entryId()).orElseThrow();
					r.outcome = Outcome.SKIPPED;
					r.message = "Not applied: the import was aborted and rolled back";
				}
			}
		}
		boolean anyFailed = report.entries.stream().anyMatch(r -> r.outcome == Outcome.FAILED || r.outcome == Outcome.ROLLED_BACK);
		report.status = !liveOk ? "failed" : (!staged.isEmpty() ? "pending_restart" : (anyFailed ? "completed_with_errors" : "completed"));
		report.save(this.paths);
		try
		{
			this.transaction.backups().prune(this.backupRetention);
		}
		catch (IOException e)
		{
			report.messages.add("Could not prune old backups: " + e.getMessage());
		}
	}

	private boolean applyLive(ImportReport report, InstanceInfo instance, List<WriteOp> live, Map<String, ConfigAdapter> adapterOf, String label) throws IOException
	{
		BackupInfo backup;
		try
		{
			backup = this.transaction.apply(live, label);
			report.liveBackupId = backup.id();
		}
		catch (TransactionException e)
		{
			markLive(report, live, e.rolledBack() ? Outcome.ROLLED_BACK : Outcome.FAILED, e.getMessage());
			report.messages.add(e.getMessage());
			return false;
		}

		Map<ConfigAdapter, List<WriteOp>> byAdapter = groupByAdapter(live, adapterOf);
		try
		{
			for (var g : byAdapter.entrySet())
			{
				List<Verification> verifs = g.getKey().afterLiveWrite(g.getValue(), instance);
				for (WriteOp op : g.getValue())
				{
					EntryResult r = report.entry(op.entryId()).orElseThrow();
					r.outcome = Outcome.APPLIED;
					r.message = "Applied";
					verifs.stream().filter(v -> op.entryId().equals(v.entryId())).forEach(r.verifications::add);
				}
			}
			return true;
		}
		catch (Exception reloadFailure)
		{
			String msg = "Reloading the imported settings failed (" + reloadFailure + "); all live changes were rolled back";
			try
			{
				this.transaction.rollback(backup, label, reloadFailure);
			}
			catch (TransactionException te)
			{
				msg = te.rolledBack() ? msg : te.getMessage();
			}
			// Best effort: make the running game re-read the restored files.
			for (var g : byAdapter.entrySet())
			{
				try
				{
					g.getKey().afterLiveWrite(g.getValue(), instance);
				}
				catch (Exception ignored)
				{
				}
			}
			markLive(report, live, Outcome.ROLLED_BACK, msg);
			report.messages.add(msg);
			return false;
		}
	}

	private static Map<ConfigAdapter, List<WriteOp>> groupByAdapter(List<WriteOp> ops, Map<String, ConfigAdapter> adapterOf)
	{
		Map<ConfigAdapter, List<WriteOp>> m = new LinkedHashMap<>();
		for (WriteOp op : ops) m.computeIfAbsent(adapterOf.get(op.entryId()), k -> new ArrayList<>()).add(op);
		return m;
	}

	private static void markLive(ImportReport report, List<WriteOp> live, Outcome outcome, String msg)
	{
		for (WriteOp op : live)
		{
			report.entry(op.entryId()).ifPresent(r -> {
				r.outcome = outcome;
				r.message = msg;
			});
		}
	}

	private static boolean sameAsCurrent(InstanceInfo instance, String rel, byte[] content)
	{
		try
		{
			Path p = SafePaths.resolveForWrite(instance.gameDir(), rel);
			if (content == null) return !Files.exists(p);
			return Files.isRegularFile(p) && Arrays.equals(Files.readAllBytes(p), content);
		}
		catch (IOException e)
		{
			return false;
		}
	}

	private static ExportEntry probeEntry(String path, String adapterId)
	{
		String type = io.github.izuulo.umcm.core.adapters.VanillaOptionsAdapter.ID.equals(adapterId)
			? ExportEntry.TYPE_VANILLA_OPTIONS : ExportEntry.TYPE_FILE;
		return new ExportEntry("restore:" + path, type, path, null, null, Attribution.NONE, adapterId, Category.MOD_CONFIG, 0, null);
	}

	private static ImportReport newReport(String kind, String sourceName)
	{
		ImportReport report = new ImportReport();
		Instant now = Instant.now();
		report.id = kind + "-" + ID_FORMAT.format(now) + "-" + Integer.toHexString((int) (System.nanoTime() & 0xffff));
		report.kind = kind;
		report.createdAt = now.toString();
		report.sourceName = sourceName;
		report.status = "in_progress";
		return report;
	}
}
