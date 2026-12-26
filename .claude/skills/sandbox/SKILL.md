---
name: sandbox
description: "The live sandbox (tools/sandbox.sh): one running game with any set of mods (Incoming, a library part, another mod of ours, someone else's, or none) in which any scene plays on command in seconds, code is swapped without a restart, frames, clips and sound are taken. Use for any work on how something looks, moves, sounds or falls, and to add a scene of your own."
---

# Sandbox

Start one client, keep it, and look at every change in it; a new game for each look wastes minutes. Works on the laptop (its
graphics card) and in the cloud (CPU, coarser and slower, the same scene).

## The loop
```sh
tools/sandbox.sh start                                   # once: the game with a flat world, ~20 s laptop, ~45 s cloud
tools/sandbox.sh shot a 'lab together' --at 0.5,2,6      # change code, then this: swaps the code, plays the scene, takes the frames
tools/sandbox.sh clip a 'lab together' 8                 # the same as a clip with sound
tools/sandbox.sh stop                                    # when done
```
Results: `mod/run/sandbox/fx/out/<name>/`. `swap` alone puts the changed code and resources in; exit code 3: this change needs `restart`
(new fields, methods or lambdas on a plain JVM, mixins, registrations, static initializers; `sandbox.sh jbr` installs a JVM that takes the first three).
The matter engine compiles its shaders once a session: after a change in the shaders of `mod/matter` stop and start; a swap says ok and draws the old ones.

## Which mods
`start` runs Incoming; `start --mods explosions,fires` those mods of `mod/settings.gradle` instead, `--mods none` only the libraries. The libraries' scenes
(`lab`) are in every run. `--jars 'create-*.jar,sable-neoforge-*.jar'` adds mods of others from the instance's folder (in the cloud `run/ci-mods`). `swap` and `shot`
build what this client runs. The sandbox itself knows no mod: opening the game, the site, camera, time, wind, sceneries, takes and hot swap are
`mod/sandbox` (`Sandbox`, its words `Words`); a wrong word lists every word there is, by mod.

## Scenes
- `lab <scene>`: scenes of the parts, without a word of Incoming: `together`, `together-brick`, `blast`, `blast-house`, `blast-inside`,
  `blast-pond`, `flats`, `cottage`, `cut`, `deep`, `fire`, `fire-pool`, `raid`, …; a wrong name lists them all. Each plays on untouched ground
  from its own eye; `lab <scene> cam` uses `--cam`.
- Incoming's own: `blast <weapon>`, `real <weapon> …`, `launch`, `flight`, `raid`, `nuke <kt>`, …; surroundings, wind, time, camera, zoom, blocks that
  change while it plays: `commands.md`.
- Any mod's effect without a line of code: `do <server command>` runs it at the point as an effect with frames, clip and sound: `shot a 'do summon tnt ~ ~ ~' --at 4.2,5`,
  `'do summon creeper ~ ~ ~ {ignited:1b}'`. What is no effect: `fx 'server <command>'`, then `fx 'snap <name>'`.

## A scene of your own
A `LabScene` in `mod/effects/src/lab` (what to build, what to start, where the eye is) and one entry in `LabScene.ALL`; nothing in the
sandbox changes. The first time it needs `restart`: the list is made at start.

A mod's own words: a class with `@SandboxPart.Here` that implements `ua.zentix.sandbox.SandboxPart` in the mod's development code (never in its jar), found by
itself. It names its words, checks and plays them (`Sandbox.onSite`, `effect`, `begin`), clears up, and may add lines to the overlay and the log. Examples: `LabPart`
(short), `IncomingPart`.

## In the cloud
```sh
python3 tools/fetch_runtime_mods.py                      # once, from the repository's root
export INCOMING_SOFT_UNIT=1 INCOMING_SOFT_HEAP=2g INCOMING_SOFT_RESERVE_MB=1500 ORG_GRADLE_PROJECT_mcModsDir=run/ci-mods INCOMING_SANDBOX_START=900
```
`INCOMING_MATTER_BRICKS=192` makes smoke cheaper; run start and shots in the background, a shot with much smoke takes 1-3 min.

## Which tool
The sandbox first. A part without Incoming, to see that it lives alone: `tools/parts_shots.sh`, `tools/lab_film.sh`. Real maps, scripted
scenarios, the whole pack: skill `client-runs`. Frame cost: `tools/stand`, `tools/parts_cost.sh`, never from sandbox frames.
