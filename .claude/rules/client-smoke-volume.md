---
paths:
  - "mod/src/main/java/ua/zentix/incoming/client/fx/smoke/HeroShape.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/smoke/PlumeShape.java"
  - "mod/src/main/java/ua/zentix/incoming/client/far/ShapeTrack.java"
  - "mod/src/main/java/ua/zentix/incoming/client/far/MatterRows.java"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/Hero*"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/Review852*"
  - "mod/src/test/java/ua/zentix/incoming/client/far/ScreenGrid*"
  - "mod/src/test/java/ua/zentix/incoming/client/far/CarveMirror.java"
  - "mod/src/test/java/ua/zentix/incoming/client/far/RaidTilesTest.java"
  - "mod/src/test/java/ua/zentix/incoming/client/far/Review852*"
  - "mod/src/test/java/ua/zentix/incoming/client/far/MatterRows*"
  - "mod/src/test/java/ua/zentix/incoming/client/far/Plume*"
  - "mod/src/test/java/ua/zentix/incoming/client/far/FirePlumeRowTest.java"
  - "mod/src/test/java/ua/zentix/incoming/client/far/ShapeTrack*"
  - "mod/src/test/java/ua/zentix/incoming/client/far/StemRowTaperTest.java"
  - "mod/src/test/java/ua/zentix/incoming/client/far/VolumeSlotsTest.java"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/VolCostProbe.java"
  - "mod/src/test/java/ua/zentix/incoming/client/far/WaterFloorTest.java"
  - "mod/src/test/java/ua/zentix/incoming/client/far/WaterMatterSwitchTest.java"
---

# Blast cloud volumes

Conventional blast clouds, matter rows and fire plumes drawn as volumes in the effects layer (`hero.glsl` in the
`fx_pall` ray; `HeroTiles` and the pall passes: `client-pall.md`). Sources and preparation: `client-smoke.md`; GLSL
pitfalls: `client-glsl.md`.

## Slots and shares
- `fx/smoke/HeroShape`, slots `FarBlasts.heroes` up to `VOL_MAX` by screen size: every land blast cloud draws for its
  whole life as four analytic densities moment-matched to the Gaussians `CloudModel.blobs` emits (cap layers, tapered
  stem with soot, crushed skirt, wave-lifted ground dust), so volume and matter rows draw one matter (`HeroShapeTest`).
- Slots are chosen before any source emits (`FarBlasts.heroSlots` in `SmokeFrame.build`; chosen after, a fresh strike's
  first frame drew twice). A slot fades over `HERO_FADE` (a fresh strike takes one at once, also into `FADE_ROOM` slots
  above the cap). Shares are set before emission (`FarBlasts.shares`, summing to 1): the slot's share as volume, the
  rest as matter rows (`heroShare`); a cloud wholly in its volume emits no cap/stem/skirt/ground clumps.
- Handover by need, never by age: a slotted cloud keeps its volume to the end (an age handover near the eye turned the
  clouds players look at into 16 m haze while far ones kept billows).

## Screen grid (near volumes)
- As engines draw many local volumes (Frostbite's and Unreal's local fog volumes in froxel fog, Hillaire 2015; Wronski
  2014): in a frame of these volumes alone (`Frame.heroesOnly`) every volume goes to the screen grid (`HeroTiles.bin`,
  flag 0 in texel 11.w); only one wholly past `GRID_FAR_MAX` keeps the per-pixel ray (flag 1). Froxels
  (`fx_hero_froxel`, `heroGridCell`; the pall's atlases, reprojection and sums) slice to `HeroTiles.gridFar` (farthest
  grid volume, a power of two in 256–16384 blocks; the previous frame keeps its slicing, `HeroGridPrev`). Frames with
  nuclear matter keep every volume in the general ray (no grid).
- A ray/grid split (largest few on screen in the ray) drew hard planes, cuts, slabs and holes where they met in a raid;
  the grid alone draws a raid clean and a Shahed-136 or Grad cloud from ~140 m as the split did (bench floor rung,
  2560×1600, 100 strikes: 12.9/19.6/20.0 ms outside/edge/inside against 15.3/24.1/25.4).
- History: a cell keeps its point count (R8 beside the medium atlases, `PallPass.VOLUME_AGES`, `Sampler4`). A young cell
  (under `GRID_YOUNG`) takes 4 points without history, 2 while young (halved by the slice interleave on floor rungs,
  whose young cells keep it, so a turn costs at most twice one point a cell there),
  spread over `GRID_SPREAD` cells narrowing to its own, as a running mean never below the converged share; a cell from
  one point of its own is sharp with grain after a turn (`tools/hero_grid_gl.py`: more points unspread are worse).
- Grid cells hold a cell's mean colour. Limit, for the volume smoke redesign (#881): a young Shahed-136 cap seen from
  77 m draws flatter and darker than the per-pixel ray (billow high-pass 26 against 36 at 8 s). Billows come back at the
  pixel by the carve, and a cloud's billows' own shadow
  is lit only when it is `HERO_FINE_PX` across. Lighting the carve's first crossing at the pixel failed both ways (one
  lit sample fell between billows; a whole march brought the ray's defects back and cost 168 → 235 AMD VGPRs). AMD's
  compiler is fickle here: a second light call, state over the walk, an int flag, a second factor where the grid is read or one `min` in `heroFlatD` each took
  it to 228–261 (`tools/amd_shader_check.py`).
- Clusters, as clustered lighting (`HeroTiles.gridLists`, `MushroomField.GRID_ROW`): 16 × 9 tiles × `BINS` depth bins,
  each entry the volume and its slices packed in one float (`HeroTiles.packed`); a cell skips entries outside its slice.
  A cell walks its cluster's first `GRID_WALK` entries and samples `GRID_MOST` of the rest at its jitter, each weighed
  by rest/4 (unbiased): one list walked whole cost a 300-strike raid 8–18 ms; a hard cap of volumes per cell dropped
  the fire-plume canopy overhead. A 300-strike raid asks ~270 000 entries (`ScreenGridSplitTest`, binning 0.6–1.8 ms).
- A cell takes each volume within its parts' span (`heroChord`): a matter row its Gaussian law exactly; a cloud or
  plume its noise-free envelope at `GRID_ENVELOPE` jittered places and the billows at the densest (a control variate:
  padded bounds leave old clouds a fifth full, so one billowed sample was empty most frames). The envelope reaches the
  billows' extent (`gReach`; ending at the plateau drew an outline).
- A volume is listed in every bin its boxes reach, so each cluster lists the ones begun in an earlier bin first and
  counts them in its header's third value; walks start each bin after them (re-reading them stopped 48 % of a raid's
  rays at the read bound).

## Carve
- Cells alone draw a cloud metres wide as a soft blob (12–16 px cells), so the volumes' ray restores detail at the pixel
  (`heroCarve`): it walks its tile's lists front to back and each crossing takes its own depth at the pixel in place of
  the cells' blur; where it saw every crossing the cells are not drawn (any kept share drew a halo on 43–55 % of a grid
  cloud's disc). Carving only the front-most volume left box edges and holes; per-cell records of strongest volumes
  were sparse and left halos.
- Depth per crossing: thin matter (under `GRID_VISIBLE`) its envelope's; more, its billowed depth over three samples; a
  matter row's a noise cell of its billows (3–`HERO_CARVE_MOST`, `heroCarveHere`: three over a deep cloud drew a flat
  grey box). The crossing the eye stands in moves to its envelope depth by 1 − e^(−σ·`HERO_EYE_SMOOTH`) (`heroEyeDepth`,
  presentation, owner's call): billowed places over a 100–200 m crossing gave grey speckle and see-through dense dust
  (`ShaderSourceTest.theEyesOwnCloudIsAFogNotSpeckle`). Each part smooths by the eye's own dust of that part (low parts by
  the low dust at the eye, cap and stem by theirs): smoothing the whole crossing by an eye in a wide ground layer drew
  the cap past it as a smooth balloon. The low parts (skirt, ground dust) and the rest keep separate spans on the ray
  (`heroChord`, the gap between them `gChGap`); a crossing parted by a gap is carved as two, each with its own samples:
  one crossing from the eye to the cap gave the cap a sample or two and its history converged on the envelope, a smooth
  dark dome with a hard rim (cruise missile from 50 m, 3–10 s; the all-ray reference and the cells alone drew billows).
- The first `GRID_CUTS` near crossings (`heroCuts`, `heroSetup` order via `heroCrossing`) cut the ray into the stretches
  `heroGridTo` reads, each crossing's depth into them exactly by its span's share (every bounded summary tried drew a
  halo or the wrong side); past the fourth, the walk's depth moments (the cells' layout drew nothing where they held nothing; worst-stretch p99 0.13–0.14 over five crossings
  against 0.04 under).
- Bounds `GRID_CARVE_READS`, `GRID_CARVE`, `GRID_ENVELOPED`; where one stops it, the cells' depth from the stop bin
  (`gStopZ`) stays for unseen crossings, less the blur of all it saw past there (stop and previous bin exactly, older as
  moments). Limit: that blur is estimated by the pixel's envelope (`ScreenGridRev6ProbeTest`).
  `ScreenGridCarveFuzzTest` holds the error over 20 000 rays (p99 0.049 whole, 0.085 stopped); `CarveMirror` is the rule
  step by step for it and the `ScreenGrid*ProbeTest`s. Tighter bounds (16, 24, 40) drew halos and blocks; 80 is no
  cheaper. No ray of a 150-strike raid stops at a bound (`carveWalkCost`); in a 300-strike raid 17 % from inside, 4 %
  from 400 m. Pitfall: a stopped ray beside a tile carved whole draws a seam on the tile line.
- A grid over `GRID_CLEAR` transmittance is not carved; an opaque one is (cells fill gaps between a young raid's
  columns, else a flat-bottomed mass; `ScreenGridOpaqueGapTest`).
- `heroGridTo` is read at one place, `heroSetup`'s last pass (inlined twice it doubled the code). The ray reads the grid's
  sums in depth order: before each crossing the grid from the last point to its entry, after the last to the world, as
  differences of sums, so both composite front to back as one medium; composite and layer mix then find the near
  volume cleared. The composite's surface split (`heroBoxesTo`) walks clusters too, from each bin's first volume begun there, bounded by
  `GRID_SPLIT_READS`.
- Bench splits from the client environment, set by the bench mod (`tools/stand` `DiagSwitches`, the shipped mod reads no
  environment): `INCOMING_DIAG_NEAR` (> 0: all-ray reference), `INCOMING_DIAG_RAYS`
  (65536: no carve), `INCOMING_DIAG_RUNG` (−2: follow the GPU budget as in play).

## Light
- Open-sky laws, not the pall's: sky light as on open-sky blocks (`PallPass.Frame.heroSky`; the pall's sky drew blue by
  day, black at dusk), fire light with reach 16 r and on-screen cap (`fx_balls.glsl`; unclipped, a crater fire 80 m
  below lit the night cap flat orange). Volumes enter the near volume only as the grid; a frame with nothing else and an
  empty grid skips the passes and clears the sums to clear air.
- Light from below is the sunlit ground shaded along the sun's ray from that ground (`heroGround` stand), never the
  column through the point (a flat black underside). A high cap shades the sun and its share of sky on points below
  (`heroCapAbove`; light samples reach only 1.2–1.4 cap radii, so ground dust under a 200 m cap glowed white).
- Light depths are baked once a frame into `HERO_LIGHT_N`³ nodes per volume (`fx_hero_light`, `heroLit`; the ~22
  envelope sums per sample were 67 % of the ray); the billows' own shadow stays live. The ray never computes light
  depths itself: live `heroLightDepths` held `fx_pall_hero` at 168 VGPRs vs 128 and doubled a raid's GPU time; the ray's
  cost follows its registers, not its arithmetic. A fire plume's cache nodes lie in its own frame (`plumeLightCell`,
  Java twin `PlumeShape.lightCell`, `PlumeLightTest`); box nodes lost the shade across a fire's column.

## Matter rows
- Every other source is matter rows (`MatterRows`, kind 1 in texel 10.w): curtain, condensation, water, launch clouds
  (trail strips go to ribbons), binned in emission order at equal extinction shares (a clump on a boundary split there;
  a full source always ten bins: regrouping by count switched a water strike's mist with its jets,
  `WaterMatterSwitchTest`), moment-matched to capsules (σ around a segment), five a row, two rows a source while rows
  last, then one capsule each (`MatterRowsTest`). A row's bounds end at `Source.floor` (water surface; torn cover).
- A capsule reaches where τ across falls to 0.01 (`MatterRows.reach`); rows take 3 to half-share steps. Each capsule is
  eroded against its own peak and divided by the erosion's mean keep (body 0.568, ends 0.407, `FirePlumeRowTest`):
  against the row's peak a bent row's far capsules drew 6–27 %. Few steps (matter rows, every crossing past three budgets at two samples) are stratified over the whole crossing (an
  adaptive jittered march drew a 0.67-τ capsule at 0.50).

## Shape tracks and tiles
- A shape rebuild (`HeroShape.write`) costs 0.1–0.3 ms, so shapes are cached (`ShapeTrack`) and rebuilt every 4 % of
  age (most overdue first, `volPlan`, ~1 ms a frame), from the drawn shape toward the model's one interval ahead, never
  snapping; a starved track moves by its last two model targets, never the drawn rate (feedback, `ShapeTrackTest`). A
  track undrawn over `SmokePreparation.GAP` restarts at the present (else hidden time plays as fast-forward). A part one
  end lacks keeps the other's shape and fades by extinction.
- Every drawn shape takes its box and column (texels 10, 11, 15) from its drawn parts (`HeroShape.bounds`): corners kept
  as their own floats left ending stems and moved dust up to 450 m outside and the box-marching ray cut them flat
  (`drawnPartsStayInTheirBox`, `aPartEndingFadesInPlace`).
- `HeroTiles` (32 × 18; a row by its capsules, a cloud by its column and low parts' discs) lists every overlapping box
  nearest first in one shared pool (`RaidTilesTest`: a raid's densest tile asks 231; fixed lists of 64 dropped the far
  half; past the pool every tile keeps the same most, its nearest). The ray takes the tile's clouds front to back, each with its own
  air, stopping when opaque; steps (4 × the rung's) are shared among boxes the ray crosses, never the tile list (a list
  change stepped whole tiles).

## Ground under the dust
- The skirt, heatless dust and the per-cloud ground grid (`LowGround`): `client-low-ground.md`.

## Surfaces in the composite
- The composite lays the rays' matter in front of a see-through surface (pane, water, the dust wave's entry) when the frame has heroes
  (`PallHeroes`, `fx_pall_composite` `mediumTo`): heroes march from the eye, so the near-volume split put street smoke
  behind every pane. The ray pass also writes the volumes alone (`fx_pall` `heroColor`) into the right half of a
  double-width history (`PallPass.HERO_RAYS`, `PallHalf`, read as `PallHeroHalf`).
- At a surface each matter takes its own share (`frontOpacity`, `frontLight`): the field's transmittance is the ray's
  over the volumes' (they multiply in any order), split by its noiseless depth in front; the volumes' by their boxes'
  length in front (`heroBoxesTo`). One share for the whole ray put matter on the wrong side
  (`Review852CompositeSplitTest`). Both surfaces' terms come from one pass a pixel (`surfaceTerms`; each inlined field
  copy cost AMD's compiler hundreds of MB, `Review852FrameOrderTest`).

## Fire plume rows
- Crater fuel and substation oil plumes are plume rows (`FireSmoke.rows`, `PlumeShape`, kind 2), written after clouds
  and before matter rows: the Gaussian plume law in the ray. Nine knots at far·(k/8)² (rise, σy, σz, λ per metre of the
  source as it was x/u ago, `FireSmoke.knots`) interpolated in √(x/far); section across the local axis slope
  (n = (y − h)·cos θ, λ·cos θ) so λ holds at any slope (`FirePlumeRowTest`: axis τ 81–105 % of `FirePlume.tau`).
- A knot where nothing burned takes the nearest burning knot's plume; the edges are the row's window soft over σy (zero
  knots thinned smoke ahead and stepped). Billows: matter-row erosion over a Gaussian section (`HERO_KEEP_SECTION`),
  noise of a per-source size drifting by a CPU-advanced phase (no jumps on size or wind change).
- `HeroTiles` bins a plume by `PlumeShape.SEGMENTS`; bounds are the boxes of its path pieces in its own frame, 3σ with
  the slope's widening (`plumeSpan`, Java twin `PlumeShape.span`, `PlumeSpanTest`: no closed form holds; its whole box
  marched ~770 m). Rows go largest on screen first (reach over distance, a tenth behind the eye; insertion order dropped the newest fires); knots rebuild every
  `KNOTS_EVERY`, at most `KNOT_BUILDS` a frame. A plume is no preparation source (`FireSmoke.PLUMES`); with the volume
  off it is not drawn. `plumeKnot` maps knots to texels as code.

## Cost
- Hero-only frames use their own program `fx_pall_hero` (`PallPass.heroMarch`, `hero.glsl` without nuclear parts): in
  the general ray (256 VGPRs, spills) the walk ran 2.3× slower. Its history half resolves alone (`PallHeroHalf` 2).
- Every crossing first takes its parts' closed-form bounds (`heroChord`: cap ball padded by billows, stem tube past its
  ends, skirt and ground within 2^¼ radii, capsules 3σ, plume pieces): a ray beside all bounds takes nothing and the
  march only their span (the box span drew grain). Samples `PallHeroBudget` (`Quality.heroSamples` × rung steps), each
  crossing two thirds of what is left; past them a cloud takes two stratified cached-light samples, a row its noise-free
  law lit once (`heroCrowd`; one light call in the program: a second copy exceeded compiler memory). A cloud's crowd is
  never a noise-free chord (smooth balloons).
- `Quality.heroBudget` (LOW 3 / MEDIUM 5 / HIGH 8 ms; a frame-kind change restarts the window,
  `PallDetailTest.volumesAloneKeepTheirOwnBudget`) does not hold in a raid: at 100 strikes, 2560×1600 the floor rung
  costs 14.5/25/28 ms outside/edge/inside, ~14 ms in crossings past the samples and 13–17 ms in 100 crater plumes; own
  shadow, light arithmetic, half samples and the slot cap measured no gain.
- AMD scratch budget (`fx_pall` 200 of 212 dwords): read a cloud's texels where used (`heroT`), never cache them in a
  `vec4` array; texel tables are code, not constant arrays indexed in a loop. The fire-light balls' loop keeps a bound
  the compiler cannot fold (unrolled it inlined every density: compiler memory 1126 → 910 MB when fixed).
