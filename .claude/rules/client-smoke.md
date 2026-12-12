---
paths:
  - "mod/src/main/java/ua/zentix/incoming/client/fx/smoke/**"
  - "mod/src/main/java/ua/zentix/incoming/client/far/**"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/**"
  - "mod/src/test/java/ua/zentix/incoming/client/far/**"
---

# Blast cloud preparation

- Cloud construction must not integrate future wind or walk future terrain. `Thermal` shares bounded, immutable
  rise tables keyed by buoyancy, initial buoyancy acceleration, minimum radius and stratification; drift stays
  per cloud and advances only to the requested age. `CloudModel.shear` and `GroundDust.support` likewise advance
  their original integration grids on demand. Dust extinction/lifetime needs mass and widths, not street paths
  or clump positions. Settling is common to an annulus at a given age: compute it once, not once per ring/sector.
  `CloudBuildTest` checks terrain-free lifetime probes, independent wind histories and out-of-order age queries;
  frozen eager-model samples cover sheltered shear, apex/table boundaries and street emission across a rewind.
- Blast sources provide `Source.bounds` before `emit`: absolute age, growth and wind, without clumps or terrain reads.
  Include young ejecta, condensation and water. `SmokeVisibility` uses the actual layer matrix (bob and zoom), side
  planes (distant effects fold in front of the far plane), and haze at the nearest/highest bound edge.
- `SmokePreparation` selects at most 128 nearby/large sources with 20% retention hysteresis and refreshes at most
  16 within a cooperative 2 ms frame budget. A source gets at most 0.5 ms before yielding to the next one. Refresh
  priority uses snapshot age in seconds, including time hidden, with young clouds first. Reserve the measured
  source cost plus margin before starting its next emit. Never replay a partial snapshot or one from the future.
  On return from exclusion, discard a snapshot older than 0.25 s until the first fresh update; continuously visible clouds retain their last
  complete snapshot even when the refresh round is longer at low FPS. Between refreshes a snapshot is replayed moved
  on at each entry's rate from the sample before (matched by identity, `Sink.slot`: every group whose count changes takes
  its own numbers, or the matter after it moves at another entry's rate, `WaterReplayTest`), no farther ahead than that interval:
  held still, a cloud of a 100-strike round stood for ~6 frames and stepped every 0.1 s (`SmokePreparationTest.matterMovesEveryFrameBetweenRefreshes`).
  Preserve original source order during replay: the matter rows bin clumps in emission order. The frame after a gap
  over `GAP` (0.5 s with no draw while the grid clock ran: a hidden window) refreshes every selected source, past the 16
  and the frame budget (each within its 0.5 ms), with no rate over the gap: refreshed a round at a time, the rest drew
  where they stood when the window was hidden (`SmokePreparationTest.aFrameAfterAGapDrawsNoSampleFromBeforeIt`).
- Selection uses distance to the bound centre: broad empty margins must not dominate nearby clouds.
  `GroundDust.support` builds interval bounds from displayed-ring mass moments, monotone lofted fractions and
  entrainment survival; common ring settling cancels. Positive/negative wind sums cover terrain delays.
- Dust keeps the original fine `PATH` nodes and spatial sampling density: coarse hidden steps skip walls and put
  street dust on roofs. `Source.maintain` advances only hidden terrain paths, without cloud emission, in a rotating
  0.5 ms share of the same 2 ms budget (0.125 ms slices). Completed nodes survive a yield; a completed path bracket
  is reused until the next node. Terrain access stays on the client thread. A return never synchronously bypasses
  the preparation budget to catch up, and cannot publish a partial or pre-hide snapshot.
- `FarTerrain.dust` shares one weakly world-owned cell cache across strikes, before every `TerrainTiles` backend
  (LSS, Voxy, DH): loaded columns for one tick, distant columns for one second, including absent heights. Switching
  to loaded chunks or rewinding invalidates cells immediately. Cache values must not retain the weak world key.
- Every source goes to its matter rows (`SmokeRibbons.collect` → `MatterRows.sink`): its clumps for the volume's rows, its
  strips into the frame's ribbons. With the volume off (its programs failed, the GPU watch turned it off, the first
  seconds before it is ready) the rows are not drawn and strike smoke is absent; ribbons still draw.
- Ribbon planning runs off the client thread (`SmokeRibbons.flush` with a `Planner`; the game's is one daemon thread
  "Incoming Smoke", started by its first plan, drained and stopped by `SmokeRibbons.reset` on world exit and replay seek;
  `-Dincoming.smoke.inline=true` plans on the client thread). The client thread fills one `Draw` (the frame's ribbon
  pieces and veil Gaussians), seals it (outputs to a `Recording`) and hands it over; the other `Draw` plans the previous
  frame (fill, `fit`). Each frame draws the last completed plan: recorded ribbons re-anchored at the current eye, so they
  face the current camera; the veil is merged and laid on the client thread (`VEIL`). The plan lags one frame; an unfinished plan after `WAIT_NANOS` keeps the previous one drawn.
  A plan is drawn only across a small change of projection and eye (`Recording.fits`: 3% pixel angle and half-diagonal,
  1 m): after a zoom or a jump the frame is planned at once on the worker and drawn in the same frame (a 4× zoom drew
  121 screens from the old plan). At any other view than its own, the recorded ribbons are measured on the current
  screen by the plan's fill law (`Recording.trim`): a turn brings pieces planned beside the old frame into view (30°:
  20.2 screens of a 13.3-screen plan). Over the budget, the most visible are kept in `fit`'s order while they fit;
  over by more than the fade share (1 − `FIT_FADE`), the frame is planned at once. Never draw a recording without it.
  The camera vectors of a frame are copied into the filling `Draw`'s storage (`cameraBasis`), never into one being
  planned, and without per-frame allocation. The planning `Draw` reads only its own arrays and immutable or frozen inputs
  (`FarView` holds copies of the camera vectors); a strip's terrain visibility is taken on the client thread when it is
  laid. No Level, chunk or BlockState access in planning; emits (terrain) stay on the client thread. `SmokePipelineTest`:
  the planned frame k + 1 draws exactly the inline frame k on the 100-strike raid, also on a real thread, and world exit
  mid-plan drains it.
- An arriving blast's ground dust is built off the client thread (`CloudModel.later` from `FarBlasts.add`/`airburst`;
  7–9 ms of Java per blast in the 150-strike `cpu-raid`, 40 Grad rockets in a few ticks): the client thread builds all
  but the ground dust (ball, flash, light, rise, fuel; near effects use only these), the "Incoming Dust" daemon threads
  build a twin cloud from the same inputs, and `FarBlasts.adopt` takes the twin's `CloudModel.Dust` (ground dust,
  skirt, ends, lives: one immutable holder, `ready` once set) at the next frame before the volume slots
  (`SmokeFrame.build` → `FarBlasts.frame`) or client tick, never between slots and emission. Threads: one below eight
  cores, two from eight (a build ~7–10 ms: one drains a Grad salvo in ~0.4 s; a quarter of the cores at most), one below
  normal priority. The twin keeps the shared cloud's lazily advanced tables (drift, shear) on the client thread.
  Terrain stays on the client thread: `GroundDust.sample` reads the skirt's relief ahead at exactly the points
  `channel`/`floor` ask for (same helpers `arc`, `around`, `radii`, `reachStep`, `floorOf`; the reach search's points
  only where a ring point stands a `WALL` above the wall base, as `channel` searches only then); a missing point fails
  the worker's build and the client thread builds it (`CloudModel.builtHere`). The snapshot is sized once for its
  points (Grad ~64 KB on open ground, ~225 KB in a street) and released only when the worker's task has ended
  (`CloudModel.Build`: cancelled, it is skipped or finishes and is discarded). Until adopted (`CloudModel.ready`) the
  event emits condensation, curtain and water only, holds no volume slot, and `life()`/`capLife()`/`groundLife()` are
  NaN: every `FarBlasts` read of the dust or the lives checks `ready`. A cloud waiting past 0.5 s
  (`FarBlasts.DUST_DEADLINE_NANOS`, inside the 0.6 s slot fade-in) is built on the client thread, one a frame, oldest
  first (`CloudModel.settleHere`): 150 blasts at once behind one worker (~1.2 s of builds) drain from both ends. Inline
  with `-Dincoming.dust.inline=true` and in a Flashback export. `CloudLaterTest`: bit-identical lives and clumps
  against the eager build, no terrain read off the calling thread, refused, cancelled and overdue builds, open ground
  without reach points. `FarBlasts.buildDescribe`: client ms per blast by part, worst frame, worker ms per build (builds
  that ran), adoption wait, overdue builds. Limit: about 7 ms per blast stays on the client thread (fixed
  `smoke-salvo`, llvmpipe, 11.5 inline), no part dominant: relief read-ahead 1.8, air 1.5 (`air`: light, weather,
  local wind site), handoff 1.2, event 1.1, cloud 0.6, surroundings 0.5; the reads are terrain, which stays on the
  client thread.

- Scattered sources (`Source.scattered`: nuclear `BlastDust` breach streaks, the flash's smoke `Puffs.spread`, collar and
  canister `Wisps`) are many small clumps far apart: each part (from one `Sink.part` to the next; the snapshot keeps it
  as kind 3 without an identity) is one capsule moment-matched to its clumps, five a row in Z-order of 16 m cells
  (`MatterRows.morton`), within `SCATTERED_ROWS` (half) of the rows, past it the parts nearest the eye. Ten capsules in
  emission order smeared 256 streaks over a city into 304–660 m blobs (`ScatteredMatterTest`). A part's grouping and its
  clumps' identities are separate calls: `slot` numbers matter for the replay's rates. Near the eye in conventional play
  each row of five is a volume that competes for the near slots (`HeroTiles`): a Shahed-136's torn-turf ring as a capsule
  per four patches (~15 rows) pushed its own cloud into the screen grid (a soft ball, sandbox frames), so `FrontDust` and
  `NearLitter`'s site dust are ordinary sources (ten capsules in emission order; front dust emits by angle, `FrontDust.order`,
  so they are ten sectors of its ring).
- `Wisps` (fx/smoke): small short billows a thing throws (site dust beside the eye `NearLitter.dust`, vapour collars, the SAM
  canister puff), moving as the effects particles do (per tick: push added, moved, velocity × drag; closed form
  `Wisps.moved`), half-size two σ, opacity the Gaussian's centre depth (`WispsTest`); one shared source per use
  (`Wisps.shared`, made anew after a world change), scattered (a capsule per burst) except the site dust. Solids stay particles (nuclear litter scraps
  `Fx.flake`, crest drops `Fx.drop`); there is no smoke particle.

- A strike the client did not see (`ClientStrikeClouds`: late join, dimension change, replay seek) is built by the same
  paths with `FarBlasts.Resent`: born its motion age ago, silent, in the world air of its moment (wind, stability,
  humidity from the server; the local site under that wind) and over the ground the server measured before the crater
  (`StrikeClouds.surface`, the client's `overSurface` columns, `Terrain.dustTop`). The dust sectors read today's ground
  (a crater changes the inner band). A model costs ~2.5–3 ms to build, live or resent, so resent builds share
  `BUILD_NANOS` (3 ms) a tick, nearest first, each waiting up to `CHUNK_WAIT` for the chunk under it.

- Blast cloud volumes (`fx/smoke/HeroShape`, `hero.glsl` in the general `fx_pall` ray, slots `FarBlasts.heroes`, up to
  `VOL_MAX` 256 by screen size): every land blast cloud is drawn for its whole life as four analytic densities
  moment-matched to the very Gaussians `CloudModel.blobs` emits (cap layers, the tapered stem pieces with their soot, the
  crushed skirt, the wave-lifted ground dust), so the volume and its matter rows draw one matter (`HeroShapeTest`:
  extinction per part, stem foot/top σ and soot share). Slots are chosen before any source emits (`FarBlasts.heroSlots` in
  `SmokeFrame.build`; chosen after, a fresh strike's first frame went to the matter rows whole as well as to its volume). A
  slot fades in and out over `HERO_FADE` 0.6 s (a fresh strike takes it at once, also into one of `FADE_ROOM` 32 slots above
  the cap while others fade out). Each cloud's shares are set before it emits (`FarBlasts.shares`, summing to 1): its volume
  (its slot's share) and matter rows for the rest. Handover by need, never by age: a slotted cloud keeps its volume to the end
  (an age handover near the eye turned the clouds players look at into 16 m haze at half their life while far ones kept their
  billows). A land cloud wholly drawn by its volume emits no cap/stem/skirt/ground clumps; otherwise they go to the matter rows
  at the share it leaves (`heroShare`). The fire-light balls' loop has a bound the compiler cannot fold (unrolled, its eight
  envelope samples inlined every kind's density: compiler memory 1126 → 910 MB).
  Near and far, as current engines draw many smoke volumes (Frostbite's and Unreal's local fog volumes and particles in the
  froxel fog, Hillaire 2015; Wronski 2014): in a frame of these volumes alone (`Frame.heroesOnly`) every volume goes to the
  screen grid (`HeroTiles.bin` with the grid: flag 0 in texel 11.w; only one wholly past `GRID_FAR_MAX` keeps the per-pixel ray,
  flag 1): the near volume's froxels (`fx_hero_froxel`, `hero.glsl` `heroGridCell`; the pall's own atlases, reprojection and
  sums, idle in such frames) sliced to `HeroTiles.gridFar` (the farthest grid volume's far depth, a power of two in 256–16384
  blocks; the previous volume keeps its own slicing, `HeroGridPrev`). A cell keeps its history length (points held, R8 beside the
  medium atlases, `PallPass.VOLUME_AGES`, read on `Sampler4`): a young cell (under `GRID_YOUNG` 8 points) takes 4 points
  without history, 2 while young (divided by the slice interleave: 2 and 1 on the floor rungs, whose young cells keep the
  interleave, so a turn costs no more than twice one point a cell there), spread over `GRID_SPREAD` 3 cells narrowing to its
  own, blended as a running mean never below the converged share. The converged cell is spread over about three cells by
  its own bilinear reprojection; a cell coming into view from one point of its own cell is a sharp cell with grain, a grid
  after a turn (`tools/hero_grid_gl.py`: more points alone, unspread, are worse). The per-pixel ray beside the grid (the largest few on
  screen, crossfading by size) drew hard planes, straight cuts, slabs and a dark mass with a hole where ray and grid met in a raid
  (frames against the all-ray reference, `INCOMING_DIAG_NEAR` > 0); the grid alone draws a raid clean in every render and a
  Shahed-136 or Grad cloud from ~140 m as the split did. Billows come back at the pixel by the carve (below), not a close
  cloud's light: the cells hold a cell's mean colour, and a young Shahed-136 cap seen at a 77 m view draws as a flatter dark
  mass than the ray's (billow contrast, the luminance high-pass inside the cloud: 26 against the ray's 36 at 8 s). Limit,
  for the volume smoke redesign (#881): lighting the carve's first large crossing at the pixel failed both ways. One lit
  sample at an assumed place fell between billows (26); a whole march of the crossing gave 36 and the base's fire glow
  but brought the ray's own defects into a raid (jagged black blobs under the clouds in most of 10 renders of camera 1a,
  none in grid-only renders) and cost `fx_pall_hero` 168 → 235 AMD VGPRs. AMD's compiler is fickle in this program:
  a second light call in the carve, state kept over the walk's billow samples, an int flag or a second factor where the
  grid is read, or one `min` in `heroFlatD`'s test each took it to 228–261 (`tools/amd_shader_check.py`, variants). Grid cells light a cloud's billows (their own shadow) when it is `HERO_FINE_PX` pixels across. Scene bench (floor
  rung, 2560 × 1600, 100 strikes, GPU p50 outside / edge / inside): grid alone 12.9 / 19.6 / 20.0 ms against the split's
  15.3 / 24.1 / 25.4.
  The grid's lists are clusters, as clustered lighting's (`HeroTiles.gridLists`, `MushroomField.GRID_ROW`): 16 × 9 screen tiles ×
  `BINS` 16 depth bins of the grid's slices, each entry the volume and the slices its boxes reach there packed in one float
  (`HeroTiles.packed`); a cell skips an entry outside its slice unread. A cell walks its cluster's first `GRID_WALK` 24 entries
  whole and samples `GRID_MOST` 4 of the rest evenly at its jitter, each weighed by the rest's length over 4 (unbiased; the cells'
  blend averages it): one list a tile walked whole cost a 300-strike raid 8-18 ms of cells (every cell read hundreds of plume
  entries), a hard cap on volumes a cell (8) dropped the fire-plume canopy overhead (bench frames, edge and inside cameras). A
  raid of 300 strikes asks ~270 000 entries (`ScreenGridSplitTest`, binning 0.6-1.8 ms of CPU). A cell takes each volume within its parts' span inside the cell (`heroChord`):
  a matter row its Gaussian law over the span exactly; a cloud or plume its noise-free envelope at `GRID_ENVELOPE` jittered places
  (the depth) and the billows at the densest (a control variate: the parts' bounds are padded by the billows' reach and an old
  cloud's rolled-up cap and thin stem fill a fifth of them, so one billowed sample over the span was empty most frames), lit from
  the light cache (a cloud `HERO_FINE_PX` pixels across with its billows' own shadow). The cells' envelope reaches the billows'
  extent (`gReach`: the plateau's sphere ended it and drew an outline). The cells alone draw a cloud metres wide as a soft blob
  (12–16 px cells: soap, by frames), so the volumes' ray restores detail at the pixel (`heroCarve`): it walks its tile's grid lists
  front to back and every crossing it sees takes its own depth at the pixel in place of the cells' blur of it; where it saw every
  crossing the cells are not drawn at all (a crossing whose billows miss the ray, a silhouette's edge or a gap between billows,
  adds nothing: any share of the cells' blur kept there drew a halo, on 43–55 % of every grid cloud's envelope disc). Thin
  matter (under `GRID_VISIBLE`) takes its smooth envelope's depth, a crossing with more its billowed depth over three samples, a matter row's one a noise cell of its billows along the crossing (3–`HERO_CARVE_MOST` 12, `heroCarveHere`: three over a cloud cells deep draw a flat grey box with straight edges). The crossing the eye stands in moves to its envelope's depth by the dust at the eye, 1 − e^(−σ·`HERO_EYE_SMOOTH`) (`heroEyeDepth`; 10 m, presentation, the owner's call): three billowed places over a 100-200 m crossing give each pixel its own depth, a grey speckle, and the history's mean transmittance draws dense dust see-through (bunker-busters, eye 2 m up, rung 10: high-pass 8.4 of 255 converged against 1.3 for the cells; `ShaderSourceTest.theEyesOwnCloudIsAFogNotSpeckle`).
  The first `GRID_CUTS` 4 near crossings' entries on the ray (`heroCuts`, the same crossings in `heroSetup`'s order through
  `heroCrossing`) cut it into the stretches `heroGridTo` reads, and each crossing's depth goes into them exactly by its span's
  share, so it keeps its side of every near volume (five review rounds found rays where a bounded summary of the crossings,
  records, a weighted place, depth-group moments, drew a halo or put matter on the wrong side). Past the fourth cut the rest
  is laid by the walk's own depth moments there (the cells' layout drew nothing where they held nothing; on raid rays
  crossing five or more near volumes both give a worst stretch error 99th percentile 0.13-0.14 against 0.04 under five).
  The walk is bounded (`GRID_CARVE_READS` 640 entries, `GRID_CARVE` 240 bounds, `GRID_ENVELOPED` 16 crossings with envelope);
  where a bound stops it, the cells' depth from the depth bin it stopped in (`gStopZ`) stays for the crossings it did not see,
  less the blur of all it saw that runs past there: the stop bin's and, carried by stretch, the previous bin's exactly, older
  bins' as moments (a stop kept the halo of every margin it had seen; moments mixing a found cloud with thin gaps drew a seam).
  Limit: that blur is estimated by the pixel's envelope, the cells hold a cell's average (`ScreenGridRev6ProbeTest`).
  `ScreenGridCarveFuzzTest` holds the rule's error over 20 000 random rays split by up to six near crossings (99th percentile of
  the worst stretch 0.049 seen whole, 0.085 stopped), and `CarveMirror` is the rule step by step for it and the probes
  (`ScreenGrid*ProbeTest`). A grid letting more than `GRID_CLEAR` 0.99 through is
  not carved; a ray the cells hold opaque is (they fill the gaps between a young raid's columns: left to them its base and
  flanks are one smooth mass with a flat bottom; `ScreenGridOpaqueGapTest`). Tighter walk bounds draw a halo and blocks where
  they stop (16, 24, 40 by frames against the all-ray reference; 80 is no cheaper on the bench). Pitfall: a stopped ray beside one of the next tile carved whole draws a straight seam on the tile line. A volume is listed in every bin its boxes reach, so each cluster lists the volumes begun in an earlier bin first and counts them in its header's third value (`HeroTiles.gridLists`); the walk starts each bin after them (read from the list's start, the re-listed ones stopped 48 % of rays inside a 150-strike raid at `GRID_CARVE_READS`: blocks through a raid's cloud in the final clip). No ray of a 150-strike raid stops at a bound, from inside it, 400 m, 2 km or camera 1a (`carveWalkCost`); in a 300-strike raid a bound stops 17 % of rays from inside it, 4 % from 400 m or camera 1a. `heroGridTo` is read at one place, `heroSetup`'s last pass
  (inlined twice it doubled its code in the volumes' ray). The composite's surface split
  (`heroBoxesTo`) walks the grid's clusters too, from each bin's first volume begun there, bounded by entries read
  (`GRID_SPLIT_READS`). Cost splits on the scene bench: `INCOMING_DIAG_NEAR` (above 0: every
  volume in the per-pixel ray, the all-ray reference), `INCOMING_DIAG_RAYS` (65536: no carve) and `INCOMING_DIAG_RUNG` (−2: a client scenario follows the
  GPU budget as in play instead of pinning the setting) are read from the client's environment.
  GLSL: `smooth` is a reserved word (a variable named so failed the program in game, not in AMD's compiler check). Carving only the front-most volume left merged raid clouds with box-straight edges, holes and arcs (45 s frames).
  Records of each cell's strongest volumes (per cell, then per column) failed by frames: a cell's samples miss thin envelopes most
  frames, so records were sparse and left halos and cell-sized holes. The volumes' ray reads the grid's sums in depth order
  (`heroGridTo`): before each crossing the grid between the last point and the crossing's entry, after the last to the world, as
  differences of the sums (light and share seen from the eye), so both composite front to back as one medium; the composite and
  the layer's mix then find the near volume cleared (the ray holds it). Frames with nuclear matter keep every volume in the
  general ray (no grid there).
  Light by the open-sky laws, not the pall's: sky light on matter as on open-sky blocks (`PallPass.Frame.heroSky`; the
  pall's sky colour drew it blue by day and black at dusk), fire light with reach 16 r and on-screen cap (`fx_balls.glsl`;
  unclipped, a crater fire 80 m below lit the night cap flat orange). Volumes enter the near volume only as the screen grid: a
  frame with nothing else for the pall and nothing in the grid skips its passes and clears its sums to clear air.

- Every other source is matter rows of the same table
  (`MatterRows`, kind 1 in texel 10.w): the clumps the preparation replays for it (curtain, condensation, water,
  launch clouds; a trail's strip pieces, `Sink.strip`, go on to the ribbons, `client-fx.md`), binned in emission order at equal
  extinction shares (a clump on a share's boundary split there; a full source always its ten bins: whole clumps or a bin
  count following the clumps regrouped a water strike's mist ring with its landing jets, a ray's transmittance 0.61 in one
  frame at the street camera, `WaterMatterSwitchTest`) and moment-matched to capsules (Gaussian of σ around a segment), five
  a row, two rows a source while rows last, then one capsule each, shared (`MatterRowsTest`); a row's bounds end at its sources' `Source.floor` (a burst on water: its surface; front dust: the cover it tore). A capsule reaches where its
  τ across falls to 0.01 (1.5–3σ, `MatterRows.reach`); matter rows take 3 to half-share steps. Each capsule is eroded against
  its own peak and divided by the erosion's mean keep (body 0.568, ends 0.407: its matter whole, `FirePlumeRowTest`);
  against the row's largest peak a bent row's far capsules drew 6–27 % of their matter. Few steps (matter rows, every crossing
  past three budgets at two samples) are stratified over the whole crossing: the adaptive march's jittered start and
  its 0.5-τ steps drew a 0.67-τ capsule at 0.50 with three samples. A `?:` inside an expression loses
  its parentheses in Veil's writer: give it its own statement.
  A shape rebuild (`HeroShape.write`: the model's whole emission) costs 0.1–0.3 ms, so shapes are cached per cloud
  (`ShapeTrack`), rebuilt every 4 % of their age (most overdue first, `volPlan`, ~1 ms a frame): a rebuild starts from the
  drawn shape toward the model's one interval ahead, never snaps (snapping an extrapolated shape popped every edge), and a
  starved track moves on by the rate of its last two model targets, never the drawn rate (that fed corrections back:
  `ShapeTrackTest`). A track no frame drew for over `SmokePreparation.GAP` (0.5 s; a minimized window) starts afresh at
  the present: moving from the stale drawn shape plays the hidden time as a fast-forward. A part one end lacks keeps the
  other end's shape and fades by its extinction, and every drawn shape takes its box and column (texels 10, 11, 15) from
  its drawn parts (`HeroShape.bounds`): carried along as floats of their
  own, the corners left a raid's ending stems and moved-on low dust up to 450 m outside, and the ray, which marches only the
  box, cut them flat: straight-edged sheets and a dark mass over the bay at camera 1a in a third of the renders
  (`drawnPartsStayInTheirBox`, `aPartEndingFadesInPlace`). Screen tiles (`HeroTiles`, 32 × 18; a matter row by its capsules; each cloud binned as its column and its low parts' own
  discs, texel 15) list every box they overlap, nearest first, in one shared pool (tile headers, then the entries: a raid
  peak asks 231 of its densest tile, 53 000 of 95 000, `RaidTilesTest`; fixed lists of 64 dropped the far half at
  135–140 s; past the pool every tile keeps the same most, its nearest) and feed the ray: the tile's clouds front to back, each with its own air, stopping when opaque; steps shared
  per pixel (4 × the rung's ray steps) among the boxes the ray crosses, never the tile's list (a list change stepped whole
  tiles). The crushed skirt
  is drawn at `HeroShape.SKIRT_FINE` of its extinction on every path: the volume (`HeroShape.write`) and the clumps of
  `FarBlasts.Event.emit` for the matter rows (calibration to footage, foot τ 0.35–0.55 over a meadow; applied in the
  volume alone, the rows drew it 20 times denser, `Review852SkirtPathsTest`); the model keeps the whole mass for its
  laws and life; the wave-lifted ground
  dust at its law (GroundDust settles it by size bins: at the skirt's share it drew 5 % of the law). Dust raised without
  heat (`CloudModel.dust`, buoyancy 0: a collapse, a bomb's entry) is that ground dust part, never a cap (`HeroShape` `blob`; as
  matter rows its clumps lie on the same ground, centre 0.8·σv over the surface their footprint rests on, `HeroShape.cold`):
  a cap is a plateau with a sharp edge at the height the dust started, and drifted over lower ground it hung a flat
  underside there (a bunker-buster's collapse dust, 1.2 /m from 6 m over a meadow, nothing under it; `ColdDustTest`). Its
  extinction per kilogram is its own (`HEATLESS_FINE`, est.), held to street-level collapse footage (a dense mass, the street
  seen 10-20 m deep: 0.2-0.4 /m): a cruise missile's 7.7 m³ town collapse peaks at 0.78 /m 52 s on; at the skirt's share
  (`SKIRT_FINE`) it was a faint wisp, at the fines' whole a player 45 m from a bunker-buster's 82 m³ collapse stood in a
  brown wall (2 /m; 0.33 /m at 85 s at this share, clear by 120 s).
  Their density is a profile of the height over the ground under each point (height fog over a heightfield, as the nuclear
  pall over `PallGround`; Frostbite's and Unreal's height fog take a plane): `heroFlatD`, `heroSkirtD`, `heroGroundD` take
  `heroGround`, the cloud's own `LowGround` grid of 15 × 15 nodes over a square holding both discs (table rows
  `MushroomField.GROUND_ROW`, a cloud a row, a texel a node and its neighbour across, `hero_list.glsl` GROUND_*, `LowGroundLayoutTest`; header centre, steepest
  slope, half size), read bilinearly. One flat shape with one floor hung over ground lower than its floor as a slab: a cruise
  missile's skirt over a meadow 6 m below its town, bottom 3.9 m up, top a level plane through tree crowns
  (`HeroSkirtTest.lowDustLiesOnTheGroundUnderIt`). A node holds two heights of the dust-carrying surface (`FarTerrain.dust`:
  water and roofs stop it, leaves do not), read on a lattice `LowGround.step` apart (1 m, or the square over 96): the stand,
  the lower sixth of the surface over its own cell (`GroundDust.UNDER_RANK`, the heavy dust's own rule for the ground under
  it), where the profile stands; the floor, the lowest surface over its four cells and a lattice step past them, so the
  bilinear floor is at or below every surface a step wide or more. Between floor and stand the dust has its foot's density
  (a heavy layer fills a street between roofs, a crater, the lower ground past a terrace's edge), nothing below the floor;
  what lies under a surface is hidden by the world. A min alone as the stand dropped the layer into every pit around it (the
  dust around an 8 m crater lay under the ground there, `CraterDustTest`); 3 × 3 points half a cell apart missed a 6 m street
  under a 32 m cell (a ceiling at the roofs). A grid is read by `LowGround.Reads`, one cloud at a time within
  `FarBlasts.GROUND_NANOS` (0.5 ms) a frame, resumed across frames, again when the discs leave or outgrow its square or after
  `REFRESH_TICKS`; the old grid draws until then, past its edge as at its edge however long the queue holds it
  (`anOutgrownGridKeepsItsReliefWhileItWaits`), a cloud never read lies on a flat stand-in at its own base
  (`HeroShape.Low`: the lowest surface under a tenth of its dust, the noise's centre and bounds' floor) that never counts as
  read. The next turn goes to last frame's neediest cloud: no grid read first, then one its grid no longer covers, each tier by staleness (`LowGroundReadsTest`: a
  stand-in that counted as read left every cloud after a frame's first, a Grad salvo's, flat for life; a turn in asking order
  starves a salvo's later clouds). The burst's crater as the world holds it now (`LowGround.lower`, `FarBlasts.craterFloor`:
  the lowest column within the crater radius, read once a tick; the grid's relief may predate the crater) lowers the floor of
  the nodes its disc reaches and the stand of the cells it fills a sixth of, walked only when the crater or the grid changed.
  `CloudModel.crater` is the server's crater, one law: the charge's bowl in the ground's soil wherever the ground lies within
  its depth plus a block (`CraterModel.digs`, also `Craters.dig`), a breaching bomb's ejecta crater in the soil at the bore's
  mouth (`CloudModel.ejecta`; `CraterDustTest`). Light from below takes the stand (`heroGround`). Limits: a hollow narrower
  than the lattice step (a 6 m street under a grid square wider than 576 m: a bunker-buster's dust at 2 min) holds no dust of
  its own; a raised surface narrower than a sixth of a cell (a tower top, a roof under a large cloud) has the dust of the
  lower ground around it; ground the client has not loaded takes the part's base.
  Strike smoke and dust are outdoor air: every density the eye sees (the carve's and grid cells' envelope samples
  `heroSmoothSeen`, billows `heroSig`, the crowd's chord `heroCrowd` at its deepest point) × `heroOpen`; light depths keep
  the whole envelope (the share in every light path costs `fx_pall_hero` and `fx_hero_froxel` 12–13 % of AMD code). The
  share is `OpenAir`'s B channel (`OpenAir.dustOpen`; the pall's window, unit 13, bound for `fx_pall`, `fx_pall_hero`,
  `fx_hero_froxel` and, declared only, `fx_hero_light`): 1 above the column's dust surface (`Terrain.dustTop`: leaves and air
  pass, the low dust's own ground; a closed canopy leaves its floor skylight 11 or less), below it the voxel's skylight, 1 at
  14–15, falling to 0 over `HERO_OPEN_REACH` 3 more blocks (a doorway's reach for a minute-old cloud, presentation, est.), 0 in
  opaque blocks; the larger of the voxel's own and the trilinear value (a ground face beside a solid voxel keeps its share),
  the blend clamped half a voxel inside the window; past the window 1 (`HeroOpenGlslTest`). The reason: the low dust's
  heightfield floor runs under roofs and the eye fog would fill a house beside an impact (sandbox `scenery house`, camera in
  the room); the scene depth already ends rays at walls and hills. Limits: under an open-sided roof (a pavilion, a bridge)
  dust reaches three blocks in from its edge; glass passes skylight, so a glazed room takes smoke 1–2 blocks in.
  A held `OpenAir` section whose light layer the client's engine replaced (copy-on-write: a broken wall, a dug crater;
  `OpenAir.changed`) counts as missing, reread nearest first; an engine that hands out a new layer on every read (a whole
  window renewed three frames running, `OpenAir.engineCopies`) latches to the rotation alone, with one INFO line.
  The composite lays the rays' matter in front of a see-through surface (pane, water) when the frame has heroes
  (`PallHeroes` in `fx_pall_composite` `mediumTo`): heroes are marched from the eye, not from the near volume's end, so
  the near-volume split laid a street's smoke behind every pane, tinted, in near-volume cells. The rays hold the
  volumes and the field (pall, mushrooms) composited together, so the ray pass also writes the volumes alone (`fx_pall`
  `heroColor`: their light and transmittance), resolved by the same rules into the right half of a double-width history
  (`PallPass.HERO_RAYS`, resolve `PallHalf`; the composite reads it with no sampler more, `PallHeroHalf`). At a surface (pane,
  water, the dust wave's entry) each matter takes its own share (`frontOpacity`, `frontLight`): the field's transmittance on
  the ray is the ray's over the volumes' (transmittances multiply in any order), split by its noiseless depth in front; the
  volumes' by the length of their boxes in front (`heroBoxesTo`, `hero_list.glsl`). One share on the whole ray, then a volume
  transmittance guessed from the ray over a noiseless field, drew a mushroom behind the entry in front (0.86 for 0.30), a billow
  lobe in front of the dust (0.70 for 0) and a cloud in front of a cut ray behind it (0.00 for 0.30;
  `Review852CompositeSplitTest`). Both surfaces' terms come from one pass a pixel (`surfaceTerms`: `mediumDepthBins`, one box
  loop; each inlined copy of a field pass cost AMD's compiler hundreds of MB, `Review852FrameOrderTest`). Light from below a hero is
  the sunlit ground shaded along the sun's ray from that ground, never the column through the point (a flat black
  underside over a street camera). A high cap shades the sun and its share of the sky dome on points below it
  (`heroCapAbove`; the light samples reach only 1.2-1.4 cap radii: ground dust under a 200 m cap glowed white).
  Veil's GLSL writer drops the semicolon after a statement `x++;`/`x--;` (shader fails only in game): write `x += 1;`.
  Fire plumes (crater fuel, substation oil) are plume rows (`FireSmoke.rows`, `PlumeShape`, kind 2), written after the
  clouds and before the matter rows: the Gaussian plume law in the ray, not clumps. Nine knots at far·(k/8)² (rise, σy, σz,
  λ per metre of path of the source as it was x/u ago, `FireSmoke.knots`), interpolated in √(x/far); the cross-section is
  taken across the local axis slope, n = (y − h)·cos θ with λ·cos θ, so every metre of path carries λ at any slope
  (`FirePlumeRowTest`: section exact, axis τ 81–105 % of `FirePlume.tau`). A knot where nothing burned takes the nearest
  burning knot's plume: the smoke's edges (a put-out source's near edge, the front) are the row's window soft over σy; zero
  knots thinned the smoke ahead of the edge and stepped at each knot. Billows: the matter rows' erosion over a Gaussian
  section (`HERO_KEEP_SECTION`), noise of a size fixed per source drifting by a phase the CPU advances with the wind's travel
  (a size or wind change never jumps the pattern). `HeroTiles` bins a plume by its five path segments (`PlumeShape.SEGMENTS`).
  Rows go largest on screen first (reach over distance, a tenth behind the eye: insertion order dropped the newest fires); knots
  are rebuilt every `KNOTS_EVERY` 0.25 s, at most `KNOT_BUILDS` 8 plumes a frame. A plume is no smoke source of the preparation
  (`FireSmoke.PLUMES` holds it; its row is the plume): it takes no refresh turns; with the volume off it is not drawn.
  `plumeKnot` maps knots to texels as code (AMD scratch, below).
  Cost (`fx_pall_hero`, `PallPass.heroMarch`): a frame whose pall holds only these volumes (`Frame.heroesOnly`, all non-nuclear
  play) takes the volumes' own ray program, the same `hero.glsl` without the nuclear parts: inside the general ray (AMD 256
  VGPRs, 200 dwords spilled) the list walk and texture reads ran at its occupancy, 2.3× slower (100 strikes inside, 2560×1600,
  floor rung). Its one history half is resolved alone and the composite takes the rays as the volumes (`PallHeroHalf` 2). Each
  volume's noise-free envelope depths toward its lights are baked once a frame into `HERO_LIGHT_N`³ nodes (`fx_hero_light`,
  `heroLit`): the ~22 envelope sums a sample took were 67 % of the ray; the billows' own shadow next to the sample stays live.
  Every crossing first takes its parts' closed-form bounds (`heroChord`: each part a quadric of its normalised
  distance; the cap's unit ball padded by its billows, the stem's tube past its rounded ends, the skirt and ground
  dust within 2^¼ of their radii, matter capsules 3σ around their segments; a fire plume the boxes of its eight path
  pieces in its own frame, 3σ around the axis with the slope's widening (`plumeSpan`, Java twin `PlumeShape.span`,
  `PlumeSpanTest`): its section widens along its path as fast as a ray runs along it, so no crossing's closed form holds,
  and its whole box made every plume crossing march ~770 m): a ray beside every part's bounds
  takes nothing and the march takes only their span (the box span drew grain over the empty part). A pixel's samples
  are `PallHeroBudget` (`Quality.heroSamples` × the rung's steps: LOW 2, MEDIUM and HIGH 4, half below LOW), each
  crossing two thirds of what is left; past them a cloud takes two stratified samples lit from the cache, a matter row
  its noise-free Gaussian law integrated along the ray and lit once (`heroCrowd`; one light call in the program: a
  second inlined copy took `fx_pall` past its AMD compiler memory). A cloud's crowd is never a noise-free chord: caps
  drew as smooth hard-edged balloons. A fire plume's cache nodes lie in its own frame (`plumeLightCell`,
  `plumeLightPoint`, Java twin `PlumeShape.lightCell`, `PlumeLightTest`): along its path as its knots, across within 3σ of the
  axis; over its box (every 64 m on 770 m) the nodes lost the shade across a fire's column (sun transmittance off by 0.08-0.15 on
  average at the base, 0.01-0.02 in its frame). The ray never computes light depths itself (`heroLit`: the
  cache, or none when its program or target failed): `heroLightDepths` inlined in the volume ray (live depths for rows large
  on screen) held `fx_pall_hero` at 168 AMD VGPRs against 128 without, and at that occupancy a 100-strike raid cost 2.2× the
  GPU time (scene bench inside 54 → 25 ms): the ray's cost follows its registers, not its arithmetic (taking the two-stream
  math out of every sample changed nothing). These volumes alone keep their own GPU budget in the detail ladder (`Quality.heroBudget`, LOW 3 / MEDIUM 5 /
  HIGH 8 ms; a change of the frames' kind restarts the window, `PallDetailTest.volumesAloneKeepTheirOwnBudget`); the
  budget does not hold in a raid: at 100 strikes, 2560×1600 the floor rung costs 14.5 / 25 / 28 ms of pall outside /
  edge / inside (scene bench, with the fire plumes), the crossings past the pixel's samples ~14 ms of it inside and the 100
  crater fires' plumes 13–17 ms at edge and inside; the billows' own shadow, the light's arithmetic, half the samples and the
  volume slot cap each measured no gain.
  The volume ray sits at the pall program's AMD scratch budget (`tools/amd_shader_check.py`, `fx_pall` 200 of 212 dwords): a
  cloud's texels are read where used (`heroT`), never cached in a `vec4` array, and texel tables are code, not constant arrays
  indexed in a loop (the array cache and the capsule tables spilled 316).

- A charge's burst on water without a fuel ball (`CloudModel.capless`) hands its detonation soot (`heldSoot`, open-air
  amount, est.: the afterburn ends in the ball's glow) to the column by the land cloud's own `handoff` (`waterSoot`); the
  column's water holds the ball's heat (a Grad's 12.7 t warm 0.16 K), so no cap rises. The jets carry the soot by their
  water, the surge ring the landed share in its drops, settling with them (`mistTau` counts it). A fuel ball takes the
  products in and keeps its cap. Pure soot caps, soot dry in the surge's air or a fuel ball's soot in the ring each drew a
  flat dark band at the waterline (a Grad salvo into a bay at 950 m: optical depth 40–200; `WaterSmudgeTest`).

## Time
- Every conventional cloud, ground dust, smoke source and trail ages on the motion age M (`docs/design/time.md` §8.3
  rule 2): `BlastTime`, the grid clock (`SmokeGrid`) and trail births (`TrailPoints.age`) move by a jump nobody in the
  dimension saw, once, when `ClientClock.set` reports it (`fx/CountedJump`); nobody watched, so there is no crossfade. A
  counted jump is at least an hour, past `CloudModel.LIFE_MAX` and every trail's life. The crater fuel burns in place
  within its show, where S is M, so it ages alike on both sides: the server's cells (`warhead/FuelFires.follow`), the
  smoke source, which ends where its law ran out and draws no old plume after the jump (`FireSmoke.jump`), and its roar
  (`BlastSounds.jump`); an oil fire burns on while its substation is out, its plume its present strength (the history
  interpolates across the jump). Sources compare grid seconds only as differences; a new one must not hold a clock of
  its own that skips jumps.

## Look reference
- Conventional strike (Artem, 25.10, real strike footage): flash → fireball → debris → a light, see-through dust haze
  over the site that settles soon; a smallish beige dust mushroom; tall black columns only later, from fires.
