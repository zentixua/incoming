---
name: sandbox
description: "Scenes on flat ground in the running dev game (tools/sandbox.sh): any effect of any mod plays on command, frames, clips and sound are taken at exact seconds, code is swapped in without a restart. Use for work on how something looks, moves, sounds or falls, and to add a scene of your own."
---

# Sandbox

The same development client as in skill `client-runs`, opened in a flat world and given words for scenes. Start it once, keep it.

```sh
tools/sandbox.sh start                                   # ~20 s laptop, ~45 s cloud
tools/sandbox.sh shot a 'lab together' --at 0.5,2,6      # change code, then this: swaps it in, plays the scene, takes the frames
tools/sandbox.sh clip a 'lab together' 8                 # a clip with sound
tools/sandbox.sh stop
```
Results: `mod/run/sandbox/fx/out/<name>/`. `swap` alone puts the change in; code 3, or a registration or static initializer: `restart` (what needs it: skill `client-runs`).

## Mods
Incoming runs by default; `--mods explosions,fires` other mods of ours, `--mods none` only the libraries. `sodium`, `shaders`, `voxy`, `dh` or
`--beside create,sable` put other mods beside. The sandbox (`mod/sandbox`) knows no mod; a wrong word lists every word there is.

## Scenes
- `lab <scene>`: the libraries' parts without Incoming (`together`, `blast-house`, `fire`, …; a wrong name lists them).
- Incoming's: `blast <weapon>`, `real <weapon>`, `launch`, `flight`, `raid`, `nuke <kt>`, … Their options, surroundings, wind, time, camera:
  `commands.md`.
- Anything else: `do <server command>` plays it at the point as an effect: `shot a 'do summon tnt ~ ~ ~' --at 4.2,5`. What is no effect:
  `fx 'server <command>'`, then `fx 'snap <name>'`.

- The hard cases for smoke, dust and haze (house, pit, street, afar, inside, night, raid), one sheet for each branch: `uv run tools/matter_scenes/run.py <label> --core`
  (README there).
- A library's scene as a film or stills in a game of its own, without Incoming: `tools/lab_film.sh <scene>`, `tools/parts_shots.sh <scene> [seconds]`.

## A scene or word of your own
A scene: a `LabScene` in `mod/effects/src/lab` and an entry in `LabScene.ALL`. A mod's own words: a class with `@SandboxPart.Here`
implementing `SandboxPart` in its development code (`LabPart` is the short example, `IncomingPart` the long one). Both need a `restart` the first time.
