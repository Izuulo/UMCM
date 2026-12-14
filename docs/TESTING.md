# Phase 4: Testing

Two layers, both automated:

1. **Engine tests** (`core/src/test`, JUnit 6, ~1 s): build fake instances in temp directories and run the
   real export → read → plan → execute → next-launch apply → post-startup verification pipeline.
2. **Client game test** (`src/gametest`, Fabric client game test API): boots the real Minecraft 26.4 client
   with **MaLiLib**, drives UMCM, and asserts on the
   game's in-memory state. It also writes screenshots of every UMCM screen.

```sh
./gradlew :core:test           # engine
./gradlew :26.4:runClientGameTest                 # real client for one version (opens a game window for ~1-2 minutes)
UMCM_CROSS_IMPORT=/path/to/export.umcm \
  ./gradlew :26.4:runClientGameTest               # additionally imports an export made by another Minecraft version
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
| **Mod settings correctly applied** | Byte-exact file assertions in `roundTripIntoDifferentInstance`. In-game: a MaLiLib-managed option (UMCM's own `config/umcm.json`) is asserted on the mod's in-memory config after import |
| **Settings requiring restart/reload** | Generic configs are `PENDING_RESTART` until `PendingApplier.onStartup` runs; the in-game test asserts vanilla and MaLiLib entries are `APPLIED` live |
| "Reproduces the original settings rather than simply reporting success" | Post-startup verification: `verifyAfterStartup` distinguishes kept (VERIFIED), reformatted-only (VERIFIED, semantic JSON compare) and rewritten (ADJUSTED). Vanilla verification compares the game's own re-serialization of its in-memory options; clamped values become ADJUSTED, unknown keys NOT_RECOGNIZED |
| Secrets never leak | `exportNeverContainsSecretsOrInstanceState`, `discoveryClassifiesAndAttributes` |

The file classification and attribution rules are tested against file names observed in real instances
(`RulesAndMatchingTest`).

## Latest results (2026-12-14, macOS arm64)

- `:core:test`: **23/23 passed**.
- `runClientGameTest` in the real client, **PASS on every supported version**:

  | Minecraft | MaLiLib | Java | Result |
  |---|---|---|---|
  | 1.21.11 | 0.27.21 | 21 bytecode | PASS |
  | 26.1.2 | 0.28.13 | 25 | PASS |
  | 26.2 | 0.29.7 | 25 | PASS |
  | 26.3 | 0.30.3 | 25 | PASS |
  | 26.4 | 0.31.0 | 25 | PASS |

  Each run covers:
  - **Live import:** export → diverge → import. Render distance, master volume, jump key and a MaLiLib-managed
    option (`config/umcm.json` `Generic.exportServerListByDefault`) are asserted on the **live** game/mod objects;
    both entries report `APPLIED` + verified.
  - **World join/leave:** MaLiLib reloads on join and re-saves every config on exit; the import survives.
  - **GUI Scale:** at 1920×1080 with GUI Scale 2, 3 and Auto, every UMCM screen uses the game's scale and lays
    itself out for the scaled window size.
  - **Screenshots** of all screens in `versions/<mc>/build/run/clientGameTest/screenshots/`.
- **Cross-version import (real clients):** an export produced by the 1.21.11 client (data version 4671) was
  imported into the 26.4 client (5136). It was recognized as older and upgraded through Minecraft's own
  DataFixer, and render distance, volume and keybind were confirmed on the live 26.4 game. Options that no
  longer exist in 26.4 (`touchscreen`, `rawMouseInput`) are reported as *not recognized*. This run found and
  fixed a false "adjusted" report: the DataFixer had introduced a hardware-specific key after filtering.

Known test-environment note: `TestServerConnection.waitForChunksRender()` times out under MoltenVK on macOS,
so the world step waits a fixed 100 ticks instead.

## Not yet automated

- A true two-instance run with a **restart in between** in the real client (the next-launch path is covered
  by engine tests that simulate the restart via `PendingApplier.onStartup`, but not by a real relaunch).
- Non-MaLiLib mods with real configs (e.g. Sodium, Iris) in the game test.
