# A whole city under one great burst

For those who write the code. The trial is `probe/build-city`, outside the game; its mark was written before any run ([MARK.md](../../../probe/build-city/MARK.md)). Everything is in-game: blocks, houses of blocks, a made-up town. **P** measured here, **R** reasoned, **G** guess. Laws: commit f7cf58494 of `claude/laws-lead`, where `foundation.md` and `fast.md` lie too; `Stand` and `Break` are the same on cdd733443. Machine: a cloud virtual machine, 4 threads, 15 GB, Java 21, no card.

## 1. Answer
**Near a player in time, yes. The right ruin, no. Today's planner stays.**

| Line of the mark | Got | |
|---|---|---|
| M1 near a player (64 m), the last house ≤ 1 s behind | 0.10 to 0.40 s in six scenes at real wave speed, sudden or said ahead | met, by a model of the writer |
| M1 all in memory ≤ 120 s | worked in 81 to 108 s on 3 workers. Written, at the mark's 20 µs a block: 1 Mt, 5 psi **135 to 140 s**; 15 kt 115 to 122 s; 1 Mt, 2 psi 71 to 85 s. At 8 µs none over 108 s | **missed** at 20 µs |
| M1 12 cores | reckoned only: section 3 | **not proven** |
| M1 the world's thread | 10 ms a tick and one piece over, 22 at most; the model is made so | not tried in the game |
| M1 memory ≤ 2 GB | 20 MB are kept after a burst; the peak was not measured | **open** |
| M2 one ruin for every order and number of workers | 5 ways and 2 bursts in a smaller town, 3 and 4 workers in the whole one: the same | met |
| M3 published damage, 10 of 11 cases | **5 of 11**; today's planner 6 of 11 | **missed** |
| M4 a dense street within 1.5 times of the gas equations | TNT: push **2 of 32**, peak 0 of 32; nuclear: push 28 of 28, peak 20 of 28 | **missed for TNT** |
| M5 nine storeys ≤ 150 ms | 190 to 203 ms on panels, 242 to 244 on posts, in the run | **missed** |
| M5 a longer push never takes over 2 % less | 0.4 % at most | met |
| M5 a short push is TNT's law to the block | 71 for 83, 85 for 114, 20 for 24, 20 for 30 with `Blown`'s gas off; with it 71 for 191, 85 for 312, 20 for 67, 20 for 64 | **missed** |

**What "near a player" leaves out.** Beyond 64 m the ruins come up to 126 s behind the wave at 5 psi, half of them over 75 s, and a player sees that far. The rule for the nuke asks 1 s for all in view (`nuclear-world.md`). Today's way does not keep it here either in a sudden burst: 27 s after 15 kt over a dense city 782 of 3209 chunks in view are still whole, waiting up to 24 s (`today-sudden.txt`). A warning of 90 s takes 1 to 14 s off, for then the writing alone is what is late. The lines near a player count 2500 to 7900 blocks.

## 2. What a nuclear wave asks of the law
1. **Rooms that fill.** The front looks behind a wall before it has broken a pane, so a room behind a broken window counts as shut for the whole push: nothing for TNT's milliseconds, much for 1 to 4 s. `Blow` presses a wall by the difference of its sides and fills each room through doors, panes and broken walls. **It is the truer picture and not the better score:** shut rooms have 6 of 11. They take brick at 5 psi as they should (66 to 72 %) and too much at 1.7 and 2 psi; filling turns both round. Filling spares what should go, or the strengths are right only for shut rooms: which, is open.
2. **The reflected blow clears, the far side is pressed too, then the wind blows.** In `Blow` all three are nothing for a short push.
3. **All or nothing by the way a house stands.** Wood at 1.7 and 2 psi loses 4 and 8 % with its long side along the wave and all of it across; at 3 psi 17 % and all. Few walls break; `Stand`'s foot tips the whole house. Real ones stood at 1.7 (Glasstone 5.59).
4. **Two storeys of brick stand too strong:** 3 % gone at 5 psi, 24 to 33 % at 12, while five storeys go whole there. The floors are concrete; with wooden ones 14 to 17 % at 5 psi.
5. **Neighbours** (`shade.txt`): worked alone on bare ground, 0 to 19 % of the lost blocks are other ones at 1 Mt, 0 to 30 % at 15 kt.
6. **Land not in memory:** with only 160 m round the place known, 0 to 4 % are other ones at 1 Mt and 0 to 8 % at 15 kt, but 40 % in one scene of twelve. What is kept to work late land is 15 MB a burst.
7. **Far from the charge** the fields cost 0.4 to 1.3 s whether it is 1.2 or 5 km off; the wave is longer on its way.

Points 3 and 4 are for `laws-lead` and are not mended here.

## 3. Speed
Town: 2 x 2 km, 5642 houses, 186 of nine storeys, 7.4 million blocks, all taken to be in memory (`rush-*.txt`).
- **No flight:** the wave's own way is the warning. Near a player first, then in the order of the wave.
- A house costs 42 to 57 ms: walls in time half of it, the front's box a quarter, `Stand` a fifth. On the same houses, one after the other, today's planner takes some 30 ms where the new way takes 60 to 137 (`beside.txt`).
- **12 cores.** The check at 3 workers proves nothing, for the model is made of that run's own times. From them it says 73 s for 4 workers; the run took 87. So it is too kind by a sixth already there. Where the writer is what is late, more workers change nothing.
- **The writer decides.** 20 µs a block is the mark's number. Today's own, measured in the game here, puts a chunk of 8580 changed blocks in 1.7 ms and one of 3343 in 0.3, which is 0.1 to 0.2 µs a block, without light and sending. So by whole chunks the wall may not be there (**R**): step 4 below.

## 4. The ruin beside today's
Panes left out, mean over seven kinds of house and both yields (**P**, `beside.txt`):

| psi | 1 | 2 | 3 | 5 | 8 | 12 | 20 |
|---|---|---|---|---|---|---|---|
| today | 9 % | 16 | 32 | 61 | 76 | 85 | 97 |
| new | 0 % | 1 | 5 | 35 | 51 | 89 | 95 |

Today takes too much at low pressure (wood at 1.7 psi: 47 to 57 %) and of concrete frames near the burst. The new way takes little below 5 psi and then whole houses. A mean hides that: at 5 psi wood and cabins are gone to the last block beside brick that lost 3 %. Put in now it would look worse than today. **The move waits for the law, not for speed.**

**A dense town at 1 t.** #1668 has the new front break 56 % *less* than today's ordinary blast (the mark says it the other way round). Between rigid houses 12 m high with streets of 6 m the gas equations in three dimensions keep 0.84 to 2.2 times the open push; the new front a quarter of it in the mean, and on the diagonal a tenth (`street-tnt.txt`). So the new front loses far too much there (**P**), and today's is **probably** nearer the truth (**R**: today's was not put at these gauges, and real houses break and take some of the wave). From 18 m on the solver in the open is within 10 % of Kinney and Graham's push, its peaks up to 31 % low (`street-open.txt`). It looks like T15's fault, in the street: walls keep a front from spreading, and the front does not know it. The nuclear push is right there, over the 0.45 s that were run of its 0.75.

## 5. What the nuke gives and hears, and the move in steps
As section 12 of `foundation.md` has it, with two additions: the push must be said as peak *and* length by distance, for both decide; and the burst's height. Each step can be played, behind the developer's switch.

| # | Step | Passes when |
|---|---|---|
| 1 | `laws-lead`: the foot of light houses, brick of two storeys, the front between walls | M3 10 of 11, M4 within 1.5 times |
| 2 | Long pushes behind the seam in `mod/laws`: rooms that fill, one wall loop for gas and wave. **In:** [long-push.md](long-push.md) | a short push gives TNT's blocks: yes; M5: no, nine storeys take longer |
| 3 | The nuke gives its curve and hears "broken"; only houses within 64 m of a player, the rest today's | ≤ 1 s behind in the game; no seam to be seen between the two |
| 4 | The writer by whole chunks in the wave's order | all in view ≤ 1 s at 90 s of warning, ticks within budget |
| 5 | The whole city, said ahead in flight; land not in memory as debts | exam T12 |
| 6 | `Blast`, `Collapse` and `RuinPlanner` go | nothing asks them |

Step 3 leaves two laws side by side for a time, which shows if they differ as in section 4: it comes after step 1, never before.

## 6. Not shown
Nothing ran in the game but today's planner and its benches. Falls, dust, light, packets and trees; craters; bursts in the air over the town (only as single houses); hills and cellars; a city that changes during the flight (proven for TNT, `fast.md`); players' own builds: ten kinds of house stand here. Case i counts the concrete only.

Known in `Blow`, left: a wall passed over by the early exit has not gathered its push if a neighbour's fall later makes it weak (some 0.5 % of the blocks); a push on faces that open only during the burst does not reach the building. The front going on indoors (`-Dindoors=true`) was tried: 4 of 11.

**What a fresh reader broke.** The push on floors by their edge and on walls end on never reached the building: mended, 6 of 11 became 5 and the ruin heavier from 5 psi on. Gauges before a wall were held against an unreflected wave: mended. Shut rooms were told one-sidedly. Every number here is from after the mends, which the reader has not seen again; the count and the small town's 132,688 blocks are what the reader's own mend gave.

## 7. Repeat
`probe/build-city/get.sh` once, then `all.sh` (over an hour, nothing else running); each program says at its head what it does.
