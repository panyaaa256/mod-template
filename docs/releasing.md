# Setup and releases

## Starting a new mod

1. Copy this template ("Use this template" on GitHub, or copy the folder).
2. Edit `mod.yml`. It holds every value that differs between mods.
3. Run `./gradlew -p tools setupMod` once. Package names, class names and the README follow `mod.yml`, and the sources of the side the mod does not run on (client or server) are removed.
4. Run `./gradlew build` to check that it builds.

## Where things live

| What | File |
|---|---|
| Name, version, Minecraft versions, dependencies, Modrinth, Discord | `mod.yml` |
| Fabric API per Minecraft version, toolchain versions | `stonecutter.properties.toml` |
| Entrypoints and mixin configs | `src/main/resources/fabric.mod.json` |
| Modrinth description | `docs/modrinth.md` |
| Release notes (the next release only) | `CHANGELOG.md` |

The build fills in the id, name, dependencies and other metadata of `fabric.mod.json` from `mod.yml`.

An icon goes in `src/main/resources/assets/<id>/icon.png`. Modrinth does not allow AI-generated images.

## Chores

`tools/` is a separate Gradle build, so these run without downloading Minecraft. `./gradlew -p tools tasks --group mod` lists them.

| Task | What it does |
|---|---|
| `validate` | Checks `mod.yml` |
| `setupMod` | Renames the template (once) |
| `modrinthCreate` | Creates the draft project and writes its ID into `mod.yml` |
| `modrinthSync` | Updates the project page (CI runs it on each release) |
| `modrinthSubmit` | Sends the draft to review |

`checkVersion`, `ciOutputs` and `discordPost` are used by CI.

## First publication

1. `gh repo create <owner>/<repo> --private --source . --push` (for a public repository, use `--public` and set `public: true` in `mod.yml`).
2. Add the secrets:

   ```sh
   gh secret set MODRINTH_TOKEN -R <owner>/<repo>
   gh secret set DISCORD_WEBHOOK_URL -R <owner>/<repo>   # optional
   ```

   The CI token needs Create versions, Read versions, Write versions, Read projects and Write projects.

3. Create the Modrinth draft with `./gradlew -p tools modrinthCreate`. The local token, in `MODRINTH_TOKEN` or `~/.config/modrinth/token`, also needs Create projects. Commit the project ID written into `mod.yml`.
4. Release (next section). The jars are uploaded to the draft.
5. Send it to review with `./gradlew -p tools modrinthSubmit`.

`modrinth.ai_disclosure` is applied only by `modrinthCreate`. Change it on Modrinth afterwards.

## Releasing

1. Raise `version` in `mod.yml`.
2. Rewrite `CHANGELOG.md` for this release.
3. Run `./gradlew build` and test in game.
4. Commit, tag and push:

   ```sh
   git tag v<version>
   git push origin main v<version>
   ```

`.github/workflows/release.yml` then creates the GitHub Release, uploads to Modrinth, updates the project page and posts to Discord.

- While `modrinth.project_id` is empty, only the GitHub Release is made (no Discord post either).
- Without `DISCORD_WEBHOOK_URL`, the Discord post is skipped.
- If a Modrinth upload fails, use "Re-run failed jobs" in Actions to continue where it stopped.

## Stonecutter

- Write the sources for the newest version, the last one in `minecraft` in `mod.yml`.
- Put renames between versions into the replacements in `stonecutter.gradle.kts`.
- Switch versions with `./gradlew "Set active project to <version>"`. Run `./gradlew "Reset active project"` before committing.
- When the newest version changes, set `stonecutter active` in `stonecutter.gradle.kts` to the same value.

### Moving old versions to a branch

When the API differences grow large, create an `mc/<range>` branch whose `mod.yml` lists only its own versions, and add the branch name to `older_branches` on main. Before releasing, give every branch the same `version` and push it.
