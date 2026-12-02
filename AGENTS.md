# Incoming — NeoForge mod for Minecraft 1.21.1 (Open Skies pack)

ID/namespace `incoming`, command `/incoming`, packages `ua.zentix.incoming`, jar `incoming-<version>.jar`, configs
`incoming-server.toml`/`incoming-client.toml`. Old `airstrike:*` worlds open through `legacy/`: `OldNamespace` aliases
registries and `data/airstrike_*.dat`; `LegacyMigration` migrates the old datapack. Open Skies is Artem and friends'
private pack; do not mention it in the mod's public text.

Cinematic, realistic strikes: Shahed-136, Lancet, Grad, cruise missile, B-2 bunker-buster, salvos, nuclear ICBM; remote
with binoculars, aiming at anything the player looks at (blocks, mobs, players, Create Aeronautics craft), custom
Doppler 3D sound. Public repository, public product with a large audience: no sloppy work. Everything is in-game
(Minecraft blocks, entities, characters). Played single-player, as an opened host world and on a whitelisted server; only the host is operator.
Player-visible changes update the player guide in the same PR, both languages: docs/guide English, docs/guide/ru
Russian (frames: `tools/client_scenario.sh guide`, `tools/guide_images.sh`). Nuclear design/deviations:
docs/DESIGN-nuke.md. Neighbors: Open Skies pack (zentixua/open-skies-friends), Almighty AI game-master bridge (zentixua/almighty).

Read this file in full before work. **Before reading or editing files, open every area rule whose `paths:` header
covers them; a path often belongs to several areas.** When planning before opening files, read the area rules by
their descriptions below. This applies to every tool, including shell reads; Codex and project threads never load
path rules by themselves.

**Where knowledge lives (one home per fact; no copies, no history, dates only as origin).** This file: session-wide
rules, concepts and Artem's permanent decisions about the mod and the process. `.claude/rules/<area>.md`: one code
area's structure and pitfalls. Plugin skills: procedures. Team and operations (roles, machines, servers, what needs
Artem's word): open-skies-friends' `.claude/rules/team.md`, loaded by project threads and, through
the laptop plugin, by laptop sessions. Live status: the lead's project memory. Claude Code auto memory is no home:
other agents never see it. A changed fact is rewritten in its home in the same PR, and a rule that must always hold
gets a test or check (`tools/check_knowledge.py` guards this layout). A checkout behind `origin/main` has outdated
instructions: work in a worktree from `origin/main`.

## How these rules work: principles first (Artem, 29.11, permanent)
Knowledge is a few principles from which behaviour follows, the way traffic rules follow from a few ideas; a written
rule is either a principle or a non-obvious exception or pitfall that cannot be derived. Do as an experienced modern
team does.
- **Apply a rule by its reason.** A step is required only where its reason applies to the case. Checks scale with the
  risk of the change: a small fix gets a small check, a step whose purpose the case does not touch is skipped, and the
  PR says so in one line. No fixed ritual (full measurement, rehearsal, extra review) is added "to be safe".
- **Skills and checklists are toolkits:** take what the task needs, not every item.
- **Artem's remark is a direction:** write the principle it expresses or sharpen an existing one; never turn it into a
  literal gate for every case. A new mandatory step needs a reason that holds in every case it covers.
- **A rule that demands a pointless step** for the case, or two rules that disagree: follow the principle, finish the
  task, and fix the rule in the same PR. Duplicates and rules nobody needs are deleted.

## People and communication
- Author/host: **Artem**, in-game **ZentixUA**.
- Chat in Russian, briefly and directly.
- **Languages (Artem, 26.10).** Everything in the repository is in English: code, comments, log messages, rules,
  internal docs, `tools/`, CI, commits and PRs. English plus Russian, in the same PR, only
  for what players need: README(.ru).md, `docs/guide`(`/ru`), release notes, store pages (docs/store) and the mod's
  interface (`en_us`/`ru_ru`), English first. No mixing inside one file. Public text: written for players (no
  developer internals), plain and precise, no emoji, advertising, repetition or filler, every claim checked against code. Weapons go by their real names everywhere (Shahed-136, Lancet, Grad;
  «Шахед-136», «Ланцет», «Град»), never "Shahed-style" (Artem, 14.10).
- **No chronicles** (Artem, 12.10): every text (README, guide, store pages, AGENTS.md, rules, comments) states only the
  current state: no "before/now", version history or dated incident stories; a rule's reason is a present-tense
  fact. Exceptions: `docs/releases/`, and `legacy/` code saying what it does.
- **Fix the reported symptom as reported:** a measurement that does not reproduce it missed it; find the reproducing
  case or restate the exact symptom before coding. Never change look or behavior nobody asked to change (Artem, 10.11).
- **Never control Artem's computer** (no computer-use, no game clicks) and **don't ask him to check in game**:
  verify ourselves (unit tests, GameTest, headless client `tools/client_scenario.sh`, `tools/logscan.py` after play).
- Never delete what your task did not create (worlds, saves, files, worktrees) without Artem's word; move surplus
  aside (`deploy.sh` uses `incoming-backup/`).
- **Act as the engineer, finish without questions** (Artem, 04.11): Artem sets goals as a player; we decide how and
  take obvious engineering steps without waiting. Ask Artem only what team.md reserves for his word.
- **Plans are targets, not decisions** (Artem, 03.11, 20.11): a clearly better way found mid-work, even a fundamental
  rewrite of an existing feature, is taken without asking and recorded in the PR. Limits: the concept below, public
  steps by Artem's word.
- **Public steps** (GitHub release, version bump for a release, Modrinth, CurseForge, YouTube, replies to players)
  require Artem's explicit instruction. What a release changes we have checked ourselves first, in proportion to the
  change (his shader pack and preset where the look changed), and found nothing to fault; he approves, he does not
  test for us.
- Store pages and the README first screen follow the usual popular-mod layout (`docs/store/listing.md`): banner and
  one line, 2–3 sentence intro, Features with GIFs/screenshots, video, requirements, FAQ, links, license small; no
  step-by-step install, other screenshots in the Gallery.

## Locations
Project layout, every `tools/` script and the Prism instance paths: `.claude/rules/tools.md`. `mod/` uses ModDevGradle
2, NeoForge 21.1.264, Parchment, Java 21: `src/main` mod, `src/devtest` GameTest/scenarios/bench (excluded from jar),
`src/test` unit tests, `run/` launch folders (.gitignore). Artem's playing instance (`tools/paths.py`, `MC_DIR`) also
supplies Create/Sable/Aeronautics for dev runs; never change it, only copies.

## Working commands
```sh
export JAVA_HOME=~/.var/app/org.prismlauncher.PrismLauncher/data/PrismLauncher/java/java-runtime-delta
cd mod && ./gradlew --daemon build        # compile (-Xlint:all, no warnings), unit tests; --daemon only for
                                         # build/test/compile; never `gradlew --stop`: it kills every session's daemons
cd mod && ./gradlew runGameTestServer     # headless server: Create 6.0.10, Sable 2.0.6, Aeronautics 1.3.3
cd mod && ./gradlew runScenarioSweep      # flight scenarios, all seeds; -PscenarioSeeds=N, default 16
                                         # -PscenarioOnly=<regex> selects; -PscenarioRealChunks uses real loading
cd mod && ./gradlew runScenarioRecord     # rerecord trajectory baseline; explain shifts in the scenario PR
tools/client_scenario.sh nuke            # headless: mod/run/scenario/screenshots/*.png, audio.wav, logs
tools/dev_client.sh start <save>         # the look loop (client-scenario.md)
tools/stand/run.sh <name> ci:<branch> --packs none --scenes 100  # scene bench, ~3 GPU min; tools/stand/README.md
tools/deploy.sh                          # jar → dist/ for friends and mods/ without pack auto-update
python3 tools/logscan.py [--since 18:30]   # after play: mod errors, strikes, detonations, Sable
```
Scripts needing numpy/scipy/soundfile/Pillow declare them in `# /// script` (PEP 723); run
`uv run tools/<script>.py`, install nothing into system Python. Without an instance (cloud/CI):
`python3 tools/fetch_runtime_mods.py` → `./gradlew runGameTestServer -PmcModsDir=run/ci-mods`.
CI checks each commit once, on `main` push and PR; branches without PRs get none: open a draft at once.
Checks follow changed paths (`tools.md`); Итог decides merge, failing if any needed check fails or is canceled.
Versions follow common practice, nothing custom (Artem, 28.11): a release is `X.Y.Z`; after it `main` is the next
`X.Y.Z-dev`, a test build `X.Y.Z-rc.N`; both get `+<commit>` (`build.gradle`). Network version = mod version: NeoForge
refuses another build.

## Architecture (`ua.zentix.incoming` packages)
Area packages: `strike/` orders/launch, `entity/`/`guidance/` flight, `warhead/` explosion, `nuclear/`, `defense/` air
defense, `launcher/`, `grid/` blackout, `sound/`, `client/`, `work/` tick budget. Shared rules:
- **Weapon spec** `WeaponSpec` (`WeaponType.spec()`): weapon-specific numbers belong in the spec.
- `net/ClientHooks`: client-implemented interface; server never loads client classes.
- `compat/SubLevels`: all Sable interaction. Mixins in `mixin/<mod or area>/`.
- `util/Terrain`: chunk readiness/ground location; all ground heights through it, no direct `getBaseHeight`/
  `getSeaLevel` elsewhere (`server-chunks.md`).
- Unsaved server state uses non-persistent NeoForge world/player attachments, not static maps: statics survive
  single-player world changes.
- `sound/`: Minecraft-free projectile sound shared by server/client (source, ISO 9613 propagation, recording spectra
  from `tools/build_sounds.py`); audible reach: `strike/Hearing`.
- New `/incoming` commands/syntax (`command/IncomingCommand`) also update Almighty's AI notes
  `data/incoming/almighty/notes/strikes.md`. Munition recipes use Create with vanilla fallback via `neoforge:mod_loaded`.

## Principles: picture, physics and settings
**Vision** (Artem, 01.12, permanent): real weapons under real names in the Minecraft world. A strike, from launch to the
last dust cloud, looks and sounds like the best real footage, and the world remembers it.
- **The picture is the judge:** what players see and hear, beside the best real footage.
- **Reality is the frame:** everything has a cause, place, time and size; one set of laws everywhere, for everyone.
  Inside it the picture decides; it never leaves it. Deviations only deliberate and open.
- **No deeper than the screen:** precision nobody sees or hears is no goal.
- **Beautiful and smooth, for everyone** (Artem, 02.12): laggy pretty and smooth ugly both fail; no fixed FPS floor.
- **Player sets conditions, world answers:** configure causes, not consequences.
- **Simple and ready-made beats clever:** alike things work alike, no patches.
- **One mod among many:** change only our own, get along with other mods.
- **Never:** a Hollywood fire show, cartoonish, a simulator for numbers' sake, slow, breaking others.

**Concept** (Artem, 19.11, permanent):
1. **Reference footage:** the best real footage of the phenomenon (real test film, then high-end film VFX that stays
   physically plausible; nuclear blast wave and the haze behind it: Silo S3E09, 01:00:26–01:00:37), mesmerizing as
   cinema.
2. **Physics is the frame, not the goal.** It keeps the world believable and consistent: cause, order, place, time,
   scale, what burns and what breaks, the same in every chunk and every case (day/night, field/city, wind, one strike or
   a hundred). Nothing appears finished: it originates where/when its cause acts, then follows shared world laws (wind,
   time, gravity).
3. **Model no deeper than the screen shows.** If a simple rule gives the same picture, take it and simplify the deep
   model. Order: community tools, then a simple rule, then our own model; more only when the simpler one fails, shown by
   a frame or number. Two errors: "childish" (finished objects at the wrong place/time, eyeballed numbers) and "excess"
   (complexity or cost invisible in game). Strike smoke and dust (Artem, 29.11): truth in what is seen, simplicity in
   the computation; lifetimes and sizes come from real observation (footage, field tests), not hidden heavy physics;
   effects that disagree are brought to it.
4. **Presentation is free within plausibility.** Light, colour, contrast, billows, detail, movement, sound and camera
   are strengthened toward the reference footage, marked `presentation:` in code, without changing facts. A size, height
   or shape serving the agreed look is the owner's call, never Artem's question (22.11), as a marked deviation.
   Never add what reality lacks (fire on every block, smoke from nowhere, impossible colour/flight, 200 m craters,
   "space" effects).
- **Vanilla first** (Artem, 20.11): the look is built and accepted without shaders first; under a shader pack (Iris)
  every effect works and looks at least as good, never broken. Accept in both: vanilla frames, then one GPU
  shader-pack check on the last head.
- **Not done by design** (Artem, 19.11): consequence sliders (damage ×), Hollywood craters, pixel smoke, a small
  "game-size" nuke default, smoke or fire shorter than its law.
- **Every weapon, the nuke included,** has a realistic and cinematic launch, flight and impact (Artem, 07.11).
- **Game launch, physical effects at the target.** Craft, press launch; target charge, blast, fragments, destruction
  and damage follow real specs/laws. Each number from `WeaponSpec` or law with nearby source; missing-data values
  marked `(est.)`, approximate laws identified.
- **Picture and performance both** (Artem, 25.10-02.12): optimizing never visibly hurts the picture; presets fit PCs,
  the highest looks best. Frames buy what is seen: a visibly better technique may cost a bit more, unseen cost is
  cut, no slowdown ships without visible gain. Each effect holds a frame-cost limit at any strike count;
  redesign what needs hacks. Optimize what is visibly slow (tick, preparation, memory, saves, frame, network) by
  measurement unasked: real play, player's pack and shaders, heaviest moment, hitches and 1 % lows.
- **Flight/air defense use our own game model** (Artem, 21.10): plausible/serious, not 1:1 real flight specs, guidance,
  radar or damage models. Shared class laws (inertia/bank, altitude-speed trade, gravity/drag/wind for unpowered,
  `guidance/`); game numbers in `WeaponSpec.Handling`, `Ballistic`, marked “not physical”.
- **Fix causes, not outcomes; never glue** (Artem, 21.11). Correct the producing model, not its output; one law per
  class; weapon numbers in spec. One phenomenon on screen = one model: where a law and the wanted look disagree, the
  look wins: one presentation model, physics only as visible inputs (where, when, how much, wind), never a law plus
  look fixes on it. Model handoff = crossfade; if the seam shows, the new model owns it all. No condition (water,
  several detonations, a view) and no handoff returns to an older model unless Artem agreed to it.
  Review: either is serious.
- **Settings:** four kinds: world rules (phenomena, permissions, salvos, flight time, real-product choices: nuclear
  yield 1–15 kt, burst height); map time/distance scale (`GAME` default, `REAL`, `CUSTOM`); performance (one work
  budget/tick, quality); convenience. Laws compute crater size, destruction, kill probability, penetration, audibility,
  smoke amount/lifetime. Excess setting signals: named after a consequence (“blast power ×”, “kill probability”, “radar
  range”) or a multiplier without physical meaning.
- **Minecraft scale.** Block = meter, so dimensions/everything at target (charge, fragments, crater, penetration,
  damage) stay real under every setting. Real-speed fast weapons cross the short render range (hundreds of
  blocks) in fractions of a second. Approach speed is game property, not product: two spec numbers
  per weapon (game `WeaponSpec.Airframe`, real sourced `Article.Envelope`), one world `scale.flight_speed`
  (`strike/FlightScale`). Never derive game speed from render distance: each player's
  differs, server flight is shared.
  `scale_preset`: `GAME` default flight 0/wave 0.35, `REAL` real life, `CUSTOM` uses `flight_speed`,
  `nuclear.wave_speed`, `nuclear.effects_scale` as set.
- **Time** (Artem, 26.11; rules in `docs/design/time.md` §8.3): the air in real time, the ground on the world's day.
  What a strike puts into the air (clouds, dust, smoke, rain and fallout in flight) lives its whole law in real time;
  no term of it is compressed. What stays in place (fires, contamination, outages, injuries) runs real during the show
  (nuke 20 min; conventional to cloud apex and fuel burn-out), then at the world's rate (`util/WorldClock`: never
  slower than real, never backward; stopped day keeps its last rate). A jump (sleep, `/time`) with nobody awake moves
  both and ends a show; with someone awake only unseen states (doses, injuries, repairs). No time setting.
- **Physics deviations** only preset scale, Artem's decision or concept 4's owner call; mark every one “not
  physical” in code and guide deviation list (game flight speeds/heights, wave 0.35; real values in weapon table).
- **Complaints and CI-missed bugs never repeat:** each fix gets a test/check that would catch recurrence; a new model inherits them.

## Mod boundaries and compatibility: standard mod practice (Artem, 26.10)
- **Change only our own:** our weapons/mechanics (strikes/aftermath, blackout, mod wind, nuclear mob panic). General
  game fire, smoke over arbitrary fire, vanilla explosions/world sounds belong to vanilla/overhaul mods (Explosion
  Overhaul, Subtle Effects). Block fire, including strike-ignited,
  is ordinary game fire; custom smoke/heat only at our sources (blast cloud, crater fuel, substation oil, the nuke).
- **Compatibility through loader channels:** NeoForge events, tags, data maps, configs, vanilla identity (explosion
  with source entity, own damage type); expose ours through tags/data/events too. No specific-mod code in main code.
  Truly needed integrations are optional `compat/` modules using public APIs, loaded only with that mod. Never adopt
  or disable other mods' mechanics/look (smoke/fire/sound).
- **A mod conflicts with ours:** first its settings or pack choice (open-skies-friends); its bug gets an issue to author;
  needed integration as above (Sable/DH/Voxy); crash without API gets narrow guard with
  code reason, removed when fixed upstream; fundamental incompatibility declared in `mods.toml`.

## Units and scale
- Block = meter. Projectile speeds blocks/tick, game at flight scale 0 (`FlightScale`: Shahed 2.1, loitering 1.6/dive
  4, missile 4/dive 5, B-2 12, ICBM up to 25, SAM interceptor up to 14; MLRS/bomb ballistic with drag,
  g = 0.0245 blocks/tick²). Sound 17.15 blocks/tick. Shared world air for flight/sound/smoke (wind, stability class,
  humidity): `util/Air`.
- `WeaponType.id` enum ordinal, client `values()[id]`: append new weapons only; remote/binocular order `WeaponType.menu()`.
- Nuclear model meters/seconds/kilotons; `Detonation` converts via `effects_scale`, game front `FrontProfile`
  (`nuclear.md`). World clock (`WorldClock`): 1000 ticks = 1 hour of the day.

## Workflow
The repository holds only shared contributor resources; personal launchers, session records and machine job notes
stay outside it. Agent skills and knowledge hooks live in the `incoming`
plugin (`.claude/plugins/incoming/`, listed by `.claude-plugin/marketplace.json`; claude.ai syncs it from `main`;
Project threads do not read `.claude/skills/` or `.claude/settings.json`).

Task → branch → code → the checks the change needs → PR → CI → one review → merge. Short lead time, little rework.
- **One owner per task:** the owner implements, validates, handles review and merges; overlapping edits are
  coordinated; unfinished work is handed over with branch/PR, checked commit, measurements, risks and next action.
  The owner chooses the implementation, records a substantial decision in the PR or a design document, and settles
  disagreements by code, tests or measurements. First principles: derive from how the thing works.
- **Ready-made first** (Artem, 22.10): mods, addons, libraries, tools (Modrinth, CurseForge, GitHub; Fabric via
  Roxy/Sinytra Connector) and the mod's own systems before custom code; a part that exists elsewhere is studied there,
  not reinvented; a new renderer only with a frame or measurement showing the existing one fails; custom code gets its
  reason in one PR line. A new mod or library that
  clearly helps is welcome: try briefly, tell Artem what it gives and costs; a new required pack mod needs his word.
- **License** (Artem, 22.10, 29.11): Incoming is GPL-3.0-only. Any mod, of any license, may be downloaded, read and
  decompiled for reference (Artem's responsibility); code is copied only under compatible licenses (GPL-3.0, MIT,
  CC0), from others ideas only.
- **Plan only large changes:** a few PR-description lines of what players see/hear and the law (existing mod law, new
  laws sourced) before coding; small edits directly. A brief gives goal, decisions, references, done numbers, not the implementation. The player outcome
  stays fixed; new outcomes go to a follow-up PR. Split large work.
- **Checks fit the change.** Code: `./gradlew build` and the touched area's GameTest (`-PgametestOnly=…`); numeric
  claims and comment/guide promises held by tests; documentation only: CI. Look and sound: the `look` skill; the
  player's eye decides, numbers inform. Look changes iterate in the dev client; whole-pack takes and the matrix only for
  the final set. Before/after frames or WAV in the PR (where frames render: `client-scenario.md`); a version for
  Artem's review goes beside the one he last saw, same times: what he accepted still holds by number. Frame cost: the scene bench (100 strikes against `main`)
  only for a change that can change it (render/FX code, shaders, particle or draw counts; Artem, 30.10), once on the
  final head; never merge above the frame-cost limit or with a bench look flag unanswered. A release or hotfix runs
  what its own changes call for, nothing by ritual. Tests cannot judge beauty or lag: those get frames, clips, numbers.
- **Evidence, not guesses** (Artem, 18.11, 20.11). A look or performance defect is measured before it is fixed (GPU
  time by layer, RenderDoc, spark, F3; the `deep-debug` skill), and the fix edits the cause the numbers name. A run is
  planned to answer its questions at once; every run records by default (JFR ring and GC log in all runs, spark in
  hand-run clients, servers and scenarios, mod timing markers, full logs): read them before any rerun. Each attempt
  has a timebox stated at its start; when three rounds (tweaks, frame-judge or review rounds) or the timebox
  bring no measured shift toward the goal, stop, find the root cause from the recorded data, write it with its number
  in the PR or report, then act on it (fix that cause, change the approach, or correct the test or reference; a new approach is not
  automatic).
- **One GPU session at a time** (`tools/gpu_lease.sh`, queue in `tools.md`); finish with `tools/sandbox.sh stop`,
  then `tools/gpu_lease.sh release`.
- **Review:** one independent round by a fresh session (the other vendor when available), effort high (20.11). The
  reviewer reads the diff and surrounding code, not the PR description or the author's conclusions; a serious finding
  comes with a scenario and a number, and its reproducing probe stays as a file that becomes the regression test.
  Serious = player-visible wrong behavior, crash, data loss (worlds, inventories, configs), tick/frame budget breach;
  rare configurations are minor unless common setups hit them. Reviewers also report hacks, unsourced constants,
  duplication and stray edits; the author fixes minor findings without another round. A second round only checks fixes
  of serious findings; a defect class surviving it stops the work for the root-cause analysis above. Merge only
  without an open serious finding (fixed, or recorded in the PR as an explicit limit). A release with a large diff
  gets one audit of the whole diff since the last release. Each agent where it is strong (Artem, 19.11): Codex reviews
  code, and plans before large or physics code, never frames, WAV, logos or design; a Claude session judges those.
- **Effort** (Artem, 19.11): medium by default; high for diagnosis of an unknown cause, physics laws, rendering,
  performance, concurrency and reviews of such changes; low for mechanical work; above high only when high
  demonstrably failed on that task, stated in the PR or report.
- **The task owner merges** once every condition but Итог holds: `gh pr ready` and `gh pr merge --auto --squash`; it
  lands on green Итог (sole required check; if behind `main`, `gh pr update-branch`).
- End commits with your own agent's name/address in `Co-Authored-By:`, never another agent's.
- Community standards versus our tools/replacements: `docs/dev-pipeline.md`.

## Shared code and check rules
- **Never read unloaded chunks from tick:** `getBlockState`, `clip`, vanilla `explode`, even NeoForge
  `TicketController.forceChunk` synchronously load/generate, stalling server 5–6 s. `hasChunk`/`isLoaded` include still-
  loading chunks whose `getHeight`/`getBlockState` wait in `managedBlock` (up to 400 ms); check `getChunkNow` readiness
  through `util/Terrain`. Nuclear loads use background vanilla `TicketType` (`NuclearTickets`).
- `Locale.ROOT` for command numbers: Artem's Russian locale makes `String.format("%.1f")` use comma.
- Heavy laptop jobs through `tools/laptop_job.sh` (own systemd service; `--gpu` waits for Artem's game to close and
  leases the GPU; `--soft` vanilla clients run at idle CPU priority; each job has a memory ceiling); full-pack jobs
  (≈12 GB, `--full --acceptance`) run singly, GPU-free jobs may overlap within 32 GB; fix excess use in code.
  `/tmp` is RAM tmpfs: large clones/instance copies/frames go to disk, e.g. ignored `mod/run/`.
- Checks must never reach Artem's screen/speakers: clients only via `tools/nested_kwin.sh --virtual`, without KWin
  (cloud) `xvfb-run`; no host audio, scenario audio to file (`rigs.md`).

## `.claude/rules/` files
- `tools.md`: layout, `tools/` scripts, CI, release steps.
- `strike.md` (`strike/`, `target/`, `progress/`: orders/spec/launch/virtual flight/areas/hits/credit); `entity.md` (`entity/`,
  `guidance/`: flight/autopilots/virtual projectile/client entity tracking); `work.md` (tick budget, bulk damage in
  units); `warhead.md` (staged blast/glass/crater falls/vanilla-blast particles); `defense.md` (air defense, allowed/
  forbidden targets); `launcher.md` (fixed launcher, redstone launch); `claims.md` (claim protection).
- `nuclear.md` (nuke except ruins, fallout); `fallout.md`; `nuclear-world.md` (ruins, zone behind wave,
  player chunk delivery); `grid.md` (blackout/lamps/chunk light).
- `server-chunks.md` (chunks/tickets/world exit/entities/ground); `sable.md`; `dh.md` (Distant Horizons/LSS API
  terrain for map/rays/sound, distant LODs, world leaks); `voxy.md` (Voxy via Roxy, depth/distant changes/LSS).
- `client-smoke.md` (blast clouds, terrain cache); `dust-wave.md` (nuclear dust).
- `client.md` (client structure/heightmaps/Iris/`AFTER_LEVEL`); `client-fx.md` (particles/effects layer/trail/alpha
  discard); `client-models.md` (OBJ); `client-sound.md` (OpenAL/volume/loops); `replay.md` (Flashback).
- `gametest.md` (GameTest/flight scenarios, no wall clocks); `client-scenario.md` (headless client); `rigs.md`
  (bench/multiplayer/nested KWin/full-pack client); `trailer.md`.

## Environment
- Key mods: Create 6.0.10, **Create Aeronautics 1.3.3 + Sable 2.0.6** (craft are sub-levels, blocks in distant “plot”;
  vanilla explosion breaks them via Sable mixin), Sodium, **host Iris with shaders**, Voxy (via Roxy) with LOD Server
  Support for distance (Distant Horizons is not in the pack; its support stays an optional `compat/` path, `dh.md`),
  Flashback, Essential; the dedicated server uses the pack's `main`. Both server and clients require the mod jar.
