# Matter engine: smoke, dust and haze as one moving gas

Status: design, 22.12.2026, for an independent review and then the core probe (section 9). The goals are the
agreement approved by Artem (https://claude.ai/artifact/8a7h2An1cXzjvkTBA58SSF); this document says how they are met.
Prototype of the solver outside the game: `tools/matter_lab`.

## 1. The idea
Smoke has the shapes of the air that carries it. So the engine moves the air, not the shapes: it solves the flow of the
gas around the matter (heat rises, pressure pushes it round blocks, wind carries it), and the matter goes where the gas
goes. A cap, a column rooted in the ground, billows, dust flowing round a house and into a pit are results. Nothing in the
engine draws a cap or a stem.

A source (weapon, fire, blast wave) only puts matter, heat, gas and momentum somewhere for some time.

## 2. Why this method
| Method | What it gave | Verdict |
|---|---|---|
| Closed-form shapes (3.15.2) | parts with seams; cost grows with overlapping clouds; walls only as a mask | the shapes are the problem |
| Puffs moved by a prescribed vortex (#964) | stacked balls, narrow waist, flat dust disc; blocks unknown | every missing feature needs one more rule |
| Matter in cells moved by a prescribed flow (#963, #965) | no soap; but piles ×3.6-18 at walls, 7-9 sub-steps in a raid, wrong after a fast catch-up | the flow does not know pressure; explicit transport is bound by the fastest cell |
| **Matter in cells moved by a solved flow** (chosen) | lab, section 8: cap, column, billows and flow round houses appear by themselves | the three failures above have direct causes, each removed below |

What removes each failure:
- **Walls.** Pressure makes the flow divergence-free against closed faces, so air goes round a wall and matter does not
  pile without bound.
- **Raid cost.** Both transports are stable at any step (semi-Lagrangian velocity; flux-form semi-Lagrangian matter), so
  there are no sub-steps, and the number of cells has a hard budget.
- **Catch-up.** A late joiner's past runs in long steps on coarser cells, which these transports allow.
- **Soap at range** came from cells sized by the distance to the eye while the matter was small. Here the cell follows
  the matter's own scale; the eye may only coarsen it below what a pixel shows.

This is how the published real-time tools work: a grid gas solver on sparse blocks (Stam 1999; Fedkiw, Stam and Jensen
2001; NVIDIA Flow and Dunn, GDC 2015: sparse bricks with latency-resistant allocation), two-way nested grids as in weather
models (WRF), one lit ray march over the result (Hillaire 2015; Schneider, Nubis 2015-2023).

## 3. The state
World-aligned cells in bricks of 16³, kept only where matter or stirred air is. Levels:

| Level | 0 | 1 | 2 | 3 | 4 | 5 | 6 | 7 |
|---|---|---|---|---|---|---|---|---|
| Cell, m (across × up) | 0.5 | 1 | 2 | 4 | 8 | 16 × 8 | 32 × 8 | 64 × 16 |

Per cell: velocity on the three low faces; soot, fine dust, coarse dust as extinction (1/m); buoyancy (m/s²); pressure
kept between steps; openness of the faces and air share (blocks). Water mist and dust colour: section 6.

**One matter, nested levels.** Where level L exists, level L+1 exists too and holds its average (two-way nesting). So:
- every place has one truth, its finest level; the coarser copies are the same matter seen from further away;
- dropping a fine brick changes nothing: its average already lives on below it. Adding one splits the coarse cells
  conservatively, by the open share of each;
- a renderer reads one level per sample, never a sum of overlapping clouds: a hundred overlapping strikes cost what one
  dense cloud costs;
- two strikes in one place stir the same air.

**Which level.** A source asks for cells of about a tenth of its radius. A brick is dropped to the next level when its
matter has no structure left at its scale (measured difference from its average) or when its cell is under half a pixel.
Within about 48 m of the eye, matter among blocks is kept at 1 m so walls and doors hold where the player can see them.
When the budget is full, the bricks with the smallest value on screen coarsen first. The budget is a number of cells, so
the memory and the time of a step have a ceiling whatever the raid.

## 4. One step
Per level with its own step (0.5-1 m 1/20 s, 2-4 m 1/10 s, 8 m and up 1/4 s), coarse first, the finer ones filling the time
with their boundary values from the coarse level; then averages go back up. A frame does a fixed share of the work, and
the picture is interpolated between steps, so the frame rate neither changes the physics nor sees a spike.

1. **Velocity along itself:** semi-Lagrangian with the MacCormack correction, clamped (Selle et al. 2008).
2. **Matter and heat:** flux-form semi-Lagrangian, one axis at a time (Lin and Rood 1996), van Leer slopes, each pass
   dividing by the air mass left by the passes before it, so uniform matter stays uniform. A flux stops at a closed face.
   Total matter is exact at any step length, never negative. Rounding to half floats is stochastic: plain rounding lost
   2 % a second in the lab.
3. **Sources** add matter, heat, gas volume and momentum.
4. **Forces:** buoyancy of heat, weight of dust, stable air (the rise stops at its height), vorticity confinement at a
   low strength, relaxation toward the world wind far from matter, and random eddies below the cell for old, calm matter
   (seeded by place and time, so equal for all players).
5. **Pressure:** multigrid inside each level's bricks (16-8-4-2-1), one V-cycle a step from the last step's pressure;
   closed faces have no flow, the outer edge takes the coarse level's pressure.
6. **Settling:** coarse dust falls at its Stokes speed, lies down on upper faces and leaves the air.

Calm bricks (no heat, no source, no blocks) skip the pressure and take the wind.

## 5. Blocks
Openness of each cell face is the share of block lines between two cell centres that gas can pass; a one-block wall
closes a cell of any size. A closed room is not air of a coarse cell: only air connected with the cell's outside counts, and a room
appears with its own (empty) air when 1 m cells come. A broken wall or a dug pit changes the openness, and the next step
flows through it. Distant terrain without blocks gives the ground height. Doors need no rule: a door is a face.

## 6. The picture
- **March** at half resolution: a sample reads the finest level whose cell is not under the pixel's footprint; empty
  bricks are skipped; steps follow the cell. Temporal accumulation as today's pall, with every random choice per sample.
- **Detail below the cell:** noise carried by the flow (texture coordinates moved with the gas, two phases renewed in
  turn: Max and Becker 1995; Neyret 2003), its strength by the flow's own shear, so calm haze stays smooth. It only
  redistributes matter inside a cell.
- **Light:** the sun's optical depth and the sky's openness are swept on a grid of two cells when the matter moves, not
  per pixel; multiple scattering by octaves (Wrenninge 2013); fireballs, fires and flashes as lights inside the matter. Colour
  belongs to the matter: soot dark, dust the colour of its ground (dust carries its colour as two low-resolution channels).
- **Shadow on the world** from the same sun depth.
- **Fireball and flash** stay separate; the smoke is there under them from the first frame and shows as they cool.
- **While the mushroom is still old,** the march is cut at the mushroom's depth: matter in front, mushroom, matter behind.
- Runs where the pall's pass runs today, so vanilla and Iris packs get the same picture; camera feeds march the same
  state again.

## 7. All players, late join, replay
The server already sends events with seed, place and time; that is all the engine needs, and nothing new is simulated on
the server. The same events, wind and blocks give nearly the same picture; it is not equal bit for bit and need not be. A
joiner or a replay seek runs the past of the live events in long steps on coarser cells, then refines: about 10⁸ cell-steps
for ten minutes of a cloud. An event out of range is caught up in the same way when the player comes near.

## 8. What the lab shows (22.12)
llvmpipe, 1.0-1.25 m cells, no noise added, guessed source numbers:
- a missile-sized push at the ground makes a dome, then lobes, then a cap on a column that stands on the ground, with
  the low dust running out as a ring;
- matter and heat totals stay constant to 0.1 % over 9 s (only heat spent on stable air and dust settled change);
- 50 kg beside two houses with a pit: dust climbs over and round the houses, stays in the pit longest (0.15-0.23 1/m
  against 0.03-0.07 outside), and does not grow in the closed house after the wave.

Not shown yet, so tested by the probe: nested levels, old smoke at coarse cells, near detail, real GPU time.

**Cost, estimate.** About 120 texture reads a cell-step. 1.5 M cells at a mean 12 steps a second are 2.2·10⁹ reads a
second: 0.4 ms of a 60 fps frame at 10¹¹ reads/s, 1.5 ms at a quarter of that. Memory about 64 B a cell with aprons.

| Quality | Cells | Memory | Goal for the whole engine, RTX 4060 laptop 2560 × 1600 |
|---|---|---|---|
| LOW | 0.5 M | 32 MB | |
| MEDIUM | 1.5 M | 96 MB | one strike ≤ 2.5 ms, 300-strike raid ≤ 8 ms |
| HIGH | 3 M | 190 MB | |

Needs OpenGL 4.3 with compute. Without it, or with `effects_quality` OFF, there is no engine matter; fire, flash and
debris stay. No second drawer is kept for that case.

## 9. Core probe: goes on only if all pass
In the game, behind a developer switch, one missile and a Grad raid with the sources as they are:
1. **Near** (25 m, inside the dust): no grain, squares or soap; blind plausibility against footage ≥ 7 of 10 and above both
   3.15.2 and #964 in the same scenes.
2. **Blocks:** closed house stays empty (≤ 1 % of outside), an open one fills and clears, a pit holds dust, a wall broken
   in dust lets it in within a second; upwind face ≤ 2× the free stream after the first 2 s.
3. **Far** (Grad at 500 m, missile at 1 and 3 km): width and height within 10 % of the same strike at fine cells; no visible
   step when a level changes.
4. **Raid** of 300: cells under budget by construction, no strike without smoke, client thread ≤ 1 ms; GPU time on the
   laptop within the table.
5. **Time:** totals conserved to 1 % over 10 minutes and across level changes; a late joiner's cloud has its height, width and
   place within 15 %.

If near or blocks fail with this method, the engine stops and the design returns here.

## 10. Order and parts
`client/matter/` (engine: `grid`, `solve`, `blocks`, `render`; knows no weapon) and `client/matter/source/` (laws). One
call in: `Matter.emit(source)`.

1. Probe: brick pool and nested levels, solver, march.
2. In parallel: blocks; sources; light and detail; levels 5-7 with the nuclear haze blanket.
3. Everything of the inventory's first step moves (`reports/volume-engine/old-models-inventory.md` in the project files):
   strikes, ground dust, collapse, ejecta, condensation, water blasts, launches, trails, fires, puffs, wisps, nuclear dust
   wave, fire-zone haze, breach streaks, flash wisps. Trails and wisps thinner than a cell are the one doubtful case: they enter as
   matter and are drawn by a line of their own only if the probe proves a cell cannot show them.
4. Old models, their shaders, tests and tools go. The mushroom, firestorm and Wilson shell follow as the next step.

## 11. Known risks
| Risk | Answer |
|---|---|
| Few cells across a small cloud | level 0 for Grad and debris; advected detail; the gate is the blind comparison |
| Flow at the edge between levels (matter lost or doubled) | averages upward every step; flux of the fine side counted into the coarse cell; gate 5 |
| Numerical smoothing of old smoke | matter only moves to a coarser cell when it has no structure left; eddies below the cell keep it uneven |
| Flat wide haze in 64 × 16 m cells: slow pressure | wide haze is calm: wind and slope flow only; pressure where heat or blocks are |
| Other mods' GL state, weak drivers | one pass owner that saves and restores bindings; time watchdog lowers the cell budget |
| Chaotic difference between players | sources and seeds shared; small shapes differ, place, size and darkness do not |
