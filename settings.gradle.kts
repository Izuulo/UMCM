pluginManagement {
	repositories {
		mavenCentral()
		gradlePluginPortal()
		maven("https://maven.fabricmc.net/") { name = "Fabric" }
		maven("https://maven.kikugie.dev/releases") { name = "KikuGie Releases" }
	}
}

plugins {
	// One source tree, one jar per Minecraft version (https://stonecutter.kikugie.dev)
	id("dev.kikugie.stonecutter") version "0.10.1"
	// Applies the remapping Loom for obfuscated versions (1.21.x) and plain Loom for 26.1+
	id("dev.kikugie.loom-back-compat") version "0.4.3"
}

stonecutter {
	create(rootProject) {
		// One jar per MaLiLib line: 1.21.11 → 0.27, 26.1.x → 0.28, 26.2 → 0.29, 26.3 → 0.30, 26.4 → 0.31
		versions("1.21.11", "26.1.2", "26.2", "26.3", "26.4")
		vcsVersion = "26.4"
	}
}

rootProject.name = "umcm"

// Pure-Java engine (no Minecraft imports): format, adapters, backup/rollback. Shared by every version.
include("core")
