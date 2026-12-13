# Smoke and dust as volumetric matter: proposals and their probes (design study)

Status: design study for Artem's decision on the probes, 13.12.2026; no game code. The Russian page for Artem is
`smoke-options.ru.md`. This document re-examines the past attempts and sets out proposals that each draw smoke and
dust with one method, from the blast to the end and from 2 m to 20 km. Each proposal was attacked twice, by its author
(section 6) and by one independent adversarial review (section 7, with each finding's outcome). The surviving proposals
get a probe plan each, so they can run in parallel (section 9).

Scope: the smoke and dust of conventional strikes (cap, stem, skirt, ground dust, crater and fire smoke) and the raid.
For a 1 Mt mushroom the study only checks that the chosen representation would hold it within budget. The fireball,
flash, fire, solid debris and water are other phenomena and keep their own paths. The nuclear mushroom, pall and dust
wave are mature and keep their paths until a later decision.

## 0. Requirements, as decided by Artem

| # | Requirement (13.12) | What it means for the design |
|---|---|---|
| R1 | Smoke and dust are volumetric matter in the world, not particles or sprites | The picture comes from a ray march through a density field; nothing is drawn as quads |
| R2 | One method from the first second; smoke is visible right after the flash | No young-cloud path that hands over; the same matter model and renderer own the cloud from t = 0 |
| R3 | The same method near and far; no seams between methods that cannot be welded | One field and one march; distance changes only resolution and step, continuously |
| R4 | Matter knows blocks: no passing walls, enters houses through openings, a dug pit under dust fills plausibly | Blocks act on the matter itself, not only as a mask on the picture |
| R5 | Not frame-identical between players, but no real desync: server key points, client fills | Shared inputs decide where the matter is; local block detail may differ slightly |
| R6 | Cost follows the screen: a column 10 km away costs little | Cost ~ pixels covered x steps per pixel |
| R7 | Like modern games at the end of 2026, no sprite piles | Published 2023-2026 practice: world-space sparse volumes, one march, temporal resolve |
| R8 | (18:48) Most players, not all; macOS not required | OpenGL 4.3 with compute shaders where it buys a real gain |

Hard limits from the brief:
- Minecraft 1.21.1 NeoForge; Sodium, Iris shader packs and Voxy far terrain must work.
- The dedicated server has no GPU.
- Multiplayer, late join and Flashback seek give the same smoke (`docs/design/time.md`; its principle 5 rejects state
  that depends on who watches or stands where).
- Scale from 2 m inside dust to 20 km.

Budgets (RTX 4060 laptop, 2560x1600):

| Case | Budget |
|---|---|
| 1 strike | <= 2 ms |
| Raid | <= 10 ms |
| 1 Mt from 20 km | <= 6 ms |
| Idle | <= 0.3 ms |
| Client CPU | <= 1 ms on the render thread; workers <= a quarter of one core |
| VRAM | <= 200 MB |
| iGPU LOW raid | <= 16 ms, target Intel Iris Xe (96 EU) at 1080p; older UHD 6xx is below the target tier |

**Raid scenes, defined** (the review found the raid timing inconsistent):
- **Burst:** 300 strikes within 10 s over a 300 m town, every cloud young at once. The harness's `smoke-raid` drops 150
  over 300 m at once; the burst doubles it.
- **Paced:** 300 strikes over 10 minutes.

Each is measured from outside (300 m) and from inside the haze.

## 1. Audit: what still holds from the past attempts

| Attempt | What it was | Verdict | Evidence |
|---|---|---|---|
| #350 smoke grid (20.10, cc865acc3) | Three eye-centred cascades of 64^3 cells (2/8/32 m), refilled every frame from the cloud model's blobs | **Real limit of eye-centred cells, not of volumes.** Cell size followed the distance to the eye, so a cloud metres wide at 300 m sat in 32 m cells: cubes and soap. It held no state and no blocks, so being a grid gained nothing | `client-blast-cloud.md`: "Fixed 8-32 m cells around the eye smear a cloud metres wide into cubes and soap" |
| Resolve-gated grid (25.10, 987fa4538; deleted in #853) | Same cascades; a clump entered only once its cascade resolved it and it had stopped churning | **Flawed policy.** The gate let almost nothing in; "the grid is empty" measured the gate | #958 plan: "the 25.10 grid carried ~0 and was invisible work" |
| E0 (29.11, 9bd5a1e64) | CPU mirror of the eye-grid path with the `RESOLVE` guard switched off, against the exact Gaussian | **Correct for eye-centred cascades, wrong as a verdict on volumes.** With the guard off, a sigma ~4 m cap was forced into 32 m cells at 500 m (width x3.4-3.6, tau x0.03); that is exactly what a cell average does. It says nothing about cells sized to the matter | `SmokeGridE0Test` javadoc |
| Voxel cubes, alternative C (30.11, a31c12966) | Puffs deposited into world-aligned cubes of 0.25-8 m, drawn as shaded opaque cube faces | **Rejected look, not representation.** The cubes with block face shading were a stylised look. The data idea (world-aligned sparse cells sized by the matter) is kept here | Commit body |
| Main 3.15.2 (#866, #873, #952, #955) | Per-cloud analytic densities (`HeroShape`), screen-grid froxels with clustered lists, a per-pixel carve | **Works for a few clouds; fails raids, walls and R2.** 100 strikes cost 14.5/25/28 ms outside/edge/inside; cost grows with overlapping list entries; walls are only an outdoor mask (#955) | `client-smoke-volume.md` Cost |
| Probe #959 rounds 1-2 | Lagrangian puffs, eye clipmap 1/2/4 m, camera froxels, closed-form haze, box-model rooms, handover | **Near holds. Far and handover were seam artefacts, with four real lessons** | below |

What #959 established and still holds:
- The near grid works with small cells: share in grid 0.93-1.0 from 2-30 m; closed rooms hold tau < 0.02.
- Seeding from the cloud model's clumps conserves matter: tau FWHM 1.07x exact at 20 s. The cloud model is the right
  source.
- Per-strike independence (state = f(seed, t)) gives bit-identical seek and join in Java.
- The light law and the air carry over (`heroShade`, `pallAir`, `pallShown`): colour within 6 % of main at 1 km.

What was an artefact: every failing far gate came from matching the hero's plateau cap and tube stem at a handover seam
(Grad v x2.2, 1 km +12-14 %, step 13 % at 4 s). R2 removes that reference. The first "nearShare 0.000" came from three
causes:
- seeding at 60 s;
- a reduction that never fired on llvmpipe;
- harness means taken over -1 rows.

Real lessons that shape the proposals:
1. **Froxels cannot carry billows of small far matter.** The erosion at the densest point narrowed opacity to 0.83. A
   camera-space far layer draws the same puff differently from the near one, so it is a second look by construction.
2. **Gaussian puffs alone draw featureless ellipses** and, once old and few, rows of identical lens discs (#958
   14:45Z). Structure must come from detail that rides with the matter, at the matter's own scale, at every distance.
3. **Puffs never meet blocks** in the #959 ledger:
   - walls were a mask;
   - rooms a separate closed form;
   - the floor one plane per strike.
4. **The young phase is heavy:** 150-200 puffs per strike. The Java ledger reached 82 ms p95 per 4 Hz worker step in
   the raid on llvmpipe, with the CPU shared with the software GPU.

**Conclusion of the audit.** The render side has a settled industry answer, and the past failures came from departing
from it:
- cells sized by the distance to the eye;
- froxels for small far matter;
- a handover.

The open question is the matter model: how matter moves and how it meets blocks. So the proposals share one renderer
contract (section 2) and differ in the matter model.

## 2. The shared renderer contract (R)

Published architecture:
- world-space sparse bricks with occupancy (Smolder, IOI 2026; NVIDIA Flow; NanoVDB);
- one ray march over all matter, with a step that grows with distance (Nubis Cubed, Guerrilla 2023);
- packed multi-octave world noise (Schneider 2015);
- temporal resolve (Karis 2014).

The independent review's findings 1-8 reshaped this section.

**Cells and index (eye-independent).**
- Cells are world-aligned. Level L has cells of c_L = 0.5 m x 2^L, L = 0..9 (0.5-256 m). Two brick shapes: cubic, and
  flat 4:1 (horizontal:vertical) for ground-bound matter, so a 40 m wide, 1.2 m tall dust ring is not millions of
  cubic cells. The march samples both with scaled coordinates.
- Bricks are 8^3 cells, stored as 10^3 texels with a one-cell apron in a 3D atlas, so hardware trilinear works inside
  a brick. Apron cost: x1.95.
- The index is a sparse tree per level with nothing tied to the eye (NanoVDB layout):
  - a hash root;
  - two pointer levels allocated only where matter is;
  - 8^3 leaves.
- The tree is rebuilt on the GPU for changed bricks; dynamic NanoVDB rebuilds 100 M+ voxels in milliseconds.
- Each ray keeps an accessor cache of its last leaf, so a sample costs one index read in the common case.
- The eye sets only residency and streaming priority, never where matter may exist or at what cell size. Secondary
  camera feeds and the projectile camera read the same tree.
- **One level per point.** Space is partitioned like octree leaves: every point has one finest level, and all matter
  there is written at that level. Level interfaces carry ghost cells. Each brick has a parent average (restriction)
  for far reads: +1/7 memory.
- Which level a region takes is set by shared inputs only, never by the camera:
  - the matter's own scale (a Grad cap of sigma 3.8 m at 12 s takes 1 m cells, seen from 10 m or 2 km);
  - enclosure by blocks (P1);
  - a global young-load rule: while more than K strikes are young in the world, young clouds take one level
    coarser. K is decided from the strike list, which every client shares.

**Channels.** Atlas A is RGBA16F (8 B): soot extinction, dust extinction, sub-cell variance (second moment, set by
restriction), open fraction. Blocks fold into the field:
- solid fine cells hold zero;
- a coarse cell stores its open (air) fraction, and its density is per open volume.

So restriction never thins dust over a town, and the march needs no separate mask fetch. The per-block solid bitmask
lives per allocated brick (64 B per 8^3 blocks) and is built amortised from loaded sections (as `OpenAir` and `GasCells`
already read them), nearest first.

**March (one fragment pass).**
- Half resolution (1280 x 800 = 1.02 M rays), blue-noise jittered start. Under the budget governor, a 2x2 temporal
  interleave (0.26 M rays); never coarser per axis than the pall's rule allows.
- Hierarchical empty-space skipping over the tree's occupancy.
- **Step and level (cone tracing):**
  - step = max(0.75 c_read, 0.04 d, footprint w(d));
  - level read = the one whose cell is nearest max(w, step/1.33)/2;
  - from 50 m on, the step grows to 0.09 d;
  - a hard cap of 96 samples a ray, the rest read from the coarsest occupied levels.
- **Stochastic choices resolved by the temporal history:**
  - the read level is dithered by blue noise between the two neighbours by the fractional level (one read, not two);
  - one of the two noise phases is picked per sample.
- **Transmittance-aware LOD:**
  - a coarse read takes exp(-tau) corrected by the cell's stored variance, the `pallThin` law already used for far
    pall puffs (`PallLodTest`: mean density alone drew a wall);
  - the erosion's keep is a table over density (Schneider's remap is nonlinear), not one constant;
  - the "one method" gate is on pixel transmittance, not on tau (section 9).
- **Detail:**
  - one RGBA8 noise volume of 128^3 packs four octaves (Nubis's Perlin-Worley packing), one fetch per sample;
  - octaves are anchored to the matter's own level: periods 64 c_L, 16 c_L, 4 c_L and c_L, so a 300 m old cloud
    carries structure at 300 m;
  - octaves finer than the footprint fade to their mean keep;
  - noise position = x - D(h, t) - m(x), crossfading two phases of period T. D is the wind law's drift at height h:
    closed form, the same on every client. m is the young cloud's own motion (rise and Hill-vortex roll), evaluated in
    closed form from the strike's cloud model inside the strike's young bounds; where young strikes overlap, the
    dominant one by density gives m. Nothing is stored or advected (the review's finding 5: a stored reference map
    winds into spirals within a vortex turn).
  - T = 3 s while young, 30 s when old (below half a vortex turn).
- **Light:**
  - a sun-aligned cumulative sweep: optical depth toward the sun accumulated slab by slab on a coarse sun-oriented
    grid (deep opacity maps, Yuksel and Keyser 2008), one read per cell;
  - sky and ground light are baked in the same pass;
  - the march reads one value; the billows' own shadow is one short sunward tap of the eroded field (Schneider's powder
    term);
  - the laws: the probe's verbatim `heroShade` (`pallDiffuse` two-stream slab plus single scattering), `pallAir`,
    `pallShown`; fireballs from `FarBlasts.fireballs`;
  - young matter is swept every frame, old at 4 Hz.
- **Resolve:** reprojection with depth rejection and 3x3 clamp (the pall's code), depth-aware upsample, composite after
  the heat pass as the pall does. Iris: the pass runs where the pall runs today; our SSBO and image bindings are saved
  and restored around it. Voxy LODs come through `SceneDepth`.

**Cost model (estimate; to be counted on the probe, timed on the laptop).**
- A sample is about five reads:
  - index (accessor cache);
  - atlas A (one dithered level);
  - noise (one packed fetch);
  - light;
  - the powder tap.
- The 4060 laptop filters ~10^11 texels/s; assume 24 G reads/s effective, i.e. **4.8 M samples per ms**.

| Scene | Rays | Samples/ray | Samples | March | Light, resolve | Render |
|---|---|---|---|---|---|---|
| 1 strike from 90 m, 15 % of screen | 0.15 M | 48 | 7.2 M | 1.5 ms | 0.4 ms | ~1.9 ms (interleave: ~0.8) |
| Inside one strike's dust, interleave | 0.26 M | 32 (ends at T 0.01) | 8.3 M | 1.7 ms | 0.4 ms | ~2.1 ms (at the limit) |
| Raid outside, 60 % of screen, interleave | 0.15 M | 64 | 9.6 M | 2.0 ms | 0.9 ms | ~2.9 ms |
| Raid inside a 2 km haze, interleave | 0.26 M | 96 (cap) | 25 M | 5.2 ms | 0.9 ms | ~6.1 ms |
| 1 Mt from 20 km, 30 % of screen | 0.3 M | 64 | 19 M | 4.0 ms | 0.8 ms | ~4.8 ms |
| Idle | 0 | | | skipped | | < 0.05 ms |
| iGPU LOW raid inside, 1080p, cap 48 (Iris Xe ~1/8) | 0.13 M | 48 | 6.2 M | ~10 ms | ~2 ms | ~12 ms |

These rows leave each proposal's own cost about 4 ms in the raid inside. Every row is an estimate with a 2x
uncertainty. The probes count samples per ray, reads, and bytes per frame on every scene; GPU time comes from one
laptop session. Binocular zoom (up to 10x) narrows the footprint and raises the read level's detail, not the number of
rays. Each live camera feed is its own march at its own resolution.

**Shared VRAM.**

| Item | Size |
|---|---|
| Trees | ~5 MB |
| Targets: march, history x2, depth | ~30 MB |
| Noise | 2 MB |
| Light grid | ~8 MB |
| Per-brick solid masks over a render distance of 30 | ~10 MB at 1 m bricks only where matter is |
| Cells (8 B x 1.95 apron x 8/7 pyramid) | 17.8 B per stored cell |

**Hardware.**
- The march runs on GL 3.3. Trees, restriction, the light sweep and the matter models need compute, SSBOs and image
  load/store: **OpenGL 4.3**.
- Excluded: macOS (GL 4.1; an estimated 2-5 % of Minecraft Java players; Steam's survey has macOS near 2 %), Windows
  Intel before Haswell (HD 4000: GL 4.0) and GPUs of that age.
- Iris shader packs already use GL 4.3 compute, so the target matches the shader-pack audience.
- A GL < 4.3 player gets no strike smoke volume; the existing volume-off fallback (`MatterRows.ribbons`) stays only
  while it costs nothing to keep.
- First probe step: confirm llvmpipe exposes GL 4.3+ compute (Mesa's llvmpipe advertises 4.5 core; #959 ran it with a
  3.2 context).

## 3. Proposal P1: matter grid (Eulerian transport, finite volume)

**Idea.** The grid is the matter. Soot, fine and coarse dust live in the cells. A conservative finite-volume step on
the game clock moves them by a prescribed flow, settles them by bin and mixes them by eddy diffusion. Blocks are the
grid's faces, so one transport law keeps matter out of walls, lets it in through doors and settles it into pits. This
is how Counter-Strike 2 (voxel smoke flood-filled against geometry) and NVIDIA Flow (sparse GPU grids) make smoke meet
geometry. Redesigned after review findings 9-19.

**Representation.**
- The shared tree with stepped state: RGBA16F per cell (soot, fine, coarse, open fraction), double-buffered for the
  step.
- fp16 with deterministic stochastic rounding (rounding direction from a hash of cell and step, the same on every
  client), so slow settling (1.9e-4 of a cell per step) is not lost below fp16's precision (Paxton et al. 2022,
  low-precision climate models).
- Face open-area fractions (RGBA8) on near-ground bricks: the FAVOR obstacle representation (Hirt and Sicilian 1985).
- Sim bricks are 16^3 (apron x1.42) with the stencil in shared memory.

**Laws.**
- **Advection:** flux form, MUSCL with a van Leer limiter, dimensionally split. Mass is conserved to rounding; no-flux
  faces, open faces and level interfaces exchange face fluxes, refluxed conservatively (Berger and Colella 1989).
- **Time step:** fixed, 20 Hz on motion age M (time.md 8.3). Sub-steps keep CFL <= 1: a young cap at 30 m/s in 1 m
  cells takes 2 sub-steps; matter near solids is never moved more than one cell per sub-step. The render interpolates
  the last two states with a motion-compensated lookup along the stored flow. Every client uses the same step whatever
  its frame rate, so a Flashback export matches live play (finding 12).
- **Flow:** the world wind law at height (`util/Wind`), plus the young cloud's divergence-free kinematic flow from
  `CloudModel`. The thermal is a Hill's spherical vortex at the model's rise speed w(t) and radius R(t), and the blast's
  ground outflow carries wave dust at `GroundDust`'s front speed.
- **Entrainment:** turbulent mixing inside the thermal, K_t = beta R w, with beta calibrated so the cloud's second
  moment follows the model's R(t). Diffusive growth with K proportional to R w gives dR/dt proportional to w, the MTT
  law. Ambient air and neighbouring old smoke are drawn in, not pushed out (finding 14 removed the dilation).
- **Sources:** the cloud model's matter at its rates and places from t = 0 (cap layers, stem, skirt, wave dust); fire
  plumes at the flame tip at `FirePlume`'s rate. Every number comes from the existing laws.
- **Settling:** Stokes speed per bin (soot 0, fine 0.003, coarse 0.30 m/s); deposition flux at solid upward faces.
- **Wind at blocks:** first the normal wind component is removed at solid faces (a local slip condition). If the wall
  gate shows piling, a mass-consistent projection follows (Sherman 1978; QUIC-URB): a fixed number of multigrid cycles
  from zero, so the result is deterministic per inputs.
- **Openings:** each open face between enclosed and outdoor air carries an exchange flux 0.025 U (C_out - C_in) per m^2
  (Warren and Parkins 1985). This is a face term of the same transport, so every room fills at the box-model rate,
  whatever its depth (finding 18).

**Walls, rooms, pits.**
- Enclosed air (air below a gas-holding roof, connected to the outside only through openings) is refined to 1 m cells
  on every quality tier. Refinement follows blocks, a shared input, never the camera.
- Open outdoor air near the ground uses flat 4 x 1 x 4 m cells with FAVOR face fractions, so streets and walls shape
  the flow without block-sized cells everywhere.
- A closed door or glass face is a zero face; tau inside a sealed room stays 0.
- A dug pit is open cells: coarse dust settles in and fine dust mixes in, up to at most the outdoor level, never before
  the dig.
- There is no simulation radius and no zone law beyond it (finding 15 removed both).
- Beyond loaded chunks there are no blocks to know: matter sees the server's ground tile and no rooms. This is the same
  for every client, since rooms there are unloaded for everyone looking from afar; a client that loads the chunks
  refines them (below).

**Sync between players.**
- The server sends key points: `S2C.Blast` (seed, birth, place, weapon, measured surface), the world wind law, game
  time, and one addition: a coarse ground tile per strike (heights over its dust reach at 4-8 m, from the server's
  existing `overSurface` survey), so the cloud model's ground paths match between clients.
- Each client runs the transport. Every discrete decision is a function of shared inputs:
  - brick levels by strike scale, age and the young-load rule;
  - enclosure by blocks;
  - fixed step;
  - deterministic rounding and solver iterations.
- What differs between GPUs: rounding inside the limiter and FMA contraction. The scheme does not amplify these, and
  stochastic rounding keeps their accumulation unbiased.
- What differs between players: local blocks (a door open on one client) and chunks loaded by one player only.
- **Late join, Flashback seek, newly loaded chunks:** the same transport fast-forwards each live strike from its birth
  on the GPU (finding 15's option). The young first minute runs one level coarser at its CFL step, then 1 s steps.
  Cost:
  - a 10 minute strike: ~600 old steps x ~10^4 cells plus ~10^8 young cell-steps;
  - a paced raid at its end: ~3-5 G cell-steps (~150-250 GB of traffic), ~1-2 s of background GPU, spread over frames.

  The fast-forward uses the blocks now, not the history of broken walls. Until it is done the strike draws nothing new (the #959
  "behind" rule). This is the same law at a coarser step, not a second model; the gate measures its difference from
  live.

**The first seconds.**
- At t = 0 the cloud model emits into 0.5 m cells (1 m under the young-load rule).
- The Hill vortex lifts and rolls the cap, the outflow throws the wave dust, and the fireball (its own path) melts the
  cap's drawn smoke by `glowShare`, as today.
- If the kinematic flow draws too smooth a cap, an option: a baked EmberGen density sequence (the same CC0 simulation
  as the fireball frames) as a source for the first 2-3 s. The grid stays the only representation.

**Cost (estimates).** Step traffic ~50 B per cell per sub-step (MUSCL in shared memory, three split passes on 8 B
state, apron and refluxing included); effective bandwidth 180 GB/s.

| Item | 1 strike | Burst raid | Paced raid | 1 Mt |
|---|---|---|---|---|
| Cells (stored) | ~0.15 M | ~1.5 M: caps 1.1 M at 2 m (load rule), ground 0.07 M flat, rooms 0.2 M, rest | ~1.2 M | ~4-8 M (cap ~7 M at 64 m, 0.9 M at 128 m; review finding 19) |
| Steps a second | young 20 Hz x 2 sub | 20 Hz x 1-2 | young 20 Hz, old 4-20 Hz by local speed | 1-4 Hz |
| Traffic a second | ~0.3 GB | ~2.5 GB | ~1.5 GB | ~1-2 GB |
| GPU, per frame at 60 fps | ~0.05 ms | ~0.25 ms | ~0.15 ms | ~0.15 ms |
| Light sweep | 0.1 ms | 0.5 ms | 0.4 ms | 0.5 ms |
| Render (section 2) | 1.9 ms | 2.9 / 6.1 ms out/in | 2.9 / 6.1 ms | 4.8 ms |
| GPU total | ~2.0 ms | ~3.7 / 6.9 ms | ~3.5 / 6.7 ms | ~5.5 ms |
| VRAM: cells x (16 B state x 1.42 + 4 B faces near ground + 17.8 B render copy) + 55 MB | ~60 MB | ~120 MB | ~110 MB | 1.0 M cells at 128 m: ~100 MB; 7 M at 64 m does not fit |

The 1 Mt case fits only at 128 m cells with the cap's structure from noise; migrating the nuke stays a later decision.
iGPU LOW: render ~12 ms plus ~0.5 ms of steps; enclosed air stays at 1 m on every tier (finding 15c).

**Minimum hardware.** GL 4.3: compute, SSBO, image load/store on RGBA16F and RGBA8 3D images, shared memory. No float
atomics.

**Standard terms.** Eulerian advection-diffusion; finite volume, MUSCL, van Leer limiter, dimensional splitting;
adaptive mesh refinement, Berger-Colella refluxing; FAVOR fractional areas; sparse block grids (NVIDIA Flow, NanoVDB);
mass-consistent diagnostic wind (MATHEW, QUIC-URB); stochastic rounding; Hill's spherical vortex; MTT thermal; eddy
diffusivity; single-sided ventilation (Warren and Parkins).

## 4. Proposal P2: puffs drawn through world bricks (Lagrangian ledger, render cache)

**Idea.** Keep the #959 ledger as the matter: Gaussian puffs moved by closed-form laws (HYSPLIT puff mode), a pure
function of (seed, t), born at t = 0 from the cloud model's clumps (#959 round 3). Drop the eye clipmap, the camera
froxels, the haze layer and the hero-matching cap kernel. Each puff is splatted into the shared tree at a level set by
its own size, and the one march draws everything. Blocks act on the drawn density through porosity, and on rooms and
pits through the box model. They do not act on the puffs' paths.

**Representation and laws.**
- **Ledger.** As #959 section 4 (wind law, the guided young phase, thinning by `CloudModel.shown`, Gifford spread,
  Stokes settling, deposition, moment-conserving split and merge), with three changes from the review:
  - **Structure (finding 20):**
    - puffs split down to a strike-scale floor, sigma_h <= max(4 m, strike scale / 8), up to 256 puffs a strike;
    - each child takes its own height's wind (shear separates them) and a deterministic meander velocity: hash of
      (puff id, interval), sigma_u ~0.3-0.5 m/s, est.;
    - this is the puff-particle model (de Haan and Rotach 1998). Old clouds become uneven masses at their own scale,
      not one ellipse; the detail noise adds the finer scales.
  - **Decisions stay in Java (finding 22):** split, merge, deposition thresholds and the guided samples stay
    bit-identical on every client. The GPU only evaluates closed forms.
  - **CPU budget:** the ledger steps at 4 Hz on a worker, at most a quarter of one core. Its 82 ms p95 on llvmpipe is
    first profiled on a real CPU; the young guided phase is the expected cost, cut by sampling clumps every 0.25 s
    after 2 s.
- **Splat:**
  - a compute binning pass lists the puffs per brick, and each cell gathers the exact cell average of its puffs
    (product of erf differences; no atomics);
  - level: cell = sigma/2 (flat bricks for ground-bound puffs: horizontal by sigma_h/2, vertical by sigma_v/2), with
    the young-load rule;
  - the cache is rebuilt at a fixed rate (young 20 Hz, old 4 Hz) and read between rebuilds with a motion-compensated
    lookup along each region's drift (finding 23).

**Walls, rooms, pits.**
- **Walls (finding 21):** a ground-bound puff's splat is porosity-normalised. Its footprint's open fraction phi comes
  from the bricks' solid masks, and its density is divided by phi, so a town's streets hold the dust that the solid
  blocks displace instead of losing 30-50 % of it. Solid cells hold zero. A cap high above the ground is unaffected.
- **Rooms and pits as compartments:**
  - enclosed air and open-top depressions (a dug pit, a crater) are compartments of the closed-form box model (#959
    section 6);
  - a room's or pit's concentration is the outdoor concentration at its openings convolved with exp(-t Q/V);
  - a pit's opening is its top;
  - a dug pit therefore starts empty and fills over its box-model time, never above the outdoor level.
- **Valleys and slopes:** ground-bound puffs follow the server's ground tile smoothed over sigma_h (a terrain-following
  coordinate). A cliff takes its base column by the compartment law, not by the smoothed floor (finding 24's cliff scene
  gates it).
- Behind a house there is no lee and no piling against its face; accepted, since dust clouds tens of metres wide do not
  show one.

**Sync.**
- Outdoor matter is exact: bit-identical Java on every client, with the server ground tile making the guided phase
  identical too.
- Rooms and pits are closed forms of the client's blocks now and the shared outdoor history, so there is no history to
  diverge.
- Late join and seek re-integrate each seed (#959). The re-integration of a paced raid is ~46 M puff-steps, ~0.5-1 s
  on a worker; meanwhile a strike that is behind draws nothing new.

**The first seconds.** The cloud model's clumps from 0 s (0.1 s samples while fast), each a puff, at cells of sigma/2
from 0.5 m.

**Cost (estimates).**

| Item | 1 strike | Burst raid | Paced raid | 1 Mt |
|---|---|---|---|---|
| Puffs | ~200 | ~60 k | ~40 k | ~5 k |
| Cells (stored) | ~0.1 M | ~1.5-2 M (load rule) | ~1.5 M | ~1 M at 128 m |
| Splat GPU per frame (gather ~10-30 overlaps x ~30 flops, at its rate) | 0.03 ms | ~0.4 ms | ~0.3 ms | ~0.1 ms |
| Light sweep | 0.1 ms | 0.5 ms | 0.4 ms | 0.5 ms |
| Render | 1.9 ms | 2.9 / 6.1 ms | 2.9 / 6.1 ms | 4.8 ms |
| GPU total | ~2.0 ms | ~3.8 / 7.0 ms | ~3.6 / 6.8 ms | ~5.4 ms |
| VRAM: cells x 17.8 B + puffs x 64 B + 55 MB | ~57 MB | ~95 MB | ~85 MB | ~75 MB |
| CPU | render thread < 0.3 ms | < 1 ms; worker to be profiled | same | < 0.3 ms |

**Minimum hardware.** GL 4.3 for binning and gather.

**Standard terms.** Lagrangian Gaussian puff model (HYSPLIT puff mode, Draxler and Hess 1998); puff-particle model (de
Haan and Rotach 1998); moment-conserving split and merge; porosity-normalised splatting; compartment (box, zone) model
(CFAST; Warren and Parkins); terrain-following coordinate; gather splatting; render cache with motion-compensated lookup.

## 5. Dropped: P3, carrier particles

P3 used many invisible particles of mass (a Lagrangian particle dispersion model: FLEXPART, QUIC-PLUME) deposited into
the grid. It handles blocks best (particles reflect off walls, pass doors, fall into pits), and it fails on arithmetic
(review finding 25):
- Density from particles has shot noise 1/sqrt(N) per kernel, and staying under ~3 % needs N ~ 1000.
- A cruise missile's wave layer (radius ~85 m, 2-5 m tall, 45-110 k m^3) holding 30 % of 50 k particles has 0.14-0.33
  particles per m^3.
- A 1 m kernel then holds 1-3 particles, i.e. 60-100 % noise.
- Smoothing that away needs kernels of 3-4 m, the soap of #350.
- The burst raid needs 15 M particles (240 MB).
- Resampling old strikes steps the noise level visibly.

Particles feeding a grid, as film pyro does, is P1 with a source term, so P3 is not kept as its own proposal.

Also considered and dropped:
- **Camera froxels as the far layer:** they lose billows of small far matter, and they are a second look (#959 cause 2).
  Smolder dropped them for effects.
- **Per-pixel analytic primitives without a grid** (main's hero path, or Gaussian ray tracing over tiled lists): cost
  grows with overlaps (main's raid 14.5-28 ms at 100 strikes), and matter meets blocks only as a mask.
- **One local volume per strike** (the stopped localvol variant): Artem asked for one universal approach. Here every
  source writes into one tree and one march draws it.

## 6. Red-team by the author (before the review)

| Proposal | Attack | Outcome |
|---|---|---|
| P1 | Numerical diffusion turns the young cap into soap | Main look risk; kill gate (cap edge width and proportions at 2/5/10/20 s) |
| P1 | Wind blows matter into walls and it piles | Slip at faces first, projection if the wall gate shows piling |
| P1 | Late join cannot replay hours of grid | Fast-forward on the GPU; seek vs live is a kill gate |
| P1 | Level change as matter coarsens shows a step | Restriction conserves mass; gate on pixel transmittance |
| P2 | Old puffs draw featureless ellipses | Main look risk; meander and shear structure plus level-anchored noise; kill gate |
| P2 | Walls do not move matter; town dust lost behind blocks | Porosity-normalised splat; lee accepted |
| P2 | Rooms and pits are another law than open air | They are compartment laws fed by the same outdoor matter; Artem judges by frames |
| Both | Distance seams | None by construction: one tree, one march, levels by matter |

## 7. Independent adversarial review and outcomes

One review by a fresh agent at high effort, given only this document and the constraints (34 findings, 23 serious). It
checked facts against the repository's rules and the probe branch.

| Finding | Severity | Outcome |
|---|---|---|
| 1 Eye-centred index brought back eye-distance cells (Grad cap at 2 km in 8 m cells: width x1.45, tau x0.48), and P1 physics depended on the camera | serious | **Fixed:** sparse eye-independent tree, levels by shared inputs only (section 2) |
| 2 A sample is 12-15 reads, not 4 | serious | **Fixed:** stochastic level and phase, packed octaves, light with sky and ground baked, mask folded into the field: ~5 reads; table re-derived at 4.8 M samples/ms |
| 3 Samples per ray unbounded in thin haze; "raid inside" missing | serious | **Fixed:** step >= 0.04-0.09 d, cone-tracing level rule, 96-sample cap, raid-inside row (6.1 ms) |
| 4 Level blend keeps tau, not transmittance; nonlinear erosion; restriction thins dust in towns; tau gate blind | serious | **Fixed:** variance channel with `pallThin` correction, keep table by density, open-fraction normalisation, gate on transmittance |
| 5 Material displacement m ill-defined (8-bit drift, vortex spirals, overlaps) | serious | **Fixed:** m is closed form from the young strike's model, never stored; dominant source in overlaps; two phases, period 3 s young |
| 6 Light volume cost ~10x low | serious | **Fixed:** sun-aligned cumulative sweep, one read per cell; old at 4 Hz |
| 7 One noise tile has no structure at large scales | serious | **Fixed:** octaves anchored to the matter's level, periods stated |
| 8 Solid bitmask and pyramid missing from VRAM | serious | **Fixed:** per allocated brick masks (~10 MB), pyramid +1/7, counted |
| 9 Raid timing inconsistent; burst raid breaks P1/P3 budgets | serious | **Fixed:** burst and paced raids defined (section 0); young-load rule (shared input); all raid rows recomputed |
| 10 Step traffic under-counted, peak bandwidth assumed | serious | **Fixed:** 16^3 sim bricks, shared-memory stencil, 50 B/cell/sub-step at 180 GB/s, fixed 20 Hz |
| 11 RGB16F is not an image load/store format | serious | **Fixed:** RGBA16F everywhere |
| 12 Per-frame semi-Lagrangian steps make diffusion fps-dependent | serious | **Fixed:** fixed 20 Hz step on motion age, CFL sub-steps, interpolated render |
| 13 BFECC/MacCormack do not conserve mass; nothing to reflux | serious | **Fixed:** flux-form MUSCL finite volume with refluxing |
| 14 Dilation pushes neighbours out | serious | **Fixed:** entrainment as turbulent mixing K_t = beta R w in a divergence-free flow |
| 15 P1 hidden second methods (zone law beyond R_s, closed-form init); LOW tier 2 m cells leak walls | serious | **Fixed:** no R_s (refinement by enclosure, a shared input); GPU fast-forward of the same law on join/seek; enclosed air at 1 m on every tier |
| 16 "Linear, so differences do not grow" is incorrect | serious | **Fixed:** regrid and solver decisions from shared inputs, fixed step, stochastic rounding; claim restated as "not amplified; local differences from blocks and loaded chunks" |
| 17 4 Hz steps leak through walls | minor | **Fixed:** CFL <= 1 cell near solids, lookup along stored flow |
| 18 One K cannot match the box model in every room | minor | **Fixed:** opening exchange face flux (Warren and Parkins) |
| 19 1 Mt cap cell count off | minor | **Fixed:** ~7 M at 64 m, ~0.9 M at 128 m; 1 Mt fits only at 128 m |
| 20 P2 split rule never fires; splits add no structure | serious | **Fixed:** strike-scale floor; shear and deterministic meander (puff-particle model) |
| 21 P2 loses 30-50 % of town dust behind blocks | serious | **Fixed:** porosity-normalised splat |
| 22 P2 on the GPU loses exact sync; CPU budget undefined | minor | **Fixed:** decisions stay in Java; budgets defined (section 0) |
| 23 P2 cache rebuild effectively continuous | minor | **Fixed:** fixed rebuild rates plus motion-compensated lookup |
| 24 Sigma coordinate at a cliff | minor | **Fixed:** cliff base by compartment law; cliff scene added |
| 25 P3 shot noise decides it on paper | serious | **Accepted:** P3 dropped (section 5) |
| 26 P3 resampling steps | serious | Moot (P3 dropped) |
| 27 P3 late join breaks walls | serious | Moot |
| 28 P3 tunnelling, memory | minor | Moot |
| 29 Probes not really parallel; R contract unfrozen; P1 look judged without R | serious | **Fixed:** R frozen in this document; P1's kill gates on density-field metrics that need no R (section 9) |
| 30 Cost kill gates need the laptop GPU | serious | **Fixed:** probes gate on hardware-independent counters; one laptop session for both at the end, listed as needing Artem's word |
| 31 "2x live floor" unpassable at floor 0 | minor | **Fixed:** absolute thresholds |
| 32 Camera feeds, projectile camera, zoom, Iris bindings, llvmpipe compute, iGPU target | minor | **Fixed:** section 2 (feeds read the same tree; zoom by footprint; bindings saved; llvmpipe check first; Iris Xe named) |
| 33 Comparison overstated P1 | minor | **Fixed:** section 8 |
| 34 Recommendation did not follow from the evidence | serious | **Fixed:** section 10 rewritten: P2 first and baseline, P1 in parallel with its weak points as kill gates |

## 8. Comparison of the surviving proposals

| | P1 matter grid | P2 puffs through bricks |
|---|---|---|
| R4 walls, rooms, pits | One transport law; rooms and pits fill by the same flux; at block resolution in enclosed air, FAVOR in streets; only in loaded chunks | Porosity splat for walls; rooms and pits by the compartment law fed by the outdoor puffs; valleys by terrain-following floors; no lee |
| R5 sync | Shared-input decisions; local differences from blocks, loaded chunks and GPU rounding; join/seek by GPU fast-forward | Exact outdoors; rooms closed form |
| R6 cost | Steps scale with matter volume (small: ~0.25 ms in the burst raid); render with pixels | Splat scales with puffs (~0.4 ms); render with pixels |
| Look risk | Soap from numerical diffusion; Hill-vortex cap too regular | Old puffs too smooth despite meander |
| Reuse of #959 | Light and air code, cloud-model sources | Most of it: ledger, seeding, box model, light and air |
| New engineering | Largest: FV sim, AMR, refluxing, fast-forward | Medium: tree, splat, renderer |
| Raid GPU (est.) | 3.7 / 6.9 ms (burst out/in) | 3.8 / 7.0 ms |
| VRAM raid (est.) | ~120 MB | ~95 MB |

## 9. Probe plans (parallel)

**Order.**
- The renderer contract R (section 2) is frozen by this document and its review.
- Two probes start at once, each behind its own client switch (default off), on its own branch from main, never
  merged:
  - **P2+R** builds R, because P2 can feed it from the existing ledger at once;
  - **P1** builds its transport and judges itself on density-field metrics until R lands, then switches to R for
    frames.
- The harness (#958) runs the same scenes on both heads.

**Common gates** (llvmpipe for function and look; counters for cost):
- **Close:** no squares, no grey noise from 2 to 30 m; flicker under 0.5 % in the far band; clean 0.25 s after a 180
  degree turn.
- **One method:** pixel transmittance has no step above 2 % of a pixel's transmittance:
  - in a distance sweep (camera moving 10 m to 5 km from a cloud);
  - across every level change at any age;
  - in a binocular zoom sweep.
- **Footage proportions** (`tools/smoke_probe/reference/footage.json`): stem ratio, skirt radius 3.8 W^(1/3) +-25 %,
  lifetimes 56-119 W^(1/3) s. Frames from 25 m, 90 m, 500 m and 1 km at 2/5/10/20/60/120 s beside 3.15.2 (shown).
- **Walls:**
  - closed door and glass: indoor tau < 0.02;
  - open door: half the outdoor level within +-25 % of the box-model time;
  - pit dug at 20 s under ground dust: nothing before, filling after, never above outdoor;
  - town: street dust within 10 % of the same dust over open ground;
  - cliff base.
- **Sync (absolute):**
  - seek, late join and Flashback export against live: column tau RMS <= 5 % over the cloud and mean pixel difference
    <= 4/255;
  - for P1 also two GPU vendors when the laptop session runs.
- **Counters on the stats line:**
  - cells stored and stepped;
  - puffs;
  - samples per ray (mean, p99), reads per sample;
  - bytes written per frame;
  - CPU ms (render thread, worker);
  - VRAM MB.
  GPU ms come from `GL_TIMESTAMP`; on the laptop only.

| Probe | Build minimally | Kill gates (decided first) | Scenes |
|---|---|---|---|
| **P2+R** | Tree, atlas, binning and gather splat from the #959 ledger born at t = 0 (round 3), meander and shear, porosity splat, compartments for rooms and pits, the R march with light sweep and resolve. Delete: clipmap, froxels, haze, cap kernel, stem fade | **1.** Old-smoke structure at 60/120 s from 90 m and 1 km: high-pass energy of the frame at least main's, silhouette not elliptical (aspect and boundary roughness against footage). **2.** Worker CPU in the burst raid on a real CPU (the cloud container) at most a quarter of one core. **3.** Samples per ray and reads per sample within the section 2 table (+50 %) | Grad 500 m 2-20 s; missile 90 m 1-9 s and 1 km to 120 s; B-2 crater 30 m; house open/closed; pit; town street; cliff; burst and paced raids out/in |
| **P1** | Sparse 16^3 sim bricks for one strike and one house: sources from the cloud model, Hill vortex and outflow, MUSCL FV at 20 Hz with CFL sub-steps, settling, K_t mixing, slip at faces, opening flux, stochastic rounding, GPU fast-forward. Density-field metrics from an orthographic tau integral (a compute pass, no R). Then R | **1.** Young cap edge width and proportions at 2/5/10/20 s: the 10-90 % edge of the tau map within 1.5x the P2 ledger's for the same strike, footage proportions met. **2.** Upwind wall: density at the face <= 1.5x the free stream. **3.** Fast-forward vs live within the sync gate at 20 s and 120 s. **4.** Burst raid counters: cells stepped x sub-steps x bytes within 2x the section 3 table | Missile 25 m and 90 m 1-20 s; Shahed-136 beside a house with the wind toward the wall; house open/closed; pit; town street; burst raid (counters) |

Each probe ends with its gate table and frames on its PR, and DONE or FAILED by its kill gates. Then **one laptop
session** times both heads on the section 0 budgets; this needs Artem's word, since the laptop GPU is reserved. Artem
decides from side-by-side clips: 3.15.2, P2, P1.

## 10. Recommendation

Run P2+R and P1 in parallel; P3 is dropped on arithmetic.
- **P2** is the baseline and the likely method. Its raid budgets survive recomputation, its sync is exact, and it
  reuses most of #959. Its one real risk is old smoke staying too smooth, and that is its first kill gate.
- **P1** is the one-law answer to blocks (rooms and pits fill by the same transport as open air) and is how CS2 and
  NVIDIA Flow make smoke meet geometry. It is more engineering, and its weak points are its kill gates:
  - soap in the young cap;
  - piling at walls;
  - fast-forward against live;
  - step counters.

Choose P1 only if it passes all four and its frames are visibly better among blocks; otherwise P2, with rooms and pits
by compartments.
