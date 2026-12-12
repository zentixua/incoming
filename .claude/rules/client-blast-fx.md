---
paths:
  - "mod/src/main/java/ua/zentix/incoming/client/fx/smoke/**"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/FireSmoke.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/FrontLitter.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/BlastTime.java"
  - "mod/src/main/resources/assets/incoming/textures/fx/particle/fireball*"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/**"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/FrontLitter*"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/BlastTime*"
---

# Conventional blast effects

Ground dust, fireball, fire smoke, puffs, water blasts, the blast family by target, front litter and condensation of ordinary weapons; cloud volumes and their preparation: `client-smoke.md`; the effects layer: `client-fx.md`.

## Pitfalls
- Clouds of ordinary weapons are a model drawn by the volume (`client-smoke.md`): the cloud is a model
  (`fx/smoke/CloudModel`: the charge's heat — after Church's 1969 clouds; fuel — the heat of combustion without the
  radiated share; rise — MTT thermals in stable air, α 0.285, the top at π/N; the fuel ball — CCPS; the ball of
  detonation products; soot — free carbon after Kistyakovsky–Wilson, of it `SOOT_SURVIVES` 0.03 past the afterburn (measured open
  detonations, EPA/600/R-98/103), and the fuel's yield (the fuel's soot is born along
  the ball's burning, `sootBurnt`, ⚠ an even burn rate); dust —
  the crater; spreading — Briggs; life — a·W^⅓ from strike footage and Church (`LIFE_SOIL` 75, `LIFE_BUILT` 85, `LIFE_AIR` 7;
  a burst off the ground by its lofted dust's extinction share, full at `LOFT_FULL`, never a switch on any gram; the ground dust `SKIRT_LIFE` 0.7 of it), reached by thinning to the 0.02 threshold
  (`CloudModel.thin`), never a cut); the cloud's clumps are Gaussians of mass (`CloudModel.blobs`; dust by extinction
  in kg of mix `DustModel.K_MIX`, `DustModel.extinctionAloft`: coarse settles, fine extinguishes).
- Ground dust — `fx/smoke/GroundDust`: the same law as for the nuke (`DustModel.chemical`: transport by Gaj–Small, the
  Kuhl layer, baskets, suction into the stem, without debris dust; saltation develops over `SALTATION_S` 0.25 s — the
  wave phase for HE is milliseconds, for the nuke the law is steady; surface — by 8 sectors and 5 radii (3–48 m) of the
  top blocks around, `FarBlasts.ground`: each has its material and the height of its top above the blast point, without
  "ground or a building" (Artem's decision 23.10); loose `Surface.FIELD` 0.34 m/s, turf `Surface.COVERED` 3 m/s, solid
  (stone, brick, planks — roof or rock) `Surface.HARD`: only settled dust, 0.6 g/m² after AP-42; water — no dust). Under
  a permeable crown: the forest floor (`FarTerrain.dustY`: only foliage and air pass). Material sets the source and the
  cold flow's terrain; `FarTerrain.dust` caches samples per tick (rewinds too); no chunk — the server's columns
  (`S2C.Blast.around`: beyond view, replays; unknown, a far roof's dust lay in a disc at roof height), the layer's terrain:
  the nearest where chunks and tiles are unknown; else soil at the tile's ground; no tile — unknown: at the blast's height
  above what is under the point, lower (else a far SAM break's dust lies as a "plate" in air), the power — nuclear of the same pressure at the surface (`CloudModel.equivalentKt`: W/0.5, the share of energy
  in the wave for the nuke — half; Broad against Kinney–Graham — within a third, `GroundDustTest`), the blast height
  above each surface — its height (a hit into a surface — `CloudModel.hob` 0; a SAM's break — above the terrain,
  `FarBlasts.heightAbove`; contact — by what is directly under the point, `FarBlasts.overSurface`: roof and wall — 0, an
  aircraft in the sky — its height). The ring of display — the surface's radius: a puff of a sector has one surface from
  which it was lifted (by mass shares a puff mixes roof and street and jumps). Besides the
  stock settled on the surface there is crushed fines right at the strike: `CloudModel.crushed` — a second instance of
  the same `GroundDust`, its mass — what was destroyed at the target (`BlastTarget.mass`: the bowl in the ground of the
  material or the breach of a slab × the bulk density of the substance) × 0.02, not from `HARD`. The total mass is
  preserved: the charge's fines (crater fines and, at contact, the dust lifted under the fireball) split by COMBIC's table B-9
  (`CloudModel.CAP_SHARE` 0.089 cap, `STEM_SHARE` 0.259 stem, `SKIRT_SHARE` 0.652 skirt; WES TR EL-85-12: the buoyant top is
  burn products, the dust lies low); the skirt is seen `GroundDust.SKIRT_TOP`·W^⅓ (4) high (seen top, `SKIRT_SEEN` 5 σv). The initial
  area — a crater with a rim (2 radii), the shape of a uniform disc — an estimate; further the same drain, settling and
  flow down, without double counting in `underBall` or the stem. On a paved road low dust remains, even when there is
  almost no old settled stock. The dust of the ring rises with the front's arrival by the share `lifted`, in phase — the
  top of Kuhl (decimetres for a Shahed), then the layer grows the air's turbulence (Briggs by class; the flashes that
  heat the ground are absent for HE) and the wind carries it off its surface; what was torn off under the fireball — is
  in the cloud. A layer heavier than air (a brown stratum at roof height stretched over the street):
  the stratum spreads by gravity current (Huppert–Simpson, R² = R₀² + 2Fr√(gM/(πρ))t, Fr 1.19, M — dust in the air;
  `GroundDust.stretch`), and the path of the puff (`GroundDust.level`: the grid `PATH` 0.25–2 s, each node counted once,
  between nodes the level and the delay — in a straight line; a rewind — anew; catch-up — no more than `CATCH_UP` nodes
  per call; it is built with `PATH_FROM` (0.5 s): until then the front still lifts the ring, and the puff's mean radius
  runs outward) goes from the surface under the puff's trail at its place, if from the strip's point to it is one
  surface (a slope, a yard: at the outer ring the puff is tens of metres farther than the strip's point), and if a wall
  lies between them — no higher than the surface from which the dust was lifted: heavy dust itself does not get onto the
  roof (`GroundDust.begin`; street dust started on the roof of a house by the street). Heavy air goes
  down to the bottom it reaches: the surface under the puff is the third from the bottom of the 13 terrain samples under
  the trail, the lower ~20 % (`GroundDust.under`: the terrain `GroundDust.Relief` — `FarTerrain` — at the points
  `FOOTPRINT` at ±σh/2, ±0.62·σh/2 and the diagonals; a street between houses, the foot of a slope, a street beyond the
  roof's edge; a post and a trunk hold nothing, `postsDoNotHoldTheLayer`; a gap that catches one or two samples does not
  take the whole puff, `gullyAndSteepUpslopeKeepDustOnTheSurface`; steps are incommensurable — a trail that is a
  multiple of the block step does not fall entirely on the roofs). Down — along it, while it goes no steeper than one
  block per metre of path (a slope up to 45°); past the edge, steeper — the faster of two: a heavy MTT thermal of the
  dust mass in the air and the puff's size at the edge (`GroundDust.fall`, checked against `Thermal` in
  `GroundDustTest`) or the wind behind the edge (`LEE` 0.5 m per metre of drift: the flow sticks through ~2 heights,
  Castro and Robins 1977); and above a slope it could run down — together with the surface, until it lands
  (`dustFallingOffACliffLandsOnTheSlopeBelow`). Up — no steeper than 45° of path, and only for a rise no higher than the
  thickness of the layer 2σv (Rottman and Simpson 1983: a heavy current deeper than an obstacle spills over it); before
  a rise higher than that — a dam: drift and drain stop (`Track.held`) until the layer becomes thicker (⚠ no flow around
  the obstacle). Terrain unknown — a lying puff holds its level, a falling one falls to the last known surface beneath
  it (there is none — to the lowest surface of the sector). Simpler rules fail: a surface at one point holds the puff
  on a column for tens of metres; the mean along the path lifts street dust to the roofs
  (`calmStreetDustStaysInTheStreet`, `windyStreetDustStaysInTheStreet`); a flagged wall along the path sinks it under the
  hill after a slope step (`dustClimbsStepsAndHillsBehindThem`); no path memory jumps it onto a neighbouring roof
  (`fallenDustStaysDown`); a threshold per grid step tears it off a slope (`dustFollowsSlopes`); unknown terrain leaves it
  hanging (`fallingDustOverUnknownReliefStillFalls`).
  `dustNeverHangsOverTheVoid` — a puff over the void lasts no longer and no shorter than the law;
  `roofAndGroundAreOneLaw` — a roof on all sides and bare ground give one layer. The stem (dust of suction from the
  ground to the cloud's base) — 6 pieces of a dust tube (`CloudModel.Blobs.tube`, `STEM_PIECES`; σ `stemSigma`: `STEM_FOOT`
  0.45 of the cap's σh at the foot (one bomb's footage), linear with height to `STEM_WIDTH` 0.9 under the cap (DIRT-I);
  0.9 all the way read as one body with the cap;
  the dust at height h entered h / `STEM_INFLOW` of rise ago and drifted only since (`stemLean`): the foot stands on the
  crater, the axis bends over; drifting for the whole age, the foot hung 52 m off its skirt at 10 s; dust evenly by height); a contact burst's stem dust (crater
  and under-ball share) is the fireball's trail and joins the ground to the cloud base at once; an inflow-only stem's top
  grows from the start of suction (`GroundDust.drawnFrom`) at
  the suction rate `STEM_INFLOW` × the cloud's rise and no higher than its base (`stemTop`, `stemRisesFromTheGround`,
  BLASTSEQ D09). `FarBlasts.StemRow` gives the pieces as one tapered segment (`Sink.segment` `taper`: foot σ to top σ). There is no crater above 0.1 of the radius of the products' ball (`CloudModel.digs`). The
  rings of the count of one charge — once (a cache). The cloud's source is `SmokeGrid.Source`: explosion clouds (the
  `FarBlasts` event, with the condensation cloud), launch clouds
  (`LaunchCloud`); fire smoke is a plume row, not a source; `SmokeGrid.quads` gives them out to their matter rows (`client-smoke.md`), near and far alike.
  The veil (`SmokeRibbons.Veil`, drawn by `FarSprites.veil`): the matter of ribbon pieces around the eye and of pieces the
  ribbon budget fades (`Draw.veilPiece`) — 12×12 cells 2 blocks in front of the eye; at each vertex
  the thickness along its ray through all the veil's Gaussians (`sightDepth`), linear between vertices, noise at half a
  step at the output of `fx.fsh` (otherwise a smooth veil would step in 8 bits); it holds no more than `VEIL_MAX`
  Gaussians (48: ~0.3 ms of CPU); more — the near ones merge by the same law (direction from the eye through the cube's
  faces, octaves of distance and size, color — the mean over the visible ones).
  Veil coarsening retains the previous level until the finer representation has 20% headroom, while keeping the
  48-Gaussian cap: a 0.5° yaw near the boundary would add or drop a whole merge pass, a transmittance jump.
  Budget/world reset and an empty veil frame clear this history.
  At a vertex — where its matter lies along the ray (`Veil.split`; `fx.fsh` `veilBefore`, vertex mode `FxQuads.VEIL`):
  the world at view-axis distance x takes the Beer–Lambert share (1 − e^(−τ(x)))/(1 − e^(−τ)) of the vertex's opacity.
  The matter is in two parts, each even over a segment: around the eye from 0 with the extinction at the eye as density
  (`eyeSigma` × share), and ahead over its middle ± √3 spread (`sightMoments`). Each Gaussian goes to the parts by how
  much of its depth its own extinction at the eye explains (`INSIDE_FROM`…`INSIDE_TO`): per Gaussian, so order-free and
  continuous as the eye moves or turns. A chain of segments "joined to the eye" jumps when a gap opens (a 0.1° turn took a
  wall from T 0.78 to 0.12); one profile per vertex cannot hold haze at the eye and a clump ahead (a wall at 30 m T 0.21
  against 0.96); half-Gaussian parts leave a gap along a trail in the gaze (T 45 % off at 7 m). τ is the ray's true depth:
  the byte alpha carries at most −ln 0.001, the fog byte (the veil takes no Minecraft fog) the ratio beyond, log₁₀₀₀
  (`Veil.deeper`); a capped τ squeezes the parts and leaves a gap between them. Words: middle and width ahead in quarter
  metres (UV2, to 8 km: a budget clump at the edge of distant terrain keeps its place), the near share in `Normal.z`, its
  extent in the softness; `fx.vsh` turns them into each part's depth and its numbers × that depth, so a cell interpolates
  depths, not a share times a total (a dense clump beside haze put a wall mid-cell at T 0.30 against 0.50), and a vertex
  without a part does not pull it. ⚠ Two even segments are the limit of 6 numbers per vertex: a cloud centred at the eye
  (σ 5 m, depth 2) leaves a wall at 6.25 m T 0.137 against 0.206; half-Gaussian or linear-density near parts miss a trail
  along the gaze by 45–54 %. Exact would be every Gaussian per pixel (`VeilRegressionTest`, `VeilSplitTest`). The veil's own mesh lies at `SmokeRibbons.MESH_AT` (0.1 m, exempt from the near-plane fade); the
  hand (`SmokeRibbons.HAND` = `PALL_HAND`) takes no veil. At 2 m the frame's depth cuts the mesh: a surface crossing 2 m
  shows a hard edge (coverage 0 → 1 − e^(−2σ)) and nearer walls lose their veil. Its sort key stays the half-opacity
  depth (below). A linear ramp from the mesh instead of the law lays the whole veil on everything past ~3 m (B-2 ×12 at
  10 s, marker at 4.7 m: T 0.014 against the law's 0.127). `SmokeRibbonsTest.veilFadesToTheWorld…` holds the share within
  0.2 and the world's transmittance within 35 % where it exceeds 0.05 (SAM trail, distant clump, thin haze, dense dust
  off its middle, haze with a clump ahead, the eye at a cloud's edge, a small cloud centred at the eye); `VeilGlslTest` ties the shader to the Java words.
  Without a scene depth texture the veil covers everything (no world distance to share by).
  The mesh remains near the eye, but it blends at its matter's half-opacity depth (`Veil.depth`, alpha-weighted mean
  over all nodes), one key for every cell. In the projection-matched CPU trace a 2 m key puts veil matter at 96–109 m
  over clumps from 16–17 m, erasing their detail. Reordering preserves T, so a
  transmittance-only test misses it. A key per cell (mean of its four corners) put neighbouring cells on opposite sides
  of a club between their depths: the lighter veil lay over the club in one cell and under it in the next — hard
  screen-aligned rectangles and steps in smoke, 0.1 of the frame diagonal per cell (RECT: 51/255 in RGB at equal
  transmittance). `VeilDepthTest` checks one key for all cells, ordering between near/far clumps and dense eye-local
  matter's old order.
  `EyeInSmokeTest` — a tube through the eye against the matter by rays and without jumps. Inside a dense tube the haze
  stays almost even — and so by the law (thickness across ~2.7): it is visible where it is denser (along the tube) and
  where it ends.
  Glowing gas (above the Draper point) of the explosion cloud is its ball, the fire body: the cap's smoke shows through by the same share as the body melts
  (`CloudModel.glowShare(K, sky)`: 798 → 1200 K and B(T) against the sky's light on the smoke `SMOKE_SEEN`·sky, sky —
  `FarView.skyLuminance` (by day 1, at night ~8·10⁻⁴), exactly 0 and 1 beyond the contrast threshold of 0.02 in both
  directions, between — by the logarithm of the ratio (B/(B + s) does not reach 1, and the cloud of the ball carries
  tons of dust: 0.04 % of it — a dark clump in the ball by day); matter inside the glowing ball (the stem, the ground
  dust) takes the ball's temperature (`CloudModel.inBall`); the eye's adaptation is not included — with adaptation to
  the ball, the cold gas beside the eye at night came out as a black clump over the ball; with one temperature the ball
  of a ~1.3 t bomb was solidly orange by day for 3 s at a brightness of 0.009 of a white wall), no seam; the ball's
  light outwards — `CloudModel.emittedLight`: a grey body with the budget `FireballRadiation` × the temperature share
  `glowShare(K)`. `FxLights`, the grid's smoke (`FarBlasts.fireballs`), the world (`FarBlasts.heat` → `HeatPass`) and
  the clouds' glow take one flux, independent of the sky's light (`ShownLightTest`). The body's contrast with day smoke
  is presentation of its visibility, not a change of emission. On cooling below the Draper point the flux fades smoothly
  and does not exceed the budget; a launch cloud has no fire body — its hot cloud is drawn as smoke (otherwise it would
  vanish). HE budget — visible 400–700 nm, η = 0.0024 of TNT's energy (Khristoforov 2014, a small test of 0.95 kg TG; ⚠
  transfer to other compositions and 10–500 kg). Fuel — the whole spectrum, χr = 0.3 of the energy of the mass burnt in
  the ball (TNO; ⚠ an estimate for a tank). HE — the normalised visible impulse by t/m^⅓: one triangle with a front up
  to 1/15 s/kg^⅓ and a decay to 0.2 (⚠ approximation of fig. 2b: the unresolvable millisecond peak is included in the
  wide impulse); the integral to 0.1/0.2 s/kg^⅓ — 0.15/0.24 % of the charge energy per the source text. The budget and
  the peak are checked at 20–240 frames/s with an offset of the frames' start. The blackness of HE varies in time: the
  impulse power / 4πR²Mvis(T). The constant fuel coefficient — budget / integral over the former R(t), T(t), including
  the common cooling tail if the fuel burned last. The sizes and times of the geometry do not change. For particles the
  early return on the invisible body is kept: by day the hidden cooling balls do not take FxLights; this is a cut-off of
  presentation, not switching off the flux onto the world (`FarBlastsTest.hiddenCoolingBallsDoNotEnterParticleLights`).
  `SmokeGrid` is only the cloud sources' registry and clock; there is no eye-centred voxel grid. A volume for conventional
  smoke must not use fixed-size cells around the eye: 8–32 m cells smear a cloud metres wide into cubes and soap.
- The fireball of an ordinary blast — frames `fx/particle/fireball` (burning from a ready simulation — CC0 “Gasoline
  Explosion” JangaFX EmberGen, `tools/bake_fx/bake.py fireball-vdb`, rendered in Blender: soot absorbs and emits by
  Kirchhoff the brightness of a black body at its own temperature; ⚠ the EmberGen field has no units: the 90th
  percentile where it burns is 1800 K, by which the surface emission while burning is ~314 kW/m², CCPS 200–350;
  `fireball.json`: frame time in fractions of burning and colour temperature). On the atlas sheet — presentation:
  exposure by the fire and a film curve (`pack.py`: `film_exposure`, `film` — ACES per channel; the 95th percentile of
  the burning ball's brightness is at 0.60 of white, one for all frames; above white — channel coupling for bright
  cores). Exposed by 1 − e^(−x) against a white wall tens of times brighter, the ball cuts to a flat yellow disc without
  folds or soot; a Mantaflow bake gives a smooth ball without puffs (`FxAtlasTest.fireballFramesMatchTheBake`: the frame's fire on screen 0.33–0.75). The ball's light on the world
  and smoke, glare — still the model's black body, not brighter than the frame's fire on screen. The frame — by the
  model ball's state (`FxAtlas.fireballFrame`: burning — by time, cooling — by temperature), size — the model ball's
  radius at that moment. Frames: 48 — 32 for burning equal in time to the simulation, 16 for cooling down to the last
  glowing; 10 frames over 2–3 s of burning took ~0.23 s per frame, and the silhouette stood still.
  Frames 256²; the top does not rotate (variety — by mirroring u); the blend of neighbouring frames is one fragment in
  `fx.fsh` (`fireFrames`) along the frame's motion vectors (`fireballv_*`, 128², Farneback), with
  multiplied alpha: two squares with weights would give a brightness dip. The frame holds all the matter
  (`fireball.json` “half” — half-size in ball radii, `FarBlasts`: half = r·half): the edge follows density, not a
  circle — a circle cut the cooling soot into a “ghost sphere” (`FxAtlasTest.fireballFramesHoldAllTheirMatter`); render
  512², 256 samples without adaptive sampling (`coolingSootIsNotGrainy`: at 32 samples the soot is speckled — the
  denoiser does not clean it). `pack.py`: alpha not below the on-screen brightness; a thin fringe reddens and darkens
  rather than blending into the sky or smoke as a muddy mix. The glow around the fire — `FxBloom` (below), not a round
  halo behind the body (#426).
  Burning is over — the ball cools by drawing in air (`CloudModel.cooling`: MTT thermal with the ball's radius and
  temperature at the end of burning; the radius — from the CCPS ball to the volume that holds heat, for cooling,
  `CloudModel.handoff`); the light — the black body of this temperature, down to the Draper point; the soot of the
  cooling ball — in it, passing into the cloud-thermal's layers over the same cooling (all at once at the end of burning
  drew a dark dome in a tick, `CloudModelTest.sootCoverageChangesContinuouslyFromBallToCloud`); the smoke share at the
  fire's body by opacity, not mass (by mass a 1 % share was already solid soot, a dark halo before a missile's ball;
  `CloudModelTest.fireballFadesWithoutSteps`). Fire particles are baked animation only: `Fx.fire` plays the flame loop
  (`FxAtlas.flame`, JangaFX "Small Campfire", CC0, `tools/bake_fx` flame-vdb: 32 frames at 30 fps from a random start, blended
  along motion vectors, `FxQuads.flameMix`, upright), `Fx.fireball` the fireball's burning frames over its life. A motor's start
  (booster ignition, Grad tube rear and exit, SAM canister) is one burst sized by its motor (`Exhaust.burst`: ball radius half the
  afterburning flame); the SAM's flight flame is its plume alone. `Fx.flash` is for electric arcs only. Sparks scale with the
  charge (`Explosions.sparks`, W^⅔), lava pops only with fuel (`BlastEffects.fuelDrops`); `FireFramesTest`. Fuel in the crater (law `nuclear/model/FuelPool`, common with the
  server: fuel share 0.25 — Sandia, for a steep impact in the crater 25–50 %; the crater's area; burn-out
  `FuelPool.Fuel.poolBurn` × 0.2 — a thin layer on the ground, Mealy et al. 2011: a Shahed ~2.5 min at ~2 MW, a missile
  ~16 min) burns with Minecraft fire on
  the blocks where the glass also landed (server, `warhead/FuelFires`, Artem's decision, 24.10): it has no flames of
  its own — the world draws the fire itself; from 0.8 of draw distance, where fire
  blocks melt, the body of the flame far away and, at any range, the glare and the veil (`FireSmoke.far`, as for the
  substations' oil); the flame's light on the world — still `HeatPass` (`FireSmoke.heat`: the light of block 15 dies out
  over ~14 blocks, while a 2–3 MW flame lights the surroundings for tens of metres at night), but from the middle of the cells where the fuel burns.
  Smoke and sound — at the
  client, from the `S2C.FuelFire` packet — the state of the crater (`BlastEffects.fuelFire` → `FireSmoke.fuel`,
  `FuelBurn`): the hearth `FireSmoke.pool` above the middle of the burning cells (heat and soot of the fuel,
  `FuelPool.share` by age from the strike's tick × the share of cells that by the law are still to burn, which have not
  run out before their time; if it lay on a smaller area — `WeaponSpec.pool(lit)`, as at the server), the Briggs plume
  and the flame's light on the smoke (`FxLights`), the hum `CraterFire` there too; the plume starts at the flame tip
  (`FireSmoke.origin`: Heskestad, Thomas tilt; rooted at the pool its soot hid the fire, `FirePlumeTipTest`), capped by the
  drawn fire (`CELL_FLAME`; oil: its source); a new state of the same crater
  (glass, filled in, flooded) carries the hearth and the hum over and cuts the area; when everything is over the hearth
  goes out (`FuelBurnTest`). With
  `blast_effects` = false — none of this (block fire is the world's). `FireWatch` does not count fire on fuel cells toward the fire of a nuclear city (`FuelCells`: the cell's column,
  not above it — fuel drips only downward; otherwise it would also go into the detonation fires' hum, on top of the
  crater's hum). If the packet did not arrive (a later joiner, beyond the packet's range) — there is no
  hearth; on blocks — the world's fire. On water there is no fire in the crater (the server decides: fuel on
  water makes no cells).
  The visible flame light (the body of the oil far away, light on the smoke and the world) — from luminous soot
  (`FirePlume.flameLight`: 140 kW/m² of the luminous part per Mudan–Croce, flicker ⚠ 200 K — ~0.1 of the white wall,
  orange), not `FLAME_K` of the mean flow.
  The plume bends with the wind per Briggs: at a ground wind of ~5 m/s a 2 MW fire lays it flat — ~3.5 m of rise over
  the first 10 m, ~11 m over 60 m; the “column” of 3.4.1 from a hand-made table does not exist in such wind. The plume's
  wind and stability are taken at the fire's moment, for the whole burning. Fuel smoke and sound are one-off events:
  after a Flashback replay seek (`Replay`: a one-off event from a seek is the past) they do not come back; fire on
  blocks — as recorded.
- Smoke over the fires of a strike — the client's plume (`fx/FireSmoke`, a volume plume row): hearths — the fuel of
  craters and the substations' oil. The Minecraft fire on blocks, including one a strike ignited, the mod does not smoke
  or inspect: it is the game's fire, and its look belongs to vanilla or the mod that runs the burning (Artem's decision,
  26.10: the mod does not change what is not its weapon or its mechanic, and keeps no code for individual mods). `fx/FireWatch` watches fire only at nuclear
  detonations (the hum of a burning city, `NukeAfter`). The Briggs plume (`fx/smoke/FirePlume`: rise along the path, the
  final one by the stability class, spreading by Pasquill–Gifford and by rise, the soot — its own for the fuel), drawn
  as a plume row in the volume ray (`client-smoke.md`); it grows from the
  hearth at the wind's speed; an extinguished one lets it go downwind. Hearths whose plumes merge (d ≤ 0.6·(Δh₁ + Δh₂),
  Briggs entrainment β = 0.6) are one fire (`FireSmoke.merge`/`fires`): rise and σ — by the heat of the whole fire,
  soot — its own (a house on a chunk seam gave two to four weak plumes — a low band, `FireMergeTest`).
  Hearths — substation oil and fuel in blast craters (`FireSmoke.pool`, share `CloudModel.poolShare`; its plume, light
  and heat are here, not at the `FarBlasts` event). The plume is no longer than `FireSmoke.REACH` (~770 m) downwind. The
  wind is taken at the hearth's height for the whole plume (no wind shear with height, ⚠ simplification). A nuke's storm
  has its own (`FireStorm`) and is not changed by this.
- Our shaders (`shaders/core`) that Veil, carried by Sable, recompiles through its own GLSL parser (glsl-processor
  0.2.3): the statement `n++;` comes out without “;”, and in every client run's log — ERROR “Failed to recompile vanilla
  shader” (the shader stays as it was). Increment as a separate statement — `n += 1;`; `i++` in a `for` header does not
  break the parser. It prints a conditional expression nested in another without parentheses: `a * (c ? x : y)` comes
  out as `a * c ? x : y` — a different expression, and the shader silently computes the wrong thing (the light of the
  dust wall on the pall stopped depending on density and came out thousands of times brighter — a white frame; the
  neighbour weights in `fx_pall_composite` came out not bilinear). `?:` — only as a whole right-hand side, a return
  value or a call argument; inside an expression — `if` or `mix`; `ShaderSourceTest` checks both rules. It also checks
  that every `uniform` of a `core` program is declared in its JSON and that the JSON has nothing extra (except
  `sampler3D`, whose layer the engine sets itself): it does not set undeclared vanilla uniforms — a new map or number,
  added to one pass and forgotten in another (`fx_pall`, `fx_pall_composite`, `fx.vsh`), would read someone else's
  texture or zero. What a shader has become after Veil is visible by running it through
  `GlslParser.parse(…).toSourceString()` from glsl-processor (a jar inside Veil's jar inside Sable's jar).
  `ShaderSourceTest.veilPrintsEveryProgram` runs every `core` program this way (glsl-processor 0.2.3 is in the tests): if
  it fails to parse or crashes — an ERROR “Couldn't load vanilla shader … skipping” in the log, and Veil does not
  recompile the shader. A “#” in a comment (“review #441”) is a node label to the parser; with a label, printing hashes
  each function, and a `return;` without a value hashes to an NPE (`GlslReturnNode.hashCode`). A function prototype (a declaration before its definition) makes the parser fail the same way (`this.body` null):
  define a function before its first call. Imports — only `#moj_import <incoming:name>` from `shaders/include`
  (`everyImportIsAnInclude`): a quoted import is looked up by NeoForge next to the shader; Forgified Fabric API (Fabric
  Rendering, present in the pack) prefixes the shader's namespace once more (`incoming:incoming:…` — the program is not
  created); and Veil glues it to the file's own path.
- Smoke of short ejections — `fx/smoke/Puffs` (a cloud source): an ejection is a thermal `Thermal` of its own heat; its
  life — by the thickness across (`CloudModel.SEEN`); thermals of one buoyancy and radius (to within √2) are one
  calculation (`Puffs.thermal`: ~2.7 ms per thermal). What a moving thing sheds is a trail of its puffs (`Puffs.trail`,
  `Sink.strip` pieces between neighbours of one chain, matter per metre each puff's mass over its share of the axis, place
  along by path and `CHAIN_FLOW`; a run ends as a tube does (above), a puff's matter fades over its last
  `END_FADE` of life: a dense strip's end was cut at depth 3 every 0.1 s; all trails hold at most `TRAIL_PUFFS` 2560, a
  strike's burning drops one source; 100 strikes: 34 000 pieces, 35 ms → 2 845, 2.4–3.7 ms), drawn as a ribbon (above): burning debris
  (`Exhaust.debris`: a tree's face `FirePlume.BLOCK_WATTS` per 0.1 s of path), a loose clod's dust (only
  `BlockTags.MINEABLE_WITH_SHOVEL`: stone and planks have no detachable dust, BLASTSEQ D12; `Exhaust.CLOD_DUST_PER_M`, est.)
  and a spent booster's smouldering nozzle (`Exhaust.SPENT_SMOKE_PER_S`, est., its first 3.5 s); `PuffsTrailTest`. The
  smoke wisps of a nuclear flash are `Puffs.spread` (a scattered source, client-smoke.md: a capsule each;
  `FlashAftermath.Smoke`: pyrolysis — the mass of volatiles by light above a threshold and the heat of gasification of
  wood; the wave sweeps the wisp away — the ejection's lifetime). An aerosol with its own attenuation goes as dust with the
  same attenuation (`SmokeGrid.dustK`).
- A knocked-out substation — a transformer-oil hearth in `FireSmoke` (`FireSmoke.Fuel.OIL`, ~3.6 MW), while the block is
  knocked out (`SubstationBlock.out`; for a player who joined later — by the block's random tick, `ClientHooks.substation`).
  Fire hearths — with fuel (`FireSmoke.Fuel`); Minecraft fire on blocks is not a mod hearth. The flames of hearths and
  burning debris light particles and puffs (`FireSmoke.lights`, `Exhaust.lights` → `FxLights`).
- A blast on water — `fx/smoke/WaterBlast` at the `FarBlasts` event (no crater dust: `CloudModel(…, onWater)`): size —
  Swisdak 1978, table 14 (charge and reduced depth; the safety margin reduced, est.), time — ballistics √(2H'/g). The
  table's H and R are the visible plume: the visible edge of the spray lies on them (thickness along the ray up to
  `CloudModel.SEEN`), not the middles of the jets, else the dense jet shows 3–4σ farther and a salvo camera at 30 m sits
  inside an evenly grey frame (`WaterBlastTest.everyWeaponThrowsAColumnOfTheLawSize`). A jet in one direction is a segment (`Sink.segment`:
  water of one instant at different speeds lies on a line) of round section, `WaterBlast.jet`; the jet's halo is
  `JET_HALO` in radius (est. of the shape), the middle of the fast one — at H − halo. R is the largest visible radius
  over the whole flight, and the spray goes farthest as it falls: the cone — by the envelope (the outermost fast jets
  land at 2H'·sin2θ, with the halo of the falling jet — R; at the apex the column is ~¾R); the test — up to 2 × the rise. The seed draws a
  crown (presentation, `WaterBlast.jetLook`, `band`: inside the law's slices, its water, `WaterCrownTest`); clumps are `Fx.drop`. An elongated Gaussian layer is
  drawn as a band with straight sides (the salvo's “sheets”); jets are round segments (`jetsAreRoundSegments`).
  Surface and depth — by the client's chunk (`FarBlasts.water`); with no chunk — a contact charge on deep water; the
  jets start at the surface, not at a submerged charge.
  Foam and the wave ring — `WaterDecal` (group speed capped at √(gD)); as it falls, the water spreads in a ring of the
  base wave (the same law as the nuke, `WaterModel.surgeReach/surgeTop`: the visible edge of the ring and the top of the
  layer); the ring's water dust — droplets of 50 µm (Stokes, 0.3 m/s; they settle through the layer's bottom,
  dM/dt = −v·M/(√(2πe)·σv), `WaterBlast.mistLeft`). Upward per Briggs the layer grows only as far as the eddies at the surface hold droplets: the
  Rouse number v/(κu*), u* = √C_D·U₁₀ (Large, Pond 1981), suspension — at P ≲ 2.5 (van Rijn 1984),
  `WaterBlast.suspended`; at 6 m/s P ≈ 3.6 the layer does not grow (a layer grown like a gas is a fog wall over a salvo).
  A blast at the water takes the
  world's air as on land (`FarBlasts.humidity`), not saturated air: that draws a 40 m Wilson cloud (`WaterBlastAirTest`). Spray — droplets with recomputed attenuation in the matter rows; clods — particles `BlastEffects.splash`. Ordinary foam — lace in the
  decal's noise, no more opaque than 0.6 (presentation; flag in the profile's B); nuclear whitecaps stay as they were.
  The front of an ordinary wave — `waveRadius`; its dark edge is smooth, without a rise to the column's radius.
- The blast family by target — `fx/smoke/BlastTarget`: ground, solid, a slab over a void,
  water, air — from what the client knows, not “roof or not” (Artem's decision, 23.10): the packet's material;
  connectivity and support — the packet's support `S2C.Blast.Support`: the server computes it (`SlabBreach.support`: the
  same `locate` and `march` as the breach rays, with one ray along the face's normal inward into the obstacle — not along
  the course: the rays along the normal breach first, and along the course the path is t/cos θ; a missile at 45° over a
  2 m stone deck “did not breach” what the rays cut through, `BreachGameTests`
  `obliqueMissileOnTwoMetresOneDecision`; `Warheads.support` — the blast for a rule without events; the packet also has
  the normal and `lift` — the charge lies at `pos − normal·lift`), the packet goes out before the rays. The client has no
  slab rule of its own: one drifts from the server's (thickness from the blast point, not the face; `SurfaceBlocks.solid`
  for `SlabBreach.cell`: a Grad over a metre of planks shows a breach the server does not make). The match is held by the GameTest `BreachGameTests` (packet support = breach: planks and stone, half-blocks, a
  crown over the exit, obsidian, an oblique strike). If there is no support in the packet (a repeat before the field
  arrives, a blast without a server, a charge not at a face) — by the material's substance (`BlastTarget.Matter.loose`),
  the support is solid. The packet's support is contact: its family, mass and cold dust do not depend on the height
  above the relief (`overSurface`) (far away, a `FarTerrain` tile without the house made the roof's breach an air burst
  without mass, `BlastTargetSupportTest.serverContactOutranksCoarseHeight`); an air burst — only
  without support. The cold dust of what was destroyed at such a target is born at the blast point
  (`BlastTarget.atFace` → `GroundDust.crushed` with height 0); the relief — only for run-off; the wave's dust — from the
  relief heights as they are (`crushedDustStartsAtTheFace`). The mass of what was destroyed — the bowl law by
  `GroundMaterial.soil()` × the bulk density of the substance (for a slab — the breach √(R² − t²) × t). The cloud's dust — this mass × the share of fines of the substance (`Matter.fines`: loose and
  planks — `DUST_LOFTED` 0.02, cohesive — 0.1 ⚠: the bowl in concrete and stone is a crushing zone; with 0.02 a strike on
  concrete gave a dust layer thinner than the ground); colours — three: the dust of the surrounding surfaces
  (`CloudModel.Blobs.ground`, the stem — `dustColour`), the target's dust (`Blobs.crushed` — `Matter` r, g, b), the
  cloud's dust — their mix by the share `CloudModel.capMatterShare` (by attenuation). The ball of products at an air
  burst — at the burst point (`heBallHeight`: 0.45 R·(1 − hob/R)), not a hemisphere. The ball's place is one for
  everything (`ballX`/`ballHeight`/`ballZ`: puffs, sprite, light and heat of `FarBlasts` carry the same wind as the
  smoke): the fuel ball grows from the ground, its centre rises exactly to 0.75·D by the end of burning
  (`fireballGrowsFromTheGroundWithoutJumps`, `fireballAndItsSmokeShareOnePlace`). Up close (`BlastEffects.ejecta(level, model)`): ground and
  solid — clods/chips by the ejecta law (`Ejecta.pieces`); a slab — crumbs from the charge's face outward (the
  breach-ejecta law, ⚠) and a spall from the hole on the back face along its axis — the face's normal, on any course
  (`BlastTarget.spall`: the pressure pushes the slab, the Gurney sandwich is one-dimensional; the Gurney plug,
  `BlastTarget.plugSpeed`, ⚠ upper estimate; `BlastTargetSupportTest.spallLeavesThroughTheServerHole`); air — nothing. Only its own share flies as chunks (`BlastTarget.clods`: for
  ground — `Matter.clods` of the ejecta; for solid and slab — the whole ejecta without dust); chunks + the curtain's grains
  + dust = mass (`EjectaTest`). The ground ejecta curtain — `fx/smoke/Ejecta` at the `FarBlasts` event (at any range,
  not only as particles): the same Housen law as the clods up close (constants — in `Ejecta`), 8 jets in a circle
  (azimuth and angle from ±10° — by the seed), each with 3 segments by share of volume (equal in logarithm from (0.2)³):
  the substance of one instant — on a chord; the section — the angle's spread over the path travelled, not thinner than
  ¼ of the crater radius; what has fallen (returned to the launch height) — is not drawn. The curtain's light — grains
  (`Matter.extinction` 3Q/(2ρd) → kg of mixture dust via `SmokeGrid.dustK` by the dust's colour: dry fines, not the block,
  whose colour drew the jets as black legs): clods tens of
  centimetres across hardly hold light; their share (`Matter.clods`) — particles up close. Mass: in the air + on the
  ground = grains; ejecta + dust = the crater (`EjectaTest`).
- Front of an ordinary blast over grass — `fx/FrontLitter`: at the moment the front arrives (the delay of a
  `Fragments` piece — arrival by `ChemicalFront`), grass blades, sod and crown leaves are torn off where u* behind the
  front is above the sod threshold (`nuclear/model/BlastLitter`, stripping law `DustModel.friction`, about 1 psi; the
  ring runs from the first to the last stripping radius: under an air burst it starts farther out), and they fly off at
  the throw speed, resisted over the positive phase (`BlastLitter.kick`; the phase is shorter than a tick — integrated
  in small steps, a piece starts with it already in still air) — and land within half a metre: a tuft of foliage slows
  down by up to 1.7 m/s per tick, and the air behind the phase shifts by decimetres. The upward launch is boosted as
  presentation (19–35° to the surface, throw speed magnitude kept); the size and number of pieces are also
  presentation (`PER_M2`, `MAX`). The throw is an exact step at the wind of the middle of the step (`BlastLitter.STEPS`
  32, second order: less than 0.2 % off the small-step integral; 400 semi-implicit steps for 900 pieces
  take 4–8 ms in the blast's birth tick). `FrontDust` shows coarse grit from the cover (size estimate — 120 μm
  `DustModel` bin, settling 0.745 m/s): the phase ends the presentation, and what was lifted falls out as exp(−v·t/h).
  Mixing layer height 1.3 m, vertical thickness 0.5 and billow thickness no more than 0.8 are presentation (0.08 — the
  ring is not visible; 2.8 per billow — a brown wall across the frame). The reserve for the source area is finite and
  does not grow when the billow expands by Briggs. A billow at the leading edge, still compressed by the front, takes from
  it no thicker than the grown layer and `EDGE_TAU` (otherwise an opaque point), and stands on the ground: the middle
  is at its own σ vertically. The grid of patches is one step along and across the ring (`STEP` 5.6 m, billow σ = 0.6
  steps), no more than `PATCHES` (400) per blast and `ALL_PATCHES` (800) visible across all blasts (`FrontDust.share`):
  beyond it, the blast whose share is larger is thinned first, the oldest of them, then the farthest. The thinning level
  is half as often along the arc or by rings (at least three groups per ring); a group is one patch at the first by
  number with the same mass at the centre of mass and σ per group step, so the ring stays covered
  (`FrontDustTest.sharedLimitHoldsWithoutLosingTheRings`: volleys of up to 40 blasts, every spot of the ring within 2σ
  of a billow). If there is no one to thin, a new one draws no dust. A patch fainter than 0.004 at its centre gives up an
  empty billow, and the source ends with the last one (~10 s, not 20 s of settling down to 10⁻⁵). The patches are
  volume matter: the source's ten capsules are ten sectors of the ring (`FrontDust.order`, client-smoke.md). Colour is albedo from the screen colour (`SmokeGrid.dustAlbedo`), as
  for all sources: using the screen colour instead of albedo gave a grey thick layer with dark centres
  (“doughnuts”); the colour is dry light soil dust, ω' ≈ 0.9 (est.). Wind is the air's, at the moment of stripping; the
  dust does not outrun the front: the tick fraction, the sod threshold and the arrival of `ChemicalFront`;
  no dust before arrival. This is presentation of the details of the stripped cover, not a change of mass and settling
  of the `GroundDust` layer; bare ground stays with it. A piece's wait is rounded up so that it does not fly out before
  the front. The refraction of an ordinary front is boosted as presentation in pixels after projection: weak — up to
  24×, strong smoothly capped at 3 px for the sum of ordinary fronts (`chemicalFrontScale` in `fx_heat.fsh`,
  `ChemicalFrontGlslTest`). Boosting dn itself before the optics turned the ripple into a white dome of glare drawn into
  it. The nuclear contribution is separate; the physical jump, radius and time of `FarBlasts.front` and the nuke's
  refraction do not change. The ordinary blast front in the `HeatPass` pass is `chemicalFront`: it does not take the
  nuke's slot.

- Condensation of an ordinary blast — `fx/smoke/Condensation`: heating at the shock, isentropic expansion behind the
  positive phase, and saturation by Magnus (15 °C), with the heat of condensation. The threshold RH=0.3 and the static
  hemisphere from the first frame are not used. The negative phase is a continuation of Friedlander with b=1 up to
  8 t₊, with a smooth end and the rarefaction limited to half of atmospheric (est., an unverified experimental
  approximation for TNT); the former outer reach at 20 kPa is kept as a conservative estimate of the shown area:
  equilibrium saturation without a droplet growth time does not give a reliable far edge, especially at RH=1. Droplets
  — as shell puffs, no farther than the current front, even at the 4σ edge. The nuclear Wilson cloud does not use this
  calculation.

- Ordinary blasts use `BlastTime`: a monotonic counter on `ClientTickEvent.Pre`, birth in the same counter, tick
  fraction from the frame (a post-tick counter aged an event by a tick at creation: the Shahed's front was at 26 m on
  its first frame). `BlastEffects.Timeline` does not perform age 0 twice in one tick. It ignores world time packets; a
  jump nobody in the dimension saw advances it once (`CountedJump`, `client-smoke.md`): an effect reading it takes a leap of
  hours in one tick by ending, not looping over elapsed ticks.
