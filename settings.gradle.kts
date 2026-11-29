import org.yaml.snakeyaml.Yaml

pluginManagement {
	repositories {
		maven("https://maven.fabricmc.net/") { name = "Fabric" }
		maven("https://maven.kikugie.dev/releases") { name = "KikuGie Releases" }
		// Fletching Table is only published to the snapshots repository.
		maven("https://maven.kikugie.dev/snapshots") { name = "KikuGie Snapshots" }
		mavenCentral()
		gradlePluginPortal()
	}
	plugins {
		id("dev.kikugie.fletching-table.dependency") version "0.2.0-alpha.9"
	}
}

buildscript {
	repositories { mavenCentral() }
	// Reads mod.yml.
	dependencies { classpath("org.yaml:snakeyaml:2.4") }
}

plugins {
	id("dev.kikugie.stonecutter") version "0.9.8"
	// Picks the remapping Loom for obfuscated versions (<26.1) and the plain one for newer ones.
	id("dev.kikugie.loom-back-compat") version "0.4.2"
	id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

// The mod settings, shared with the build scripts.
val modConfig: Map<String, Any?> = rootDir.resolve("mod.yml").reader().use { Yaml().load(it) }
gradle.extra["modConfig"] = modConfig

val minecraftVersions = (modConfig["minecraft"] as List<*>).map {
	require(it is String) { "mod.yml: quote every Minecraft version (got $it)" }
	it
}

stonecutter {
	create(rootProject) {
		versions(*minecraftVersions.toTypedArray())
		// The newest version is the one the sources are written against.
		// Keep `stonecutter active` in stonecutter.gradle.kts the same.
		vcsVersion = minecraftVersions.last()
	}
}

rootProject.name = modConfig["id"] as String
