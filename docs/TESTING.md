# Phase 4: Testing

Two layers, both automated:

1. **Engine tests** (`core/src/test`, JUnit 6, ~1 s): build fake instances in temp directories and run the
   real export → read → plan → execute → next-launch apply → post-startup verification pipeline.
2. **Client game test** (`src/gametest`, Fabric client game test API): boots the real Minecraft 26.4 client
   with real **Litematica 0.30.0 + Tweakeroo 0.31.1 + MaLiLib 0.31.0**, drives UMCM, and asserts on the
   game's in-memory state. It also writes screenshots of every UMCM screen.

```sh
./gradlew :core:test           # engine
./gradlew runClientGameTest    # real client (opens a game window for ~1-2 minutes)
```

## PRD Phase 4 scenarios → tests

| PRD scenario | Where it is covered |
|---|---|
| Export/import into an identical instance | `PipelineTest.importIntoIdenticalInstanceIsUnchanged`: everything reports *identical*, nothing is written or staged |
| Importing into an instance with **missing mods** | `PipelineTest.roundTripIntoDifferentInstance`: the missing mod's file is skipped and reported (`Presence.MISSING`); `optionalCategoriesAndMissingModsCanBeIncluded` covers opting in |
| Importing into an instance with **additional mods** | `roundTripIntoDifferentInstance`: `extramod`'s config is untouched and reported as `ONLY_HERE` |
| **Different Minecraft versions** | `SafetyTest.liveVanillaImportIsVerifiedAgainstTheGame`: older export → DataFixer path invoked, renamed key migrated, written with the current data version. A newer export is flagged `SOURCE_NEWER` |
| **Different versions of the same mod** | `roundTripIntoDifferentInstance`: the sodium 0.9.4 → 0.9.5 mismatch is flagged per entry and per mod |
| **Corrupted** files | `SafetyTest.rejectsGarbageAndTruncatedFiles`: garbage, truncated and empty files are rejected with a message |
| **Incomplete** exports | `SafetyTest.rejectsTamperedOrIncompleteExports`: missing payload, modified payload (checksum), missing manifest |
| Malicious exports | `SafetyTest.rejectsUnsafeTargetPaths`: `../`, absolute paths, `mods/*.jar`, `*.sh` are all rejected before anything is written |
| Format evolution | `rejectsNewerFormatWithClearMessage` ("Update UMCM"); `toleratesUnknownFieldsAndEntryTypes` (unknown fields ignored, unknown entry types reported as unsupported) |
| **Failed imports** | `failedTransactionRestoresEverything` (failure on the 3rd of 3 writes → all restored, created files removed); `unbackupableTargetAbortsBeforeAnyWrite`; `failedLiveReloadRollsBackAndAbortsStagedPart`; `failureAtLaunchAlsoRestoresTheLivePart` |
| Crash mid-import | `interruptedTransactionIsRolledBackAtStartup` |
| **Backups and restoration** | `restoreBackupUndoesAnImport` (restore removes files the import created and restores the old ones); `corruptBackupIsDetected` |
| **Vanilla settings correctly transferred** | `roundTripIntoDifferentInstance`: portable keys transferred; machine-specific and instance-state keys keep the destination's values. `optionGroupsSelectVanillaSubsets`. In-game: render distance, master volume and jump key asserted on the live `Options` object |
| **Mod settings correctly applied** | Byte-exact file assertions in `roundTripIntoDifferentInstance`. In-game: a Tweakeroo option is asserted on Tweakeroo's in-memory config after import |
| **Settings requiring restart/reload** | Generic configs are `PENDING_RESTART` until `PendingApplier.onStartup` runs; the in-game test asserts vanilla and MaLiLib entries are `APPLIED` live |
| "Reproduces the original settings rather than simply reporting success" | Post-startup verification: `verifyAfterStartup` distinguishes kept (VERIFIED), reformatted-only (VERIFIED, semantic JSON compare) and rewritten (ADJUSTED). Vanilla verification compares the game's own re-serialization of its in-memory options; clamped values become ADJUSTED, unknown keys NOT_RECOGNIZED |
| Secrets never leak | `exportNeverContainsSecretsOrInstanceState`, `discoveryClassifiesAndAttributes` |

The file classification and attribution rules are tested against file names observed in real instances
(`RulesAndMatchingTest`).

## Latest results (2026-12-14, macOS arm64, Java 25)

- `:core:test`: **23/23 passed**.
- `runClientGameTest`: **PASS** in the real 26.4 client with Litematica 0.30.0, Tweakeroo 0.31.1 and MaLiLib 0.31.0:
  - export → diverge → import: render distance, master volume, jump key and a Tweakeroo option (`Generic.accuratePlacementProtocol`)
    are asserted on the **live** game/mod objects after import; vanilla and Tweakeroo entries report `APPLIED` + verified;
  - a singleplayer world join/leave (MaLiLib reloads on join and re-saves every config on exit) does not undo the import;
  - **GUI Scale:** at 1920×1080 with GUI Scale 2, 3 and Auto, every UMCM screen is asserted to use the game's
    scale factor and to lay itself out for the scaled window size (like every vanilla/MaLiLib screen);
  - screenshots of all screens: `build/run/clientGameTest/screenshots/` (main menu, export, import browser, preview,
    compatibility, settings, report, manage, in-world).

Known test-environment note: `TestServerConnection.waitForChunksRender()` times out under MoltenVK on macOS,
so the world step waits a fixed 100 ticks instead.

## Not yet automated

- A true two-instance run with a **restart in between** in the real client (the next-launch path is covered
  by engine tests that simulate the restart via `PendingApplier.onStartup`, but not by a real relaunch).
- Non-MaLiLib mods with real configs (e.g. Sodium, Iris) in the game test.
