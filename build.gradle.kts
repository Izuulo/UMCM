import java.util.zip.ZipFile

// Build script for every Minecraft version (versions/<mc>/), driven by Stonecutter.
// Per-version values come from stonecutter.properties.toml.
plugins {
	id("dev.kikugie.loom-back-compat")
}

fun prop(key: String): String = sc.properties[key]

val mcVersion = sc.current.version
val javaVersion = prop("mod.java").toInt()

group = "io.github.izuulo.umcm"
version = "${prop("mod.version")}+$mcVersion"
base.archivesName = "umcm-fabric"

repositories {
	maven("https://masa.dy.fi/maven/sakura-ryoko") {
		content { includeGroupAndSubgroups("fi.dy.masa") }
	}
	// Transitive runtime dependency of MaLiLib (also jar-in-jar'd inside the MaLiLib jar)
	maven("https://maven.fallenbreath.me/releases") {
		content { includeGroupAndSubgroups("me.fallenbreath") }
	}
	maven("https://maven.terraformersmc.com/releases/") {
		content { includeGroupAndSubgroups("com.terraformersmc") }
	}
}

// Real-client tests (src/gametest); must be configured before the dependencies block.
fabricApi {
	configureTests {
		createSourceSet = true
		modId = "umcm-gametest"
		enableGameTests = false
		enableClientGameTests = true
		eula = true // Agrees to the Minecraft EULA for the automated test client.
	}
}

evaluationDependsOn(":core")

dependencies {
	minecraft("com.mojang:minecraft:$mcVersion")
	loomx.applyMojangMappings() // only does something on obfuscated versions (1.21.11)
	modImplementation("net.fabricmc:fabric-loader:${prop("deps.fabric_loader")}")

	implementation(project(":core"))

	// The only runtime dependency: the GUI framework and config system UMCM's menus are built on.
	modImplementation("fi.dy.masa.malilib:malilib-fabric-${prop("deps.malilib_mc")}:${prop("deps.malilib")}")
	modCompileOnly("com.terraformersmc:modmenu:${prop("deps.modmenu")}")

	// Dev/test only, never a dependency of the shipped mod: Fabric API for the client game tests.
	modCompileOnly(fabricApi.module("fabric-client-gametest-api-v1", prop("deps.fabric_api")))
	modLocalRuntime("net.fabricmc.fabric-api:fabric-api:${prop("deps.fabric_api")}")
}

java {
	sourceCompatibility = JavaVersion.toVersion(javaVersion)
	targetCompatibility = JavaVersion.toVersion(javaVersion)
}

tasks.withType<JavaCompile>().configureEach {
	options.encoding = "UTF-8"
	options.release = javaVersion
}

tasks.processResources {
	val props = mapOf(
		"version" to project.version.toString(),
		"minecraft" to prop("mod.mc_compat"),
		"java" to javaVersion.toString(),
		"malilib" to prop("deps.malilib_range"),
	)
	inputs.properties(props)
	filesMatching(listOf("fabric.mod.json", "umcm.mixins.json")) { expand(props) }
}

// Ship :core's classes inside the mod jar (no runtime deps beyond what Minecraft provides).
tasks.named<Jar>("jar") {
	from(project(":core").the<SourceSetContainer>()["main"].output)
	from(rootProject.file("LICENSE")) { rename { "${it}_umcm" } }
}

// Guard against shipping a jar without the engine.
val verifyJarContents by tasks.registering {
	val jarFile = loomx.modJar.flatMap { it.archiveFile }
	inputs.file(jarFile)
	doLast {
		val names = ZipFile(jarFile.get().asFile).use { z -> z.entries().toList().map { e -> e.name } }
		for (required in listOf("io/github/izuulo/umcm/core/Umcm.class", "umcm/rules.json", "fabric.mod.json")) {
			if (required !in names) throw GradleException("Mod jar is missing $required")
		}
	}
}
tasks.named("check") { dependsOn(verifyJarContents, ":core:test") }

// Collects every version's jar into build/libs/<mod version>/ at the root.
tasks.register<Copy>("buildAndCollect") {
	group = "build"
	description = "Builds the mod jar and copies it to the root build/libs/<version>/"
	from(loomx.modJar.flatMap { it.archiveFile })
	into(rootProject.layout.buildDirectory.dir("libs/${prop("mod.version")}"))
}
