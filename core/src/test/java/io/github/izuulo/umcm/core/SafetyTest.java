package io.github.izuulo.umcm.core;

import io.github.izuulo.umcm.core.adapters.VanillaRuntime;
import io.github.izuulo.umcm.core.apply.ApplyMode;
import io.github.izuulo.umcm.core.apply.BackupInfo;
import io.github.izuulo.umcm.core.apply.Journal;
import io.github.izuulo.umcm.core.apply.Transaction;
import io.github.izuulo.umcm.core.apply.TransactionException;
import io.github.izuulo.umcm.core.apply.Verification;
import io.github.izuulo.umcm.core.apply.WriteOp;
import io.github.izuulo.umcm.core.export.ExportOptions;
import io.github.izuulo.umcm.core.format.UmcmFormatException;
import io.github.izuulo.umcm.core.format.UmcmReader;
import io.github.izuulo.umcm.core.importing.ImportExecutor;
import io.github.izuulo.umcm.core.importing.ImportOptions;
import io.github.izuulo.umcm.core.importing.ImportPlan;
import io.github.izuulo.umcm.core.importing.PendingApplier;
import io.github.izuulo.umcm.core.report.EntryResult;
import io.github.izuulo.umcm.core.report.ImportReport;
import io.github.izuulo.umcm.core.report.Outcome;
import io.github.izuulo.umcm.core.util.AtomicFiles;
import io.github.izuulo.umcm.core.util.Json;
import io.github.izuulo.umcm.core.vanilla.OptionsFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class SafetyTest
{
	@TempDir Path tmp;

	private TestInstance source() throws IOException
	{
		return new TestInstance(Files.createDirectories(this.tmp.resolve("src"))).mod("blueprints", "0.30.0").mod("jei", "1")
			.file("options.txt", "version:5136\nrenderDistance:16\nguiScale:3\nkey_key.jump:key.keyboard.space\n")
			.file("config/blueprints.json", "{\"a\":1}")
			.file("config/jei/jei-client.ini", "x=1\n");
	}

	private Path export(TestInstance t) throws Exception
	{
		Umcm u = t.umcm();
		return u.export(u.discover(), ExportOptions.defaults("e")).file();
	}

	// ---- archive validation ----

	private static Map<String, byte[]> unzip(Path p) throws IOException
	{
		Map<String, byte[]> m = new LinkedHashMap<>();
		try (ZipInputStream z = new ZipInputStream(Files.newInputStream(p)))
		{
			ZipEntry e;
			while ((e = z.getNextEntry()) != null) m.put(e.getName(), z.readAllBytes());
		}
		return m;
	}

	private static Path zip(Path p, Map<String, byte[]> m) throws IOException
	{
		ByteArrayOutputStream bos = new ByteArrayOutputStream();
		try (ZipOutputStream z = new ZipOutputStream(bos))
		{
			for (var e : m.entrySet())
			{
				z.putNextEntry(new ZipEntry(e.getKey()));
				z.write(e.getValue());
				z.closeEntry();
			}
		}
		Files.write(p, bos.toByteArray());
		return p;
	}

	private static String manifest(Map<String, byte[]> m)
	{
		return new String(m.get("manifest.json"), StandardCharsets.UTF_8);
	}

	private UmcmFormatException assertRejected(Path file)
	{
		return assertThrows(UmcmFormatException.class, () -> UmcmReader.read(file));
	}

	@Test
	void rejectsGarbageAndTruncatedFiles() throws Exception
	{
		Path garbage = Files.write(this.tmp.resolve("g.umcm"), "definitely not a zip".getBytes());
		assertRejected(garbage);

		Path good = export(source());
		byte[] bytes = Files.readAllBytes(good);
		Path truncated = Files.write(this.tmp.resolve("t.umcm"), java.util.Arrays.copyOf(bytes, bytes.length / 2));
		assertRejected(truncated);

		Path empty = Files.write(this.tmp.resolve("e.umcm"), new byte[0]);
		assertRejected(empty);
	}

	@Test
	void rejectsTamperedOrIncompleteExports() throws Exception
	{
		Map<String, byte[]> m = unzip(export(source()));

		Map<String, byte[]> tampered = new LinkedHashMap<>(m);
		tampered.put("files/config/blueprints.json", "{\"a\":999}".getBytes());
		UmcmFormatException ex = assertRejected(zip(this.tmp.resolve("tampered.umcm"), tampered));
		assertTrue(ex.getMessage().contains("checksum"), ex.getMessage());

		Map<String, byte[]> incomplete = new LinkedHashMap<>(m);
		incomplete.remove("files/config/jei/jei-client.ini");
		ex = assertRejected(zip(this.tmp.resolve("incomplete.umcm"), incomplete));
		assertTrue(ex.getMessage().contains("missing"), ex.getMessage());

		Map<String, byte[]> noManifest = new LinkedHashMap<>(m);
		noManifest.remove("manifest.json");
		assertRejected(zip(this.tmp.resolve("nomanifest.umcm"), noManifest));
	}

	@Test
	void rejectsUnsafeTargetPaths() throws Exception
	{
		Map<String, byte[]> m = unzip(export(source()));
		for (String evil : List.of("../../evil.txt", "mods/evil.jar", "/etc/evil", "config/evil.sh"))
		{
			Map<String, byte[]> bad = new LinkedHashMap<>(m);
			bad.put("manifest.json", manifest(m).replace("\"path\": \"config/blueprints.json\"", "\"path\": \"" + evil + "\"").getBytes());
			UmcmFormatException ex = assertRejected(zip(this.tmp.resolve("evil.umcm"), bad));
			assertTrue(ex.getMessage().contains("unsafe"), evil + " → " + ex.getMessage());
		}
	}

	@Test
	void rejectsNewerFormatWithClearMessage() throws Exception
	{
		Map<String, byte[]> m = unzip(export(source()));
		m.put("manifest.json", manifest(m).replace("\"formatVersion\": 1", "\"formatVersion\": 99").getBytes());
		UmcmFormatException ex = assertRejected(zip(this.tmp.resolve("future.umcm"), m));
		assertTrue(ex.getMessage().contains("Update UMCM"), ex.getMessage());
	}

	@Test
	void toleratesUnknownFieldsAndEntryTypes() throws Exception
	{
		Map<String, byte[]> m = unzip(export(source()));
		var root = com.google.gson.JsonParser.parseString(manifest(m)).getAsJsonObject();
		root.addProperty("someFutureField", "x");
		var entry = new com.google.gson.JsonObject();
		entry.addProperty("id", "future:thing");
		entry.addProperty("type", "future-type");
		entry.addProperty("path", "config/future.dat");
		entry.addProperty("payload", "future/thing");
		entry.addProperty("sha256", io.github.izuulo.umcm.core.util.Hashing.sha256("hi".getBytes()));
		entry.addProperty("size", 2);
		entry.addProperty("category", "SOME_FUTURE_CATEGORY");
		root.getAsJsonArray("entries").add(entry);
		m.put("manifest.json", Json.GSON.toJson(root).getBytes());
		m.put("future/thing", "hi".getBytes());
		Path f = zip(this.tmp.resolve("future-ok.umcm"), m);

		TestInstance dest = new TestInstance(Files.createDirectories(this.tmp.resolve("dest"))).mod("blueprints", "0.30.0");
		Umcm u = dest.umcm();
		ImportPlan plan = u.plan(u.read(f), ImportOptions.defaults());
		// The unknown type falls back to the generic file adapter only if it is a file; it is not → unsupported
		assertEquals(ImportPlan.Action.UNSUPPORTED, plan.entries().stream().filter(p -> p.entry().id().equals("future:thing")).findFirst().orElseThrow().action());
	}

	// ---- transactions ----

	@Test
	void failedTransactionRestoresEverything() throws Exception
	{
		TestInstance t = new TestInstance(Files.createDirectories(this.tmp.resolve("tx")))
			.file("config/a.json", "old-a").file("config/plainfile", "x");
		Transaction txn = new Transaction(t.paths());
		List<WriteOp> ops = List.of(
			new WriteOp("config/a.json", "new-a".getBytes(), "generic", "a", ApplyMode.NEXT_LAUNCH),
			new WriteOp("config/new.json", "created".getBytes(), "generic", "n", ApplyMode.NEXT_LAUNCH),
			// parent is a regular file → the third write fails after the first two succeeded
			new WriteOp("config/plainfile/child.json", "boom".getBytes(), "generic", "b", ApplyMode.NEXT_LAUNCH));
		TransactionException ex = assertThrows(TransactionException.class, () -> txn.apply(ops, "test"));
		assertTrue(ex.rolledBack());
		assertEquals("old-a", t.read("config/a.json"));
		assertFalse(t.exists("config/new.json"), "file created by the failed transaction is removed");
		assertEquals("x", t.read("config/plainfile"));
		assertEquals(Journal.State.ROLLED_BACK, txn.readJournal().orElseThrow().state());
	}

	@Test
	void unbackupableTargetAbortsBeforeAnyWrite() throws Exception
	{
		TestInstance t = new TestInstance(Files.createDirectories(this.tmp.resolve("tx2")))
			.file("config/a.json", "old-a").file("config/blocker/inner.txt", "x");
		Transaction txn = new Transaction(t.paths());
		List<WriteOp> ops = List.of(
			new WriteOp("config/a.json", "new-a".getBytes(), "generic", "a", ApplyMode.NEXT_LAUNCH),
			new WriteOp("config/blocker", "boom".getBytes(), "generic", "b", ApplyMode.NEXT_LAUNCH));
		assertThrows(IOException.class, () -> txn.apply(ops, "test"));
		assertEquals("old-a", t.read("config/a.json"));
		assertTrue(txn.readJournal().isEmpty(), "nothing started");
		assertTrue(txn.backups().list().isEmpty(), "no partial backup left behind");
	}

	@Test
	void interruptedTransactionIsRolledBackAtStartup() throws Exception
	{
		TestInstance t = new TestInstance(Files.createDirectories(this.tmp.resolve("crash"))).file("config/a.json", "old");
		Transaction txn = new Transaction(t.paths());
		List<WriteOp> ops = List.of(new WriteOp("config/a.json", "new".getBytes(), "generic", "a", ApplyMode.NEXT_LAUNCH),
			new WriteOp("config/b.json", "new-b".getBytes(), "generic", "b", ApplyMode.NEXT_LAUNCH));
		BackupInfo backup = txn.apply(ops, "crashy");
		// Simulate a crash between "writing files" and "commit": files changed, journal still APPLYING
		AtomicFiles.writeString(t.paths().journal(), Json.GSON.toJson(new Journal("tx", backup.id(), Journal.State.APPLYING, "crashy")));

		PendingApplier.StartupResult r = PendingApplier.onStartup(t.paths());
		assertTrue(r.recoveredCrash().isPresent());
		assertEquals("old", t.read("config/a.json"));
		assertFalse(t.exists("config/b.json"));
		assertEquals(Journal.State.ROLLED_BACK, txn.readJournal().orElseThrow().state());
	}

	@Test
	void restoreBackupUndoesAnImport() throws Exception
	{
		TestInstance src = source();
		Path f = export(src);
		TestInstance dest = new TestInstance(Files.createDirectories(this.tmp.resolve("d2"))).mod("blueprints", "0.30.0").mod("jei", "1")
			.file("options.txt", "version:5136\nrenderDistance:4\n").file("config/blueprints.json", "{\"a\":0}");
		Umcm u = dest.umcm();
		u.execute(u.plan(u.read(f), ImportOptions.defaults()), 10);
		PendingApplier.onStartup(dest.paths());
		assertEquals("{\"a\":1}", dest.read("config/blueprints.json"));
		assertTrue(dest.exists("config/jei/jei-client.ini"));

		ImportReport last = ImportReport.latest(dest.paths()).orElseThrow();
		BackupInfo launchBackup = new io.github.izuulo.umcm.core.apply.BackupManager(dest.paths()).get(last.launchBackupId).orElseThrow();
		ImportReport restore = new ImportExecutor(dest.paths(), u.adapters()).restore(launchBackup, dest.info());
		assertEquals("restore", restore.kind);
		PendingApplier.onStartup(dest.paths());
		assertEquals("{\"a\":0}", dest.read("config/blueprints.json"));
		assertFalse(dest.exists("config/jei/jei-client.ini"), "file that did not exist before is removed again");
		assertEquals("4", OptionsFile.parse(dest.read("options.txt")).get("renderDistance"));
	}

	// ---- live vanilla application (fake game runtime) ----

	/** Mimics Options.load()/save(): clamps renderDistance to 12 and forgets keybinds of unknown mods. */
	static final class FakeRuntime implements VanillaRuntime
	{
		final Path gameDir;
		int upgradedFrom = -1;
		boolean failReload;
		int reloads;

		FakeRuntime(Path gameDir)
		{
			this.gameDir = gameDir;
		}

		@Override
		public Map<String, String> upgrade(Map<String, String> options, int fromDataVersion)
		{
			this.upgradedFrom = fromDataVersion;
			Map<String, String> out = new LinkedHashMap<>(options);
			String old = out.remove("oldKeyName");
			if (old != null) out.put("newKeyName", old);
			// Like the real DataFixer: may introduce new keys, including hardware-specific ones.
			out.put("preferredGraphicsBackend", "default");
			return out;
		}

		@Override
		public Map<String, String> reloadAndSnapshot() throws Exception
		{
			this.reloads++;
			if (this.failReload) throw new IllegalStateException("simulated reload crash");
			Map<String, String> m = OptionsFile.parse(Files.readString(this.gameDir.resolve("options.txt")));
			m.computeIfPresent("renderDistance", (k, v) -> String.valueOf(Math.min(12, Integer.parseInt(v))));
			m.keySet().removeIf(k -> k.startsWith("key_key.unknownmod"));
			m.computeIfPresent("lang", (k, v) -> v.replace("\"", "")); // same value, different quoting
			return m;
		}

		@Override
		public void saveToDisk() {}
	}

	@Test
	void liveVanillaImportIsVerifiedAgainstTheGame() throws Exception
	{
		TestInstance src = new TestInstance(Files.createDirectories(this.tmp.resolve("s3")))
			.file("options.txt", "version:5100\nrenderDistance:32\nguiScale:4\nkey_key.unknownmod.x:key.keyboard.k\noldKeyName:7\nlang:\"de_de\"\n");
		src.dataVersion = 5100;
		src.minecraftVersion = "26.3";
		Path f = export(src);

		TestInstance dest = new TestInstance(Files.createDirectories(this.tmp.resolve("d3")))
			.file("options.txt", "version:5136\nrenderDistance:8\nguiScale:2\n");
		FakeRuntime rt = new FakeRuntime(dest.dir);
		dest.runtime = rt;
		Umcm u = dest.umcm();
		ImportPlan plan = u.plan(u.read(f), ImportOptions.defaults());
		assertEquals(ImportPlan.VersionRelation.SOURCE_OLDER, plan.minecraftVersion());
		assertFalse(plan.requiresRestart(), "vanilla-only import applies live");

		ImportReport report = u.execute(plan, 10);
		assertEquals("completed", report.status);
		assertEquals(5100, rt.upgradedFrom, "DataFixer path used for older exports");
		Map<String, String> written = OptionsFile.parse(dest.read("options.txt"));
		assertEquals("7", written.get("newKeyName"));
		assertNull(written.get("preferredGraphicsBackend"), "hardware-specific key added by the DataFixer is filtered out too");
		assertEquals("5136", written.get("version"));

		EntryResult vr = report.entries.getFirst();
		assertEquals(Outcome.APPLIED, vr.outcome);
		assertTrue(vr.verifications.stream().anyMatch(v -> "renderDistance".equals(v.key()) && v.status() == Verification.Status.ADJUSTED));
		assertTrue(vr.verifications.stream().anyMatch(v -> "key_key.unknownmod.x".equals(v.key()) && v.status() == Verification.Status.NOT_RECOGNIZED));
		assertTrue(vr.verifications.stream().noneMatch(v -> "guiScale".equals(v.key())), "guiScale took effect → no complaint");
		assertTrue(vr.verifications.stream().noneMatch(v -> "lang".equals(v.key())), "quoting differences are not reported as adjustments");
		assertTrue(report.liveBackupId != null);
	}

	@Test
	void failedLiveReloadRollsBackAndAbortsStagedPart() throws Exception
	{
		TestInstance src = source();
		Path f = export(src);
		TestInstance dest = new TestInstance(Files.createDirectories(this.tmp.resolve("d4"))).mod("blueprints", "0.30.0").mod("jei", "1")
			.file("options.txt", "version:5136\nrenderDistance:8\n").file("config/blueprints.json", "{\"a\":0}");
		FakeRuntime rt = new FakeRuntime(dest.dir);
		rt.failReload = true;
		dest.runtime = rt;
		Umcm u = dest.umcm();
		ImportReport report = u.execute(u.plan(u.read(f), ImportOptions.defaults()), 10);

		assertEquals("failed", report.status);
		assertEquals("version:5136\nrenderDistance:8\n", dest.read("options.txt"), "options.txt restored byte-for-byte");
		assertTrue(rt.reloads >= 2, "game told to re-read the restored file");
		assertTrue(new io.github.izuulo.umcm.core.apply.PendingStore(dest.paths()).read().isEmpty(), "staged part not kept");
		assertTrue(report.entries.stream().filter(e -> e.path.equals("config/blueprints.json")).allMatch(e -> e.outcome == Outcome.SKIPPED));
		PendingApplier.onStartup(dest.paths());
		assertEquals("{\"a\":0}", dest.read("config/blueprints.json"));
	}

	@Test
	void failureAtLaunchAlsoRestoresTheLivePart() throws Exception
	{
		TestInstance src = source();
		Path f = export(src);
		TestInstance dest = new TestInstance(Files.createDirectories(this.tmp.resolve("d5"))).mod("blueprints", "0.30.0").mod("jei", "1")
			.file("options.txt", "version:5136\nrenderDistance:8\n");
		dest.runtime = new FakeRuntime(dest.dir);
		Umcm u = dest.umcm();
		ImportReport report = u.execute(u.plan(u.read(f), ImportOptions.defaults()), 10);
		assertEquals("pending_restart", report.status);
		assertEquals("16", OptionsFile.parse(dest.read("options.txt")).get("renderDistance"), "live part applied");

		// Before the restart, something makes a staged target unwritable: a directory in the way.
		Files.createDirectories(dest.dir.resolve("config/blueprints.json/oops"));
		PendingApplier.StartupResult r = PendingApplier.onStartup(dest.paths());
		ImportReport after = r.report().orElseThrow();
		assertEquals("failed", after.status);
		assertEquals("version:5136\nrenderDistance:8\n", dest.read("options.txt"), "live part rolled back too");
		assertFalse(dest.exists("config/jei/jei-client.ini"));
	}

	@Test
	void corruptBackupIsDetected() throws Exception
	{
		TestInstance t = new TestInstance(Files.createDirectories(this.tmp.resolve("cb"))).file("config/a.json", "old");
		Transaction txn = new Transaction(t.paths());
		BackupInfo b = txn.apply(List.of(new WriteOp("config/a.json", "new".getBytes(), "generic", "a", ApplyMode.NEXT_LAUNCH)), "x");
		Files.writeString(t.paths().backups().resolve(b.id()).resolve("files/config/a.json"), "corrupted");
		assertThrows(IOException.class, () -> txn.backups().restoreFiles(b));
		assertEquals("new", t.read("config/a.json"), "nothing restored from a corrupt backup");
	}
}
