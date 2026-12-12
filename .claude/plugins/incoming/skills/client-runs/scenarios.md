# Client scenarios (`tools/client_scenario.sh <scenario>`)

Scenarios and what each captures are also listed in the script header; classes in `src/devtest/…/scenario`. Pitfalls:
`.claude/rules/client-scenario.md`.

## Log lines
Scenarios log `SCENARIO …` lines: sounds, fps, flash; `far` (distant visuals and the last distant roll; only once
distant blasts exist); `nuke-sound` (nuclear echo, rays, reflection delay/level, tracks, start anchor `by sound|tick`;
burning city, own OpenAL sources with obstruction, per-tick `FireWatch` cost); `nuke-layer` every half second while a
detonation is live (layer GPU by pass, smoke fill, near dust). Every shot with a detonation also logs `SCENARIO shot …
nuke:` (`NukePall.describe`) and `… wall:` (devtest `WallProbe`: model time, dust edge − shock radius, wedge/top, fire
zone and flame, frame sky/exposure, camera biome, and the head colour `NukePall.dustLight` gives on the camera line with
its soot share, sand share and fire term).

## `commands`
`incoming.commands` (env `INCOMING_COMMANDS`), semicolon-separated steps (`ScenarioCommands`/`CommandPlan`; logs
`SCENARIO hearing`, `Deafness.describe` every 20 ticks: shift, filter, ringing level). Steps: commands; `wait:N`;
`shot:<name>`; `hud:off|on`;
- `wait:nuke` (the detonation packet); `wait:front` (later steps wait until the newest detonation's in-game front has
  passed the ground under the camera; after `incoming nuke now` use it alone: `wait:nuke` after the command's own gap
  waits for a second detonation); `wait:blast` (the next server explosion; on a joined server the next blast packet;
  at most 3600 ticks);
- `maxyield:<kt>` (server yield ceiling); `wave:<x>` (CUSTOM preset, `nuclear.wave_speed`); `pall:<OFF|LOW|MEDIUM|HIGH>`
  (client dust quality); `storm:on|off`;
- `burnable` (to the most flammable land within 4 km, 200 blocks up); `skip:<s>` (time skip to that many seconds after
  the last detonation, as `firestorm`); `site:<biomes>` (a fresh ground zero whose 2 km ring and 16 km southern camera
  line are mostly these biome ids/`#tags`, from the generator without loading, ≥ 40 km from earlier sites; teleports 150
  above it facing north);
- `frames:<name>:<count>:<yaw>:<blocks>` (consecutive frames while turning/moving, each with its `SCENARIO frame` pall
  line: trails and shimmer); `pair:<name>` (a frame, then `pall_<name>_off` 3 ticks later with the pall off);
- `pause:on|off` (single-player pause without its menu, vanilla's "Game Paused" title in the frame; client ticks still
  count; `SCENARIO pause` logs whether vanilla paused); `sleep` (the player lies down through vanilla's check in a bed
  placed at its feet, which stays: night and a non-spectator player; the day must run for vanilla to skip the night;
  `SCENARIO sleep finished`); `leave` ("Save and Quit"; the run ends once Flashback has written its replay, `SCENARIO
  left: replay …`; a filming take sets `automaticallyStart` and `quicksave` in the copy's Flashback config);
- `render:off|on` (a hidden window: client ticks run, `Minecraft.noRender` skips the renderer); `stall:N` (the client
  thread blocks N ticks, as a window whose buffer swaps are held; vanilla then catches up at most 10 ticks a frame); the
  12 frames after either log `SCENARIO after gap frame` (render time, volume rebuilds and their time, the matter rows'
  sources);
- `spark …` profiles the server, `sparkc …` the client.
- Aimed hits for before/after frames: devtest `/incomingtest hit <weapon> <from> <to>` (a guided flight picks its own
  approach and may miss a small house). A player's strike replayed from the server log: the same order form (a map spot
  is `at x z`, a ground column; `at x y z` a point at that height), `/incomingtest gametime <ticks>` for the same wind,
  and `/incomingtest seed <seed> <ticks> <order>` for the launch's random draws (guidance miss): from the world's random,
  in the order's command for a launch that goes at once (two Gaussians), in the salvo's tick after its yaw for one
  waiting for its unready site (reseeded for `<ticks>`).
- The player's server case: `--prop incoming.server=host:port` without `--world` joins that server (its resource pack
  accepted; a failed or dropped join ends the run). The server runs offline mode with the scenario user (`Dev`) as
  operator, and its own config holds what `maxyield:` and `wave:` set in a world (there they only log); `burnable`,
  `site:` and `skip:` need the world's own server and are skipped.

## Environment
`INCOMING_SIZE=640x360` (window; like the host laptop: 640×360 window, 1280×720 output), `INCOMING_EXPORT=2560x1440`
(game frame larger than the window, like Flashback video export: the window reports the output size via reflection on
`Window.framebufferWidth/Height`, `Minecraft.resizeDisplay` applies it; checks every frame-size consumer: pall,
`SceneDepth`, layer `ScreenSize`), `INCOMING_CITY=N@tick` (`FireCity`: a detailed city for client-fire measurements, the
surface section plus N − 1 below per client chunk, global palette, client-only), `INCOMING_PALL` (quality),
`INCOMING_SHADERS=1 INCOMING_DH=1` (Iris without a shaderpack plus DH, like the host laptop: `-PmcModsDir` with the
`fetch_runtime_mods.py` mods plus Sodium/Iris/DH jars of the pack's versions, sha512 from open-skies-friends
`pack/mods/*.pw.toml`; do not write `iris.properties`). Cloud shaderpack setup: Sodium/Iris (Modrinth) into mods, the
pack into `run/scenario/shaderpacks`, `iris.properties` with `enableShaders=true`.

## Catalog
- `fx` / `fx-night`: close effects, viewer 50 blocks from the target, frames from projectile disappearance, ICBM launch
  at the end; strike columns removed before the next (`FarRenderer.reset`). `fx-late`: Shahed/missile and columns at
  45 s from half render distance and beyond the edge. Without Create/Sable in `run/scenario/mods` a sable-companion jar
  is required.
- `flame-edge`: plume at the render edge, Grad rocket/missile on booster, night/day side views; client entity copy at
  0.5/0.85/0.97 render distance, packet track at 0.97/1.1/1.4 (`flame_<light>_<projectile>_<hundredths>_<entity|far>`,
  identical pose at 0.97 through both paths); tracks/trails reset after each (`FlightTracks.reset`,
  `FarRenderer.reset`). `SCENARIO flame-edge`: near-plume light from `FarFlightView.describe`.
- `models`, `far-models`: `client-models.md`. `onboard`: `trailer.md`.
- Volume smoke (`planSmoke`): `smoke-salvo` (full Grad pack, 40 rockets, spread 15, onto a plain 30 blocks before the
  viewer, `smoke_salvo_<s>s` through a minute; `INCOMING_SMOKE_FIXED=1` lands the 40 blasts client-side at fixed places
  and ticks without mobs, `fixedSalvo`, at 4 ticks a second through the landing and 13 s after (a CPU-drawn client draws
  a frame a tick), so two runs compare: the server's salvo scatters by chance, blocks break, the viewer can fall through
  ice);
  `smoke-salvo-pall` (the same inside a live surface 15 kt pall 2.5 km away: worst budget); `smoke-column` (Shahed,
  viewer flies through the cloud after 30 s); `smoke-war` (night, 8 Shaheds and 4 cruise missiles over 120 m, viewer
  700 m off, to 5 min); `smoke-mass` (~160 hits over 600 m in 3 min, viewer 420 m off, to 7 min); `smoke-fire` (night
  Shahed into a 15×7×15 wood house 60 blocks away, house chunks `forceload`ed; fewer than 8 ignited blocks after 3 s
  and the scenario places indoor fire, `SCENARIO smoke fire placed…`; `smoke_fire_far_*` from ~200 blocks;
  `INCOMING_SMOKE_FIRE=day`). `SCENARIO smoke` includes `FireSmoke.describe` sources, once a second grid sources,
  pall-pass GPU time and `arrival` (`FarBlasts.buildDescribe`: client ms per blast by part, worst frame, worker build,
  adoption wait). `INCOMING_DUST_INLINE=1` builds arriving ground dust on the client thread (A/B).
- `wreck-rest` (`WreckRest`): 60 weapon parts (`INCOMING_WRECKS`) dropped on a stone pad, then 60 s of time inside
  `DebrisEntity.tick` per thread, `SCENARIO wreckrest … server_ms_s client_ms_s` once a second and in total, with lying
  and resting counts; runs on a build without wreck sleep too (reflection).
- `nuke` (ICBM 2 km): `nuke_wall_*` HUD-free frames 2.25/3.75 s after the front crosses the viewing platform and throws
  the viewer off (server clock: the throw can trail the client's frame counter); beneath, an airborne wall, logs, grass
  and a 3×3 pond, leaves on the wall, a canopy and a roof ridge aside, against the sky near the eye horizon; mushroom
  frame at 20 s after the viewer returns. This seed's epicentre (0 63 −2000) is water: a water burst. What to check:
  the dark decal ring darkens the pond; no dots on strip sides or leaf/roof edges against the sky (block-row strips mean
  water inferred from height without a horizontal surface; dots mean a horizontal inferred from a background jump).
- `nuke-water` / `nuke-lake` (`nuke now`, surface 15 kt): `water_*`/`lake_*` frames, `SCENARIO water` every 10 ticks
  (`NukeWater.describe`). `nuke-water`: viewer 20 above the sea 40 blocks off the nearest warm ocean shore, burst
  1.5 km along a direction whose generator bed (`OCEAN_FLOOR_WG`) stays below sea and 150 blocks sideways stays sea (a
  side cape sent land dust over the camera's water).
  `nuke-lake`: a plain with 1.6 km generator land along +Z (chosen via the surrounding grid), a 120×140 pond at
  generator height (cleared 40 blocks above it and toward the viewer: hills and trees hid it), pond chunks generated at once (`fill` strips for the 32768-block limit), burst on land 1.5 km beyond.
- `debris`: camera-local debris/dust; the nearest plain, a 41×41 platform (stone 10 deep), a stone-brick house with
  glass panes and plank roof, a glass-windowed plank house, three oaks (`place feature`); surface 15 kt north at
  `INCOMING_DEBRIS` m (2000); spectator 60 south, 15 above; `debris_<ticks>t` 10 ticks before house-front arrival to
  200 after (client detonation clock); `SCENARIO debris` gives front/head relative to houses/camera (compare frames by
  these: the frame instant varies by ticks) and removed matter (`NukeDust.describe`). The platform is 10 deep because a
  shallow one hung over lowland and the ruin collapse dropped it whole. Fractions of a second after the front the viewer
  is in the wall head with metre-scale visibility (both branches dark). The sandbox's `nuke … near` is the same scene in seconds.
- `pall-front`: night post-front pall, camera 400 m from a surface 15 kt, 120 m above ground; `*_off` frames show the
  same instant without the pall. `pall-low`: the epicentre on a stone column 45 above camera ground, camera 8 above
  ground below it (valley view): beyond the render/LOD edge the pall must reach terrain (`PallGround`) without a straight
  cutoff; `pall_low_*` 5/20/60 s after the front (the camera is restored before each: the wave carries it),
  with/without `dh`.
- `pall-mine`: day, 1.5 km from a surface 15 kt; fence/bars/post 3–5 blocks away; below, an 80-block mine tunnel
  (beyond the `OpenAir` window), luminous ceiling and a sky shaft: `mine_surface`, `mine_tunnel` (no tunnel pall),
  `mine_shaft`, `mine_rim_120s/240s` (thinning local pall, visibility 17/51 blocks), each with `_off` (with a pack
  after 40 ticks).
- `mushroom`: surface 15 kt at 10 km (north, or the first clockwise direction whose epicentre and 600 blocks around are
  land: the scenario seed has sea north, whose water burst hid the sphere), viewer 200 above ground, `pall_mushroom_<s>s` 2 s to 4 min; morning side sun or `INCOMING_MUSHROOM=night`.
  Variants (`INCOMING_MUSHROOM=`): `shadow` (ground shadow, burst 5 km), `glow` (night fireball light on the ground,
  3 km east, 1–14 s), `film` (host video view above Newisle: day airburst 15 kt 1383 blocks off, spectator 40 above
  ground, `pall_film_front_<tenths>ds` 1–3.5 s, `pall_film_<s>s` 4–40 s with the wall crossing the viewer at ~7 s, `pall_film_up_*` 55° up through 90 s: the
  mushroom and stem stay visible while the viewer is in the dust),
  `below` (haze under the camera long after a ground burst: `INCOMING_KT` 250 at 2 km, after `INCOMING_BELOW_MIN`
  minutes at heights `INCOMING_BELOW_UP` and pitches `INCOMING_BELOW_PITCH`, `pall_below_up<h>_p<deg>`, `_off`,
  `_vanilla` when `INCOMING_SHADERS` is set, render distance `INCOMING_BELOW_RD`: past drawn chunks the rays end on the
  terrain map), `blanket` (ground-view and overhead pall: airburst 15 kt at 3 km, `INCOMING_WAVE_SPEED` 0.2 like host
  servers, spectator 20 above the highest terrain in the first 800 blocks toward the epicentre (an eye-local hill hid
  the wall);
  `pall_blanket_ground_<s>s` every 6 s to 54 s, then heights 60/150/400/1000/2500 at 1 and 5 min and `…_over1000`
  1.5 km from the epicentre: old pall is one blanket from above, no patches), `flash` (day fireball light, airburst
  15 kt 4 km over land, spectator 30 above ground across the explosion direction; `pall_flash_*` before and 2–60 ticks
  after; frame age from `ball r` in `SCENARIO pall`: 226 blocks ~0.3 s, 250 ~1 s, 265 ~2.5 s).
- `firestorm` (`INCOMING_FIRESTORM=night|day`): airburst 15 kt over the most flammable land within 1.6 km (the scenario spawn has ice/sea and
  no village within 1.6 km); `fs_*` from
  2 km, 800 m and beside the fire tornado at ~1/5/15 min over flammable land; the roof alternates 2 s storm on/off
  windows (`SCENARIO firestorm gpu`; llvmpipe compares only these). Minutes are skipped by server `setGameTime` plus a time packet (client `ClientNuclear.rewound`, like
  a replay seek); night detonates at 4000, then `time set 18000` and seeks, so morning follows the detonation's time of
  day (a bare clock jump would move morning to the nearest sunrise, 4 minutes away). Camera above the highest terrain within 8 blocks. `INCOMING_FIRESTORM_QUICK=1`: two frames right after the
  tornado skip.
- `flash` (`FlashScenario`, flash traces DESIGN-nuke §3.7): a level plain found by generator heights (no chunk loads),
  built over seconds; steps count from the finished platform (client-tick timing detonated into an empty site). Fires
  off for the near burst (grass fire hid the wall); wall of stripped birch (light wood shows scorch and shadows best),
  stone-brick square under bodies (ground shadow). Wisps use a second real-scale burst on another plain with the
  ball off-screen (at 1.3 km the frame goes white). EMP arcs filmed close from the lamp's shadow side, one frame per
  tick, slowed with `/tick rate 4` (an arc lasts 2–3 ticks; the CPU client renders 3 fps after detonation, so at 20 ticks `Screenshot.grab`
  repeats one frame for 5 ticks). `SCENARIO flash shot …`: client marks, arcs, wisps (`FlashAftermath.describe`).
- `guide` (`GuideShots`, guide pictures, `tools/guide_images.sh`): sets `lang:en_us` (the Russian guide shares images);
  record without `dh`; the map comes from loaded chunks (render distance 20, target 180 blocks; generation manages ~14
  surrounding chunks in 5 min). The viewer stands on a peak among trees (no flat platform: it blocks the downward
  village view), so projectiles approach from afar; the missile camera records with the viewer near the village. The scenario places the GIF waypoint itself and renders
  the key hint (no headless Shift+click); world GIFs (llvmpipe ~5 fps, GIF 12) slow the server by measured fps (`startGif(name, pace)`; 0 for GUI, one frame per
  step).
- `firstuse`, `firstuse-ru` (`FirstUse`): a new player's screens on the CPU, no strike: a flat survival world without
  cheats (the host alone), one language per launch set in options.txt by the script (a language reload after a world
  outgrows the CPU client's ceiling), a fresh world and cleared `shown_hints`; the recipe search repeats until the book
  lists it (the index is built off-thread). Frames
  `firstuse-<lang>-<step>`: recipe book, first hold (toast and tooltip in one frame: toasts draw over screens), console
  Fire inactive (player target, nobody picked), munitions line, Fire refused for missing munitions, the host's ICBM
  review, nuclear weapons off, binoculars 5° above the horizon (looking higher marks the surface under the ray's end;
  `TargetPicker`: only a ray ending past the loaded chunks has nothing under it). A missed state
  logs `FIRSTUSE FAIL`; `FIRSTUSE <lang> done, N failures` ends the run.
- `nuke-profile`, `strike-profile`, `leak`, `replay`: `prod_client.py` (SKILL.md).
