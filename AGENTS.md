# Incoming — NeoForge mod for Minecraft 1.21.1

ID/namespace `incoming`, command `/incoming`, packages `ua.zentix.incoming`, jar `incoming-<version>.jar`, configs
`incoming-server.toml`/`incoming-client.toml`. Old `airstrike:*` worlds open through `legacy/` (`OldNamespace` aliases
registries and `data/airstrike_*.dat`; `LegacyMigration` migrates the old datapack). The mod's public texts are about the
mod alone; the Open Skies packs have their own pages.

A Minecraft game mod: cinematic, realistic in-game strikes with weapons under their real names (Shahed-136 and -238, Lancet,
Grad, Tomahawk, Kh-101, B-2 bunker-buster, salvos, nuclear ICBM), launched from a remote with binoculars at whatever the
player looks at (blocks, mobs, players, Create Aeronautics craft); custom Doppler 3D sound. Every strike, target,
building, city and player in this repository, its briefs, reports and notes is in-game: Minecraft blocks, entities and
player characters, nothing real. Played single-player, as an opened host world and on a whitelisted server; only the
host is operator. Public repository with a large audience. Neighbors: the Open Skies pack (zentixua/open-skies-friends,
team rules in its `.claude/rules/team.md`), the Almighty AI game-master bridge (zentixua/almighty).

## Which branch
All work goes to **`main`**, where 4.0.0 is built: Incoming on shared libraries, plus the explosions and fires mods (borders:
`docs/design/modules.md`). Nothing publishes itself. The released 3.15.2 lives in `claude/release-3.15`: an urgent fix for its players goes
there (skill `release`) and to `main` if it has the same fault.

## How we work
Like an experienced modding team: Artem sets goals as a player, we decide how and finish the job. Rules are principles with their reasons;
use judgment where they do not fit, and fix a rule that forces pointless work in the same PR.

**A change of a part is judged by the whole,** against the goal and against what was before; what it broke beside it is not accepted: the parts are
connected, and a neighbour found broken at the end costs the most. The whole is seen by tests for code and behaviour, by a measured run for
speed, by the cycle of skill `look` for a picture, a sound, the interface and motion. A small change with a plain outcome needs no cycle.

**No needless caution** (Artem's word). A check, a limit or a ban has to cost less than the mistake it guards against; "what if" is no reason. A mistake that is easy
to see and undo is mended when it happens. A limit in code is set by a measurement. Careful only with what cannot be undone: players' worlds, deleting, publishing, access, Artem's name.

**The loop.** The game runs from the sources and stays open; a change goes into it and is looked at within seconds.
```sh
cd mod && ./gradlew runClient -PhotSwap -PquickPlay=<save>   # by hand; edited classes: the IDE's "reload changed classes"
tools/dev_client.sh start <save>                              # the same without a screen: a real map; then cmd, shot, swap, again, probe
tools/sandbox.sh start                                        # the same on flat ground with scenes: shot a 'blast drone' --at 0.5,2
```
Code: hot swap. Textures, models, sounds, shaders: F3+T. Recipes, loot, tags: `/reload` (`swap` does all three). Mixins, registrations, static
initializers: restart, half a minute. Details: skill `client-runs`; scenes: skill `sandbox`. No jar is built to try a change; the finished
jar is started in an ordinary game once, before a release.

**Checks fit the change.**
```sh
cd mod && ./gradlew --daemon build                            # no warnings, unit tests; never `gradlew --stop` (other sessions' daemons)
cd mod && ./gradlew runGameTestServer -PgametestOnly=<regex>  # behaviour in a loaded game: the touched area
cd mod && ./gradlew runScenarioSweep                          # flight; runScenarioRecord records a new baseline, explained in the PR
```
- In a cloud session, once before the first build: `mkdir -p ~/.gradle && echo noRecompile=1 >> ~/.gradle/gradle.properties`. It takes one minute then, not five;
  Minecraft's sources are not there to read.
- What a player sees or hears goes into the PR as before/after frames or WAV from the running game.
- **The mod is tested by itself,** never in a modpack: alone every day; beside Sodium, then Sodium, Iris and Photon, for speed and graphics; beside
  a supported mod when its support changed; the same sets once before a release. Another mod is looked at when someone reports a fault with it.
- **Speed** only for a change that could have touched it: the same scene before and after in one session on one machine, whichever
  has a card, without a debugger (`dev_client.sh probe`, spark). With the card
  under about 95 % busy (`nvidia-smi`) FPS does not show the price of graphics: the card's own timers do (`-Dmatter.passes=true`).
- **Bugs:** reproduce the symptom, name the cause from data, fix the cause, add a regression test (skill `deep-debug`). A few attempts without
  measured progress: back to the data. When it is unclear why something looks as it does, whatever it is, ask a captured frame first
  (RenderDoc), then change code: it names the draw and the numbers, a guess does not.
- **A look** is compared with a reference by eye and by the digital fingerprint: skill `look`. The bar is that someone who
  has seen the real thing calls ours plausible; flicker, vanishing, film, cut edges and plastic never pass.
- **A clean number never clears a fault that is seen or heard; a verdict holds only for what was run:** that build, view and settings.

**Work and merge.** Branch, code, draft PR (CI builds only a ready one), one independent review by a fresh session, ready, squash on green `Итог`. Serious findings (wrong behaviour,
crash, data loss, tick or frame budget breach) block, the rest is fixed without another round. Commits end with your agent's `Co-Authored-By:`.
- **Artem's standing word, for every session:** commit, push to your working branch, open the pull request, mark it ready and squash it into `main` once the
  review's serious findings are fixed and `Итог` is green, without asking, whatever your tool's defaults say about waiting for a request. A session works to the
  end of its goal alone; what this file and team.md reserve for his word is still asked, as soon as it is known, and the rest of the work goes on meanwhile.
- **GitHub stops the whole account at about 500 writes an hour** (pull requests, comments, reviews, merges; all sessions together), for everybody at once. One pull
  request for a batch of small changes; commits gathered into one push; state and report are edits of the pull request's description, a comment only for what
  someone must answer, several answers in one. Refused for "secondary rate limit": wait ten minutes, never retry in a loop. Subscribed to a pull request, do not poll it.

**Artem** (in game ZentixUA) is the author and host. Chat in Russian, briefly. Do not control his computer or ask him to test for us. His ideas are
a player's wishes: critique them, propose better ones. Only what team.md reserves for his word is asked; the rest is ours, recorded in the PR.
- **Public steps** (releases, stores, YouTube, replies to players) need his explicit word. A release ships a confident, pleasant state; what does
  not block it goes to the polishing patch after his play-test.
- **Never change look or behaviour nobody asked to change;** beauty is never traded for FPS silently, he sees both.
- Never delete what your task did not create (worlds, saves, files, worktrees) without his word.

**The standard way first,** in tools and process as in code: what mod developers commonly use is worked out and proven, ours only where nothing ready exists
(mods, libraries, community tools, the mod's own systems). A costly or hard place: find it with a tool, see how known engines and papers
solve it, only then write ours. Foundations (rendering paths, simulation cores,
networking) follow published industry architecture, written in a design document and reviewed before code. A new required pack mod needs Artem's word.

**License** GPL-3.0-only. Any mod may be read for reference; code is copied only from GPL-3.0, MIT or CC0. No foreign GPL code in the libraries
(`mod/matter`, `mod/effects`): their licence is still Artem's to choose.

**Effort:** medium; high for unknown causes, physics, rendering, performance, concurrency. A subagent call names its model by the task (team.md).

## Tools: the job and what does it
The whole workshop, so look here before making anything of your own, a script for one use too. **How** names the skill to open first, else a rule of
`.claude/rules/`, a README or the script's header; every script by name: `.claude/rules/tools.md`. A new tool enters its row or `tools.md` in the PR that adds it, a removed one leaves with it.

| The job | The tool | How |
|---|---|---|
| Try any change in the running game | dev client on a real map: `tools/dev_client.sh`, by hand `runClient -PhotSwap` | `client-runs` |
| See or hear one effect: frames, clip, sound at exact seconds | sandbox on flat ground: `tools/sandbox.sh`; a library's part without Incoming: its scenes `lab …` | `sandbox` |
| Smoke, dust, haze, mushroom: many quick trials without the game; smoke missing or jumping | smoke lab: `tools/matter_lab/run.sh`; hard cases in the game: `tools/matter_scenes/` | `smoke-lab` |
| Judge a look, a motion or a sound, find what differs from the reference or from before | fingerprint: `tools/fingerprint.py`; motion and repetition: `tools/clip_metrics.py`; sound near, far, on small speakers: `tools/audition_sounds.py`; a blast that is heard as a blow: `tools/sound_judge/` | `look` |
| Why this pixel, spot, hole or flicker | a captured frame asked in numbers, RenderDoc: `tools/renderdoc.sh` | `deep-debug` |
| Which pass is slow on the card and what holds it | Nsight: `tools/nsight.sh`; without a card, registers: `tools/matter_lab/registers.py` | `deep-debug`, `smoke-lab` |
| FPS, long frames | `tools/dev_client.sh probe` | `client-runs` |
| What each system costs the client, in every kind of scene, before and after | `tools/client_bench.sh` | header |
| Lag, freezes, a busy thread | spark, JFR | `deep-debug` |
| What each system costs the server, by scenes or in a recording of a real game | `tools/server_bench.py` | header |
| Who holds the memory, a leak | Eclipse Memory Analyzer: `tools/heap.sh` | `deep-debug` |
| What happened in a player's game | log: `tools/logscan.py`; Flashback replay as tables: `tools/replayscan/`; a copy of the pack: `tools/prod_client.py` | `deep-debug`; its README; `rigs.md` |
| A long frame inside one GL call; what a change of the window's size makes anew | `tools/gl_calls/run.sh` | header |
| The window stands still, each frame waits seconds in the swap, the card idle (Linux) | `tools/swap_watch/run.sh` | header |
| Right here, wrong on another driver: memory read unwritten | `tools/gl_rubbish/run.sh` | header |
| Shaders on AMD, on macOS's limits, one term alone, without a game | `tools/amd_shader_check.py`, `tools/shader_samplers_gl.py`, `tools/*_gl.py` | `tools.md` |
| Behaviour and laws, a regression test | GameTest, unit tests, the flight sweep (`runScenarioSweep`) | `gametest.md`, `unit-tests.md` |
| What bursts, falls, fires and craft do to whole scenes, against bands and against today; an hour of play | `tools/exam.py` | header |
| Several players, joining and leaving | `tools/mp_scenario.sh` | `client-runs` |
| What each player's line carries after a nuke or in a raid, slow internet; a portal during a raid | `tools/line.py`; `tools/portal.py` | header |
| A missile jerks, stops or is gone in flight | `tools/flown.py` | header |
| A server over hours of play: heap, ticks, chunks, saved data | `tools/soak.py`; the engine of consequences over hours, ends and dimensions: `tools/laws_lived.py` | header |
| A nuke's ruins block by block; an old world, a clean installation | `tools/nuke_survey.py`; `tools/old_world.py`, `tools/clean_install.py` | header; `release` |
| Make textures, models, interface, sounds | `tools/gen_*.py`, `tools/build_sounds.py`; never edited by hand | `tools.md` |
| Film: clips, page media, guide pictures, trailer; check a clip before it is shown | `tools/clips/`, `tools/media/`, `tools/guide_images.sh`, `tools/trailer/`; `tools/clip_check.py` | their README, `trailer.md`, `rigs.md` |
| Scenes, films and FPS on a rented card, several at once | skill `rented-gpu` with `tools/rented_box.sh` | header |
| A long or heavy job on Artem's laptop, its card's queue | `tools/laptop_job.sh`, `tools/gpu_lease.sh` | `rigs.md` |
| Wait for a PR's checks; check these instructions after a change | `tools/pr_ci.sh`; `tools/check_knowledge.py` | `tools.md` |
| Publish a version, on Artem's word | the release workflow | `release` |
| Give a task to another account; game servers | skills `delegate`, `game-servers`, where the session lists them | team.md |

## Writing
- Everything in the repository is English; Russian as well, in the same PR, for what players read: README, `docs/guide`, release notes, store pages
  (`docs/store/listing.md`), interface. A player-visible change updates the guide.
- Public text is plain and checked against code; no emoji, advertising or filler. Weapons by real names (Shahed-136, Lancet, Grad; «Шахед-136»,
  «Ланцет», «Град»), never "Shahed-style". A strike's outcome is told as what the game does (blocks break, mobs and players take damage).
- Texts state the current state, no history (exceptions: `docs/releases/`, `legacy/`).
- **Few and short instructions.** A fact has one home and is rewritten there, never appended elsewhere: session-wide rules here; an area's structure and
  pitfalls in `.claude/rules/<area>.md` (open the rule whose `paths:` covers a file before editing it); procedures in `.claude/skills`; team and
  operations in open-skies-friends `.claude/rules/team.md`. What a capable developer does anyway, or the code already says, is not written.

## Layout
`mod/` (ModDevGradle 2, NeoForge 21.1.264, Parchment, Java 21): `src/main` the mod, `matter/` and `effects/` the libraries (nested jars:
`libraries.md`), `laws/` the engine of consequences (pure Java, in the effects jar: `laws.md`), `explosions/` and `fires/` the mods over them, `sandbox/` (knows no mod), `src/strikeLab` our strikes in the engine's lab,
`src/devtest` GameTest, scenarios and the hands of the dev client (not in the jar), `src/test` unit tests, `run/` launch folders (ignored).
Other mods in runs are Gradle dependencies (`otherMods` in `build.gradle`). Artem's playing instance is never changed. Scripts, CI: `tools.md`.
Python with numpy and the like runs as `uv run tools/<script>.py`. Versions: release `X.Y.Z`, then `X.Y.Z-dev`, tests `X.Y.Z-rc.N`, with `+<commit>`;
network version = mod version.

## Architecture (`ua.zentix.incoming`)
Packages: `strike/` orders/launch, `entity/`/`guidance/` flight, `warhead/` explosion, `nuclear/` (design and
deviations: docs/DESIGN-nuke.md), `defense/` air defense, `launcher/`, `grid/` blackout, `sound/`, `client/`, `work/`
tick budget.
- Weapon-specific numbers belong in `WeaponSpec` (`WeaponType.spec()`). `WeaponType.id` is the enum ordinal sent to
  clients: append new weapons only; remote/binocular order is `WeaponType.menu()`.
- `net/ClientHooks` is client-implemented: the server never loads client classes. All Sable interaction goes through
  the base library's `Craft`; mixins live in `mixin/<mod or area>/`.
- All ground heights through `util/Terrain`, never `getBaseHeight`/`getSeaLevel` elsewhere.
- Unsaved server state lives in non-persistent NeoForge world/player attachments, never statics (statics survive
  single-player world changes).
- `sound/`: Minecraft-free projectile sound shared by server and client; audible reach `strike/Hearing`.
- New `/incoming` commands or syntax also update Almighty's notes `data/incoming/almighty/notes/strikes.md`. Munition
  recipes use Create with a vanilla fallback via `neoforge:mod_loaded`.
- Units: block = meter; speeds in blocks/tick (per weapon: `entity.md`; g = 0.0245 blocks/tick²; sound 17.15
  blocks/tick). Shared world air: `ua.zentix.base.api.Air`. Nuclear model in meters/seconds/kilotons, converted by `Detonation` with
  `effects_scale`. World clock `WorldClock`: 1000 ticks = 1 hour of the day.
- **Never read unloaded chunks from tick:** `getBlockState`, `clip`, vanilla `explode`, even
  `TicketController.forceChunk` load synchronously and stall the server for seconds; `hasChunk`/`isLoaded` include
  still-loading chunks. Check readiness (`getChunkNow`) through `util/Terrain` (`server-chunks.md`); nuclear loads use
  background vanilla `TicketType` (`NuclearTickets`).
- `Locale.ROOT` for command numbers (Artem's Russian locale prints a decimal comma).
- Test clients never reach Artem's screen or speakers: `tools/nested_kwin.sh --virtual` (cloud: `xvfb-run`), audio to
  file (`rigs.md`).

## Vision and concept
Real weapons under real names in the Minecraft world. A strike, from launch to the last dust cloud, looks and sounds
like the best real footage, and the world remembers it.
- **The picture is the judge, reality is the frame.** Everything has a cause, place, time and size, and follows the
  same laws everywhere (wind, time, gravity; day/night, field/city, one strike or a hundred). Nothing appears finished:
  it originates where and when its cause acts. Inside that frame the picture decides.
- **Model no deeper than the screen shows.** Community tools, then a simple rule, then our own model; go deeper only
  when frames or numbers show the simpler one fails. Avoid both "childish" (finished objects at the wrong place or
  time, eyeballed numbers) and "excess" (cost invisible in game). Smoke and dust lifetimes and sizes come from real
  observation, not hidden heavy physics.
- **Presentation is free within plausibility:** light, colour, contrast, detail, motion, sound and camera may be
  strengthened toward the reference, marked `presentation:` in code; sizes and shapes serving the agreed look are the
  call of whoever owns the part, no question for Artem. Never add what reality lacks (fire on every block, smoke from nowhere, Hollywood craters, cartoon looks).
- **Reference:** the most trustworthy model of the phenomenon we can find: real footage as a rule, then plausible film VFX,
  a simulation or another mod, for comparison only (nuclear blast wave and haze: Silo S3E09,
  01:00:26–01:00:37).
- **Vanilla first:** the look is built without shaders; under a shader pack (Iris) every effect works and looks at
  least as good.
- **Beautiful and smooth for most players:** no fixed FPS target; frame cost buys what is seen, unseen cost is cut,
  each effect holds a frame-cost limit at any strike count; optimize what is visibly slow, by measurement. Target the
  majority of players' hardware, not every machine, where "everyone" would hold the picture back; macOS support is
  not required.
- **No limits of our own making.** The hardware is the limit: any technique and all the resources of the server and of the
  player's machine are open when they give a result that is seen or felt. The cost is known by measurement, not guessed;
  "players would not like it" without a number is no reason to hold back. On weaker hardware the mod takes less by itself.
- **Steady frames before record ones,** for one missile as for a raid or the nuke: a steady 50 FPS is better than 90 with
  hitches.
- **What is known ahead is prepared ahead,** little by little (a missile in flight: its target area); what is not known
  goes through the same code at once.
- **One task, one solution:** no second way to do the same thing while the first can be tuned. For what is seen:
  fix the producing model, not its output; no glue or look patches on top of a law. A handoff between models is a
  crossfade; no condition returns to an older model without Artem's agreement.
- **Every weapon, the nuke included,** has a realistic launch, flight and impact; effects at the target follow the
  weapon's published specs and physical laws; numbers come from `WeaponSpec` or a sourced law, missing data marked
  `(est.)`.
- **Flight and air defense** use our own plausible game model (shared class laws, game numbers marked "not physical",
  `entity.md`); the trajectory follows from the airframe (speeds, load limits, roll rate), one law for every manoeuvre.
- **Settings** configure causes, never consequences: world rules, map scale (`scale_preset` `GAME` default, `REAL`,
  `CUSTOM`), performance, convenience (`settings.md`). Not done by design: damage sliders, a small "game-size" nuke
  default, smoke or fire shorter than its law.
- **Time** (`docs/design/time.md`): what a strike puts into the air lives in real time; what stays on the ground (fires,
  contamination, blackouts, injuries) runs real during the show, then at the world's rate (`base/api/WorldClock`).
- **Physics deviations** only by preset scale, Artem's decision or a presentation call; each marked "not physical" in
  code and in the guide's deviation list.

## Mod boundaries and compatibility
- **Three levels: mods, the engine, the game** (`docs/design/laws/foundation.md`). A mod names a cause, the one engine (laws, scene, base, bridge) works out the consequences, the
  game keeps the blocks. Incoming is the mod with the weapons; the engine is built as shared libraries (`docs/design/modules.md`).
- **Each mod changes only what a player installs it for.** Incoming: its own weapons and mechanics (strikes and
  aftermath, blackout, mod wind, nuclear mob panic). The explosions mod: every ordinary explosion of the game, other
  mods' included, with a list of exceptions. The fires mod: all fire. A library changes nothing until it is called and
  never looks for installed mods, so nobody's world changes by surprise.
- **Fire lit by a strike** burns by the fires library, smoke and heat included. Fire of any other origin stays the game's
  own unless the fires mod is installed.
- **A sandbox of simple laws.** We write laws, never scenarios: a scenario comes out of the laws meeting each other, so a
  case nobody planned is right too. A library has no weapon words and no special case for one effect: a case that needs one shows a
  wrong law, and the law is fixed.
- **Proven on strikes first:** a new part becomes good on strikes in Incoming before it ships as a mod of its own.
- Compatibility through loader channels (NeoForge events, tags, data maps, configs, vanilla identity). Integrations are
  optional `compat/` modules, loaded only with that mod: its open interface where it has one, else reflection or a narrow
  mixin with its reason, made so that after that mod's update the game runs on without our part. Mixins into the game
  itself follow the same rule. Never disable other mods' mechanics; only the explosions and fires mods take over what is
  theirs by name.
- A conflicting mod: its settings or the pack's choice first; its bug goes to its author; a crash without API gets a
  narrow guard with its reason; a fundamental incompatibility is declared in `mods.toml`.

Supported mods: Create 6.0.10, Create Aeronautics 1.3.3 with Sable 2.0.6 (craft are sub-levels with blocks in a distant "plot"), Sodium, Iris with shader
packs, Voxy (through Roxy) with LOD Server Support, Distant Horizons, Flashback. Server and clients both need the jar.

## `.claude/rules/` files
Each names its files in `paths:`; open the one that covers what you edit.
- Work and tools: `tools.md`, `rigs.md` (Artem's laptop, isolation, a copy of a player's pack), `client-scenario.md` (client pitfalls, page media),
  `gametest.md`, `unit-tests.md`, `trailer.md`, `libraries.md`.
- Strikes: `strike.md`, `entity.md` (flight), `warhead.md`, `defense.md`, `launcher.md`, `sides.md`, `claims.md`, `progress.md`, `settings.md`, `work.md`
  (tick budget).
- Nuclear: `nuclear.md` (server), `nuclear-client.md`, `nuclear-world.md` (ruins, zone behind the wave), `nuclear-flash.md`, `nuclear-shadows.md`, `nuclear-settle.md`, `ground-tremor.md`, `ruins-ahead.md`, `wave-falls.md`, `fallout.md`,
  `grid.md` (blackout).
- What breaks and burns: `blast.md`, `destruction.md`, `falls-drawn.md`, `fire.md`, `laws.md` (the engine that is to take their place), `laws-world.md` (it in the game).
- World and neighbours: `server-chunks.md`, `sable.md`, `dh.md`, `voxy.md`, `replay.md`.
- Picture: `client.md`, `client-fx.md`, `client-fx-passes.md`, `client-views.md`, `client-bloom.md`, `client-heat.md`, `client-plume.md`, `client-blast-fx.md`,
  `client-blast-cloud.md`, `client-smoke.md`, `client-tubes.md`, `matter.md` (smoke, dust, haze), `matter-time.md`, `matter-picture.md`, `matter-bricks.md`, `matter-blocks.md`, `client-glsl.md`, `client-models.md`.
- Sound: `client-sound.md`, `client-sound-blast.md`, `client-sound-assets.md`, `client-hearing.md`.
