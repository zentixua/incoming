---
name: client-runs
description: "The game started from the sources, the everyday way to work on the mod: start it once, change code, swap it in, look, measure. The dev client on a real map (tools/dev_client.sh), which mods stand beside, FPS and spark, the few checks with a start of their own, with a card and without. Scenes on flat ground: skill sandbox."
---

# The game from the sources

One game stays open; each change goes into it. No jar is built or copied: the finished jar is started once, before a release.

| By hand, in an IDE | Without a screen (agents) |
|---|---|
| `./gradlew runClient -PhotSwap -PquickPlay=<save>` | `tools/dev_client.sh start <save>`: a real map; `tools/sandbox.sh start`: flat ground with scene words (skill `sandbox`) |
| "Reload changed classes" | `… swap` |
| F3+T, `/reload` | `… swap` does it when such files changed |
| `./gradlew runServer`, `runGameTestServer`, `test` | the same |

## What goes in without a restart
The client runs on JetBrains Runtime 21 with `-XX:+AllowEnhancedClassRedefinition` and a debug port (`-PhotSwap`); `swap` compiles and
hands the changed classes over by `jdb`, as an IDE does.
- Method bodies, new methods, fields, lambdas and classes: swap. A new static field stays empty: its initializer does not run again.
- Textures, models, sounds, language, shaders: F3+T. Recipes, loot, tags: `/reload`.
- Mixins, registrations (blocks, items, entities, sounds, packets), static initializers: `stop` and `start`, half a minute into the same world.
- The matter engine compiles its shaders once a session: after a change in the shaders of `mod/matter` restart too.

## A real map
```sh
tools/dev_client.sh start city --from <world dir>        # --from only the first time: the world is copied
tools/dev_client.sh cmd 'tp @s -515 200 102 -131 12' 'time set noon' 'incoming nuke now at -39 67 -440 15 ground'
tools/dev_client.sh shot a                               # change code, then: swap, again, cmd, shot
tools/dev_client.sh keep; tools/dev_client.sh again      # keep the scene; put the untouched world back, same game
tools/dev_client.sh stop
```
`tick freeze` holds a moment, `tick step <n>` moves it. The script's header lists the rest (`film`, `age`, `skip`, `watch`, `smoke`, `diag`).

## Which mods stand beside
Dependencies of the development run in `mod/build.gradle` (`otherMods`), downloaded by Gradle, never part of our jar; which and when:
AGENTS.md. Create, Sable, Aeronautics and spark are in `runClient` and `runServer`. `--sodium`, `--photon`, `--voxy` replace the first
three; anything else by name or Modrinth `project:version`: `--beside sodium,iris`, `--beside none` for no other mod; a shader pack: `INCOMING_SHADERPACK=<file>`.

## Speed
On one machine with a card, without the debugger, the same scene before and after:
```sh
tools/dev_client.sh start city --sodium                  # or --photon, --voxy
tools/dev_client.sh probe '<strike>' --profile           # FPS, longest frame and tick by second; what the threads did in long frames
tools/dev_client.sh probe '<strike>' --until 900         # the render thread's first 900 ms after the flash, every method of ours, sampled at 2 ms
tools/dev_client.sh cmd 'spark profiler cancel' 'spark profiler start --timeout 30'   # spark's own background profile first; 'sparkc …' the client; `stop --save-to-file` keeps it local
```
- The first strike after a start is cold: play one, `again`, then measure. Tries differ by 2-4 FPS: old and new in turn, one session.
- For a cure, `stop` and `start`: a client that measures has no debugger. With `--debug` it swaps, and its numbers are only a hint.
- `nuke now` bursts at once, without what is prepared during the flight; when that is measured, `nuke at` (90 s of flight).

## Checks with a start of their own
`tools/client_scenario.sh`: `guide` (pictures of the player guide), `firstuse`, `firstuse-ru` (a new player's screens), `leak` (memory
after leaving a world), `replay` (Flashback), `far-land` (Voxy's far land in a replay: `tools/prod_client.py far-land`), `export` (a video begins with what the replay shows there: the same way), `viewfx`, `matter-blocks`, `commands` (steps from `INCOMING_COMMANDS`: `CommandPlan`).
`tools/mp_scenario.sh`: a server and two clients. `tools/prod_client.py`: a copy of a player's pack, only to repeat a fault reported from it
or to film (`rigs.md`).

## Where it runs
- **With a card,** any: everything, Voxy and Photon too. Push the branch and switch the clone there to it: no merge, no wait for CI. A rented
  machine: `tools/rented_box.sh` (skill `rented-gpu`). Artem's laptop has a queue and jobs of its own: `rigs.md`.
- **Without one (cloud).** `export INCOMING_SOFT_HEAP=2g INCOMING_SOFT_UNIT=1 INCOMING_SOFT_RESERVE_MB=1500 INCOMING_SANDBOX_START=900 INCOMING_MATTER_BRICKS=192`
  (the last: coarser, cheaper smoke), one client at a time, drawn by the CPU: right for behaviour and rough tries of a look, never for FPS. A look is
  proven with players' smoke (`INCOMING_MATTER_BRICKS=448`). A sandbox `shot`
  with `--wav 0` unless the sound is judged: a frame of a blast takes half a minute, its sound several more. Voxy asks for OpenGL 4.6;
  in a launcher's folder it also drew on the CPU, seconds a frame, with `MESA_GL_VERSION_OVERRIDE=4.6 MESA_GLSL_VERSION_OVERRIDE=460`. `--photon` starts, but Photon's own picture does not draw (a shader over the CPU's memory limit).
- Nuclear takes in the sandbox: `INCOMING_SOFT_HEAP=4g`, a restart between them.

Pitfalls: `.claude/rules/client-scenario.md`.
