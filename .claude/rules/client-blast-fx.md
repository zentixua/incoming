---
paths:
  - "mod/src/main/java/ua/zentix/incoming/client/fx/smoke/BlastTarget.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/smoke/Ejecta.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/smoke/WaterBlast.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/smoke/WallJet.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/smoke/Puffs.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/smoke/Condensation.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/smoke/FirePlume.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/FireSmoke.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/FuelBurn.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/FuelCells.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/FireWatch.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/FrontLitter.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/FrontDust.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/BlastTime.java"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/BlastTarget*"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/Ejecta*"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/Water*"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/WallJet*"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/Puffs*"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/Condensation*"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/FirePlume*"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/Fire*"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/Fuel*"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/Front*"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/BlastTime*"
  - "mod/src/test/java/ua/zentix/incoming/client/far/BlastTargetSupportTest.java"
  - "mod/src/test/java/ua/zentix/incoming/client/far/WaterBlastAirTest.java"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/TrailSourceReviewTest.java"
---

# Conventional blast effects

Fire and fuel smoke, puffs, water blasts, the blast family by target, ejecta, front litter, condensation and blast time
of ordinary weapons. Cloud law and fireball: `client-blast-cloud.md`; ground dust: `client-ground-dust.md`; sources and
preparation: `client-smoke.md`; the effects layer: `client-fx.md`.

## Fire, fuel and their smoke
- Fire particles are baked animation only: `Fx.fire` plays the flame loop (`FxAtlas.flame`, JangaFX "Small Campfire",
  CC0, `tools/bake_fx` flame-vdb: 32 frames at 30 fps from a random start, blended along motion vectors,
  `FxQuads.flameMix`, upright); `Fx.fireball` the fireball's burning frames. A motor start (booster ignition, Grad tube
  rear and exit, SAM canister) is one burst sized by its motor (`Exhaust.burst`: ball radius half the afterburning
  flame); the SAM's flight flame is its plume alone. `Fx.flash` is for electric arcs only. Sparks scale with the charge
  (`Explosions.sparks`, W^⅔); lava pops only with fuel (`BlastEffects.fuelDrops`); `FireFramesTest`.
- Crater fuel follows `nuclear/model/FuelPool`, shared with the server (fuel share 0.25: Sandia, 25–50 % for a steep
  impact; the crater's area; burn-out `FuelPool.Fuel.poolBurn` × 0.2 for a thin layer, Mealy et al. 2011: Shahed
  ~2.5 min at ~2 MW, a missile ~16 min). It burns as Minecraft fire on the blocks where glass also landed (server,
  `warhead/FuelFires`, Artem 24.10) with no flames of its own. From 0.8 of draw distance, where fire blocks melt, the
  far flame body, and at any range glare and veil, come from `FireSmoke.far` (as substation oil). Flame light on the
  world stays `HeatPass` (`FireSmoke.heat`, from the middle of the burning cells): block light 15 dies within ~14
  blocks, a 2–3 MW flame lights tens of metres at night.
- Fuel smoke and sound start at the client from `S2C.FuelFire` (`BlastEffects.fuelFire` → `FireSmoke.fuel`,
  `FuelBurn`): hearth `FireSmoke.pool` over the burning cells (`FuelPool.share` by age × the share of cells still to
  burn by the law; a smaller area takes `WeaponSpec.pool(lit)` as on the server), the Briggs plume, flame light on smoke
  (`FxLights`) and the `CraterFire` hum. The plume starts at the flame tip (`FireSmoke.origin`: Heskestad, Thomas tilt;
  rooted at the pool its soot hid the fire, `FirePlumeTipTest`), capped by the drawn fire (`CELL_FLAME`; oil: its
  source). A new state of the same crater (glass, filled, flooded) carries hearth and hum over and cuts the area; when
  all is over the hearth goes out (`FuelBurnTest`). No packet (late joiner, out of range): no hearth, only world fire.
  On water the server makes no fuel cells. `blast_effects` = false turns all of this off.
- `FireWatch` watches fire only at nuclear detonations (the burning city's hum, `NukeAfter`) and does not count fire on
  fuel cells (`FuelCells`: the cell's column, not above: fuel drips only downward), else the crater would hum twice.
- Visible flame light (far oil body, light on smoke and world) comes from luminous soot (`FirePlume.flameLight`:
  140 kW/m² luminous part per Mudan–Croce, flicker ⚠ 200 K, ~0.1 of a white wall, orange), not `FLAME_K` of the mean
  flow.
- Minecraft fire on blocks, strike-ignited included, is the game's: the mod neither smokes nor inspects it (Artem 26.10;
  AGENTS.md mod boundaries). Mod hearths are fuel only (`FireSmoke.Fuel`): crater fuel and a knocked-out substation's
  transformer oil (`FireSmoke.Fuel.OIL`, ~3.6 MW, while `SubstationBlock.out`; a later joiner learns it from the
  block's random tick, `ClientHooks.substation`). Hearth flames and burning debris light particles and puffs
  (`FireSmoke.lights`, `Exhaust.lights` → `FxLights`).
- The plume is Briggs (`fx/smoke/FirePlume`: rise along the path, final rise by stability class, spread by
  Pasquill–Gifford and by rise, fuel soot its own), drawn as a plume row (`client-smoke-volume.md`); its share is
  `CloudModel.poolShare`, its plume, light and heat live here, not at the `FarBlasts` event. It grows from the hearth at
  wind speed; an extinguished one lets it go downwind; no longer than `FireSmoke.REACH` (~770 m). It bends per Briggs:
  at ~5 m/s ground wind a 2 MW fire lies flat (~3.5 m rise over 10 m, ~11 m over 60 m), no upright column. Wind and
  stability are taken at the fire's moment for the whole burn, wind at hearth height for the whole plume (⚠ no shear).
- Hearths whose plumes merge (d ≤ 0.6·(Δh₁ + Δh₂), Briggs entrainment β = 0.6) are one fire (`FireSmoke.merge`/`fires`:
  rise and σ by the whole fire's heat, soot each its own); a house on a chunk seam otherwise gave two to four weak
  plumes (`FireMergeTest`). A nuke's storm has its own `FireStorm`.
- Fuel smoke and sound are one-off events: a Flashback seek does not bring them back (`Replay`: a seek's one-off event is
  the past); block fire replays as recorded.

## Puffs
- Short ejections are `fx/smoke/Puffs` (a cloud source): each a `Thermal` of its own heat, life by thickness across
  (`CloudModel.SEEN`); thermals of one buoyancy and radius within √2 share one calculation (`Puffs.thermal`, ~2.7 ms
  each).
- What a moving thing sheds is a trail (`Puffs.trail`, `Sink.strip` pieces between chain neighbours, matter per metre
  = each puff's mass over its share of the axis, placed along by path and `CHAIN_FLOW`), drawn as a ribbon
  (`client-ribbons.md`). A run ends as a tube does; a puff fades over its last `END_FADE` of life (a dense strip's end was cut at depth 3 every
  0.1 s). All trails hold at most `TRAIL_PUFFS`; a strike's burning drops one source (100 strikes: 34 000 pieces,
  35 ms → 2 845, 2.4–3.7 ms). Trails: burning debris (`Exhaust.debris`: a tree's face `FirePlume.BLOCK_WATTS` per
  0.1 s of path), loose clod dust (only `BlockTags.MINEABLE_WITH_SHOVEL`: stone and planks shed none, BLASTSEQ D12;
  `Exhaust.CLOD_DUST_PER_M`, est.), a spent booster's smouldering nozzle (`Exhaust.SPENT_SMOKE_PER_S`, est., first
  3.5 s); `PuffsTrailTest`.
- Nuclear flash smoke wisps are `Puffs.spread` (scattered, `client-smoke.md`; `FlashAftermath.Smoke`: volatiles by light
  above a threshold and wood's gasification heat; the wave sweeps a wisp away). An aerosol with its own attenuation goes
  as dust of that attenuation (`SmokeGrid.dustK`).

## Water blast
- `fx/smoke/WaterBlast` at the `FarBlasts` event (no crater dust: `CloudModel(…, onWater)`). Size Swisdak 1978 table 14
  (charge and reduced depth; reduced safety margin, est.), time ballistic √(2H'/g). H and R are the visible plume: the
  spray's visible edge lies on them (depth along the ray up to `CloudModel.SEEN`), not jet middles, else the dense jet
  shows 3–4σ farther and a salvo camera at 30 m sits in a grey frame
  (`WaterBlastTest.everyWeaponThrowsAColumnOfTheLawSize`).
- A jet in one direction is a round segment (`Sink.segment`, `WaterBlast.jet`: one instant's water at different speeds
  lies on a line), halo `JET_HALO` (est.), the fast one's middle at H − halo. R is the largest visible radius over the
  flight; spray goes farthest falling (envelope: outermost fast jets land at 2H'·sin2θ, with the falling halo R; at the
  apex ~¾R); tested to 2 × the rise. The seed draws a crown (presentation, `WaterBlast.jetLook`, `band`, inside the
  law's slices, `WaterCrownTest`); clumps are `Fx.drop`; an elongated layer draws as a straight-sided band (salvo
  sheets), jets as round segments (`jetsAreRoundSegments`).
- Surface and depth from the client's chunk (`FarBlasts.water`; no chunk: contact charge on deep water); jets start at
  the surface, not at a submerged charge.
- Foam and wave ring: `WaterDecal` (group speed capped at √(gD)); falling water spreads as the base-surge ring of the
  nuke's law (`WaterModel.surgeReach/surgeTop`). Ring mist is 50 µm droplets (Stokes 0.3 m/s, settling through the
  layer's bottom, dM/dt = −v·M/(√(2πe)·σv), `WaterBlast.mistLeft`). It grows upward only while surface eddies hold
  droplets: Rouse number v/(κu*), u* = √C_D·U₁₀ (Large, Pond 1981), suspension at P ≲ 2.5 (van Rijn 1984,
  `WaterBlast.suspended`); at 6 m/s P ≈ 3.6 it does not grow (grown like gas it is a fog wall over a salvo).
- Air is the world's (`FarBlasts.humidity`), not saturated: saturated draws a 40 m Wilson cloud (`WaterBlastAirTest`).
  Spray is droplets with recomputed attenuation in the matter rows; clods are particles (`BlastEffects.splash`).
  Ordinary foam is lace in the decal's noise, opacity ≤ 0.6 (presentation; flag in the profile's B); nuclear whitecaps
  are separate. The ordinary wave's front is `waveRadius`, its dark edge smooth without a rise to the column radius.
- Soot of a fuel-less charge on water: `client-smoke.md`.

## Blast family by target
- `fx/smoke/BlastTarget`: ground, solid, slab over a void, water, air, from what the client knows, not "roof or not"
  (Artem 23.10). Support comes in the packet (`S2C.Blast.Support`, sent before the rays), computed by the server
  (`SlabBreach.support`: the breach rays' `locate` and `march` with one ray along the face normal inward, not along the
  course, since normal rays breach first; `Warheads.support` for a rule without events; also the normal and `lift`,
  charge at `pos − normal·lift`). The client has no slab rule of its own: one drifts (thickness from the blast point, not the face;
  `SurfaceBlocks.solid` for `SlabBreach.cell`: a Grad over a metre of planks
  shows a breach the server does not make). GameTest `BreachGameTests` holds packet = breach (planks, stone,
  half-blocks, crown over the exit, obsidian, oblique strike, `obliqueMissileOnTwoMetresOneDecision`).
- No support in the packet (repeat before the field, no server, charge not at a face): by substance
  (`BlastTarget.Matter.loose`), support solid. Packet support is contact: family, mass and cold dust do not depend on
  height over relief (a far tile without the house made a roof breach an air burst,
  `BlastTargetSupportTest.serverContactOutranksCoarseHeight`); air burst only without support.
- Destroyed mass: the bowl law by `GroundMaterial.soil()` × bulk density (slab: breach √(R² − t²) × t). Its cold dust is
  born at the blast point (`BlastTarget.atFace` → `GroundDust.crushed`, height 0; relief only for run-off; the wave's dust from relief heights as they are;
  `crushedDustStartsAtTheFace`). Cloud dust = mass × fines (`Matter.fines`: loose and planks `DUST_LOFTED` 0.02,
  cohesive 0.1 ⚠: concrete and stone bowls are crushing zones; 0.02 gave concrete less dust than ground).
- Three colours: surrounding surfaces (`CloudModel.Blobs.ground`, stem `dustColour`), the target (`Blobs.crushed`,
  `Matter` r, g, b), the cloud a mix by `CloudModel.capMatterShare` (by attenuation).
- Near ejecta (`BlastEffects.ejecta(level, model)`): ground and solid clods/chips by `Ejecta.pieces`; slab crumbs from
  the charge face (breach-ejecta law ⚠) and a spall from the back face along the face normal on any course
  (`BlastTarget.spall`: one-dimensional Gurney sandwich; plug `BlastTarget.plugSpeed` ⚠ upper estimate;
  `spallLeavesThroughTheServerHole`); air nothing. Only its own share flies as chunks (`BlastTarget.clods`: ground
  `Matter.clods` of ejecta; solid and slab all ejecta without dust).
- Ground ejecta curtain: `fx/smoke/Ejecta` at the `FarBlasts` event at any range, the same Housen law as near clods: 8
  jets (azimuth and angle ±10° by seed), 3 segments each by volume share (log-equal from (0.2)³), one instant's
  substance on a chord, section = angle spread × path, at least ¼ crater radius; fallen matter is not drawn. Its light
  is grains (`Matter.extinction` 3Q/(2ρd) → `SmokeGrid.dustK` by dry fines' colour, not the block's, which drew black
  legs); clods tens of cm across hardly hold light and are near particles. Mass: air + ground = grains, ejecta + dust =
  crater, chunks + grains + dust = mass (`EjectaTest`).

## Front litter and front dust
- `fx/FrontLitter` over grass: at front arrival (a `Fragments` piece's delay, arrival by `ChemicalFront`) blades, sod and
  leaves tear off where u* behind the front exceeds the sod threshold (`nuclear/model/BlastLitter`, `DustModel.friction`,
  ~1 psi; an air burst's ring starts farther out). Throw speed resisted over the positive phase (`BlastLitter.kick`,
  integrated in small steps); pieces land within half a metre. Upward launch angle (19–35°), piece size and count
  (`PER_M2`, `MAX`) are presentation, throw speed kept. The throw is an exact step at mid-step wind (`BlastLitter.STEPS`,
  second order, < 0.2 % off: 400 semi-implicit steps for 900 pieces took 4–8 ms in the birth tick). A piece's wait
  rounds up so it never leaves before the front.
- `FrontDust` is coarse grit (120 μm `DustModel` bin, 0.745 m/s): the phase ends the presentation and it falls out as
  exp(−v·t/h). Presentation: mixing height 1.3 m, vertical thickness 0.5, billow ≤ 0.8 (0.08 invisible; 2.8 a brown
  wall). The source's reserve is finite and does not grow as the billow widens. A billow at the leading edge takes no
  thicker than the grown layer and `EDGE_TAU` (else an opaque point) and stands on the ground.
- Patch grid `STEP` along and across the ring (σ 0.6 steps), at most `PATCHES` per blast and `ALL_PATCHES` across
  blasts (`FrontDust.share`): past it the blast with the larger share thins first, oldest, then farthest; thinning
  halves along the arc or by rings (≥ 3 groups a ring) into one patch of equal mass at the centre of mass, so the ring
  stays covered (`FrontDustTest.sharedLimitHoldsWithoutLosingTheRings`). Nothing to thin: a new one draws no dust. A
  patch under 0.004 at its centre leaves an empty billow; the source ends with the last (~10 s). Its ten capsules are
  ten ring sectors (`FrontDust.order`, `client-smoke.md`).
- Colour is albedo from screen colour (`SmokeGrid.dustAlbedo`) as for all sources (screen colour drew grey doughnuts),
  dry light soil ω' ≈ 0.9 (est.). Wind is the air's at stripping; no dust before arrival. This presents the stripped
  cover, not the `GroundDust` layer's mass or settling; bare ground stays with
  `GroundDust`.
- Ordinary front refraction is boosted after projection (weak up to 24×, the sum smoothly capped at 3 px;
  `chemicalFrontScale` in `fx_heat.fsh`, `ChemicalFrontGlslTest`): boosting dn before the optics drew a white glare dome.
  In `HeatPass` it is `chemicalFront`, not the nuke's slot; `FarBlasts.front` and the nuke's refraction are unchanged.

## Condensation
- `fx/smoke/Condensation`: shock heating, isentropic expansion behind the positive phase, saturation by Magnus (15 °C)
  with condensation heat; no RH = 0.3 threshold or static hemisphere. Negative phase continues Friedlander (b = 1) to
  8 t₊, smooth end, rarefaction at most half an atmosphere (est., unverified approximation for TNT). Outer reach at
  20 kPa is a conservative shown area: equilibrium saturation without droplet growth time gives no reliable far edge,
  especially at RH = 1. Droplets are shell puffs, never past the current front even at the 4σ edge. The nuclear Wilson
  cloud does not use this.

## Blast time
- `BlastTime`: a monotonic counter on `ClientTickEvent.Pre`, births in the same counter, tick fraction from the frame (a
  post-tick counter aged an event by a tick: the Shahed's front stood at 26 m on its first frame).
  `BlastEffects.Timeline` never plays age 0 twice in a tick. It ignores world time packets; an unseen jump advances it
  once (`CountedJump`, `client-smoke.md` Time): an effect ends in one tick instead of looping over elapsed ticks.
