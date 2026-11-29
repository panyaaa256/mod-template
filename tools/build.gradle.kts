// Tasks driven by mod.yml, used both by hand and by the GitHub workflows.
// Run from the repository root: ./gradlew -p tools <task>
//
// Modrinth tasks read the token from MODRINTH_TOKEN, or ~/.config/modrinth/token.

import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import org.yaml.snakeyaml.Yaml
import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.time.Year
import java.util.UUID

buildscript {
	repositories { mavenCentral() }
	dependencies { classpath("org.yaml:snakeyaml:2.4") }
}

val repository: File = rootDir.parentFile
val configFile = repository.resolve("mod.yml")

/** mod.yml value of `environment` to Modrinth's client side, server side and version environment. */
val environments = mapOf(
	"client" to Triple("required", "unsupported", "client_only"),
	"server" to Triple("unsupported", "required", "dedicated_server_only"),
	"both" to Triple("required", "required", "client_and_server"),
)

// ---------------------------------------------------------------- mod.yml

@Suppress("UNCHECKED_CAST")
fun Map<String, Any?>.section(key: String) = (this[key] as Map<String, Any?>?).orEmpty()

fun Map<String, Any?>.list(key: String) = (this[key] as List<Any?>?).orEmpty()

fun Map<String, Any?>.text(key: String) = this[key]?.toString().orEmpty()

@Suppress("UNCHECKED_CAST")
fun Map<String, Any?>.dependencyList() = list("dependencies").map { it as Map<String, Any?> }

/** Reads mod.yml and fails with every problem found in it. */
fun loadConfig(): Map<String, Any?> {
	val config: Map<String, Any?> = configFile.reader().use { Yaml().load(it) }
	val errors = mutableListOf<String>()
	for (key in listOf("id", "name", "version", "description", "author", "group", "license", "environment", "github")) {
		if ((config[key] as? String).isNullOrEmpty()) errors += "$key must be a non-empty string"
	}
	if (!config.text("id").matches(Regex("[a-z][a-z0-9_-]{1,63}"))) errors += "id must be lower case letters, digits, _ or -"
	if (config.text("description").length < 25) errors += "description needs at least 25 characters (Modrinth)"
	if (config.text("environment") !in environments) errors += "environment must be one of ${environments.keys}"
	val versions = config.list("minecraft")
	if (versions.isEmpty() || versions.any { it !is String }) {
		errors += "minecraft must be a list of quoted versions, such as \"26.3\""
	} else {
		val catalog = repository.resolve("stonecutter.properties.toml").readText()
		versions.filterNot { "[\"$it\"]" in catalog }.forEach { errors += "$it is not in stonecutter.properties.toml" }
	}
	for (dependency in config.dependencyList()) {
		if (dependency.text("slug").isEmpty() || dependency.text("type") !in listOf("required", "optional")) {
			errors += "dependency needs slug and type (required or optional): $dependency"
		}
	}
	val modrinth = config.section("modrinth")
	if (modrinth.list("categories").size > 3) errors += "modrinth.categories takes at most 3"
	if (!listOf("code", "assets", "text").containsAll(modrinth.list("ai_disclosure"))) {
		errors += "modrinth.ai_disclosure takes code, assets, text"
	}
	if (modrinth.text("visibility") !in listOf("approved", "unlisted")) errors += "modrinth.visibility must be approved or unlisted"
	if (errors.isNotEmpty()) throw GradleException("mod.yml: " + errors.joinToString("; "))
	return config
}

/** JSON indented with tabs. */
fun prettyJson(value: Any): String =
	JsonOutput.prettyPrint(JsonOutput.toJson(value)).replace(Regex("(?m)^( {4})+")) { "\t".repeat(it.value.length / 4) } + "\n"

fun File.replaceText(old: String, new: String) = writeText(readText().replace(old, new))

// ---------------------------------------------------------------- setupMod

fun setUp(config: Map<String, Any?>) {
	val modId = config.text("id")
	if (!repository.resolve("src/main/java/com/panyaaa256/template").exists()) throw GradleException("already set up")
	if (modId == "template") throw GradleException("change id (and the other values) in mod.yml first")

	val words = modId.split('_', '-').filter { it.isNotEmpty() }
	val className = words.joinToString("") { word -> word.replaceFirstChar { it.uppercase() } }
	val packageName = config.text("group") + "." + words.joinToString("")
	val environment = config.text("environment")

	for (sourceSet in listOf("main", "client")) {
		val javaRoot = repository.resolve("src/$sourceSet/java")
		val old = javaRoot.resolve("com/panyaaa256/template")
		val new = javaRoot.resolve(packageName.replace('.', '/'))
		val sources = old.walk().filter { it.isFile }.toList()
		for (source in sources) {
			val target = new.resolve(source.relativeTo(old).path.replace("TemplateMod", className))
			target.parentFile.mkdirs()
			target.writeText(
				source.readText()
					.replace("com.panyaaa256.template", packageName)
					.replace("TemplateMod", className)
					.replace("\"template\"", "\"$modId\""),
			)
		}
		old.deleteRecursively()
		// Remove the directories of the old group if they are now empty.
		generateSequence(old.parentFile) { it.parentFile }
			.takeWhile { it != javaRoot }
			.forEach { if (it.list()?.isEmpty() == true) it.delete() }
	}

	val resources = repository.resolve("src/main/resources")
	val mixins = resources.resolve("$modId.mixins.json")
	resources.resolve("template.mixins.json").renameTo(mixins)
	mixins.replaceText("com.panyaaa256.template", packageName)

	// Drop the side the mod does not run on.
	val entrypoints = linkedMapOf<String, Any>()
	if (environment != "client") entrypoints["main"] = listOf("$packageName.$className")
	if (environment != "server") entrypoints["client"] = listOf("$packageName.client.${className}Client")
	if (environment == "client") repository.resolve("src/main/java").deleteRecursively()
	if (environment == "server") repository.resolve("src/client").deleteRecursively()
	resources.resolve("fabric.mod.json").writeText(
		prettyJson(
			linkedMapOf(
				"schemaVersion" to 1,
				"id" to modId,
				"entrypoints" to entrypoints,
				"mixins" to listOf("$modId.mixins.json"),
			),
		),
	)

	val stonecutter = repository.resolve("stonecutter.gradle.kts")
	stonecutter.writeText(
		stonecutter.readText().replace(
			Regex("stonecutter active \"[^\"]+\""),
			"stonecutter active \"${config.list("minecraft").last()}\"",
		),
	)

	for (name in listOf("README.md", "docs/modrinth.md")) {
		val file = repository.resolve(name)
		file.replaceText("Template Mod", config.text("name"))
		file.replaceText("Describe in one English sentence what this mod does.", config.text("description"))
	}
	if (config.text("license") == "MIT") {
		val license = repository.resolve("LICENSE")
		license.writeText(
			license.readText().replace(Regex("Copyright \\(c\\) \\d+ .*"), "Copyright (c) ${Year.now()} ${config.text("author")}"),
		)
	} else {
		println("Replace LICENSE with the text of ${config.text("license")}.")
	}
	println("Set up $modId in package $packageName.")
}

// ---------------------------------------------------------------- Modrinth

val http: HttpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(30)).build()

fun modrinthToken(): String {
	System.getenv("MODRINTH_TOKEN")?.takeIf { it.isNotBlank() }?.let { return it.trim() }
	val file = File(System.getProperty("user.home"), ".config/modrinth/token")
	if (!file.exists()) throw GradleException("set MODRINTH_TOKEN or write the token to ~/.config/modrinth/token")
	return file.readText().trim()
}

/** Calls the Modrinth API and returns the parsed response, or null if it is empty. */
fun modrinth(config: Map<String, Any?>, method: String, path: String, body: String? = null, contentType: String? = null): Any? {
	val api = (System.getenv("MODRINTH_API") ?: "https://api.modrinth.com").trimEnd('/')
	val github = config.text("github")
	val builder = HttpRequest.newBuilder(URI.create(api + path))
		.timeout(Duration.ofSeconds(60))
		.header("Authorization", modrinthToken())
		.header("User-Agent", "$github (https://github.com/$github)")
		.method(method, body?.let { HttpRequest.BodyPublishers.ofString(it) } ?: HttpRequest.BodyPublishers.noBody())
	contentType?.let { builder.header("Content-Type", it) }
	// Only reads and edits are retried: repeating a create could make a second project.
	val delays = ArrayDeque(if (method == "GET" || method == "PATCH") listOf(5L, 15L, 30L) else emptyList())
	while (true) {
		var failure: String
		var temporary: Boolean
		try {
			val response = http.send(builder.build(), HttpResponse.BodyHandlers.ofString())
			if (response.statusCode() in 200..299) {
				return response.body().takeIf { it.isNotBlank() }?.let { JsonSlurper().parseText(it) }
			}
			failure = "${response.statusCode()} ${response.body().take(300)}"
			temporary = response.statusCode() in listOf(502, 503, 504)
		} catch (error: IOException) {
			failure = error.toString()
			temporary = true
		}
		if (!temporary || delays.isEmpty()) throw GradleException("$method $path failed: $failure")
		Thread.sleep(delays.removeFirst() * 1000)
	}
}

fun patchJson(config: Map<String, Any?>, path: String, value: Any) {
	modrinth(config, "PATCH", path, JsonOutput.toJson(value), "application/json")
}

/** The project fields that the repository decides. */
fun projectPage(config: Map<String, Any?>): Map<String, Any?> {
	val url = if (config["public"] == true) "https://github.com/${config.text("github")}" else null
	return linkedMapOf(
		"title" to config.text("name"),
		"description" to config.text("description"),
		"body" to repository.resolve("docs/modrinth.md").readText().trim(),
		"categories" to config.section("modrinth").list("categories"),
		"license_id" to config.text("license"),
		"source_url" to url,
		"issues_url" to url?.let { "$it/issues" },
	)
}

fun projectId(config: Map<String, Any?>): String =
	config.section("modrinth").text("project_id").ifEmpty {
		throw GradleException("modrinth.project_id is empty: run the modrinthCreate task first")
	}

fun createProject(config: Map<String, Any?>) {
	val settings = config.section("modrinth")
	if (settings.text("project_id").isNotEmpty()) throw GradleException("modrinth.project_id is already set")
	val (clientSide, serverSide, _) = environments.getValue(config.text("environment"))
	val data = LinkedHashMap(projectPage(config).filterValues { it != null })
	data["slug"] = settings.text("slug")
	data["project_type"] = "mod"
	data["client_side"] = clientSide
	data["server_side"] = serverSide
	data["initial_versions"] = emptyList<Any>()
	data["is_draft"] = true
	data["requested_status"] = settings.text("visibility")
	val boundary = UUID.randomUUID().toString().replace("-", "")
	val body = "--$boundary\r\nContent-Disposition: form-data; name=\"data\"\r\n" +
		"Content-Type: application/json\r\n\r\n${JsonOutput.toJson(data)}\r\n--$boundary--\r\n"
	val project = modrinth(config, "POST", "/v2/project", body, "multipart/form-data; boundary=$boundary") as Map<*, *>
	val id = project["id"] as String

	// Edit only the value, so that the comments in mod.yml stay.
	val line = Regex("(?m)^([ \\t]+project_id:[ \\t]*)(\"[^\"]*\"|[^\\s#]*)")
	val text = configFile.readText()
	val match = line.find(text)
	if (match != null) configFile.writeText(text.replaceRange(match.range, "${match.groupValues[1]}\"$id\""))
	println("Created the draft ${project["slug"]} ($id)" + if (match == null) ": add the ID to mod.yml." else ".")

	val uses = settings.list("ai_disclosure")
	if (uses.isNotEmpty()) {
		// v3 is not part of the published API documentation.
		patchJson(
			config, "/v3/project/$id/disclosures",
			mapOf("set" to listOf(mapOf("type" to "ai_content", "note" to null, "uses" to uses)), "remove" to emptyList<Any>()),
		)
		println("Disclosed AI content: ${uses.joinToString()}")
	}
}

fun syncProject(config: Map<String, Any?>) {
	val id = projectId(config)
	val current = modrinth(config, "GET", "/v2/project/$id") as Map<*, *>
	val changes = projectPage(config).filter { (field, value) ->
		val old: Any? = when (field) {
			"license_id" -> (current["license"] as Map<*, *>?)?.get("id")
			"body" -> (current["body"] as String?)?.trim()
			else -> current[field]
		}
		if (field == "categories") {
			(old as List<*>?).orEmpty().map { it.toString() }.sorted() != (value as List<*>).map { it.toString() }.sorted()
		} else {
			old != value
		}
	}
	if (changes.isNotEmpty()) patchJson(config, "/v2/project/$id", changes)
	println("Updated: ${changes.keys.joinToString().ifEmpty { "nothing" }}")
}

fun submitProject(config: Map<String, Any?>) {
	val id = projectId(config)
	val nags = (modrinth(config, "GET", "/v3/project/$id/validate") as Map<*, *>)["nags"] as List<*>
	val required = nags.map { it as Map<*, *> }.filter { it["severity"] == "required" }.map { it["kind"] }
	if (required.isNotEmpty()) throw GradleException("not ready for review: ${required.joinToString()}")
	patchJson(config, "/v2/project/$id", mapOf("status" to "processing"))
	println("Submitted for review.")
}

// ---------------------------------------------------------------- release workflow

fun requireTag(): String =
	(findProperty("tag") as String?) ?: System.getenv("GITHUB_REF_NAME") ?: throw GradleException("pass -Ptag=v<version>")

fun writeCiOutputs(config: Map<String, Any?>) {
	val branches = listOf(mapOf("name" to "main", "ref" to "")) +
		config.list("older_branches").map { mapOf("name" to it.toString().removePrefix("mc/"), "ref" to it) }
	val dependencies = config.dependencyList().joinToString("\n") {
		"${it["mod_id"] ?: it["slug"]}(${it["type"]}){modrinth:${it["slug"]}}"
	}
	val outputs = listOf(
		"id=${config.text("id")}",
		"name=${config.text("name")}",
		"branches=${JsonOutput.toJson(branches)}",
		"multi_branch=${branches.size > 1}",
		"modrinth_id=${config.section("modrinth").text("project_id")}",
		"dependencies<<END_OF_DEPENDENCIES\n$dependencies\nEND_OF_DEPENDENCIES",
	).joinToString("\n", postfix = "\n")
	val file = System.getenv("GITHUB_OUTPUT")
	if (file != null) File(file).appendText(outputs) else print(outputs)
}

/** Posts CHANGELOG.md to the webhook in DISCORD_WEBHOOK_URL. */
fun postToDiscord(config: Map<String, Any?>) {
	val webhook = System.getenv("DISCORD_WEBHOOK_URL")
	if (webhook.isNullOrBlank()) {
		println("DISCORD_WEBHOOK_URL is not set: nothing posted.")
		return
	}
	val tag = requireTag()
	val release = "https://github.com/${config.text("github")}/releases/tag/$tag"
	var link = "\n\n[Download on Modrinth](https://modrinth.com/mod/${projectId(config)})"
	var body = repository.resolve("CHANGELOG.md").readText().trim()
	// Discord limits the description of an embed to 4096 characters.
	if (body.length + link.length > 4096) {
		link = "...\n\n[Read more]($release)$link"
		body = body.take(4096 - link.length)
	}
	val discord = config.section("discord")
	val footer = linkedMapOf("text" to discord.text("footer").ifEmpty { config.text("author") })
	discord.text("footer_icon").takeIf { it.isNotEmpty() }?.let { footer["icon_url"] = it }
	val embed = mapOf("title" to "${config.text("name")} $tag", "url" to release, "description" to body + link, "footer" to footer)
	val request = HttpRequest.newBuilder(URI.create(webhook.trim()))
		.timeout(Duration.ofSeconds(60))
		.header("Content-Type", "application/json")
		.header("User-Agent", "mod-release")
		.POST(HttpRequest.BodyPublishers.ofString(JsonOutput.toJson(mapOf("embeds" to listOf(embed)))))
		.build()
	val status = http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode()
	// The URL is a secret: report only the status.
	if (status !in 200..299) throw GradleException("Discord refused the post: $status")
	println("Posted to Discord.")
}

// ---------------------------------------------------------------- tasks

fun chore(name: String, help: String, action: (Map<String, Any?>) -> Unit) {
	tasks.register(name) {
		group = "mod"
		description = help
		doLast { action(loadConfig()) }
	}
}

chore("validate", "Check mod.yml") { println("mod.yml is valid.") }
// Not named "init": Gradle has a built-in task of that name.
chore("setupMod", "Rename the template to the mod described in mod.yml (run once)", ::setUp)
chore("checkVersion", "Fail unless mod.yml has the version of the tag (-Ptag=v1.0.0)") { config ->
	val tag = requireTag()
	if (tag != "v${config.text("version")}") {
		throw GradleException("mod.yml has version ${config.text("version")}, but the tag is $tag")
	}
}
chore("ciOutputs", "Write the outputs of the release workflow", ::writeCiOutputs)
chore("modrinthCreate", "Create the draft project and write its ID into mod.yml", ::createProject)
chore("modrinthSync", "Update the project page from mod.yml and docs/modrinth.md", ::syncProject)
chore("modrinthSubmit", "Send the draft to review", ::submitProject)
chore("discordPost", "Post CHANGELOG.md to Discord (-Ptag=v1.0.0)", ::postToDiscord)
