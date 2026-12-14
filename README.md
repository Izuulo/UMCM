# UMCM: Universal Minecraft Configuration Manager

A client-side Fabric mod that exports an entire Minecraft instance's configuration (vanilla options,
keybinds and mod configs) into **one portable `.umcm` file**, and imports it into another instance with a
preview, a compatibility report, automatic backups, rollback, and verification that settings actually took
effect.

- **Target:** Minecraft 26.4 · Fabric Loader ≥ 0.20.1 · Java 25
- **Requires:** [MaLiLib](https://modrinth.com/mod/malilib) 0.31.x, the GUI framework of Litematica and Tweakeroo.
  UMCM uses it directly, so the menus look and behave like theirs.

## Workflow

**Instance A:** press **U + C** (or open it from Mod Menu or MaLiLib's config menu) → *Export Configuration* →
name it → *Export*. The file lands in `.minecraft/umcm/exports/`.

**Instance B:** install UMCM + MaLiLib → copy the file into `umcm/exports/` (or drag & drop it onto the
Import screen) → *Import Configuration* → review the preview → *Import…* → confirm.

- Vanilla settings and MaLiLib-based mods (Litematica, Tweakeroo, MiniHUD, …) are applied **immediately**
  and verified against the running game.
- Other mods only read their config at startup, and many overwrite their files on exit. Their files are
  applied **at the very start of the next launch**, before mods load, and checked again once the game is up.
  The UI says when a restart is needed.

## What is (and isn't) transferred

| Transferred by default | Optional (off by default) | Never exported |
|---|---|---|
| `options.txt` preferences: video, audio, controls & **all keybinds (incl. mod keybinds)**, chat, accessibility, language, resource pack selection | hardware-specific options (fullscreen, resolution, sound device, graphics backend) | account/launcher data, `usercache.json`, last server, tutorial state |
| every file under `config/` (any format: JSON, JSON5, TOML, properties, cfg, ini…) | server list (`servers.dat`), creative hotbars | files that look like secrets (`*secret*`, `*token*`, `*.key`, …) |
| mod config files in the instance root, when matched to an installed mod | per-world mod data, machine fingerprints | caches, logs, files > 4 MiB, anything in `mods/`, `saves/`, … |

Resource packs and shader packs themselves are not bundled. Packs missing on the destination are reported.

## Safety

- The export is fully validated (SHA-256 per file, path checks, size limits) **before** anything is written.
- An automatic **backup** is taken before every import or restore. Restore it from *Manage Configurations*.
- Imports are **transactional**: a failure rolls back every file, and a crash mid-import is rolled back at the next start.
- Settings are never reported as applied just because a file was written. See [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md#import-pipeline).

## For mod authors

- **Zero code:** declare non-standard config locations in your `fabric.mod.json`:
  `"custom": {"umcm": {"configFiles": ["config/mymod/", "mymod-settings.txt"]}}`
- **Custom handling** (live reload, settings not stored in files): implement
  `io.github.izuulo.umcm.api.UmcmAdapterProvider` and register it as the `"umcm"` entrypoint.

## Building & testing

```sh
./gradlew build               # mod jar in build/libs (:core unit tests run as part of check)
./gradlew :core:test          # engine tests only (fast, no Minecraft)
./gradlew runClientGameTest   # real 26.4 client with Litematica + Tweakeroo: end-to-end import + screenshots
./gradlew runClient           # dev client
```

Docs: [`docs/RESEARCH.md`](docs/RESEARCH.md) (verified environment), [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md)
(design decisions), [`docs/TESTING.md`](docs/TESTING.md) (what is tested and how). Original requirements: [`UMCM_PRD.md`](UMCM_PRD.md).
