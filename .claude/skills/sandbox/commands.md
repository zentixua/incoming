# Sandbox: words and how takes work

Start, stop and options: the header of `tools/sandbox.sh`. Pitfalls: `.claude/rules/client-scenario.md`.

- It lives until `stop` or `INCOMING_SANDBOX_IDLE` seconds (1800) without a command; on the card also until Artem's game starts.
- Without a card the matter engine runs `INCOMING_MATTER=exact`: every step is taken before the frame. A frozen moment (`server tick
  freeze`, then `cam`, `time`, `pane`, `snap`) gives many frames of one cloud: a step costs seconds on the CPU, a standing frame 0.2 s.
- Without a card `shaders` and `dh` are drawn by the CPU, for the picture only. Photon does not link there as it is (32 KB of shared
  memory) and Iris then goes on without a pack, said only in the log: give a copy with halved samples in
  `program/d4a_generate_sky_sh.csh` through `INCOMING_SHADERPACK`.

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
- `burst <inside|wall|post> <kg> <today|law|ahead> [brick] [changed] [first] [cold] [twice] [heard] [cam]`: the trial of the new law of bursts on a house of 854 blocks, always from the same eye; time from the lit
  fuse, which burns 4 s. `law`: the law is asked when the fuse is out, `ahead`: when it is lit; `changed`: somebody takes a block out at 2 s; `first`: with the longer wait of the first burst of a weight; `cold`, right after the start: the wait of the very first one; `twice`: when all lies still another charge is lit in the same place; `heard`: a take of the sound alone. All three in one go: `tools/burst_films.sh`.
- `lab <scene> [cam]`: a scene of the libraries' lab (`LabScene.ALL`: `together`, `together-brick`, `blast-house`, `fire`, …) at a
  new place, from the scene's own eye (`cam`: the sandbox camera): the libraries' look loop with hot swap, sound and the card.
  For air that runs away: `charge-<rock|cave|hall|tower>-<2|10|96>` (tonnes in a nook, in a cave with a hole, in one whose walls stay, beside 20 storeys) and `tower-fire` (20 storeys of wood alight): header of `ChargeScene`.
- `six drone|grad|hall`: a Shahed-136 into flats, twelve Grad rockets on a street, 8 kg in a hall (`SixPart`), for `tools/six_scenes.sh`.
- `sent`: what the server has told the player since the effect began, by packet, in bytes of a real line; also in every take's `capture.json`.
- `raid [count] [radius] [seconds-between] [weapon] [water]`: that many packets (default 16 Shaheds over 45 s within
  120 m), a frame inside many strikes' smoke; `water` uses the pond like `blast` (Grad water salvo, scene `grad-day`:
  `raid 12 15 1 rocket water`, `--cam '30 14 0 6'`). The log line `SANDBOX shot` gives fps, layer GPU time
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
  street: the eye inside a B-2 ×12 salvo's dust.
- `nuke <kt> [air|ground]`: `/incoming nuke now` at the scene's point (stand back with `--cam`); `… also <dx> <dz> <delay s>` (up to 15 groups) adds
  detonations of that yield (dx, dz) m from the first, delay s after it on the client's world-tick clock (crossing
  waves, a nuke into old haze). The land is drawn for 12 chunks only: from farther off and over some 3 m up, sky shows under the foot of the dust wave until
  the front comes onto drawn land, which is no fault of the dust. Judge the foot with `renderDistance:24` in `run/sandbox/options.txt` and the eye within 1000 m, or in the lab (`mushroom … dist= stand=`, land without an end). `nuke <kt> … near [m] [dry|gallery|yard]`: below. `nuke <kt> camera open|sealed|window|torch`:
  below.
- `moment life|cinema|soft`: the scene of a nuclear flash under this preset, its weights of every frame as `fx/out/moment.csv` until `moment off`: the wave foretold
  beside the wave met, each weight a take can be checked against, how far the own arm is up and how loud the ring and the blow sound; beside it `moment-sounds.txt`, every sound that holds a channel in that frame, and `moment-jolt.csv`, the camera's
  angles with the length of the running `audio.wav`.
  `moment law <kt> <s to the wave>`: the clock's own table, `moment-law.csv`. `moment page|settings|all` opens the settings; `moment world`: the wave at the
  default world's speed, not the real one; `moment take <n>`: one recording of the arm for every flash; `moment music` starts the game's own music.
- `airburst`: SAM burst 30 m above the point. `sam`: a loaded SAM at the point and a Shahed from 1400 blocks north
  through it (time from the interceptor's rail exit (trail, rail-exit cloud, motor; `track on`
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
- `sight <spread> [lead s] [warm] [wide] [far]`: the binoculars go up over a new wood, are led across it for so many seconds (4) and rest; `warm`: up two seconds before; `wide`: little zoom, the edge of a wide zone in the frame. With `film` a picture;
  without it the log gets the price, lines `SIGHT` (frame, render thread, card; reading and laying the ground). `sight 0`: the same way with no zone. `far` (sandbox started with `voxy` or `dh`; `sight 60 4 far`): a hill under a wood 800 blocks off that
  only that mod has; the line `SIGHT far` then tells the place the sight took, the true one under the crosshair, blocks between them, whether the zone was drawn and when it came up. With `dh` first `hills 0`, and `pauseIfMovingQuickly` as below: the place is right then, but with its generator off Distant Horizons answers no read, so the zone lies on the crowns.
- `scenery grass|dirt|sand|paved|forest`: identical dust-source geometry, a 97×97 platform of one ground, or a forest
  of identical oaks (permeable canopies, trunks, central clearing). `scenery house open|door|glass|broken`: a stone
  brick house 10 blocks east, downwind in the `standard` air; `scenery street`: two rows of houses along X. Remove `house 0` before switching, then `wait 80`
  for client block delivery.
- `hills 0`, `wait 40`, `hills <chunks>` (start with `dh`): hills on both sides of the point and behind it in Distant Horizons alone, in about a minute, for a far cloud beside land as far as it is. The eye in the
  south, `cam <m> <m> 0`. In `run/sandbox/config/DistantHorizons.toml` set `pauseIfMovingQuickly = false`, or a camera that was put elsewhere stops them.
- `later <s>|now <x0> <y0> <z0> <x1> <y1> <z1> <block>`: the server fills a box at that effect second, or at once: a wall
  that opens, a pit dug under standing dust. Coordinates from the point, y 0 the first block above ground, within ±64,
  at most 4096 blocks; `later off` disarms and restores what it replaced.
- `film <name> <fps> <from s> <to s>`: the next effect as `fx/out/<name>/clip.mp4`, each frame at its exact second (`FrameClock`): client and server go frame by
  frame, sky clouds start the same. `walk <m/s> [from s] [until s] [aside]`: the camera goes straight ahead, or to its right; `bob walk` with it: the view sways as a player's does,
  `bob <phase>`: held at a phase of the step (with `server tick freeze`: what of ours shifts with it), `bob off`. Start with `--exact`, or a compositor shrinks the window.
- `rejoin seek|join <s>`: the effect as a replay seek or a player joining at that second sees it.
- The hard smoke scenes in one run, each frame at the same second for every branch: `tools/matter_scenes/` (README).
- `arrival [count] [flash]`: a client-only 30-second terminal sequence (1–128 heads), warning and authoritative
  approach packets, no siren or boost sound; `flash` adds the unchanged 15 kt airburst for the first head.
  `--cam '2000 2 0 800'` frames the ground observer; capture 28–33 s (the burst at about 30), day/night, with WAV.
- `nuke … near [m] open|ridge|wall|room|mine`: before an eye at `cam 2 1.62 0 0` nothing, a ridge that hides a ball on the ground until it has grown, a house's wall, a closed room,
  the same 20 blocks down (`cam 2 -18.4 0 0`); its seconds are from the flash (`act`, `turn`).
- Camera and view: `cam <distance> [height] [azimuth] [gaze]` relative to the point (azimuth like player yaw: 0 south,
  90 west); `track on` follows a `launch`/`flight` projectile with the look, `track beside <x> <y> <z>` flies along that far off it; `zoom <k>` (FOV / k last, like Ok Zoomer; 1 none);
  `time day|night`; `stance stand|fly` (standing creative player without flight, or spectator, the default; check
  body/neck lean with `cam … 1.62 …`, then `wait 10` to land; in flight only impact tremor shows); `weather
  clear|rain` (then `wait 40` for client rain/humidity); `overlay on` (model values over the frame: effect time,
  distance, last and distant explosions, ear sound with pressure/echo/hearing, fires, `describe` lines of the same
  classes as the log; with `near`, front relative to point/eye, pressure at the point, debris/dust streaks
  `NukeDust.describe`); `clear` removes everything (each part its own: Incoming's `IncomingClient.resetSession`, like a world exit).
- `folk <ahead> <right> [turn] [main] [off] [slim,cape,iron,wings,sneak,boat]`: another player before the camera, of this client alone, facing the point (`folk off`); `act <second>
  attack|use|slot|screen|close|swing`: the player's own hands (`swing`: the others') at that second (`act off`); `view first|back|front`.
- `air standard|light|<tick> [real]`: the game time `blast`, `raid`, `fire` and `sam` take their wind at (`Wind.at`;
  standard 6.6 m/s at 10 m, light 2.9 m/s, tick 20842100 is calm); it stays set until changed. `real`: server strikes and launches
  take it too, and `real` strikes a fixed seed (same crater and fragments every run).
- `server <command>`: a server command as the console gives it (`tick freeze`, `tick rate 5`, `execute in
  minecraft:the_nether run tp @a 0 100 0`); `size <W>x<H>`: the window; `target again|stencil`: the frame's depth made anew at the same size and name, with stencil as another mod's masks turn it on (`again` right before `stencil`, or the name may change); `pause on|off`: the single-player pause (commands
  and `wait` go on in it); `hide on|off`: as a hidden window, the client ticks and draws nothing; `snap <name>`: the frame as it stands now, whatever runs, into `fx/out/snap/<name>.png`; `snap <name> <distance> [height] [azimuth] [gaze]` the same moment by another camera into a target of its own, as screens, cameras and mirrors of other mods draw it;
  `feed on|off` (start with `--beside vista,moonlight`): a television before `cam 45 2 0 9` with the picture of a camera 35 m east.
- `diag <key>=<value>`: one diagnostic, (`DiagSteps`: `log=N`, `rings=0|1`, `ground=`, `f3=0|1`, `packair=0|1`, `flown=1|0`, `line=<ticks>` (the server's packets come up to so many ticks late, unevenly; 0: off), `key=…`).

## Nuclear effects near the camera: `nuke <kt> [air|ground] near [m] [dry]`
At a fresh location a stone-brick house with glass panes
and a plank roof, a glass-windowed plank house (dry fuel behind north windows, hay bales outside: `IncomingPart.furnish`),
three oaks  (`dry`: a savanna site; `gallery`: instead of them a lit gallery 20 blocks down, its eye `--cam "8 -18.38 0 -18"` after `stance stand`; `yard`: two village houses, beds of gravel, earth and sand, a pond: `--cam "13 1.62 0 3"`); the burst `m` north (default 2000). Effect time (`--at`) is front
arrival at the houses by the client detonation clock; frames from −10 s are allowed. Camera `--cam '60 15 0 5'`. The
wave goes at the speed of sound (`TestScale`): a 15 kt front reaches houses 2 km away in ~4 game
seconds, the whole scene ~6 (the epicentre ground loads at once, so the detonation comes on the command's tick, not
deferred). Same blocks break in the same wind each run: what is rolled by a block's place
cancels the location shift (x k·2¹⁶, z k·2¹⁰ in `Long.hashCode(BlockPos.asLong())`), detonation ID 9000, detonation game
time 6000 (`Wind.at`; the world clock is rewound, so earlier block ticks wait longer: `clear` removes them). Trail noise
and debris sampling still differ.

## Houses falling before the nuclear wave (`StreetPart`)
- `street <chunks> [rows] [wide] [floors of towers]`, `clear` (takes the dust away), `streetlaunch`, `fallsplay <s> [pace]` (pace 0 holds the moment).
- `falls info|voxy|all|keep|far|blue|glass|late|sheer <n>|shake`: `far`: near houses as in the place of Voxy's, from the next strike on; `blue`: the next street has
  stained windows; `glass`: four kinds, house by house; `shake`: holes in the stores packed; `-Dzentix.sweep.faces=<n>`: a smaller card.
- `falls city [share with a house] [blocks from the burst]`: a city of 8 600 chunks falls before the camera again and again, no strike needed, its share of the card
  and its worst frame in the log; with `voxy`, or fog hides it; `fallsplay <s> 0`, `falls city off`.
- Voxy runs in the cloud too, on the processor: `MESA_GL_VERSION_OVERRIDE=4.6FC MESA_GLSL_VERSION_OVERRIDE=460 tools/sandbox.sh start voxy`. Its picture beside the pieces
  in its place, same camera: `falls keep`, `street 70`, `snap a`, `streetlaunch 100 900 50`, after the burst `falls change`, `clear`, `time day`, `fallsplay 0 0`, `snap b`.

## Mobs under a flash: `fright <village|one|kinds|poses> <kt> [m] [site]`
A real burst `m` north (default 2500) of a plains village with villagers in its streets, one villager before a house, one of each kind, or four
that stand still (front, side, back) for the pose. The second 0 is the flash. A new site number each time: the ruins stay. Without one a village stands
at 6, where a street runs to the ball; the whole take from it, 6 s past the wave: `cam 4.24 1.7 45 2.0 -42`, `film street 24 -3 19`, `fright village 15 3000`.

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
  20 fps (`Sandbox.quiet`): a tenth of the CPU, the same sound.
- A slowed take's sound is not real time: `shot` records sound in a second take of the same effect at 20 ticks/s from
  the first frame's second (`shots .wav-<name>-XXXXXX none@<s> <wav>`), cuts the WAV and writes its timing into
  `capture.json` (`audio.take`); the deadline grows by 20 s per game second.

