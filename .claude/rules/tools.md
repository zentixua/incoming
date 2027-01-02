---
paths:
  - "tools/**"
  - "mod/scripts/**"
  - ".github/**"
  - "mod/build.gradle"
  - "mod/gradle.properties"
---

# Tools, paths and CI

Which tool for which job: the table in AGENTS.md. Here every script by name, with what is not in its header (the header states usage and options).
`check_knowledge.py` fails on a script that no instruction names and on a named one that does not exist.

## Paths
- All game paths live only in `tools/paths.py`. Prism: `~/.var/app/org.prismlauncher.PrismLauncher/data/PrismLauncher/`
  (PRISM); `instances/Open-Skies/minecraft/` is Artem's playing instance (MC, overridden by `MC_DIR`): only its logs are read, development runs take
  nothing from it; `java/java-runtime-delta` is JDK 21.
- Other mods in runs are Gradle dependencies from Modrinth (`otherMods` in `mod/build.gradle`: one line per mod and version).
- Design docs: `docs/DESIGN-nuke.md`, `docs/design/` (`time.md`, `universal-integration.md`).
  Player guide `docs/guide/` (`/ru`), store texts `docs/store/` (fields `docs/store/modrinth.json`), media `docs/media/`
  (pixel icon `icon.png`, `banner.jpg`, `hero.webp`, gallery frames), wide logo
  `mod/src/main/resources/incoming.png`, release notes `docs/releases/<version>.md`.

## Scripts worth knowing
- `logscan.py`: digest of `logs/latest.log` after play (`--since`); `logtime.py` the shared log-time parser.
- Turning points of our mods in any Java recording (JFR) of a client or a server: `jfr print --categories Zentix <file>.jfr`. Orders, flights, blasts and their waves at the ear, falls, fires, a nuclear burst as this player had it,
  every sound of ours with the volume the card got, the smoke engine, ticks over the budget. In code: `if (Trace.on()) Trace.write("area.event", at, a, b, "what the two numbers are: the rest")` (`base/api/Trace`), one line where the code
  already knows it; the engine of smoke, which knows nothing of `base`, tells through `Surroundings.told`.
- `check_knowledge.py`: the layout of AGENTS.md, rules and skills, run after changing them; `test_check_knowledge.py` also tests the
  plugin's `hooks/knowledge.py`. `pr_ci.sh <PR>`: waits for a PR's `Итог` in one background command; a task hanging as
  "running" is judged by its completedAt; exit 3 is a conflict with the base (GitHub then runs no checks, and `gh pr
  checks --watch` would wait forever).
- `fingerprint.py`: the whole life of an effect on one sheet, then its look and motion in numbers, by itself, against a reference or against the take before the change
  (when: look skill). `clip_metrics.py change|flicker|period`: motion and repetition of a look take or reference footage, measured the same
  way (look skill). `clip_check.py`: every frame of a delivered clip (`rigs.md`).
- `flown.py`: how projectiles pass between entity and far view, as drawn, in ticks of flight (`diag flown=1` in the sandbox or dev client); `--frames`: how even each flight is from frame
  to frame and whether it was drawn at its blast, on an uneven line (`diag line=3`, a `film`). Run on changes to `Playout`, `ArrivalQueue`, `FarPath`, `FarFlights`; in the cloud
  with `smoke_quality = "OFF"` in `config/zentix_effects-client.toml` and `--size 320x180`: half a second a frame.
- `nuke_survey.py <untouched> <blasted> <gz x> <gz z>`: nuclear ruins against the untouched world block by block from
  region files only (safe on a live server's world).
- Shader checks without a game (Mesa llvmpipe, each header states its gate): `amd_shader_check.py` runs every program
  through AMD's offline compiler (RGA 2.13 glc, gfx1032 = RX 6600 XT; vanilla stages from the 1.21.1 jar, both
  hash-checked into `mod/run/rga`) against `tools/fixtures/amd_shader_budget.json`; re-record (`--record --jobs 1`) only
  on an idle machine after a deliberate change, with the reason in the PR. Run after a shader change: `amd_shader_check.py`, `shader_samplers_gl.py` (GL 3.2's
  16 samplers per stage: macOS has exactly 16), `tube_gl.py` (thin smoke's tubes against their law; `picture <png>`: a trail as the shader draws it, in 3 s), `heat_shimmer_gl.py`, `matter_front_gl.py`, `roll_way_gl.py` (after a change of `rolling.glsl` or `bank.glsl`: a ray's free way steps over no more than a twentieth of a nuclear wave's crest), `rings_gl.py` (mist behind a fireball takes none of its light),
  `ball_shadow_gl.py`, `ball_price_gl.py [<commit>]` (a nuclear ball's light on the world: how far from a commit's picture, and its texture reads a pixel against their limit), `spread_zone_gl.py` (the zone in the sight over a made-up wood), `flame_gl.py [<commit>]` (a wide fire by the flames' shaders: apart from the commit's picture, and the reads of a pixel).
- `ball_gap.sh`: what a nuclear ball's light costs while the burst goes on, off and on in whole bursts, every frame in pieces without a gap (`FrameChain`), card and processor. No map needed.
- `renderdoc.sh`: a frame of the running client captured and read as numbers (when: skill `deep-debug`).
- `soak.py run`: does a dedicated server slow down or fill up over an evening of play? Hours of dense strikes with real clients, a row of heap, threads,
  tickets, entities, ticks, saved data and the size of every queue of ours after each round (`table`); `--town`: with a raid, fires, falls and a burst at a dense city in each round; in the background, needs about 11 GB of memory and no card.
  Its server's log also says what each autosave spent its time on (`AUTOSAVE`).
- `portal.py`: how long a player through a portal into new ground stops the server, alone and during a raid. Run on changes to what loads chunks. 5 GB, no card.
- `exam.py run [part|scene]`: are the consequences of bursts, falls, fires, craft and strikes in their bands and no worse than today? The short set at every merge, `--full` at night, `cut` with the server going down in the middle, `hour` two players
  and everything going on. Scenes: devtest `exam/Scenes` (new ones at the end), bands with their reasons: `mod/src/devtest/resources/exam/bands.json`. Who builds sets no band, and a band is not mended after a run: a foolish one goes to `_out` with
  its reason. Do not compile the same tree while it runs (the game reads `build/classes`): run it in a worktree of its own. Random places and wall time: judge a difference by `--repeat 3`.
- `server_bench.py run [scene]`: what each system costs a dedicated server in a raid, a fall, a fire, a nuclear burst, and after them, and under swarms of 1 to 2550 drones (`swarm`, `swarm-hills`): ms a tick, cores, memory, bytes to a player; `--crowd 40`: bots of a team in one place; `table <before> <after>` sets two
  builds side by side, `cost <file.jfr>` tells the same of any server's recording, a real game's too (`ServerCost.java` reads it). A small part of a tick rests on few samples: their number is told. Run alone on the machine; no card, 5 GB.
- `laws_take.sh <commit>`: a new state of the engine's laws into `mod/laws`, and what moved by it (`laws.md`); `mod/laws/trials.sh`: every line of the engine's mark. `laws_cut.sh`, `laws_without.sh`: the engine in a real server over cuts of the power, and over a world played without it; `laws_lived.py`: hours of a server with players, ends at any moment and three dimensions, what is lost, twice, stuck or grows (`laws-world.md`).
- `line.py`: what the server sends each player around a nuclear burst in a dense city or a raid on it, near, far and on slow lines with their round trip (`slow_line.py`, a tunnel): bytes, packets, the queue, how long a
  game packet waits, who is thrown out. Run on changes to what goes to players in bulk (`ChunkDelivery`, `VoxyLods`, `AheadChunks`). Needs root for the tunnel, 3 GB a client and 5 GB for the server, no card; short of memory the kernel ends a game, which is no throwing out. `--far-picture`: when each house fell in the far picture of a player who left, died, logged out or was never near.
- `heap.sh`: who holds the memory of a running game, or what it gained between two moments (when: skill `deep-debug`).
- `nsight.sh`: what holds the card back in each pass (when: skill `deep-debug`).
- `see_through_check.sh`: run on changes to the effects layer's depth or composites (`SceneDepth`, `SeeThrough`,
  `scene_depth`, `see.glsl`); frames scored by `see_through.py`; `see_through_gl.py` the same shaders without a game.
- `gl_calls/run.sh`, `gl_calls/table.py`: a layer under LWJGL that writes down every picture made, program linked and slow GL call, the game's and other mods' too; the table tells what each size of the window made anew.
- `swap_watch/run.sh`: who keeps a frozen window waiting in `glfwSwapBuffers` (Linux, X11 and Xwayland): `watch` beside the running game reads the X server's own answers about its pictures and takes the driver's stacks at
  the first stall; `cycle` minimises and restores a plain window without a game, to clear the mods or not.
- `gl_rubbish/run.sh`: a layer under LWJGL that fills every new texture and buffer with rubbish. `lab`: a strike with and without is the same to
  the byte (a minute; after a change of what the smoke engine makes, fills or reads); `game`: look at the frames. A picture right here and wrong on another driver: first this.
- `matter_lab/`: the smoke lab (skill `smoke-lab`; README there).
- `wave_passport/`: a dust wave's motion, crest and light in numbers from its frames and camera (the far roll, the mass near the eye, the light of the crest; what a take is: the header of its `source`), beside those of the reference in `docs/design/wave-passport.md`.
- `matter_scenes/` (README there): the hard scenes for smoke, dust and haze (house, pit, street, sand, afar, inside,
  night, raid, nuclear haze) played in the sandbox; frame sheets per scene and branch, for the picture only, not cost.
- `six_scenes.sh`: whole events (TNT in a house, a Shahed on flats, a Grad salvo, a great fall, a house on fire, a burst in a hall, in flats, at a tower, in a cave) before and after a change: frames, sound, bytes told to the player by packet; `weapons`: every weapon, for pairs of two laws.
- `dev_client.sh probe` (skill `client-runs`): the speed of one change; `FrameProfile.java` reads what it recorded.
- `client_bench.sh` (`client_bench.py`, `BenchProfile.java`, `gl_count/`): the whole client by system in ten fixed scenes, from idle to 1 Mt beside a town, on a card or on the processor: time on each thread, garbage, calls of the
  driver, memory, the card by pass; `table <before> <after>` lays runs side by side. A new package of ours gets its system in `BenchProfile.SYSTEMS`, or it is counted as "other of ours".
- `replayscan/` (README there): a Flashback replay analysed by the game into tables (events, paths, visibility, ground
  at explosions) and `replaydb.py` (DuckDB) for video plans; filming plans checked frame by frame
  (`-Dreplayscan.film`). `clips/` (README): moments, filming plans, editing. `replay_payloads.py`: replay bytes per
  action and mod payload.
- `guide_images.sh [frames]`: guide pictures from `client_scenario.sh guide` frames: GUI screens as GIF (the designator
  screen cropped to the window), the world as animated WebP (three to four times lighter than GIF); first frame and
  length are numbers in the script.
- Sounds: `build_sounds.py [sections]` builds all sounds from CC0/CC BY Freesound recordings, public-domain
  archive media (`EXTERNAL`, cache `tools/.sound-cache`) and `synth_mod_sounds.py`, the nuclear flash and wave by `nuke_scene.py`, the ground before it by `nuke_ground.py`; writes `sounds.json` and
  `SOUND-CREDITS.md` (`client-sound-assets.md`). `freesound.py login|fetch`: OAuth2 login kept outside the repository
  (`~/.config/incoming`); downloaded originals need no login. `audition_sounds.py`: offline near/far, small-speaker and
  overlap check, read-only (`docs/sound-audition.md`). `tools/sound_judge/judge.py`: does a passing wave read as one blow to a person, or as an engine, a tone, a swell
  (networks taught by listeners, loudness standards; what it needs and liked recordings measured by it: `yardstick.md` there).
- Generators (never edit their output by hand): `gen_textures.py` (fixed seed; each group has its own random
  generator, a new group goes at the end so existing files do not change), `gen_particles.py`, `gen_models.py`
  (`client-models.md`), `gen_ui.py` (sprites of the interface), `bake_fx/` (flipbooks of fire and smoke: `client-fx.md`; `eddies.py`: the eddies of a rising cloud), `gen_grid_assets.py`, `mod/scripts/gen_test_structures.py` (GameTest pad, range, runway),
  `bake_flash_arm.py` (motion capture of the arm at a nuclear flash: `nuclear-client.md`). After any that wrote pictures: `squeeze_png.py` (the same pixels, a sixth smaller).
- Rigs (`rigs.md`): `laptop_job.sh`, `power_mode.sh`, `gpu_lease.sh`, `nested_kwin.sh`, `soft_gl.sh`, `rig_procs.sh`, `free_port.py`,
  `mp_scenario.sh` (a server and two windowless clients; `house`: both watch a house fall, one leaves and returns, all must end with the same blocks, none hanging; the verdicts: `test_mp_house.sh`; `burst <s>`: one comes back so many seconds after a nuclear burst, and there must be its ball or its cloud at every moment, which wants a card; the rest works in the cloud; `depot`: a hundred TNT beside one player, heard and seen by the other 1000 to 5000 blocks off, judged by `mp_depot.py`), `stray_clients.sh`,
  `headless_mods.py`, `x11_record.py`, `clip_check.py`. Clients (`client-scenario.md`): `dev_client.sh`, `sandbox.sh`, `rented_box.sh`,
  `client_scenario.sh`, `prod_client.py`.
- A library's scene without Incoming: `lab_film.sh`, `parts_shots.sh` (skill `sandbox`); `craft_films.sh`: a struck hull by the new law and by today's.
- Parts other scripts call: `llvmpipe.py` (the context, includes, textures and targets of every `*_gl.py`; without libEGL, as in the cloud, `xvfb-run -a` before them), `hotswap.sh` (the clients), `renderdoc_ask.py` and `renderdoc_run.py` (`renderdoc.sh`), `portablemc_run.py` (`clean_install.py`), `rig_config.py`.
- Release: `release_checks.py`, `prepare_publish.py` (the workflows), `clean_install.py`, `old_world.py` (skill `release`).
- `trailer/`: `trailer.md`. `media/README.md`: clip delivery.

## CI (`.github/workflows/build.yml`)
- **CI is that of any mod, and stays so (Artem, 27.12.2026):** one machine, one Gradle command (build, unit tests, GameTest), a few minutes. Useful
  checks added one at a time make every change wait for all of them, so nothing is added: no job, no script of ours, no check of a look. A check of
  one part is run by hand by whoever changes that part, and its area rule names it. When CI becomes slow, the slow tests are cured or marked `manualOnly` (unit tests: `@Tag("manual")`).
- The one required check is the job `Итог`. The jar is the artifact `incoming-jar`. A draft builds nothing: mark it ready, or by hand (its check is `build`)
  `gh api -X POST repos/zentixua/incoming/actions/workflows/build.yml/dispatches -f ref=<branch>`. A change that does not reach the build (documents but
  the guide, most of `tools/`; the list is in `build.yml`) is green in seconds. A new head stops the run of the old one; on `main`, of the merges waiting only the newest is built.
- `release.yml`, by hand (skill `release`): the same build and tests and the libraries' own GameTests, then the GitHub release.
- `publish.yml`: Modrinth and CurseForge; runs by itself after a release; manual `draft` (hidden Modrinth draft),
  `submit`, `release` (re-send). PR template `.github/PULL_REQUEST_TEMPLATE.md`.
- `store-listing.yml` (daily): the latest release must be public on CurseForge within 48 h; an upload only enters
  moderation, and a file held in Under Manual Review is invisible to players. It opens one issue per missing version
  (what to do is in its body) and closes it once the version is public.
