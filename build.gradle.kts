plugins {
	id("dev.kikugie.loom-back-compat")
	id("dev.kikugie.fletching-table.dependency")
}

val modId = sc.properties.get<String>("mod.id")
val modVersion = sc.properties.get<String>("mod.version")

version = "$modVersion+${sc.current.version}"
group = sc.properties.get<String>("mod.group")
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
	// The latest release on Modrinth for this Minecraft version.
	fun modrinth(slug: String): Dependency =
		requireNotNull(fletchingTable.modrinth(slug)) { "No $slug release on Modrinth for Minecraft ${sc.current.version}" }

	minecraft("com.mojang:minecraft:${sc.current.version}")
	loomx.applyMojangMappings()
	modImplementation("net.fabricmc:fabric-loader:${sc.properties.get<String>("deps.fabric_loader")}")
	// From Fabric's maven: the Modrinth jar nests its modules.
	modImplementation("net.fabricmc.fabric-api:fabric-api:${sc.properties.get<String>("deps.fabric_api")}")

	modCompileOnly(modrinth("modmenu"))
	modLocalRuntime(modrinth("modmenu"))

	testImplementation(platform("org.junit:junit-bom:${sc.properties.get<String>("deps.junit")}"))
	testImplementation("org.junit.jupiter:junit-jupiter")
	testRuntimeOnly("org.junit.platform:junit-platform-launcher")
	testImplementation("net.fabricmc:fabric-loader-junit:${sc.properties.get<String>("deps.fabric_loader")}")
}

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

tasks {
	test {
		useJUnitPlatform()
		val testRunDir = layout.buildDirectory.dir("test-run").get().asFile
		workingDir = testRunDir
		doFirst { testRunDir.mkdirs() }
	}

	processResources {
		val props = mapOf(
			"version" to project.version.toString(),
			"minecraft" to sc.properties.get<String>("mod.mc_compat"),
			"java" to requiredJava.majorVersion,
			"loader" to sc.properties.get<String>("deps.fabric_loader"),
		)
		inputs.properties(props)
		filesMatching(listOf("fabric.mod.json", "*.mixins.json")) { expand(props) }
	}

	jar {
		val projectName = project.base.archivesName.get()
		inputs.property("projectName", projectName)
		from(rootProject.file("LICENSE")) {
			rename { "${it}_$projectName" }
		}
	}

	register<Copy>("buildAndCollect") {
		group = "build"
		description = "Builds mod jars and copies them to build/libs/{mod version}/"
		inputs.property("version", modVersion)
		from(loomx.modJar.flatMap { it.archiveFile }, loomx.modSourcesJar.flatMap { it.archiveFile })
		into(rootProject.layout.buildDirectory.dir("libs/$modVersion"))
	}
}
