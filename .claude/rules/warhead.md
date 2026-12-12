---
paths:
  - "mod/src/main/java/ua/zentix/incoming/warhead/**"
  - "mod/src/test/java/ua/zentix/incoming/warhead/**"
---

# Warheads (`warhead/`)

Unit scheduling: `work.md`. Sable traps: `sable.md`. Published method behind each stage and what is home-made:
`docs/design/destruction.md`.

## Staged explosion
- `StagedExplosion` is vanilla's explosion split into budgeted units (two vanilla force 12–20 blasts in a city cost
  559 ms in one tick): its own copy of the ray loop with `level.random` and resistance via the calculator with the real
  level (`raysMatchVanilla`: same blocks at any unit size); blocks centre-outward in time portions. A block whose `Block`
  changed since the rays is left. A removal > 10 ms logs `Blast: removing block X took N ms`; `ExplosionStage` names
  steps for measurement.
- Drops: one list per explosion with creeper decay (`DESTROY_WITH_DECAY`); drop-all floods salvos with thousands of
  items. Plot grid and nuke-at-craft follow rule `blockExplosionDropDecay`.
- Same-area, same-tick explosions remove blocks only after all have picked (`BlastArea.peersPicking`), else crater and
  sand spread depend on server speed.

## Craft and vanilla explosion paths
- Mixins on `Explosion.explode` never see our loop, nor do wrappers of `ServerLevel.explode` (Sable's plot transfer).
  So a craft within ray reach (`SubLevels.mayHaveCraftNear`) or a broken companion → whole vanilla `explode` in unit 1;
  centred on a craft or in the plot grid → whole `level.explode`. Damage stays portioned: our `Detonate` handler at
  `LOWEST` takes and clears the entity list (vanilla damage near an airship cost 181.6 ms in one tick). Craft blocks go
  in one step after damage (intact hull shields, as vanilla), only if the block matches disassembly.
- Charge at a craft (`CraftCharge`): a plot block breaks by the same law by world distance; entities untouched;
  knockback by Sable (not physical). Force reaches only the craft's far point within wave reach (full reach would read
  the world to ~1.9 reach and spike a tick); meanwhile `chargeOf` returns the charge and `Detonate`'s list is empty. The
  plot scan finds the nearest solid block with the pose (void inside the envelope is no hull), this craft's plot only.
  A pressure-broken block adds no resistance to the ray. The scan radius has its own `BlastArea`, so waiting expires by
  `GIVE_UP_TICKS` without spending units.
- Vanilla `Level.explode` sends TNT puffs over our picture: every warhead explosion passes `ModParticles.NONE` and
  `ModSounds.SILENT`; the picture is `BlastEffects`. A collision before arming (`StrikeProjectile.crash`) stays vanilla.
- Pack mixins on the explosion path (recheck with javap on pack updates): amendments only `FireballExplosion`;
  supplementaries client `finalizeExplosion` and `onExplosionHit`; copycats have position-dependent resistance, correct
  via the real-level calculator; alltheleaks `BlockBehaviorMixinSquared` unanalyzed. Checked harmless: collective
  (Fabric-only), createpropulsion (CBC only), Lithium entity calculator.

## Conventional blast
- By passport charge (`WeaponSpec.charge`), not vanilla force; `breakReach` serves only events and drops. Rays: vanilla's
  1352 directions with Kinney–Graham pressure and impulse (`BlastModel`); a block breaks on its pressure–impulse curve
  (`BlockResponse.breaksAt`, Jarrett, `nuclear/model/BlastDamage`). Wall blocks (all but leaves and logs) take Jarrett's
  B level as their 50 % range, never beyond the glazing range; the curve's asymptote (`Curve.floor`) lets gases held in
  a room break masonry from ~5 psi. The nuke breaks by pressure alone and does not read the curve.
- A broken block passes a share; intact blocks, ground, liquid and resistance ≥ 1200 shadow; shapeless blocks never stop
  the wave (grass would close wall bottoms). Contact removes the strike block; rays leave from its faces.
- 16³ ray grid: beyond ~7.5 m rays can be over a metre apart; no promise to hit every thin target (measurement
  references pick the cells actually sampled).
- Where an impact-fuzed charge goes off (`ContactPath`): the body walks from first contact through blocks by Young
  (`Penetration.Run`). A nose fuze (Grad) meets matter at contact; a fuze in the warhead meets it where the charge does:
  the airframe ahead pierces a whole element only if Young passes it and it is no thicker than the nose, else it
  crushes and the charge closes on the face; the burst follows `WeaponSpec.fuze()`. Elements are judged whole: cell by
  cell a nose would pierce the first metre of ground or a multi-block concrete wall. Perforated cells break in the
  first unit (`StagedExplosion.hole`). Nuclear warheads, articles without impact data and contacts near a craft burst at
  contact.
- Gases (`Room`): a room is covered air (below `MOTION_BLOCKING_NO_LEAVES`); uncovered air met by the walk is a vent, so
  a room with an empty window still holds gas; a start cell without cover is open air. Closed → `quasiStaticKpa` on the
  walls, impulse until vented through openings. A contact charge breaching a wall from outside loads the room behind
  (`behindBreach`) with the breach ray share (est.). `quasiStaticKpa` is the UFC fit capped by the gases' energy bound:
  below ~0.03 kg/m³, outside the UFC chart, the fit exceeds it. `BreachGasGameTests`.
- Bodies: `nuclear/world/BlastBody.Wave` (open-field pressure where the centre is visible; in a room the gases).
  Bodies and blocks form one front nearest-first (`StagedExplosion.FRONT`): a block broken before the front reaches a
  body no longer screens.
- Support, not block name (`SurfaceBlocks`): the panel threshold needs a free back face. Ray face = actual entry
  (`SlabBreach.exitFace`); never take the normal from "charge → block centre" (a tall wall over a floor charge gets a
  steep normal and the block above counts as back support). Contact rays into an obstacle only through `SlabBreach`.
- Every follow-up block writer asks claims (`claims.md`). A claim-cancelled explosion digs, burns, shatters and throws
  nothing; on a craft no crater and no fuel ball. No secondary detonations, fire ring or knockback belts.
- `S2C.Blast.surfaceY` for a ground blast is the strike point: the server does not decide where the ground is (Artem,
  23.10: "the universe does not check whether this is a roof or not"); the client reads surfaces itself; the packet
  also carries the server's columns around the point (`S2C.Blast.around`: measurement, not a decision). A bomb: the top
  above the charge (`BunkerCover`).
- Tests: `BlastGameTests`; in-flight detonations via `BlastLog`.

## Thrown rubble (`ThrownRubble`, `ThrowLaw`)
- Broken blocks that leave rubble (`StrikeSupport.rubbleOf`) get a launch velocity (`StagedExplosion.launches`; also a
  wall the wave already threw, `ThrowLaw.pushed`). Never a block that keeps its drops (`StrikeSupport.keepsDrops`: any
  block entity or item-handler capability; it breaks as vanilla with its drops). Breached and holed blocks are crushed.
- One job per strike after its collapse chain, else a piece in a removed cell reads as a support built back. Pieces
  fly in ready chunks only (lost otherwise) and land in the first free cell above what stays, never in a cell another
  open strike removed (`StrikeRemovals.openRemoval`: a salvo's pieces would refill each other's holes); `debris_stay`
  off places none. Drag by piece thickness: close-wave boards land up to ~200 m out. `ThrownRubbleGameTests`.

## Glass (`Shatter`)
- A ball by the charge's wave (`breaksAt`, threshold spread) down to the lowest threshold; glass breaks only where
  street air reaches (`SKY_DEPTH` steps from above the column: underground bases and glass under water stay). The list
  is built in a unit, not the strike tick; glassless sections cut by `util/Palettes.contains`. One break sound per unit
  in the middle of its glass, particles along its frame. Broken-glass chunks go to DH.

## Crater and surface damage
- `Craters.dig` (`CraterModel.chargeRadius`) via the nuke's `CraterJob.digColumn` mode `DIG`; none if the charge is
  higher above ground than the depth. Own seed, never `level.random` in deferred work (`blast_crater_seed`).
- Cover enters the crater surface only up to impact height; no pit under intact concrete; masonry is `STONE`, not
  ground; ground separated from a slab by air is no support. Ground by water saturation (`GroundMaterial.soil`: dry
  sand is the reference, TM 23-200). Natural blocks dig as a half-space; a slab over void is breached only by
  `SlabBreach`.
- `CraterFalls`: live falling blocks capped per area and world; other falls become the block placed on its support
  (a B-2 crater would spawn 151+ entities). `room` gates collapse rubble too.
- `SurfaceDamage`: fractional depth in cohesive material; whole metres removed, the rest stored; cracks are vanilla
  break packets refreshed (the client forgets them). Visible trace: `noSave` `block_display`s, capped, restored near
  players; look only (collision kept). A custom renderer must keep `DisplayRenderer`'s synced transform.

## Breach (`BreachModel`, `SlabBreach`)
- `BreachModel` (Minecraft-free): FM 5-250 (1992) B-7 K = R³·M·C; inversion and layer sum Σ path/R ≤ 1 are ours (est.).
- Caller picks `SlabBreach.Placement` (warhead `SURFACE`, buried bomb `BURIED`, vented share `NONE`). `SURFACE` in a
  solid block: charge on its open face, rays inward (rays from inside shear a disc off the top).
- R from data map `incoming:penetration` field `breach`, unmapped by harvest tool. Don't add map entries for breach:
  they also change bomb crushing rubble. Void under open sky is a crater face, not a breach face, else a missile at a
  terrace shears metres of earth (`blast_breach_terrace`, `blast_breach_buried_open`). `BreachGameTests`.

## Bomb (`Warheads.BunkerBlast`, `BuriedBlast`)
- Law by scaled depth λ = d/W^⅓, shared with the client. Depth from the top above the charge without its shaft
  (`BunkerCover`). A charge in an open void (`BunkerCover.inVoid`) goes off whole in the void; a player in that void
  (`BlastEffects.inVoid`) gets the whole charge, everyone else what the cover lets out; the cover still decides
  breakout, crater, cloud and shatter (a cave under 30 blocks of rock does not erupt, not even to the ear).
- Order: wave into void, at λ < 1 also the above-ground share; then crushing, cavity, crack-zone vaults, ejection
  crater, shaft gases (`S2C.Vent`), later the collapse chimney. Entry has no explosion, only impact knockback
  (`BunkerImpact`). `BombGameTests`.

## Fuel fireball and ignition (`Craters.ignite`)
- `FuelFireball` is one ball with the client (`CloudModelTest.serverFireballIsTheBallThePlayerSees`).
- Soaked fuel never ignites (Kerr et al. 1971). `Warheads.soaked` uses `MOTION_BLOCKING_NO_LEAVES`, not `isRainingAt`,
  which leaves crown sides dry (`RainCrownGameTests`). The crater pool burns in rain regardless.
- Ignition walks near-to-far (largest-impulse order would stop in the air above a risen ball), capped at column and
  neighbours (`Ignition.ceiling`), in portions. Thin fuel by `nuclear/model/PulseIgnition` tags; thick wood never; a
  solid block gets flame at its face only if the floor under it is fuel or not solid (else sand "burns").
- Burning debris ignites only fuel nearby (`DebrisEntity.touchesFuel`).

## Crater fuel fire (`FuelFires`)
- Artem, 24.10: no puffs of our own flame; Minecraft fire on blocks. Law `nuclear/model/FuelPool` (shared with client;
  `WeaponSpec.pool`/`fuel`); fewer cells fit → longer and weaker.
- Placement from the strike point down; never water or void; never through a wall; only where fire `holds` and
  neighbour chunks are ready (vanilla reads six neighbours).
- Held by age reset (else on stone it dies in ~20 s). Put out by others → relit (rain does not quench a hydrocarbon
  pool); out faster than `QUICK` → doubling backoff (without it craters in rain under Burnt relight ~1000/s).
- Buried or flooded: ended early; support gone: drips down. Burnt out: removed unless fuel nearby; an unready chunk
  removes when ready (else with `doFireTick` false it stays forever). `doFireTick` false (`StrikeRules.fireBurnsOut`):
  also removed beside fuel.
- Conventional strikes light block fire only via ball, fuel fire and debris; with the rule off none
  (`FireTickGameTests`). GameTest server: rule off plus `StrikeRules.lightFrozenFireForTest(true)` (`GameTestShards`);
  rule tests clear and restore it.
- Burnt: places `burnt:firestarter` except on `burnt:vanilla_fire_burns_on`; foreign fire is age-reset only if it has
  an age.
- Client `S2C.FuelFire` on appearance, every change and `onChunkSent`; saved attachment `fuel_fires`. A counted clock
  jump (`WorldClock.counted`) shifts the pool back; a watched night does not. `FuelFireGameTests`.

## Casing fragments
- `FragmentModel` (Minecraft-free): Gurney, Mott, Taylor angle; thresholds (DDESB 79 J) the game applies to a hit mob or
  player.
- `FragmentStrike` only after a real main explosion. `FragmentTrace` walks ready chunks only; glass that `SHATTERS` is
  broken and passed, dents are `CRACKED` masonry. `invulnerableTime = 0`
  (the wave's i-frames would cancel fragment damage). Seed and `Warheads.axis` as in `S2C.Blast`: the client traces the
  same rays. Craft neither stop nor break fragments. `FragmentGameTests`.

## Debris (`DebrisSpawner`)
- Entities only for pieces the world keeps or that hurt; kept wrecks never count toward the blast cap (a pile would
  silence later blasts) and have their own cap. Visual mass is client particles from the same laws: never turn the
  stream into `chip()`.
- Clods by Housen (`EjectaLaw`, client `Ejecta`); surviving parts (`WreckPart.survivors`) fly by their energy share.
  Never thrown: campfire, fire, ember, concrete-airframe blocks.
- `incoming:wreck` parts lie under `debris_stay`, saved only while `lying`, removed only by a player's hand (claims as
  that player), never by blasts. A fuel-soaked part burns at pool rate and lights only fuel beside it.

## Collapse (`StrikeCollapse`, setting `world.collapse`)
- The nuclear support law (`nuclear/world/Collapse`) over blocks the explosions removed, without the nuclear cascade
  (`nuclear-world.md`); a deep bomb keeps its own laws. `BlastArea.removed` records actual changes (not craft blocks or
  the crater: dug natural ground stands as an arch). `StrikeRemovals` journals removals while collapses overlap.
- Admission takes a `StrikeSupport.MAX_SOLVES` slot before any scan (a backlog costs nothing). Snapshots in bounded
  portions; distinct states via `ChunkShot.states` (vanilla `getAll` costs ms per section). Unready or plot-grid chunks
  are missing (no loads).
- Solve on the game's background workers: not `RuinWorkers` (the nuclear queue can hold it minutes), not inline in
  GameTest (a ~1 s solve pushes the world clock ahead). Background solvers call no world
  (`backgroundSolversCallNoWorld`); the data map is read per state on the server thread. `Collapse.corbels` (strike
  only): masonry over a hole falls only if it was not held or corbelled before the strike.
- Claims: the fall asks as the strike; shared support windows also ask each peer whose losses they used; a peer claim
  keeping a bearing block → re-solve without that peer's fractures.
- Stale plan (a removal or watch cell holds a bearing block again) → re-collapse, ≤ `MAX_REPLANS`. Strike rubble at
  rest is no support built back (`StrikeRemovals.looseRubble`), else one strike's rubble in a salvo stops another's
  collapse; recorded rubble on a falling block comes down with it (writes send no neighbour updates). Unseen: a new
  support touching no falling block but shortening a span through standing blocks.
- Writes only with the chunk and 8 neighbours ready, never in the plot grid; non-vanilla block entities need
  `MODDED_REACH` ready around (removal may chain).
- Blocks that keep their drops: drop even empty and are removed without clearing (`ColumnScar.replaceKeeping`) so
  `onRemove` spills (many Create BEs are `Clearable`); no rubble. Unrolled loot stays unrolled (rolling reads structures,
  hundreds of ms): the container's own item carries table and seed. `CollapseLootGameTests`.
- `S2C.Collapse`: one per strike, or per chunk for a shared plan; sends share the fall deadline.
- Telemetry: impact kind `COLLAPSE`; `Impact series summary` ends with blocks fallen and the longest collapse unit.
- GameTest batch `collapse` (fixed point: with everything gone as removals nothing more falls). Bench batches
  `collapse_salvo`/`collapse_salvo_off` run only when selected alone (their houses cover later batches' platform
  spawns).
