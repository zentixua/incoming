---
paths:
  - "mod/src/devtest/java/ua/zentix/incoming/{scenario,client}/**"
  - "tools/client_scenario.sh"
  - "tools/dev_client.sh"
  - "tools/prod_client.py"
  - "tools/sandbox.sh"
  - "tools/soft_gl.sh"
  - "tools/hotswap.sh"
  - "mod/sandbox/**"
---

# Client runs: pitfalls

How to run: skill `client-runs`; scene words: skill `sandbox`; the card, jobs, isolation: `rigs.md`.

## Page media (Artem's shot rules)
- A fixed camera per page clip: no keyframe motion, pan or zoom unless Artem asks. The mod's effects, impact camera
  shake included, stay on (never disabled in the filming copy). Record Incoming with Sodium,
  Iris and the shader pack (Voxy when the far view is in frame), then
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
- Keys sent by XTEST (xdotool) never reach the game inside a nested KWin: input goes through files, `DevHands` in the dev client, a
  `SandboxPart` in the sandbox.
- JFR from the start and ZGC each switch the runtime's wider redefinition off: a client meant for hot swap has neither; after `probe
  --profile` only method bodies swap.
- Single-player pauses during a resource reload and the screen fades for ~1 s more: `reload` waits for both.
- A server burst leaves its ruins in the world copy: `again` puts the kept copy back.
- A real map with a 100 kt burst takes heap + 5 GB: the dev client's ceiling is heap + 6 GB.

## Time and frames
- `/tick freeze` holds the nuclear show's age, particles, clouds, smoke, shake and shimmer. On a CPU client one more frame may still
  change (the frame-budgeted smoke preparation finishes late).
- `/tick rate` only slows the client down (`max(50 ms, mspt)`); a faster server runs ruins ahead of the visual front.
- A frame is taken at the first render whose age (tick + partial tick) reaches its second, never at a tick boundary: whole ticks make a clip
  lurch. Check the ages in `capture.json` before judging motion.
- On the CPU the sandbox slows the world for the last 2 s before a due frame (`Sandbox.paceFrame`); a slowed take's sound is not real time, so
  `shot` records sound in a second take.
- World generation can lag client ticks, and llvmpipe builds chunk sections slowly: scripted frames anchor to events and wait three rendered
  frames (`settle`).

## Comparing takes
- A plain `nuke` detonates at the take's game time and world wind is a function of it (`Wind.at`): main and branch
  takes in different orders drift the cloud by pixels. Equality claims need the law shown equal by a test.
- With `incoming.scenario` the nuclear seed derives from the ID (`NuclearWarhead`).
- In single player the server and its JIT share the client's CPU: a hitch seen there is checked against a dedicated server (`runServer`).
- llvmpipe and GPU pictures match (blast frames mean |Δ| 4–7 of 255, as between two GPU runs), but llvmpipe `nuke …
  near` frames lag the GPU's front by 80–90 m and llvmpipe sound takes of `real missile` are 5–11 dB louder at 2–6 s:
  prefer the GPU when they differ. fps and GPU times on llvmpipe are not frame costs (`tools/dev_client.sh probe` on
  the laptop's card).
- A sky-only mask frame (same camera and time, `blast drone`) differs from the nuke frame beyond render distance and
  where vanilla clouds drift (client ticks): the sandbox `options.txt` keeps
  `renderClouds:"false"` (`client_options`).
- Unseeded, the same strike order lands blocks apart (a bunker-buster 5 m off collapsed 746 against 1302 blocks):
  replay a player's strike with `/incomingtest seed` and `gametime`; collapse still varies with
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
  (`gametest.md`, optional mods); `tools/sandbox.sh check` catches it.
- Server ruins and client matter accumulate with each nuclear take: the default heap runs out on the second one
  (`INCOMING_SOFT_HEAP=4g`, restart between nuclear takes). A cold Mesa cache (`~/.cache/incoming-mesa-shaders`,
  shared by every tree) compiles the nuclear volume shaders for 140 s (laptop) or 74 s (netcup) before `ready`.
- A stray client that is not yours is reported to the lead, never killed (`tools/stray_clients.sh` only reports).
