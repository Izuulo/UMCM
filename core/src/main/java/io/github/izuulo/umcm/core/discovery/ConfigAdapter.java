package io.github.izuulo.umcm.core.discovery;

import io.github.izuulo.umcm.core.apply.ApplyMode;
import io.github.izuulo.umcm.core.apply.Verification;
import io.github.izuulo.umcm.core.apply.WriteOp;
import io.github.izuulo.umcm.core.importing.PrepareContext;
import io.github.izuulo.umcm.core.importing.PreparedWrite;
import io.github.izuulo.umcm.core.model.ExportEntry;
import io.github.izuulo.umcm.core.model.InstanceInfo;
import io.github.izuulo.umcm.core.util.SafePaths;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;

/**
 * Handles one configuration system or one specific mod. Adapters run in {@link #priority()} order during
 * discovery; each one claims the paths it understands so later (more generic) adapters skip them.
 * Mod-specific adapters are optional: anything unclaimed is handled by the generic file adapter.
 */
public interface ConfigAdapter
{
	String id();

	/** Lower runs first. Built-ins: vanilla 10-20, mod-specific 50, declared 80, generic 1000+. */
	default int priority()
	{
		return 500;
	}

	void discover(DiscoveryContext ctx) throws IOException;

	/** The bytes stored in the archive for an entry this adapter discovered. Default: the file's content. */
	default byte[] exportPayload(ExportEntry entry, InstanceInfo instance) throws IOException
	{
		return Files.readAllBytes(SafePaths.resolveForWrite(instance.gameDir(), entry.path()));
	}

	/** Whether this adapter can import the given entry in this instance. */
	default boolean canImport(ExportEntry entry, InstanceInfo instance)
	{
		return ExportEntry.TYPE_FILE.equals(entry.type());
	}

	default ApplyMode applyMode(ExportEntry entry, InstanceInfo instance)
	{
		return ApplyMode.NEXT_LAUNCH;
	}

	/** Turns the archived payload into the bytes to write. Default: unchanged. */
	default PreparedWrite prepare(ExportEntry entry, byte[] payload, PrepareContext ctx) throws IOException
	{
		return PreparedWrite.of(payload);
	}

	/**
	 * Called after this adapter's {@link ApplyMode#LIVE} writes are on disk: reload them into the running game
	 * and report what actually took effect. Throwing triggers a rollback of the whole live transaction.
	 */
	default List<Verification> afterLiveWrite(List<WriteOp> ops, InstanceInfo instance) throws Exception
	{
		return ops.stream()
			.map(op -> new Verification(op.entryId(), op.path(), null, Verification.Status.UNVERIFIED, "Written; no live reload available"))
			.toList();
	}
}
