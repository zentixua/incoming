# Trial: can the world have one common air?

A measurement, not a decision and not code of the mod. The question: can one model of air (gas, smoke, heat, slow flow, the push of a blast) serve walls, bodies, a fire's breath and the picture, on a server?

**PROVEN** is measured here (the command stands beside it) or published (link). **REASONED** is argument only. **GUESS** is neither. Everything is run with `tools/air_trial/run.sh` (plain Java, no game).
Machine: a cloud container, 4 virtual cores of an Intel Xeon at 2.3 GHz, 15 GB, Java 21, no graphics card.

## Verdict
**Yes, one common air, in one form: pieces of 8 m, for air that has walls round it. No, not one grid for everything.**

1. **One state on the server.** Air shut in by blocks is cut into cubes of 8 m (half a chunk section). A cube holds as many pieces as walls cut it into; volumes and openings are counted block by block. A piece keeps mass, energy, smoke (and, later, oxygen). Walls, bodies and fires
   read this one state, and none works out gas for itself.
2. **Three laws on its border, no second air:** the front of a blast (its law as today; the charge's heat goes into the common air), the jet of an opening (closed formula, fed by the state), and open ground, which is a boundary with the world's pressure and has no state.
3. **The picture stays a solver of its own** on each player's card, but is told what leaves each opening. It must stop guessing that.

A single fine grid that carries front, rooms and jets at once fails on price and is no more right where it matters: tables 1 to 4.

## Today: the claim checked
"Gas of one blast is worked out in at least three places": **true, and it is four, with a fifth for the look of the fire** (PROVEN, by reading).

| Where | What it works out | How | Its limit |
|---|---|---|---|
| `blast/law/Room` | pressure on walls | spaces and doors, all time steps at once in the tick of the burst | 6000 blocks of air; what is further counts as open |
| `fire/law/Rooms` | smoke to breathe, heat that lights | one hot layer a room, from flames, walls and openings | 6000 blocks; a larger one has no smoke |
| `mod/matter`, `Rooms` and the solver | the smoke that is seen | flow without compression, on the card | 16384 blocks, 12 rooms |
| `mod/matter`, `Release.indoors` | how fast new gas leaves a room | 100 m/s (est.) through what 17 ways along see as open | knows no pressure |
| `blast/client/Room` | how large the fireball may be | nearest wall | the look only |

They do not hear of each other: a blast's gas gives a fire no smoke, and no gas pushes a body (`Harm` takes the front alone).

**In the cave of this trial both server laws answer "nothing"** (PROVEN, `tools/air_trial/today.sh`): 200 kg in 9000 m³ gives **0 kPa** on the walls where the heat makes 129; a fire there leaves no smoke under the roof. In a cave of 1690 m³ the same laws give 483 kPa (597 at rest by heat alone) and smoke. So the
present limit of 6000 blocks is a visible fault: a large cave feels no gas.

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

| Way | .1 s | .5 s | 1 s | 2 s | 4 s | side room, most of the times shown | smoke gone, 4 s | pieces | ms a tick, mean / worst | memory |
|---|---|---|---|---|---|---|---|---|---|---|
| formula, .61 / .8 / 1 of the opening | 122 / 120 / 118 | 100 / 92 / 84 | 75 / 62 / 49 | 37 / 20 / 8 | 1 / 0 / 0 | | | | | |
| **judge, 1 m** (.5 m) | 122 (122) | 96 (95) | **66 (63)** | **21** | 0 | 103 (99) | 97 | 151,552 (1.2 M) | not for a game | |
| rooms | 124 | 92 | 63 | 24 | 0 | 94 | 90 | 2 | .00 / .08 | 1 KB |
| cubes of 16 | 125 | 96 | 68 | 28 | 0 | 97 | 58 | 6 | .00 / .02 | 2 KB |
| **cubes of 8** | 125 | 95 | **66** | **26** | 0 | 96 | 56 | 36 | **.05 / .23** | 14 KB |
| cubes of 4 | 127 | 101 | 74 | 29 | 0 | 104 | 78 | 210 | .20 / 2.3 | 81 KB |
| fine near openings, up to 50 parts of a tick | 127 | 92 | 54 | 6 | 0 | 110 | 85 | 1852 | 6.2 / 50 | 807 KB |
| the same, at most 4 parts | 129 | 111 | 91 | 44 | 0 | 114 | 82 | 1852 | 4.4 / 12 | 807 KB |
| fine, up to 50 parts | 126 | 89 | 50 | 5 | 0 | 105 | 97 | 9342 | 48 / 293 | 3.9 MB |
| the same, at most 4 parts | 132 | 111 | 89 | 42 | 0 | 124 | 91 | 9342 | 23 / 80 | 3.9 MB |

- Rooms and cubes of 8 and 16 stay within the band of the tests and within 7 kPa of the judge, in **one step a tick**.
- **Finer is not more right.** A hole one block wide has one cell across at 1 m: it passes about a quarter too much, and with long steps a third too little. A coarse mesh is told what a hole passes (`Mesh.HOLE`, .8 of the opening, the middle of Oswald's band); a fine one would have to find it and
  cannot at this size.
- Of the outflow, the hole of one block takes about a tenth in every way, as its area asks (`1x1 kg`).
- **Weak: smoke.** Cubes let 56 to 78 kg out where the judge has 97: the blast's own stirring is not in them. Rooms, stirred at once by their nature, have 90. A mixing term between cubes is needed (open, below).

Kept, over 16 s: mass to 1e-13, energy with that of motion to 1e-14, smoke to 1e-14 of the whole, in every way.

### 2. Can the fast front and the slow flow share one state?
They can stand in one state; the front is then wrong. 200 kg on open ground, most pressure in kPa (PROVEN: `run.sh wave …`; the law is `Shock`, Kinney and Graham 1985, a charge on the ground as 1.8 of it):

| | 6 m | 10 m | 14 m | 22 m | time for .06 s |
|---|---|---|---|---|---|
| law | 1449 | 471 | 216 | 77 | none to speak of |
| judge .5 m | 682 | 250 | 122 | 50 | 11 s |
| judge 1 m | 499 | 186 | 89 | 36 | .9 s |
| common air 1 m, short steps | 383 | 135 | 64 | 27 | 13 s, with other work beside it |
| common air 4 m, short steps | 84 | 43 | 25 | 11 | .3 s, the same |

A front is millimetres thick and any grid of blocks smears it: a wall or a pane judged by a peak three times too low stands where it should break. The push (impulse) from 14 m on is right to 15 % on 1 m cells, so what is lost is the peak.

**Does the slow air need the front?** Hardly: followed for .1 s at sound's pace and then by ticks, or by ticks from the start, cubes of 8 have 65 and 66 kPa after a second, cubes of 4 70 and 75; the air that has gone out in all differs by 6 to 7 % (`run.sh paces …`). So the front keeps its law and the air gets the
charge's heat at once.

### 3. The jet
Steady air at 100 m/s out of 3 x 3 (`run.sh jet …`, PROVEN). Known: a round jet keeps its speed for about six widths and then falls as 1/x with a constant near 6 ([review](https://arxiv.org/html/2612.19538); 5.86 is used), its front goes as the root of time
([Faeth's group](https://nist.gov/node/567186)).

| | 16 m | 24 m | 32 m | front at 32 m |
|---|---|---|---|---|
| formula | 100 | 83 | 62 m/s | .71 s |
| judge 1 m (hole 124 m/s) | 128 | 128 | 127 | .68 s |
| fine, 50 parts of a tick (hole 96 m/s) | 98 | 91 | 58 | 1.95 s |
| fine, 4 parts | 99 | 75 | 36 | 2.25 s |
| cubes of 4 | 2 | 0 | 0 | never |

No grid gives it: the judge's jet never breaks up in this time, even stirred and at .5 m; cubes smear it away. **The formula on top of the state does.** Before the 3 x 3 mouth of the cave, wind and the speed a standing player has after being carried 5 m (70 kg, .6 m² of drag area; `run.sh body …`, PROVEN against
the judge, whose jet is too tight far off):

| | judge, 3 m / 25 m off | rooms + formula | cubes of 8 + formula |
|---|---|---|---|
| 200 kg, wind m/s | 520 / 455 | 522 / 418 | 668 / 511 |
| 200 kg, player m/s | 71 / 63 | 79 / 82 | 92 / 86 |
| 20 kg, wind m/s | 125 / 106 | 142 / 135 | 142 / 142 |
| 20 kg, player m/s | 20 / 17 | 23 / 22 | 23 / 22 |

One block of TNT (19 kg by our scale) in this cave throws a player at its mouth at about 20 m/s. No part of today's code does that.

### 4. A fire's breath
1 MW in a room of 8 x 4 x 8 with a door of 2 x 3, air drawn in, kg/s, against Bernoulli over the height of the door at the room's own warmth (.7 of the opening; the form CFAST uses at its vents). `run.sh door …`, PROVEN.

| | in | formula | |
|---|---|---|---|
| fine | 6.5 | 4.7 | hot above 223 °C, 57 at the floor: layers by themselves; 12 ms a tick |
| cubes of 2 | 5.7 | 4.8 | |
| cubes of 4 | 5.5 | 5.6 | the cube with the fire stays far too hot: no mixing |
| **cubes of 8** | **6.0** | **5.1** | .015 ms a tick |
| rooms | 5.6 | 5.1 | |

Cold comes in below and warm goes out above through one door, with a single pressure a piece, because each row of an opening is a link of its own with the weight of the air on both sides. **The same law that empties the cave feeds the fire.** Cubes of 8 have no layers inside a low room: where smoke hangs in it must come from
a rule over the state (the hot share of the piece is its upper part), as `fire/law/Rooms` has now.

### 5. Growth, many at once
`run.sh growth …`, two seconds after the blast, one thread, PROVEN:

| Volume | rooms | cubes of 8 | cubes of 4 | fine near openings | fine |
|---|---|---|---|---|---|
| 9000 m³ | .01 ms | .07 | .9 | 2.4 | 41 |
| 36,000 | .01 | .4 | 1.3 | 3.7 | 240 |
| 144,000 | .00 | 2.6 | 7.5 | 11 | not run |

Cubes of 8: 1.5 KB for 1000 m³. Time grows a little faster than volume, for pressure takes more rounds to cross more pieces; a second, coarser level would mend that (REASONED).

Whole caves with 200 kg each, ms for a tick of all of them (`run.sh many …`), PROVEN:

| Way | 1 cave, 1 thread | 10, 1 thread | 100, 1 thread | 100, 2 threads | 100, 4 threads | worst tick of 100 on 4 |
|---|---|---|---|---|---|---|
| rooms | .1 | .2 | .7 | .5 | .5 | 3.8 |
| **cubes of 8** | .2 | .7 | **4.9** | 1.8 | **1.0** | 3.3 |
| cubes of 4 | .4 | 3.4 | 34 | 18 | 9.6 | 31 |
| fine near openings (10 caves) | 13 | 104 | | 58 (of 10) | 37 (of 10) | 50 (of 10) |
| fine (10 caves) | 76 | 594 | | 351 (of 10) | 224 (of 10) | 286 (of 10) |

One cave is one task: none is cut over threads, so a single huge cave does not gain. A hundred charges in one cave cost what one does, for the price is the mesh's (REASONED from the code: a charge only adds to pieces).

The mesh of this cave is made in 3 to 8 ms, off the tick; the trial makes all of it anew when a block goes. **Not measured:** reading real chunk sections, and remaking only the cubes a change touches.

### 6. Open ground
200 kg in the open (`run.sh open …`, PROVEN): after a tenth of a second at most 7 kPa is left anywhere on the grid, after half a second nothing. There is no pressure to keep, so no state is needed. The hot cloud does rise for a minute, and cubes of 8 or 4 lift it to 37 and 26 m in 8 s where a thermal's law gives 113 (the
constants of Scorer's 1957 law are from memory, the [root of time](https://arxiv.org/pdf/1906.07224v2) is published): a coarse grid is wrong there and costs 10 to 99 ms a tick. **Open air belongs to closed laws on the server and to the solver on the card.**

A wave from outside comes into a house by the same links: the boundary's pressure is then the wave's by time, not the world's (REASONED; it would give the long push of a nuclear wave into rooms without a new law).

### 7. Land that is not loaded
A tunnel of 160 m, 50 kg at 20 m from its mouth, land in memory to 64 m (`run.sh unloaded …`, PROVEN); air out of the mouth, kg:

| What the unknown is taken for | 1 s | 2 s | 8 s |
|---|---|---|---|
| (all of it loaded) | 996 | 1416 | 1155 |
| rock | 1312 | 1207 | 1003 |
| open sky | 96 | 109 | -163 |
| **a store: one piece with as much air again as is known** | 1181 | 1362 | 1117 |

So: a store, never the sky. No chunk is loaded for it. When the land comes, the store's air is shared out over its real pieces (REASONED, not tried).

### 8. Does it hold
200 caves by chance, every way of cutting, 1 kg to 100 t (5000 TNT), 40 blocks changed at random five times in 5 s, steps of 12 to 50 ms: **none failed**, mass kept to 3e-13, energy to 2e-14 (`run.sh chance 200`, PROVEN).

Mass and energy survive blocks that come and go: a new mesh takes each block's air from the old one (`Flow.on`). **What is wrong is heat in the extremes:** in the worst of these caves some piece
was left at 280,000 K, which no charge can give. In the cave of the tables with 200 kg the hottest piece after .1 s is 1200 K in cubes of 8, 2000 in cubes of 4, 5400 at 1 m; with 20 kg 600 and 800. The heat capacity is constant here and motion that dies returns as heat into thin air. Before a fire reads this warmth it needs the gas's
real capacity and a better share of that heat.

## What the picture on the card can take from it
**Can:** for each opening, some 20 bytes when it changes: how much gas goes through, how fast, how hot, how much smoke in it. For each cube: how much smoke is there. It then drops `Release.indoors` with its 100 m/s: here the same mouth blows at 140 m/s for 20 kg and over 500 for 200 kg, and for about three seconds, not one. The fireball's
own room (`blast/client/Room`) can ask the same state. All players see one cave smoke from the same mouths for the same time (REASONED).

**Can't:** the shape. In cubes of 8 there is no billow, no layer, no edge; smoke drawn from them would be fog in boxes. Nor can the card's flow replace the server's: a server has no card, each player's cells differ with the eye, it has no compression and so no pressure, and its answers come late (REASONED). So there are two solvers with one
source of truth: the server says how much, the card says how it looks.

## In the game
Not run, on purpose: nothing there reads the trial's air yet, so a scene could show nothing the tables do not, and no table hangs on the game but the cost of reading sections. That is the first thing to measure when it is built.

## What is not proven yet
- **Smoke in cubes** leaves a third too slowly: mixing after a blast needs a law of its own, held against the judge.
- **How far to wake.** Minecraft's caves join for kilometres. Energy itself bounds it (200 kg raise a million m³ by 1 kPa, some 2300 cubes of 8 m), but putting pieces to sleep and waking them at a threshold was not tried.
- **Heat into walls** is left out: a real cave cools in the first seconds, so real pressures and warmth are lower.
- **Where a wall gives way** between two pieces the mesh was changed by chance only, not by our destruction law.
- Cost of reading sections and of saving; craft (Sable), whose blocks lie elsewhere and move.
- Cubes of 8 give a jet up to 30 % too fast at 200 kg: the piece at the mouth differs from the mean of the cave.

## What would overturn the verdict
- Reading and remaking the mesh of one changed cube over .2 ms: then rooms, made more rarely, instead of cubes.
- Smoke still a third off with a mixing law: then rooms joined from cubes, or a hybrid.
- Tests of vented rooms with holes of 1 m that contradict the .8: then only that number changes.
- A wish that a player inside a cave feels eddies, or that smoke is drawn from the server's air: neither can come from 8 m, and 1 m costs 200 to 1000 times as much.
