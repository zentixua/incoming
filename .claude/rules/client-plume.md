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

Flame, thrust, hot nozzle, spent boosters and the flight trail ribbon; the effects layer that draws them: `client-fx.md`.

## Pitfalls
- The projectile's flame is one model up close and in the distance, from one record, `fx/plume/Flame`, which `FlameModel`
  derives from the motor of the spec (`ClientWeaponSpec.Stage.motor`, `fx/plume/Motor`) at the projectile's height: the
  core per Eldred, the afterburning flame of CO/H₂ to stoichiometry, the tail to the Draper point, the color from
  `BlackBody`, the brightness from the particles' ε × black body (cached by height in 50 m steps: `BlackBody` runs 200
  iterations). In the distance the jet is the near jet's own layout (`PlumeRenderer.far`: sheath, core and end discs; a
  piece narrower than a `Sight.MIN_PIXELS` spot is widened to it with its light thinned by as much). A disc of the jet's side
  area (`Flame.lightRadius`) at the parts' mean brightness gives only the glare and veil in the eye and the light on the
  smoke and ribbons around (`FxLights`); drawn as the body, it is a flat round orange spot 13–30 px wide on a climbing Grad
  by day, whose jet is a streak 27 m long and under 2 m wide (`DistantJetTest`). Eye adaptation at the jet and at the
  distant light is one (`FarView.exposure` of the layer's frame), or the brightness would jump at 0.8 of the draw distance.
  The jet's sheath (flame and tail) along the axis follows the model's law in places (`Flame.sheath`: ε(x)·B(T(x)), τ ∝ 1/x
  beyond the core, T beyond the flame ∝ 1/x up to the Draper point). The average brightnesses of the parts are the integral
  of the same law over the side area (`FlameModel.Jet.mean`). The middle of the light (`Flame.middle`) is the center of the flow (at
  the rocket's booster exit 4 m, not the 15 m middle of the length up to the Draper point: the light on the smoke landed as a
  yellow spot in the tail). The tail's light on the world runs to `Flame.tailEnd` (the same middle of the tail's flow).
  The layer draws the plume after the world (`PlumeRenderer.collect` from `FarRenderer.collect`). At render time the entity
  only leaves the frame's plume; the entity leaves nothing when seen from aboard. The frame forgets the plumes at the end of
  the layer stage `PlumeRenderer.endFrame`, and when the layer did not collect. Air haze is handled as for the distant light.
  It is not `RenderType.eyes`: under Iris everything up to the end of the world goes through the shaderpack (Complementary:
  “eyes” ×1.5 to the power 1.5, and the clouds and sky haze over what does not write depth), and by day the plume, 75 times
  brighter than a white wall, came out as a pale scrap at the nozzle (the RV2 gate, start from the side;
  `PlumeRendererTest.fireIsNotDrawnThroughTheShaderPack`). The screen light of a self-luminous source is `Sight.onScreen`
  (dimmer than white in linear space, and to the screen in sRGB; the same for the distant light's core `FarSprites.core`,
  which has no jump at 0.8 of the draw distance). The plume is the `far/glow` profile across it (soft edge, the same light),
  sorted at a length closer than its nearest corner, over the smoke of its own exhaust (glow and diffuse light add up, ⚠
  self-absorption is not counted; by quads the column's clouds had cut it in steps). “Diamonds” are not drawn: the afterburning
  flame around the core is 10–1000 times brighter than it. The light (`Sight.light`) of `FarFlightView` and of the entity:
  glare and veil at any distance, and the core of light replaces the plume from 0.8 of the draw distance (`FarView.farShare`,
  the plume fades by the same share).
  The projectile's entity appears on the client at the edge of the draw distance (the server cuts the tracking range
  of its own), and there the Minecraft and shaderpack fog eats the plume, and it has no glare: with the light only in the
  distance, the torch at the edge went out (scenario `flame-edge`).
- The thrust of a booster stage (Shahed, rocket) over time is `strike/ThrustCurve` (`Airframe.thrust`): reaching the regime
  in 6 ticks, a shelf, a decline to separation; the remains of the grain burn out in 5 % of the real work (⚠ an estimate;
  for the Tomahawk 0.6 s), with pressure per Saint-Robert p ∝ S^(1/(1−n)), n = 0.35. By the thrust share, the flame
  (`FarLook.stage(phase, age, curve)` → `Stage.share`, `FlameModel.at(motor, height, share)`: in the critical regime the same
  law for the motor with this flow `Motor.throttled`; below the critical pressure drop, the flame at it, and the light ∝ the
  flow `Flame.dimmed`: a fully expanded jet of the law there has zero velocity and infinite radius, and the light would grow
  toward the end of the decline), the light on the smoke and the world, the start cloud (`Stage.flow`) and the sound
  (`Noise.Rocket.curve`). The trail has shelves (⚠ not thinner at the decline). The light cut off by the phase went out in
  one tick (`FlameModelTest.boosterLightFadesWithoutSteps`, `ThrustCurveTest`).
- The hot nozzle of a booster is `fx/plume/NozzleGlow`: the temperature of the walls (the graphite throat insert, the
  carbon-fiber bell) by conduction through the thickness, an explicit grid. The surface is one balance, continuous in the
  thrust share s: the gas per Bartz h·s^0.8 to the recovery temperature, radiation outward through the gas in the nozzle
  (1 − ε_g)^s, air × (1 − s) (the “gas radiation” switch at the end of the work gave a step of ~280 K). The node sits on the
  surface itself (a half-cell, second order; with the node under the surface the graphite's warm-up converged slowly). There
  are 80 nodes in the carbon fiber and 40 in the graphite (a node thinner than the warm-up during the decline: with 20 the
  bell on separation came out 90–125 K colder). The step is no bigger than a quarter of the table step and a tenth of the
  decline (the carbon fiber's stability step is 0.1–0.3 s: the decline passed within one step). The test compares against a
  grid three times finer in time and thickness. The light is ε × black body. The time is real: the game-speed shelf is
  compressed into real time (`NozzleGlow.seconds`), and a separated stage is taken from the end of the work (`spent`), with
  separation being the same instant of the table. The table is computed in the background at the first booster
  (`ClientWeaponSpec.nozzleGlow`: for the Shahed about 0.1 s of computation, which in the render thread would be a frame hitch).
  The effects layer draws it (`PlumeRenderer.glow`, `FarSprites.glowPlate`): the circle of the cut in its plane (from the side,
  a segment), and the throat circle at its depth as a fraction, visible through the cut (`Shine.throatSeen`). In front of the
  cut there is nothing. A spot smaller than one and a half pixels is a round blob facing the camera (a circle stretched from
  the edge would be a needle thinner than a pixel). The hull does not glow (the heat shield is inside). There are no steps in
  the law or the table (`NozzleGlowTest`). Smoke near an entity with glow comes only from the effects layer (`Exhaust.spent`):
  vanilla semi-transparent particles write depth, and everything the layer draws behind them (nozzle, flame, fire) vanishes
  entirely rather than dimming.
  The close-up is the sandbox verb `spent <weapon> [height]`.
- Cleaning up an empty booster is not physical (`BoosterLifetime`): the grid, the shadow and the hot nozzle fade out together
  smoothly over 2 s, a second before the server removes it (5 s after a fall or 20 s after separation). The renderer passes
  one visibility into the alpha of `WeaponModels.TRANSLUCENT` and into `PlumeRenderer.glow` (after the tone mapping; otherwise
  a disc overexposed at night would stay white almost to the end). The temperature and color stay per the law. The birth time
  and the removal time are synchronized: a late tracking does not restart the cooling; protocol 40.
  `NozzleGlowTest.cleanupCannotRemoveAVisibleHotNozzle` checks the night light in the last frame; `BoosterGameTests` checks
  the real removal after a fall, at the limit, and under the bottom of the world, and the initial data of a late observer.
  Gravity acts on a booster lying on the ground every tick: `move` with zero Y resets `onGround`, and the renderer tumbles
  the already fallen body again a tick later, flickering the nozzle. The same GameTest checks this before removal.
- The projectile's trail is a ribbon along the path's points from the nozzles (`FarFlightView`; the law is `fx/plume/TrailModel`:
  the mass per meter from the flow and the projectile's speed, the thickness against the Koschmieder threshold, spreading and
  bends of the axis by the Pasquill class, the rise of linear thermals, inversion by Schmidt–Appleman; everything that does
  not depend on age the point receives at its birth, since a frame walks thousands of points), not puffs. The wind is one per
  world (`util/Wind`; on the client `fx/ClientAir`; the same for the nuke). Near the ground the place correction
  `util/LocalWind` applies (buildings and canopies per Macdonald 1998, the street, a hill per Taylor–Lee; one per place,
  `ClientAir.site`): the blast cloud with dust and haze (`CloudModel.Air.site`) and a fire's trail take it, while the debris
  of projectiles does not. The place cache is per 4-block cell: the source's surface height (`LocalWind.base`) comes from the
  source itself (`ClientAir.site(x, y, z)`), not from the cell. The thermal measures height from the burst point, and its air
  is lifted to the height of the explosion (`CloudModel.Air.lifted`). The dust skirt (`GroundDust.channel`) runs over open
  ground: from the arc of a ring where a wall above the impact by `WALL`, the mass leaves for the open arc of the same ring,
  and the puff of a sector goes to the middle of the open arc, the range being the same area as in the field (along a street
  farther, but no more than `REACH_MAX`). The puff of a sector runs over open ground in an unbroken chain of places
  (`GroundDust.open`: a step no more than `CHAIN_STEP`; the path of the puff starts at the same place). Below the roofs, the
  part of the debris transverse to a street's axis stays on the puff's path in steps (`GroundDust.canyon`, the axis is `axis`,
  Dobre et al. 2005), and the debris and the growth into a wall above the middle of the puff likewise; the remainder at the
  edge of the street is `out`. Walls are counted from the ground around (`GroundDust.floor`: an impact into a crater or a pit
  does not make the edges and the field around them walls). Particles are pulled toward the air's velocity (`FxParticle`). Seen along a piece, a strip degenerates
  (a “stick”): by its world sine to the ray (`sine`; folded, far pieces lie across it) it is its disc (`endOn`).
  An eye within the strip's half-width of a piece's axis fades the strip (a plane through the eye: a grey “sheet”) and
  hands that matter to the frame's veil, Gaussians along the piece ray by ray
  (`RibbonShape.inside`, `Draw.veilPiece`, `EyeInSmokeTest`). While the jet hits ground before its
  Mortonian length (`LaunchCloud.groundShare`: 1 to 0 over a factor 5 of reach/L_M centred on it, Papanicolaou–List,
  not a switch; only while the booster burns), that share of products forms the launch cloud
  (`fx/smoke/LaunchCloud`: thermal `Thermal`, dust by the ground's looseness; rebuilt when its heat grows ×1.25;
  drawn by its matter rows). A jet striking a cloud still on the ground (its thermal's
  centre within its radius, the jet's ground point inside, fed within 2 s, `LaunchCloud.joins`) feeds it, so
  one cloud serves several flights (each keeps its own `share`, `impinging`, `cloudMotor`); a Grad salvo: a cloud
  per ~1.4 s, not per rocket (coincident clouds' own billows blur). The dust near the ground is carried by the wall jet `fx/smoke/WallJet`: the
  share by azimuth per Hasson–Peck, equal shares by the inverse Kepler equation, the entrainment r⁴ ∝ ∫i dt (by the flow's
  history: I·t − Σ dI·τ), until the wind overtakes it. A dust puff is a segment along the jet's horizontal share, middle and spreads
  from the entrained dust's moments (`WallJetTest`). Points laid then are its
  (`TrailPoints.cloud`). Their ribbon carries the rest and the column of the jet itself to the ground (`pointMatter`;
  `LaunchCloud.column`: ṁ/u(x) per meter, u(x) = u₀·B·d′/x, Pope), at the nozzle's place, after the jet lets go
  of the ground at the place it had (else nothing below ~38 m). They bend with the trail's axis, rise by the heat share the
  ground leaves, linear (not physical; else folds), take no budget room.
  Off-frame pieces, nodes and ends (`unseen`: `REACH` half-widths + 5σ outside the view cone) are skipped; neighbour
  shares, `optics` only for drawn ones; frame byte-identical (`TrailCullTest`, `TrailCostTest`).
  The ribbon is the trail at every width (`FarSprites.ribbon`, `fx/layer/RibbonNoise`, `fx.fsh` `ribbonAlpha`): a
  camera-facing strip whose fragments draw the law's Gaussian tube seen across, τ(y) = τ₀·e^(−y²/2σ²), out to where the
  depth falls to `RibbonNoise.EDGE_TAU` (3–5σ; τ₀ in the `Emit` byte). Pieces are a strip's width long or more
  (`anchor`, `Puffs.keepNodes`: 4σ grid; drawn, ≥ the half-width, `wide`), meet on the bisector of their across vectors
  and a mean tangent (`mitre`, `miterX`, `tanX`), a sharp turn's inner side kept within each piece's length across the view ray (`miterIn`, `seenLength`, `FOLD` 0.4 an end: a
  piece seen along itself is a sliver, its end edges cross: a bow-tie, a needle; `curve`'s ends keep it; concave, split at the
  reflex corner, `reflex`); a hairpin ends both. A node's strip share is all its pieces' (`End.strip`: a mitre's lesser,
  an end's its piece's); a piece's rest is its disc (`blob`: its matter on its screen span as C(x+h) − C(x−h), C
  smoothstep ±√5σ: rows sum flat; ramps apart and under 12 px: 1 piece, else 4; lit around its axis,
  `capsuleSun`). Quads are projective across (Reed 2012: ends along their rays at depth ∝ 1/half-width; affine, each kinks on its diagonal, `RibbonDiagonalTest`). Turns > 8° on screen, or a strip
  widening > 1.15: Hermite pieces (`curve`, not for a disc-only piece; one disc, `End.lays`: one a sub-piece 1.4–1.7× CPU,
  `StandSalvoTest`). Every end (trail, hairpin, `elbow`, puff run) is a tube's end
  (`Draw.taper`: depth Gaussian along as across), across the view ray, lit as the tube; a piece at an end narrowing on
  screen past the tilt sines is its disc (`End.tip`; `SamLaunchTrailTest`, `TubeEndTest`). Direct light
  (`ribbonSun` ↔ `RibbonNoise.sunShare`, `RibbonLookTest`): at the half-opacity depth, through the tube toward the light, a
  two-stream slab of ω' (s in the fog byte); lit = 1 − w + w·T, w `FxSun.w`; the light's parts across the tube
  ride the vertices (`FarSprites.sunWord`, `UV2`: screen derivatives faceted every quad); an end disc takes the centre's.
  The beam's path is `SUN_PATH` 7σ (not physical: with 1/f a tiny sun part across picks the lit side). Within `SUN_ALONG` 20° of the axis the clumps' and relief's spread is √(f/`SUN_ALONG`), the relief fading to the
  beam's tube share, a thin lump taking ≤ along·(⅓ + ⅔·along) of it; past it whole
  (`SunlitReliefProbeTest`).
  presentation: the lumps' relief, the clumps half a cell toward the light and their rise over the place (`ribbonSunLump` ↔
  `sunLump`): a rise adds the tube's matter over half a cell at the matter shown (`RELIEF` √(ln 2/π) × τ·e^(−r²/2)), about
  one optical depth at any thickness (a share of the centre depth ringed launch columns, `ColumnReliefTest`). A clump factor
  of mean 1 (value noise over across, along and age, cells of 4/16/64/256 m by width, two levels cross-faded, the lattice
  turned `TURN` 0.5 rad off the axis: aligned, it strung lumps at one period; each sample standardized by the noise's local
  spread and its mean kept 1 by its local kurtosis (`valueCumulant`; on lattice planes it clips less than a normal noise); an octave finer than two pixels fades to its mean, and its contrast falls as a ray along the tube averages
  `DEPTH` 2σ of matter over 1/sine cells, `through`; cells per σ drew streaks) moves matter, never adds it
  (`RibbonNoiseTest`: within 5 % at any break-up; `tools/ribbon_noise_gl.py`).
  Break-up is the law's (`TrailModel.torn`: 0 while τ₀ ≥ `INTACT` 0.1, BM-21 trails whole ~10 s; 1 at the
  threshold, logarithmic between; `RibbonNoise.clump` shifts its mean so a fully torn trail is half clear air).
  Colour per opacity is the finite slab's in two streams (`Smoke.perOpacity`: thin → ω', thick → R∞; `GradRibbonTest`). A tube narrower than `Sight.MIN_PIXELS` is drawn that wide with its depth
  lowered by as much, and fades out over the last doubling of depth before the threshold (`FarSprites.Ribbons.end`; a cut blinked
  torn clumps off, `RibbonFadeTest`). Pieces enter the plan and fill budget (below); wide ones draw at
  half resolution. Puff trails (`Puffs.trail`, below) are the same ribbons through `Sink.strip` (`SmokeRibbons.strip`; `StripJoint`: no across vector across runs;
  never `MatterRows` capsules). Shahed-136 and cruise missile trails only while the booster burns (`FarLookTest`).
  Matter nearer the nozzle than the visible torch (`TrailModel.emerged`: path flown since birth, not age ×
  speed, against the flame's length) is still flame (smoke over fire: a dark clump). A trail with a real
  burnout section (`Trail.reach`, `Article.burnPath`: Grad 683·1.9/2 ≈ 650 m) lies along it, past the flame phase at game
  speed (smoke without fire, not physical). Matter per meter is the
  real flow over the real path (`Trail.inverseSpeed`: t/section, not 1/the projectile's speed; `FarFlightView.laying`,
  `FarFlightViewTest.gradTrailCoversTheRealBurnPath`). The Grad's ribbon runs from the first tick of acceleration
  (`FarLook.ignition`: lit in the tube). A point per `Trail.step` ticks per nozzle
  (B-2: four). Point speed: the track's velocity; a gap the flight explains is bridged.
  Distant `FarFlight.INTERCEPTOR` readings keep the entity's UUID until `ended`: an entity-only track leaves the draw before its march (`SamTrailScreenTest`).
  Width is the puff's relative dispersion, Richardson–Obukhov g·ε·t³/6 (ε by class, `TrailModel.dissipation`), capped
  by Briggs's σ_y·σ_z (too wide: it averages the wobble); the rest bends the axis (`TrailModel.wander`: Fourier
  modes per eddy octave, above ground by `TrailPoints.clearance`). Eddies shorter than the trail or 8 drawn nodes
  (`FarFlightView.nodes`: point step or 4σ) are dropped (zigzag); larger ones take their variance.
