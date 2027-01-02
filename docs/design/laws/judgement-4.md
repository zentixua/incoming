# Fourth judgement: **does not stand**

Judged by the exam's section 5 and the owner's words. Everything is in-game. The [first](judgement-1.md), [second](judgement-2.md) and [third](judgement.md) judgements were read after my own first view. T15 is taken as #1686 reports it. The texts are judged as of fc3cab2, with the nuke's table and the weight of a TNT block.

**In short.** The solid that failed three times is mended: it has one answer, turned, moved or shuffled, and no step of its own. Language, account, waiting and saves held again. What fails now is the joining of blast and building: whether gas exists is decided by a box drawn round the building, so a fence post in the yard changes the ruin up to fortyfold. Beside that, the trials that need no game were not passed, and the texts say so only in part. Steps 0a, 0b and 1a may start; nothing I found asks for a frozen name to change.

## Grounds, worst first
1. **Fatal, X5: inside and outside are two answers, and a lamp post chooses between them.** `Joined` works air only if the charge lies in the box round all blocks of the building (`boolean roof = c[0] >= lo[0] && ...`); outside it only the front acts. A wooden house of 510 blocks, charge 2 blocks outside its wall:

   | | 1 kg | 5 kg | 19 kg |
   |---|---|---|---|
   | nothing in the yard | 3 lost | **12** | 14 |
   | a lamp post 4 blocks behind the charge | 12 | **510** | 510 |

   To repeat: `Twenty.village(BOARDS, BOARDS)`, charge at 5 0 -2, two logs at -3 0 -6 and -3 1 -6 (`Joined` of fc3cab2). Brick: 2, 8, 10 against 9, 12, 43. One *fence post* turns 6 lost into 24 (3 kg, 3 off). Beside a porch, 5 kg moved by one block over the edge of the box gives 35 or 6. I do not know which answer is right, and no program of theirs asked. All joined runs with a charge outside (4 of T2's 16 scenes, all four "dead"; cabin, glasshouse and rampart of the twenty) rest on the version without gas. The tenth attack named this family (its no. 4); the cure moved the border from "a roof over the charge" to the box. Foundation section 10 has "which air has walls round it" as an open row, but not that a whole house hangs on it, and section 6 says another rule ("within one cube of a wall").
2. **Fatal, X11: T2 is not passed by its own mark, and the foundation does not say so.** F7 stands under "Fatal" in mark-t2.md and is missed twice (11 of 12 blast scenes live, 5 of 6 others). proof.md says it. foundation.md, section 10, prints the numbers that pass, leaves F7 out, and calls the step "the step that passes T2". The owner is told only "2,3 процента". Also: turns and moves (F1, F2) ran on an earlier step and another draw than F3 to F6, so no one state ever sat the whole mark; workers, speeds and the move by 10⁷ were not run; the cells of front and air were not refined, and that is not named, as the mark asks.
3. **Fatal, X11: T15 failed** (2 of 24 peaks in a tunnel, 1 of 13 with two ways out). Said openly in all three texts. It needs no game.
4. **Fatal by reckoning, X9: charges in houses, and both texts quote a cost that is not theirs.** "5 to 10 s of a thread a house" (foundation, sections 6 and 10): their own `joined-houses.txt` has 10.9 to 17.0 s; I got 10.7 to 18.7. The 4 to 7 s for a hundred charged houses, which the owner reads as "секунд на семь, а может, и больше", come from laws-fast, whose air steps 2e-4 s where the joined law now steps 2.5e-5: **eight times coarser**, and with the solid that was given up. With today's numbers a hundred such houses on three workers take some 400 s, with the quicker arrays some 130; T1 allows 120. The row's own mark (20 houses in 2 s) is missed some 40-fold, or 13-fold.
5. **The exam's count is not reached, by the authors' own marks:** 29 threes where 30 pass, eight twos where seven pass. proof.md says it. foundation.md, which earlier rounds had made say it at its head, no longer does, and the owner's text does not mention that there is an exam with a pass mark.

Grounds 1, 2 and 3 wait for no building. Alone, T1, T4 to T7, T11 with people and T12 would have meant "stands with these open points".

## What I repeated
Copies, 4 threads. "Own": buildings, charges or seeds the authors did not use.

| What | Claimed | Got |
|---|---|---|
| `Run` of solid c | 47 of 50 | 47, but other misses than `results/run.txt`: that file and the table in solid-c.md are of an older law |
| the twenty; roads a and c | 27 of 28; 74 of 78, 30 of 32 | the same |
| `Joined`, three houses, 1, 4, 19 kg | 201, 524, 677; 8, 69, 391; 77, 246, 535; sums to 1e-13 | every number the same |
| **own: seven buildings of mine, 21 joined runs, turned, moved and shuffled at once** | no difference | 0 blocks differ in 21 of 21, at today's step |
| own: burst 12 t, player at 130 40 | near ≤ 2 s | 0.54 s in the middle, 0.77 at most, all in 2.5 s; the same ruin in both orders |
| `Kill`, own 20,000 kills | 0 faults; controls 11382, 19875 | 0; 11362, 19862 |
| `All`, own seeds | 16 of 16; control 10 | 16 of 16; control 7 |
| `Ahead`, own 13 kg, 3 runs a row | the same end; 7.3, 3.4, 0.1 s left | the same |
| `Liquid`, `Scenes` | tables; 26 of 26 | the same |
| `Near` at 0.5 m | an advance is right within 2.3 | the same picture |
| `weight/run.sh` | kills within 1.1, 2.1, 4.1 m at 1, 4, 19.2 kg; the game 4.3 | the same; honest, and well put to the owner |
| own: untouched, ten buildings | nothing falls | 0 blocks |
| own: nested holes, 2740 pairs | rarely more loss, less ruin | 8 clearly so, worst 142 of 210 |
| own: T2's sweep, seed 51ab7e, five inside scenes, 500 runs | half the step 2.3 %, a quarter 1.6, roughness 1.7 over all | wood 2.1, 1.3, 1.9; brick 0.7, 0.9, 1.0; **stone tower, three scenes: 3.4, 5.6, 3.7** |

**The stone tower does not settle:** a quarter of the step moves it more than half did, and roughness is over 2, which the mark's own table calls noise of the solver. Two of its three rows go back by over a tenth (391 to 315, 403 to 347). Five scenes, three of them the worst building, are no sitting of the mark, which takes the mean of all; but the joined law is not free of its step there, whatever the solid is.

**Own buildings, 1 kg:** brick L-house 7 and 13 of 525; stone keep with board floors 224 of 972; barn 284 of 487; one-room starter house 189 of 204 (and 177 at 2 kg); ten-storey glass tower 153 of 4190; obsidian bunker 0, also at 19 kg; a house on a floating island goes, the island stays.

**Where the solid is still wrong, and is not told:**
- **Gaps are too easy to span.** A brick house of 13 × 9 with two storeys, the whole ground floor mined but its four corner columns, one block thick: **2 more blocks fall.** A row of bricks one high spans 15 blocks; by hand that is some 3 MPa in bending where their table gives brick 1.7 and the law a tenth of it. The attack's no. 8 had it; proof.md's list "left" names only the arch. Their own mined rows show it too: 0 falls until one end wall alone is left, median gap 1.00 (a flaw by their mark, not reported).
- **Thickness does not help a mast.** Of logs, 20 high: 1, 2 and 3 thick all go over at 31 m/s, 4 at 35. That is the "stood in 20 m/s" floor. solid-c.md still prints 31, 68, 136. Braces of the shed: 0.77 g bare, 0.80 braced; solid-c.md prints 1.16 and 4.4. The frame's slants do work (0.15 and 0.51).
- **All or nothing.** A tree house on a trunk 2 × 2: half a kilogram on its floor knocks out 23 blocks, none of the trunk, and all 210 fall "by the foot". A stone deck of 9 on two end walls loses its middle post: deck *and* both end walls fall. The arch is one case of this and not the only one.

## Marked proven, and is not; the texts against each other
1. "Said ahead … **P**, with the real front, air and solid" (section 5): `Ahead` runs `House` and `Solid`, the solid that was given up. With the chosen one it was not run; the new table on the nuke rests its "proven on a street and 254 houses" on the same old solid.
2. [core], 26 of 26: its island scene still proves that of two parts of 60 and 120 the smaller **falls**. Foundation section 6 and the owner's question 8 say both hang. The program tests the thrown-out rule.
3. proof.md, S1: 189 lost, 2 in the other half; result file, foundation and owner: 201 and 14.
4. "Of other authors'" and «чужие 110: 104»: 32 of the 110 are the chosen law's own author's cases (30 of its 104). And the 104 are the law with a stand-in blast; joined, as the foundation has it, 102.
5. The owner reads in section 5 that fine settings decide nothing, in section 11 that they move the limit by 2.3 %.
6. "It was sat four times", followed by six numbers. Redrawing after each mend is what the mark prescribes; I count it no tuning. The bands of the twenty and the fifty were not changed after results; I checked the history.
7. X14 is met by counting 25 "things to say" of fifty methods. The 25 left out only read values; I accept it.

## The fatal rules
| | | |
|---|---|---|
| X1 | no 0 or 1 in the forty by their traces; S4 I lower to 2 (the mined house that stays up) | not broken; the pass count is missed |
| X2 | 21 of 21 own, `All`, both orders of the burst; real solvers under the waiting rule: step 1a | not broken |
| X3 | kills, sums of J and kg | not broken, outside the game |
| X4 | none found in language or laws; the nuke's fireball, cloud and ground dust stay its own models, since open air has no state: said openly, marked reasoned | holds |
| X5 | ground 1; also front in cells against blocks, up to 16 %, "not settled" by their own table | **broken** |
| X6, X7 | three answers; world and frame in each place | hold |
| X8 | untouched buildings stand; the idle game: step 1b | not broken |
| X9 | ground 4 | **broken by reckoning** |
| X10 | no waiting by design; not run | open |
| X11 | grounds 2, 3; T3 for the front only | **broken** |
| X12 | the language compiles with the JDK alone | holds |
| X13 | the box of ground 1 and the spans of walls are in their own attack report and not among the limits | **broken**, mildly: a page mends it |
| X14 | 10 laws, 16 quantities, 25 | holds |

## New scenarios
| # | Scenario | Trace, one number | Mark |
|---|---|---|---|
| 1 | TNT by a fence outside a wooden house | Front, or Front and Flow: 12 or 510 of 510 at 5 kg | **1**: it depends on the post |
| 2 | Ground floor mined away but for the corners, a mod asks | Bear: 2 of 366 fall over a gap of 11 | 2 |
| 3 | One TNT in a tree house | Break, foot: 210 of 210 | 3, a surprise |
| 4 | 19 kg in an obsidian bunker | nothing breaks: 0 of 209 | 3 |
| 5 | A house blown up on a sky island | 83 of 482, all of it house | 3 |
| 6 | A footbridge loses its middle post | deck and both end walls, 63 of 63 | 2 |
| 7 | A player in a mine corridor, TNT 5 blocks off | push right within 1.44, peak 2 to 4 times low: harm wrong | 2 |
| 8 | TNT on both sides of a wall in one tick | two faces, equal: 0 net push | 3 |
| 9 | Snow piles up on a glasshouse | put, lies, Press: 1 m of 300 kg/m³ is 2.9 kPa | 3 |
| 10 | A sealed boiler over a fire | Warm, Turn, Press: 1 kg of steam in 1 m³ at 373 K, 172 kPa | 3 |
| 11 | Charcoal in a shut pit | Turn without air; `becomes` | 3 |
| 12 | A row of brick walls falls like dominoes | which way a part falls and what it hits beside it is Move, never joined | 2 |
| 13 | A lift cabin races down its shaft | room that is filled, for a frame; no trial had one | 2 |
| 14 | TNT dropped down a full well | the water's curve is data, not worked out | 2 |
| 15 | A rope bridge, one rope cut | ties between blocks that are not neighbours are foreseen | 2 |
| 16 | Thermite on an iron roof | heat over time, Turn: 4 MJ melts some 3 kg | 3 |

## Fifteen questions, answered from owner.ru.md alone
| # | Question | The text says | By the evidence |
|---|---|---|---|
| 1 | TNT went off outside, by my wall. What is left? | nothing; all examples are inside | **breaks it** (ground 1) |
| 2 | I leave my house on four corner posts and ask. Does it fall? | what the only support held falls | **wrong** in brick: 2 blocks |
| 3 | A hundred TNT in a village's houses: how long? | some seven seconds, perhaps more | **wrong**, minutes |
| 4 | My stone castle and one TNT? | wood and brick only; the third judge asked | none; a quarter of my keep |
| 5 | My tree house? | "a small hut: no" | right, not that the trunk goes |
| 6 | Is a thick pillar stronger? | nothing | none; often not |
| 7 | Does obsidian hold? | nothing; asked before | none; it does |
| 8 | How many players can a server carry? | nothing; asked twice before | none |
| 9 | How large do saves grow? | nothing; asked before | none |
| 10 | Did it pass your own exam? | three judges said "not yet"; no count | half an answer |
| 11 | One block out of my house: does it fall? | "Нет" | mostly; a middle post takes 71 of 972, a corner post of a ten-storey tower 325 |
| 12 | Two TNT in one heap? | as one large | right |
| 13 | Does a shut room put out its fire? | yes | right, in the draft |
| 14 | Floating island cut in two? | both halves stay | right: 0 fall; its strip one wide falls |
| 15 | Can I call off a burst I announced? | nothing | none; the design can |

Two wrong, one that breaks it, five with no answer. The text is otherwise clear, and honest about tunnels, shaking, the arch and that nothing ran in the game.

## The least that would change the verdict
Days of work outside the game, none in the language.
1. **One rule for where gas is worked, no box.** Decides: a post, fence or porch that the blast does not need changes the house's loss by no more than 1 % of charge does; a charge moved over the border by one block no more than moved elsewhere by one; outside walls, shut and with a window, within 1.5 of the gas equations.
2. **T2 whole, on one frozen state at one step,** with outside scenes under that rule: F1 to F7, at least 12 of 16 and 6 of 8 live, and the tower's quarter step no worse than its half. If F7 is the wrong line, change it in writing before the draw.
3. **The front between walls:** T15 within 1.5 at every gauge.
4. **The cost at the step that passes:** the quick air joined to the law, 20 houses in 2 s on three workers; until then the true number in both texts.
5. **One scene from a two to a three** by a run (S37's shot through a wall and a door, or S27), and the count at the head of the foundation.
6. **Texts:** the seven points above; spans, masts and "all or nothing" among the limits; `Scenes` and `Ahead` on today's law; solid-c.md marked as of an older state.
