---
paths:
  - "mod/src/main/java/ua/zentix/incoming/client/fx/plume/**"
  - "mod/src/main/java/ua/zentix/incoming/client/far/FarFlightView.java"
  - "mod/src/main/java/ua/zentix/incoming/client/far/TrailPoints.java"
  - "mod/src/main/java/ua/zentix/incoming/client/far/SmokeRibbons.java"
  - "mod/src/main/java/ua/zentix/incoming/strike/ThrustCurve.java"
  - "mod/src/main/java/ua/zentix/incoming/entity/BoosterLifetime.java"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/plume/**"
  - "mod/src/test/java/ua/zentix/incoming/client/far/Trail*"
  - "tools/ribbon_noise_gl.py"
---

# Projectile flame, booster and trail

Flame, thrust, hot nozzle, spent boosters and the trail ribbon; the effects layer that draws them: `client-fx.md`
(its layer rules apply to every quad written here).

## Flame
- One flame model near and far from one record, `fx/plume/Flame`, derived by `FlameModel` from the spec's motor
  (`ClientWeaponSpec.Stage.motor`, `fx/plume/Motor`) at the projectile's height, cached in 50 m steps (`BlackBody` runs
  200 iterations). Far, the jet is the near jet's own layout (`PlumeRenderer.far`); a piece under a `Sight.MIN_PIXELS`
  spot widens with its light thinned. The equal-area disc (`Flame.lightRadius`) gives only glare, veil and light on
  smoke (`FxLights`): drawn as the body it was a round orange spot on a 27 m streak (`DistantJetTest`). The light's
  middle is the flow centre (`Flame.middle`), the tail's light ends at `Flame.tailEnd`.
- Jet and distant light share one eye adaptation (`FarView.exposure`), else brightness jumps at 0.8 of draw distance.
- The plume draws in the layer after the world (`PlumeRenderer.collect`), never `RenderType.eyes`: under Iris that goes
  through the pack (Complementary ×1.5^1.5, clouds and haze over it) and a plume 75× a white wall came out a pale scrap
  (`PlumeRendererTest.fireIsNotDrawnThroughTheShaderPack`). Screen light of a self-luminous source is `Sight.onScreen`
  (also the distant core `FarSprites.core`). The frame forgets plumes at `PlumeRenderer.endFrame` and when the layer
  did not collect; nothing is drawn from aboard. Sorted over its own exhaust smoke (⚠ no self-absorption). No shock
  diamonds: the afterburning sheath is 10–1000× brighter.
- Light (`Sight.light`): glare and veil at any distance; from 0.8 of draw distance the core replaces the plume by
  `FarView.farShare`. The entity appears at the edge of draw distance where fog eats the plume, so the light must not
  be distance-only.

## Booster
- Stage thrust over time: `strike/ThrustCurve` (`Airframe.thrust`): rise in 6 ticks, shelf, decline; grain tail burnout
  ⚠ est. 5 % of work, Saint-Robert pressure. Below critical pressure the flame holds and light scales with flow
  (`Flame.dimmed`): the fully expanded jet law has zero velocity there. Flame, smoke light, launch dust
  (`Stage.flow`) and sound (`Noise.Rocket.curve`) follow the share; ⚠ the trail does not thin in decline
  (`FlameModelTest.boosterLightFadesWithoutSteps`, `ThrustCurveTest`).
- Hot nozzle `fx/plume/NozzleGlow`: wall conduction on an explicit grid with the node on the surface, one surface
  balance continuous in thrust share (a switch at burnout gave a ~280 K step); 80 carbon-fibre and 40 graphite nodes, a
  step under a quarter of the table step and a tenth of the decline (coarser runs came out 90–125 K cold;
  `NozzleGlowTest` against a 3× finer grid). Real time (`NozzleGlow.seconds`); the table is computed in the background
  (`ClientWeaponSpec.nozzleGlow`: ~0.1 s, a frame hitch on the render thread). Drawn by `PlumeRenderer.glow`
  (`FarSprites.glowPlate`, throat through the exit `Shine.throatSeen`); under 1.5 px a camera-facing blob. The hull does not glow (heat shield inside). Smoke near a
  glowing entity comes only from the layer (`Exhaust.spent`): vanilla translucent particles write depth and hide what
  the layer draws behind. Close-up: sandbox `spent <weapon> [height]`.
- Empty booster cleanup is not physical (`BoosterLifetime`): grid, shadow and nozzle fade together over 2 s, a second
  before the server removes it (5 s after a fall, 20 s after separation); visibility applies after tone mapping. Birth
  and removal times are synced so a late tracker does not restart cooling
  (`NozzleGlowTest.cleanupCannotRemoveAVisibleHotNozzle`, `BoosterGameTests`). Gravity acts on a grounded booster each
  tick: `move` with zero Y resets `onGround` and the body tumbles again, flickering the nozzle.

## Trail
- A trail is the engine's matter where it is a few of the engine's cells wide, and a ribbon where it is thinner or too faint to have a body (`FAINT`: Grad's; `FarFlightView.share`,
  taken where it is laid; between the two both carry a part). A tick of it is a source (`MatterGame.trail`) that gives way to all other matter, laid along
  the run its jet makes in that tick, down to the ground at most (`Jets.RUN`): laid at the nozzle, the smoke of a missile still standing became a ball on a thin neck. While the engine cannot run it is all ribbon.
- The ribbon goes along nozzle path points (`FarFlightView`, law `fx/plume/TrailModel`), not puffs; everything
  age-independent is computed at the point's birth (a frame walks thousands). One world wind (`base/api/Wind`, client
  `fx/ClientAir`); place correction `base/api/LocalWind` per 4-block cell, base from the source itself
  (`ClientAir.site(x, y, z)`): blast clouds and fire trails take it, projectile debris does not.
- The ground's share of a launch (`fx/smoke/LaunchJet`, Papanicolaou–List, a ramp, only while the booster burns) is the engine's
  matter (`MatterGame.jet`: smoke, heat, push, the dust of the pad); the trail keeps the rest. The jet column to the ground
  (`LaunchJet.column`) is laid after the jet leaves the ground (else empty below ~38 m), rises linearly by heat (not physical; else
  folds).
- Off-frame pieces, nodes and ends are skipped with byte-identical frames (`TrailCullTest`, `TrailCostTest`).
- Ribbon (`FarSprites.ribbon`, `fx/layer/RibbonNoise`, `fx.fsh` `ribbonAlpha`): a camera-facing strip drawing the law's
  Gaussian tube to `RibbonNoise.EDGE_TAU`. Seen along itself a piece becomes its disc (`endOn`; strip and disc share the
  piece's depth, not its opacity, else a dense trail lets the sky through and flips when its pieces are cut anew); an eye inside a strip's
  half-width fades it into the frame's veil (`EyeInSmokeTest`). Joins on mitres with the inner side bounded (`miterIn`,
  `FOLD`; else bow-ties and needles), reflex corners split; quads projective across (Reed 2012; affine kinks,
  `RibbonDiagonalTest`); sharp turns or widening use Hermite pieces (`curve`; one disc per piece: sub-piece discs cost
  1.4–1.7× CPU, `StandSalvoTest`). Every end is a tube end (`Draw.taper`,
  `TubeEndTest`).
- Ribbon sun (`ribbonSun` ↔ `RibbonNoise.sunShare`, `RibbonLookTest`): two-stream slab at the half-opacity depth; the
  light's parts ride the vertices (`FarSprites.sunWord`, screen derivatives facet every quad); beam path `SUN_PATH` 7σ
  (not physical). presentation: lump relief (`ribbonSunLump` ↔ `sunLump`, about one optical depth at any thickness,
  `ColumnReliefTest`).
- A trail over 5 m wide has billows of its own, from 32 m down and no wider than itself (`ribbonBillow`, `fx.fsh`; whole at 12 m): its clumps are averaged away where it is seen along itself (an interceptor's base from below was a grey film), and an ICBM's
  column a minute old, close to the player, was a smooth pink pillar before its own strike. A ball behind so thick a trail lights its far side (`balls`, `fx.vsh`).
- Clump noise moves matter, never adds it (`RibbonNoiseTest` within 5 %, `tools/ribbon_noise_gl.py`): lattice turned
  `TURN` off the axis (aligned strung lumps), samples standardized by local spread and kurtosis, octaves under two pixels
  fade to their mean; an unbroken trail's thinnest clump is a quarter (`LEAST`). Break-up is the law's (`TrailModel.torn`, intact while τ₀ ≥ `INTACT`). Colour per opacity from a
  finite two-stream slab (`Smoke.perOpacity`, `GradRibbonTest`). A tube under `Sight.MIN_PIXELS` widens with depth
  lowered and fades over its last doubling (`RibbonFadeTest`). Puff trails reuse ribbons (`SmokeRibbons.strip`).
- Shahed-136 and cruise-missile trails only while the booster burns (`FarLookTest`). Matter nearer the nozzle than the
  torch is still flame (`TrailModel.emerged`, by path flown). Matter per metre is the real flow over the real path
  (`Trail.inverseSpeed`, `FarFlightViewTest.gradTrailCoversTheRealBurnPath`); the Grad's burnout section is laid at game
  speed (not physical) and its ribbon starts on the first acceleration tick (`FarLook.ignition`). Point speed is the track's velocity; a gap the flight explains is bridged. Distant interceptor
  readings keep the entity UUID until `ended` (`SamTrailScreenTest`).
- Width is the jet's own spread by its momentum (`TrailModel.jet`; without it the ribbon was a third as wide as the engine's trail beside it), the rising thermal and relative dispersion (Richardson–Obukhov, capped by Briggs σ_y·σ_z); the rest bends the axis
  (`TrailModel.wander`); eddies shorter than the trail or 8 drawn nodes are dropped (zigzag), larger ones take their
  variance.
