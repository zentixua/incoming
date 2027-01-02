---
paths:
  - "tools/**"
  - "mod/scripts/**"
  - ".github/**"
  - "mod/build.gradle"
  - "mod/gradle.properties"
---

# Tools, paths and CI

Each script's header states its usage and options; here what to reach for and what is not in the header. Release
steps: skill `release`. Client runs: skill `client-runs`; rigs, laptop jobs, GPU lease: `rigs.md`.

## Paths
- All game paths live only in `tools/paths.py`. Prism: `~/.var/app/org.prismlauncher.PrismLauncher/data/PrismLauncher/`
  (PRISM); `instances/Open-Skies/minecraft/` is Artem's playing instance (MC; the folder name only in `paths.py`, read
  by `build.gradle`, overridden by `MC_DIR`): `mods/` supplies Create/Sable/Aeronautics for dev runs, `logs/latest.log`,
  `incoming-backup/` holds `deploy.sh` removals; `java/java-runtime-delta` is JDK 21.
- Mods for runs (`run/*/mods`) are copied from the instance by the `copyRuntimeMods_*` tasks (path `MC_DIR` or the
  default). Without an instance (cloud, CI): `tools/fetch_runtime_mods.py` (Create/Sable/Aeronautics/Lithium from
  Modrinth, sha512; the cloud has Java 21 and network to NeoForge/Mojang/Parchment/Modrinth).
- Design docs: `docs/DESIGN-nuke.md`, `docs/design/` (`time.md`, `universal-integration.md` with its status table).
  Player guide `docs/guide/` (`/ru`), store texts `docs/store/` (fields `docs/store/modrinth.json`), media `docs/media/`
  (pixel icon `icon.png`, `incoming.png` wide logo, `banner.jpg`, `hero.webp`, gallery frames), release notes
  `docs/releases/<version>.md`.

## Scripts worth knowing
- `deploy.sh`: build → an instance's `mods/` and `dist/` (`--test`, `--dry`, `--jar F` for a CI/release jar); never
  touches an instance with pack auto-update (packwiz-installer would bring the pack's jar back).
- `logscan.py`: digest of `logs/latest.log` after play (`--since`); `logtime.py` the shared log-time parser.
- `check_knowledge.py`: CI job "Знания" (every run), the knowledge layout gate; `test_check_knowledge.py` also tests the
  plugin's `hooks/knowledge.py`. `pr_ci.sh <PR>`: waits for a PR's `Итог` in one background command; a task hanging as
  "running" is judged by its completedAt; exit 3 is a conflict with the base (GitHub then runs no checks, and `gh pr
  checks --watch` would wait forever).
- `gametest_durations.py <log>…`: GameTest batch times → `mod/src/devtest/resources/gametest-durations.json`, by which
  CI splits GameTest into shards.
- `clip_metrics.py change|flicker|period`: motion and repetition of a look take or reference footage, measured the same
  way (look skill). `clip_check.py`: every frame of a delivered clip (`rigs.md`).
- `nuke_survey.py <untouched> <blasted> <gz x> <gz z>`: nuclear ruins against the untouched world block by block from
  region files only (safe on a live server's world).
- Shader checks without a game (Mesa llvmpipe, each header states its gate): `amd_shader_check.py` runs every program
  through AMD's offline compiler (RGA 2.13 glc, gfx1032 = RX 6600 XT; vanilla stages from the 1.21.1 jar, both
  hash-checked into `mod/run/rga`) against `tools/fixtures/amd_shader_budget.json`; re-record (`--record --jobs 1`) only
  on an idle machine after a deliberate change, with the reason in the PR. CI "Компилятор AMD" runs on shader changes
  (and changes to these scripts, their tests and the budget): `amd_shader_check.py`, `shader_samplers_gl.py` (GL 3.2's
  16 samplers per stage: macOS has exactly 16), `ribbon_noise_gl.py` (fixture written by `RibbonFixtureTest` with
  `INCOMING_RECORD=1`), `heat_shimmer_gl.py`, `mushroom_stem_floor_gl.py`, `hero_front_gl.py`, `pall_resolve_gl.py`,
  `hero_grid_gl.py`.
- `dust_wall_gl.py`: run on dust wall shader changes; it runs `dust_wall_contract_gl.py` (cases `motion`, `edge`,
  `skin`), `wall_layer_identity.py`, `pall_single_gl.py`, `dust_wall_split_probe.py` with the knot probes,
  `pall_froxel_sum_gl.py`, `mushroom_stem_floor_gl.py` and `nuclear_volume_warmup_gl.py` staged. `dust_wall_ray_cost.py`
  times the ray pass.
- `see_through_check.sh`: run on changes to the effects layer's depth or composites (`SceneDepth`, `SeeThrough`,
  `fx_depth`, `see.glsl`); frames scored by `see_through.py`; `see_through_gl.py` the same shaders without a game.
- `look_gate/run.sh <name> <tree> [scenes]`: picture-and-sound gate under Iris with the whole build, for a final check
  only; hearing always without deafening, sampled in the reference's order and in its game-time air; a run's validity is
  `check.py` on the log (CI `Шлагбаум`: `test_check.py`).
- `matter_scenes/` (README there): the hard scenes for smoke, dust and haze (house, pit, street, sand, afar, inside,
  night, raid, nuclear haze) played in the sandbox; frame sheets per scene and branch, for the picture only, not cost.
- `stand/` (README there): the scene bench, a wrapper mod without dependency on Incoming (its own MDG project) playing
  `scenes.json` with any Incoming 3.4.1+ jar. `run.sh` takes the GPU through its own `laptop_job.sh --gpu --wait`:
  never wrap it in another GPU job (the inner one refuses with 75); `INCOMING_*` variables reach the client; `ci:main`
  finds no jar when main's head changed only docs (CI builds none): build main's jar and pass its path. `stand.py pr
  <PR> [--post]`: the pair verdict, status `Стенд сцен`; `stand.py release`: `release` skill.
- `replayscan/` (README there): a Flashback replay analysed by the game into tables (events, paths, visibility, ground
  at explosions) and `replaydb.py` (DuckDB) for video plans; filming plans checked frame by frame
  (`-Dreplayscan.film`). `clips/` (README): moments, filming plans, editing. `replay_payloads.py`: replay bytes per
  action and mod payload.
- `guide_images.sh [frames]`: guide pictures from `client_scenario.sh guide` frames: GUI screens as GIF (the designator
  screen cropped to the window), the world as animated WebP (three to four times lighter than GIF); first frame and
  length are numbers in the script.
- Sounds: `build_sounds.py [sections]` builds all sounds from CC0/CC BY Freesound recordings, public-domain
  archive media (`EXTERNAL`, cache `tools/.sound-cache`) and `synth_mod_sounds.py`; writes `sounds.json` and
  `SOUND-CREDITS.md` (`client-sound-assets.md`). `freesound.py login|fetch`: OAuth2 login kept outside the repository
  (`~/.config/incoming`); downloaded originals need no login. `audition_sounds.py`: offline near/far, small-speaker and
  overlap check, read-only (`docs/sound-audition.md`).
- Generators (never edit their output by hand): `gen_textures.py` (fixed seed; each group has its own random
  generator, a new group goes at the end so existing files do not change), `gen_particles.py`, `gen_models.py`
  (`client-models.md`), `gen_grid_assets.py`, `mod/scripts/gen_test_structures.py` (GameTest pad, range, runway).
- Rigs (`rigs.md`): `laptop_job.sh`, `gpu_lease.sh`, `nested_kwin.sh`, `soft_gl.sh`, `rig_procs.sh`, `free_port.py`,
  `stress.sh` (load bench), `mp_scenario.sh` (a server and two windowless clients), `stray_clients.sh`,
  `headless_mods.py`, `x11_record.py`, `clip_check.py`. Clients (`client-scenario.md`): `dev_client.sh`, `sandbox.sh`,
  `client_scenario.sh`, `prod_client.py`.
- `trailer/`: `trailer.md`. `media/README.md`: clip delivery.

## CI (`.github/workflows/build.yml`)
- `Что изменилось` picks checks by changed paths: only `tools/` (except `fetch_runtime_mods.py`, `paths.py`), `docs/`,
  `*.md` build no mod and run no GameTest (`tools/replayscan` has its own build and unit tests, `tools/look_gate` the
  run validity test, `tools/stand` the wrapper build, its unit tests and `test_gate.py`); store pages (`docs/store`,
  `docs/media`, `docs/guide`, README, `.github/scripts`, `publish.yml`) only `test_store*.py`; `mod/`, CI and unknown
  paths get the full check; a manual run (release) runs everything. The mod's checks and changes to `sandbox.sh`,
  `soft_gl.sh` or `gpu_lease.sh` also start "Песочница" (`sandbox.sh check`). The jar is the artifact `incoming-jar`.
- A push to `main` does not recheck a tree that already fully passed a successful run of this repository (a release always
  builds and checks anew, so that its jar names the released commit):
  `Что изменилось` finds the tag `tested-tree-<tree>` (`tools/ci_reuse.py`) and "Сборка из проверенного прогона" takes
  that run's jar; if `main` moved, the full check runs.
- `publish.yml`: Modrinth and CurseForge; runs by itself after a release build; manual `draft` (hidden Modrinth draft),
  `submit`, `release` (re-send). PR template `.github/PULL_REQUEST_TEMPLATE.md`.
- `store-listing.yml` (daily): the latest release must be public on CurseForge within 48 h; an upload only enters
  moderation, and a file held in Under Manual Review is invisible to players. It opens one issue per missing version
  (what to do is in its body) and closes it once the version is public.
