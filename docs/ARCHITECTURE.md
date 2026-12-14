# Phase 2: Architecture & Decisions

## Supported versions

One source tree, one jar per MaLiLib line, built with Stonecutter and `loom-back-compat`:

| Minecraft | MaLiLib | Java | Loom variant |
|---|---|---|---|
| 1.21.11 | 0.27.x | 21 | `fabric-loom-remap` (obfuscated, Mojang mappings) |
| 26.1.x | 0.28.x | 25 | `fabric-loom` (unobfuscated) |
| 26.2 | 0.29.x | 25 | `fabric-loom` |
| 26.3 | 0.30.x | 25 | `fabric-loom` |
| 26.4 | 0.31.x | 25 | `fabric-loom` |

`:core` is compiled for Java 21 and is identical in every jar. The version-specific code is small and kept
in a few places:

- `compat/McCompat`: the open screen (`mc.screen` until 26.1, `mc.gui.screen()` from 26.2)
- `compat/Buttons`: MaLiLib button listener (void listener until 0.30, boolean handler in 0.31)
- `WidgetRow` / `GuiMainMenu`: MaLiLib 0.31 dropped mouse coordinates from `render` / `drawContents`
- `GuiImportBrowser`: drag & drop needs MaLiLib 0.29+ (26.2+); older versions use Browse or a pasted path

Drawing goes through MaLiLib's `RenderUtils`, whose signatures are the same on all versions.

## Module layout

```
core/      Pure Java 25, no Minecraft or Fabric imports. Format, discovery, attribution, import planning,
           transactional apply, backups, reports. Unit-tested with JUnit on temp directories.
src/       Fabric mod (client-only). Instance info from FabricLoader, vanilla options adapter, MaLiLib
           adapter, pre-launch staged apply, MaLiLib GUI.
```

**Why:** the transfer engine is where correctness matters and where most tests live. Keeping it free of
Minecraft types means it can be tested in milliseconds, survives Minecraft updates unchanged, and could
back a future NeoForge or standalone CLI frontend. Only thin adapters touch game code.

## The `.umcm` file format

A ZIP archive (`<name>.umcm`):

```
manifest.json            metadata + entry index (UTF-8 JSON, pretty-printed)
vanilla/options.json     {"dataVersion": 5136, "options": {"key": "raw value", ...}}
files/<relative path>    raw bytes of each exported config file, e.g. files/config/examplemod.json
```

`manifest.json`:

```json
{
  "format": "umcm",
  "formatVersion": 1,
  "name": "My setup",
  "createdAt": "2026-12-14T12:00:00Z",
  "generator": {"id": "umcm", "version": "0.1.0"},
  "source": {"minecraftVersion": "26.4", "dataVersion": 5136,
             "loader": {"id": "fabric", "version": "0.20.1"}},
  "mods": [{"id": "examplemod", "version": "1.2.0", "name": "Example Mod"}],
  "entries": [{
     "id": "file:config/examplemod.json",
     "type": "file",
     "path": "config/examplemod.json",
     "owner": "examplemod",
     "attribution": "adapter",
     "adapter": "malilib",
     "category": "mod_config",
     "size": 1234,
     "sha256": "…"
  }],
  "extensions": {}
}
```

**Decision: ZIP + JSON manifest + raw payloads.** Alternatives considered:

| Option | Rejected because |
|---|---|
| One big JSON with each file inlined as a string | binary/odd-encoding configs need base64; big files bloat; harder to diff entries |
| Parse every config (TOML/JSON5/properties…) into one unified tree | needs a parser per format, loses comments/formatting, and **re-serializing can change semantics**. Byte-exact copies are the most reliable way to reproduce a mod's config. |
| Tarball | no random access, no native tooling on Windows |

ZIP is compact, a single file, and inspectable by renaming it to `.zip`. The manifest and the vanilla
options are human-readable JSON. Config payloads stay byte-identical.

**Versioning rules:**
- `formatVersion` is incremented only for **breaking** changes. Readers reject a higher major version with a clear message.
- Readers **ignore unknown fields** and unknown entry `type`s (reported as "unsupported entry type"), so
  new features can be added without invalidating old exports or breaking old readers.
- `extensions` is a free namespace for adapters (`"<adapterId>": {...}`).
- Each payload carries a `sha256`. Corruption and truncation are detected before anything is written.

## Discovery & attribution

Discovery runs **adapters in priority order**. Each adapter claims the paths it understands. The generic
file adapter goes last and picks up what is left.

1. **Adapter claims:** e.g. the MaLiLib adapter claims `config/<modid>.json` for each mod registered
   with `ConfigManager`.
2. **Declared by the mod:** an optional `custom.umcm.configFiles` array in a mod's `fabric.mod.json`
   (paths/dirs relative to the game dir), for mods that want first-class support without code.
3. **Heuristic:** the first path segment under `config/` (file stem or directory name) is normalized
   (lowercase, alphanumerics only) and matched against normalized mod IDs, `provides` aliases and mod
   names. The longest prefix of ≥3 chars wins. `sodium-extra-options.json` → `sodium-extra`, not `sodium`.
4. Otherwise the file is **unattributed**. It is still exported, but shown as such in the UI.

Every entry records *how* it was attributed, so the compatibility screen can show confidence.

**Classification rules** (data-driven, `core/src/main/resources/umcm/rules.json`) mark files as:

- `sensitive`: never exported (names containing `secret`, `token`, `password`, `credential`,
  `auth`, `session`, `apikey`, `private`; `*.key`, `*.pem`). Listed in the report.
- `cache` / `too_large`: excluded (cache dirs, `*.jar`, files > 4 MiB).
- `machine_specific`: excluded by default, optional (`sodium-fingerprint.json`, …).
- `world_data`: optional, off by default (per-world files under MaLiLib mod dirs, `jei/world`, …).

Instance-root files are only considered when **attributed to an installed mod** (`igcalc_*.properties`)
or claimed by an adapter. Unattributed root files are never swept up.

## Import pipeline

```
read → validate → plan → (user review) → backup → apply → reload/verify → report
```

1. **Read & validate** (`UmcmReader`): ZIP integrity, manifest schema, `formatVersion`, every payload
   present and its SHA-256 matching, **path safety**: entry paths must be relative, normalized, contain
   no `..`, resolve inside the game dir, and not hit the deny-list. This rules out zip-slip and writes
   to `mods/` or `saves/`.
2. **Plan** (`ImportPlanner`): match entries against the destination instance and classify each one:
   `APPLY`, `SKIP_MOD_MISSING`, `SKIP_CATEGORY_DISABLED`, `SKIP_UNCHANGED` (identical hash),
   `UNSUPPORTED`. Also flags `MOD_VERSION_DIFFERS` and the Minecraft version direction
   (same/upgrade/downgrade). Each `APPLY` gets an **apply mode** from its adapter:
   - `LIVE`: vanilla options (via `Options.load()`), MaLiLib mods (via their config handler's `load()`).
   - `NEXT_LAUNCH`: everything else. Staged now, applied by the `preLaunch` entrypoint **before any
     mod initializer reads its config**. The user is told a restart is required.
3. **Backup** (`BackupManager`): copy every target that exists to `umcm/backups/<timestamp>/files/…`
   and write `backup.json` (targets, existed/didn't, hashes). If the backup fails, nothing is touched.
4. **Apply** (`Transaction`): write a journal (`state: APPLYING`), write each file to a temp sibling and
   `ATOMIC_MOVE` it into place, then journal `COMMITTED`. On any exception: restore every target from the
   backup (delete targets that didn't exist before) and journal `ROLLED_BACK`.
   **Crash safety:** on startup, a journal still in `APPLYING` triggers automatic rollback.
5. **Verify** (adapter-specific, never just "the file was written"):
   - Vanilla: after `Options.load()`, call `save()`, re-read `options.txt`, and compare every imported key
     with what the game actually holds. Mismatches (e.g. values the game clamped) are reported per key.
   - MaLiLib: after `handler.load()`, call `handler.save()` and compare the JSON semantically against the
     imported file.
   - Next-launch files: hash-checked right after the pre-launch write. After mods have initialized (first
     title screen), they are re-read and compared (JSON semantically, otherwise byte-wise). A difference is
     reported as "rewritten by the mod after load (values may have been normalized or rejected)".
6. **Report** (`ImportReport`, persisted to `umcm/last_import.json` so results that only complete on
   the next launch are still shown).

## Backup & rollback

- An automatic backup is taken before **every** import. Retention is configurable (default: keep 10).
- "Manage Configurations" lists exports and backups. Restoring a backup goes through the **same
  transaction machinery**, so it is atomic too and is itself backed up first.

## Compatibility model (per mod)

| Level | Meaning |
|---|---|
| `FULL` | adapter with live apply + verification (vanilla, MaLiLib mods) |
| `STANDARD` | config files discovered and attributed; applied on next launch, then verified |
| `PARTIAL` | some of the mod's files excluded (sensitive / cache / machine-specific) |
| `NO_CONFIG_FOUND` | mod installed, no config files detected (often correct: many mods have none) |
| `MISSING` | in the export but not installed here |

## Extensibility

- **`ConfigAdapter` SPI** (core): `discover`, `applyMode`, `validate`, `applyLive`, `verify`. A
  mod-specific adapter is optional. Most mods work through the generic adapter.
- **Fabric entrypoint `umcm`**: other mods can contribute adapters without UMCM depending on them.
- **`custom.umcm.configFiles`** in `fabric.mod.json` for zero-code declaration.
- **`rules.json`** for classification patterns, so most compatibility fixes are a data change, not code.

## GUI (MaLiLib)

- Opened by a configurable MaLiLib hotkey (default `U,C`) and from Mod Menu.
- **Main menu** (`GuiBase`, MaLiLib-style button columns): Export · Import · Manage Configurations ·
  View Compatibility · Settings.
- **Export:** name field, category toggles (vanilla / mod configs / optional categories), scrollable list of
  detected entries with owner and attribution, Export button. Writes to `umcm/exports/`, with an "Open folder" button.
- **Import:** file browser on `umcm/exports` (other paths via "Open folder" or drag-and-drop), preview with
  per-mod status, category toggles, then a confirmation dialog listing what will be overwritten.
- **Compatibility:** per-mod list (FULL/STANDARD/PARTIAL/NO_CONFIG/MISSING), last import results,
  restart-required and version-mismatch flags.
- **Settings:** MaLiLib `GuiConfigsBase` (hotkey, backup retention, include-machine-specific default…).

## Known failure points & mitigations

| Risk | Mitigation |
|---|---|
| Mod overwrites imported file on shutdown | `NEXT_LAUNCH` staging; MaLiLib handled live through its handler |
| Crash mid-import | journal + automatic rollback at next startup |
| Tampered/corrupt export | SHA-256 per payload, strict path validation, nothing written before validation passes |
| Secrets leaking into shared exports | sensitive-name rules; excluded files listed in the export report |
| Wrong attribution | attribution source shown; files still transfer; mod-declared paths override heuristics |
| Newer → older Minecraft | detected and warned; unknown vanilla keys are ignored by the game |

## Findings during implementation

- **Mod keybinds live in `options.txt`.** Keybinds registered through vanilla `KeyMapping` (including Fabric
  API's key binding helper) are saved as `key_key.<mod>.<name>`. They transfer with the vanilla settings.
  If the destination lacks the mod, the binding is reported as *not recognized* rather than silently dropped.
  MaLiLib hotkeys are separate and live in each mod's `config/<modid>.json`.
- **Verification semantics** (what each status really proves):
  - Vanilla `VERIFIED`: after `Options.load()`, the game re-serialized its in-memory state and the key
    has exactly the imported value. `ADJUSTED`: the game clamped or rejected it (e.g. a render distance
    above this machine's maximum, or a resource pack that is not installed). `NOT_RECOGNIZED`: this
    version or mod set has no such option.
  - MaLiLib `VERIFIED`: after `handler.load()`, the mod's own `save()` output is semantically equal (JSON)
    to the imported file, i.e. every value is active in memory.
  - Next-launch files `VERIFIED`: once the game has fully started, the file is byte-identical or
    JSON-identical to what was written before mods loaded. The mod loaded it without rejecting anything it
    would have re-saved. `ADJUSTED`: the mod rewrote it (migration, normalization, or rejected values).
    This is the strongest check possible for a mod without an API. Mods that only save on exit are only
    checked at startup.
- **Gradle:** `project(':core').sourceSets` in the root script silently resolved the root project's own
  source sets until `evaluationDependsOn(':core')` was added. The jar now contains the engine, and this is
  checked when building.
