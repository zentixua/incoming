---
paths:
  - "mod/src/devtest/java/ua/zentix/incoming/gametest/**"
  - "mod/src/devtest/java/ua/zentix/incoming/compat/**"
  - "mod/src/devtest/java/ua/zentix/incoming/entity/**"
  - "mod/src/devtest/java/ua/zentix/incoming/nuclear/**"
  - "mod/src/devtest/java/ua/zentix/incoming/warhead/**"
  - "mod/src/devtest/java/ua/zentix/incoming/work/**"
  - "mod/src/devtest/resources/**"
  - "mod/scripts/gen_test_structures.py"
---

# GameTest and flight scenarios

Unit tests (`mod/src/test`): `unit-tests.md`.

## Running
- `runGameTestServer` says BUILD SUCCESSFUL even when mod loading failed: read the log for "All N required tests
  passed". S2C and C2S payloads may not share an id (loading fails); `PayloadIdsTest` checks uniqueness.
- Subset: `-PgametestOnly='<batch regex>'` (`GameTestShards.only`, combines with `-PgametestShard`). Nuclear ground
  traces: batch `nuke_scorch`.
- A flake's rate: `-PgametestOnly=… -PgametestRepeat=N` runs each selected batch N times in one server (copies are
  batches `<batch>#k` on fresh platforms); grep `failed at` in the log.
- CI runs six shards (`-PgametestShard=i/n`, `GameTestShards`): a batch stays in one shard, balanced by
  `gametest-durations.json` (refresh with `tools/gametest_durations.py` when durations drift). A red in one shard only
  usually means order, neighbours or a cold JVM; adding a batch reshuffles shards, so it surfaces on unrelated PRs.
  Reproduce with the same `-PgametestShard=i/6` on `origin/main` (deterministic split), run the batch alone a few times,
  name the shared state by number; never skip the test. Level-wide ledgers are such state (256 earlier clouds filled a
  joiner's capped list: `strike_clouds_join`, `StrikeClouds.clearForTest`).
- CI runs without Lithium; `-PwithLithium` adds it. A change to the ticker-removal mixin reruns `be_ticker_.*` with it
  (Lithium wraps `shouldTickBlocksAt` in the same method).
- LSS: `./gradlew runGameTestServer -PwithLss '-PgametestOnly=lss_.*'`; `-PlssTestVersion=<Modrinth version ID>` tests
  another runtime; the flag sets `lss.test.integratedServer=true`. SQLite and the 200-tick broadcaster run in wall time:
  run at game pace, wait for real receipts/rows, never a fixed sleep. A no-op store-policy receipt fences queued deletes
  before a test deposits replacement bytes.
- Optional mods (LSS, Sable beyond `SubLevelAccess`, Create, Aeronautics): every call into them sits in an unannotated
  nested class loaded only after the test found the mod (`CraftLauncherGameTests.Physics`,
  `DisplayLinkGameTests.Board`). NeoForge loads every `@GameTestHolder` (dev clients too) and the verifier loads every
  type passed, even in lambdas: one direct call stops a client lacking the mod (`NoClassDefFoundError`). CI "Песочница"
  (`tools/sandbox.sh check`) starts the mod-alone client.

## Test world layout
- Without `skyAccess = true` a barrier ceiling covers the template (flight terrain); a barrier wall always surrounds it
  (projectiles from outside fly above it). Under the platform is an air layer: for `Collapse` the whole platform is an
  unsupported overhang, so nuclear tests fill it (`detonation`); the bomb fracture zone collapses a neighbour's floor.
- `StructureGridSpawner`: 8 platforms per row along +X (5-block gaps), rows along +Z (6-block gaps), placed at batch
  start and left. −X/−Z hold earlier batches' walls and structures; +X/+Z are empty. Tests run at random distant
  coordinates; each nuclear test has its own batch.
- A chunk a test builds on lies wholly inside its template (alignment varies; outside are the air layer and the stone
  start button at origin +1, 0, −2, which a wave knocks off: `farCopyForVoxyLeavesOutOnlyUntouchedSections`).
- The next row's platform stands ahead toward +Z: missile elevation reads terrain hundreds of blocks ahead
  (`Airframe.reliefLookahead`), so a far-reading test places the launcher above the grid (`StrikeGameTests.laneSite`,
  120 blocks above the runway) and builds relative to the rail.
- A roof hiding surroundings from launchers goes above the area's highest block (`StrikeGameTests.roofOver`), not
  relative to the shooter, and is removed afterward (it is above the next batch's clearing height); remove all test
  structures outside the platform (`afterTest`).
- Beyond the platform chunks are level 32 (blocks tick, entities do not), so falls at an area edge could hang:
  `CraterFalls` places them at once. Its areas live 10 s after an explosion and the next platform is 5 blocks away:
  area-limit checks tolerate a neighbouring open area.

## Time and pacing
- GameTest servers tick without pauses (~2000 ticks/s on CI; `waitUntilNextTick` only runs tasks); the mod counts waits
  in ticks (1200 = one game minute). A test waiting on background generation, vanilla light propagation
  (`nuke_eyes_shelter`) or ruin workers (0.5–1.3 s wall per 1 kt chunk, `chunkWithheldUntilRuins`) runs at game speed
  (`StrikeGameTests.gameSpeed`) or loads chunks synchronously (`level.getChunk`); else it passes locally, fails on CI.
  Assert on real light, not a tick delay or a hand-filled light array.
- Platform chunks load synchronously, neighbours in background: anything needed by a deadline stays in chunks whose
  neighbours are on the platform (x, z 16–47 of a 64×64 platform).
- A bench of work done between ticks (disk chunk decodes, `ChunkLoadPace`) installs `gametest/RealTicks`: the
  dedicated server's 20-tick schedule and its task running while waiting; without it the GameTest server's schedule
  runs minutes ahead and load pacing measures nothing (`RuinSettleScaleGameTests`).
- Never measure wall time on CI (shared runners stall): use counting clocks `WorkClock.counting` (1 unit = 1 ms) for
  queue budgets and wherever the result depends on how work splits across ticks.
- When the outcome depends on when background work lands, finish it every tick with `BackgroundSettle.settle` (zone and
  settlement layouts, chunk I/O, `RuinWorkers`, then `InstantChunks.settle`), counting clocks (shared and
  `usePreparationClockForTest`) and `work.OpenLoadPace`; its 60 s wall limit only catches hangs. At 50 ms/tick,
  `nuke_prep_border`'s plan readiness otherwise follows the runner.
- A conventional collapse solves on `Util.backgroundExecutor` in wall time (~0.1 s on CI) while an idle GameTest server
  runs 100 ticks in about a millisecond: a test whose tick deadline spans a collapse finishes the solve every tick
  (`StrikeSupport.awaitSolvesForTest`, `WorkGameTests.settleSolves`).
- Never assert a fixed tick latency for a wall-time-bounded burst: `dh_front` uses a separate per-preparation send clock
  (stationary: exact section deadline); `dh_front_budget` charges a full send budget per copy (one section per tick).
  Production stays `System.nanoTime`; both wait for completed async copies before arming the front.
- `nuke_send_hold` fills ruin-worker admission until the first post-wave send request hits the gate, then releases and
  checks scar and glass removal; cleanup releases the latch on failure too.
- `ServerTickRateManager.setFrozen` takes effect at the manager's next `tick()`: call `tickRateManager().tick()` after
  freezing and after unfreezing (`WorldClockGameTests.aFrozenServerStopsTheClock`). Day jumps are server-wide: clock
  tests have own batches and restore counters (`WorldClock.restoreJumpsForTest`).
- A stopped day keeps vanilla pace, so a nuclear outage cascade (≤ 512 blocks) darkens later platforms' lamps in
  seconds: tests asserting lamps/blocks unchanged start with `GridGameTests.quiet`
  (`RuleGameTests.arenaKeepsItsBlocks`).
- Light leases keep chunks after a fixture drops its ticket until committed light can be saved: assert partial
  conversion at ticket removal, not at unload (`grid_tower`). ScarQueue neighbour-handoff fixtures seed chunks with
  `LIGHT_REPAIRED`, else earlier batches' scars trigger legacy recovery that borrows neighbours. Disk-light and
  disk-settle fixtures (`RuinSettleGameTests`) give vanilla a bounded spare-time unload pass once the chunk is queued
  (`toDrop`/`pendingUnloads`; the extra `ServerChunkCache.tick` also ages timed tickets), else pacing eats the deadline
  and the chunk never saves; never pass unconditional true while generation holders can revive (endless reenqueue).

## Global state
- Flight scale is server-wide: a scale-1 check sets it via `StrikeGameTests.flightScale` (CUSTOM, restored) in its own
  `flight_scale_*` batch. Tests mutating/restoring global config (e.g. delayed nuclear review: ops-only/cap) need
  separate batches (sharing one, a delayed review came back empty).
- Saving the server config (`/incoming rule`, `SERVER_SPEC.save()`) writes all in-memory values, other tests'
  temporaries too, into `run/gametest/config/incoming-server.toml`, and FML's watcher reloads it ~500 ms later,
  replacing everything (GameTest's `TestScale.realWaveOnStart` CUSTOM/wave 1.0 is memory-only): later nuclear tests get
  the wrong scale. Set rules in memory (`set()`, `RuleGameTests.setArena`); only `rule_command` proves the file:
  restores the bytes, waits 2 s of watcher quiet, resets all values (`RuleGameTests.Fence`).
- Datapack checks use `DataPackFixture` (world `datapacks/` + `/datapack enable` reload): `reloadResources` finishes in
  the call (2–4 s with Create) and swaps tags/data maps/recipes server-wide, so each has its own batch and unloads the
  pack before succeeding, on failure too. Recipes without Create: `RecipeTagsTest` against classpath tags
  (`RecipeContract`: four bulk materials as `c:` tags, counts pinned).
- A sequence step may throw only `GameTestAssertException`; anything else crashes the whole GameTest server. Inside
  `succeedWhen` (retries on that exception until timeout) a one-time fixture reports failure with another exception
  (`IllegalStateException`), else the retry skips it and passes (`CollapseGameTests.snapshotStepsStayInTheirSlice`).
- A detonation in the level's own `NuclearEvents` ruins every chunk loaded later, other tests' platforms included: tests
  needing only clocks or fallout use a detached `new NuclearEvents()` (`RadiationTicker.step(level, events, …)`,
  `GroundFallout.at(events, …)`). Detonation numbers come from the level counter (`NuclearGameTests.nextId`): the ruin
  queue skips a chunk whose `CHUNK_SCAR` mark is not below the number while preparation still plans it (held zone
  square; DIAG "finished plan, no queued work"); a number from a separate higher counter outranks every later check.
- `nukeFires` off (restored in `StrikeGameTests.afterTest`) in late-exposure fixtures: zone settlement can lay ordinary
  fire under the herd and `inFire` breaks full-health asserts; keep dose/burn/health asserts, report the last source.
- Redstone fixtures: a piston base is `moving_piston` while moving; reading `EXTENDED` in `onEachTick` crashes the
  server: check the block first. A comparator set by `setBlock` reads nothing until a neighbour update: place it before
  its input changes, allow its 2-tick delay (`RedstoneGameTests`).

## Players and entities
- Mock players (`makeMockServerPlayerInLevel`) break on Create packets ("simulated:end_sea"): test through methods
  needing position and UUID (`NuclearStrikes.launchFrom`). Packets to nearby players: `FuelFireGameTests.Watcher`, a
  `FakePlayer` with its own recording `ServerGamePacketListenerImpl`, put in the player list's `players` field
  (`getPlayers()` is read-only) and absent from `ServerLevel.players()`: server code sending to a world's players
  filters the server list by level, as `PacketDistributor` does (`StrikeClouds.onLevelTick`). Server-state checks do not
  see transmission.
- A listed fake player needs a connection with a channel (`PermissionGameTests.online`): `synchronizeTime` every 20
  ticks crashes the server on a bare `FakePlayer`. No profile cache in GameTest, so offline-operator rights
  (`Authority.level`) are untestable; online rights via `MunitionGameTests.Listener`. `PermissionGameTests.Handler`
  swaps the server-wide `PermissionAPI` handler for its own batch only.
- `FakePlayer.die()` is a no-op: test death with a real `ServerPlayer`. Restart probes of `noSave` entities use
  `saveWithoutId` + `load` on a new entity (`RuleGameTests`, `OwnerGameTests`); an owner in another level is a real
  `ServerPlayer` on it in the player list (`OwnerGameTests.elsewhere`).
- Sable craft (`CraftLauncherGameTests`): a fresh craft can fall through its platform before Sable builds collision (to
  y −1373): hold it by teleporting every tick through `PhysicsPipeline` (`Hold`). Sable's `sub_level` commands do not
  parse UUID selectors here (silent failure): use the pipeline and `SubLevelContainer.removeSubLevel`; remove every
  craft a test made (a falling one broke a later timing-paced `collapse` test). Velocity set via the pipeline is
  reported (`getVelocity`) but not integrated horizontally: read laws from reported velocity. `SubLevels.center` is not
  vertically centred: compare horizontally.

## Strike checks
- `SurfaceGameTests` (batches `surface_<weapon>`, `surface_<weapon>_nearby`, `surface_bomb`) runs the real strike path
  (`Warheads.detonate` with a weapon entity, axis from the spec impact angle; the bomb dropped by a B-2) over seven
  surfaces against sourced laws and data spread; `grep SURFACEBENCH` in the shard log; each row prints once. Sub-block
  craters (Lancet, Grad) sum grid strikes with 2σ of random whole-block addition (`lawBlocks`); cohesive media count
  removed volume + saved damaged depth (`SurfaceDamage`); a block fraction is not a hole; slabs over void follow
  `BreachModel` (table B-3). Fixed seeds and `blast_crater_seed`: see `warhead.md`.
- Strike completion is `StrikeWorld.idle()`, not empty `impacts()` (the bomb timeline schedules collapse at tick 22).
  Sand/gravel pits include fall into the cavity: wait for timeline and crater falls, count `FallingBlockEntity` from
  spawn (before `CraterFalls` may place it), separate from ejection; the camouflet's three-column displacement limit
  stays and fallen count is not a radius adjustment.
- Position hashes move with the platform: threshold jitter ±15 % (`BlockResponse.jitterAt`) moves the edge −17…+22 %.
  Compare a block with its own threshold, posts at fixed fractions of its radius (`BlastGameTests.radiusTest`).
  `BlastGameTests.layPosts` puts posts on ray steps (`sampledPosts`): an even 16³ grid has no zero-component rays, so a
  block may fall between all rays; `surface_layout` keeps the reproducing position and 31 offsets. A post's share is
  what the law reads: its nearest 0.3 m ray sample over `ownRange` (spread divides pressure and impulse); the nearest
  face over Jarrett's range of the spread threshold put a +15 % rocket board post 1.5 m out at 0.74; the law
  reads it at 1.8 m, its own edge (`surface_rocket_nearby`: intact in 7 of 120).
- Thrown rubble is a position hash at its element's share (`StrikeSupport.rubbleOf`, brick 0.43): a claim about a few
  pieces sums several far-apart houses (`brickRoofFallsIntoTheRoom`: one roof leaves none inside in 7 of 40 runs).
- Hits aim by spec miss (`WeaponSpec.Route#miss`, Shahed axial σ 3 m): compare with `aimPoint`, not the target.
- After a blast, rubble (`Collapse`, world-hash landing) or fire may fill a broken block's spot: assert the block is
  gone, not air. A broken full block lands back on its cell as itself for 12 % of positions
  (`RuinPlanner.leavesRubble`): a lone test block sits where it leaves none (`blastBreaksLightKeepsMasonryFellsTrees`);
  plan each step over the untouched chunk (`minedPlankMakesPlanStaleBeforeTheFlash`). "Every chosen position ends empty"
  holds only with `WorkGameTests.explosionOnly` (`buildTown`); with collapse on, ~1 town salvo in 8 leaves bricks there.
- `BlastBody.hit` loses health by per-body fate (`BlastBody.fate`, body UUID + wave id): record the throw (`push`) to
  prove a hit (`craftBlocksGoRightAfterDamage`).
- Nuclear ground traces follow seeded noise plus coordinate grain (`RuinPlanner`, world seed 0): a fixture needing a
  trace takes the first chunk whose plan has one (`RuinSettleGameTests.DiskFixture.traced`; that chunk is bare at
  0.14–0.15 % of sampled positions).
- `CruiseMissileEntity.launch` takes altitude from `getChunkNow`, not `pos.y`: a ridge-descent test waits for
  `Terrain.ready`, checks the real launch altitude exceeds the floor, and measures from `missile.position()`.

## Flight scenarios (`gametest/scenario`)
- Exact repeat: own grid location, projectile seed (`StrikeProjectile.seed`, test-only; also pins projectile air, since
  world wind follows game time and shards run batches at different times; the bomb shares its B-2's air via `shareAir`).
  Chunk readiness is a function of tickets: `InstantChunks` finishes at tick end everything tickets require and brings
  entity-ticking grants to that state. `ChunkChurn` (each tick takes/releases a distant area and recomputes chunk levels
  before the mod and each entity) guards it: baseline recorded without it (`runScenarioRecord`), checked with it; code
  reading ticking before tickets apply diverges at once.
- `-PscenarioRealChunks` alone exposes area waits and sync waits for ticket-requested chunks.
- Work lanes (root 1) count work (`WorkBudgetWatch`): each flight's tick budget is checked; "explosion" comes from
  `ExplosionEvent.Start` in impact work. Removal of the chosen block is recorded by `BlockEvent.NeighborNotifyEvent`
  with air or fire (debris falls in before batches finish); `StagedExplosion` skips a position whose block changed.
  Chosen is the explosion's own `Detonate` list; the strike's `ClaimQuery` detonates (crater, collapse, fire, rubble
  landing) offer candidates and are only logged: a crater cell dug less than a metre into cohesive ground stays as saved
  damage (`CraterJob.digColumn` `damagedPos`, `SurfaceDamage`; `drone_far.mob.quarry.1`–`4` left 1–3 of them standing).
- The world is deleted before launch. Flight before detonation must not touch `level.random` (shared by the batch); bomb
  drilling does, so its baseline ends at ground entry.
- New disturbances append to `Scenario.Disturbance`; new weapons/target types shift everything: rerecord. Flaws fixed by
  an open PR go in `Scenario.knownIssues` until merge: only the broken property is waived, the scenario leaves baseline.
- Rail scenarios place the launcher directly (`ScenarioRun.launchSite`) without `LaunchSite.clearAhead`: a failure near
  a `HILL` is still a flight-law defect, judged against terrain the game allows (`ClimbOutTest`). A failed check prints
  the per-tick flight log (`SCENARIO flight … log`): read it before rerunning.
