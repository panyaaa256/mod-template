# Template Mod

Fabric mod template using Stonecutter.

## New mod: replace the placeholders

| Placeholder | Where |
|---|---|
| `template` (mod id) | `settings.gradle.kts` (`rootProject.name`), `stonecutter.properties.toml` (`mod.id`), `fabric.mod.json`, `release.yml` (`MOD_ID`), file name of `template.mixins.json` |
| `Template Mod` | `fabric.mod.json`, `release.yml` (`MOD_NAME`), `.github/modrinth/project.json`, this file |
| `Describe in one English sentence ...` | `fabric.mod.json`, `.github/modrinth/project.json`, `docs/modrinth.md` |
| `com.panyaaa256.template` | package directories under `src/`, `fabric.mod.json`, `template.mixins.json` |
| `panyaaa256/template` | `fabric.mod.json` (`contact`), `.github/modrinth/project.json` |
| `panyaaa256` | `stonecutter.properties.toml` (`mod.group`), `fabric.mod.json` (`authors`), `LICENSE`, `release.yml` (`DISCORD_FOOTER`) |

For a client-only or server-only mod, delete the other entrypoint and its sources, and set `environment` in `fabric.mod.json` to `client` or `server`.

## Common settings

### Mod version

`mod.version` in `stonecutter.properties.toml`.

### Minecraft versions

1. `versions(...)` and `vcsVersion` in `settings.gradle.kts`
2. A table for each version in `stonecutter.properties.toml`
3. `stonecutter active` in `stonecutter.gradle.kts`: the newest version

### Renames between versions

Write the code for the newest version. When a name differs in an older version, add a replacement to `stonecutter.gradle.kts`. It is a plain string replacement over all sources, so keep the strings specific.

### Dependency versions

Versions are fixed per Minecraft version in `stonecutter.properties.toml`. Raise them when you add a Minecraft version, or when you need a fix or a new feature.

| What | Where to look it up |
|---|---|
| Fabric API, Fabric Loader, Loom | https://fabricmc.net/develop |
| Mods from Modrinth | the mod's "Versions" page, filtered by Minecraft version and Fabric |
| Stonecutter, loom-back-compat | https://maven.kikugie.dev |

If a Modrinth version number is used for more than one Minecraft version, put the version ID in the file instead, with the number in a comment.

Tool plugins are in `settings.gradle.kts`; update Gradle with `./gradlew wrapper --gradle-version <version>`. Check them when a new Minecraft version does not build.

The versions here are what the mod is built with. The versions players need are the ranges in `fabric.mod.json`, except Fabric Loader: its minimum follows `deps.fabric_loader`.

### Dependencies

Add the version to each table in `stonecutter.properties.toml`, then add the dependency in three places:

1. `build.gradle.kts`, `dependencies`
2. `fabric.mod.json`, `depends` or `suggests`
3. `release.yml`, `modrinth-dependencies`

```kotlin
// From Modrinth
modCompileOnly("maven.modrinth:<slug>:${sc.properties["deps.<name>"]}")
modLocalRuntime("maven.modrinth:<slug>:${sc.properties["deps.<name>"]}")   // also load it in runClient

// From another Maven repository: add the repository to `repositories` too
modImplementation("group:artifact:version")

// Bundled in the mod jar
include(modImplementation("group:artifact:version")!!)
```

### Mixins

List them in `src/main/resources/<id>.mixins.json`.

### Access widener

Put it in `src/main/resources/<id>.accesswidener`, starting with the header `classTweaker v1 official`, and add `"accessWidener": "<id>.accesswidener"` to `fabric.mod.json`. Without that line it only applies at compile time.

### Icon

Put a PNG in `src/main/resources/assets/<id>/` and add `"icon": "assets/<id>/icon.png"` to `fabric.mod.json`. Modrinth does not allow AI-generated images.

## Development

```sh
./gradlew build                               # all Minecraft versions
./gradlew buildAndCollect                     # jars into build/libs/<version>/
./gradlew "Set active project to <version>"
./gradlew "Reset active project"              # before committing
```

## Release

Write the notes for this release in `CHANGELOG.md`, raise `mod.version`, then:

```sh
git tag v<version>
git push origin main v<version>
```

The tag creates a GitHub Release, uploads to Modrinth, updates the Modrinth page from `.github/modrinth/project.json` and `docs/modrinth.md`, and posts to Discord.

| Repository setting | Value |
|---|---|
| variable `MODRINTH_PROJECT_ID` | Modrinth project ID. Until set, only the GitHub Release is made |
| secret `MODRINTH_TOKEN` | Token with Create, Read, Write versions and Read, Write projects |
| secret `DISCORD_WEBHOOK_URL` | Optional |

Create the Modrinth project before the first upload.

For older Minecraft versions on their own branches (`mc/<range>`), add them to the `build` matrix in `release.yml` and give every branch the same `mod.version`.

## License

[MIT](LICENSE)
