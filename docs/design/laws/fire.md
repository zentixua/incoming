# Warmth and turning: the fires of the engine

The law *Heat* (`foundation.md`, sections 4.3 and 6) as a real solver in `mod/laws` (package `ua.zentix.fire.law`, nothing but the JDK): `Fire`, its rooms `Halls` and their air `Draft`. Behind the engine's seam it is `Burning` (`seam/Heat`). Everything is in-game: blocks, rooms of blocks, air of rooms. Marks: **P** measured here, **S** a
source's measurement, **R** reasoned, **G** guess.

## 1. The mark, written before any code of the solver
Committed before the first line of it. A miss is reported as a miss with its number; a line changed later says so here with its reason.

### Against published fires
| | Fire, and what was measured (**S**) | Passes when |
|---|---|---|
| **F1** a wood face under heat | OSB in the cone calorimeter lights after 78, 39, 16, 14 s at 25, 35, 50, 65 kW/m² ([Dietenberger and White](https://research.fs.usda.gov/download/treesearch/8561.pdf), figure 4, read off); at 50 it gives 211 kW/m² at its height, some 117 after 300 s, 70 after 700 (figure 1) | times within 1.5; heat within 1.3 at the three moments; at 8 kW/m² it never lights |
| **F2** air through a door | Steckler's room, 2.8 × 2.8 × 2.18 m, a steady burner ([NBSIR 82-2520](https://nvlpubs.nist.gov/nistpubs/Legacy/IR/nbsir82-2520.pdf), table A-1). Kg/s in, °C above and of the yard: doors 2/6, 4/6, 6/6, 8/6 of 0.74 m: .251 190 26; .457 141 22; .563 129 29; .677 109 22 at 62.9 kW. Door 6/6 at 31.6, 105.3, 158 kW: .446 86 29; .624 183 35; .688 243 36. Window 2/3: .302 177 26 | over the eight: air within 20 % at six and 30 % at all, warmth over the yard's the same; more fire and a narrower door always hotter |
| **F3** a room lined with wood | ISO 9705, 2.4 × 3.7 × 2.4 m, door 0.76 × 2.03, walls of plain wood, burner 100 kW in a corner, 300 after 600 s: flames out of the door after 150 to 606 s by the wood (OSB 189, pine plywood 324, fir plywood 520; [FPL-RP-663](https://research.fs.usda.gov/download/treesearch/41460.pdf), table 2) | a room of blocks as near as blocks allow: between 150 and 606 s with walls alone; with the ceiling of wood too, sooner; with no wood, never |
| **F4** the ceiling decides | A school's room in Japan: with a wooden ceiling it is all in flames at once and the third storey is reached after 6 min; with one that does not burn the flames die down after some 10 min ([BRI](https://www.kenken.go.jp/english/contents/topics/japan-journal/pdf/jj2014apri.pdf)) | the same small heap under both ceilings: with wood the room is full within 10 min; without, it is not full at 10 min |
| **F5** air rules a full fire | 0.09 kg of wood a second for each A√H of its openings (Kawagoe's 5.5 kg/min), 900 to 1200 °C under the ceiling (textbook numbers, no table in hand) | heat given *inside* within 1.4 of 1.35 MW × A√H, 800 to 1250 °C |
| **F6** shut, then opened | In houses burnt with everything shut the oxygen fell to 5 % (18 % with old furniture), warmth fell too, and after the door was opened the room was full within 2 min, 8 with old furniture ([UL 2013](https://technicalpanels.fsri.org/docs/UL-FSRI-2010-DHS-Report_Comp.pdf)) | shut: heat below a tenth of its height within 10 min, oxygen between 3 and 16 %, no block burns through; door opened then: full again within 20 to 500 s; opened after an hour: nothing |
| **F7** a whole house | Three storeys of a wooden school all burn after 30 min, members begin to break after 60, all lies after 120 (BRI, as above); roofs on thin wood fell after 17 min ([NIST](https://www.nist.gov/publications/structural-collapse-fire-tests-single-story-wood-frame-structures)) | today's test house in real time, a day of 24 h: its first room full in 2 to 12 min, all of it burning in 5 to 40; first wall block gone not before 10 min; six tenths of the fuel gone between 30 min and 3 h |
| **F8** gas in a room | 63.7 m³, 9 to 10 % methane, lit in the middle: 2.5 to 3.5 kPa with 5.4 m² open, 6 to 8 with 2.7 ([Bauwens](https://publications.iafss.org/publications/fss/9/1043), figures 6 and 9, read off) | on the blast's own air (`Air`): within 2 times, and the smaller hole at least 1.5 times more |

### By itself
| | Passes when |
|---|---|
| **L1** account | joules, and kg of oxygen, fuel and water, what came in less what is there less what went out by name: 1e-9 of what was given |
| **L2** one air | the same room and the same heat by this slow air and by the blast's `Air`, 10 s: warmth of each metre of height over the yard's within 25 % or 10 K, heat gone out by the door within 25 % |
| **L3** the step | 0.1, 0.5 and 1.2 s: the house is out within 20 %, 5 % of its blocks other (today's test) |
| **L4** nobody decides but the cause | blocks listed in another order, work cut up otherwise: the same bits. Saved at any step and gone on: the same bits |
| **L5** water | 1 kg takes 2.6 MJ and nothing else puts out; what was quenched is wet and not warm |
| **L6** today's agreements | every test of `FireTest`, on a vanilla day, as it stands: the house in minutes, the small first minute, neighbours, woods, smoke from the ceiling down. One that asks for a mechanism of the old law and not for what is seen is named here |
| **L7** burnt wood bears less | a house whose fire ate a storey comes down by the solid's own question, and not by a rule of the fire |

### In the game
| | Passes when |
|---|---|
| **G1** | the GameTests of fire and of both mods, unchanged or with the reason named |
| **G2** price | a town of a hundred burning houses (`FireBench`): a tick and the fire's own thread no dearer than today's in the same session, mean and 95 % |
| **G3** | saved, stopped and gone on while a house burns: the same house in the end |
| **G4** look | flames and smoke as today, beside each other at the same seconds; smoke leaves the top of its flame at the speed of the flame |

### What is known to speak against it, before the first run
- A block is the smallest room there is: a room 2.4 m high is two or three blocks, so F3, F4 and F6 compare shapes and not sizes. F2 is run in its own sizes, for the net of air takes any.
- A block has one warmth. A wall hot inside and cold outside is one number: its warm face is taken, and the other face lights with it.
- F5 and the heat of a flame on what it touches are numbers from textbooks; no measurement is held beside them here.

## 2. What came of it (2 January 2027)
Outside the game by `probe/build-fire/run.sh <trial>` and `blast.sh <trial>`. **P** unless said.

| | Result | |
|---|---|---|
| **F1** | 94, 34, 19, 13 s at 25, 35, 50, 65 kW/m²; never at 8. At 50: 119, 116, 83 kW/m² after 20, 300, 700 s (117 and 70 measured at the last two) | passes at all but the height: 211 measured against 119, for a face here begins on a corner and creeps |
| **F2** | eight of eight within 20 % with three layers of air, seven (eight within 30 %) with two | passes |
| **F3** | wooden walls: full after 164 s in a room two blocks high, 142 in one of three; with the ceiling 128 and 139; no wood: never | the room of three blocks is 8 s too early |
| **F4** | wooden ceiling full after 157 s, stone never | passes, with a heap two blocks high |
| **F5** | .76, .72, .97, .69 of 1.35 MW × A√H for holes of 1 × 2, 2 × 2, 1 × 1, 3 × 2; 774, 999, 615, 1173 °C. For the same rooms the fire curve of EN 1991-1-2 (annex A, walls of wood, a floor of stone, **R**) gives some 730, 910, 290 and 1040 | heat passes; warmth passes with the two large holes and **misses by 26 °C and by 185** with the small ones, where the engineers' curve lies under this mark as well. In the house the hottest layer comes to 1400 °C after twenty minutes: 150 too much |
| **F6** | shut: no heat after some 100 s, oxygen down to 2.4 %, no block gone; opened after 600 s: full again 79 s later. Opened after an hour: nothing, at 74 °C | passes, but for oxygen, half a percent lower than the mark |
| **F7** | first room full in 1.3 min, all burns after 3.5, first block gone after 7.5; of the blocks that burn a fifth is gone at 20 min and half at 2 h; the frame of logs stays | **too quick at its beginning** (marks: 2, 5 and 10 min). Its cause is an agreement: one lit block has to light the next before it is burnt out, so a flame touches what is beside it with six tenths of its strength from the first second (`EDGE`). The pace of a whole house has been seen on film and is decided: it stays |
| **F8** | 2.5 kPa with 5 m² open, 5.0 with 3: twice as much (2.5 to 3.5 and 6 to 8 measured), flame .38 m/s through still gas, wrinkled twice (**G**, set before the run) | passes. The first form lit whole shells of blocks at once and rang: 7 kPa by any hole. **Not in the game:** nothing there leaks gas yet |
| **L1** | joules to 2e-14 of what was given, oxygen to 4e-14 kg | passes |
| **L2** | 100 kW, 10 s: 1, 9, 24 K over the yard at the three heights, by the blast's air 5, 9, 21. 500 kW: 17, 68, 116 against 52, 58, 72; with the flame's heat given along its height in the blast's air, 44, 60, 84 | passes at 100 kW, **misses at 500**: a flame gives its heat over its height and not at its foot, which is a third of the gap; the rest is the blast's air, whose blocks of a metre mix a stream into the room that in truth rises as one (F2 holds the slow air to a measured room). That law is `laws-lead`'s |
| **L3** | out after 742, 748, 764 s with steps of .1, .5, 1.2 s, the same 386 blocks left | passes |
| **L4** | cut up otherwise: the same bits. Saved and gone on: the same cells to a float, the fire within a minute and 40 blocks | **the save is not to the bit**: warmth is kept in floats, and what had just caught is not kept |
| **L5** | 1 kg takes 2.6 MJ by the law's own number; quenched blocks are wet and do not light again (`FireTest`) | passes |
| **L6** | 40 of 40, with the changes below | |
| **L7** | the game's test house: fire ends, its ridge comes down by what `Cell.strength` leaves (`aHouseBurnsAndItsRoofFalls`) | passes with destruction's own question; the new solid asks once it is in the game |

**What changed in today's tests, and why.** Smoke and the next block take longer, for a fire here begins with a corner of one block: clocks of 10 to 60 s became 60 to 220, a house is *burnt down* within 8 min and its last logs out within 15, a fire on
a roof comes down within 40. TNT over a plank just lit goes off after some 100 s and not 30. A shut passage or stair well smothers: both have a way in and out now. A hall of any size up to 130 000 blocks has its smoke, thinner and never none: the size at which it ended was the old net's, and asked for no more.

**Time.** A flame spreads in real time; what has nothing new to light takes its fuel 72 times as fast on a vanilla day (section 4.3). Without that a house burns for two hours.

**What it took.** Each is a cause that was missing, none fitted to one scene:
- *A burning face takes what its gas and its wood take* (1.8 MJ a kg, and what goes on inwards) and is as warm as it has to be to send back the rest (`face`). It was held near 430 °C and swallowed the heat of its room. A room also shines out of its openings.
- *A wall has two sides.* One that burnt outside alone was ice to the room behind it; now its inner face warms, and lights when it has air.
- *Glow is a fire of its own* and dies where too little heat comes back to it: 5 to 6 kW/m² ([Crielaard and others 2019](https://doi.org/10.1016/j.firesaf.2019.01.008)). Before it kept a shut room at 280 °C for ever.
- *Coals* live in the cracks of smothered wood for a quarter of an hour (**G**, between F6's two lines) and light it when fresh air comes.
- *A flame lives in poorer air the more heat its fuel takes* (`lives`).
- Two faults of the sums: by turns every second step burnt twice as much as the one between, for each used the air the next one needed; and a flame outside heated a shut room through a metre of wood.

**Fire and bursts** breathe the same air. A front of over 17 kPa tears flames off (**G**: rooms on fire were put under 7 to 35 kPa, [Goodale 1970](https://firedoc.nist.gov/article/oXcyXYQBWEcjUZEYzcnJ), and stuffing smouldered on afterwards; no threshold is in hand); what had burnt for half a minute or more comes back by its coals within a minute, what had just caught stays out. The gas of a burst in a room that burns goes into that room's air: its heat, and the oxygen it still burns with. What the piece it stands in cannot hold without growing hotter than 1500 K goes on to those beside it, and the rest leaves with the gas: half a tonne of TNT in a burning house leaves it air. A hole it breaks feeds the fire by itself. Where no fire is, the air is not this law's.

**What is burnt holds by no edge,** and a fall that begins later knows what fire has eaten (`nothingHangsWhereAHouseHasBurnt`: three houses, nothing hangs).

**How long a house takes** (**P**, the scenes of `tools/exam.py` watched for up to 25 minutes, `main` beside it): of a house of boards 485 blocks are gone in the end and of a stone house with floors of boards 392, as on `main` (484 and 392). Only later: the first is all alight after 5 minutes, half gone after 6, all after 9 (3 on `main`); the second catches after 5, is half gone after 11 and all after 13 (4 on `main`). Of a row of four brick houses 854 are gone after 14 minutes (584 on `main` after 5, still burning then). Nothing hangs in any.

**No tick waits for a great hall.** The longest piece of work in a hall of 121,000 places: reading it 2.6 ms (140 before), its air 1.4 to 6 (39 to 55 before), and a step of that air costs a third of what it did.

**Price** (**P**, `FireBench` with `LAB_FIRES=houses`, a hundred houses lit at once, the game at four times its pace, four cores, each pair in one session; s of the game's own threads, compiler and collector left out, and some 19 of them are the server at rest). After 13 minutes the law before this one took 71, this one 106 (150 when it came in). At its dearest minute it is cheaper (15 against 17), but it burns three times as long. So **G2** holds for every minute by the worst and
**misses by the sum: half as much again**. About a quarter of it is the fire's, twice what the old law's was; a half is the falls', which ask about a whole quarter of the town for each beam that goes. What burns through is therefore gathered by neighbourhoods of 256 blocks and quarters of a minute (`MOMENT`).
