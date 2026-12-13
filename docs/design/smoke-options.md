# Smoke and dust as volumetric matter: three proposals and their probes (design study)

Status: design study for Artem's decision on the probes, 13.12.2026; no game code. The Russian page for Artem is
`smoke-options.ru.md`. This document re-examines the past attempts, sets out three proposals that each draw smoke and
dust with one method from the blast to the end and from 2 m to 20 km, attacks each of them, and plans one probe per
surviving proposal so they can run in parallel.

Scope: the smoke and dust of conventional strikes (cap, stem, skirt, ground dust, crater and fire smoke), the raid, and
the representation's fit for a 1 Mt mushroom. The fireball, flash, fire, solid debris and water are other phenomena
and keep their own paths. The nuclear mushroom, pall and dust wave are mature and keep their paths until a later
decision; here the 1 Mt case only checks that the chosen representation would hold it within budget.

## 0. Requirements, as decided by Artem

| # | Requirement (13.12) | What it means for the design |
|---|---|---|
| R1 | Smoke and dust are volumetric matter in the world, not particles or sprites | The picture comes from a ray march through a density field; nothing is drawn as quads |
| R2 | One method from the first second; smoke is visible right after the flash | No young-cloud path that hands over; the same matter model and renderer own the cloud from t = 0 |
| R3 | The same method near and far; no seams between methods that cannot be welded | One field and one march; distance changes only resolution and step, continuously |
| R4 | Matter knows blocks: no passing walls, enters houses through openings, a dug pit under dust fills plausibly | Blocks are boundaries of the matter itself, not only a mask on the picture |
| R5 | Not frame-identical between players, but no real desync: server key points, client fills | Shared inputs decide where the matter is; local block detail may differ slightly |
| R6 | Cost follows the screen: a column 10 km away costs little | Cost ~ pixels covered x steps per pixel; nothing scales with world size or strike count alone |
| R7 | Like modern games at the end of 2026, no sprite piles | Published 2023-2026 practice: world-space sparse volumes, one march, temporal resolve |
| R8 | (18:48) Most players, not all; macOS not required | OpenGL 4.3 with compute shaders may be assumed where it buys a real gain |

Hard limits kept from the brief: Minecraft 1.21.1 NeoForge; Sodium, Iris shader packs and Voxy far terrain must work;
the dedicated server has no GPU; multiplayer, late join and Flashback seek give the same smoke (`docs/design/time.md`);
2 m inside dust to 20 km; single strike to a 300-strike raid and a 1 Mt mushroom. Budgets (RTX 4060 laptop,
2560x1600): 1 strike <= 2 ms, raid <= 10 ms, 1 Mt from 20 km <= 6 ms, idle <= 0.3 ms, client CPU <= 1 ms,
VRAM <= 200 MB; iGPU LOW raid <= 16 ms.

## 1. Audit: what still holds from the past attempts

| Attempt | What it was | Verdict | Evidence |
|---|---|---|---|
| #350 smoke grid (20.10, cc865acc3) | Three eye-centred cascades of 64^3 cells (2/8/32 m), refilled every frame from the cloud model's blobs, marched in `fx_pall` | **Real limit of eye-centred cells, not of volumes.** Cell size was set by distance to the eye, so a cloud metres wide at 300 m sat in 32 m cells: cubes and soap. It held no state, so it gained nothing from being a grid (no walls, no rooms) | `client-blast-cloud.md`: "Fixed 8-32 m cells around the eye smear a cloud metres wide into cubes and soap" |
| Resolve-gated grid (25.10, 987fa4538, deleted in #853) | Same cascades; a clump entered only once its cascade resolved it and it stopped churning (turnover over 5 s) | **Flawed policy.** The gate sent almost nothing to the grid, so it was invisible work; the conclusion "the grid is empty" measured the gate | #958 plan: "the 25.10 grid carried ~0 and was invisible work"; #853 removed it as dead |
| E0 (29.11, 9bd5a1e64) | CPU mirror of the eye-grid path with the `RESOLVE` guard switched off, against the exact Gaussian; Grad cap 20 s at 500 m width x3.4-3.6, tau x0.03 | **Correct for eye-centred cascades, wrong as a verdict on volumes.** With the guard off, a cap of sigma ~4 m was forced into 32 m cells at 500 m; a cell average of a small puff in a large cell is exactly that dilution. It says nothing about cells sized to the matter | `SmokeGridE0Test` javadoc (cascades 2/8/32 and 128 m, guard off "as the volume probe's blurs() does") |
| Voxel cubes, alternative C (30.11, a31c12966) | Puffs deposited into world-aligned cubes 0.25-8 m (by puff size and distance), drawn as shaded opaque cube faces | **Rejected look, not representation.** Drawing voxels as cubes with block face shading is a stylised look the vision forbids. Its data idea (world-aligned sparse cells sized by the matter) is the one this study keeps | Commit body: cube faces with vanilla face shade |
| Main 3.15.2 (#866, #873, #952, #955) | Per-cloud analytic densities (`HeroShape`), screen-grid froxels with clustered lists and a per-pixel carve | **Works for a few clouds; fails raids, walls and the "one method" rule.** 100 strikes cost 14.5/25/28 ms outside/edge/inside; cost grows with overlapping list entries, not with pixels; walls only as an outdoor mask (#955); AMD register limits shaped the design | `client-smoke-volume.md` Cost; #955 body |
| Probe #959 rounds 1-2 (Lagrangian puffs, eye clipmap 1/2/4 m, camera froxels, closed-form haze, box-model rooms, handover from the young cloud) | | **Near: holds. Far and handover: artefacts of the seam, plus two real lessons.** | below |

What #959 established and still holds:
- The near grid works when cells are small: share in grid 0.93-1.0 from 2-30 m; walls and closed rooms hold tau < 0.02;
  the flat crater ring needed a fill-cost cap, not a width cap (3439dd1).
- Seeding from the cloud model's own clumps conserves matter: tau FWHM 1.07x exact at 20 s (diagnosis 15:50Z). The cloud
  model is the right source of matter.
- Per-strike independence (state = f(seed, t)) gives bit-identical seek and late join in Java.
- The young cloud's light law and air (`heroShade`, `pallAir`, `pallShown`) carry over: colour within 6 % of main at
  1 km.
- Layered rendering into 3D textures works on GL 3.2 (now moot: compute is allowed).

What was an artefact:
- Every failing far gate was the attempt to match the hero's plateau cap and tube stem at a handover seam (Grad v x2.2,
  1 km +12-14 %, level step 13 % at 4 s). R2 removes that reference.
- The first "nearShare 0.000" came from seeding at 60 s, a reduction that never fired on llvmpipe and harness means
  over -1 rows.

What #959 taught that is real and shapes these proposals:
1. **Froxels cannot carry billows of small far matter.** Eroding once per froxel at the ray's densest point narrowed
   the opacity to 0.83 of a smooth puff (diagnosis cause 2). A camera-space far layer is a second look by construction:
   the same puff draws differently in the clipmap and the froxels. This is why Smolder dropped froxel fog for effects
   (lead's research notes).
2. **Gaussian puffs alone draw featureless ellipses and rows of identical lens discs** once they are old and few (64 per
   strike; #958 14:45Z). Structure must come from detail that rides with the matter at every distance.
3. **Puffs never meet blocks.** The ledger reads no blocks; walls were a mask on the picture, rooms a separate closed
   form, the floor one plane per strike (a valley or a dug pit keeps the strike's floor). R4 asks for more.
4. **The guided young phase is heavy**: 150-200 puffs per strike to 60 s, ~50 000 puffs in a raid's first minute, and
   the Java ledger reached 82 ms p95 CPU in the 300-raid on llvmpipe (CPU shared with the software GPU, so an upper
   bound, but a warning for R6's 1 ms).

**The audit's conclusion.** The render side has a settled industry answer and the past failures came from departing
from it (cells sized by distance to the eye, froxels for small far matter, a handover). The open question is the
matter model: how matter moves and how it meets blocks. The three proposals therefore share one renderer contract
(section 2) and differ in the matter model (sections 3-5).

## 2. The shared renderer: one world-space sparse grid, one march

All three proposals draw through this. It is the published 2023-2026 architecture: world-space sparse bricks with an
occupancy mask (Smolder, IOI 2026; NVIDIA Flow's sparse blocks; NanoVDB), one ray march over all matter with a step
that grows with distance (Nubis Cubed, Guerrilla 2023: step = 3 + 60 d / 16384 m), detail noise in world space (Nubis,
Schneider 2015), temporal resolve (Karis 2014).

**Data.**
- Cells are world-aligned. Level L has cell size c_L = 0.5 m x 2^L, L = 0..9 (0.5 m to 256 m). A brick is 8^3 cells
  stored with a one-cell apron as 10^3 texels in a 3D atlas, so hardware trilinear filtering works inside a brick
  (memory x1.95; the alternative, eight manual fetches, costs more per sample).
- Channels: atlas A RG16F: soot extinction and dust extinction (1/m; dust albedo per bin is carried as a frame table by
  strike, as today). Atlas B RGBA8: local material displacement (3 x 8 bit, metres scaled per level) and its weight, for
  detail that rides with the matter (below).
- Index: one indirection table per level, toroidal around the eye, 64^3 entries of 32 bit (brick slot or empty, plus a
  4^3 sub-brick occupancy bit set in a side table of 64 bit per brick, Smolder's occupancy mask). The table moves with
  the eye; the cells never do (a virtual-texture clipmap of the index, not of the cells). Level 9's table spans
  64 x 8 x 256 m = 131 km.
- Which level holds a region is set by the matter, never by the camera: the finest level any matter there needs (each
  proposal defines its need; for a Grad cap of sigma 3.8 m at 12 s it is 1 m cells, whether the eye is 10 m or 2 km
  away). This is the opposite of E0's cascades and the reason a small far cloud stays resolved.
- Each brick's coarser parent exists (restriction by averaging 2^3 cells, rebuilt for changed bricks each frame, 1/8 of
  the cost): the march can always read coarser than the finest.
- Blocks: a solid bitmask of loaded chunks (1 bit a block; `Solids`/`OpenAir`/probe `GasCells` already upload these per
  16^3 section) read by the march to hold no matter inside solid blocks at any level, so a coarse cell straddling a
  wall never draws dust inside the wall.

**March (fragment shader, GL 3.3-class; one pass).**
- Half resolution (1280 x 800 = 1.02 M rays), blue-noise jittered start, rotated per frame. Under the budget governor a
  2 x 2 temporal interleave (0.26 M rays a frame), the pall's existing rule: never coarser than 2 x per axis.
- Hierarchical empty-space skipping: a DDA over the occupancy of level 9 down to the finest occupied level, so empty
  sky and empty bricks cost one or two lookups (the #959 lesson: unskipped empty boxes cost 1.2 s on llvmpipe).
- LOD by pixel footprint w(d) = d x 2 tan(fov/2) / rays_y: the read level is the one whose cell is nearest w/2, blended
  between the two neighbouring levels by the fractional level (trilinear across levels, as texture mips). Because the
  coarser level is the exact average of the finer, the blend changes detail, never mass: no level step.
- Step = max(0.75 c_read, k w(d)), growing with distance (Nubis), shortened inside dense matter where tau per step
  would exceed 0.5, ended at transmittance 0.01.
- Detail: a tiling 3D noise (128^3, R8, 2 MB) eroding density by Schneider's remap, evaluated at the material position
  x - D(h, t) - m(x), where D is the world wind law's drift at height h since a reset phase (closed form, the same on
  every client) and m the local displacement from atlas B (rolling and rising matter). Two phases offset by half the
  reset period crossfade (Neyret 2003 advected textures; flow maps), so the noise never stretches without limit.
  Octaves finer than w(d)/2 fade to their mean keep (the eroded field divided by its mean keep, #959 `keepBall`), so
  a far cloud carries the same extinction as near, only smoother: one law near and far.
- Light: the probe's verbatim copies of `heroShade` (two-stream slab `pallDiffuse` plus single-scattered peak), `pallAir`
  and `pallShown`. Depth toward the sun from a light volume: one value per cell of the read level + 1, built by a
  compute pass marching toward the sun over changed bricks (Frostbite's and Nubis's light volumes); sky and ground light
  from short vertical taps. Fireballs from `FarBlasts.fireballs` as today.
- Resolve: reprojection with depth rejection and 3x3 clamp (the pall's mature code), depth-aware upsample, composite
  after the heat pass as the pall composite does. Under Iris the pass runs in the same place as the pall today; Voxy
  LODs come through `SceneDepth`.

**Cost model (estimates to be measured).** A sample is about four texture reads (index, atlas A, noise, light). The
RTX 4060 laptop filters on the order of 10^11 texels/s; with divergence assume 6 x 10^9 samples/s, i.e. 6 M samples
per ms.

| Scene | Rays | Samples/ray | Samples | March | + light, resolve | Total render |
|---|---|---|---|---|---|---|
| 1 strike from 90 m, 15 % of screen | 0.15 M | 40 | 6 M | 1.0 ms | 0.4 ms | ~1.4 ms |
| Inside dust, whole screen, 2x2 interleave | 0.26 M | 32 (early end at T 0.01) | 8.3 M | 1.4 ms | 0.4 ms | ~1.8 ms |
| 300 raid, 60 % of screen, interleave | 0.15 M | 48 | 7.4 M | 1.2 ms | 0.8 ms | ~2 ms (no interleave: ~5 ms) |
| 1 Mt from 20 km, 30 % of screen | 0.3 M | 40 | 12 M | 2 ms | 0.5 ms | ~2.5 ms |
| Idle | 0 | 0 | 0 | skipped | | < 0.05 ms |
| iGPU LOW raid, 1080p (~1/8 of the 4060) | 0.13 M | 32 | 4 M | ~5 ms | ~1 ms | ~6 ms |

Cost follows covered pixels and steps; overlapping strikes share cells, so a raid's overlap does not multiply the cost
(main's clustered lists did). VRAM shared part: index tables 10 x 64^3 x 4 B = 10 MB; targets (march, history x2,
light, depth) ~30 MB at 2560x1600; noise 2 MB. Cells: 8 B per cell x 1.95 apron = 15.6 B per stored cell.

**Hardware.** The march runs on GL 3.3; brick allocation, restriction, light volume and every matter model below use
compute shaders, SSBOs and image load/store: OpenGL 4.3. Excluded: macOS (GL 4.1; Minecraft Java on Mac is roughly
2-5 % of players, an estimate: Steam's hardware survey has macOS near 2 %), Windows Intel before Haswell (HD 4000:
GL 4.0) and GPUs of the same age. Iris shader packs already use GL 4.3 compute, so the target matches the shader-pack
audience. A GL < 4.3 player gets no strike smoke volume; the cheap fallback is the existing volume-off path
(`MatterRows.ribbons`, `client-smoke.md`) fed from the same sources, kept only while it stays cheap.

## 3. Proposal P1: matter grid (Eulerian transport on the world sparse grid)

**Idea.** The grid is the matter. Density of soot, fine dust and coarse dust lives in the cells and is moved each step
by a prescribed flow, settles by its bin's speed and spreads by eddy diffusion. Solid blocks are the grid's boundaries,
so the same transport keeps matter out of walls, lets it into a room through an open door and into a dug pit. This is
how Counter-Strike 2 smoke (voxels flood-filled against map geometry) and NVIDIA Flow (sparse GPU grid simulation)
work, at our scales.

**Representation.** The shared grid with state: atlas A holds the three bins (RGB16F instead of RG16F: soot, fine, coarse;
the render reads soot and fine+coarse), atlas B the material displacement m advected with the matter (a reference map,
Kamrin 2012). Sim bricks store fp16; a brick that moves fast (young cloud) keeps fp32 copies for the step (below).

**Laws (how matter moves).**
- Flow u = world wind law at height (`util/Wind.at(gameTime)`, the neutral profile the probe used) + the young cloud's
  kinematic flow from `CloudModel`: the thermal as a Hill's spherical vortex moving at the model's rise speed w(t) with
  radius R(t) (divergence-free, gives the cap's roll-up), entrainment as a mass-conserving dilation about the thermal's
  centre at the model's dR/dt, the blast's ground outflow for wave dust at `GroundDust`'s front speed, stem inflow along
  the axis. Every number comes from the existing cloud law; the grid only carries it.
- Sources: the cloud model's matter emitted into cells at the model's rates and places (cap layers, stem, skirt, wave
  dust), from t = 0. Fire plumes (crater fuel, substation oil) are continuous sources at their flame tip with
  `FirePlume`'s rate.
- Settling: per bin Stokes speed (soot 0, fine 0.003 m/s, coarse 0.30 m/s, the probe's numbers); deposition at solid
  faces below.
- Eddy diffusion K (est. 0.1-1 m^2/s near the ground, growing with height and with the young thermal's turbulence),
  calibrated so a room's fill time matches the box model (Warren and Parkins 1985, Q = 0.025 A U).
- Advection: semi-Lagrangian with BFECC (Kim et al. 2005) or MacCormack and a min/max limiter, unconditionally stable.
  Cell size by matter scale keeps numerical diffusion a small share of the physical spread (target: sigma_numerical <=
  0.25 sigma_physical at 60 s, a probe gate).
- Wind around blocks: the free wind blows through walls; with solid boundaries alone, matter would pile against
  upwind faces. Fine bricks near the ground take a mass-consistent wind: the free wind projected to divergence-free with
  no flow through solid faces (Sherman 1978 MATHEW; QUIC-URB, Los Alamos), solved by a few multigrid V-cycles warm-started
  from the previous solution, recomputed per brick only when its blocks or the wind law change. The probe first tries
  the cheap form (remove the normal wind component within two blocks of a solid face) and measures piling.

**Walls, rooms, pits.**
- A closed door, glass or stone face is a no-flux face: tau inside a sealed room stays 0.
- An open door is an open face: matter enters by diffusion and the projected wind; the fill time follows from K and the
  opening, matched to the box model (gate: half the outdoor level within +-25 % of the box-model time).
- A dug pit is open cells: coarse dust settles into it, fine dust diffuses in; it fills to at most the outdoor
  level, never before the dig.
- Fine cells (0.5-1 m) where blocks matter cannot cover all ground-level matter in a raid over a town (1 km^2 x 10 m at
  1 m = 10 M cells). Fine near-ground bricks exist within a simulation radius R_s around each player (est. 128 m,
  0.6 M cells, like vanilla's simulation distance). Outside it the ground layer runs at 2-4 m cells where each cell
  carries its solid fraction (porosity) and a second, enclosed zone with an exchange rate from its openings: the CFAST
  zone law as the coarse cell's sub-grid model. When a region refines, its rooms start at the enclosed zone's
  concentration, so walking up to a house shows the history it would have had. Coarse-fine interfaces exchange flux
  conservatively (Berger-Colella refluxing), so matter is neither made nor lost at R_s.

**Sync between players.** Server key points: the strike events (`S2C.Blast`: seed, birth, place, weapon, measured
surface), the world wind law, game time, plus one addition: a coarse ground tile per strike (heights over its dust
reach at 4-8 m, from the server's existing `overSurface` survey) so the cloud model's ground-dust paths are identical
between clients (the probe's known limit). The client fills: it runs the transport. Transport by a prescribed flow is
linear in the density, so rounding differences between GPUs do not grow: two clients differ by stored-precision noise
(fp16, a few per cent in fine texture after thousands of steps) and by local block differences (a door open on one
client), which stay local because a door's flux is small against the cloud (IVSmoke's caveat, bounded here by
linearity). Late join and Flashback seek cannot re-run hours of grid: the client initialises the grid from the
closed-form free-air solution (the #959 ledger's Gaussian puffs, the exact Green's function of the same transport without
walls, sampled into cells), rooms from the box model's closed form, then simulates on. Gate: seek and late join within
the harness's live-vs-live floor.

**Rendering and LOD.** The shared renderer. A strike's bricks start at 0.5 m (sigma of the first-second cap 1-2 m) in a
box of ~20 m and coarsen as the matter grows (restriction when the region's need passes 2 c_L): a level change by the
matter's scale, mass-exact, with the material displacement restricted alike. The renderer's footprint blend hides it.
Fast young bricks are stepped every frame; old bricks at 4 Hz with the render reading x - u dt for the frames between
(motion-compensated lookup), so slow matter costs little.

**The first seconds.** At t = 0 the cloud model emits into 0.5 m cells around the burst; the Hill vortex lifts and rolls
the cap, the outflow throws the wave dust, the fireball (its own path) melts the cap's drawn smoke by `glowShare` as
the young cloud does today. Option, if the kinematic flow draws too smooth a cap: a baked EmberGen density sequence (the
same CC0 simulation as the fireball frames) added as a source in the first 2-3 s; the grid is still the only
representation.

**Raid and 1 Mt.**
- Raid: young strikes (under ~20 s, about 30 at once in a 300-strike raid over 10 minutes) at 1 m cells over 40-60 m
  boxes, 64-216 k cells each: ~4 M cells stepped each frame. Old matter at 4-16 m: ~3 M cells at 4 Hz.
- 1 Mt: cap and stem at 64-128 m cells (~0.5-1 M cells), ground dust at 64 m (~1.5 M). The nuclear model's numbers
  would drive the flow; migration of the nuke is a later decision.

**Cost (estimates).**
| Item | 1 strike | 300 raid | 1 Mt |
|---|---|---|---|
| Cells stepped per frame | 0.1-0.25 M | ~4 M young + 3 M/15 old | ~0.2 M |
| Step traffic (~60 B a cell: BFECC 3 passes x 3 bins, m, flow) | 15 MB, 0.06 ms | ~250 MB, ~1.0 ms | 12 MB, 0.05 ms |
| Mass-consistent wind (amortized) | 0.05 ms | 0.1-0.3 ms | n/a |
| Light volume | 0.05 ms | 0.3 ms | 0.3 ms |
| Render (section 2) | 1.4 ms | 2-5 ms | 2.5 ms |
| GPU total | ~1.6 ms | ~3.5-6.5 ms | ~2.9 ms |
| Client CPU | brick scheduling, sources: < 0.3 ms | < 1 ms | < 0.3 ms |
| VRAM (cells x (6 B A + 4 B B + 6 B flow near ground) x 1.95 + 40 MB shared) | ~45 MB | ~7 M x 10 B x 1.95 + 0.6 M x 6 B x 1.95 + 40 = ~185 MB | ~100 MB |

iGPU LOW: sim cells one level coarser (1/8 of the cells; resolution is a performance setting, the laws do not change):
raid sim ~1 ms x 8 / 8 = ~1 ms, render ~6 ms, inside 16 ms.

**Minimum hardware.** GL 4.3 (compute, SSBO, image load/store, RGB16F/RGBA16F 3D images). No float atomics needed.

**Standard terms.** Eulerian advection-diffusion; semi-Lagrangian advection, BFECC/MacCormack; sparse block grid (NVIDIA
Flow, NanoVDB); adaptive mesh refinement with conservative refluxing (Berger-Colella); mass-consistent diagnostic wind
(MATHEW, QUIC-URB); zone model as sub-grid parameterisation (CFAST); reference map advection; Hill's spherical vortex;
MTT thermal.

## 4. Proposal P2: puffs drawn through world bricks (Lagrangian ledger, Eulerian render cache)

**Idea.** Keep the #959 ledger as the matter: Gaussian puffs moved by closed-form laws (HYSPLIT puff mode), a pure
function of (seed, t), born at t = 0 from the cloud model's clumps (round 3). Drop the eye clipmap, the camera froxels
and the haze layer: each frame the puffs are splatted into the shared world grid at a level set by each puff's own
size, and the one march draws them. Blocks act on the picture and on the room and floor laws, not on the puffs'
motion.

**Representation.** Ledger as #959 (`PuffLedger`), with three changes: puffs born at the blast from the clumps; no
merge below a per-strike floor of structure (keep splitting while sigma_h > 4 cells of its level, up to 256 puffs a
strike, then merge only coincident old puffs); a terrain-following vertical coordinate for ground-bound puffs (below).
The render grid is a cache, rebuilt per brick when its puffs moved more than a tenth of a cell.

**Laws.** As #959 section 4 (wind law, the guided phase from the cloud model, thinning by `CloudModel.shown`, Gifford
spread, Stokes settling, deposition with the ground image, split and merge by moments). Splat: each cell holds the exact
cell average of its puffs (product of erf differences, as the probe's fill), gathered per brick from a per-brick puff
list built by a compute binning pass (no atomics). Level per puff: cell = sigma/2, clamped to 0.5-256 m.

**Walls, rooms, pits.**
- Walls: the march holds no matter inside solid blocks (shared mask) and multiplies by the outdoor share (`OpenAir`, as
  #955 does today). Matter is not moved by walls: a puff's share behind a wall is simply not drawn there.
- Rooms: the closed-form box model (#959 section 6): a room's concentration is the outdoor concentration at its
  openings convolved with exp(-t Q/V), from the ledger's keyframed history; rooms found at block resolution around the
  eye.
- Pits and valleys: a ground-bound puff (sigma_v under ~1/4 of sigma_h) measures its height above the ground smoothed
  over its own sigma_h (terrain-following sigma coordinate, as atmospheric models), and below that smoothed surface its
  density is the layer's bottom concentration: a pit under dust fills to the ground concentration, a valley takes the
  layer, a 30 m cliff is not draped. The smoothed ground comes from the server's ground tile for the strike (the same
  key point as P1) plus loaded blocks; a dug pit changes it at once (no time to fill: a known simplification, below).

**Sync.** Exact: the ledger is bit-identical Java on every client given the shared inputs (with the server ground
tile, also the guided phase). Rooms and pits depend on the client's blocks now, closed form, no history to diverge.

**Rendering and LOD.** Shared renderer; a puff's level never depends on the camera. Material displacement m: each puff
writes its own motion relative to the wind drift (rise, roll of the cap layers), density-weighted. The probe's "cap
kernel" and stem fade are dropped (they matched the old hero shapes).

**The first seconds.** The cloud model's clumps from 0 s (0.1 s samples while fast), each a puff, as round 3 builds.

**Raid and 1 Mt.** Raid: young strikes ~200 puffs each, old up to 256: ~30 x 200 + 270 x 128 = ~40 k puffs. 1 Mt: the
nuclear model's mushroom as some thousand puffs; the cache at 64-256 m.

**Cost (estimates).**
| Item | 1 strike | 300 raid | 1 Mt |
|---|---|---|---|
| Puffs | 200 | ~40 k | ~5 k |
| Splat: cells written (cell = sigma/2, 4 sigma reach, ~8 overlaps) | ~0.1 M | ~3 M young each frame + old at 4 Hz | ~1 M at 1 Hz |
| Splat GPU (binning + gather, ~30 flops a puff-cell) | 0.05 ms | ~0.5-1 ms | 0.1 ms |
| Ledger CPU (Java, 4 Hz) | < 0.1 ms | must be <= 1 ms (#959 showed 82 ms p95 on llvmpipe: move stepping to a GPU compute pass if the probe confirms) | < 0.2 ms |
| Render | 1.4 ms | 2-5 ms | 2.5 ms |
| VRAM | ~35 MB | ~5 M cells x 12 B x 1.95 + 40 = ~160 MB | ~80 MB |

**Minimum hardware.** GL 4.3 for binning and the gather (the splat itself could be layered rendering on GL 3.2, proven in
#959, if Mac returns some day).

**Standard terms.** Lagrangian Gaussian puff model (HYSPLIT puff mode, Draxler and Hess 1998); moment-conserving
split/merge; terrain-following sigma coordinate; box/zone model (CFAST, Warren and Parkins); gather splatting into a
sparse grid; render cache.

## 5. Proposal P3: carrier particles (Lagrangian particle dispersion, deposited into the world grid)

**Idea.** Matter is carried by many invisible mass particles (not drawn: the picture is the volume), each moved by the
mean flow plus a stochastic turbulent velocity, colliding with blocks. Their mass is deposited into the shared world
grid each frame and the one march draws it. This is the standard tool for dispersion among buildings (FLEXPART, NAME,
HYSPLIT particle mode; QUIC-PLUME for cities, Los Alamos) and how film pyro sources smoke.

**Representation.** Per particle 16 B: position relative to its strike's origin (3 x fp32 would be 12 B; use 3 x 21-bit
fixed point in 8 B), bin and mass index (2 B), Langevin velocity (3 x fp16, 6 B). Per strike a fixed particle budget
(50 k young, resampled to 10 k by age: dropping by particle-id parity and doubling mass, deterministic). Deposit into the
shared grid at a level set by the strike's scale, with an SPH-style smoothing length h = 2-3 cells so each kernel holds
enough particles.

**Laws.**
- Mean flow: the same as P1 (wind law, the cloud model's kinematic thermal, outflow, settling), so the cloud model
  stays the source of every number.
- Turbulence: Langevin velocity (Ornstein-Uhlenbeck, Thomson 1987) with variance and time scale from the same K as P1's
  eddy diffusion; random numbers from a hash of (particle id, step), the same on every client. Trajectories are smooth:
  no per-frame jitter.
- Blocks: a particle entering a solid block reflects off its face (the 1-bit-a-block bitmask of loaded chunks, plus the
  server ground tile beyond them). Particles therefore stop at walls, pass open doors, fall into pits, and stay in rooms
  until the turbulent walk carries them out: one law inside and out.
- Wind around blocks: as P1 (the cheap normal-component removal first, the mass-consistent solve if particles pile at
  upwind faces).

**Walls, rooms, pits.** Natively, at block resolution everywhere chunks are loaded, at no grid cost (a bit lookup per
particle). No simulation radius, no porosity model.

**Sync.** Same inputs as P1. Positions differ between GPUs only by rounding (fused multiply-add differences); a particle
that rounds differently near a wall can take another path, but the deposited density is a sum over thousands, so the
picture agrees statistically and locally only. Late join and seek: particles are drawn from the closed-form puff
solution (the ledger, as P1) by deterministic sampling, then move on: instant, no replay.

**Rendering and LOD.** Shared renderer; the deposit level by the strike's scale. Material displacement m: the
density-weighted mean of the particles' displacement from their strike's drift, so detail rides with the rolling cap.

**The first seconds.** Particles emitted at t = 0 by the cloud model's sources at its rates, moving in the Hill vortex.
Grain risk is highest here (the young cap is small and needs fine cells).

**Raid and 1 Mt.** Raid: 30 young x 50 k + 270 old x 10 k = ~4.2 M particles. 1 Mt: ~2 M particles over cells of 64-256 m.

**Cost (estimates).**
| Item | 1 strike | 300 raid | 1 Mt |
|---|---|---|---|
| Particles | 50 k | ~4.2 M | ~2 M |
| Update (young each frame, old at 4 Hz; ~64 B traffic each) | 0.02 ms | ~0.4 ms | 0.1 ms |
| Deposit (8-cell trilinear plus smoothing by a separable blur; integer atomics, fixed point) | 0.05 ms | ~0.5-1 ms | 0.2 ms |
| Render | 1.4 ms | 2-5 ms | 2.5 ms |
| VRAM | ~40 MB | 4.2 M x 16 B = 67 MB + ~5 M cells x 12 B x 1.95 + 40 = ~225 MB (over: resample old to 5 k) | ~110 MB |
| CPU | < 0.2 ms | < 0.5 ms | < 0.2 ms |

**Minimum hardware.** GL 4.3 (compute, SSBO, 32-bit integer image atomics).

**Standard terms.** Lagrangian particle dispersion model (FLEXPART, NAME, QUIC-PLUME); Langevin / Ornstein-Uhlenbeck
turbulent velocity (Thomson 1987 well-mixed condition); kernel density estimation, SPH smoothing length; cloud-in-cell
deposition; deterministic hash RNG.

## 6. Red-team: trying to break each proposal

Each attack is measured against the history and the constraints; "fix" is what the proposal now includes, "risk" what
only the probe can settle.

### P1 matter grid
| Attack | Holds? | Fix or probe |
|---|---|---|
| Numerical diffusion turns the young cap into soap (the #350 look, now from the sim instead of the cells) | Risk | BFECC + limiter; cells at sigma/4 from the first second; advected material displacement carries billows. Probe gate: cap edge width and silhouette proportions at 2/5/10/20 s against the closed-form puffs and the footage numbers |
| Wind blows matter into walls; it piles in a dark band on the upwind face | Real | Normal-component removal near faces first, mass-consistent projection if piling shows. Probe gate: wall scene, density at the upwind face <= 1.5x the free stream at the same height |
| Late join and seek cannot replay an hour of grid | Real | Initialise from the closed-form ledger + box model, then simulate (requires the ledger as a library: P1 reuses #959). Probe gate: seek/join vs live |
| Camera-dependent fine radius makes physics depend on where players stand | Partly | Coarse cells carry porosity and an enclosed zone; refluxing at R_s; the renderer's solid mask hides dust in walls at any level. Probe gate: walk-up scene (house beyond R_s then inside it): no visible jump at refinement, rooms at their zone concentration |
| A raid's ~30 simultaneous young clouds blow the step budget | Risk | Young boxes at 1 m after the first ~3 s (0.5 m only while sigma < 2 m), old matter at 4 Hz with motion-compensated lookup. Probe gate: cells stepped and ms per frame in the raid |
| fp16 storage noise accumulates over thousands of steps | Minor | fp32 for fast bricks, fp16 for old; differences between players are allowed by R5 |
| Level changes as matter coarsens show a step | Low | Restriction is exact in mass; renderer blends levels. Gate: column tau step <= 5 % at a coarsening |
| VRAM ~185 MB in the raid, near the 200 MB limit | Risk | Atlas B at 4 B; old bricks freed under the end threshold (`CloudModel.thin`'s 0.02). Gate |
| The nuke's scales (1 Mt) | Holds for cost | 64-256 m cells; migration not in scope |

### P2 puffs through world bricks
| Attack | Holds? | Fix or probe |
|---|---|---|
| Old Gaussian puffs draw featureless ellipses and rows of identical lens discs (#958 14:45Z) | Real, the main risk | Splitting kept to 4 cells per sigma (up to 256 puffs a strike); material displacement and world-noise erosion at every distance; no merge into one smooth blob. Probe gate: old-smoke structure at 60/120 s from 90 m and 1 km against footage (high-pass energy at least main's) |
| Walls do not move matter: no lee behind a house, no piling, a puff's share behind a wall is lost from the picture | Real, accepted | The loss is a few per cent of a cloud; a lee is invisible in dust that size. Shown, not gated |
| Rooms and pits are separate laws (box model, sigma coordinate): "one phenomenon, one model"? | Arguable | They are the sub-grid laws of the same transport, as P1's coarse cells use the zone law; but inside and outside are drawn by different laws. Artem judges by frames |
| A pit dug under the dust fills at once, not over seconds | Real | Accept (the smoothed floor changes at the dig) or add the box-model lag to pits. Shown in the pit scene |
| Ledger CPU in the raid (82 ms p95 on llvmpipe) breaks the 1 ms budget | Risk | Profile on a real CPU first; move the 4 Hz step to a compute pass (the laws are closed form and per puff). Gate: client CPU <= 1 ms |
| Puff-to-cell levels by sigma make a 40 m-wide, 1.2 m-tall ground ring land in 0.5 m cells over 160 m (millions of cells) | Real | Anisotropic need: level by sigma_v for ground-bound puffs only inside R_s, else by sigma_h with the vertical profile kept in closed form in the march (the probe's 2.4 m smear trade-off). Gate: VRAM |
| Distance switch seams (#959's clipmap/froxel step) | Gone | No distance layers; one cache, one march |

### P3 carrier particles
| Attack | Holds? | Fix or probe |
|---|---|---|
| Shot noise: density from a few particles per kernel draws grain ("grey noise", the close gate) | Real, the main risk | Smoothing length 2-3 cells, 50 k particles young; the noise pattern rides with the matter, so it reads as texture, not flicker. Probe gate first: grain metric (high-pass energy vs P1/P2 on a still cloud, flicker < 0.5 %) at 2-30 m and 90 m at 2/5/10 s. Kill if it fails |
| Particle budget and VRAM in the raid (~225 MB) | Real | Resample old strikes to 5 k (deterministic); deposit old at 4 Hz. Gate |
| Divergence between GPUs at walls | Accepted by R5 | Statistical agreement; gate: seek/join vs live floor |
| Wind into walls piles particles | Real | As P1 |
| Deposit atomics cost | Risk | Integer fixed-point atomics into the finest level only, parents by restriction. Gate: ms in the raid |

### Proposals considered and dropped
- **Camera froxels as the far layer** (any proposal): drops billows of small far matter (#959 cause 2) and is a second
  look by construction (R3). Smolder dropped it for effects.
- **Per-pixel analytic primitives without a grid** (main's hero path, or Gaussian ray tracing over a tiled puff list):
  cost grows with overlaps per pixel (main's raid 14.5-28 ms at 100 strikes), and matter cannot meet blocks except by a
  mask (fails R4).
- **One local volume per strike** (the stopped localvol variant): Artem stopped it for "one universal approach". The
  shared grid here is universal: every source writes into one field and one march draws it.

## 7. Comparison

| | P1 matter grid | P2 puffs through bricks | P3 carrier particles |
|---|---|---|---|
| R4 walls / rooms / pits | One law, native (within R_s at block resolution, zone law beyond) | Mask + box model + sigma coordinate | One law, native, block resolution everywhere loaded |
| R5 sync | Approximate, bounded (linear transport); init from closed form | Exact | Statistical; init from closed form |
| Look risk | Soap from numerical diffusion | Featureless old puffs | Grain |
| Raid GPU (est.) | 3.5-6.5 ms | 3-6 ms | 3-6.5 ms |
| VRAM raid (est.) | ~185 MB | ~160 MB | ~190-225 MB |
| Reuse of #959 | Ledger for init, light/air code, box model as sub-grid | Most of it | Ledger for init, light/air code |
| New engineering | Largest (sim, AMR, wind projection) | Smallest | Medium (particles, deposit, wind) |

## 8. Probe plans (parallel)

All three probes share **probe R**, the renderer contract of section 2 (brick format, index, march, light, resolve):
P2's probe builds it first, because P2 can feed it from the existing ledger within days; P1 and P3 write into the
same atlas format and use a minimal reference march (one compute-free fragment shader, no light volume) until R lands,
then switch to it. Each probe sits behind its own client switch, default off, on its own branch from main, never
merged; the harness (#958) runs the same scenes on each head.

Common gates (harness, llvmpipe for look and function; laptop for cost when available):
- Close: no squares, no grey noise 2-30 m; flicker < 0.5 % far band; clean 0.25 s after a 180 degree turn.
- One method: no level step at any age (column tau step <= 5 % across any level change, the harness's `switch` metric).
- Footage proportions (`tools/smoke_probe/reference/footage.json`): stem ratio, skirt radius 3.8 W^(1/3) +-25 %,
  lifetimes 56-119 W^(1/3) s; frames 25 m / 90 m / 500 m / 1 km at 2/5/10/20/60/120 s beside 3.15.2 (shown).
- Walls: closed door / glass indoor tau < 0.02; open door half-level within +-25 % of the box-model time; pit scene
  (dug at 20 s under ground dust: nothing before, fills to at most outdoor level).
- Sync: seek and late join within 2x the live-vs-live floor.
- Cost and memory counters on the stats line: cells (stored, stepped), particles or puffs, GPU ms per pass
  (`GL_TIMESTAMP`), CPU ms, VRAM MB. GPU times decided on the laptop.

| Probe | Build minimally | Deciding gates (kill first) | Scenes |
|---|---|---|---|
| **P2 + R** (fastest) | World grid + index + gather splat from the #959 ledger born at t = 0 (round 3's guided phase), the shared march with light volume and resolve; drop clipmap, froxels, haze, cap kernel | Kill: old-smoke structure at 60/120 s (90 m, 1 km) vs footage; CPU <= 1 ms in the raid on a real CPU. Then: close, one method, walls, pit, sync | Grad 500 m 2-20 s, missile 90 m 1-9 s and 1 km to 120 s, B-2 crater 30 m, house open/closed, pit, raid 300 |
| **P1** | Sparse sim bricks for one strike and one house: sources from the cloud model, Hill vortex + wind, BFECC, settling, diffusion, no-flux faces, normal-wind removal; closed-form init for seek; reference march, then R | Kill: young cap sharpness and proportions at 2/5/10/20 s (soap); wall piling; ms per frame for 30 young boxes. Then: open-door time, pit, walk-up across R_s, seek vs live | Missile 25 m and 90 m 1-20 s, Shahed-136 beside a house (wind toward the wall), house open/closed, pit, raid young minute (counts and ms) |
| **P3** | Particles for one strike: emission from the cloud model, Langevin walk, block reflection, deposit with smoothing; reference march, then R | Kill: grain and flicker at 2-30 m and 90 m at 2/5/10 s; VRAM and deposit ms at 4 M particles. Then: walls, pit, seek | Missile 25 m 1-10 s, B-2 crater 30 m, house open/closed, pit, raid particle count |

Order: start all three at once; P2+R delivers the renderer the others switch to. Each probe ends with its gate table
and frames on its PR and DONE or FAILED by its kill gates. Artem decides from the three side-by-side clips.

## 9. Recommendation

Run all three probes in parallel; P1 and P2 are the main pair. P1 meets R4 with one law (walls, rooms and pits by the
same transport), is how CS2 and NVIDIA Flow make smoke meet geometry, and its main risk (soap from numerical diffusion)
shows in the first young-cloud frames. P2 is the safest and fastest, reuses most of #959 and gives exact sync, but its
rooms and pits are separate laws and its old smoke may stay featureless. P3 is the most physical among blocks and dies
early if grain shows. If P1 passes its young-cloud and cost gates it should be the method; otherwise P2 with its known
limits.
