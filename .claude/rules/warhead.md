---
paths:
  - "mod/src/main/java/ua/zentix/incoming/warhead/**"
  - "mod/src/test/java/ua/zentix/incoming/warhead/**"
---

# Warheads (`warhead/`)

Unit scheduling: `work.md`. Sable traps: `sable.md`.

## Structure
- `Warheads`: entry; `chargeOf` (charge for event handlers; blackout kills a substation where the wave breaks 4 psi),
  `reach` = 2 × force + 1 (an air ray reaches ~1.73 force), `axis`, `soaked`, `rubble`, `BunkerBlast`.
- `StagedExplosion`: vanilla's explosion split into budgeted units (two vanilla force 12–20 blasts in a city cost
  559 ms in one tick). Own copy of vanilla's ray loop with `level.random`, resistance via the calculator with the real
  level (`raysMatchVanilla`: same blocks at any unit size); entities and `Detonate`; damage in portions; blocks
  center-outward in time portions (`blockPortionsByTime`); a removal > 10 ms logs `Blast: removing block X took N ms`.
  A block whose `Block` changed since the rays is left. `ExplosionStage` names steps for measurement.
- Drops: one list per explosion with creeper decay (`DESTROY_WITH_DECAY`); drop-all floods salvos with thousands of
  items (two thirds of the server thread). Plot grid and nuke-at-craft: `ExplosionInteraction.BLOCK`, rule
  `blockExplosionDropDecay` (`blastDropsDecay`).
- Same-area, same-tick explosions (bunker buster) remove blocks only after all have picked (`BlastArea.peersPicking`),
  else crater and sand spread depend on server speed (`areaExplosionsPickTogether`).
- `Shatter`, `CraterFalls`, `Craters`, `FuelFires`, `FragmentStrike`/`FragmentTrace`, `DebrisSpawner`,
  `GroundMaterial`, `SurfaceDamage`, `SlabBreach`, `BunkerCover`, `CraftCharge`, `StrikeCollapse`: sections below.

## Craft and vanilla explosion paths
- Mixins on `Explosion.explode` never see our loop; wrappers of `ServerLevel.explode` (Sable's plot transfer) neither.
  So: craft within ray reach (`SubLevels.mayHaveCraftNear`, `craftInRayReachGoesVanilla`) or a broken companion → whole
  vanilla `explode` in unit 1; centered on a craft or inside the plot grid → whole `level.explode` (own DamageSource,
  silent sound). Damage stays portioned: our `Detonate` handler at `LOWEST` takes and clears the entity list
  (`StagedExplosion.onDetonate`; vanilla damage near an airship cost 181.6 ms in one tick). Craft blocks go in one step
  after damage (intact hull shields, as vanilla), only if the plot is in a chunk of the same craft and the block matches
  disassembly. `vanillaPathDamagesDetonateList`, `craftBlockLeftByDetonateStays`, `craftHullShieldsLikeVanilla`,
  `craftBlocksGoRightAfterDamage`.
- Charge at a craft (`CraftCharge` calculator): a plot block breaks by the same law by world distance; entities
  untouched; knockback by Sable (not physical). Force reaches only the craft's far point within wave reach
  (`craftPower`; full reach would read the world to ~1.9 reach and spike a tick); area up to `craftReach`; meanwhile
  `chargeOf` returns the charge and `Detonate`'s list is empty. The craft is a front event before bodies behind it:
  a plot scan finds the nearest solid block with the pose (void inside the envelope is no hull) and only this craft's
  plot (`work_craft`). A pressure-broken block adds no TNT resistance to the ray; intact hull and ground keep theirs.
  The scan radius has its own `BlastArea` with readiness in `ready()`, so waiting expires by `GIVE_UP_TICKS` without
  spending units in `front()`.
- Vanilla `Level.explode` sends TNT puffs (`EXPLOSION_EMITTER`, white rings over our picture): every warhead explosion
  passes `ModParticles.NONE` and `ModSounds.SILENT`; the picture is `BlastEffects`. A collision before arming
  (`StrikeProjectile.crash`) stays vanilla.
- Pack mixins on the explosion path (rescan pack jars with javap on each pack update): amendments 2.1.10 only
  `FireballExplosion`; supplementaries 3.9.9 client `finalizeExplosion` via our `ClientboundExplodePacket` and
  `SelfGunpowderMixin` via `onExplosionHit`; collective 8.39 Fabric-only; createpropulsion 1.1.5 CBC only; Lithium
  entity calculator (no source); copycats: position-dependent resistance, correct via the real-level calculator;
  alltheleaks `BlockBehaviorMixinSquared` not on Modrinth, unanalyzed.

## Conventional blast (Shahed, missile, Grad, Lancet)
- Published method behind each stage (penetration, breakage, rubble, collapse) and what is home-made: `docs/design/destruction.md`.
- By passport charge (`WeaponSpec.charge`, kg TNT), not vanilla force. `breakReach` serves only events and drops.
  Rays: vanilla's 1352 directions, Kinney–Graham ground pressure/impulse (`BlastModel.surfaceOverpressureKpa`,
  `chemicalImpulse`); a block breaks on its pressure–impulse curve (`BlockResponse.breaksAt(psi, impulse, seed)`,
  Jarrett, `nuclear/model/BlastDamage`). Wall blocks (every kind but leaves and logs) take Jarrett's B level as their
  50 % range (`blockRange` = scaled range × B/A), never beyond the glazing range; the curve's endless-load asymptote is
  that B-level pressure (`Curve.floor`), so gases held in a room break masonry from ~5 psi. The nuke breaks by pressure alone (`breaksAt(psi, seed)`) and does not
  read the curve. A broken block passes a share `passes`; intact blocks, ground (`nuke_ground`),
  liquid and resistance ≥ 1200 shadow; shapeless blocks never stop the wave (grass would close wall bottoms). Contact
  removes the strike block; rays leave from its faces.
- Where an impact-fuzed charge goes off: `ContactPath` walks the body from first contact through blocks by Young
  (`Penetration.Run`, data map thickness); the charge front rides `Article.Charge.nose` behind the tip. A nose fuze
  (`tipFuze`, Grad) meets matter at contact; a fuze in the warhead meets it where the charge does: the airframe ahead
  (`noseBody`, its share of dry mass) pierces a whole element only if Young passes it and it is no thicker than the
  nose, else it crushes and the charge closes on the face. The burst is the charge front `WeaponSpec.fuze()` seconds
  later (`CONTACT_FUZE` 0.5 ms est.). Elements are judged whole (lookahead, one Young run over the element): a nose
  judged cell by cell would pierce the first metre of ground or a wall of several concrete blocks. Only air behind a
  pierced element as far as the path is read: the fuze functions on that element. Perforated cells (`holed`) break in the first unit with the strike block
  (`StagedExplosion.hole`). Nuclear warheads, articles without impact data and contacts near a craft (`SubLevels.near`)
  burst at contact. `ContactPathTest`, `ContactPathGameTests`.
- 1352 directions (16³ grid): beyond ~7.5 m rays can be over a meter apart; no promise to hit every thin target
  (measurement references pick the cells actually sampled).
- Gases (`Room`): air walk up to 4000 cells from `airOrigin()`; a room is covered air (below
  `MOTION_BLOCKING_NO_LEAVES`): uncovered air met by the walk is a vent, never part of the room, so a room with an empty
  window still holds gas; a start cell without cover is open air (no gas). Closed → `BlastDamage.quasiStaticKpa` on the
  walls, impulse until vented through openings (glass, fragile blocks, wooden doors/hatches, breaches). A contact charge
  that breaches a wall from outside (`Room.find` finds nothing at the charge) loads the room behind the breach
  (`behindBreach`, up to 3 exit cells by ray count) with `gasShare` = breach rays exiting into it / all rays (est.).
  `quasiStaticKpa` = the UFC fit, at most the energy bound (γ − 1)·Q·W/V (TNT combustion 15 MJ/kg): below ~0.03 kg/m³,
  outside the UFC chart, the fit would exceed the gases' energy (a Lancet's breach share in a house room: 26 kPa, not
  54). `BreachGasGameTests`.
- Bodies (mobs, players and other entities): `nuclear/world/BlastBody.Wave` (open-field pressure where the center is
  visible, `getSeenPercent`; in a room the gases) down to 0.8 psi (glass fragments); items, frames, carts at 4 psi.
  Bodies and blocks form one front nearest-first (`StagedExplosion.FRONT`): a block broken before the front reaches a
  body no longer screens; arrival ∫dr/U(P(r)) (`chemicalArrivalSeconds`). Glass and reflecting wall at a body are
  remembered (`BlastBody.Before`).
- Support, not block name (`SurfaceBlocks`): the panel threshold needs a free back face; a solid block behind holds it
  and stops the ray. Ray face = actual entry (`SlabBreach.exitFace`); gases load each face toward room air. Never take
  the normal from "charge → block center" (a tall wall over a floor charge gets a steep normal, and the block above
  counts as back support). Contact rays into an obstacle only through `SlabBreach`; air rays from the outer face.
- A claim-cancelled explosion digs, burns, shatters and throws nothing; on a craft no crater and no fuel ball; every
  follow-up writer asks claims (`claims.md`). No secondary detonations, fire ring or knockback belts.
- `S2C.Blast.surfaceY` for a ground blast is the strike point: the server does not decide where the ground is (Artem,
  23.10: "the universe does not check whether this is a roof or not"); the client reads surfaces itself
  (`FarBlasts.ground`, `client-fx.md`); the packet also carries the columns around the point as the server reads them
  (`S2C.Blast.around`: measurement, not a decision), for clients without those chunks. For a bomb: the top above the charge
  (`BunkerCover`).
- Tests: `BlastGameTests` (Jarrett radii on grass, room, crater, fire, bodies); in-flight detonations via `BlastLog`.

## Thrown rubble (`ThrownRubble`, `ThrowLaw`)
- Blocks the wave or room gases broke that leave rubble (`StrikeSupport.rubbleOf`: share `Debris.solidShare` of the
  data map thickness, nuclear hash and rubble kinds; never a block that keeps its drops, `StrikeSupport.keepsDrops`:
  any block entity or item-handler capability, which breaks as vanilla with its drops; `blocksWithTheirOwnItemNeverBecomeRubble`; nuclear ruins
  keep `Props.CONTAINER`) get a launch velocity in `StagedExplosion.launches`
  (wave: reflected impulse over areal mass along the ray; gases: √(2P/ρ), at most P·τ/(ρd), outward from the room,
  also on a wall the wave already threw: `ThrowLaw.pushed`);
  `blow` drops no item for them. Breached and holed blocks are crushed: none.
- One job per strike after its collapse chain (`StrikeCollapse.stats.finished`), else a piece in a removed cell reads
  as a support built back. Gathers from `BlastArea.removedAt` (only actual removals), flies each piece (≤ 0.4 m, 0.05 s
  steps, ready chunks only, lost otherwise), places it in the first free cell above what stays: writable chunk with
  neighbours, no plot grid, no fluid, `claims().allows`, no living entity in the cell, not a cell another open strike
  removed (`StrikeRemovals.openRemoval`: its collapse may still solve it; a salvo's pieces would refill each other's
  holes); `debris_stay` off places none. A piece that never leaves its cell (a floor driven into the ground) is crushed.
  Drag by piece thickness (`ThrowLaw.drag`: a board piece 7/3 of a block piece's): close-wave boards land up to ~200 m
  out. Portions of `StrikeCollapse.PORTION_NANOS`, kind `DEBRIS`. `ThrownRubbleGameTests` (batches `house_hit`, `house_hit_debris_off`).

## Glass (`Shatter`)
- A ball by the charge's wave (as the nuke: `breaksAt`, threshold spread) down to the lowest threshold (Shahed ~84,
  missile ~176 blocks); a box leaves coloured windows intact past its edge. Glass breaks only where street air reaches:
  within `Shatter.SKY_DEPTH` + 1 steps through openings and glass from above the `MOTION_BLOCKING_NO_LEAVES` column
  (underground bases, glass under water stay). Sections center-outward, list built in a unit (not the strike tick),
  glassless sections cut by palette (`util/Palettes.contains`). Sound and particles at the windows: one break sound per
  unit at volume √n in the middle of its glass, particles along its frame (`glassSoundsFromItsWindow`). Broken-glass
  chunks go to DH.

## Crater and surface damage
- `Craters.dig`: `CraterModel.chargeRadius` 0.65·∛W, depth a quarter; profile/rim via the nuke's `CraterJob.digColumn`,
  mode `DIG` (ground only, whole blocks plus random by fraction); none if the charge is higher above ground than the
  depth. Own seed (`SurfaceBlast.seed`), never `level.random` in deferred work (`blast_crater_seed`;
  `Warheads.testDetonate` seeds from the relative impact point).
- Cover enters the crater surface only up to impact height (`excavationTop`); no pit under intact concrete; concrete
  (masonry tag) is `STONE`, not ground; ground separated from a slab by air is no support.
- Ground (`GroundMaterial.soil`) by water saturation: dry sand is the curves' reference (TM 23-200), gravel `GRAVEL`
  (loose), saturated only under water. Natural blocks shadow the wave at any thickness and dig as a half-space; a slab
  over void is breached only by `SlabBreach`.
- `CraterFalls`: while `BlastArea` holds and 10 s after, ≤ `LIVE_CAP` live falling blocks per area (overlaps count in
  each) and `TOTAL_CAP` per world; other falls become a cancelled `EntityJoinLevelEvent` plus the block placed on its
  support (a B-2 crater would spawn 151+ entities). `room` gates collapse rubble too.
- Fractional depth in cohesive material: `SurfaceDamage` removes whole meters, stores the rest in a chunk attachment;
  cracks are vanilla break packets refreshed every 100 ticks (client forgets after 400). Visible trace: one `noSave`
  `block_display` per place, ≤ `DISPLAY_CAP` per dimension, restored near players, anchored and removed when the block
  changes; stale saved displays cancelled at `EntityJoinLevelEvent`. Look only: collision kept, no damage
  accumulation. Area ∝ depth, chip height `min(0.15, depth * 0.3)`; a custom renderer must keep `DisplayRenderer`'s
  synced transform. Nuke `Mode.VAPORIZE` unaffected. `SurfaceGameTests` (removed + damaged volume).

## Breach (`BreachModel`, `SlabBreach`)
- `BreachModel` (Minecraft-free): FM 5-250 (1992) B-7 K = R³·M·C, table B-3, fig. 3-15 (free face C = 1.8, in mass
  1.0); inversion and layer sum Σ path/R ≤ 1 are ours (est.).
- Caller picks `SlabBreach.Placement`: warhead `SURFACE` (not on craft), buried bomb `BURIED`, vented share and
  `testCharge` `NONE`. `SURFACE` with center in a solid block: charge on its open face, rays inward (rays from inside
  shear a disc off the top); two opposite open faces: all directions; center in void: only if a solid face is within
  `chargeRadius` (missile 0.28 m).
- R per block group: data map `incoming:penetration` field `breach`; unmapped by harvest tool (axe wood, shovel ground,
  pickaxe ≤ hardness 2 stone, else reinforced concrete, as FM for unidentified). Don't add map entries for breach: they
  also change bomb crushing rubble (`Warheads.rubble`). A ray reaching covered void (`SlabBreach.covered`) with sum ≤ 1
  joins `chosen`; the wave continues at full share (upper estimate). Void under open sky is a crater face, not a breach
  face, else a missile at a terrace shears up to 4 m of earth and a λ < 1 bomb digs a cone past `BuriedBlast`
  (`blast_breach_terrace`, `blast_breach_buried_open`). Indestructible, resistance ≥ 1200, map `STOP`, claims stop it.
- `BreachGameTests`: missile 1 m hole √(R² − t²), 3 m intact; Shahed 1, 2 m; bomb breaches void at 4.5 m, not 9.5 m.

## Bomb (`Warheads.BunkerBlast`, `BuriedBlast`)
- Law by scaled depth λ = d/W^⅓, shared with the client (`airCharge`). Depth from the top above the charge without its
  shaft (`BunkerCover`: lower median of the column ring, no foliage). A charge in an open void (most of the ring at
  its own level open: a room, cellar, cave; `BunkerCover.inVoid`) goes off whole in the void (`SlabBreach`); the packet
  says so (`S2C.Blast.open`): a player in that void (clear line from the charge to the eye, `BlastEffects.inVoid`) gets
  the whole charge as a blast in air, sound and body; everyone else gets what the cover lets out, and the cover still
  decides breakout, crater, cloud and shatter (a cave under 30 blocks of rock does not erupt, not even to the ear).
- The charge's wave from the detonation point (hits only void: bunker, cave, cavity); at λ < 1 also the above-ground
  share's wave (same area/tick); then units: crushing-zone bodies, cavity and crushing by layers, crack-zone vaults
  (held by `CraterFalls`), ejection crater (`Craters.dig`), shaft gases (`S2C.Vent`), after `CHIMNEY_TICK` the collapse
  chimney (`S2C.Collapse`). Entry has no explosion: a strike packet with impact-energy knockback (`BunkerImpact`). The
  area holds the crack radius. `BombGameTests`.

## Fuel fireball and ignition (`Craters.ignite`)
- `FuelFireball` (minus crater `POOL_SHARE`): one ball with the client, `Sweep` (growth, rise to 0.75·D, world wind;
  `CloudModelTest.serverFireballIsTheBallThePlayerSees`).
- Soaked fuel never ignites (Kerr et al. 1971). `Warheads.soaked`: raining, rainy biome, only leaves above by
  `MOTION_BLOCKING_NO_LEAVES`; not `isRainingAt`, which leaves crown sides dry (33 of 57 leaves, `RainCrownGameTests`).
  `fuel_fire_rain`, `fuel_fire_rain_crown`. The crater pool burns in rain regardless.
- Impulse over the whole burn: full inside the ball, (r/d)² outside. Walk near-to-far (largest-impulse order would stop
  in the air above a risen ball) down to `PulseIgnition.FLOOR`, capped at column and neighbours (`Ignition.ceiling`;
  the sky over a missile ball is 280k empty cells); below the detonation point everywhere. In `Craters.PORTION` cells
  (40k at once cost 0.2 s). `blast_fire_roof`, `blast_fire_air`.
- Thin fuel by class threshold (`nuclear/model/PulseIgnition`, tags `pulse_*`; untagged: vanilla ignite odds ≥ 60);
  thick wood never. One decision per block; shapeless plants burn in place; a solid block gets flame at its face only if
  the floor under it is fuel or not solid (else fire draws on a solid floor and sand "burns"). `blast_fire_*`.
- Burning debris ignites only fuel nearby (`DebrisEntity.touchesFuel`).

## Crater fuel fire (`FuelFires`)
- Artem, 24.10: no puffs of our own flame; Minecraft fire on blocks. Law `nuclear/model/FuelPool` (shared with client;
  `WeaponSpec.pool`, `WeaponSpec.fuel`): cell count by area (Shahed 5 m², missile 9), per-cell time
  (`cellSeconds`: edge out first, lowest cell full term, ~2.5 / ~16 min); fewer cells fit → longer and weaker.
- Placement: from the strike point down to the first shaped block; never water or void; spreads down first, then
  nearer, one step up, never through a wall; only where fire `holds` and neighbour chunks are ready (vanilla reads six
  neighbours; `fuel_fire_edge`).
- Fire `BaseFireBlock.getState`, held by age reset (`setBlock` age 0, `UPDATE_INVISIBLE`; else on stone it dies in
  ~20 s). Put out by others → relit after `RELIGHT` (rain does not quench a hydrocarbon pool; heat balance est.). Out
  faster than `QUICK` → backoff doubling to `RELIGHT_MAX` (10 s); without it 30 missile craters under Burnt in rain
  relight ~1000/s. `fuel_fire_rain`: 30 craters in rain, fire every checked tick, ≤ 10 ignitions per cell in 30 s.
- Buried or flooded: fuel ended early. Support gone: drips down the column (no fuel fire in air). Burnt out: fire
  removed unless fuel nearby; unready chunk removes when ready (else with `doFireTick` false it stays forever,
  `fuel_fire_unload`). `doFireTick` false (`StrikeRules.fireBurnsOut`): also removed beside fuel and on netherrack.
- Conventional strikes light block fire only via ball, fuel fire and debris; with the rule off ball and debris light
  none (`fuel_fire_firetick_off`, `FireTickGameTests`). GameTest server: rule off plus
  `StrikeRules.lightFrozenFireForTest(true)` (`GameTestShards`); rule tests clear and restore it. `fire = false`: no
  fuel fire.
- Burnt places `burnt:firestarter` (`FireBlock` subclass) except on `burnt:vanilla_fire_burns_on`, and puts it out on
  ground: foreign fire in a cell is age-reset only if it has an age.
- Client `S2C.FuelFire` on appearance, every change and `onChunkSent`. Saved attachment `fuel_fires`
  (`FuelFiresCodecTest`). Strike clock: a counted jump (`WorldClock.counted`) shifts the pool back (`follow`,
  `fuel_fire_counted_night`); a watched night does not.
- `FuelFireGameTests` (`fuel_fire_*`): fire every tick, last out at term, roof, drip with network update (`Watcher`;
  `FuelBurnTest.serverUpdateMovesTheClientSource`), buried, flooded, water, rain, chunk edge, unload.

## Casing fragments
- `FragmentModel` (shared, Minecraft-free): explosive cylinder in steel of `Article.Charge.diameter`; Gurney speed, Mott
  masses, Taylor-angle belt plus impact speed; decay e^(−x/L); energy thresholds (`injury`/`death`, 79 J, DDESB) that
  the game applies to a hit mob or player; `hazardDistance`.
- `FragmentStrike` (`ImpactCost.Kind.FRAGMENTS`, only after a real main explosion): rays to `MAX_TRACED`, else weights;
  bodies take hits by `BODY_FILL`. `FragmentTrace` walks ready chunks only (`getChunkNow`): `SHATTERS` glass is broken
  and passed, shapeless passed, liquid/solid stop; dents = `CRACKED` masonry. `BlastInjury.lostShare` with
  `invulnerableTime = 0` (the wave's i-frames would cancel the fragment damage). Seed and `Warheads.axis` as in
  `S2C.Blast`: the client traces the same rays. Craft neither stop nor break fragments. `FragmentGameTests`.

## Debris (`DebrisSpawner`)
- Entities only for pieces the world keeps or that hurt, capped per blast and per area in flight; kept wrecks never
  count (a pile would silence later blasts, `wreck_cap`) and have their own cap, oldest retired. Visual mass is client
  particles from the same laws: never turn the stream into `chip()`.
- Clods: soil share of `CraterModel.chargeVolume`, thrown by Housen (`EjectaLaw`, client `Ejecta`); intact cohesive
  faces give chips; large clods settle only on loose ground. Surviving parts (`WreckPart.survivors`) fly by their energy
  share; a shot-down projectile drops all model parts. Never thrown: campfire, fire, ember, concrete-airframe blocks
  (`blast_surface_debris_caps`). Real gravity, quadratic drag by size and mass.
- `incoming:wreck` parts lie under `debris_stay`, saved only while `lying` (`wreck_save`), removed only by a player's
  hand (claims as that player; blasts never: `wreck_remove`). A fuel-soaked part burns at pool rate and lights only
  fuel beside it.

## Collapse (`StrikeCollapse`, setting `world.collapse`)
- After a surface strike (and a breaking-out bomb; a deep bomb keeps its own laws, `bomb_deep`): the nuclear support law
  (`nuclear/world/Collapse`) over blocks the explosions removed, without the nuclear cascade through spans that did not
  hold before (`nuclear-world.md`). `BlastArea.removed` records actual changes with old state (not craft blocks or the
  crater: dug natural ground stands as an arch). `StrikeRemovals` journals removals per chunk while collapses overlap;
  snapshots pin the journal and restore each open or overlapping loss's first old state; pruned in bounded steps.
  `WorkGameTests.recordBlasts` skips the collapse's zero-radius `Detonate`.
- Admission: one of `StrikeSupport.MAX_SOLVES` slots before any work (`slotFree` before readiness, so a backlog costs no
  scans); held until the fall ends or is cancelled, freed once.
- Snapshots of chunks within `Collapse.C` of removals in 5 ms portions of bounded units (`StrikeSupport.unit`). A
  section's distinct states via `ChunkShot.states`: vanilla `getAll` (`IntArraySet`) costs 1.6–6.6 ms a section,
  34–138 ms a dense chunk; a chunk copy is 0.1–0.2 ms. `snapshotStepsStayInTheirSlice`; wall times `snapshotProbe`.
  Unready or plot-grid chunks are missing (no loads); a refilled removal is no loss; a datapack reload abandons.
- Solve on the game's background workers: not `RuinWorkers` (nuclear queue can hold it minutes), not inline in
  GameTest (a ~1 s solve pushes the world clock ahead for later batches). Orders the fall (non-load-bearing first,
  bearing bottom-up), rubble share `StrikeSupport.rubbleShare` (the block's element; nuclear hash; the nuclear landing
  keeps `Debris.SOLID_SHARE`; reads the data map, so taken per state on the server thread with the property table;
  free cells by `Props.FREE`; `backgroundSolversCallNoWorld` walks `StrikeSupport.solve`), idle cells beside falls (`Result.watch`). Masonry (BREAK at the masonry threshold, below
  reinforced) over a strike's hole: `Collapse.corbels` (strike only, `d == null`): held on the block beneath or
  corbelled from a standing side block on the course below; only blocks held so before the strike fall
  (`brickOverAHoleFallsInsideTheTriangle`).
- `Fall` job queued when the solve starts; writes once the origin chunk is held (`sable.md`). Claim handlers get
  `ExplosionEvent.Detonate` of ≤ 1024 positions attributed to the strike, no entities. Shared support windows also ask
  each peer impact whose losses they used; a peer claim keeping a bearing block → re-solve without that peer's
  fractures; one protected in the own context stops the plan (`overlappingHolesKeepBothClaimContexts`,
  `claimAtOneHouseDoesNotHoldUpTheOther`).
- Stale plan (a removal or watch/hole cell holds a bearing block again) → rest dropped, re-collapse from fresh
  snapshots, ≤ `MAX_REPLANS` = 2 (`rebuiltSupportHolds`, `braceBuiltDuringSolveHolds`). `prepare` checks every hole and
  watch cell before the first block falls; checked only per falling block, whatever preceded the first block beside a
  new support in fall order (which follows chunk alignment) fell first (51–93 of 432 in ~7 % of runs). Strike rubble at rest is no
  support built back (`StrikeRemovals.looseRubble`: thrown pieces, direct landings, live collapse falls where they land,
  recorded while sources are open, forgotten where a strike removes the cell), neither for staleness nor as a refilled
  loss in a snapshot; else one strike's rubble in a salvo replans and stops another's collapse
  (`rocketPairsIntoHousesLeaveNothingHanging`). The plan never saw it, so recorded rubble stacked on a block the fall
  removes comes down with it (writes send no neighbour updates: it would float; `rubbleOnAFallingRoofComesDownWithIt`). A new support touching no
  falling block but shortening a span through standing blocks is not seen.
- Writes in 5 ms portions: blocks changed since the snapshot stay; only with the chunk and 8 neighbours ready, never
  in the plot grid; non-vanilla block entities need `MODDED_REACH` ready around (removal may chain).
- Blocks that keep their drops (`StrikeSupport.keepsDrops`, one rule with thrown rubble: any block entity, or an
  item-handler capability from any side): drop even empty (`dropResources` with its BE; shulker
  keeps name and contents) and are removed without clearing (`ColumnScar.replaceKeeping`) so `onRemove` spills (many
  Create BEs are `Clearable`; the saw's handler gives nothing); no rubble. Unrolled loot stays unrolled (rolling reads
  structures for explorer maps, hundreds of ms): a `RandomizableContainerBlockEntity`'s own item carries table and seed
  (`container_loot`); otherwise (decorated pot, no own item, cancelled drops) `onRemove` rolls as a hand break.
  `doTileDrops` off loses the table, and as in vanilla shulker contents; an enlarged `vaultCapacity` vault spawns all at
  once. `storageContentsSurvive`, `lootChestKeepsLoot`, `CollapseLootGameTests`.
- Rubble: falling blocks while `CraterFalls.room` allows, else lands at rest (`Debris.spread`); asks claims where it
  lands. Strike's `world.debris_stay` off (`BlastArea.rules`): live rubble vanishes, direct landing skips placement.
  `S2C.Collapse`: one per strike, or per chunk for a shared plan over its removed bearing blocks
  (`StrikeSupport.MATERIAL` m³ each); sends share the fall deadline (`everyCollapsedHouseReceivesDustOverItsFootprint`).
- Telemetry: impact kind `COLLAPSE`; `Impact series summary` ends with blocks fallen and longest collapse unit; replan
  lines name refilled peer holes.
- GameTest batch `collapse` (fixed point: with everything gone as removals nothing more falls; glass later broken by
  `Shatter` is no removal). Bench batches `collapse_salvo`/`collapse_salvo_off` (100 missiles, 100 houses) run only
  when selected alone: their houses cover later batches' platform spawns.
