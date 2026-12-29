---
paths:
  - "mod/src/main/java/ua/zentix/incoming/client/fx/smoke/BlastTarget.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/smoke/Ejecta.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/smoke/WaterBlast.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/smoke/Puffs.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/smoke/Condensation.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/smoke/FirePlume.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/FireSmoke.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/FuelBurn.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/FireWatch.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/FrontLitter.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/BlastTime.java"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/BlastTarget*"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/Ejecta*"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/Water*"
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
of ordinary weapons. Fireball: `client-blast-cloud.md`; the smoke and dust themselves: `matter.md`; thin smoke and past
strikes: `client-smoke.md`; the effects layer: `client-fx.md`.

## Fire, fuel and their smoke
- Fire particles are baked animation only: `Fx.fire` plays the flame loop (`FxAtlas.flame`, JangaFX "Small Campfire",
  CC0, `tools/bake_fx` flame-vdb: 32 frames at 30 fps from a random start, blended along motion vectors,
  `FxQuads.flameMix`, upright); `Fx.fireball` the fireball's burning frames. A motor start (booster ignition, Grad tube
  rear and exit, SAM canister) is one burst sized by its motor (`Exhaust.burst`: ball radius half the afterburning
  flame); the SAM's flight flame is its plume alone. `Fx.flash` is for electric arcs only. Sparks scale with the charge
  (`Explosions.sparks`, W^⅔); lava pops only with fuel (`BlastEffects.fuelDrops`); `FireFramesTest`.
- Crater fuel follows `nuclear/model/FuelPool` (fuel share 0.25: Sandia, 25–50 % for a steep
  impact; the crater's area; burn-out `FuelPool.Fuel.poolBurn` × 0.2 for a thin layer, Mealy et al. 2011: Shahed
  ~2.5 min at ~2 MW, a missile ~16 min). It burns, smokes and lights by the fires
  library (`fire.md`). The rest of this item and the next is only for recordings made before it, which carry `S2C.FuelFire`:
  Minecraft fire on the blocks. From 0.8 of draw distance, where fire blocks melt, the
  far flame body, and at any range glare and veil, come from `FireSmoke.far`; substation oil has no fire blocks,
  its body comes from there at any distance. Flame light on the
  world stays `HeatPass` (`FireSmoke.heat`, from the middle of the burning cells): block light 15 dies within ~14
  blocks, a 2–3 MW flame lights tens of metres at night.
- Fuel smoke and sound of those recordings start at the client from `S2C.FuelFire` (`BlastEffects.fuelFire` → `FireSmoke.fuel`,
  `FuelBurn`): hearth `FireSmoke.pool` over the burning cells (`FuelPool.share` by age × the share of cells still to
  burn by the law; a smaller area takes `WeaponSpec.pool(lit)` as on the server), its smoke (every `FireSmoke.PERIOD` ticks a
  second's heat and soot go to the engine, `MatterGame.fire`), flame light on particles (`FxLights`) and the `CraterFire` hum. A new state of the same crater (glass, filled, flooded) carries hearth and hum over and cuts the area; when
  all is over the hearth goes out (`FuelBurnTest`). No packet (late joiner, out of range): no hearth, only world fire.
  On water the server makes no fuel cells. `blast_effects` = false turns all of this off.
- `FireWatch` watches fire only at nuclear detonations (the burning city's hum, `NukeAfter`); crater fuel is not in it.
- Visible flame light (far oil body, light on particles and world) comes from luminous soot (`FirePlume.flameLight`:
  140 kW/m² luminous part per Mudan–Croce, flicker ⚠ 200 K, ~0.1 of a white wall, orange), not `FLAME_K` of the mean
  flow.
- Blocks a strike set alight burn by the fires library, flames, smoke and light included (`fire.md`): nothing here draws
  them. Other fire on blocks is the game's or the fires mod's (AGENTS.md mod boundaries). Mod hearths are fuel only (`FireSmoke.Fuel`): crater fuel and a knocked-out substation's
  transformer oil (`FireSmoke.Fuel.OIL`, ~3.6 MW, while `SubstationBlock.out`; a later joiner learns it from the
  block's random tick, `ClientHooks.substation`). Hearth flames and burning debris light particles and puffs
  (`FireSmoke.lights`, `Exhaust.lights` → `FxLights`).
- Fuel smoke and sound are one-off events: a Flashback seek does not bring them back (`Replay`: a seek's one-off event is
  the past); block fire replays as recorded.

## Puffs
- What a moving thing sheds is a trail of `fx/smoke/Puffs` (`ThinSmoke.Source`): each puff a `Thermal` of its own heat, life by thickness across
  (`CloudModel.SEEN`); thermals of one buoyancy and radius within √2 share one calculation (`Puffs.thermal`, ~2.7 ms
  each).
- The trail is strip pieces between chain neighbours (matter per metre
  = each puff's mass over its share of the axis, placed along by path and `CHAIN_FLOW`), drawn as a ribbon
  (`client-ribbons.md`). A run ends as a tube does; a puff fades over its last `END_FADE` of life (a dense strip's end was cut at depth 3 every
  0.1 s). A clod's and a booster's puffs come in over `Exhaust.SHED_RISE` (`Puffs.rising`): whole at birth, the first stood as a
  black ball and the trail grew by bars. All trails hold at most `TRAIL_PUFFS`; a strike's burning drops one source (100 strikes: 34 000 pieces,
  35 ms → 2 845, 2.4–3.7 ms). Trails: burning debris (`Exhaust.debris`: a tree's face `FirePlume.BLOCK_WATTS` per
  0.1 s of path), loose clod dust (only `BlockTags.MINEABLE_WITH_SHOVEL`: stone and planks shed none, BLASTSEQ D12;
  `Exhaust.CLOD_DUST_PER_M`, est.), a spent booster's smouldering nozzle (`Exhaust.SPENT_SMOKE_PER_S`, est., first
  3.5 s; the trail reaches the case where the frame draws it, `Puffs.from`: its end stood between two puffs and jumped with each); `PuffsTrailTest`.

## Water blast
- `fx/smoke/WaterBlast`: size Swisdak 1978 table 14 (charge and reduced depth; reduced safety margin, est.), time ballistic
  √(2H'/g). H and R are the visible plume. The column and its mist are the explosions library's (`WaterBlast` there, at full height), clods
  are particles (`BlastEffects.splash`), the wave and foam the decal's.
- Surface and depth from the client's chunk (`FarBlasts.water`; no chunk: contact charge on deep water); jets start at
  the surface, not at a submerged charge.
- Foam and wave ring: `WaterDecal` (group speed capped at √(gD)). Ordinary foam is lace in the decal's noise, opacity ≤ 0.6
  (presentation; flag in the profile's B); nuclear whitecaps are separate. The ordinary wave's front is `waveRadius`, its dark edge
  smooth without a rise to the column radius.
- Air is the world's (`FarBlasts.humidity`), not saturated: saturated draws a 40 m Wilson cloud (`WaterBlastAirTest`).

## Blast family by target
- `fx/smoke/BlastTarget`: ground, solid, slab over a void, water, air, from what the client knows, not "roof or not"
  (Artem 23.10). Support comes in the packet (`S2C.Blast.Support`, sent before the rays), computed by the server
  (`SlabBreach.support`: the breach rays' `locate` and `march` with one ray along the face normal inward, not along the
  course, since normal rays breach first; `Warheads.support` for a rule without events; also the normal and `lift`,
  charge at `pos − normal·lift`). The client has no slab rule of its own: one drifts (thickness from the blast point, not the face;
  `SurfaceBlocks.solid` for `SlabBreach.cell`: a Grad over a metre of planks
  shows a breach the server does not make). GameTest `BreachGameTests` holds packet = breach (planks, stone,
  half-blocks, crown over the exit, obsidian).
- No support in the packet (repeat before the field, no server, charge not at a face): by substance
  (`BlastTarget.Matter.loose`), support solid. Packet support is contact: family and mass do not depend on
  height over relief (a far tile without the house made a roof breach an air burst,
  `BlastTargetSupportTest.serverContactOutranksCoarseHeight`); air burst only without support.
- Destroyed mass: the bowl law by `GroundMaterial.soil()` × bulk density (slab: breach √(R² − t²) × t); its airborne fines
  are `Matter.fines` of it (loose and planks `DUST_LOFTED` 0.02, cohesive by the contact-blast measurement, `BlastTargetTest`).
- Near ejecta (`BlastEffects.ejecta(level, model)`): ground and solid clods/chips by `Ejecta.pieces`; slab crumbs from
  the charge face (breach-ejecta law ⚠) and a spall from the back face along the face normal on any course
  (`BlastTarget.spall`: one-dimensional Gurney sandwich; plug `BlastTarget.plugSpeed` ⚠ upper estimate;
  `spallLeavesThroughTheServerHole`); air nothing. Only its own share flies as chunks (`BlastTarget.clods`: ground
  `Matter.clods` of ejecta; solid and slab all ejecta without dust).

## Front litter
- `fx/FrontLitter` over grass: at front arrival (a `Fragments` piece's delay, arrival by `ChemicalFront`) blades, sod and
  leaves tear off where u* behind the front exceeds the sod threshold (`nuclear/model/BlastLitter`, `DustModel.friction`,
  ~1 psi; an air burst's ring starts farther out). Throw speed resisted over the positive phase (`BlastLitter.kick`,
  integrated in small steps); pieces land within half a metre. Upward launch angle (19–35°), piece size and count
  (`PER_M2`, `MAX`) are presentation, throw speed kept. The throw is an exact step at mid-step wind (`BlastLitter.STEPS`,
  second order, < 0.2 % off: 400 semi-implicit steps for 900 pieces took 4–8 ms in the birth tick). A piece's wait
  rounds up so it never leaves before the front.
- The torn cover's dust is no particle and no source of its own: it is the wave's own release (`LandBlast.wave` of the explosions library),
  one footprint with the litter (`BlastLitter.tearsTurf`). Never a second, presentation-only grit ring beside it.
- Ordinary front refraction is boosted after projection (weak up to 24×, the sum smoothly capped at 3 px;
  `chemicalFrontScale` in `fx_heat.fsh`, `ChemicalFrontGlslTest`): boosting dn before the optics drew a white glare dome.
  In `HeatPass` it is `chemicalFront`, not the nuke's slot; `FarBlasts.front` and the nuke's refraction are unchanged.

## Condensation
- `fx/smoke/Condensation`: shock heating, isentropic expansion behind the positive phase, saturation by Magnus (15 °C)
  with condensation heat; no RH = 0.3 threshold or static hemisphere. Negative phase continues Friedlander (b = 1) to
  8 t₊, smooth end, rarefaction at most half an atmosphere (est., unverified approximation for TNT). Outer reach at
  20 kPa is a conservative shown area: equilibrium saturation without droplet growth time gives no reliable far edge,
  especially at RH = 1. It follows the pressure and is not carried by the air, so it is no engine matter: a ribbon ball of `ThinSmoke.fog` a
  direction, holding its shells' water, left out where the hot products are. The nuclear Wilson
  cloud does not use this.

## Blast time
- `BlastTime`: a monotonic counter on `ClientTickEvent.Pre`, births in the same counter, tick fraction from the frame (a
  post-tick counter aged an event by a tick: the Shahed's front stood at 26 m on its first frame).
  `BlastEffects.Timeline` never plays age 0 twice in a tick. It ignores world time packets; an unseen jump advances it
  once (`CountedJump`, `client-smoke.md` Time): an effect ends in one tick instead of looping over elapsed ticks.
