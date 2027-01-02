# Warmth and turning: the fires of the engine

The laws *Warm* and *Turn* (`foundation.md`, sections 4.3 and 6) as a real solver, in place of `fire/law/Fire` and `fire/law/Rooms`. Everything is in-game: blocks, rooms of blocks, air of rooms. Marks: **P** measured here, **S** a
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
