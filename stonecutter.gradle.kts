plugins {
	id("dev.kikugie.stonecutter")
}

// The newest version in settings.gradle.kts.
stonecutter active "26.3"

// Renames between versions, so that code needs no `//? if` blocks for them:
// https://stonecutter.kikugie.dev/wiki/v2/reference/syntax/replacements
stonecutter parameters {
	replacements {
		string(current.parsed >= "1.21.11") {
			replace("ResourceLocation", "Identifier")
		}
		// Access widener header
		string(current.parsed >= "26.1") {
			replace("accessWidener v2 named", "classTweaker v1 official")
		}
	}
}
