pluginManagement {
	repositories {
		maven("https://maven.fabricmc.net/") { name = "Fabric" }
		maven("https://maven.kikugie.dev/releases") { name = "KikuGie Releases" }
		mavenCentral()
		gradlePluginPortal()
	}
}

plugins {
	id("dev.kikugie.stonecutter") version "0.10"
	id("dev.kikugie.loom-back-compat") version "0.4.3"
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
