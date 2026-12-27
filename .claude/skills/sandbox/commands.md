# Sandbox: options, commands, how it works

An MDG dev client with `devtest` (like JEI's `clientGameTest`) in a flat world; custom parts are only frame-to-file at
a specified tick and chatless commands (NeoForge has no screenshot client tests, NeoForge #3624). It gives frames/WAV
at exact effect seconds and before/after against the PR's base; a look on a real map is the dev client's (skill `client-runs`).
Pitfalls: `.claude/rules/client-scenario.md`.

## Start, stop, check
- `tools/sandbox.sh start [shaders] [dh] [gpu]`: vanilla (shared GPU slot or CPU, skill `client-runs`, "Vanilla rendering") unless
  `shaders`, `dh` or `gpu`. Incoming alone, or the mods of `--mods` and `--jars` (sable-companion alongside: not embedded in dev); `shaders` adds
  Sodium/Iris/the host shaderpack from the instance, `dh` Distant Horizons; `sodium` Sodium without a pack. Flat world
  (`Sandbox`: bedrock, stone, dirt, grass, grass top y 64; noon, no weather/mobs; the same world every launch),
  headless in nested KWin, as a laptop job (unit `incoming-job-sandbox-<tree_id>`). Own `run/sandbox`: installs no mods
  into the pack.
- It lives until `stop` or `INCOMING_SANDBOX_IDLE` seconds (1800; 0 never) without a command (`fx`/`swap` mark
  `fx/active`); in GPU mode also until Artem's game starts (`fx/stopped` says which). Other jobs cannot stop it; a
  session restarts its own sandbox without waiting.
- GPU mode takes the session's GPU lease before building (`--wait` joins the queue; refusals and queue: `rigs.md`).
  Finish visuals with `stop`, then `tools/gpu_lease.sh release`; otherwise the lease expires after 10 idle minutes. A
  failed startup releases a newly acquired lease.
- Matter engine: `INCOMING_MATTER=exact`, the default where there is no GPU (every step is taken before the frame, and GL state left changed after the
  pass is an ERROR line); `INCOMING_MATTER_BRICKS=<n>` instead of the setting's, `INCOMING_MATTER_CLEAN=<s>` of clean air before
  its memory goes. A frozen moment (`server tick freeze`, then `cam`, `time`, `pane`, `snap`) gives many frames of one cloud:
  on llvmpipe a step costs 1.5-6 s, a standing frame .2 s.
- `INCOMING_CPU_ONLY=1` also takes `shaders` and `dh` on the CPU (a look at the picture, never at its cost; 0.5-2 s a frame);
  `INCOMING_SANDBOX_START=<s>` is the limit of a start (300). A cloud container has no instance: `MC_DIR=<dir>` with `mods`,
  `shaderpacks` and `config/iris.properties` (`shaderPack=…`).
  Photon 1.4 does not link on llvmpipe (32 KB of shared memory), and Iris then goes on without a pack, said only in the log: in a copy of the pack halve the samples of
  `program/d4a_generate_sky_sh.csh` (256 to 128 in three places, and drop its first `PARALLEL_REDUCTION_ITER`).
- `tools/sandbox.sh check` (CI "Песочница"): the same vanilla client on a CPU display in its own shell, waits for the
  world (`INCOMING_SANDBOX_CHECK_LIMIT`, 900 s), takes one `blast drone` frame and stops; refused while this tree's
  sandbox runs. Laptop warm: build 5 s, world 69 s, done in 84 s (CI: 68, 105, 196 s). That it catches a holder calling
  Sable: `tools/probes/sandbox-check-catches-holder.sh` (by hand, two starts). Without a client: `tools/test_sandbox.sh`.
- `tools/sandbox.sh jbr` installs JetBrains Runtime to the main tree's `mod/run/jbr`; `start` selects it and adds
  `-XX:+AllowEnhancedClassRedefinition` only when the selected JVM supports it.
- Timings (laptop): start 19–24 s (build 5–8 s, JVM to world 13–15 s), with Iris/shaderpack 39 s; a method-body or
  shader edit to the frame at effect second 3 takes 10 s, with Iris too. 4-CPU cloud container: start 116 s cold, 40 s
  warm, a `real bunker town 1` shot with two frames and sound 134 s.

## Commands
`tools/sandbox.sh fx '<command>'` (a file in `run/sandbox/fx/inbox`, result `*.done`) or `/fx …` in chat; the lists with
every form: `Words` (the sandbox's own, in any run), `SandboxCommand` (Incoming's: `blast`, `real`, `raid`, `nuke`, `airburst`, `sam`, `launch`, `flight`, `inbound`, `approach`,
`spent`, `surface`, `icbm`, `arrival`, `ui`, `collapse`, `rejoin`, `diag`, `feed`), `LabPart` (`lab`).
- `do <server command>`: any mod's effect, run at the point; time from the command, wind of `air`. New ground each time; while a `scenery` or `house` stands it plays there, and what it breaks
  stays broken until the scenery is set again. A command that fails is the effect's error.
- `blast <weapon> [seed] [height]`: a client-only explosion packet through the same entry as the server's
  (`ClientHooks.blast`): game look and sound without server crater/fire/debris, ground intact, repeatable. Height above
  grass gives an airborne point; `house <height> [half-width]` a roof impact with solid stone brick beneath; `house 0`
  removes it. Charge comes from the weapon spec (`BlastSource`); a B-2 bomb cannot detonate without the server.
- `lab <scene> [cam]`: a scene of the libraries' lab (`LabScene.ALL`: `together`, `together-brick`, `blast-house`, `fire`, …) at a
  new place, from the scene's own eye (`cam`: the sandbox camera): the libraries' look loop with hot swap, sound and the card.
- `raid [count] [radius] [seconds-between] [weapon] [water]`: that many packets (default 16 Shaheds over 45 s within
  120 m), a frame inside many strikes' smoke; `water` uses the pond like `blast` (Grad water salvo, scene `grad-day`:
  `raid 12 15 1 rocket water`, `--cam '30 14 0 6'`). `SANDBOX shot` logs fps, layer GPU time
  (`FxLayer.describeTiming`), smoke fill (`FarRenderer.describeSmoke`).
- `real <weapon> [deck|concrete <m> | paved | sealed | on <block>]`: a real warhead explosion (`Warheads.detonate`) on untouched
  ground each time (320-block +X steps; other effects return to the original point). `deck`: bridge centre, a stone
  deck this many metres above a water channel along X, slab breach; `concrete` the same in concrete; `paved` a metre of
  black concrete on the ground; `street` the blocks of `town` with lamp posts; `substation` a working one 2 m
  away, whose oil then burns; `sealed` a closed 9×9×4 m room (2 m concrete walls, 8 m stone roof) built 20 ticks
  before the charge (camera inside: `--cam '3 1.6 0 0'`); `on` that
  block ±48 m round the point, 6 deep.
- `town [n]` / `field [n]`: a town block or grass with white/black concrete marker pairs along the street, faces
  4.5–59.5 m from the camera `cam 15 1.6 0 1.6`, n ≤ 12 rounds at once at the side-street crossings, none in the marker
  street: the eye inside a B-2 ×12 salvo's dust; the shot log's `veil set` lists the veil Gaussians, from which the
  law's transmittance to each marker follows.
- `nuke <kt> [air|ground]`: `/incoming nuke now` at the scene's point (stand back with `--cam`); `… also <dx> <dz> <delay s>` (up to 15 groups) adds
  detonations of that yield (dx, dz) m from the first, delay s after it on the client's world-tick clock (crossing
  waves, a nuke into old haze). `nuke <kt> … near [m] [dry]`: below. `nuke <kt> camera open|sealed|window|torch`:
  below.
- `airburst`: SAM burst 30 m above the point. `sam`: a loaded SAM at the point and a Shahed from 1400 blocks north
  through it (like probe `sam-side`), time from the interceptor's rail exit (trail, rail-exit cloud, motor; `track on`
  follows it); starts at gameTime 6000 (same air for branch comparisons, time of day unchanged); `clear` removes it.
- `launch` / `flight <weapon> [from]`: a real launch (`/incoming salvo … from`; a final `own` launches on the player's
  behalf: own projectiles, screen list and markers), time from first projectile motion or nearest approach to the point
  (Shahed flyby from 400 blocks ~45 s: launcher/catapult). `flight` crosses the point on a straight route: launch
  `from` blocks south (default 600, 50–5000), target the same distance north; Shahed/missile/Lancet use the point as a
  `via` waypoint (`SandboxCommand.order`), others loop behind the shooter, pass 200–350 blocks off and the sandbox
  times out ("effect did not start"); Grad/B-2 ignore waypoints and fly straight.
- `inbound <weapon> [from]`: a real strike launched `from` blocks south (default 600) onto the point, time from first
  motion: approach and impact in one WAV.
- `vanilla tnt|creeper`: the vanilla sound at the point as the game plays it (TNT: `BLOCKS` 4.0, pitch 0.7), the
  loudness reference. A sound take ends with `SANDBOX sound`: the take's last blast at the ear (`BlastSounds.describe`).
- `spent <weapon> [height]`: a spent booster above the point (default 20 m), time from motor burnout (hot nozzle;
  launch rarely shows it, the booster tumbles in its own trail). `fire [side]`: a square netherrack fire (`clear`
  restores grass). `/fx surface <depth> [black|gray]`: saved partial damage on a fresh covering patch, no explosion
  (fracture/chip size by depth, 0 < depth ≤ 1).
- `scenery grass|dirt|sand|paved|forest`: identical dust-source geometry, a 97×97 platform of one ground, or a forest
  of identical oaks (permeable canopies, trunks, central clearing). `scenery house open|door|glass|broken`: a stone
  brick house 10 blocks east, downwind in the `standard` air; `scenery street`: two rows of houses along X. Remove `house 0` before switching, then `wait 80`
  for client block delivery.
- `later <s>|now <x0> <y0> <z0> <x1> <y1> <z1> <block>`: the server fills a box at that effect second, or at once: a wall
  that opens, a pit dug under standing dust. Coordinates from the point, y 0 the first block above ground, within ±64,
  at most 4096 blocks; `later off` disarms and restores what it replaced.
- `film <name> <fps> <from s> <to s>`: the next effect as `fx/out/<name>/clip.mp4`, each frame at its exact second (`FrameClock`): client and server go frame by
  frame, sky clouds start the same. `walk <m/s> [from s] [until s]`: the camera goes straight ahead. Start with `--exact`, or a compositor shrinks the window.
- `rejoin seek|join <s>`: the effect as a replay seek or a player joining at that second sees it.
- The hard smoke scenes in one run, each frame at the same second for every branch: `tools/matter_scenes/` (README).
- `arrival [count] [flash]`: a client-only 30-second terminal sequence (1–128 heads), warning and authoritative
  approach packets, no siren or boost sound; `flash` adds the unchanged 15 kt airburst for the first head.
  `--cam '2000 2 0 800'` frames the ground observer; capture 28–33 s (the burst at about 30), day/night, with WAV.
- Camera and view: `cam <distance> [height] [azimuth] [gaze]` relative to the point (azimuth like player yaw: 0 south,
  90 west); `track on` follows a `launch`/`flight` projectile; `zoom <k>` (FOV / k last, like Ok Zoomer; 1 none);
  `time day|night`; `stance stand|fly` (standing creative player without flight, or spectator, the default; check
  body/neck lean with `cam … 1.62 …`, then `wait 10` to land; in flight only impact tremor shows); `weather
  clear|rain` (then `wait 40` for client rain/humidity); `overlay on` (model values over the frame: effect time,
  distance, last and distant explosions, ear sound with pressure/echo/hearing, fires, `describe` lines of the same
  classes as `SCENARIO`; with `near`, front relative to point/eye, pressure at the point, debris/dust streaks
  `NukeDust.describe`); `clear` removes everything (each part its own: Incoming's `IncomingClient.resetSession`, like a world exit).
- `air standard|light|<tick> [real]`: the game time `blast`, `raid`, `fire` and `sam` take their wind at (`Wind.at`;
  standard 6.6 m/s at 10 m, light 2.9 m/s, tick 20842100 is calm); it stays set until changed. `real`: server strikes and launches
  take it too, and `real` strikes a fixed seed (same crater and fragments every run).
- `server <command>`: a server command as the console gives it (`tick freeze`, `tick rate 5`, `execute in
  minecraft:the_nether run tp @a 0 100 0`); `size <W>x<H>`: the window; `pause on|off`: the single-player pause (commands
  and `wait` go on in it); `snap <name>`: the frame as it stands now, whatever runs, into `fx/out/snap/<name>.png`; `snap <name> <distance> [height] [azimuth] [gaze]` the same moment by another camera into a target of its own, as screens, cameras and mirrors of other mods draw it;
  `feed on|off` (start with `INCOMING_VISTA=1`): a television before `cam 45 2 0 9` with the picture of a camera 35 m east.
- `diag <key>=<value>`: one diagnostic, as the scenario's `diag:` step (`DiagSteps`: `log=N`, `ground=`, `f3=0|1`, `key=…`).

## Nuclear effects near the camera: `nuke <kt> [air|ground] near [m] [dry]`
The `debris` scene without a new client (`dry`: savanna site): at a fresh location a stone-brick house with glass panes
and a plank roof, a glass-windowed plank house (dry fuel behind north windows, hay bales outside: `IncomingPart.furnish`),
three oaks (`ClientScenario.debrisEvents` layout); the burst `m` north (default 2000). Effect time (`--at`) is front
arrival at the houses by the client detonation clock; frames from −10 s are allowed. Camera `--cam '60 15 0 5'`. The
wave is the scenarios' (sound-speed scale 1.0 via `TestScale`): a 15 kt front reaches houses 2 km away in ~4 game
seconds, the whole scene ~6 (the epicentre ground loads at once, so the detonation comes on the command's tick, not
deferred). Same blocks break in the same wind each run: threshold scatter (`BlockResponse.jitterAt`)
cancels the location shift (x k·2¹⁶, z k·2¹⁰ in `Long.hashCode(BlockPos.asLong())`), detonation ID 9000, detonation game
time 6000 (`Wind.at`; the world clock is rewound, so earlier block ticks wait longer: `clear` removes them). Trail noise
and debris sampling still differ, as between scenario runs. Unlike the full scenario: regular block canopies, flat
grass ground.

## Flash fixture: `nuke <kt> camera open|sealed|window|torch`
An isolated client flash fixture with a detonation-relative clock and visible HUD. 1000 kt: 4550 m, HOB 2400 m; other
yields 1400 m, HOB 240·∛Y; wave scale 0.35. The sealed/torch chamber is below ground, the window room at ground. It
waits for loaded blocks and propagated skylight before the client-only detonation and logs raw sky/block light; no
server damage. Use identical fixture code on main and branch; `--time 16000 --at 1,3,10,20,33` reproduces the megaton
case.

## `shot`
`tools/sandbox.sh shot <name> '<effect>' --at 0.1,0.5,1,3|none --wav 4 [--cam …] [--time night] [--overlay]`: build and
replacement (`swap`), `clear`, effect. A frame is the first render whose age (tick + partial tick, `capture.json` `age`)
reaches its second; the WAV is cut from `audio.wav` (48 kHz) from effect start (`audio.from`; `nuke … near` with
pre-front frames starts from the first frame). Every take states its second 0 in `capture.json` `clock` and each
`SANDBOX shot` line ("t = 0 at effect start", or for `nuke … near` "front at the houses (burst N s earlier)"). The
effect clock uses world ticks, paused during resource reloads and menus. A frame's PNG is written on the render thread
before the take moves on, so files are whole when `shot`/`fx` returns.
- Each shot sets its own time (`--time`, default `day`; the daylight cycle is off, so a previous night would persist);
  `time` ends once the client receives it (2 s, else `error`): the server sends time only every 20 ticks, so an effect
  right after the command would spend its first second in the old light.
- `--at none`: sound only (WAV and `capture.json`). A shot name is one directory name (letters, digits, `_ . -`) and its
  output directory: any take under it replaces it.
- `shots` takes a time of day per frame (`<seconds>@<day time>`, e.g. `130@12500,130.5@12550`): a dusk strip in one
  take.
- A take without frames (`shots <name> none… <s>`, and a slowed shot's separate sound take) runs in a 160×90 window at
  20 fps (`Sandbox.quiet`: `glfwRestoreWindow` first, since the nested compositor keeps a maximized window's size; a
  frame take's `ok armed` and the sound take's result wait until the frame is its size again; a failed command after
  `shots` drops the armed take and restores it). Sound does not depend on it: OpenAL mixes in its own thread and a voice
  later than 30 ms seeks to its offset (`OwnSources`). A 40 s `real missile` take: llvmpipe CPU 222–249 s → 47 s, the
  same 45 s wall, per-second levels within 1 dB, bands within 0.13 dB, onset within 12 ms; on the GPU 73 → 20 s.
- A slowed take's sound is not real time: `shot` records sound in a second take of the same effect at 20 ticks/s from
  the first frame's second (`shots .wav-<name>-XXXXXX none@<s> <wav>`), cuts the WAV and writes its timing into
  `capture.json` (`audio.take`); the deadline grows by 20 s per game second.

## Hot replacement
Agent `ua.zentix.hotswap.HotswapAgent` (source set `src/sandboxAgent`, not in the jar) watches
`build/classes/java/*` of the mods it runs, of the libraries and of the sandbox itself and replaces loaded classes once Gradle finishes writing (`fx/hotswap` number and
result). `swap` also reloads resources like F3+T (`fx reload`): shaders, textures, sounds, language; the sound engine
restarts (`OwnSources` forgotten, `audio.wav` restarted). `reload` ends when the loading screen is gone and the pause
has ended. Without restart: method bodies, their numbers and javac-inlined constants, new classes. `restart` (~20 s)
for a new field/method/lambda, a changed signature (`fx/hotswap` "fail", code 3), static initializers, registrations
(particles, sounds, packets, commands), mixins, AT, settings. JetBrains Runtime allows new fields/methods/lambdas, but
new static fields stay zero/null and initializers do not run: `restart` there too.
