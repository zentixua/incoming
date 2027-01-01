# Many houses with charges inside, at once

**Для автора**

1. Двадцать домов, в каждом взрывчатка, теперь рассчитываются меньше чем за две секунды вместо семи-двенадцати, а рушатся в них почти те же блоки.
2. Если взорвать сразу сто домов вокруг игрока, ближние опаздывают на полсекунды-две, а дальний край рушится через семь-девять секунд.
3. Если об ударе известно за полторы минуты, к взрыву успевает готовиться город почти из тысячи домов и многоэтажек, за три минуты почти из двух тысяч; когда все заряды разные, немного меньше.
4. Плохое: дом у самого предела может один раз устоять там, где раньше падал; заряд, запертый в обсидиановой комнате, считается в десять раз дольше обычного; первый взрыв после запуска сервера вдвое медленнее.
5. В самой игре это ещё не запускалось: обломки, свет и отправка блоков игрокам добавят своё время.

---

For those who write the code. The trial is `probe/laws-rooms`, on the law of `laws-lead` at bd4f1b9. Marks: **P** measured here, **R** reasoned, **G** guess. All is in-game. Machine for every number: a cloud virtual machine, 4 cores of an Intel Xeon at 2.1 GHz, 15 GB, Java 21, no graphics card.

**In short.** The air of the rooms is worked without rounds, by the same equations. Against the mark of section 1, judged on scenes drawn from the frozen commit 2fff10d:

| | Line | Got | |
|---|---|---|---|
| R1 | 20 houses ≤ 2 s on three workers | 1.40, 1.48, 1.35 s at 1, 4, 19 kg; **1.84** with 20 weights (older form 7.4, 8.5, 12.3) | met, once warm |
| R2 | no farther from the older form than its own half step, 0.65 % of the charge | **0.48 %** | met |
| R3 | no farther from the older form's quarter step than that form is, 0.88 % | **1.05 %** | **missed** |
| R4 | T2's blast lines: half the step 3 %, a quarter 2 %, no building over 6, T 3, turns, order, workers | 0.7, 0.6, 2.6, 0.0, 0, 0, 0 | met |
| R5 | heat closes to 1e-5 | 4e-7 in ordinary houses; **1.5e-5 in a shut room of thick concrete with 19 kg** (older 8e-6) | **missed there** |

## 1. The mark, written before any code of this task
Machine: the one that runs it, named beside the numbers. All is measured after the compiler has done its work; the first run after a start is told apart.

| | Line |
|---|---|
| **R1 speed** | 20 houses of 854 blocks (`Home`: wood, brick, stone in turn), a charge in each, three workers, the clock from the first call to the last answer: **≤ 2 s**, at 1 kg each, at 4, at 19, and with 20 different weights from 1 to 19 kg at 20 different places (so that nothing is shared). The worst of five runs counts |
| **R2 same ruin** | The sixteen blast scenes of [mark-t2.md](mark-t2.md) (four buildings: wood, brick, stone tower, flats; three places inside, one outside), 20 charges from 1 to 19 kg each, places and charges drawn from the hash of the frozen commit. `e(a, b)` is the mark's own measure. **e(new, old) ≤ e(old, old at half the step)** in the mean over the live scenes |
| **R3 towards the same end** | `e(new, old at a quarter of the step) ≤ e(old, old at a quarter of the step)`: the new form is no farther from what the old one tends to than the old one is |
| **R4 lawful by itself** | The new form sits T2's own lines for blasts: F1 shuffled and moved 0 differ; F2 turned and mirrored 0 out of the mark; F3 half the step ≤ 3 %, a quarter ≤ 2 %, no building over 6 %; F4; F5 T ≤ 3; F6. The same with 1, 2, 4 and 8 workers |
| **R5 account** | Heat closes to 1e-5 of what was given |

A miss is a miss, with its number.

## 2. What speaks against it, first
1. **R3 is missed by one house at one charge.** A wooden house, charge at 9 0 3, near 7 kg: the new form takes 441 blocks where the older takes 510, all of it, and the older's quarter step 509. It is the edge over which the house goes; at the next charge both take 509 or 510. That scene gives 3.4 % for the older form's 1.5; the other eleven are at most 0.4 worse than it, or better. The draw was not repeated.
2. **A charge shut in a room that never opens is dear:** in obsidian, 2 or 3 blocks each way, 19 kg, some 2 s of a thread, ten ordinary houses, for its air stays as hot as it was made for the whole 4 s of play and asks for short steps. Twenty such vaults miss the mark by far. No limit hides it; a room in which nothing changes any more could be let rest (**R**). Shut in one single block it costs 0.7 s.
3. **The first burst after a start misses R1: 3.4 s** (older form 9.6). A few small bursts in the background at start would warm it, as `fast.md` has it (**R**).
4. **The line with 20 weights is met by a tenth and no more.** The machine is rented and has slow spells of a fifth; in one of them the earlier state of the code took 2.65 s there. All twenty houses are of one shape, and the places are ten, used twice.
5. **One number was fitted.** The damping of a room's swing was a by-product of the older step; it is now a number, `SWING` = 0.05 of the law's step (section 4), chosen on a trial draw on the law before this one. On today's law the ruin hardly knows it (0, .025 and .05: 5182, 5173, 5077 blocks over the twenty houses), but the cost does: without it 3.1 s for 2.0.
6. Each building has its own charge and nobody else's: two charges whose gas or front meet in one house are not worked here, as they are not in the older form. Pressure in tunnels (T15) is left out.
7. What the game adds is in no number: copying the land, writing blocks, falling pieces, light, packets.

## 3. What it is
`Air.java` beside `Gas.java`, `Rooms.java` beside `Blown.java`, behind the same call: `Rooms.burst(world, blocks, x, y, z, kg)`. And the same to be left and gone on with: `begin`, `on(until)`, `answer`.

**Where the time went** (**P**, flight recorder, `Joined` on the older form): the air 68 %, the same charge on bare ground 10, the longest step 8, the front 6, `Break` 6. The air spent its time in rounds: each step solves for the pressure at its end, twice, and carries mass and smoke by some seven rounds each.

**What others do.** Solving for the pressure ([Kwatra and others 2009](https://portal.mardi4nfdi.de/wiki/Publication:1025167), the older form's source) is there to be free of the limit sound sets to a step; it pays where the flow is far slower than sound ([a survey of such solvers](https://arxiv.org/pdf/1608.08513), read as a search excerpt: over a tenth of sound's speed the limit "is not a problem"). Codes for blasts step explicitly ([blastFoam](https://github.com/hanli94/blastfoam), by its description). Here the older step is 0.8 ms in the mean (wood, 1 kg) and one without rounds may be 0.6: the rounds bought next to nothing.

| Changed, one at a time | What it does | The ruin |
|---|---|---|
| **No rounds.** Speeds from the pressure as it is, then the air by those speeds, staggered in time; the step by what the quickest swing allows, `dt (dt + 2 tau) <= 1 / rate^2` | 80 ns a block and step to 17 (**P**, `Kernel`) at about as many steps, 0.8 to 1.3 times | the same equations and borders, so the same end as steps shrink; section 5 |
| Short loops of at most six arrays | the compiler leaves longer loops unrolled and works one block at a time: 1.5 times | the same |
| Motion kept by blocks and not by faces; no smoke carried once it has burnt out | 17 to 14 ns | the same within what a step does; **a game that wants the smoke later sets `carries`** |
| Bare ground worked by a quarter, its mirror given back; once when many ask at the same time | 2 to 2.8 times less of it | the same to the last bit (`Mirror`: 0 Pa) |
| The blocks read once into plain memory; the front worked as far as the building reaches, not 60 m; only what stands beside a lost block looked at again | some 0.1 s of a thread a house | the same numbers of blocks at 1, 19 and mixed weights. A wall that has borne a push is not asked about the same push again. A charge of 400 kg in a house 110 long now reaches past 60 m, where the older front stopped (attacker: 537 lost for 489) |
| Layers of ground and sky are not swept | a seventh less | the same numbers of blocks |

Larger pieces of air where no wall is near were **not** needed and not tried: the trap of round 9 is not touched.

## 4. What the older step hid
On the law before bd4f1b9 a wall added up each pressing half of a room's swing and skipped each sucking half, so it broke by how long the room rang; and the older air damps the ringing by its step (`late` = .55). So light charges climbed as the step shrank: 124, 140, 165 blocks in wood at 1 kg, and 234, 230, 234 with the damping off (**P**). The step was a number of the law in disguise. Told to `laws-lead` on #1683; suction now gives back what pressed, and both forms stand still: 142, 142, 142 and 141, 142, 142, 142 (**P**, `Towards`).

In the new air the damping is a number apart (`tau`), so a finer step leaves it alone. The gas equations cannot say what it should be: up to 0.1 s all of 0, .05, .1 and .2 give 67 of 70 readings within the line, as the older form does, with the same three misses (**P**, `wall.sh`). It works only later. Real walls swallow 3 % (brick) to some 28 % (a wooden lining) of a low sound at each blow ([table](https://sengpielaudio.com/calculator-RT60Coeff.htm)), so a number by stuff could take its place (**R**).

## 5. The ruin
16 scenes, 20 charges each (**P**, `SameRuin`, `results/same-ruin.txt`; `Mark`, `results/mark-new.txt`), in per cent of the charge, 12 scenes live. Brick and flats: new to older 0 to 0.3, in six scenes; stone tower 0.3, 0.0, 0.6; wooden house 3.6, 0.0, 0.9, where the older form is 0.9, 5.3, 1.3 from its own half step. T2 does not count a difference of less than 3 blocks in a cube of 4.

Home at three weights, the whole call: wood 141, 514, 854 for 142, 513, 854; brick 12, 70, 201 for 12, 73, 201; stone 43, 204, 538 for 43, 204, 540; the moments of what falls within some hundredths of a second (**P**, `AsOlder`).

The same judgement on the law before this one, drawn from d8b3be9: R2 0.33 % for 0.85, R3 1.45 % for 1.52.

**What a fresh attacker broke** (on the law before this one). Mended and kept as a check (`Shut`): a charge below the floor of the worked air gave no numbers at all and nothing fell; one shut in a single block took 33,800 steps, now 4,200; an answer asked too early was given half. Left, and the older form's too: a charge put *into* a solid block gives its heat to nobody; a list with blocks in it twice never ends (`Stand`); **panes go in a house whose charge is shut in obsidian** (6 on today's law), for the bare ground's suction is taken off where no gas ever came, and minus a suction is a push. Held: 70 buildings of their own by chance, 92 blocks apart in all where the older form is 194 from its own half step; turns, mirrors, moves to ±1e9, threads, working in little pieces, 0.1 to 100 kg, halls, corridors, charges above roofs: no step came unstable. The port to today's law was not attacked again.

## 6. The speed
Twenty houses of 854 blocks, a charge in each, three workers; five runs after three (**P**, `Houses`, `results/houses.txt`):

| | the worst of five | a house, thread | older form |
|---|---|---|---|
| 1 kg each | **1.40 s** (the first after a start 3.4) | 0.20 s | 7.4 (9.6) |
| 4 kg | **1.48** | 0.18 | |
| 19 kg | **1.35** | 0.18 | 8.5 |
| 20 weights, 1 to 19 kg | **1.84** | 0.25 | 12.3 |

With different weights each needs its own bare ground, a third more. About a tenth of it all is asking when each falling block falls (`falls`).

## 7. A hundred houses, and a city
Late is a block by the clock when it is known to be lost, less the moment the law says it goes. Three workers, all let off in one moment. Within 64 m of the player first, a little of each in turn; the others outwards (**P**, `Crowd`; `results/crowd.txt`).

| 100 houses every 24 m, nobody warned | near, 24 houses: middle, last | all: middle, last |
|---|---|---|
| 1 kg each | 0.5, 1.6 s | 3.4, 7.5 |
| 4 kg | 0.6, 1.5 | 3.3, 7.4 |
| 19 kg | 0.9, 1.8 | 3.4, 7.8 |
| 1 to 19 kg | 1.0, 2.2 | 4.6, 9.1 |

**Counted as all round the player, the hundred are late:** with all of them taken in turn 2.3 to 2.7 s in the middle, 7.2 to 7.3 the last, 68 to 79 % of the blocks over 2 s. Some 24 houses near him is what stays on time.

**A city,** seven houses in ten and three blocks of flats (2383 blocks) in ten, every 32 m, a charge in each, nothing changed during the flight (`results/city.txt`):

| Buildings, charges | known before | ready at the burst | late |
|---|---|---|---|
| 1000, 4 kg each | 90 s | 99 % | the last by 0.9 s |
| 1000, 1 to 19 kg | 90 s | 88 % | the farthest 12 %, up to 13 s |
| 1000, 1 to 19 kg | 180 s | 100 % | none |
| 2000, 4 kg | 180 s | 97 % | up to 6 s |
| 1000, 4 kg | not at all | 0 | near 0.4 s in the middle; the last after 90 s |

**The largest on time** (by division from these rows, **R**): some 980 buildings at 90 s and 1930 at 180 s with one weight of charge; some 870 and 1700 with all different. That is 11 and 9.6 buildings a second on three workers. Everything near the player was ready in all of them. Not in it: players who change blocks during the flight, which spoils answers ([fast.md](fast.md), section 5; `Crowd` does not ask whether an answer still holds), and one great charge over the whole city, whose gas in rooms the law does not say yet (foundation, section 10).

## 8. To take it over
`Rooms` for `Blown`, `Air` for `Gas`; only `Gas.RHO0` and `Gas.Land` are still used from there. `peak`, `lasts`, `comes` and `fine` 0, by which `Ahead` names an answer, are kept. `begin`, `on`, `answer` are for working many houses in turn.

```sh
cd mod && ./gradlew :effects:joltData && cd ../probe/destruction-law && ../../mod/gradlew -q classpath    # once; then as run.sh's header says
cd ../laws-rooms && ./run.sh Houses 20 3 1,4,19,0 new 3 5        # the speed
./judge.sh                                                        # everything on this page, 45 minutes, nothing else running
```
