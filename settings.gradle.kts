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

plugins {
	id("dev.kikugie.stonecutter") version "0.9.8"
	id("dev.kikugie.loom-back-compat") version "0.4.2"
	id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

stonecutter {
	create(rootProject) {
		// Each version needs a table in stonecutter.properties.toml.
		versions("1.21.11", "26.2", "26.3")
		// Keep `stonecutter active` in stonecutter.gradle.kts the same.
		vcsVersion = "26.3"
	}
}

rootProject.name = "template"
