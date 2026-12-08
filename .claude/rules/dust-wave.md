---
paths:
  - "mod/src/main/java/ua/zentix/incoming/client/fx/layer/DustWallPass.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/layer/DustIntervals.java"
  - "mod/src/main/java/ua/zentix/incoming/client/nuclear/DustSources.java"
  - "mod/src/main/java/ua/zentix/incoming/client/nuclear/DustMaterialTiles.java"
  - "mod/src/main/java/ua/zentix/incoming/client/nuclear/PallField.java"
  - "mod/src/main/java/ua/zentix/incoming/client/nuclear/DustGround.java"
  - "mod/src/main/resources/assets/incoming/shaders/include/dustwall.glsl"
  - "mod/src/main/resources/assets/incoming/shaders/include/wall_layer.glsl"
  - "mod/src/main/resources/assets/incoming/shaders/core/fx_dustwall*"
  - "tools/uw_probe/**"
  - "tools/dust_wall_*.py"
---

# The nuclear dust wave

## Structure
- Sole owner of nuclear ground dust (soil, sand, water spray, a water burst's base surge) from contact line to last
  haze, in every condition (water, several detonations, secondary views, presets): one ray-marched pass, one model.
  `DustSources` builds inputs, `fx/layer/DustWallPass` draws (march → pack → resolve), `include/dustwall.glsl` is the
  model. `DustOwnershipTest` holds the owner per condition (`DustSources.owner`; none with dust OFF or programs not
  ready) and fails if another ground-dust drawing appears. The pall draws no ground dust (haze row only,
  `PallField.ROWS` 1); no camera dust, HUD veil or crossfade; `NukeDust` draws litter only.
- Picture: a ramp born on the contact line leaning back (never ahead of the front: the ring cuts it), crest 1.4–1.6 of
  the settled layer, back within 0.5–1 s (`DustWallGlslTest`); billows fixed in the air, lifted by the dust's own
  column. Textured young level → haze level (`PallField.textured`: 1 to 24 s, 0 at 60 s), thinning by the law. Per point
  a world-fixed seed sets birth delay, amount, column height, overshoot; the column settles by its own age where born.
  Behind the front one law of time-since-passage moves it (surge, weaker reverse, afterwind, eddies decaying ~25 s,
  swells, tongues, wind). Light: fireball, sun, sky, multiple scattering in soil colour (no near-black).
- Sources: `DustSources.frame`, nearest first, ≤ 16 (`DustWallPass.MAX_SOURCES`), in every view (own targets and
  history, `DustWallPass.ViewState` inside `PallPass.ViewState`). One table, `DW_ROWS` 35 per source (`dwLoad`); slots
  stable per detonation (`SLOT_OF`, freed after 120 idle frames). A ray draws its 8 nearest crossings in full, others
  noise-free (`gDwFull`). A source first drawn already aged fades in over 1 s (live only).
- Ground (`DustGround`): two 128² eye-centred tiles (fine 4–16 m by render distance, coarse 32 m over 4 km; atlas
  `DwTerrain0/1`) from `FarTerrain.dust` (client chunks below permeable canopies, then LSS/Voxy/DH ground,
  `TerrainTiles.dustGround`). A column under leaves without measured ground is unknown (canopy tops stood dust 20–35 m
  over a jungle floor). Fine takes each cell's lowest column, coarse the mean; `dwFloor` blends fine → coarse → source
  map, fine handing over inside its known area (8 cells).
- Unknown coarse cells: after the first full survey sweep a cell holds its nearest known height until known or out of
  the tile; before it the nearest is taken afresh (`DustGroundFirstFillProbeTest`). The sweep survives a gliding
  re-centre and restarts at the eye after teleport/respawn/reset. Traps: a mean of the known area or blending into the
  map from the known edge floats over a valley and ends rays short (`DustGroundRayEndTest`); re-taking the nearest each
  refill moves the far floor as the player moves (`DustGroundTest.farFloorHoldsWhileMoving`); no step over 1 m per 2 m
  at the drawn edge (`DustGroundTest`). Re-centred tile refills the same tick (`DustGroundRecentreTest`); one height
  reference for all views (`DustGround.refY`); survey ≤ 0.25 ms/tile/tick (`SURVEY_NANOS`). Floor softness
  (`gDwFloorSoft`) 0.5 m on fine-known ground, 3 m on estimates (3 m on true ground left an eye 1.6 m up in clear air).
  `PallGround.learnAround` feeds the source map from the coarse tile. Known limit: past drawn chunks without LODs held
  heights keep one height per bearing (radial ridges to 1.8 km). Java reads the eye's floor via `DustGround.floor`.
- Per source: a 128² terrain map (`PallGround`, `Sampler3`) and two material tiles (`DustMaterialTiles`, fine/coarse at
  the server's dense/outer cell; RGBA8 water/sand/hard/known, 1024 cells a frame from `SourceMaterial`; known cells
  never change). Water is a material of the same wave (`dwDustDensity` mixes in the spray row); base surge is a second
  term (`dwSurge`). The density reads the shares at the dust's age through the tiles' box mip levels (`dwMaterial`,
  levels 1-6, `glGenerateMipmap` on upload; Java `DustMaterialTiles.share` sums the few texels a read touches straight from
  the cells, never a whole level: a render-thread rebuild per filling frame costs ~0.6 ms a source,
  `DustMaterialReadCostTest`): lateral turbulent spread σ by Taylor's law (`dwSpread`:
  σv 1 m/s, T_L 50 s, est.; 86 m at 2 min), level log2(2σ/cell). Level 0 alone draws a shore as 64 m cell stairs with a
  razor edge for the haze's whole life; bilinear box levels leave a ripple under 0.15 σ (`DustShoreSpreadTest`). No dust
  indoors (outdoor-air window) or under the fireball's footprint.

## Laws as inputs
- `PallField.waveTable` (once per detonation): per radius front arrival, `paved` share, fire-zone share; per log age
  (`AGE0` 0.05 s to `lifetimeEnd`) drawn top and optical depth with slopes (cubic Hermite); spray per node. Settling and
  dilution are the law's (`DustModel.Column.depth`). Age is motion age M (real time plus counted jumps;
  `Active.airSeconds`, `PallField.motion`), never the strike clock: a slept-through night ages the dust its hours.
- Presentation deviations (marked in code and guide): height ×68/58 (`PallField.PRESENT_HEIGHT`: crest just under a 120
  m camera's horizon at 4.5 km from 1 Mt); the hump; the textured transfer (`dwTransfer` ↔ `PallField.transfer`: optical
  depth above 1 compressed, matte face). The haze level holds the law's depth under ln 100 (`dwHazeDepth` ↔
  `PallField.hazeDepth`, whole column after material, paved share and fade; within 1 % of the law to τ 3.3).
- One field for every camera: density takes no camera input (texel 5's w stays 0); every ray reads the law's whole
  column as drawn. Checks: 15 kt at 1.5 km straight down from a hill passes 1 % at 1 min, 1.7 % at 20; from 400 m up at
  2 km, 70° down, under 1 % at 70 s and 2 min over soil and hard ground (`DustOneFieldTest.fromAboveTheHazeIsTheLaw`,
  `hardGroundFromAboveFollowsTheLaw`; the transfer alone passes 12–20 %); an eye inside sees depth growing with height,
  no step at the haze top (`theEyeInTheDustSeesTheSameDust`). A lighter inside column clears the ground below a standing
  eye and flips the screen at the top. The hold keeps the stem-foot carpet under the stem's density (`StemFootTest`: the
  bare law, 0.6/block at 60 s from 15 kt, raises a bell).
- Java readers read the wave as drawn (`DustOneFieldTest`, `DustWaveCopiesTest`): `PallField.drawnTau`
  (`MushroomField.groundUnder`), `drawnTop` (`BlastDust`), `addDrawnEye` (`NukePall.eyeDust`), `DustSources.eyeDepth`
  (adaptation boost on the haze share only: on the textured level it washes white). Sound/medium read
  `BlastWall.sigma`/`tau` (`nuclear.md`).

## Readers
- Pall rays end at the dust: the dust pass runs first, then `fx_dustwall_limit` writes the depth where resolved dust
  (`wallLayer`, as the composite reads it) passes under `RAY_EXIT` (2 %), and (g) where it passes `DUST_SEEN_T` (10 %),
  behind which a ray stops once its own transmittance is under 0.2 (`tools/pall_dust_seen_probe.py`,
  `pall_dust_seen_exit_probe.py`). Pall GPU parts sum in stamp order (`PallPass.stamp`).
- March outputs: light/opacity, occupied depths, two intervals (`wallSplit`: A to the first clear gap > max(48, 0.1 t)
  blocks; without a gap, at the bend of optical depth, `dwKnot`). Readers take transmittance in front of their depth by
  interval (`wall_layer.glsl` `wallPrefixT`, `wallPrefixShare`, `wallTo`, `wallCut`; Java `DustIntervals`,
  `DustIntervalsTest`). One slab for thin haze before a dense wall put the wall in front of every haze reader (0.36 vs
  0.88 at 700 blocks); the knot keeps readers within 0.17, ≤ 0.13 per 10 blocks (`tools/dust_wall_split_probe.py`,
  `dust_wall_knot_sweep_probe.py`, `dust_wall_knot_bias_probe.py`); dust thinning with depth stays one slab.
- Composite: each smoke/mushroom sample inside the interval obscures wall opacity behind it by the wall's own intervals
  (`wallOcclusionStep`; one slab drew grey "spires" over the dust top; contract `interval`). A pane truncates wall and
  interval. Haze-only: haze starting within 8 blocks is taken in front of other air in one step, an eye above keeps the
  split (contract `hazeonly`). Quads and probes use `pall_front.glsl` `dustWallThrough` (`DwDiv` 0 = no pass), counting
  only dust in front of the pixel's depth.
- Diagnostics: undrawn visible dust warns once (`DustSources.undrawn`); `incoming.nukeDiag` per-second summary;
  `incoming.dustwave.notReadyFrames` (env `INCOMING_DUSTWAVE_NOT_READY`) forces not-ready; `dw:probe=-2` writes each
  ray's end, scene distance, relief end, floor; `dw:dump`; `dw:ground=` dumps maps, known cells, tick cost.

## Budget
- With the pall ladder: LOW 7, MEDIUM 15, HIGH 24 ms (`PallPass.Quality.budget`); wall divisor and step cap per rung
  (`LADDER[..].wallDiv()`), doubled when only haze is left. Checkerboard rays; resolve averages ~10 frames. Young-window
  targets (2560×1600, RTX 4060): HIGH 8.5, MEDIUM 6.5, LOW 4 ms; later ≤ 2 ms. Integration features cost 5–10 % of the
  march.
- Program size: each inlined `dwDensity` call copies the whole density (llvmpipe: 318 kB one site, 725 kB two, march up
  to 2× slower). `dwAccumulate` has one call site; `dwSourceDensity` calls `dwDensity` once, noise switched by global
  `gDwMean`. Each inlined `dwFloor` costs AMD ~1.5 KB (one per light path: 127 vs a 114 KB budget): read once per
  sample, shared via `gDwFloorAt`; one `wallLayer` call per composite (a second cost AMD +13 %). Check linked size after
  adding a call of density, bound, light or floor.
- Composites (`fx_pall_composite`, `wall_layer.glsl`) run at full resolution (4.9–7.6 ms at 2560×1600). Display reads
  dust from `DwHalfRead` (light, medium in front, share behind) at the rays' upsample taps of its depth class: medium
  and share over dust-reading taps only (averaging dust-free taps let dust show through a cap ×3.7,
  `tools/pall_half_edge_probe.py`); unmatched or see-through pixels read dust directly. Artem's Zearth +165 s MEDIUM:
  8.5 → 4.8 ms; contract `half`. Gather: four nearest march pixels (a 3 × 3 tent cost 1.7–2.5 ms more).

## Pitfalls
- From above, ground shows through dust only where something is drawn behind (vanilla render distance is a sphere: 12
  chunks, a 70° ray from 400 m lands 27 chunks out): sky behind reads opaque at 15 %. Judge with LODs
  (`tools/client_scenario.sh commands voxy`) and the march dump.
- The per-ray tuft lifts only the far top seen edge-on: rays meeting the band nearer than ~1 km take none (`dwRayTuft`;
  clamping drew vertical bands, `probe_gl.py tuftnear`); crest tufts only while the eye is above the band.
- The blend window (24–60 s) evaluates both levels (+35 % march). Stochastic level selection per sample shimmered and
  darkened (frame-averaged transmittance is not the blended density's): a cheaper window needs one density per sample.
- Nothing rides with the front or is placed by bearing × front radius: it slides, flutters, reads as one carried mass
  (`DustWallGlslTest`, turning/births checks in `dust_wall_gl.py`).
- Flicker is fixed in time, not blur: sample grid fixed along each ray with per-frame offset, ray jittered inside its
  march pixel (else 4-pixel stairs); resolve reprojects through the settled top, reads the march lattice, checks
  previous depth, clamps to the depth-alike 3 × 3 with the pixel's sample, restarts on detonation, clock jump, resize. A
  fixed offset sparkles on the far billows; a shadow tap on fine texture re-shades the face each frame. Offsets start at
  per-pixel integer-hashed phases (interleaved gradient noise leaves a dot lattice).
- A long thin span skips the lit skin (light 0.10 vs 0.32, dark specks): a dense sample after it finds the span's first
  dense cell and retakes the thin sample ending there (contract `skin`).
- No scene depth: the ray ends on the nearest source's relief traced in 64 steps (`dwRayFloor`; 24 skipped a 64-block
  ridge). Presentation: a ray under the undrawn ground's horizon is raised by `w ×` the needed rise, `w` full for an eye
  ≤ `HORIZON_LIFT` (4 m) over the drawn-edge floor, 0 from 8 m or when LODs drew far ground (`SceneDepth.lod`); else the
  wave floats over a sky strip. The lift is chosen per row (a per-strip quantity flipped it within 5 cm; a fixed angle
  cut the wave from hills and through LOD holes; `dust_wall_lift_threshold_probe.py`, `dust_wall_horizon_probe.py`). The
  last 1 px is vanilla's fogged edge (`dust_wall_contract_gl.py horizon`). Horizon, ray end and second search share one
  dynamic loop (a second loop unrolled on AMD: 114 → 150 KB).
- March, resolve and composite judge "same place" by one rule (`pallSamePlace`). Frame air lies in front of the dust
  (`pallAir`, `pallAirLightOf`).
- A source map (1 Mt: 508 m cells, 4–13 known of 16 384 on Zearth Silo) alone floats the floor over valleys and ends
  rays at the drawn edge: the relief search reads the dust's floor (`dwFloorCoarse`, `DustGroundTest`) and keeps the
  pall's lift law.
- Colour (`dwDustTint`, presentation, textured level): coarse soil low darker, fines on tops paler (`gDwLow`), ±4 %
  per-point tint, debris greyer (one soil colour gave chroma ±2.7 vs ±9.8 on the reference). Never deepen hue by the
  main light's depth (ring at the fireball ↔ sun switch); the light term keeps one hue. MEDIUM/LOW: the shadow tap goes
  to the brighter light, the other takes its depth to the layer top along its direction; within ×1.5 both blend
  (`tools/uw_probe/onetap_flip.py` holds the switch under 1/255). Frame air carries ~45 % of the face's luminance and
  ~80 % of its blue at approach distances: colour work goes through light, not tint.
- The ray bound must stay under a 120 m camera, or near-eye rays march fine steps through empty air.
- RGBA16F: one transmission step moves reconstructed depth ~5 % at 1 % opacity, 1 % at 5 %.
- Harness path (no `DW_SOURCES`) declares source uniforms in its preludes (`ShaderSourceTest` reads `#else` too). A loop
  to a constant 16 with `break` unrolls and times out: loop to `sources`.
- Checks without a game: `tools/dust_wall_gl.py`, `dust_wall_contract_gl.py` (`volume`, `crossing` isolate crest and
  pane), `tools/nuclear_volume_warmup_gl.py`, `tools/uw_probe/probe_gl.py`.
