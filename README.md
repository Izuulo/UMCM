<p align="center">
  <img src="docs/images/banner.svg" alt="UMCM: Universal Minecraft Configuration Manager" width="100%">
</p>

<p align="center">
  <img alt="Minecraft 26.4" src="https://img.shields.io/badge/Minecraft-26.4-62B47A?style=for-the-badge">
  <img alt="Fabric" src="https://img.shields.io/badge/Loader-Fabric-DBD0B4?style=for-the-badge">
  <img alt="Java 25" src="https://img.shields.io/badge/Java-25-E76F00?style=for-the-badge">
  <img alt="Requires MaLiLib" src="https://img.shields.io/badge/Requires-MaLiLib_0.31-5FD35F?style=for-the-badge">
  <img alt="Status" src="https://img.shields.io/badge/Status-Early_development-F0B429?style=for-the-badge">
</p>

<p align="center">
  <b>Set up a new Minecraft instance in one click.</b><br>
  Export every vanilla option, keybind and mod config into a single <code>.umcm</code> file, then import it anywhere,<br>
  with a preview, automatic backups, and a check that every setting actually took effect.
</p>

<p align="center">
  <a href="#-how-it-works">How it works</a> ·
  <a href="#-features">Features</a> ·
  <a href="#-screenshots">Screenshots</a> ·
  <a href="#-whats-transferred">What's transferred</a> ·
  <a href="#-for-mod-authors">For mod authors</a> ·
  <a href="#-building">Building</a>
</p>

---

## ✨ How it works

| | Instance A | | Instance B |
|:-:|:--|:-:|:--|
| 1 | Press **U + C** | 1 | Install UMCM + MaLiLib |
| 2 | **Export Configuration** | 2 | Drop the file into `umcm/exports/` (or drag & drop it onto the Import screen) |
| 3 | Name it → **Export** | 3 | **Import Configuration** → review the preview |
| | ➜ `umcm/exports/My setup.umcm` | 4 | **Import…** → confirm. Done ✅ |

Vanilla settings and MaLiLib mods (Litematica, Tweakeroo, MiniHUD, …) apply **instantly**. Most other mods only
read their config at startup, so UMCM applies their files **at the very start of the next launch**, before
they load. The import screen tells you when a restart is needed.

## 🧩 Features

- **One portable file.** A ZIP containing a readable JSON manifest and your config files, copied byte-for-byte (JSON, JSON5, TOML, properties, cfg, ini, …).
- **Works with almost any mod.** Configs are found automatically and matched to the mods that own them. No per-mod support is needed.
- **Vanilla too.** Video, audio, controls, **all keybinds (mod keybinds included)**, chat, accessibility, language, resource pack selection.
- **Preview before anything changes.** You see what applies now, what needs a restart, what is skipped and why, missing mods, and version mismatches.
- **Pick what to import.** By category, by vanilla setting group, or file by file.
- **Safe by design.**
  - 🛟 Automatic backup before every import, restorable in one click.
  - ↩️ Transactional: if anything fails, *everything* is rolled back, even after a crash.
  - 🔒 Files that look like secrets, account data and caches are **never** exported.
  - 🧪 Corrupted, tampered or malicious files are rejected before a single byte is written.
- **Honest results.** UMCM checks what the game and the mods actually hold after the import. A setting that was clamped, rejected or isn't recognized is reported. "File written" is never counted as success.
- **Feels native.** Built with MaLiLib, the same GUI toolkit as Litematica and Tweakeroo.

## 📸 Screenshots

<table>
  <tr>
    <td><img src="docs/images/export.png" alt="Export screen"><br><sub><b>Export:</b> everything detected, grouped and attributed to its mod</sub></td>
    <td><img src="docs/images/import-preview.png" alt="Import preview"><br><sub><b>Import preview:</b> what applies now vs. on restart</sub></td>
  </tr>
  <tr>
    <td><img src="docs/images/report.png" alt="Import report"><br><sub><b>Result:</b> applied, verified, adjusted or rolled back</sub></td>
    <td><img src="docs/images/compatibility.png" alt="Compatibility"><br><sub><b>Compatibility:</b> per-mod support level</sub></td>
  </tr>
</table>

## 📦 What's transferred

| ✅ By default | ⚙️ Optional (off by default) | 🚫 Never |
|---|---|---|
| Vanilla preferences & all keybinds | Hardware-specific options (fullscreen, resolution, sound device, graphics backend) | Account / launcher data, `usercache.json`, last server |
| Everything in `config/` | Server list (`servers.dat`), creative hotbars | Anything that looks like a secret (`*token*`, `*secret*`, `*.key`, …) |
| Mod configs in the instance root (when matched to an installed mod) | Per-world mod data, machine fingerprints | Caches, logs, `mods/`, `saves/`, files > 4 MiB |

> Resource packs and shader packs themselves aren't bundled. If the destination is missing any, UMCM tells you.

## 🛠 For mod authors

Most mods work without any changes. If yours keeps its settings somewhere unusual:

**Zero code:** declare the paths in your `fabric.mod.json`:

```json
"custom": {
  "umcm": { "configFiles": ["config/mymod/", "mymod-settings.txt"] }
}
```

**Full control** (live reload, settings that aren't files): implement
`io.github.izuulo.umcm.api.UmcmAdapterProvider` and register it as the `"umcm"` entrypoint.

## 🏗 Building

Requires **JDK 25**.

```sh
./gradlew build               # mod jar → build/libs/ (also runs the engine tests)
./gradlew runClient           # development client
./gradlew runClientGameTest   # real 26.4 client + Litematica & Tweakeroo: end-to-end import test with screenshots
```

| Doc | What's in it |
|---|---|
| [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) | File format, import pipeline, backups & rollback, design decisions |
| [`docs/RESEARCH.md`](docs/RESEARCH.md) | Verified versions and dependencies, how vanilla & mods store settings |
| [`docs/TESTING.md`](docs/TESTING.md) | Test coverage and latest results |

## 🚧 Status

Early development (`0.1.0-dev`). The core export/import pipeline, GUI and safety features work and are
tested, including in the real game. No release has been published yet. Build it from source to try it.

<sub>Not affiliated with Mojang, Microsoft, or the authors of Litematica, Tweakeroo or MaLiLib. All rights reserved.</sub>
