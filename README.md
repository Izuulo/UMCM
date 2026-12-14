# UMCM: Universal Minecraft Configuration Manager

A client-side Fabric mod that exports an entire Minecraft instance's configuration (vanilla options,
keybinds, and mod configs) into one portable `.umcm` file, and imports it into another instance with
a compatibility report, automatic backups and rollback.

- **Target:** Minecraft 26.4 · Fabric Loader 0.20.1 · Java 25
- **Requires:** [MaLiLib](https://modrinth.com/mod/malilib) 0.31.x (the same GUI framework as Litematica/Tweakeroo)

See [`docs/RESEARCH.md`](docs/RESEARCH.md) for the verified technical environment and
[`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) for design decisions. The original requirements are in
[`UMCM_PRD.md`](UMCM_PRD.md).

## Building

```sh
./gradlew build          # mod jar in build/libs, runs :core unit tests
./gradlew runClient      # dev client
```
