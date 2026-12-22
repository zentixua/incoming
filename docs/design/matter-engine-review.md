# Matter engine: independent design review

Status: review of `matter-engine.md` as of 22.12.2026. The reviewer did not take part in the design. Evidence is of three kinds,
marked in each finding: **measured** (a script in `tools/matter_lab/review/`, run on llvmpipe with the lab's own shaders),
**arithmetic**, **read** (a file of this repository). GPU times are arithmetic everywhere; nothing here ran on the laptop.

## Verdict
**The method is right; the probe should not start on the design as written.** Gas moved by a solved flow is the only one
of the tried methods that gives walls, pits and a rooted column from one law, and the lab shows that. No other method
meets the goals better (last section). But the design claims several properties it does not have, and its probe would
fail on them, or pass without testing them:

1. transport is not exact at any step length (B1);
2. a cell-step costs 3.5 times the estimate (B2);
3. the level steps do not fit into each other, and nothing repairs the flow at a level edge (B3);
4. one pressure cycle leaves half of the error in a town (B4);
5. sources put dust into closed rooms (B5);
6. confinement drives a permanent storm in still air (B6);
7. the march repeats a scheme this mod has already rejected for near dust (B7).

Each has a known fix, and none changes the idea. With B1-B7 written into the design, the probe can start. S1-S9 need an
answer before parts are given out in parallel.

| Question of the brief | Answer |
|---|---|
| Mass and pressure at level edges | good in open air, up to 17 % of a cell's matter a step where a house crosses the edge: B3 |
| Large steps near walls | exact to CFL 2, wrong from about 5: B1 |
| One V-cycle in bricks, town-wide | bricks are not the problem, thin walls are: B4 |
| Budget in a 300-strike raid | a dense raid fits, a spread one falls to 8 m cells and coarser: S1 |
| Brick latency in the first second | the bricks are cheap, reading the blocks is not: S3 |
| Cost estimate | 424 reads a cell-step, not 120: B2 |
| Near look at 25 m | smooth balls without detail; everything depends on the untested noise: B7 |
| Old smoke | totals hold; the flow does not calm, the structure goes: B6, S7 |
| Late join | affordable for one cloud, not for a spread raid; 256 events at most: S4 |
| Wide haze over hills | piles up ×15 in 30 s without pressure: S2 |
| March cost and grain | over the raid's budget at the assumed rates: B2, B7 |
| GL state | workable, with a list to write down: S8 |

## Blocks the probe

### B1. Matter transport is neither exact nor stable "at any step length"
**Claim:** sections 2 and 4.2. **Measured** (`big_step.py`): uniform matter in a flow without divergence round houses must stay
at 1.

| Step | CFL | Least | Most | Cells off by > 10 % |
|---|---|---|---|---|
| 0.05-0.1 s | 1-2 | 0.998 | 1.002 | 0 |
| 0.25 s | 4.9 | 0.27 | 1.81 | 0.5 % |
| 0.5 s | 9.8 | 0 | 5.1 | 12 % |
| 1 s | 19.6 | 0 | 8.9 | 40 % |

- A blob that passes the houses in 2 s keeps its total at 0.05 s steps, gains 0.4 % at 0.25 s and 2.5 % at 1 s, with a peak of
  ×9.3 where 1.0 is the limit.
- Two causes. The lab's flux walk stops after five cells. With a walk of 64 cells the result is still wrong (peak ×11.7, total
  +9.9 %), because the split's intermediate air mass turns negative (down to -6.5) and is clamped at 0.05, which creates
  matter. The limit is therefore the flow's deformation in one step, not the CFL number.
- Live play is near the limit too (`first_second.py`): a small strike in 0.5 m cells at 1/20 s reaches CFL 3.5, and 1-5 cells a step are
  under the clamp from 0.4 s on. The error is small there. At a catch-up's long steps it is not.

**Fix.** State the real rule: a level's step keeps the least intermediate air mass ≥ 0.2, measured on the GPU, which here means CFL ≤ 2.
Level 0 takes two sub-steps while a strike is younger than about 1.5 s. A catch-up uses coarse cells at CFL ≤ 2, never long
steps at fine cells. Clamped cells are counted, and gate 5 requires zero. "No sub-steps in a raid" leaves section 2.

### B2. The cost is 3.5 times the estimate, and the march is not in it
**Measured** (`count_reads.py`, a counter around every fetch, a strike at CFL 1.3):

| Pass | Reads a cell-step |
|---|---|
| Velocity (three MacCormack passes) | 97 |
| Matter (three axes) | 94 |
| Pressure, one V-cycle | 141 |
| Curl and forces | 71 |
| Sources, divergence, projection | 22 |
| **Total** | **424** (design: about 120) |

**Arithmetic.** 1.5 M cells × 12 steps × 424 = 7.6·10⁹ reads a second, or 1.27·10⁸ a frame at 60 fps. That is 1.3 ms at 10¹¹ reads/s
and 5.3 ms at the 2.4·10¹⁰ that `smoke-options.md` section 2 assumed as this laptop's effective rate (the design has 0.4 and 1.5 ms). Two cycles
a step (B4) add a third. Advected detail and dust colour are not counted: they are more channels to move.

The march has no estimate at all. At half of 2560 × 1600 there are 1.02 M rays. A sample of section 6 needs about eight reads: index, matter,
light, colour, two texture coordinates, two noise phases. Inside a raid's haze at 96 samples a ray that is 7.9·10⁸ reads:
33 ms at 2.4·10¹⁰, 8 ms at 10¹¹. The raid's goal is 8 ms for the whole engine.

**Fix.**
- Write the budget as reads and bytes a frame for solver, light, march and resolve, and make those counters a probe gate. They
  need no laptop.
- Solver: keep a workgroup's cells in shared memory (8³ cells with an apron of two at 16 B are 28 KB, inside GL 4.3's guaranteed 32 KB;
  16³ are 128 KB and are not). Run each red-black half-sweep on its half only. Read each curl neighbour once. Take
  MacCormack only on levels 0-2. About 200 reads looks reachable (est.).
- March: a hard cap on samples, step growth with distance, 2 × 2 interleave under the budget. `smoke-options.md` section 2 already has these numbers.

### B3. The levels' steps do not nest, and the flow at an edge is not repaired
**Arithmetic.** Level 3 steps 1/10 s and level 4 steps 1/4 s: 2.5 fine steps in a coarse one. The two only meet every
0.5 s, so "the finer ones fill the time" and "flux of the fine side counted into the coarse cell" cannot be done at the end of
a coarse step.

**Measured** (`edge.py`, 2D, exact pressure on both levels, so this is the scheme's own error):

| Case | Largest speed mismatch at the edge | Matter gained or lost by the worst coarse cell in 0.1 s |
|---|---|---|
| Wind; a blast in the middle of the fine patch | 0.02 m/s | 0 % |
| A blast 12 m from the edge | 0.16 m/s | 1 % |
| Two blasts, one on each side | 0.33 m/s | 2 % |
| A blast beside a house that crosses the edge | 1.2 m/s | 6 % |
| Wind on a house that crosses the edge | 3.4 m/s | 17 % |

- Two strikes across an edge are fine. A house across an edge is not: the levels see different openings, and the error repeats
  every step at the same cells, so it draws a spot at the wall.
- "Averages upward" plus counted flux conserves matter. It does not make the coarse flow divergence-free again, and
  the coarse flow then moves uniform matter into a pile.

**Fix.**
- Steps of 1/20, 1/10, 1/5 s (or 1/20, 1/10, 1/5, 2/5): each level exactly twice the finer one, or the same.
- After the averages go up, put the flux mismatch into the coarse faces and solve the coarse pressure once more for it: the
  synchronisation of Almgren et al. 1998. In the script it removes the mismatch completely.
- The openness of a coarse face at an edge is the mean of the fine faces under it, not a second reading of the blocks.
- Never end a fine patch within two coarse cells of a building: grow it to the building's far side.
- The probe includes a scene with a house on a level edge, wind on it, 60 s.

### B4. One V-cycle a step is enough in open air, not in a town
**Measured** (`vcycle.py`, a blast at the centre, divergence left):

| Scene | 1 cycle | 2 | 3 | 4 |
|---|---|---|---|---|
| Open air, 256 × 128 × 256 | 11 % | 1 % | 0.1 % | 0.1 % |
| Town of hollow houses, same box | 52 % | 16 % | 5 % | 2 % |

- Stopping at one cell a brick is as good as the full solver, so a town-wide region is not a problem in itself. That holds only if neighbour
  bricks exchange their edge cells on **every** multigrid level and half-sweep. "Inside each level's bricks" can be read as
  frozen edges; the text must say which.
- The town's loss comes from one-block walls. On the coarser grids a wall between two merged cells disappears, so the
  correction leaks through it.
- In a live strike in the town with a warm start, one cycle leaves up to 5.4 1/s of divergence: 27 % of a cell's matter in a
  0.05 s step. Two cycles leave 7 %, four leave 4 %.

**Fix.** One cycle for bricks without blocks. Two, with extra sweeps at cells that touch a closed face, for bricks with blocks; budget it (B2).
If gate 2's piling limit still fails, use coarse cells that keep the sides of a wall apart. Gate the divergence itself: 99.9 % of cells with
matter under 0.2 1/s.

### B5. Sources ignore walls: the closed house is dustier than the open one
**Claim:** section 8, the closed house "does not grow after the wave". That is true but hides the failure. **Measured** (the lab's own `house.py`): at 0.5 s
the closed house holds 0.035 1/m and the open one 0.022; at 14 s 0.033 against a street of 0.042. Gate 2 allows 1 % of outside.

The cause is `src.csh`: the wave lifts dust from every cell that stands on a surface, inside rooms and on roofs alike.
With the wave source off, both houses stay at 0 (`closed_house.py`). The transport is not at fault.

The same text's pit and street numbers hold only later: at 3 s the street has 0.20, as much as the pit's 0.22.

**Fix.** A source writes only where its cause reaches: into cells connected by open faces to the source's own air. A flood fill
within the source's reach does it, the same data as "air connected with the outside" in section 5. The ball source needs it too: its shader has no
wall test either, so a strike beside a wall would fill the room behind it. State it in section 1's contract of a source and in `Matter.emit`.

### B6. Vorticity confinement never lets the air calm down
**Measured** (`old_smoke.py`, `late_wind.py`): one missile cloud in still air, 8 m cells, the lab's confinement of 0.25.

| | 30 s | 60 s | 120 s | 150 s | 600 s |
|---|---|---|---|---|---|
| Mean speed in the box, m/s, confinement 0.25 | 2.1 | 4.1 | 8.4 | 8.4 | |
| Same, confinement 0 | 2.3 | 1.2 | 0.8 | 0.8 | |
| Largest speed, m/s, confinement 0.25 (larger box) | 18 | 13 | 16 | | 17 |

- The force is proportional to the vortex itself, so it feeds what it makes, with no limit in time. The whole box becomes an 8 m/s storm that stirs the smoke
  after the heat is gone. Switching stable air off changes nothing.
- It spoils old smoke, makes "calm bricks" (section 4) impossible, and amplifies differences between players.

**Fix.** No confinement by default. If the probe's near view needs it, tie it to the source's own turbulence: a budget of energy that
the source gives and that decays with the cloud's turnover time. Gate: with no wind, speed where matter is < 1 m/s at 5 minutes.

### B7. The near picture repeats a rejected scheme, and its look is untested
- **Read.** Section 6 marches all matter at half resolution with accumulation "as today's pall". `PallPass` (`VOLUME_FAR`) records why
  the pall does not do this near the eye: the dust a player stands in, drawn by half-resolution rays with screen history, showed a
  burned-in lattice, rims round blocks and half-second trails behind trees. It uses a screen-aligned near volume to 256 m instead.
  Gate 1 (25 m, inside the dust) is exactly that case.
- **Arithmetic.** The pall's history finds its past by the camera's motion. Smoke at 30 m/s and 25 m away moves about 23 pixels a frame at 2560 × 1600,
  so a history weight of 0.9 smears it or is rejected and shows grain.
- **Measured** (`near.py`, picture below). One cell of 1 m is 46 pixels at 25 m. Without added detail the cloud is a few smooth balls: the "soap" and
  "stacked balls" of the #964 probe, which scored 4-6 of 10. So the near gate depends on advected noise, which the
  lab does not have.
- **Measured** (`resolution.py`). The median shear where the matter is at 1.25 m cells is 7.5 1/s at 2 s and 3.8 1/s at 9 s. Carried texture coordinates
  are stretched several times within half a second, so the two phases must renew every 0.3-0.5 s in a young cloud. That reads as boiling, and the blend of two phases loses
  contrast in the middle of each cycle.

![1 m cells from 25 m, at 2 s and 4 s, no detail below the cell](matter-engine-review/near-1m-cells.jpg)

**Fix.**
- Near matter in the screen-aligned volume the pall has, rays beyond it, one shared boundary.
- History follows the smoke: store the opacity-weighted depth and the gas velocity there, and find the past by both.
- Try the detail in the lab **before** any mod code; it is cheap there. Renew the phases by accumulated stretch, not by a clock, in
  three phases, with contrast restored after the blend. If it boils, the fallback is a 0.5 m level within 30 m of a young strike.
- Judge gate 1 on moving clips, never on stills.

## Must be answered before parallel work

### S1. A raid spread over the map runs out of cells long before it looks good
**Arithmetic** (`budget.py`, 300 clouds of 60 × 100 m over 3 × 3 km, millions of cells):

| Cell | 16³ bricks, matter only | With one ring of air | 8³ bricks, matter only | With one ring |
|---|---|---|---|---|
| 2 m | 31 | 105 | 16 | 42 |
| 4 m | 7.5 | 26 | 3.9 | 13 |
| 8 m | 1.6 | 5.5 | 0.9 | 3.2 |
| 16 m | 0.6 | 1.7 | 0.2 | 0.7 |

- MEDIUM's 1.5 M is 5000 cells a strike, 1.2 bricks of 16³. A 60 m cloud ends in 8-16 m cells, 4-8 across: the cubes and soap
  of the first smoke grid (#350). The gate "no strike without smoke" passes with that picture.
- A dense raid is fine: 400 × 120 × 400 m at 2.5 m cells is 1.2 M.
- The rule "a cell under half a pixel" does not help: half a pixel is 0.2 m at 500 m and 0.9 m at 2 km.
- What the player sees when the budget runs out: every new strike lowers the detail of older ones on the same screen, one brick at a
  time, so clouds go soft in squares.

**Fix.** Bricks of 8³. A far rule in pixels a player can use: a cell of about 4 pixels (3.5 m at 1 km, 7 m at 2 km), detail from noise. Air
round a cloud solved one level coarser than its matter. Whole clouds change level, not bricks, with a fade over a second.
A floor: no cloud on screen has fewer than 8 cells across; past that the oldest thin ones leave first. Add gates: the spread raid, and
the share of on-screen matter at the level it asked for.

### S2. "Calm bricks take the wind" brings back the pile-up of the first grid probe
**Measured** (`hill.py`): 32 m of haze, a 48 m ridge, wind 6 m/s, 16 m cells. With the wind simply stopped at closed faces the densest cell is
×15 at 30 s, ×29 at 60 s and ×47 at 120 s. With one projected flow it stays ×1.0. This is the failure that ended #963, moved from houses to hills.
"Slope flow" (section 11) does not cure it unless it is divergence-free.

**Fix.** A calm brick takes a **projected** wind: solve the wind over the terrain once when its bricks appear, again when blocks or the wind
change, and keep it. It costs almost nothing a step. Cells for the haze follow the ground: a 32 m haze is two cells of 16 m, and ground
that rises 1:4 climbs a whole cell between neighbours, so flat-lying haze shows steps. Use layers above the ground height or 4-8 m cells vertically. A
haze of 10 km radius in 64 m columns with one brick of 16 cells each is 1.2 M cells, most of MEDIUM, before any strike.

### S3. Reading the blocks is the real first-second cost
- **Read.** `OpenAir`: a fresh window of 216 sections took 349 ms in one frame with cold code, so the mod now reads 12 sections a frame. 1.5 M cells at 1 m are 366
  sections: 30 frames at that rate. The design gives no budget, thread or order for this.
- **Arithmetic.** Coarse levels are worse. One brick of 8 m cells spans 512 sections, and by section 5 each needs its block lines and a connectivity
  fill.
- The brick allocation itself is safe: the wave front moves up to about 90 m/s in the lab's source, 4.5 m in three frames, under one brick of 1 m
  cells.

**Fix.** Snapshot sections on the client thread, build openness on a worker, and pool it a level up from the finer one, never from
blocks again. The target of a strike in flight is known seconds ahead: read there before the hit, and only the broken blocks after it. Allocate
from the source's known reach, not from a GPU readback. Until a brick is read it uses the height map. Budget: ≤ 0.5 ms a frame of
client thread, nearest first.

### S4. Late join and catch-up
- **Arithmetic.** 10⁸ cell-steps × 424 reads are 4.2·10¹⁰: 0.4-1.8 s of GPU for one cloud, so 2-7 s of play at a quarter of
  each frame. A dense raid shares its cells and costs about the same. A spread raid costs 200-300 times that.
- **Read.** `S2C.StrikeClouds.MAX` is 256 and the oldest leave first. A joiner of a 300-strike raid does not get all of it, so "that is all the engine
  needs" does not hold.
- **Read.** The past is replayed against today's blocks: a wall broken last lets the first strike's dust in.
- **Read.** `time.md` 8.3 rule 7: a night everyone slept through ages the air by its hours at once. The design has no such call. Nor does it say how the
  engine follows `/tick freeze`, `/tick rate`, pause and Flashback speed (rule 9).

**Fix.** Order the catch-up by what is on screen, with a fixed GPU share, and fade a cloud in only when it has caught up. Clouds older than a few minutes start from a
stored late state (width, height, mass by weapon and age, drifted by the wind), which old smoke has forgotten by then (S7). Raise the cap or keep one merged record for a burst. Steps run on the
motion age; a counted jump clears or ages the grid. Accept today's blocks and write it down as a limit.

### S5. The cell size changes the cloud more than the gates allow
**Measured** (`resolution.py`, the same missile at 9 s):

| Cell, step | Top | Centre of the lifted matter | Width | Side optical depth |
|---|---|---|---|---|
| 1.25 m, 0.05 s | 101 m | 74 m | 69 m | 24 |
| 2.5 m, 0.1 s | 116 m (+15 %) | 89 m (+22 %) | 60 m (-13 %) | 46 (×1.9) |
| 5 m, 0.25 s | 122 m (+22 %) | 90 m (+22 %) | 60 m (-13 %) | 32 (×1.3) |

Gate 3 asks for 10 % and gate 5 for 15 %. The likely cause: coarse cells mix in less air, so the cloud rises faster (the step differs too, as
the design's levels do). A budget-coarsened strike, a joiner's cloud and a
neighbour's cloud at another quality setting would differ by this much. Removing confinement does not help (at 2.5 and 5 m the centre stays at 88-89 m).

**Fix.** Mixing below the cell belongs to the solver from the first second, not only for "old, calm matter": an eddy viscosity and diffusivity
by cell size and strain (Smagorinsky), tuned in the lab until 1.25, 2.5 and 5 m agree on height and width within 10 %.
Then compare the height with `CloudModel`'s published law. This is lab work and should come before the probe's far gate.

### S6. The eye must not decide what exists
Section 3 keeps matter among blocks at 1 m within 48 m of the eye, and section 5 gives a room its own **empty** air when 1 m cells
come. So a player who walks up to an open house in dust finds clean rooms, one who stood there sees them full, and one who leaves and comes back finds them clean again.
Matter in a room also has nowhere to go when its brick coarsens, since the coarse cell counts outside air only. This breaks "players see about
the same" and gate 5's totals.

**Fix.** Rooms near matter are 1 m cells for everyone, by blocks and matter. The eye only chooses what is drawn. If the budget forbids it, a coarse cell
keeps a second value for enclosed air, filled through its openings at a simple exchange rate, and the 1 m cells start from it.

### S7. Old smoke: matter holds, structure does not
**Measured** (`old_smoke.py`): soot total within 0.3 % over 10 minutes, a real strength of the scheme. Cell-to-cell structure falls from 8.5 % at 30 s to 1.4 % at 4 minutes,
even with B6's storm stirring it, so an old cloud is a smooth blob. "Random eddies below the cell" must make all of its look, and they are neither written nor tested.

**Fix.** Specify the eddies (size, speed, life, divergence-free, by world place and time) and run 10 minutes with a sheared wind in the lab. Compare
stills at 1, 3 and 10 minutes with footage.

### S8. Other mods and GL state
**Read** where a rule is named; the rest is from the GL specification and must be checked in game.
- Compute programs do not go through `ShaderInstance`, so Veil's parser and its traps (`client-glsl.md`) do not apply, but nothing sets
  their uniforms or restores state either.
- Save and restore, beyond texture units: image units, indexed storage-buffer bindings, the current program, sampler objects on our units. Shader packs under Iris use images
  and storage buffers of their own.
- Minecraft caches texture bindings and the active unit in `GlStateManager`. A raw bind must go through it or be put back, as `PallPass` does for its 3D textures.
- Barriers: image writes read by `texelFetch` need the texture-fetch barrier, not only the image one.
- The game asks for a 3.2 context. Check `GL.getCapabilities().OpenGL43` at run time and log it; do not infer it from the card.
- Camera feeds (`client-views.md`) keep up to four histories and may start in the middle of a frame. The solver must step once a
  frame before any view.

**Fix.** Put this list into section 6, and add one probe run each with Iris and a pack that uses images, and with a camera feed.

### S9. Things the design does not mention
- **Moving craft.** Sable craft are not in the world's blocks at their place, so smoke will pass through an Aeronautics ship. Decide:
  a solid box of moving faces, or a written limit.
- **What gas passes.** Leaves, fences, panes, trapdoors, water, lava. With leaves closed a forest is a wall; `OpenAir` lets leaves pass.
- **Interpolation between steps.** A plain blend of two states shows two fronts: at 35 m/s a front moves 1.75 m in 0.05 s, which is 3.5
  cells of 0.5 m. Read both states along the stored velocity.
- **Rain and water:** wash-out, and dust falling on water.
- **Weak hardware.** No GL 4.3 means no smoke at all. It is a clear choice, but a player-visible one: list it for Artem.

## Minor
- Memory: velocity ×4, matter ×2, vorticity, openness, pressure and its helpers are about 80 B a cell in the lab, 114 B with a 16³ brick's
  apron (×1.42), against 64 B in the design. Sharing scratch textures between levels gets most of it back.
- "Matter and heat constant to 0.1 %" is right for heat (117 514 to 117 316) and soot. Dust and coarse dust change with source and settling, so
  the lab does not yet separate settled from lost. Keep a ledger of settled matter.
- Buoyancy as "distance from stable air" is non-zero wherever air has risen, so "no heat" is never exactly true. Give the calm test a threshold.
- Gate 2's "upwind face ≤ 2× the free stream" is loose for a solver that should hold the free stream: measure it with uniform haze, where the right answer is 1.
- Gate 4's GPU time needs the laptop; make its counters (reads, bytes, cell-steps) the cloud gate.
- Extinctions and source strengths in the lab are guesses. The first look comparison should use the numbers of `CloudModel` and `GroundDust`.
- The nuclear mushroom fits the levels: at 32-64 m cells a cap of some kilometres is 50-100 cells across. S5 applies to it fully: its height must
  come out of the solver or be corrected to the published one.

## Would another method do better?
| Method | Why not |
|---|---|
| Better prescribed flows (#963, #964, #965) | the walls and the pile-up are properties of a flow without pressure; S2 shows it again |
| Baked simulations by weapon and age | the best near look for the money, but it knows no blocks, no neighbouring strike and no wind: three of the goals. Useful as a source for the first seconds and as S4's late states |
| Smoke as particles in a solved flow | sharp near detail, but it needs the same solver, and density from particles gives the grain and lumps already rejected |
| Lattice Boltzmann | simple and local, but its step is tied to the cell and to the top speed: many sub-steps at 0.5-1 m, and 19 or more values a cell |

A solved flow on sparse levels stays the choice.

## Order I would take
1. In the lab, before mod code: B1 (step rule), B4 (two cycles at blocks), B5 (source reach), B6 (no confinement), S5 (mixing below the cell), B7 (advected detail on a moving clip).
   Stop here if the 25 m clip does not beat 3.15.2: this is the design's largest open risk, and the lab can answer it.
2. On paper: B2 (budget in reads and bytes), B3 (steps, synchronisation, openness at edges), S6 (who decides cells).
3. The probe in the game, with the added scenes: a house on a level edge, haze over a ridge, a spread raid, a 5-minute calm.
4. Parallel parts only after S1-S9 have an answer in the design.
