# Development pipeline

The mod is made the way NeoForge mods usually are: a development client stays open and each change goes into it. Rules are in
[AGENTS.md](../AGENTS.md), the contributor's steps in [CONTRIBUTING.md](../CONTRIBUTING.md).

## Edit and look

```sh
cd mod
./gradlew runClient -PhotSwap -PquickPlay=<save>
```

- `runClient` starts the mod from its classes. Create, Sable, Aeronautics and spark stand beside it as development-only dependencies from
  Modrinth (`otherMods` in `mod/build.gradle`); `INCOMING_BESIDE=sodium,iris` or `=voxy,roxy` puts others there instead. None of them gets
  into the jar.
- `-PquickPlay=<save>` passes the game's own `--quickPlaySingleplayer` and opens that world of `run/client/saves` without the menu.
- `-PhotSwap` runs the client on JetBrains Runtime 21 with `-XX:+AllowEnhancedClassRedefinition` and a debug port on loopback; Gradle
  downloads the runtime. "Reload changed classes" in the IDE puts edited code in: method bodies, new methods, fields and classes.
- F3+T reloads textures, models, sounds and shaders; `/reload` recipes, loot and tags. Mixins, registrations and static initializers need a
  restart.
- `/tick freeze` and `/tick step <n>` hold and move a moment.

Without a screen the same loop is `tools/dev_client.sh` (a real map) and `tools/sandbox.sh` (scenes on flat ground, with frames, clips and
sound): the [client-runs](../.claude/skills/client-runs/SKILL.md) and [sandbox](../.claude/skills/sandbox/SKILL.md) skills.

## Tests

- `./gradlew build`: compiles without warnings, runs the unit tests (laws without Minecraft, codecs, data).
- `./gradlew runGameTestServer`: behaviour in a loaded game; `-PgametestOnly=<regex>` a part of it
  ([gametest.md](../.claude/rules/gametest.md)). `./gradlew runServer`: a dedicated server.
- CI runs these two on one machine, as any mod's does; `Итог` is the required result.

## Speed

One scene, the same before and after, in a client without a debugger: `/spark profiler` for the server, `/sparkc profiler` for the client, or
`tools/dev_client.sh probe`, which gives FPS second by second.

## The finished jar

Built by CI and started in an ordinary launcher once, before a release.

References: [ModDevGradle](https://docs.neoforged.net/toolchain/docs/plugins/mdg/),
[GameTest](https://docs.neoforged.net/docs/1.21.1/misc/gametest),
[JetBrains Runtime](https://github.com/JetBrains/JetBrainsRuntime),
[hot swapping](https://wiki.fabricmc.net/tutorial:hotswapping), [spark](https://spark.lucko.me/docs).
