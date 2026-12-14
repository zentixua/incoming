# Smoke probe P1 "matter grid": kill-gate results

Status: probe result, 13.12.2026, for the decision in `smoke-options.md` section 9, plus the second attempt and the
game port of 14.12 (section "Second attempt"). Never merged. Code:
`mod/src/main/java/ua/zentix/incoming/client/fx/grid/` (a Minecraft-free Java reference of the transport, mirrored by
the GL 4.3 kernels in `assets/incoming/shaders/grid/`; rules in `.claude/rules/smoke-grid.md`). The tests `MatterGridTest` (unit, in CI) and `GridGatesTest`, `FastForwardCauseTest` (the gates, minutes
of CPU each: `INCOMING_GRID_GATES=1 ./gradlew test --tests '*grid.*'`).

## What was built
- Sparse 16^3 bricks of world-aligned cells, one size per strike by the matter's scale (0.5 m x 2^L, a deviation of
  about four cells per cell, coarsening only, conservative restriction).
- RGBA-like state per cell: soot, fine, coarse extinction (1/m), fp16 stochastic rounding per step (hash of cell, step,
  bin), a stochastic floor of 1e-6/m.
- Fixed 20 Hz steps on motion age, CFL sub-steps (advection plus diffusion number <= 0.9), dimensionally split
  flux-form MUSCL with a van Leer limiter (order alternating per step), eddy diffusion in the same face flux, Stokes
  settling per bin, deposition through upward solid faces, no flux through solid faces.
- Flow: world wind at height; the thermal as a Hill's spherical vortex of `CloudModel.radius`, rising at
  `CloudModel.rise`, drifting with its centre; the ground outflow self-similar to the model's wave dust clumps; mixing
  K_t = beta R w with beta = 0.0625 (the model's own cap growth gives 0.055-0.072), plus 0.5 / 0.15 m/s x the level's
  scale elsewhere.
- Sources: the model's clumps (`ProbeSeeds.sample`, the matter the young cloud draws) every step; each bin's net growth
  is laid where clumps grew.
- Wind among blocks: slip, or a mass-consistent projection (conjugate gradients, fixed 400 iterations, warm start) of
  the wind or of the whole prescribed flow.
- Burst raid: one shared grid, the strikes' flows summed (`RaidFlow`), each brick keeping only the strikes that reach
  it.

## Gates
Density-field metrics: column optical depth along z (an orthographic tau integral), no renderer.

| Gate | Result | Numbers |
|---|---|---|
| 1 Young cap edge, cruise missile, calm: 10-90 % edge of the side tau map vs the ledger (the model's clumps) for the same strike, <= 1.5x | **pass** | side x1.10, 0.76, 0.90, 1.02; top x0.64, 0.47, 0.59, 0.58 at 2, 5, 10, 20 s (cells 1, 2, 4, 4 m). No soap: the grid's edge is as sharp or sharper |
| 1 Proportions | see below | the cap reads 1.5-1.7x wider at half maximum: the Hill vortex fills the thermal's sphere (top hat, HWHM 0.87 R), the model's clumps are a Gaussian of the same second moment (sigma = R/sqrt 5, HWHM 0.53 R): 1.65 predicted |
| 1 Footage proportions on the side view of column opacity (grid / ledger) | not decidable here | top 49/52, 87/98, 138/151, 213/228 m; widest 54/51, 77/79, 104/101, 137/127 m; stem ratio 1.28/1.14, 0.84/0.72, 0.73/0.47, 0.66/0.40; skirt radius 11.8/5.7, 12.8/7.6, 13.5/17.2, 13.6/22.4 W^1/3 at 2, 5, 10, 20 s. The ledger itself falls outside the footage ranges on this unlit orthographic metric, so it does not stand in for the harness's frame metric; against the ledger, the grid's low matter is wider early (the outflow carries the wave dust out at once) and its stem wider at 10-20 s |
| 2 Upwind wall, Shahed-136 15 m upwind of a closed house, wind 5 m/s toward it, 1 m cells: face-layer density vs the same cells without the house while the free stream carries matter (>= 0.1 of its peak), <= 1.5x | **fail** | slip x18 (and growing without bound: x640 at 20 s); wind projected x5.96 (x3.6 at 1 s from the strike's outflow, x1.7-1.9 at 4-6 s as the cloud passes); whole flow projected x7.75 (peak cell x30 at 4 s). Nothing entered the closed house in any run |
| 3 Fast-forward vs live, column tau RMS <= 5 % and mean dT <= 4/255 at 20 s and 120 s | **fail** | as designed (young minute one level coarser, then 1 s steps): 14.9 % / 25.0 %, 15.1 / 11.7 per 255. Cause isolated: the coarser young level alone 15.0 % / 25.0 %; at the live level with the long steps 5.8 % / 4.6 %, 2.3 / 1.7 per 255. Live against live: 0.0 % (bit-identical) |
| 4 Burst raid counters (300 strikes: Shahed-136, Grad, cruise missile in 10 s within 150 m, shared 2 m grid, wind 6.6 m/s) within 2x of section 3 (~1.5 M cells, ~2.5 GB/s) | **fail** | at 1 s: 2.43 M cells stored, 284 M cell-steps/s, 154 sub-steps (7.7 per 20 Hz step), 16.5 GB/s; at 2 s: 2.92 M cells, 627 M cell-steps/s, 370 sub-steps, 36.4 GB/s (14.6x the table, still rising as strikes are born). Run stopped at 2 s: the CPU reference needs over an hour for the 10 s burst |

### Causes, measured
- **Walls (gate 2).** Removing the normal wind at a wall makes the field convergent there: matter piles without bound
  (x640 by 20 s). The mass-consistent projection removes the pile but leaves the stagnation zone of a divergence-free
  flow in front of the wall, where a passing cloud's matter slows and outlasts the free stream (x1.7-1.9 while the
  cloud passes). The strike's own ground outflow is a source-like (divergent) field by construction; unprojected it
  pushes the wave dust into the face (x3.6 in the first second), projected its divergence is rerouted and lifts the
  face density further (x7.75). A plausible wall needs a flow model with a separated recirculation zone and a
  divergence-free outflow (a real wind solver near blocks), which is beyond a prescribed kinematic flow.
- **Raid cost (gate 4).** Section 3 assumed 1-2 sub-steps a step. Young thermals (2.5 w at the centre) and the wave
  dust outflow in 2 m cells need 7-9 by the CFL law, and every allocated brick is stepped (a brick is stepped whole,
  not only its matter). Cells stored are near the estimate; the traffic is an order of magnitude over it.
- **Fast-forward (gate 3).** The coarser young level smears the cap and the error persists for minutes after the
  levels meet (25 % at 120 s). At the live level the long steps alone stay near the gate (5.8 % at 20 s, 4.6 % at
  120 s), but then the young minute takes about live play's sub-steps (both are CFL-limited at the same cells; not
  counted separately), so the design's cheap join is gone.

## Verdict
FAILED on gates 2, 3 and 4 after one honest fix each (gate 2: mass-consistent projection, then the whole flow
projected; gate 3: fast-forward at the live level; gate 4 measured as designed). Gate 1 (no soap in the young cap)
holds. By section 10's rule P1 is not chosen; P2 with rooms and pits by compartments stays the method. Nothing here
needs the laptop GPU: the counters already decide.

## Second attempt (14.12)
The best honest attempt at the three failures, then the game port, so the result can be judged in clips.

### Changes
- **Large-Courant transport.** Flux-form semi-Lagrangian advection (Lin & Rood 1996; Leonard et al. 1996): a face
  moves its whole upwind cells exactly and the fraction with the MUSCL van Leer reconstruction, Courant up to
  `COURANT` = 3.5 per sub-step; a brick reads an apron of `APRON` = 6 cells. Whole cells stop at a solid cell.
- **One sub-step rule** (`MatterGrid.subStepsOf`): Courant <= `COURANT`; within-cell Courant plus diffusion number <=
  0.9 together (advection and diffusion each in bounds alone made mass: x30 in 2 s at Courant 0.65 with diffusion
  0.9, the cause of the old gate 3 drift); the flow's own-axis strain times the sub-step <= 0.5 (`Flow.maxStrain`).
- **Active bricks per pass axis.** A brick is stepped only when it holds matter or its axis neighbour holds matter
  within `MARGIN` = 5 cells of the shared face (edge bits written by the previous pass).
- **Local wind among blocks** (QUIC-URB style, est. constants): the Röckle (1990) front eddy of each upwind face
  (length 2W/(1+0.8W/H), height 0.6H, near-ground back-flow 0.4 u_H (1 - d/L)), pocket turbulence K = 0.1 u_H min(H, W),
  then the mass-consistent projection; the strike's divergent outflow is turned upward at a blocked face
  (`StrikeFlow.deflectAt`) instead of being projected.
- **Fast-forward** at the live level, its young steps shrunk until one sub-step suffices.

### Gates after the changes
| Gate | First run | Second attempt | Verdict |
|---|---|---|---|
| 1 young cap edge | x1.10 | worst x1.10 (side 1.10/0.76/0.90/1.02 at 2/5/10/20 s; mass 112k/129k/127k/126k vs ledger 118k/132k/125k/113k) | pass |
| 2 upwind wall | x5.96 (wind projected) | x3.64 while the free stream carries matter (x3.00/2.11/2.22/2.04 at 1/2/4/6 s); rises to x13.8 at 20 s once the free stream is gone (matter held in the front eddy). Nothing inside the house; projected divergence 4.6 -> 1e-13 | fail |
| 3 fast-forward vs live | 5.8 % / 2.3 per 255 (live level) | 0.0 % at 20 s; 0.5 % RMS, 0.24 per 255 at 120 s; cost 7.0e8 vs live 1.28e9 cell-steps | pass |
| 4 burst raid traffic (gate 5 GB/s) | 16.5 GB/s at 1 s, 36.4 at 2 s | 10.8 GB/s at 1 s (2.46 M cells, 164 M cell-steps/s), 24.7 GB/s at 2 s (2.92 M cells, 374 M cell-steps/s) | fail (~10x the 2.5 GB/s table) |

Gate 4 was stopped at 2 s again (over an hour of CPU per further second); it was still rising as strikes are born.

### Why two gates still fail
- **Raid.** Sub-steps stayed 154 at 1 s and 370 at 2 s: they are set by the diffusion number of the young thermals'
  mixing in 2 m cells and by the vortex strain, not by Courant, so large-Courant steps buy nothing in a raid. The
  saving (about a third) comes from stepping only active bricks. Cutting further needs an implicit diffusion solve or
  coarser young cells, both of which change the young cap gate 1 measures.
- **Wall.** The front eddy and turbulence lift the pile from x5.96 to x3.64, but the stagnation zone of any
  divergence-free flow in front of a face still slows a passing cloud's matter, and the eddy holds the last of it
  after the cloud has passed. A gate pass needs a transient wind solver near blocks (a real CFD step), outside the
  budget of a prescribed flow.

### Game port
- `-Dincoming.smokeGrid=true` (`GridProbe.ON`, default off; with `incoming.smokeProbe` the matter probe runs instead).
  A conventional strike takes a grid when `FarBlasts` registers it; it replaces the hero table's share as the probe
  does (`GridProbe.keep`).
- GL 4.3 compute: one pool of 4096 bricks in two RGBA16F 256^3 atlases, solid masks and flags in storage buffers,
  per-strike grids (strikes never interact), one dispatch per pass axis over active bricks, deposit, coarsen. Brick
  allocation on the CPU from the flags read back once a step (synchronous: a GPU stall on real hardware, to measure).
- Local wind: solved once per strike on a worker over a 64 x 32 x 64 m box at 1 m when blocks stand there, read by
  the kernel as a MAC texture.
- Drawing: its own half-resolution march over the bricks of the nearest 32 grids, lit and composited with the probe's
  light and resolve passes.
- Sandbox numbers (llvmpipe, CPU): lost 0, clamped 0; a cruise missile peaks at about 1100 bricks (4.4 M cells at
  1 m), coarsening to 8 m by a minute; march ~7 ms at 640 x 360. GPU frame and step cost need the laptop.

### Handoff and look in game
- The young cloud (3.15.2's) keeps the strike while its ball is there (the ball is the fire body, which only the young
  cloud draws), then crossfades to the grid over 1 s once the model's ball is gone and its gas no longer glows
  (`GridProbe.keep`/`handoff`). Only grids the march takes (the nearest 32) hand the cloud over; a grid that falls
  behind its clock by over 0.5 s hands it back.
- The grid carries matter in the cloud model's own air (`CloudModel.air`), so the matter and the model's thermal drift
  together (sandbox missile, standard air: matter centroid 22.0 m downwind at 4 s, thermal centre 21.9 m). The grid's
  cloud fills the thermal's sphere (radius 26 m at 4 s), so after the handoff it reads larger than the young cloud's
  cap.
- presentation: billows. The march multiplies the grid's smooth matter by flow noise anchored to the grid's own cell
  (two octaves, features 4 c and c, faded below the pixel footprint), riding with the thermal's translation and, near
  the cap, its rise; two phases restart in turn (period 3 s + age / 2) and crossfade. Nothing is stored or advected.

### Known limits of the port
The GPU stores fp16 between passes and rounds stochastically on every pass, the CPU reference once a step (both
unbiased); deposit and coarsening do not renormalise around solid cells (coarsening can write into a solid coarse cell,
which the next pass clears without counting); a coarse cell takes the block at its centre; the flag readback stalls each
step; the local wind box's high faces use the unprojected wind on the GPU; the march loops over every drawn grid per
sample with no per-ray list (a raid's frame cost is unbounded: laptop check); the temporal history is shared between
camera feeds; the local wind box is read from blocks on the render thread (131k reads per strike); the burst raid (one
shared grid) is not ported: a raid in game runs one grid per strike. A grid that falls behind its clock fast-forwards at
a coarser level and stays coarse (on llvmpipe at full world rate a missile's grid reached 16 m cells by 6 s, against 2 m
when stepped with the frames). The march reads one hardware trilinear inside a brick and eight fetches within half a
cell of a brick face (a clamped read there drew the step between two bricks as a line when the eye stood by a face).
