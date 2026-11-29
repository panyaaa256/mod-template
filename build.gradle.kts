import groovy.json.JsonOutput
import groovy.json.JsonSlurper

plugins {
	id("dev.kikugie.loom-back-compat")
	id("dev.kikugie.fletching-table.dependency")
}

// This script runs once per Minecraft version (versions/<mc>/).
// Mod settings come from mod.yml; toolchain versions from stonecutter.properties.toml.
@Suppress("UNCHECKED_CAST")
val mod = gradle.extra["modConfig"] as Map<String, Any?>
fun text(key: String): String = requireNotNull(mod[key]?.toString()) { "mod.yml: $key is missing" }

val modId = text("id")
val modVersion = text("version")

@Suppress("UNCHECKED_CAST")
val modDependencies = (mod["dependencies"] as List<Map<String, Any?>>?).orEmpty()

version = "$modVersion+${sc.current.version}"
group = text("group")
base.archivesName = modId

val requiredJava: JavaVersion = when {
	sc.current.parsed >= "26.1" -> JavaVersion.VERSION_25
	sc.current.parsed >= "1.20.5" -> JavaVersion.VERSION_21
	else -> JavaVersion.VERSION_17
}

repositories {
	exclusiveContent {
		forRepository { maven("https://api.modrinth.com/maven") { name = "Modrinth" } }
		filter { includeGroup("maven.modrinth") }
	}
}

loom {
	splitEnvironmentSourceSets()

	mods {
		register(modId) {
			sourceSet(sourceSets.main.get())
			sourceSet(sourceSets["client"])
		}
	}

	// Optional: src/main/resources/<id>.accesswidener, with Stonecutter conditions processed.
	val accessWidener = rootProject.file("src/main/resources/$modId.accesswidener")
	if (accessWidener.exists()) {
		accessWidenerPath = sc.process(accessWidener, "build/processed.accesswidener")
	}

	runConfigs.all {
		runDirectory = rootProject.file("run")
	}
}

dependencies {
	minecraft("com.mojang:minecraft:${sc.current.version}")
	loomx.applyMojangMappings()
	modImplementation("net.fabricmc:fabric-loader:${sc.properties.get<String>("deps.fabric_loader")}")

	modDependencies.forEach { dependency ->
		val slug = dependency["slug"] as String
		if (slug == "fabric-api") {
			// From Fabric's maven: the Modrinth jar nests its modules.
			modImplementation("net.fabricmc.fabric-api:fabric-api:${sc.properties.get<String>("deps.fabric_api")}")
		} else if (dependency["compile"] != false) {
			// Latest Modrinth release for this Minecraft version (Fletching Table).
			val resolved = requireNotNull(fletchingTable.modrinth(slug)) {
				"No $slug release on Modrinth for Minecraft ${sc.current.version}"
			}
			modCompileOnly(resolved)
			// Required mods also have to be present in runClient / runServer.
			if (dependency["type"] == "required") modLocalRuntime(resolved)
		}
	}

	testImplementation(platform("org.junit:junit-bom:${sc.properties.get<String>("deps.junit")}"))
	testImplementation("org.junit.jupiter:junit-jupiter")
	testRuntimeOnly("org.junit.platform:junit-platform-launcher")
	testImplementation("net.fabricmc:fabric-loader-junit:${sc.properties.get<String>("deps.fabric_loader")}")
}

// Tests can use the client source set too.
sourceSets {
	test {
		compileClasspath += sourceSets["client"].output + sourceSets["client"].compileClasspath
		runtimeClasspath += sourceSets["client"].output + sourceSets["client"].runtimeClasspath
	}
}

java {
	withSourcesJar()
	sourceCompatibility = requiredJava
	targetCompatibility = requiredJava
	toolchain {
		languageVersion = JavaLanguageVersion.of(requiredJava.majorVersion)
	}
}

/** The fields of fabric.mod.json that come from mod.yml. */
fun metadata(): Map<String, Any> {
	val url = "https://github.com/${text("github")}"
	val depends = linkedMapOf(
		"fabricloader" to ">=${sc.properties.get<String>("deps.fabric_loader")}",
		"minecraft" to sc.properties.get<String>("mod.mc_compat"),
		"java" to ">=${requiredJava.majorVersion}",
	)
	val suggests = linkedMapOf<String, String>()
	modDependencies.forEach { dependency ->
		val id = (dependency["mod_id"] ?: dependency["slug"]) as String
		val range = (dependency["range"] ?: "*") as String
		if (dependency["type"] == "required") depends[id] = range else suggests[id] = range
	}
	val result = linkedMapOf<String, Any>(
		"id" to modId,
		"version" to project.version.toString(),
		"name" to text("name"),
		"description" to text("description"),
		"authors" to listOf(text("author")),
		"contact" to mapOf("homepage" to url, "sources" to url, "issues" to "$url/issues"),
		"license" to text("license"),
		"environment" to mapOf("client" to "client", "server" to "server", "both" to "*").getValue(text("environment")),
		"depends" to depends,
		"suggests" to suggests,
	)
	if (rootProject.file("src/main/resources/assets/$modId/icon.png").exists()) {
		result["icon"] = "assets/$modId/icon.png"
	}
	return result
}

tasks {
	test {
		useJUnitPlatform()
		val testRunDir = layout.buildDirectory.dir("test-run").get().asFile
		workingDir = testRunDir
		doFirst { testRunDir.mkdirs() }
	}

	processResources {
		val metadataJson = JsonOutput.toJson(metadata())
		val javaVersion = requiredJava.majorVersion
		inputs.property("metadata", metadataJson)
		inputs.property("java", javaVersion)
		filesMatching("*.mixins.json") { expand("java" to javaVersion) }
		doLast {
			// fabric.mod.json in src/ only lists code (entrypoints, mixins); mod.yml supplies the rest.
			val file = destinationDir.resolve("fabric.mod.json")
			@Suppress("UNCHECKED_CAST")
			val json = LinkedHashMap(JsonSlurper().parse(file) as Map<String, Any>)
			@Suppress("UNCHECKED_CAST")
			json.putAll(JsonSlurper().parseText(metadataJson) as Map<String, Any>)
			file.writeText(JsonOutput.prettyPrint(JsonOutput.toJson(json)))
		}
	}

	jar {
		val projectName = project.base.archivesName.get()
		inputs.property("projectName", projectName)
		from(rootProject.file("LICENSE")) {
			rename { "${it}_$projectName" }
		}
	}

	// Collects this version's jars into the root build/libs/<mod version>/.
	register<Copy>("buildAndCollect") {
		group = "build"
		description = "Builds mod jars and copies them to build/libs/{mod version}/"
		inputs.property("version", modVersion)
		from(loomx.modJar.flatMap { it.archiveFile }, loomx.modSourcesJar.flatMap { it.archiveFile })
		into(rootProject.layout.buildDirectory.dir("libs/$modVersion"))
	}
}
