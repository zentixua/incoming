---
paths:
  - "mod/effects/**"
  - "mod/sandbox/**"
  - "mod/gradle/common.gradle"
  - "mod/gradle/library.gradle"
  - "mod/settings.gradle"
  - "mod/gradle/world_mod.gradle"
  - "mod/explosions/**"
  - "mod/fires/**"
  - "tools/clean_install.py"
  - "mod/src/test/java/ua/zentix/incoming/BordersTest.java"
---

# Libraries (`mod/matter`, `mod/effects`)

Who does what, imports, shared types and calls: `docs/design/modules.md`. The engine: `matter.md`. Here: how they are built.

- What every project of the build has alike is in `gradle/common.gradle`. Each library is a Gradle project, its jar nested in Incoming's by `jarJar project(...)`. A nested jar of the same project gets its hash for a version, and the
  loader could not merge the copies two mods carry. The plugin writes the nested range without an upper bound: the upper bound is `libraries_range` in each mod's `mods.toml`.
- Do not give `jarJar project(...)` a version block: ModDevGradle ends in a StackOverflowError.
- Loader ids `zentix_matter`, `zentix_effects` (fixed: world files and recorded packets carry them); one version, `libraries_version`. The loader takes the newest copy in the game (`clean_install.py --beside` runs one mod with newer ones). Packets are registered with `Base.version()`: another library on the other side is refused at login.
- `mod/effects/src/<part>` = package `ua.zentix.<part>`. The class path of each set in `effects/build.gradle` is the border; that only the client half (package `client` of a part) uses `scene`, `matter` and the game's client is held by
  `BordersTest`, as are the words a library may not know and the insides of the parts; what crosses today stands there by name. A part may have its own `@Mod("zentix_effects")` class; the client half is one with `dist = Dist.CLIENT`.
- One package belongs to one jar: the game refuses to start when two mods share one. Hence `src/strikeLab` (package of the engine, uses Incoming) runs in the engine's
  group and goes into the nested engine of the scenario jar.
- Incoming takes the libraries as class folders (`libraries` in `build.gradle`), so hot swap and the sandbox see their changes.
- GameTests of the libraries and of the two mods run by hand, by whoever changes them, and before a release (`release.yml`).
- Runs without Incoming, on `mod/effects/src/lab`: `./gradlew runPartsTest` (dedicated server with GameTests: also catches server code that touches client classes; `-PwithSable` adds Sable, else the tests of craft pass over; `-PwithLithium` adds Lithium), `runPartsClient`;
  Look loop of every part: the live sandbox, `lab <scene>` (skill `sandbox`).
  Without Incoming, to see that a part lives alone: `tools/parts_shots.sh <scene> [seconds,…]` plays a `LabScene` in a flat world and photographs it (a part adds its scenes to `LabScene.ALL`). A run has a name of its own: an unqualified task runs in every project that has it.
- What the parts cost together: Incoming's dev client (`tools/dev_client.sh probe`), with the parts as a player has them.
- `mod/sandbox` (`zentix_sandbox`): the live sandbox, a development mod in nobody's jar. It depends on none of our mods or libraries; they depend on it from their
  development sets only (`effects` lab, Incoming's `devtest`) and bring their words as a `SandboxPart`. What only one mod needs never goes into it.
- Unit tests of a part: `mod/effects/src/test`.
- The mods over the libraries (`mod/explosions`, `mod/fires`) share `gradle/world_mod.gradle`. Each alone: `./gradlew :explosions:runExplosionsTest`, `:fires:runFiresTest`. Beside Incoming: any run with `-PworldMods`
  (`WorldModsGameTests`, batches `world_mods_.*`). Real jars, a world of a released Incoming and two clients: `tools/clean_install.py <incoming jar> --beside <jar> <jar> --client --world-of <released jar>`.
- A round of Incoming that explodes through the game goes on the list `data/zentix_explosions/tags/*/keeps_its_explosion.json` (`everyRoundKeepsItsExplosion`), or the explosions mod takes it for an ordinary one.
- Other mods' explosions (`mod/explosions`): what is left to its author stands by class in `WorldExplosions.KEPT_CLASSES` (no charge but goes off as one, a cannon's shot that strikes; or breaks blocks beside the list others see), by entity in the mod's own tag; a mod that asks
  by an event of its own whether it may break is heard through `Barred`; a hook into another mod is listed in `OtherMods`, which applies it only beside that mod; a mod that shows an explosion by a packet of its own keeps still when `Takeover.took` it, through a `@Pseudo` mixin by name, no jar of it on
  the class path. A hook that no longer fits lets that mod show its own as well, it never stops the game (`defaultRequire` 0): with a new version of such a mod run `:explosions:runExplosionsTest` with 1 and the jars in `explosions/run/gametest/mods` (`OtherModsGameTests`; without them they pass over).
  Create Diesel Generators burns fuel by a chain of explosions of its own; what is left of a pool is where that chain runs into a dead end, with us as without (`aPoolOfFuelBurnsAsItsAuthorHasIt`).
- The fires mod has one hook, in the game's fire block; where another mod has written that anew there is no place for it: the game starts, `Hook` logs a warning and ordinary fire stays the game's.
- A machine of Incoming is a thin cabin, not the steel its sound tells: its material is in `data/zentix_effects/data_maps/block/facts.json`, so a blast beside it breaks it.
- The GameTest server has `doFireTick` off: a test of fire turns it on and back.
- Destruction's physics library (Jolt) lies in the jar as plain files, unchanged from Maven Central (`META-INF/jolt`, its README.txt and SHA256SUMS.txt), and runs in a class loader of its own (`run/Physics.java`): never `jarJar` it, nor put its classes at the root: another
  mod that carries the same package (Velthoric) would stop the start. Only `destruction/jolt` may name its classes.
- The jar is open to whoever checks it, a store or a player: `META-INF/CONTENTS.txt` tells what is in it and what it does, every sentence literally true, and `open_contents` (`tools/release_checks.py jar <jar>`, also run by `clean_install.py` and before a release) holds the jar to it:
  what it never does (`NEVER`: connections, processes, shutdown hooks, environment, Java arguments, a look at the stack, `/proc`), what only the named classes do (`ONLY`: files, native code, reflection, management interface, keys, pipeline), each private member of another mod, the kinds
  of files (none of a format of our own: pictures are PNG, tables JSON). No closed field of the game by reflection (an access transformer line with its reason instead). What a run from the sources sets by hand is a plain field of a class `Checks` (`matter`, `base/api`, Incoming's `util`), set from `-D` by classes outside the jar
  (`LabFlags`, `rig/DevFlags`): production code reads no Java argument.
  **A new class under `ONLY`, private member, packet field or file written gets its line in `CONTENTS.txt` in the same pull request;** so does a hook into another mod. A suspicious thing is removed or done the plain standard way where players lose nothing by it, else told there and in its class: never renamed, encoded or split to get past a check.
- Where mixins are not required, an interface another class has only through one of them is asked for with `instanceof`, never cast (`MixinBorrowTest`). A closed field of the game is opened by the access transformer, not by an accessor: an accessor that found no field still lends its type, without its methods.
- World state of the base lives in level attachments and objects tied to the level, never statics. `ua.zentix.base.inside` is nobody's to import: parts use `api`.
- Hooks into Sodium and Iris go by `base/api/Hooks`: before any is applied, all that the mixins and the helpers in packages of the same last name (`…/sodium/`) name of that mod is looked up in the installed copy; with one name missing none
  of the set is applied, the log has one line, and the game goes on without that part. A config that is not required does not do this: a class or a place that is gone still ends the game. A new hook joins its set's list (`SodiumHooksTest`).
