# Phase 1: Research & Verification

All claims below were verified on **2026-12-14** against primary sources: Mojang's version manifest,
the Fabric meta/maven, the Modrinth API, the mod jars' own `fabric.mod.json`, published POMs, and the
mods' source code. Nothing was taken from tutorials.

## 1. Target Minecraft version

Source: `https://piston-meta.mojang.com/mc/game/version_manifest_v2.json`

| Version | Type | Released |
|---|---|---|
| **26.4** | release | 2026-12-08 |
| 26.3 | release | 2026-09-15 |
| 26.2 | release | 2026-06-16 |
| 26.1.2 / 26.1.1 / 26.1 | release | 2026-04 / 2026-03 |

- 26.3 **has** been released, but **26.4 is newer**. The PRD rule ("26.3 or the newest release, whichever
  is newer") therefore selects **26.4**.
- 26.4.1 is in release-candidate (`26.4.1-rc-2`, 2026-12-14). MaLiLib declares
  `minecraft >=26.4 <27.1`, so a 26.4.1 bump should be a version-property change only.
- 26.4 requires **Java 25** (`javaVersion.majorVersion = 25` in the version JSON).
- Minecraft 26.x ships **unobfuscated**. Mod jars use `Fabric-Mapping-Namespace: official`, there is no
  Yarn for 26.4 (`meta.fabricmc.net/v2/versions/yarn/26.4` → `[]`), and intermediary is the `0.0.0`
  placeholder. Code is written directly against Mojang names.

## 2. Mod loader

| Component | Version | Source |
|---|---|---|
| Fabric Loader | 0.20.1 | meta.fabricmc.net (also what MaLiLib was built with) |
| Fabric Loom | 1.20.2 (plugin id `net.fabricmc.fabric-loom`, the non-remapping variant) | maven.fabricmc.net; requires **Gradle ≥ 9.9.0** |
| Gradle | 9.9.4 (current) | services.gradle.org |
| Fabric API | 0.169.4+26.4 (dev/test only, for client game tests) | Modrinth / maven.fabricmc.net |

**NeoForge** has only `26.4.0.x-beta` builds, and MaLiLib publishes **Fabric-only** builds for 26.4.
Fabric is the only loader where MaLiLib exists, so **Fabric is chosen**.

## 3. MaLiLib (the GUI library)

The menus are built with **MaLiLib** (`fi.dy.masa.malilib`), a Fabric GUI/config library. Verified for 26.4 via
Modrinth and the jar itself:

- **MaLiLib 0.31.0** (2026-12-09), Fabric only. It depends on `minecraft >=26.4 <27.1`,
  **`fabric-networking-api-v1`** and **`fabric-resource-loader-v1`**. These Fabric API modules (plus
  `fabric-api-base`) and `conditional-mixin-fabric 0.6.4` are **jar-in-jar bundled inside the MaLiLib jar**, so
  users don't need to install Fabric API separately. Modrinth lists no dependencies for it, which is
  incomplete, but harmless because of the bundling.
- Mods built on MaLiLib declare a narrow range (e.g. `malilib >=0.31.0- <0.32.0-`). Each MaLiLib minor
  version belongs to one Minecraft version, so UMCM builds one jar per MaLiLib line.
- Build-time: MaLiLib's POM (`masa.dy.fi/maven/sakura-ryoko`) declares `conditional-mixin-fabric` from
  `maven.fallenbreath.me` and `jsr305`. Both repositories are needed to compile against MaLiLib.
- Active development happens in `github.com/sakura-ryoko/malilib`.

## 4. How MaLiLib GUIs are built

MaLiLib's GUI toolkit (`fi.dy.masa.malilib.gui`):

- Screens extend `GuiBase` and lay out `ButtonGeneric`s at fixed x/y (a main menu is one or two columns of
  buttons whose width is the widest label plus 30, at a 22 px row pitch).
- Lists use `GuiListBase` with `WidgetListBase` and `WidgetListEntryBase`. Config screens use
  `GuiConfigsBase`. Messages use `InfoUtils` / `Message.MessageType`.
- Hotkeys are `ConfigHotkey` + `IHotkeyCallback`, registered through `InputEventHandler`.

UMCM uses this toolkit directly (MaLiLib is a required dependency), so it looks and behaves like any other
MaLiLib-based mod instead of imitating the look.

## 5. How vanilla stores settings (26.4 source)

`net.minecraft.client.Options` → `<gameDir>/options.txt`, lines of `key:value`:

- The first line is `version:<dataVersion>`. On `load()`, the whole key set goes through
  `DataFixTypes.OPTIONS.updateToCurrentVersion(...)`, so **options from older versions are upgraded by
  Mojang's own DataFixers** if the original version number is kept.
- **Keys missing from the file leave the current value unchanged**, which allows partial (merge) imports.
- `OptionInstance.set()` fires the option's `onValueUpdate` callback when the game is running and the
  value changed. So calling `Options.load()` at runtime applies most settings **live**: GUI scale, volumes,
  render distance and so on. Keybinds are re-resolved through `KeyMapping.resetMapping()` inside `load()`.
  Language and resource packs need an explicit resource reload.
- `save()` serializes the in-memory state. Calling `load()` → `save()` and diffing proves the values took
  effect in memory.

Key classification (full list in `VanillaOptionRules`):

| Class | Keys | Default on import |
|---|---|---|
| Portable preference | video, render/simulation distance, FOV, gamma, GUI scale, chat, accessibility, `soundCategory_*`, `key_*`, `modelPart_*`, `lang`, `resourcePacks`, mouse, toggles… | applied |
| Machine/hardware-specific | `fullscreen`, `exclusiveFullscreen`, `fullscreenResolution`, `overrideWidth/Height`, `soundDevice`, `preferredGraphicsBackend`, `preferDXGIPresent`, `macFullscreenMenuVisibility`, `glDebugVerbosity`, `syncChunkWrites`, `useNativeTransport` | **excluded unless opted in** |
| Instance state / personal | `version` (handled separately), `lastServer`, `tutorialStep`, `joinedFirstServer`, `skipMultiplayerWarning`, `onboardAccessibility`, `startedCleanly`, `incompatibleResourcePacks` | **never transferred** |

Other vanilla files: `servers.dat` (server list) and `hotbar.nbt` (saved creative hotbars) are optional
categories, off by default. These are **never exported**: `launcher_profiles*.json`,
`launcher_accounts*.json`, `usercache.json`, `realms_persistence.json`, `command_history.txt`, `logs/`,
`saves/`, `crash-reports/`. They contain account/auth data, personal history, or world data. Account
credentials are not stored in the instance at all (the launcher keeps them).

## 6. How mods store configuration (observed, not assumed)

Survey of three real local instances (file names only), plus MaLiLib source:

- **Formats seen:** `.json`, `.json5` (YACL, AppleSkin, Capes), `.toml` (Forge Config API Port, Distant
  Horizons, MoreCulling), `.properties` (Iris, Lithium, Sodium Extra, FerriteCore), `.cfg` (Mouse Tweaks),
  `.ini` (JEI), `.txt` (Xaero's).
- **File names do not reliably equal mod IDs:** `MouseTweaks.cfg` (`mousetweaks`), `DistantHorizons.toml`,
  `sodium-extra-options.json`, `auto-clicker-fabric.json`, `dynamic_fps.json`. Directories are also used
  (`config/jei/`).
- **Things in `config/` that must NOT transfer blindly:** secrets (`mcto3d_secrets.json`), caches and
  binaries (`mcef-modern/cache`, `mcef-modern/jcef`, `schematicpreview_cache.json`), machine fingerprints
  (`sodium-fingerprint.json`), and per-world data (`<mod>/New World.json`, `<mod>/<mod>_<world>_dim_<dimension>.json`,
  `jei/world/`, `inventoryprofilesnext/<world>/`).
- **Non-standard locations exist:** `igcalc_*.properties` and `xaero/` in the instance root.
- **Mods built on MaLiLib** register an `IConfigHandler` with
  `ConfigManager`. They read `config/<modid>.json` on world join and **save in-memory values back to disk
  on world exit** (`WorldLoadHandler.onWorldLoadPost`). A file written while a world is loaded would be
  silently overwritten unless the handler is told to `load()` it. This is why live MaLiLib imports go
  through the handler.
- Generic mods have no reload API. Many save their in-memory config on shutdown or when their screen
  closes, so **writing their files while the game runs is unreliable**.

## 7. Limitations identified up front

1. Settings that live only in runtime state, or in a mod-specific store, are invisible to file discovery
   and need a mod-specific adapter.
2. Generic mod configs can only be applied **before mods load** (next launch). Live application would be
   overwritten.
3. Downgrading vanilla options (newer → older Minecraft) has no DataFixer. Unknown keys are ignored by
   vanilla. This is reported as a version mismatch.
4. Resource packs, shader packs and other assets referenced by settings are **not** bundled. Missing ones
   are reported.
5. Heuristic file→mod attribution can be wrong for oddly named files. Every attribution carries its
   source (`adapter`/`declared`/`heuristic`) and unattributed files are reported, not hidden.
