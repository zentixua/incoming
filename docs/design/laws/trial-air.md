# Trial: can the world have one common air?

A measurement, not a decision and not code of the mod. The question: can one model of air (gas, smoke, heat, slow flow, the push of a blast) serve walls, bodies, a fire's breath and the picture, on a server?

**PROVEN** is measured here (the command stands beside it) or published (link). **REASONED** is argument only. **GUESS** is neither. Everything is run with `tools/air_trial/run.sh` (plain Java, no game); times differ by a third from run to run.
Machine: a cloud container, 4 virtual cores of an Intel Xeon at 2.3 GHz, 15 GB, Java 21, no graphics card.

## Verdict
**Yes, one common air, in one form: air with walls round it, cut first at its narrow places and then into cubes of up to 8 m. No, not one grid for everything.**

1. **One state on the server.** A door, a window or a mouth always parts two pieces; what is larger than a cube of 8 m (half a chunk section) is cut by the cubes. Volumes and openings are counted block by block. A piece keeps mass, energy, smoke (and, later, oxygen). Walls, bodies and fires read this one state, and none works
   out gas for itself.
2. **Three laws on its border, no second air:** the front of a blast (its law as today; the charge's heat goes into the common air), the jet of an opening (closed formula, fed by the state), and open ground, which is a boundary with the world's pressure and has no state.
3. **The picture stays a solver of its own** on each player's card, but is told what leaves each opening. It must stop guessing that.
4. **A step is as long as the fastest piece takes to lose a seventh of its air,** at most a tick: some ten steps in the first tick of a blast in a small room, one a tick soon after.

A single fine grid that carries front, rooms and jets at once fails on price and is no more right where it matters: tables 1 to 4. **This is a proof of the form, not yet of a foundation:** the first two points of "What is not proven yet" have to be closed before others build on it.

## Today: the claim checked
"Gas of one blast is worked out in at least three places": **true, and there are more** (PROVEN, by reading): four that answer how much gas is where, and two for the look alone.

| Where | What it works out | How | Its limit |
|---|---|---|---|
| `blast/law/Room` | pressure on walls | spaces and doors, all time steps at once in the tick of the burst | 6000 blocks of air; what is further counts as open |
| `fire/law/Rooms` | smoke to breathe, heat that lights | one hot layer a room, from flames, walls and openings | 6000 blocks; a larger one has no smoke |
| `mod/matter`, `Rooms` and the solver | the smoke that is seen | flow without compression, on the card | 16384 blocks, 12 rooms |
| `mod/matter`, `Release.indoors` | how fast new gas leaves a room | 100 m/s (est.) through what 17 ways along see as open | knows no pressure |
| `blast/client/Room` | how large the fireball may be | nearest wall | the look only |
| `fire/client/Flow` | flames | gas solved in one box on the card | the look only |

They do not hear of each other: a blast's gas gives a fire no smoke, and no gas pushes a body (`Harm` takes the front alone).

**In the cave of this trial both server laws answer "nothing"** (PROVEN, `tools/air_trial/today.sh`): 200 kg in 9000 m³ gives **0 kPa** on the walls where the heat makes 129; a fire there leaves no smoke under the roof. In a cave of 1690 m³ they give 483 kPa (597 by heat alone) and smoke. The cause is the limit of 6000
blocks, not the law: with 20,000 in a copy the same two laws give 133 kPa, in 6.7 ms at once in the tick of the burst, and smoke. So a large cave feels no gas today, **that can be mended today**, and it is no argument for a common air. The arguments are that the parts do not hear of each other, that gas pushes nobody, and that the
picture guesses.

Two things of today's `Room` are better than a bare common air and must be carried over: it parts spaces where the air narrows (the trial had to learn that again), and it caps the pressure of dense charges (`Room.pressure`, by UFC 3-340-02), because gas without air enough does not burn out: 483 kPa and not 597.

## The trial
A cave of 30 x 10 x 30, a side room of 8 x 5 x 8 behind a door of 1 x 2, a mouth of one block and one of 3 x 3 through two blocks of rock. 200 kg of TNT, 15 MJ/kg with its afterburning.

One solver on any mesh (`Flow`): mass, energy and smoke in the pieces, speed in the links; pressure is solved for the end of the step, so a step may be 1 ms or 50. Family: Harlow and Amsden's ICE (1971),
[Kwatra et al. 2009](https://portal.mardi4nfdi.de/wiki/Publication:1025167). Only the mesh differs between the ways, so only the mesh is compared:

| Way | Who does it so |
|---|---|
| graph of rooms and openings | [CFAST](https://nvlpubs.nist.gov/nistpubs/TechnicalNotes/NIST.TN.1889v1.pdf) (fires; Bernoulli at the vents), [CONTAM](https://nvlpubs.nist.gov/nistpubs/TechnicalNotes/NIST.TN.1887r1.pdf) (buildings), "ZAS" in Space Station 13, and in Minecraft [ZAS³](https://github.com/west3436/zas-cubed/wiki/Zones-and-pressure): sealed rooms are zones of up to 102,400 blocks, updated once a second off the server thread, the outdoors is fixed air |
| coarse grid, cubes of 16, 8, 4 | grids with exact open shares of faces; Space Station 14's [Monstermos](https://hackmd.io/@ArtisticRoomba/r1gExUNLxl) joins tiles into large volumes to save work |
| fine near openings, 4 m elsewhere | refined grids |
| fine everywhere, 1 m | tile by tile, as LINDA in Space Station 13 |

**The judges.** (a) Isentropic outflow from a vessel, the method [Oswald (2018)](https://ndia.dtic.mil/wp-content/uploads/2018/intexpsafety/OswaldPaper.pdf) holds against a database of over 100 vented blast tests (average error of the impulse 3 to 4 %, 88 % of tests within 24 %): it uses .61 of the opening where a
cover flies off and .72 to 1 where it is free. (b) A solver of the full gas equations that catches shocks (`Euler`: MUSCL-Hancock, HLLC), at 1 m and .5 m; the two differ by 3 % after a second.

### 1. The cave empties
Pressure over the world's, kPa; smoke gone, kg of 200. PROVEN: `run.sh cave 200 …`, the finest with `euler0.5`.

| Way, and into how many parts a tick may be cut | .1 s | .5 s | 1 s | 2 s | 4 s | side room, at .5 s | smoke gone, 4 s | pieces | ms a tick, mean / worst | memory |
|---|---|---|---|---|---|---|---|---|---|---|
| formula, .61 / .8 / 1 of the opening | 122 / 120 / 118 | 100 / 92 / 84 | 75 / 62 / 49 | 37 / 20 / 8 | 1 / 0 / 0 | | | | | |
| **judge, 1 m** (.5 m) | 122 (122) | 96 (95) | **66 (63)** | **21** | 0 | 103 (99) | 97 | 151,552 (1.2 M) | not for a game | |
| rooms, 10 | 124 | 92 | 63 | 24 | 0 | 94 | 90 | 2 | .00 / .3 | 1 KB |
| cubes of 16, 10 | 123 | 95 | 66 | 26 | 0 | 96 | 71 | 6 | .01 / .1 | 2 KB |
| **cubes of 8, 10** | 124 | 95 | **65** | **24** | 0 | 96 | 75 | 36 | **.07 / .6** | 14 KB |
| cubes of 8, 1 | 124 | 95 | 65 | 25 | 0 | 96 | 60 | 36 | .05 / .2 | 14 KB |
| cubes of 4, 10 | 124 | 96 | 66 | 21 | 0 | 96 | 88 | 210 | .5 / 2.4 | 82 KB |
| fine near openings, 50 | 122 | 84 | 45 | 3 | 0 | 86 | 89 | 1852 | 11 / 66 | .8 MB |
| the same, 4 | 128 | 108 | 88 | 42 | 0 | 108 | 78 | 1852 | 5 / 15 | .8 MB |
| fine, 50 | 122 | 83 | 43 | 2 | 0 | 83 | 99 | 9342 | 63 / 468 | 4 MB |
| the same, 4 | 131 | 109 | 88 | 41 | 0 | 120 | 90 | 9342 | 30 / 92 | 4 MB |

- Rooms and cubes stay within 5 kPa of the judge in the cave, and within the band of the tests. The side room fills a little early in cubes: 50 kPa at .1 s where the judge has 37.
- **Finer is not more right.** A hole one block wide has one cell across at 1 m: it passes a third too much, and with long steps a third too little. A coarse mesh is told what a hole passes (`Mesh.HOLE`, .8 of the opening, the middle of Oswald's band); a fine one would have to find it and cannot at this size.
- Mass, energy with that of motion, and smoke are kept to 1e-13 over 16 s. That is so by construction (what leaves one piece enters the next as one number): it checks the arithmetic, not the physics.

**Wherever it lies.** This cave's openings happen to lie on faces of the cubes. Moved by 1 to 7 blocks along all three axes, with the open ground in the grid, plain cubes **lose the door and the mouth**: a wall with a hole inside a cube is no wall, and the cave is empty in a quarter of a second. Cut at narrow places first (a way up to
7 wide and 4 long, twice as wide past both ends; `Mesh.neck`) the answer depends little on the place. Cubes of 8, all eight places, PROVEN by `run.sh places … 8`:

| Scene | asked | judge | plain cubes | cut at narrow places first |
|---|---|---|---|---|
| the cave, 200 kg | cave, kPa at 1 s | 66 | 3 to 65 | **57 to 65** |
| | side room, kPa at .1 s | 37 | 38 to 211 | 39 to 62 |
| two halls of 24 x 8 x 24, a door of 1 x 2, 20 kg | first / second, kPa at .5 s | 22 / 4 | 10 to 21 / 5 to 16 | **21 / 5** |
| hall of 20 x 10 x 20, a hole of 3 x 3 in the roof, 50 kg | kPa at .25 s | 51 | -20 to 51 | **42 to 51** |
| cave with a mouth of 5 x 5, 50 kg | kPa at .25 s | 19 | -18 to 16 | 13 to 16 |
| **a room of 5 x 3 x 5, a door of 1 x 2, 5 kg** | push, kPa s | 19.4 | 1 to 23 | **17 to 23** |

**The small room sets the step.** With one step a tick it gets 34 kPa s, 75 % too much (the critic's run), for it is empty in .15 s; with steps by how fast it empties (`Flow.empties`) 17 to 23. Walls must be given the push summed over all steps, not one look a tick.

**Smoke is only roughly right.** By 4 s the cave has lost 75 to 99 kg by place (judge 97), the hall with a hole in its roof 10 to 27 (17), the cave with the wide mouth 9 to 18 (9). It hangs on how much air the piece at the mouth holds. Within a factor of two is what a piece of 8 m can say.

### 2. Can the fast front and the slow flow share one state?
They can stand in one state; the front is then wrong. 200 kg on open ground, most pressure in kPa (PROVEN: `run.sh wave …`; the law is `Shock`, Kinney and Graham 1985, a charge on the ground as 1.8 of it):

| | 6 m | 10 m | 14 m | 22 m | time for .06 s |
|---|---|---|---|---|---|
| law | 1449 | 471 | 216 | 77 | none to speak of |
| judge .5 m | 682 | 250 | 122 | 50 | 11 s |
| judge 1 m | 499 | 186 | 89 | 36 | .9 s |
| common air 1 m, short steps | 383 | 135 | 64 | 27 | 7 s |
| common air 4 m, short steps | 84 | 43 | 25 | 11 | .1 s |

A front is millimetres thick and any grid of blocks smears it: a wall or a pane judged by a peak three times too low stands where it should break. The push (impulse) from 14 m on is right to 15 % on 1 m cells, so what is lost is the peak.

**Does the slow air need the front?** Not in a cave or a hall: followed for .1 s at sound's pace and then by ticks, or by ticks from the start, cubes of 8 have 64 and 65 kPa after a second, cubes of 4 66 and 66; the air that has gone out in all differs by 1 to 5 % (`run.sh paces …`). So the front keeps its law and the air gets the
charge's heat at once. **In a long tunnel it does:** 3 x 3 x 96, 20 kg, .1 s after: the half with the charge has 132 to 143 kPa and the far half 105 to 126 in all eight places, where the judge has 78 and 167 (`run.sh places tunnel 8`). There the gas runs as a slug behind the front, and cubes are late.

### 3. The jet
Steady air at 100 m/s out of 3 x 3 (`run.sh jet …`, PROVEN). Known: a round jet keeps its speed for about six widths and then falls as 1/x with a constant near 6 ([review](https://arxiv.org/html/2612.19538); 5.86 is used), its front goes as the root of time
([Faeth's group](https://nist.gov/node/567186)).

| | 16 m | 24 m | 32 m | front at 32 m |
|---|---|---|---|---|
| formula | 100 | 83 | 62 m/s | .71 s |
| judge 1 m (hole 124 m/s) | 128 | 128 | 127 | .68 s |
| fine, 50 parts of a tick (hole 97 m/s) | 98 | 99 | 84 | 1.6 s |
| fine, 4 parts | 99 | 75 | 36 | 2.25 s |
| cubes of 4 | 2 | 0 | 0 | never |

No grid gives it: the judge's jet never breaks up in this time, even stirred and at .5 m; cubes smear it away. **The formula on top of the state does.** Before the 3 x 3 mouth of the cave, wind and the speed a standing player has after being carried 5 m (70 kg, .6 m² of drag area; `run.sh body …`, PROVEN against
the judge, whose jet is too tight far off):

| | judge, 3 m / 25 m off | rooms + formula | cubes of 8 + formula |
|---|---|---|---|
| 200 kg, wind m/s | 520 / 455 | 522 / 418 | 508 / 447 |
| 200 kg, player m/s | 71 / 63 | 79 / 82 | 78 / 79 |
| 20 kg, wind m/s | 125 / 106 | 142 / 135 | 161 / 161 |
| 20 kg, player m/s | 20 / 17 | 23 / 22 | 24 / 22 |

One block of TNT (19 kg by our scale) in this cave throws a player at its mouth at about 20 m/s. No part of today's code does that.

### 4. A fire's breath
1 MW in a room of 8 x 4 x 8 with a door of 2 x 3, air drawn in, kg/s, against Bernoulli over the height of the door at the room's own warmth (.7 of the opening; the form CFAST uses at its vents). `run.sh door …`, PROVEN.

| | in | formula | |
|---|---|---|---|
| fine | 6.5 | 4.7 | 223 °C under the roof, 57 at the floor: layers by themselves; 11 ms a tick |
| cubes of 2 | 5.5 | 4.8 | |
| cubes of 4 | 5.5 | 5.6 | the cube with the fire stays far too hot: no mixing |
| **cubes of 8** | **6.0** | **5.1** | .011 ms a tick |
| rooms | 5.6 | 5.1 | |

Cold comes in below and warm goes out above through one door, with a single pressure a piece, because each row of an opening is a link of its own with the weight of the air on both sides. **The same law that empties the cave feeds the fire.** (This house was run in one place against the cubes only.) Cubes of 8 have no layers inside a low room: where smoke hangs in it must come from
a rule over the state (the hot share of the piece is its upper part), as `fire/law/Rooms` has now.

### 5. Growth, many at once
`run.sh growth …`, two seconds after the blast, one thread, PROVEN:

| Volume | rooms | cubes of 8 | cubes of 4 | fine near openings | fine |
|---|---|---|---|---|---|
| 9000 m³ | .01 ms | .17 | .6 | 4.4 | 103 |
| 36,000 | .01 | 1.4 | 2.9 | 8.4 | 583 |
| 144,000 | .00 | 2.1 | 12 | 20 | not run |

A tick is cut into at most ten parts here. Cubes of 8: 1.6 KB for 1000 m³. Time grows roughly with the volume; pressure takes more rounds to cross more pieces, which a second, coarser level would mend (REASONED).

Whole caves with 200 kg each, ms for a tick of all of them (`run.sh many …`), PROVEN:

| Way | 1 cave, 1 thread | 10, 1 thread | 100, 1 thread | 100, 2 threads | 100, 4 threads | worst tick of 100 on 4 |
|---|---|---|---|---|---|---|
| rooms | .1 | .4 | .8 | .5 | .2 | .7 |
| **cubes of 8** | .25 | .9 | **7.1** | 3.5 | **2.0** | 5.8 |
| cubes of 4 | 1.0 | 9.4 | 96 | 50 | 27 | 44 |
| fine near openings (10 caves) | 18 | 185 | | 98 (of 10) | 58 (of 10) | 87 (of 10) |
| fine (10 caves) | 103 | 1067 | | 593 (of 10) | 333 (of 10) | 453 (of 10) |

One cave is one task: none is cut over threads, so a single huge cave does not gain. A hundred charges in one cave cost what one does, for the price is the mesh's (REASONED from the code: a charge only adds to pieces).

The mesh of this cave is made in 4 to 19 ms (no care was taken to make it quick), off the tick; the trial makes all of it anew when a block goes. **Not measured:** reading real chunk sections, and remaking only the cubes a change touches.

### 6. Open ground
200 kg in the open (`run.sh open …`, PROVEN): after a tenth of a second at most 8 kPa is left anywhere on the grid, after half a second 2, after a second nothing. There is no pressure to keep, so no state is needed. The hot cloud does rise for a minute, and cubes of 8 or 4 lift it to 34 and 33 m in 8 s where a thermal's law gives 113 (the
constants of Scorer's 1957 law are from memory, the [root of time](https://arxiv.org/pdf/1906.07224v2) is published): a coarse grid is wrong there and costs 13 to 149 ms a tick. **Open air belongs to closed laws on the server and to the solver on the card.**

A wave from outside comes into a house by the same links: the boundary's pressure is then the wave's by time, not the world's (REASONED; it would give the long push of a nuclear wave into rooms without a new law).

### 7. Land that is not loaded
A tunnel of 160 m, 50 kg at 20 m from its mouth, land in memory to 64 m, against the same mesh with all of it loaded (`run.sh unloaded …`, PROVEN for this one tunnel):

| What the unknown is taken for | air out of the mouth, kg: 1 s | 2 s | 8 s | pressure in the known part, kPa: .25 s | .5 s | 1 s |
|---|---|---|---|---|---|---|
| (all of it loaded) | 1157 | 1393 | 1131 | 7 | 0 | 10 |
| rock | 1334 | 1161 | 857 | 54 | 30 | -2 |
| open sky | 198 | 195 | 7 | -21 | 6 | 2 |
| **a store: one piece with as much air again as is known** | 1197 | 1316 | 1068 | 6 | **25** | 2 |

The store gives the mouth what it should have within 6 %; the pressure that comes back from the far end it cannot know, and it gives some of its own too early.

So: a store, never the sky. No chunk is loaded for it. When the land comes, the store's air is shared out over its real pieces (REASONED, not tried).

### 8. Does it hold
100 caves by chance, every way of cutting, 1 kg to 100 t (5000 TNT), 40 blocks changed at random five times in 5 s, half of them open at the edge: none lost all the air of a piece or ran away; mass and energy kept to 3e-13, where only the air of blocks opened in rock may be new (`run.sh chance 100`, PROVEN). A new mesh takes
each block's air from the old one (`Flow.on`).

**What is wrong is heat in the extremes:** in 5 of the 100 some piece ends hotter than the charge itself could be. In the cave of the tables with 200 kg the hottest piece after .1 s is 1100 K in cubes of 8 and 1600 in cubes of 4. The heat capacity is constant here, and motion that dies returns as heat into thin air. Before a fire
reads this warmth it needs the gas's real capacity and a better share of that heat.

## What the picture on the card can take from it
**Can:** for each opening, some 20 bytes when it changes (GUESS): how much gas goes through, how fast, how hot, how much smoke in it. For each cube: how much smoke is there. It then drops `Release.indoors` with its 100 m/s: here the same mouth blows at 125 m/s for 20 kg and over 500 for 200 kg, and for about three seconds, not one. The fireball's
own room (`blast/client/Room`) can ask the same state. All players see one cave smoke from the same mouths for the same time (REASONED).

**Can't:** the shape. In cubes of 8 there is no billow, no layer, no edge; smoke drawn from them would be fog in boxes. Nor can the card's flow replace the server's: a server has no card, each player's cells differ with the eye, it has no compression and so no pressure, and its answers come late (REASONED). So there are two solvers with one
source of truth: the server says how much, the card says how it looks.

## In the game
Not run, on purpose: nothing there reads the trial's air yet, so a scene could show nothing the tables do not, and no table hangs on the game but the cost of reading sections. That is the first thing to measure when it is built.

## What is not proven yet
In the order of what could hurt most:
1. **Which air has walls round it.** Here the edge was drawn by hand or the open ground lay in the grid. A yard, a ruin with half a roof, a cave as wide open as it is deep need one rule, and a test on real maps.
2. **How far to wake.** Minecraft's caves join for kilometres. Energy itself bounds it (200 kg raise a million m³ by 1 kPa, some 2300 cubes of 8 m), but putting pieces to sleep and waking them at a threshold was not tried.
3. **Long tunnels** (above): either the front carries its slug of gas along, or steps there are shorter still.
4. **Air enough to burn.** Every charge gives its full 15 MJ/kg here. The piece's oxygen, or the cap of today's `Room`, must bound it: at 1 kg in a m³ the difference is 2.7 times.
5. **Smoke** within a factor of two, by where the cubes lie. A law of mixing has to be fitted over all eight places and several mouths, never one.
6. **Heat into walls** is left out: a real cave cools in the first seconds, so real pressures and warmth are lower.
7. Cost of reading real sections, of remaking one cube, of saving; walls that give way by our destruction law and not by chance; craft (Sable), whose blocks lie elsewhere and move; a hole wider than 7 inside a cube.

## What the critic changed
A fresh reviewer was asked to refute the first version and did, in two points: plain cubes of 8 were right only where this cave lies, and one step a tick failed in a room of ordinary size. Both are mended and are tables above. It also showed that the check of changing blocks could not fail (now it can), that today's "0 kPa" is a
limit and not a wrong law, and that pressure was left out of the table of unloaded land. It could not break the solver's signs and balance, the judge, the .8 of an opening, or the numbers it ran again.

## What would overturn the verdict
- Reading and remaking the mesh of one changed cube over .2 ms (GUESS of what a raid allows): then rooms, made more rarely, instead of cubes.
- Real caves whose narrow places are so many that pieces shrink to a few blocks: the price goes to that of the fine grid.
- Tests of vented rooms with holes of 1 m that contradict the .8: then only that number changes.
- A wish that a player inside a cave feels eddies, or that smoke is drawn from the server's air: neither can come from 8 m, and 1 m costs some 500 times as much.
