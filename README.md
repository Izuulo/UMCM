<p align="center">
  <img src="docs/images/banner.svg" alt="UMCM: Universal Minecraft Configuration Manager" width="100%">
</p>

<p align="center">
  <img alt="Minecraft 26.4" src="https://img.shields.io/badge/Minecraft-26.4-62B47A?style=for-the-badge">
  <img alt="Fabric" src="https://img.shields.io/badge/Loader-Fabric-DBD0B4?style=for-the-badge">
  <img alt="Java 25" src="https://img.shields.io/badge/Java-25-E76F00?style=for-the-badge">
  <img alt="Requires MaLiLib" src="https://img.shields.io/badge/Requires-MaLiLib_0.31-5FD35F?style=for-the-badge">
  <a href="LICENSE"><img alt="MIT License" src="https://img.shields.io/badge/License-MIT-3DA639?style=for-the-badge"></a>
</p>

<p align="center">
  <b>Move all your Minecraft settings to another instance in a few clicks.</b><br>
  UMCM packs your vanilla options, keybinds and mod configs into one <code>.umcm</code> file.<br>
  Open that file in another instance and everything is set up the same way, with a preview first and a backup in case you change your mind.
</p>

<p align="center">
  <a href="#installation">Installation</a> ·
  <a href="#exporting-your-setup">Export</a> ·
  <a href="#importing-a-setup">Import</a> ·
  <a href="#undoing-an-import">Undo</a> ·
  <a href="#whats-transferred">What's transferred</a> ·
  <a href="#faq">FAQ</a> ·
  <a href="#for-developers">Developers</a>
</p>

<p align="center">
  <img src="docs/images/main-menu.png" alt="UMCM main menu" width="80%">
</p>

---

## Installation

1. Use **Minecraft 26.4** with **Fabric Loader 0.20.1 or newer**.
2. Put these two jars in your `mods` folder:
   - **UMCM**: no release is published yet, so [build it](#for-developers) (`build/libs/umcm-fabric-26.4-*.jar`)
   - **[MaLiLib](https://modrinth.com/mod/malilib) 0.31.x** (the library Litematica and Tweakeroo use)
3. Start the game and press **U + C** to open UMCM. It's also available from Mod Menu and MaLiLib's config menu.
   The hotkey can be changed in UMCM's Settings.

UMCM must be installed in **both** instances: the one you export from and the one you import into.

## Exporting your setup

1. Press **U + C** → **Export Configuration**.
2. Give the export a **Name**.
3. Choose where to save it with **Save to**:
   - **Browse…** opens your system's folder picker,
   - **Downloads** / **Desktop** are one-click shortcuts,
   - **Default** saves into `.minecraft/umcm/exports`,
   - or type/paste any folder path. UMCM remembers your choice.
4. Check the list. Everything found is ticked: vanilla settings and every mod's config files, grouped by mod.
   Untick anything you don't want to share.
5. Press **Export Now**. Click **Show in Folder** to find the file, then send it however you like
   (Discord, USB stick, cloud drive, …).

<img src="docs/images/export.png" alt="Export screen">

## Importing a setup

1. Press **U + C** → **Import Configuration**.
2. Pick the file. UMCM already lists `.umcm` files from your **Downloads**, **Desktop**, your export folder
   and `umcm/exports`. Otherwise use **Browse…**, paste the file's path into the **File** field and press
   **Open**, or drag & drop the file onto the window.
3. Read the **preview**. Nothing has changed yet. It shows:
   - which settings apply **immediately** and which apply **after a restart**,
   - mods from the export that **aren't installed here** (their files are skipped),
   - mods with a **different version**,
   - options to leave out whole categories, groups of vanilla settings, or single files.
4. Press **Import…** and confirm. A backup is made first.
5. If the result says **restart required**, press **Quit Game to Finish** and start Minecraft again.
   The rest is applied right at startup, and UMCM tells you once it's done.

<table>
  <tr>
    <td><img src="docs/images/import.png" alt="Choosing a file to import"><br><sub>Choose a file: found automatically, or Browse / paste a path</sub></td>
    <td><img src="docs/images/import-preview.png" alt="Import preview"><br><sub>Preview: nothing changes until you confirm</sub></td>
  </tr>
  <tr>
    <td><img src="docs/images/report.png" alt="Import result"><br><sub>Result: what was applied and verified, and anything to look at</sub></td>
    <td><img src="docs/images/compatibility.png" alt="Compatibility"><br><sub>Compatibility: how well each mod is supported</sub></td>
  </tr>
</table>

### Why do some settings need a restart?

Vanilla settings and MaLiLib-based mods (Litematica, Tweakeroo, MiniHUD, …) can be reloaded while the game
runs, so they apply instantly. Most other mods only read their config when the game starts, and many write
their own settings back when the game closes. That would overwrite an import done while the game is running.
So UMCM applies those files **at the very start of the next launch, before any mod loads**.

## Undoing an import

Every import makes a backup automatically. Go to **Manage Configurations**, click the backup
("Before: Import of '…'") and press **Restore…**. Your files go back exactly as they were, and the
current state is backed up first, so even a restore can be undone.

If anything goes wrong *during* an import, including the game crashing, UMCM rolls everything back by itself.

<img src="docs/images/manage.png" alt="Manage Configurations">

## What's transferred

| By default | Optional (off by default) | Never |
|---|---|---|
| Video, audio, controls and **all keybinds (mod keybinds included)**, chat, accessibility, language, resource pack selection | Hardware-specific options: fullscreen, resolution, sound device, graphics backend | Account and launcher data, `usercache.json`, last server played |
| Every mod config in `config/`, in any format (JSON, TOML, properties, …) | Your multiplayer server list and saved creative hotbars | Files that look like secrets or passwords (`*token*`, `*secret*`, `*.key`, …) |
| Mod configs stored next to `options.txt`, when they belong to an installed mod | Per-world mod data, machine fingerprints | Caches, logs, worlds, the `mods` folder, files over 4 MiB |

Resource packs and shader packs themselves are not included, only which ones are selected. If the other instance
doesn't have them, the result screen says so.

## FAQ

**Will this break my instance?**
UMCM shows a preview before it changes anything, backs up every file it touches, and rolls back automatically
if something fails. You can always restore the backup from *Manage Configurations*.

**Can I import a setup from an older or newer Minecraft version?**
Older → newer: yes, vanilla settings are upgraded with Minecraft's own converters. Newer → older: settings the
older version doesn't know are ignored, and the preview warns you.

**My friend has different mods than me. Is that a problem?**
No. Settings for mods they don't have are skipped (listed in the preview), and their own extra mods are left
alone.

**Why is something marked "adjusted" in the result?**
The game or a mod didn't accept the value exactly as imported. For example, a render distance above what that
computer supports, or a resource pack that isn't installed. UMCM reports this instead of pretending it worked.

**Where are my files?**
Main menu → **Open Exports Folder**, **Open Backups Folder**, **Open UMCM Folder** or **Open Config Folder**.

## For developers

### Building

Requires **JDK 25**.

```sh
./gradlew build               # mod jar → build/libs/ (also runs the engine tests)
./gradlew runClient           # development client
./gradlew runClientGameTest   # real 26.4 client + Litematica & Tweakeroo: end-to-end test with screenshots
```

### Supporting UMCM in your mod

Most mods work without any changes. If yours keeps settings somewhere unusual:

- **Zero code:** declare the paths in your `fabric.mod.json`:
  ```json
  "custom": { "umcm": { "configFiles": ["config/mymod/", "mymod-settings.txt"] } }
  ```
- **Full control** (live reload, settings that aren't files): implement
  `io.github.izuulo.umcm.api.UmcmAdapterProvider` and register it as the `"umcm"` entrypoint.

### Documentation

| Doc | Contents |
|---|---|
| [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) | File format, import pipeline, backups & rollback, design decisions |
| [`docs/RESEARCH.md`](docs/RESEARCH.md) | Verified versions and dependencies, how vanilla & mods store settings |
| [`docs/TESTING.md`](docs/TESTING.md) | Test coverage and latest results |

## License

[MIT](LICENSE) © Izuulo. Not affiliated with Mojang, Microsoft, or the authors of Litematica, Tweakeroo or MaLiLib.
