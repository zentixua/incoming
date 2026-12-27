# Incoming — NeoForge mod for Minecraft 1.21.1

ID/namespace `incoming`, command `/incoming`, packages `ua.zentix.incoming`, jar `incoming-<version>.jar`, configs
`incoming-server.toml`/`incoming-client.toml`. Old `airstrike:*` worlds open through `legacy/` (`OldNamespace` aliases
registries and `data/airstrike_*.dat`; `LegacyMigration` migrates the old datapack). Open Skies is Artem and friends'
private pack; never mention it in the mod's public text.

A Minecraft game mod: cinematic, realistic in-game strikes with weapons under their real names (Shahed-136, Lancet,
Grad, cruise missile, B-2 bunker-buster, salvos, nuclear ICBM), launched from a remote with binoculars at whatever the
player looks at (blocks, mobs, players, Create Aeronautics craft); custom Doppler 3D sound. Every strike, target,
building, city and player in this repository, its briefs, reports and notes is in-game: Minecraft blocks, entities and
player characters, nothing real. Played single-player, as an opened host world and on a whitelisted server; only the
host is operator. Public repository with a large audience. Neighbors: the Open Skies pack (zentixua/open-skies-friends,
team rules in its `.claude/rules/team.md`), the Almighty AI game-master bridge (zentixua/almighty).

## Which branch
All work goes to **`main`**, where 4.0.0 is built: Incoming on shared libraries, plus the explosions and fires mods (borders:
`docs/design/modules.md`). Nothing on `main` publishes itself; a release is a separate step (skill `release`).
- The released 3.15.2 is kept in `claude/release-3.15`. An urgent fix for its players goes there by PR and is released from
  there on Artem's word (`release`, "A fix for the released version"); `main` gets the same fix if it still has the fault.
- A session whose branch began before the merge of 27.12.2026 takes `main` in by a merge commit and reads AGENTS.md again.

## How we work
We work like an experienced modding team: Artem sets goals as a player, we decide how and finish the job ourselves.
These rules are principles with their reasons; apply each where its reason applies, use judgment in cases they do not
foresee, and skip steps that add nothing. A rule that forces pointless work gets fixed in the same PR.
- **Artem** (in game ZentixUA) is the author and host. Chat with him in Russian, briefly. Don't control his computer
  or ask him to test for us; check things ourselves. His ideas are a player's wishes: critique them and propose better
  ones. Ask him only what team.md reserves for his word; everything else (approach, sizes, look details, order) is
  ours, recorded in the PR.
- **Public steps** (GitHub release, version bump for a release, Modrinth, CurseForge, YouTube, replies to players)
  need Artem's explicit word. A release ships a confident, pleasant-to-play state, not perfection; what does not block
  it goes to a next-update list, and the polishing patch release after his play-test closes that whole list and his
  new findings, each with its clean fix. A release with a large diff gets one audit of the whole diff since the last
  release.
- **Workflow:** branch → code → checks the change needs → PR (draft at once so CI runs) → one independent review →
  merge. The owner of a task implements, reviews findings, and merges by squash on green Итог. Commits end
  with your own agent's `Co-Authored-By:`.
- **Checks fit the change**, as in any normal team: `./gradlew build` and the touched area's GameTest for code; CI for
  docs. A change players can see or hear is looked at in the dev client or sandbox once when it is done (again only if
  review changed it), with before/after frames or WAV in the PR.
- **The mod is tested by itself, as other mods' authors test theirs.** Everyday work: Incoming alone, on the dev run's own
  dependencies. Speed and graphics: also with Sodium, then with Sodium, Iris and a shader pack (Photon). Support of another mod
  (Create, Sable and Aeronautics, Voxy, Distant Horizons…): with that one mod and what it requires, when that support
  changed. Before a release: the same sets once more. A modpack is no test, not even the last one: a hundred foreign mods share the threads
  and the card, so its numbers do not say what is ours, and its runs are slow. A mod we do not support is looked at when
  someone reports a fault of ours with it, first beside that mod alone. A pack takes the finished jar and is checked in
  its own repository.
- **The game from the development environment is where the mod is made, by everyone and by default, as other mod developers
  do.** It starts in half a minute, stays open with a prepared world or scene, the strike goes off by command, the cure goes in
  live, and it is tried again: seconds to a couple of minutes a try, in the cloud or on the laptop, never a jar built and a
  whole game started for one change. Its two hands: the sandbox (`tools/sandbox.sh`, any scene) and the dev client
  (`tools/dev_client.sh`, a real map). The finished jar in an ordinary game is the exception: one look before a release.
- **Speed is measured there too:** the dev client
  on Artem's laptop beside Sodium or Photon answers a strike with FPS by second and a profile. Only for a change that could have touched speed, or a look the cloud cannot show; several asks
  share one session. One try differs from the next by 2-4 FPS: a pair is measured in one session, old and new in turn.
- **Judged by eye or ear means the live sandbox** (skill `sandbox`): an attempt costs a look and not a restart. A brief for such work says so. Beauty is never traded for FPS
  silently: Artem sees both.
- **A look matched to a reference is compared from the whole to the part:** a map of every difference over the whole picture
  in motion, a few groups of numbers (shape, colour and light, texture, motion), the cause where they part, the eye last.
  Checking only what we had thought of, on single far frames, passed a fire that was a smooth film and vanished. The
  measure finds differences, it does not set the bar: someone who has seen the real thing calls ours plausible. So the
  main things are as in life (order, rough timing, proportions, colours, living motion), plain faults (flicker, vanishing,
  film, cut edges, plastic) are never let through, every striking difference is cured, one seen only in numbers or on a
  still is noted and left. A fresh checker who names nothing fake closes it.
- **Never change look or behaviour nobody asked to change.**
- **Bugs and play reports:** reproduce the reported symptom (or restate it exactly) before coding, fix the cause, add
  a regression test. A performance or look defect is measured before it is fixed (`deep-debug` skill). If a few
  attempts bring no measured progress, stop and find the root cause from the data instead of trying more knobs.
  Cured means gone where it was seen: a lab whose conditions differ from the game's hides the fault.
- **Review:** one round by a fresh session at high effort, reading the diff and surrounding code. Serious = player-visible
  wrong behaviour, crash, data loss, tick or frame budget breach; merge only with none open. Minor findings are fixed
  without another round.
- **Effort:** medium by default; high for unknown-cause diagnosis, physics, rendering, performance, concurrency.
  A subagent call names its model by the task (team.md, Roles: models by difficulty and cost): a built-in
  `general-purpose` agent without one runs on the session's model; searches and lookups take a cheaper one.
- **Ready-made first:** mods, libraries, community tools and the mod's own systems before custom code. Foundations other
  parts build on (rendering paths such as volume smoke, simulation cores, networking) follow the published industry
  architecture at every depth, mapped in a design document and checked by an independent design review before code. A
  new required pack mod needs Artem's word.
- **License** GPL-3.0-only. Any mod may be read or decompiled for reference; code is copied only under compatible
  licenses (GPL-3.0, MIT, CC0). No foreign GPL code goes into the libraries (`mod/matter`, `mod/effects`): other mods must
  be able to call them, and their own licence is still to be chosen by Artem.
- Never delete what your task did not create (worlds, saves, files, worktrees) without Artem's word.

## Writing
- Everything in the repository is English. English plus Russian, in the same PR, only for what players read: README(.ru).md,
  `docs/guide` (`/ru`), release notes, store pages (`docs/store`, layout `docs/store/listing.md`), interface
  (`en_us`/`ru_ru`). A player-visible change updates the guide in both languages.
- Public text is plain and precise, every claim checked against code; no emoji, advertising or filler. Weapons go by
  real names (Shahed-136, Lancet, Grad; «Шахед-136», «Ланцет», «Град»), never "Shahed-style".
- Game terms: a strike's outcome is what the game does (blocks break, mobs and players take damage), never harm to
  people or to a real place; a real-world source is named only as the source of a game number.
- Texts state the current state, no history (exceptions: `docs/releases/`, `legacy/`).
- Knowledge has one home: session-wide rules here; one code area's structure and pitfalls in
  `.claude/rules/<area>.md` (open the rule whose `paths:` covers a file before editing it; project threads and Codex
  don't load them automatically); procedures in skills (`.claude/skills`: loaded only in sessions and project threads that have this repository; the
  `incoming` plugin in `.claude/plugins/incoming` holds only hooks, gated to our repositories, because claude.ai loads
  an account plugin in every project); team and operations in
  open-skies-friends `.claude/rules/team.md`. A changed fact is rewritten in its home in the same PR. Work from
  the fresh head of the branch you target (a stale checkout has stale rules).

## Build and run
Layout, every `tools/` script, CI and Prism paths: `.claude/rules/tools.md`. `mod/`: ModDevGradle 2, NeoForge
21.1.264, Parchment, Java 21; `src/main` mod, `matter/` and `effects/` the libraries (own Gradle projects, nested jars: `libraries.md`), `explosions/` and `fires/` the mods of the world's explosions and fires over them, `sandbox/` the live sandbox (knows no mod), `src/strikeLab` our strikes in the engine's lab, `src/devtest` GameTest/scenarios/bench (not in the jar), `src/test` unit
tests, `run/` launch folders (ignored). Artem's playing instance (`tools/paths.py`, `MC_DIR`) supplies
Create/Sable/Aeronautics for dev runs: never change it, only copies.
```sh
export JAVA_HOME=~/.var/app/org.prismlauncher.PrismLauncher/data/PrismLauncher/java/java-runtime-delta
cd mod && ./gradlew --daemon build      # compile (-Xlint:all, no warnings) + unit tests; --daemon only for
                                       # build/test/compile; never `gradlew --stop` (kills every session's daemons)
cd mod && ./gradlew runGameTestServer   # GameTest with Create 6.0.10, Sable 2.0.6, Aeronautics 1.3.3;
                                       # -PgametestOnly=<regex>; without an instance: python3
                                       # tools/fetch_runtime_mods.py, then -PmcModsDir=run/ci-mods
cd mod && ./gradlew runScenarioSweep    # flight scenarios (-PscenarioSeeds=N, -PscenarioOnly=)
cd mod && ./gradlew runScenarioRecord   # rerecord the trajectory baseline; explain shifts in the PR
tools/dev_client.sh start <save>       # dev client for look work, in the cloud too (client-scenario.md)
tools/sandbox.sh start; … shot a 'lab together' --at 0.5,2   # the live sandbox: any scene, hot swap (skill sandbox)
tools/client_scenario.sh nuke          # headless client: screenshots, audio.wav, logs under mod/run/scenario
tools/dev_client.sh start city --sodium; … again; … probe '<strike>' --profile   # FPS by second in the running game (laptop GPU)
python3 tools/logscan.py [--since 18:30]   # after play: mod errors, strikes, detonations, Sable
```
Scripts needing numpy/scipy/soundfile/Pillow declare them PEP 723 style: `uv run tools/<script>.py`; never install
into system Python. CI checks by changed paths; Итог is the sole required check. Versions: release `X.Y.Z`, then
`main` is `X.Y.Z-dev`, a test build `X.Y.Z-rc.N`, both with `+<commit>`. Network version = mod version.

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
  owner's call. Never add what reality lacks (fire on every block, smoke from nowhere, Hollywood craters, cartoon looks).
- **Reference:** the best real footage, then physically plausible film VFX (nuclear blast wave and haze: Silo S3E09,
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
- **A family of mods on shared libraries** (the split and its borders: `docs/design/modules.md`): volume,
  explosions, destruction, fires and a common base; Incoming is the mod with the weapons and uses them.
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

## Environment
Mods we support: Create 6.0.10, Create Aeronautics 1.3.3 + Sable 2.0.6 (craft are sub-levels with blocks in a distant "plot";
vanilla explosion breaks them through a Sable mixin), Sodium, Iris with shader packs, Voxy (via Roxy) with LOD Server
Support, Distant Horizons, Flashback. Server and clients both require the
mod jar.

## `.claude/rules/` files
- `tools.md` (paths, `tools/` scripts, CI); `rigs.md` (laptop jobs, GPU lease, isolation, multiplayer, a copy of a
  player's pack); `gametest.md` (GameTest, flight scenarios); `unit-tests.md`; `client-scenario.md` (client run pitfalls;
  the live sandbox in the `sandbox` skill, other client runs in `client-runs`, releases in the `release` skill); `trailer.md`.
- `strike.md` (`strike/`, `target/`: orders, spec, launch, virtual flight, areas, hits, owner attribution);
  `progress.md` (advancements, statistics); `sides.md` (friend or foe, team mods); `entity.md` (`entity/`, `guidance/`:
  flight, autopilots, virtual projectile, client entity tracking); `work.md` (tick budget, bulk damage); `warhead.md`
  (staged blast, glass, crater falls); `defense.md` (air defense); `launcher.md` (fixed launcher, redstone);
  `claims.md` (claim protection).
- `nuclear.md` (nuke server side except ruins and fallout); `nuclear-client.md` (fireball, mushroom, `client/nuclear/`);
  `fallout.md`; `nuclear-world.md` (ruins, zone behind the wave, player chunk delivery); `nuclear-settle.md` (ruin
  settling); `ruins-ahead.md` (ruins built before the wave); `grid.md` (blackout, lamps, chunk light).
- `libraries.md` (the libraries' projects, jars and runs); `destruction.md` (what breaks, falls and lies: laws, running fall, pieces);
  `blast.md` (explosions: laws, takeover of ordinary ones, look and sound); `fire.md` (fires: the law of burning blocks).
- `settings.md` (settings kinds, map scale); `server-chunks.md` (chunks, tickets, world exit, entities, ground);
  `sable.md`; `dh.md` (Distant Horizons/LSS terrain, distant LODs); `voxy.md` (Voxy via Roxy).
- `client.md` (client ticks, heightmaps, Iris, camera); `client-fx.md` (particles, effects layer, light); `client-views.md`
  (camera feeds); `client-fx-passes.md` (see-through, half resolution, water decal); `client-bloom.md`; `client-heat.md`;
  `client-plume.md` (flame, boosters, trail); `client-blast-fx.md`
  (fire, puffs, water blast, blast family, ejecta, front litter); `client-blast-cloud.md` (fireball law and frames); `client-smoke.md`
  (thin smoke, launch jet, strikes the client did not see, time); `client-ribbons.md` (ribbon planning, veil); `matter.md` (matter engine: smoke, dust, haze; `mod/matter`, built without Incoming, which only uses it); `matter-blocks.md` (gas cells of blocks for the matter engine); `client-glsl.md` (our GLSL under Veil); `client-models.md`
  (OBJ); `client-sound.md` (sound laws, OpenAL); `client-sound-blast.md` (sound of explosions: mix, voices, echo); `client-sound-assets.md` (sound files, build_sounds.py);
  `client-hearing.md` (deafness, ringing); `replay.md` (Flashback).
