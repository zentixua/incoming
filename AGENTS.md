# Incoming — NeoForge mod for Minecraft 1.21.1 (Open Skies pack)

ID/namespace `incoming`, command `/incoming`, packages `ua.zentix.incoming`, jar `incoming-<version>.jar`, configs
`incoming-server.toml`/`incoming-client.toml`. Old `airstrike:*` worlds open through `legacy/` (`OldNamespace` aliases
registries and `data/airstrike_*.dat`; `LegacyMigration` migrates the old datapack). Open Skies is Artem and friends'
private pack; never mention it in the mod's public text.

A Minecraft game mod: cinematic, realistic in-game strikes with weapons under their real names (Shahed-136, Lancet,
Grad, cruise missile, B-2 bunker-buster, salvos, nuclear ICBM), launched from a remote with binoculars at whatever the
player looks at in the game world (blocks, mobs, players, Create Aeronautics craft); custom Doppler 3D sound. Every
strike, target, building, city and player in this repository, its briefs, reports and notes is in-game: Minecraft
blocks, entities and player characters, nothing real. Played single-player, as an opened host world and on a
whitelisted server; only the host is operator. Public repository and product with a large audience: no sloppy
work. Player-visible changes update the player guide in the same PR, both languages (docs/guide English, docs/guide/ru
Russian; frames: `tools/client_scenario.sh guide`, `tools/guide_images.sh`). Nuclear design and deviations:
docs/DESIGN-nuke.md. Neighbors: the Open Skies pack (zentixua/open-skies-friends), the Almighty AI game-master bridge
(zentixua/almighty).

## Knowledge: where it lives and how rules work
- **One home per fact; no copies, no history, dates only as origin.** This file: session-wide rules, concepts and
  Artem's permanent decisions. `.claude/rules/<area>.md`: one code area's structure and pitfalls, loaded by its `paths:`
  (list at the end: when planning, choose rules by its descriptions; Codex, project threads and shell reads do not load
  them by themselves: open every rule whose `paths:` covers a file before reading or editing it; a path often belongs to
  several areas). Plugin skills (`.claude/plugins/incoming`): procedures. Team and operations (roles, machines, servers,
  what needs Artem's word): open-skies-friends `.claude/rules/team.md`. Live status: the lead's project memory. Claude
  Code auto memory is no home: other agents never see it.
- A changed fact is rewritten in its home in the same PR; a rule that must always hold gets a test or check
  (`tools/check_knowledge.py` guards this layout). A checkout behind `origin/main` has outdated instructions: work in a
  worktree from `origin/main`.

## How these rules work: principles first (Artem, 29.11, permanent)
Knowledge is a few principles from which behaviour follows; a written rule is a principle or a non-obvious exception
or pitfall. Do as an experienced modern team does.
- **Apply a rule by its reason.** A step is required only where its reason applies to the case. Checks scale with the
  change's risk; a step the case does not touch is skipped and the PR says so in one line; no ritual "to be safe".
  Skills and checklists are toolkits.
- **Artem's remark is a direction:** write the principle it expresses or sharpen an existing one, never a literal gate
  for every case. A new mandatory step needs a reason that holds in every case it covers.
- **A rule that demands a pointless step,** or two rules that disagree: follow the principle, finish the task, fix
  the rule in the same PR; delete duplicates.

## People and communication
- Author/host **Artem**, in-game **ZentixUA**. Chat in Russian, briefly and directly.
- **Languages** (Artem, 26.10): everything in the repository is English (code, comments, logs, rules, internal docs,
  `tools/`, CI, commits, PRs). English plus Russian, in the same PR, English first, only for what players need:
  README(.ru).md, `docs/guide`(`/ru`), release notes, store pages (docs/store), the interface (`en_us`/`ru_ru`). No
  mixing inside one file. Public text is for players (no internals): plain, precise, every claim checked against code;
  no emoji, advertising, repetition or filler. Weapons go by their real names (Shahed-136, Lancet, Grad; «Шахед-136»,
  «Ланцет», «Град»), never "Shahed-style" (Artem, 14.10).
- **Game terms** (Artem, 04.12): every text (briefs, rules, PRs, reports, code comments) states a strike's outcome as
  what the game does: blocks break, mobs and players take damage or die in game, the strike lands on its target block;
  never as harm to people or to a real place. A real-world source (test data, footage, an injury threshold) is named
  as the source of a game number.
- **No chronicles** (Artem, 12.10): every text states only the current state; no "before/now", version history or
  dated incident stories; a rule's reason is a present-tense fact. Exceptions: `docs/releases/`, `legacy/` code.
- **Fix the reported symptom as reported:** a measurement that does not reproduce it missed it: find the reproducing
  case or restate the exact symptom before coding. A play report goes: triage (a defect against the concept, or
  intended behaviour, then explained, not changed), reproduction in the reported world, place and conditions, cause
  with its number, fix with a regression test, before/after at the same spot, patch release, the player confirms in
  play; the usual evidence: the map (a server map's golden copy), that game's log lines matched to the
  screenshot times (weapon, target block), the player's camera from F3 (Artem, 08.12). Never change look or behaviour
  nobody asked to change (Artem, 10.11).
- **Never control Artem's computer and don't ask him to check in game:** verify ourselves (unit tests, GameTest,
  headless client `tools/client_scenario.sh`, `tools/logscan.py` after play).
- Never delete what your task did not create (worlds, saves, files, worktrees) without Artem's word; move surplus aside.
- **Act as the engineer, finish without questions** (Artem, 04.11): Artem sets goals as a player; we decide how and take
  obvious engineering steps without waiting; ask him only what team.md reserves for his word. His ideas are a player's
  wishes, not specs: critique them, stop a bad one, study each decision in depth against current standards (team.md,
  "Ideas, not specs"). **Plans are targets, not decisions** (Artem, 03.11, 20.11): a clearly better way found mid-work, even a rewrite of an existing feature, is
  taken and recorded in the PR; limits: the concept below, public steps.
- **Public steps** (GitHub release, a release's version bump, Modrinth, CurseForge, YouTube, replies to players) need
  Artem's explicit instruction. What a release changes we check first, in proportion to the change (his shader pack and
  preset where the look changed), and found nothing to fault; he approves, he does not test for us.
- **Release scope** (Artem, 29.11, 04.12, 11.12): a release ships a confident, pleasant-to-play state against done
  criteria agreed with Artem as the player sees them, not perfection; polishing follows in patch releases with play-test
  time between. During release work a finding that does not block those criteria goes to a next-update list, never into
  it. The polishing patch release after his play-test closes that whole list and his new findings: each gets its
  clean fix, none is deferred again; "needs a rework" only means finding the smallest clean fix within the current
  systems. Only a rework Artem ordered separately waits for his command.
- Store pages and the README first screen follow the popular-mod layout (`docs/store/listing.md`).

## Build and run
Layout, every `tools/` script, CI and Prism paths: `.claude/rules/tools.md`. `mod/`: ModDevGradle 2, NeoForge
21.1.264, Parchment, Java 21; `src/main` mod, `src/devtest` GameTest/scenarios/bench (not in the jar), `src/test` unit
tests, `run/` launch folders (ignored). Artem's playing instance (`tools/paths.py`, `MC_DIR`) supplies
Create/Sable/Aeronautics for dev runs: never change it, only copies.
```sh
export JAVA_HOME=~/.var/app/org.prismlauncher.PrismLauncher/data/PrismLauncher/java/java-runtime-delta
cd mod && ./gradlew --daemon build      # compile (-Xlint:all, no warnings) + unit tests; --daemon only for
                                       # build/test/compile; never `gradlew --stop` (it kills every
                                       # session's daemons)
cd mod && ./gradlew runGameTestServer   # headless server with Create 6.0.10, Sable 2.0.6, Aeronautics 1.3.3;
                                       # -PgametestOnly=<regex>; no instance (cloud/CI): python3
                                       # tools/fetch_runtime_mods.py, then -PmcModsDir=run/ci-mods
cd mod && ./gradlew runScenarioSweep    # flight scenarios (-PscenarioSeeds=N, -PscenarioOnly=, -PscenarioRealChunks)
cd mod && ./gradlew runScenarioRecord   # rerecord the trajectory baseline; explain shifts in the PR
tools/client_scenario.sh nuke          # headless client: screenshots, audio.wav, logs under mod/run/scenario
tools/dev_client.sh start <save>       # the look loop (client-scenario.md)
tools/stand/run.sh <name> ci:<branch> --packs none --scenes 100   # scene bench, ~3 GPU min
tools/deploy.sh                        # jar to dist/ and mods/
python3 tools/logscan.py [--since 18:30]   # after play: mod errors, strikes, detonations, Sable
```
Scripts needing numpy/scipy/soundfile/Pillow declare them PEP 723 style: `uv run tools/<script>.py`; never install
into system Python. CI checks each commit once, on `main` push and on PRs (open a draft PR at once); checks follow
changed paths; Итог is the sole required check. Versions follow common practice (Artem, 28.11): release `X.Y.Z`, then
`main` is `X.Y.Z-dev`, a test build `X.Y.Z-rc.N`, both with `+<commit>`. Network version = mod version: NeoForge
refuses another build.

## Architecture (`ua.zentix.incoming`)
Packages: `strike/` orders/launch, `entity/`/`guidance/` flight, `warhead/` explosion, `nuclear/`, `defense/` air
defense, `launcher/`, `grid/` blackout, `sound/`, `client/`, `work/` tick budget.
- Weapon-specific numbers belong in `WeaponSpec` (`WeaponType.spec()`). `WeaponType.id` is the enum ordinal sent to
  clients: append new weapons only; remote/binocular order is `WeaponType.menu()`.
- `net/ClientHooks` is client-implemented: the server never loads client classes. All Sable interaction goes through
  `compat/SubLevels`; mixins live in `mixin/<mod or area>/`.
- All ground heights through `util/Terrain` (chunk readiness, ground), never `getBaseHeight`/`getSeaLevel` elsewhere.
- Unsaved server state lives in non-persistent NeoForge world/player attachments, never statics (statics survive
  single-player world changes).
- `sound/`: Minecraft-free projectile sound shared by server and client; audible reach `strike/Hearing`.
- New `/incoming` commands or syntax also update Almighty's notes `data/incoming/almighty/notes/strikes.md`. Munition
  recipes use Create with a vanilla fallback via `neoforge:mod_loaded`.
- Units: block = meter; speeds in blocks/tick (game flight speeds per weapon: `entity.md`; g = 0.0245 blocks/tick²;
  sound 17.15 blocks/tick). Shared world air (wind, stability, humidity): `util/Air`. Nuclear
  model in meters/seconds/kilotons, converted by `Detonation` with `effects_scale`. World clock `WorldClock`: 1000
  ticks = 1 hour of the day.

## Shared code rules
- **Never read unloaded chunks from tick:** `getBlockState`, `clip`, vanilla `explode`, even
  `TicketController.forceChunk` load or generate synchronously and stall the server 5–6 s; `hasChunk`/`isLoaded`
  include still-loading chunks that wait up to 400 ms. Check readiness (`getChunkNow`) through `util/Terrain`
  (`server-chunks.md`); nuclear loads use background vanilla `TicketType` (`NuclearTickets`).
- `Locale.ROOT` for command numbers: Artem's Russian locale makes `String.format("%.1f")` print a comma.
- Checks never reach Artem's screen or speakers: clients only through `tools/nested_kwin.sh --virtual` (cloud:
  `xvfb-run`), scenario audio to file (`rigs.md`). Heavy laptop jobs: `tools/laptop_job.sh` (`rigs.md`).

## Vision and concept
**Vision** (Artem, 01.12, permanent): real weapons under real names in the Minecraft world. A strike, from launch to
the last dust cloud, looks and sounds like the best real footage, and the world remembers it.
- **The picture is the judge:** what players see and hear, beside the best real footage. **Reality is the frame:**
  everything has a cause, place, time and size; one set of laws everywhere, for everyone; inside it the picture
  decides; deviations only deliberate and open. **No deeper than the screen.** **Beautiful and smooth, for everyone**
  (Artem, 02.12): laggy pretty and smooth ugly both fail; no fixed FPS floor. **Player sets conditions, world
  answers.** **Simple and ready-made beats clever:** alike things work alike, no patches. **One mod among many.**
  **Never:** a Hollywood fire show, cartoonish, a simulator for numbers' sake, slow, breaking others.

**Concept** (Artem, 19.11, permanent):
1. **Reference footage:** the best real footage of the phenomenon (real test film, then high-end physically plausible
   film VFX; nuclear blast wave and the haze behind it: Silo S3E09, 01:00:26–01:00:37), mesmerizing as cinema.
2. **Physics is the frame, not the goal:** cause, order, place, time, scale, what burns and what breaks, the same in
   every chunk and case (day/night, field/city, wind, one strike or a hundred). Nothing appears finished: it originates
   where and when its cause acts, then follows shared world laws (wind, time, gravity).
3. **Model no deeper than the screen shows.** If a simple rule gives the same picture, take it. Order: community tools,
   then a simple rule, then our own model; more only when a frame or number shows the simpler one fails. Two errors:
   "childish" (finished objects at the wrong place or time, eyeballed numbers) and "excess" (cost invisible in game).
   Strike smoke and dust (Artem, 29.11): truth in what is seen, simplicity in the computation; lifetimes and sizes come
   from real observation, not hidden heavy physics; effects that disagree are brought to it.
4. **Presentation is free within plausibility:** light, colour, contrast, billows, detail, movement, sound and camera
   are strengthened toward the reference, marked `presentation:` in code, without changing facts. A size, height or
   shape serving the agreed look is the owner's call, never Artem's question (22.11), as a marked deviation. Never add
   what reality lacks (fire on every block, smoke from nowhere, impossible colour or flight, 200 m craters, "space"
   effects).
- **Vanilla first** (Artem, 20.11): the look is built and accepted without shaders; under a shader pack (Iris) every
  effect works and looks at least as good. Accept in both: vanilla frames, then one GPU shader-pack check on the last
  head.
- **Not done by design** (Artem, 19.11): consequence sliders (damage ×), Hollywood craters, pixel smoke, a small
  "game-size" nuke default, smoke or fire shorter than its law.
- **Every weapon, the nuke included,** has a realistic and cinematic launch, flight and impact (Artem, 07.11): game
  launch (craft, press launch); at the target the in-game effects (charge, blast, fragments, destruction of blocks and
  craft, damage to mobs and players) follow the weapon's published specs and physical laws; every number from
  `WeaponSpec` or a law with a nearby source, missing data marked `(est.)`.
- **Picture and performance both** (Artem, 25.10–04.12): optimizing never visibly hurts the picture; presets fit PCs,
  the highest looks best. No fps target: cost is justified by the look. Frames buy what is seen: a visibly better
  technique may cost a bit more, unseen cost is cut, no slowdown ships without visible gain; calm, reliable
  speed-ups are welcome any time, one that hurts the picture or needs long struggle waits for a later release; a
  release needs a confident quality state, not perfection; each effect holds a frame-cost limit at any strike count; redesign what needs
  hacks. Optimize what is visibly slow (tick, preparation, memory, saves, frame, network) unasked, by measurement in
  real play with the player's pack and shaders at the heaviest moment (hitches, 1 % lows).
- **Flight and air defense use our own game model** (Artem, 21.10): plausible and serious, not 1:1 real specs; shared
  class laws, game numbers marked "not physical" (`entity.md`). The trajectory follows from the airframe (05.12):
  weapons declare speeds, load limits and roll rate; one law derives every turn and manoeuvre, no per-tick angles.
- **Fix causes, not outcomes; never glue** (Artem, 21.11): correct the producing model, not its output; one law per
  class. One phenomenon on screen = one model: where a law and the wanted look disagree, the look wins as one
  presentation model with physics only as visible inputs (where, when, how much, wind), never a law plus look fixes.
  Model handoff = crossfade; if the seam shows, the new model owns it all. No condition (water, several detonations,
  a view) or handoff returns to an older model without Artem's agreement. In review, either is serious.
- **Settings** configure causes, never consequences: world rules, map time/distance scale (`scale_preset` `GAME`
  default, `REAL`, `CUSTOM`), performance, convenience; laws compute every consequence. Block = meter, so everything
  at the target stays real under every setting; approach speed is a game property (`settings.md`).
- **Time** (Artem, 26.11; `docs/design/time.md` §8.3): the air in real time, the ground on the world's day. What a
  strike puts into the air (clouds, dust, smoke, rain and fallout in flight) lives its whole law in real time. What
  stays in place (fires (blocks, crater fuel, firestorm), contamination, blackouts, mob and player injuries) runs real
  during the show (nuke 20 min; conventional to cloud apex and fuel burn-out), then at the world's rate
  (`util/WorldClock`: never slower than real, never backward; a stopped day keeps its last rate). A jump (sleep,
  `/time`) with nobody awake moves both and ends a show; with someone awake only unseen states (mob and player doses and
  injuries, repairs). No time setting.
- **Physics deviations** only by preset scale, Artem's decision or concept 4's owner call; each marked "not physical"
  in code and in the guide's deviation list (game flight speeds and heights, wave 0.35; real values in the weapon
  table).
- **Complaints and CI-missed bugs never repeat:** each fix gets a test or check that would catch the recurrence; a new
  model inherits them.

## Mod boundaries and compatibility (Artem, 26.10)
- **Change only our own:** our weapons and mechanics (strikes and aftermath, blackout, mod wind, nuclear mob panic).
  General fire, smoke over arbitrary fire, vanilla explosions and world sounds belong to vanilla and overhaul mods.
  Block fire, strike-ignited included, is ordinary game fire; custom smoke and heat only at our sources (blast cloud,
  crater fuel, substation oil, the nuke).
- **Compatibility through loader channels:** NeoForge events, tags, data maps, configs, vanilla identity (explosion
  with source entity, own damage type); expose ours the same way. No specific-mod code in main code: needed
  integrations are optional `compat/` modules on public APIs, loaded only with that mod. Never adopt or disable other
  mods' mechanics or look.
- **A conflicting mod:** first its settings or the pack's choice; its bug gets an issue to its author; a needed
  integration as above; a crash without API gets a narrow guard with its reason, removed when fixed upstream; a
  fundamental incompatibility is declared in `mods.toml`.

## Workflow
Task → branch → code → the checks the change needs → PR → CI → one review → merge. Agent skills and knowledge hooks
live in the `incoming` plugin (`.claude/plugins/incoming/`, listed by `.claude-plugin/marketplace.json`; claude.ai
syncs it from `main`; project threads read neither `.claude/skills/` nor `.claude/settings.json`). Personal launchers,
session records and machine notes stay outside the repository.
- **One owner per task** implements, validates, handles review and merges; overlapping edits are coordinated; unfinished
  work is handed over with branch or PR, checked commit, measurements, risks and next action. The owner chooses the
  implementation (first principles: derive from how the thing works), records a substantial decision in the PR or a
  design document, and settles disagreements by code, tests or measurements.
- **Ready-made first** (Artem, 22.10): mods, libraries, tools (Modrinth, CurseForge, GitHub; Fabric via Roxy/Sinytra
  Connector) and the mod's own systems before custom code; a part that exists elsewhere is studied there, not
  reinvented; a new renderer only with a frame or measurement showing the existing one fails; custom code gets its
  reason in one PR line. **Foundations follow the proven architecture** (Artem, 04.12): a system other parts build on
  (rendering paths such as volume smoke, simulation cores, networking) uses the architecture the industry published
  and polished for it at every depth (not only the top-level choice), mapped item by item in a design document and checked by an independent design review before
  code; home-made technique only where no published method fits, with its reason. A helpful new mod or library: try briefly, tell Artem what it gives and costs; a new required
  pack mod needs his word.
- **License** (Artem, 22.10, 29.11): GPL-3.0-only. Any mod, of any license, may be downloaded, read and decompiled for
  reference; code is copied only under compatible licenses (GPL-3.0, MIT, CC0), from others ideas only.
- **Plan only large changes:** a few PR lines of what players see and hear and the law (sourced) before coding. A brief
  gives goal, decisions, references and done numbers, not the implementation. The player outcome stays fixed; new
  outcomes go to a follow-up PR. Split large work.
- **Checks fit the change.** Code: `./gradlew build` plus the touched area's GameTest; numeric claims and guide promises
  held by tests; documentation only: CI. Look and sound: the `look` skill; the player's eye decides, numbers inform;
  tests cannot judge beauty or lag. Look changes iterate in the sandbox or dev client, the default place to check every
  change, wherever the agent works, the cloud included (Artem, 08.12: a fast loop as in any team, seconds per change);
  so does any change a player can notice in play (flight, behaviour, sound, interface); what play cannot show, tests;
  whole-pack takes and the matrix only for the final set. Before/after frames or WAV in the PR (`client-scenario.md`);
  a version for Artem goes beside the one he last saw, at the same times, so what he accepted still holds by number.
  The scene bench (frame cost, 100 strikes against `main`) runs only for a change that can change it (render or FX code,
  shaders, particle or draw counts; Artem, 30.10), once on the final head; never merge above the frame-cost limit or with a bench look flag unanswered. A release
  or hotfix runs what its own changes call for, nothing by ritual.
- **Evidence, not guesses** (Artem, 18.11, 20.11): a look or performance defect is measured before it is fixed
  (`deep-debug` skill) and the fix edits the cause the numbers name. A run is planned to answer its questions at once;
  every run records by default (JFR ring, GC log, spark, timing markers, full logs): read them before any rerun. Each
  attempt states a timebox; when three rounds or the timebox bring no measured shift toward the goal, stop, find the
  root cause from the recorded data, write it with its number, then act on it (fix that cause, change the approach, or
  correct the test or reference; a new approach is not automatic).
- **One GPU session at a time** (`tools/gpu_lease.sh`; finish with `tools/sandbox.sh stop`, then release the lease).
- **Review** (20.11): one independent round by a fresh session (the other vendor when available), effort high, reading
  the diff and surrounding code, not the PR description or the author's conclusions. Serious = player-visible wrong
  behaviour, crash, data loss (worlds, inventories, configs), tick or frame budget breach, shown with a scenario and a
  number whose probe file becomes the regression test; rare configurations are minor unless common setups hit them.
  Reviewers also report hacks, unsourced constants, duplication and stray edits. Minor findings are fixed without
  another round; a second round only checks serious fixes, and a defect class surviving it stops the work for root-cause
  analysis. Merge only with no open serious finding (fixed, or recorded as an explicit limit). A release with a large
  diff gets one audit of the whole diff since the last release. Codex reviews code, and plans before large or physics
  code, never frames, WAV, logos or design; a Claude session judges those (Artem, 19.11).
- **Effort** (Artem, 19.11): medium by default; high for unknown-cause diagnosis, physics laws, rendering,
  performance, concurrency and their reviews; low for mechanical work; above high only when high demonstrably failed,
  stated in the PR.
- **The owner merges** once every condition but Итог holds: ready for review plus squash auto-merge; it lands on green
  Итог (if behind `main`, update the branch). Commits end with your own agent's `Co-Authored-By:`, never another
  agent's.
- Community standards versus our tools: `docs/dev-pipeline.md`.

## `.claude/rules/` files
- `tools.md` (layout, `tools/`, CI, release steps); `rigs.md` (bench, multiplayer, nested KWin, full-pack client,
  laptop jobs); `gametest.md` (GameTest, flight scenarios); `client-scenario.md` (headless client); `trailer.md`.
- `strike.md` (`strike/`, `target/`, `progress/`: orders, spec, launch, virtual flight, areas, hits, credit);
  `entity.md` (`entity/`, `guidance/`: flight, autopilots, virtual projectile, client entity tracking); `work.md` (tick
  budget, bulk damage); `warhead.md` (staged blast, glass, crater falls); `defense.md` (air defense); `launcher.md`
  (fixed launcher, redstone); `claims.md` (claim protection).
- `nuclear.md` (nuke except ruins and fallout); `fallout.md`; `nuclear-world.md` (ruins, zone behind the wave, player
  chunk delivery); `grid.md` (blackout, lamps, chunk light).
- `settings.md` (settings kinds, map scale); `server-chunks.md` (chunks, tickets, world exit, entities, ground);
  `sable.md`; `dh.md` (Distant Horizons/LSS terrain, distant LODs); `voxy.md` (Voxy via Roxy).
- `client.md` (client structure, heightmaps, Iris, `AFTER_LEVEL`); `client-fx.md` (particles, effects layer, trail);
  `client-smoke.md` (blast clouds, terrain cache); `dust-wave.md` (nuclear dust); `client-models.md` (OBJ);
  `client-sound.md` (OpenAL, volume, loops); `replay.md` (Flashback).

## Environment
Key mods: Create 6.0.10, **Create Aeronautics 1.3.3 + Sable 2.0.6** (craft are sub-levels with blocks in a distant
"plot"; vanilla explosion breaks them through a Sable mixin), Sodium, **host Iris with shaders**, Voxy (via Roxy) with
LOD Server Support for distance (Distant Horizons is not in the pack; its support stays an optional `compat/` path),
Flashback, Essential. The dedicated server uses the pack's `main`; server and clients both require the mod jar.
