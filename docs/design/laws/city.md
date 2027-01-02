# A whole city under one great burst

> **Being run again.** A fresh reader found that the push on floors by their edge and on walls end on never reached the building, and that the street gauges before a wall were compared with an unreflected wave. Both are mended in the code; the numbers below and in `results/` are from before. With the mend M3 is 5 of 11, and the new ruin is heavier from 5 psi on.

For those who write the code. The trial is `probe/build-city`, outside the game; its mark was written before any run ([MARK.md](../../../probe/build-city/MARK.md)). Everything is in-game: blocks, houses of blocks, a made-up town. **P** measured here, **R** reasoned, **G** guess. Laws: commit f7cf58494 of `claude/laws-lead`; `Stand` and `Break` are the same on cdd733443. Machine: a cloud virtual machine, 4 threads, 15 GB, Java 21, no card.

## 1. Answer
**In time, yes. The right ruin, not yet. Today's planner stays.**

| Line of the mark | Got | |
|---|---|---|
| M1 near a player (64 m), the last house ≤ 1 s behind | 0.05 to 0.40 s in six scenes, sudden or said ahead | met |
| M1 all in memory ≤ 120 s | worked in 76 to 106 s on 3 workers; written by 118 s at real wave speed, **122 s** at the game's default 0.6 (1 Mt, 5 psi, 20 µs a block) | met, **missed by 2 s** in that row |
| M1 12 cores | reckoned only: see 3 | **not proven** |
| M1 the world's thread, memory | 10 ms a tick and one piece over; 20 MB over the land | met by the model of the writer, not in the game |
| M2 one ruin for 5 orders and numbers of workers, two bursts | 10 of 10 in a smaller town, and the whole city alike on 3 and 4 workers | met |
| M3 published damage, 10 of 11 cases | **6 of 11**; today's planner 6 of 11 | **missed** |
| M4 a dense street within 1.5 times of the gas equations | TNT: **0 of 32** pushes, 0 of 32 peaks; nuclear: 28 of 28 pushes, 12 of 28 peaks | **missed for TNT** |
| M5 nine storeys ≤ 150 ms | **194 ms** panels, **272 ms** on posts, in the run | **missed** |
| M5 a longer push never takes less, 2 % | **5.2 %** once (wood, 35 kPa), else 1.8 at most | **missed** |
| M5 a short push is TNT's law to the block | **no**: 71 for 83, 85 for 114, 20 for 24 blocks with `Blown`'s gas off | **missed** |

**What "in time" leaves out.** Beyond 64 m the ruins come **up to 107 s behind the wave**, half of them over a minute, and a player sees that far. Today's rule for the nuke asks 1 s for all in view (`nuclear-world.md`); neither way keeps it here in a sudden burst. A warning does not help much: with all known at the burst the writing alone takes 95 to 118 s at 5 psi, at 20 µs a block and 10 ms a tick. The lines near a player count few blocks, 1400 to 7900.

## 2. What a nuclear wave asks of the law
1. **Rooms must fill.** The front looks behind a wall before it has broken a pane, so a room behind a broken window counts as shut for the whole push. For TNT's milliseconds that is nothing; over 1 to 4 s it takes houses down at 1.7 and 2 psi that stood (Glasstone 5.59, 5.68): with rooms shut the cases b, d and g fail. `Blow` presses a wall by the difference of its sides and fills each room through doors, panes and broken walls (**P**).
2. **The reflected blow clears, the far side is pressed too, then the wind blows.** In `Blow` all three are nothing for a short push.
3. **Brick and walls that bear stand too strong.** All five misses break too little, and rooms, steps and the front indoors do not change that (`damage-*.txt`). It is the fault the strength table has already (#1699). For `laws-lead`, not mended here.
4. **Which way a house stands decides too much:** wood at 3 psi loses 17 % with its long side along the wave and 100 % across.
5. **Houses hardly shade each other in a long push.** Alone on bare ground, 0 to 17 % of the lost blocks are other ones at 1 Mt, up to 46 % at 15 kt and 3 psi (**P**, `shade.txt`).
6. **Land not in memory.** With only 160 m round the place known, 0 to 5 % are other ones at 1 Mt, 1 to 10 % at 15 kt, but 40 % in one place of six. What is kept to work late land is 15 MB a burst.
7. **Far from the charge** the fields cost 0.5 to 1.0 s whether it is 1.2 or 5 km off, and the wave is on its way longer than that.

## 3. Speed
Town: 2 x 2 km, 5642 houses, 186 of nine storeys, 7.4 million blocks, all taken to be in memory (`rush-*.txt`).
- **No flight:** the wave's own way is the warning. Near a player first, then in the order of the wave.
- A house costs 40 to 56 ms: walls in time half of it, the front's box a quarter, `Stand` a quarter. On the same houses today's planner takes some 30 ms where the new way takes 60 to 120 (`beside.txt`; one after the other, not in a race).
- **12 cores.** With 11 workers all is worked some 3 times sooner by the model. Its check at 3 workers proves nothing, for it is made of that run's own times. From the 3 workers' times it says 78 s for 4 workers; the run took 89. So it is too kind, by 13 % already there.
- **The writer is the wall.** Today's own in the game here: 0.8 to 2.3 ms a chunk. Today's planner on this machine, 15 kt sudden over a dense city: 30 s after the burst 2350 of 3209 chunks in view still whole (`today-sudden.txt`).

## 4. The ruin beside today's
Panes left out, mean over seven kinds of house and both yields (**P**, `beside.txt`):

| psi | 1 | 2 | 3 | 5 | 8 | 12 | 20 |
|---|---|---|---|---|---|---|---|
| today | 9 % | 16 | 32 | 61 | 76 | 85 | 97 |
| new | 0 % | 1 | 5 | 17 | 45 | 60 | 84 |

Today takes too much at low pressure (wood at 1.7 psi: 47 to 57 % where the house stood) and of concrete frames near the burst; the new way too little of brick. Put in now it would show as a far weaker nuke. **So the move waits for the law, not for speed.**

**A dense town at 1 t (#1668).** Between rigid houses 12 m high with streets of 6 m the gas equations in three dimensions keep 0.9 to 2.2 times the open push; the new front keeps a fifth of it (`street-tnt.txt`). So of the two **today's is nearer the truth**, and the 56 % are the front's loss. From 18 m on the solver in the open is within 9 % of the measured push, its peaks 9 to 31 % low (`street-open.txt`). Real houses break and take some of the wave; that was not run. It is T15's fault again, in the street: walls keep a front from spreading, and the front does not know it.

## 5. What the nuke gives and hears, and the move in steps
As section 12 of [foundation.md](foundation.md) has it, with two additions: the push must be said as peak *and* length by distance, for both decide; and the burst's height, for the curve goes by distance along the ground beyond the Mach stem. Each step can be played, behind the developer's switch.

| # | Step | Passes when |
|---|---|---|
| 1 | `laws-lead`: brick and bearing walls; the front between walls | M3 10 of 11, M4 within 1.5 times |
| 2 | Long pushes behind the seam in `mod/laws`: rooms that fill, one wall loop for gas and wave | a short push gives TNT's blocks; M5 |
| 3 | The nuke gives its curve and hears "broken"; only houses within 64 m of a player, the rest today's | ≤ 1 s behind in the game; no seam to be seen between the two |
| 4 | The writer by whole chunks in the wave's order | all in view ≤ 1 s at 90 s of warning, ticks within budget |
| 5 | The whole city, said ahead in flight; land not in memory as debts | exam T12 |
| 6 | `Blast`, `Collapse` and `RuinPlanner` go | nothing asks them |

Step 3 leaves two laws side by side for a time, which shows if they differ as in section 4: it comes after step 1, never before.

## 6. Not shown
Nothing ran in the game but today's planner and its benches. Falls, dust, light, packets and trees; craters; bursts in the air over the town (only as single houses); hills and cellars; a city that changes during the flight (proven for TNT, [fast.md](fast.md)); players' own builds: ten kinds of house stand here. Case i counts the concrete only.
Tried and left off: the front going on indoors (`-Dindoors=true`), the same verdicts. Two faults of my own were found on the way, a burst overhead that never arrived and sides that filled as slowly as the back; mending the second cost one case, 7 to 6.

## 7. Repeat
`probe/build-city/get.sh` once, then `all.sh` (an hour, nothing else running); each program says at its head what it does.
