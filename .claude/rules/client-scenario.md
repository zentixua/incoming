---
paths:
  - "mod/src/devtest/java/ua/zentix/incoming/{scenario,client}/**"
  - "tools/client_scenario.sh"
  - "tools/dev_client.sh"
  - "tools/prod_client.py"
  - "tools/sandbox.sh"
  - "tools/soft_gl.sh"
  - "mod/src/sandboxAgent/**"
---

# Client runs: pitfalls

How to run the dev client, sandbox, scenarios and full-pack client, their catalogs and timings: plugin skill
`client-runs`; the design reasons behind `Sandbox`/`SandboxCommand` (time receipt, quiet window, `nuke … near`
determinism, hot-swap limits) are in its `sandbox.md`, the scenario environment (`INCOMING_EXPORT`, `INCOMING_SIZE`)
in its `scenarios.md`. Laptop jobs, GPU lease, nested KWin: `rigs.md`.

## Page media (Artem's shot rules)
- A fixed camera per page clip: no keyframe motion, pan or zoom unless Artem asks. The mod's effects, impact camera
  shake included, stay on (never disabled in the filming copy). Record with the normal full pack and shaderpack, then
  Flashback's native keyframe and export; stills come from that same exported take.
- Factory shots: near ground level, looking slightly up, about half sky and half target; several missiles launched
  ~1.5 km behind the camera through a waypoint above it, a few dozen blocks of target spread: missiles against the sky
  over the camera, their approach, impacts at different points. Check sight lines against the actual world blocks
  across the impact area (houses, trees, walls in front) in the real client view as well as by rays.
- Nuclear clips: one fixed eye-height camera on low natural ground (the foot of a rise when asked), never a hilltop or
  roof; Artem's target, yield and distance; check the real view before launching; framing chosen once for flash,
  fireball, rising cloud and the visibly approaching wave; record until the wave covers the camera.
- Store gallery publishing reconciles the configured set: each image once, a caption of what is actually visible; a
  repeated draft run leaves the same gallery.
- Before merge a fresh visual session checks the actual stills and clip frames against Artem's shot list (camera,
  approach, impacts, nuclear phases, gallery); a successful export proves none of it.

## Input and reload
- XTEST events (xdotool) never reach the game's Xwayland window inside a nested KWin `--virtual`: input goes through
  `DevHands` inbox files (dev client) or `SandboxCommand` (sandbox).
- The dev client's bare `reload` reads `build/resources`: a shader edit in `src` needs `swap` (held bursts: look skill).
- Single-player pauses during a resource reload and the screen takes ~1 s more to fade: effects started then stand
  still, so `reload` waits for the loading screen to go and the pause to end.
- A server burst leaves its ruins in the dev client's world copy (saved on `stop`): an untouched map is a new `<save>`
  name with `--from` again.
- The dev client's ceiling is heap + 6 GB: a real map with a 100 kt burst peaked at 8.85 GB with a 4 GB heap, and heap
  + 2 GB was killed while loading the world.

## Time and frames
- `/tick freeze` holds the nuclear show's age (`ClientNuclear`: eye-following state still updates), particles and the
  conventional clouds, smoke, shake and heat shimmer (`ClientTicks`, `client.md`). On a CPU client a frozen frame can
  still change once (the frame-budgeted smoke preparation finishes late): judge a hold by the per-second `SCENARIO far
  blasts` line (`hot [r h dT]` and puffs fixed), not one frame pair.
- `/tick rate` cannot speed the client up (1.21.1 uses `max(50 ms, mspt)`): it only slows; a faster server ran ruins
  ahead of the visual front.
- A frame is taken at the first render whose age (tick + partial tick) reaches its second, never at a tick boundary:
  at whole ticks a 30 fps GPU clip jumped 45–145 ms every half second (each PNG write stalls the render thread ~0.1 s)
  and everything lurched at ~2 Hz. GPU takes slow the world to `GPU_FRAMES_PER_TICK` (48) renders per tick; check
  `capture.json` ages (steps of 1/30 s) before judging motion.
- llvmpipe draws 3–10 frames/s (a matter grid frame up to 47 s), so for the last `Sandbox.PACE_LEAD` (2 s) before a
  due frame the sandbox freezes the world and steps it one tick per rendered frame (`Sandbox.step`, the server's
  `tickRateManager()`, not `/tick`, whose feedback prints into the frame); a slowed rate alone let one slow frame run
  many ticks (a 0.75 s frame landed at 1.42 s). Stepped frames land on whole ticks; GPU takes pace the rate
  (`Sandbox.paceFrame`). Pacing a whole nuke made a frame at 130 s take tens of minutes, hence the lead window.
  Pacing follows the armed take (effects that `clear` first keep it). A slowed take's sound is not real time: `shot`
  records sound in a second real-time take.
- A server can lag client ticks during world generation: scenario frames anchor to events, not a counter. llvmpipe
  stalls in the first detonation ticks, so a screenshot can be a frame one or two ticks old; llvmpipe builds chunk
  sections slowly, so entities can be missing for frames after a jump; guide shots wait three rendered frames
  (`settle`) because llvmpipe ticks in batches between frames.

## Comparing takes
- A plain `nuke` detonates at the take's game time and world wind is a function of it (`Wind.at`): main and branch
  takes in different orders drift the cloud by pixels. Equality claims need the law shown equal by a test.
- With `incoming.scenario` the nuclear seed derives from the ID (`NuclearWarhead`) and pall detail is pinned
  (`PallPass.Detail.pin`; llvmpipe's budget would lower it to LOW). A frame-time run measures the game's cost only with
  the ladder on (`-Dincoming.pall.adaptive=true`): pinned, a 1 Mt passage at 3 km held 30–59 ms a frame that the game
  steps down from within a second.
- A single-player frame-time run puts the integrated server and its JIT on the client's CPU (1 Mt at 3 km: 13.2 cores
  busy, worst second 8–12 frames, against 33–46 on a dedicated server); capping `-XX:CICompilerCount` only hands the
  cores to chunk meshing. Check hitches on a dedicated server (`incoming.server`).
- llvmpipe and GPU pictures match (blast frames mean |Δ| 4–7 of 255, as between two GPU runs), but llvmpipe `nuke …
  near` frames lag the GPU's front by 80–90 m and llvmpipe sound takes of `real missile` are 5–11 dB louder at 2–6 s:
  prefer the GPU when they differ. fps, layer GPU times and the pall budget on llvmpipe are not frame costs (GPU and
  `tools/stand`).
- A sky-only mask frame (same camera and time, `blast drone`) differs from the nuke frame beyond render distance (the
  pall's terrain floor) and where vanilla clouds drift (client ticks): the sandbox `options.txt` keeps
  `renderClouds:"false"` (`client_options`); cut the mask at the frame's own horizon.
- With the shaderpack and no DH, ground beyond render distance is fog/clouds; without DH there is no water beyond render
  distance (the sea ring appears only when the front enters it). Cloud DH builds little and draws columns: record the
  guide without `dh`; LOD share shows in `SCENARIO … depth:`.
- A fresh scenario world (first run) draws vertical pall stripes: compare runs on the same world.
- Unseeded, the same strike order lands blocks apart (a bunker-buster 5 m off collapsed 746 against 1302 blocks):
  replay a player's strike with `/incomingtest seed` and `gametime` (`client-runs` skill); collapse still varies with
  chunk readiness.

## Building scenes
- `fill` in an unloaded place does nothing ("That position is not loaded"): `forceload` or generate the chunks first;
  a spectator loads asynchronously, so a scene at generator height can put the viewer underwater.
- A creative player on a platform is thrown off by the wave (1.5 km, 2 psi): viewers are spectators. Frozen ocean has
  ice; a plain can border sea or snow forest where a pond freezes; a camera inside an ice spike or under a hill is
  dark: place viewers above the highest terrain nearby and pick sites by the generator, not by loading.
- `place feature` trees have random shapes; the sandbox's oaks are regular block canopies.
- Guide scenes: steps are planned in the constructor before world entry, so camera-dependent values (`view`, `along`,
  `across`) go only in lambdas; HUD layers rise in z and GUI uses the depth test, so clear depth before a key caption;
  a SAM under leaves has no open sky; a missile approaches from behind the shooter and does not see the slope between
  (from a hill it hits summit trees): film with collinear `from`/`via` from the lower side.
- The accessibility welcome screen and an unfocused pause break a headless client: `client_scenario.sh` writes its
  own `options.txt` (a run without the script needs a hand-written one, else the first-launch screen stalls it).

## Sandbox constraints
- The sandbox runs `devtest` without Create and Sable: a GameTest holder that calls them directly stops it at launch
  (`gametest.md`, optional mods); CI "Песочница" catches it.
- `shaders` without Sodium/Iris jars, or `dh` without the DH jar (Gradle takes instance mods by pattern and silently
  skips missing ones), exits 2 instead of recording without them; `start shaders` without an instance shaderpack
  refuses.
- Artem's game is detected by `artem_playing` (`gpu_lease.sh`: java working in the Prism instance directory or Prism
  group), not by command line: with `MC_DIR` at the instance, sandbox mods share its path and `pgrep -f
  'PrismLauncher/instances/'` matched the sandbox itself.
- Server ruins and pall state accumulate with each nuclear take: the default heap runs out on the second one
  (`INCOMING_SOFT_HEAP=4g`, restart between nuclear takes). A cold Mesa cache (`~/.cache/incoming-mesa-shaders`,
  shared by every tree) compiles the nuclear volume shaders for 140 s (laptop) or 74 s (netcup) before `ready`.
- A host with little free memory: Vineflower's decompile was OOM-killed under a 3.5 GB ceiling (`-PnoRecompile`); a
  cold decompile also overruns `sandbox.sh check`'s heap + 2 GB, so Gradle prepares outside the ceiling.
- A stray client that is not yours is reported to the lead, never killed (`tools/stray_clients.sh` only reports).
