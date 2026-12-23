---
paths:
  - "mod/effects/**"
  - "mod/gradle/library.gradle"
  - "mod/settings.gradle"
  - "tools/check_libraries.py"
---

# Libraries (`mod/matter`, `mod/effects`)

Who does what, imports, shared types and calls: `docs/design/modules.md`. The engine: `matter.md`. Here: how they are built.

- Each library is a Gradle project, its jar nested in Incoming's by `jarJar project(...)`. A nested jar of the same project gets its hash for a version, and the
  loader could not merge the copies two mods carry. The plugin writes the nested range without an upper bound: the upper bound is `libraries_range` in each mod's `mods.toml`.
- Do not give `jarJar project(...)` a version block: ModDevGradle ends in a StackOverflowError.
- Loader ids `zentix_matter`, `zentix_effects` (provisional until the first release, fixed by it: world files and recorded packets carry them); one version, `libraries_version`.
- `mod/effects/src/<part>` = package `ua.zentix.<part>`. The class path of each set in `effects/build.gradle` is the border; that only the client half (package `client` of a part) uses `scene`, `matter` and the game's client is held by
  `tools/check_libraries.py`. A part may have its own `@Mod("zentix_effects")` class; the client half is one with `dist = Dist.CLIENT`.
- One package belongs to one jar: the game refuses to start when two mods share one. Hence `src/strikeLab` (package of the engine, uses Incoming) runs in the engine's
  group and goes into the nested engine of the scenario jar.
- Incoming takes the libraries as class folders (`libraries` in `build.gradle`), so hot swap and the sandbox see their changes.
- Runs without Incoming, on `mod/effects/src/lab`: `./gradlew runPartsTest` (dedicated server with GameTests: also catches server code that touches client classes; with `-PmcModsDir=run/ci-mods` Sable is in it too, else the tests of craft pass over), `runPartsClient`;
  Look loop of every part: the sandbox, `tools/sandbox.sh start`, then `shot <name> 'lab <scene>' --at 0.5,2` (a live client with hot swap, camera, sound; client-runs skill, `sandbox.md`).
  Without Incoming, to see that a part lives alone: `tools/parts_shots.sh <scene> [seconds,…]` plays a `LabScene` in a flat world and photographs it (a part adds its scenes to `LabScene.ALL`). A run has a name of its own: an unqualified task runs in every project that has it.
- What the parts cost together, by the real clock: `tools/parts_cost.sh <name> [scenes]` (`lab/client/Cost.java`, scenes `house`, `fires`, `raid` of `lab/Together.java`; Sodium,
  shader packs and Voxy by its variables). Numbers count only from the laptop's card; its first scene is the session's first blast, cold, so `blast` stands twice.
- Unit tests of a part: `mod/effects/src/test`.
- Destruction's physics library (Jolt) lies in the jar as data and runs in a class loader of its own (`run/Physics.java`): never `jarJar` it. Only `destruction/jolt` may name its classes.
- World state of the base lives in level attachments and objects tied to the level, never statics. `ua.zentix.base.inside` is nobody's to import: parts use `api`.
