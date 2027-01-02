# More than one charge in a house and in a village

**Для автора**

1. Два заряда в одном доме, в соседних комнатах или один за другим теперь считаются одним правилом, а один заряд ломает ровно то же, что и раньше, блок в блок.
2. Две половинки в одном месте равны одному целому, порядок поджига в списке ничего не меняет, а второй взрыв видит дом таким, каким его оставил первый.
3. Плохо: стену, на которую с двух сторон давят поровну, закон всё ещё ломает, хотя в жизни она бы устояла; лекарство найдено, но оно меняет и обычный одиночный взрыв, поэтому решать не здесь.
4. Плохо: сто зарядов на деревню из шестидесяти домов считаются больше десяти секунд, рядом с игроком половина блоков опаздывает на три секунды и больше, а нужно было две на почти все.
5. В самой игре это ещё не запускалось: обломки первого взрыва во втором не участвуют, а склоны и туннели сюда не входят.

---

For those who write the code. The trial is `probe/laws-two`, on the law of `laws-lead` at b94c516. Marks: **P** measured here, **R** reasoned, **G** guess. All is in-game. Machine: a cloud virtual machine, 4 cores of an Intel Xeon at 2.1 GHz, Java 21.

**In short.**
| | Line | Got | |
|---|---|---|---|
| M1 one charge | the same blocks and moments as `Blown` | 125 of 125 with the law's own air; not with the quick one (section 2, 0) | met |
| M2 push, several at once | 9 of 10 readings within 1.5 times | **32 of 40**; 37 of 40 with the curve asked where the law asks it, half a block nearer. One charge has 57 and 61 of 80 in the same measure | **missed**; met only in the second measure |
| M3 one after another | the same | **37 of 55** (38). What the later charge *adds* to the first: 42 of 50 (44) | **missed**, by the first charge's own suction (section 2, 3) |
| M4 order; halves | the same to the block; 3 % | 0 of 120 and 0 of 120 differ. A block apart 2.4 %, a millisecond apart 1.7 % with the frozen law's air; **4.5 and 4.1 %** with the quick one | met with the one, **missed** with the other |
| M5 a later charge | first part to the block; at 10 s within 3 % of the ruin as found | 0 of 18 differ; at most 2 blocks of up to 510 | met; one step of 14 blocks between 1 and 3 s |
| M6 a gram | 3 % | 0.2, 2.1, 0.4, 0, 0 % at 0, 0.02, 0.1, 0.5, 2 s; 0.0 at all with the frozen law's air | met |
| M7 T2's lines | 3, 2, T 3, turns, order, steps back | 2.6, 0.4, 1.6, 0 of 168, 0, 0 of 12; with the frozen law's air 1.8, the quarter not run, 1.0, 0, order not run, 0. By building the wooden house has **7.3** where T2 allows 6 | met but for that |
| M8 two houses | 3 % in the mean, 6 in any; order the same | 0 to 2.3 %; **6.3 to 6.8 in any** at 7, 8 and 10 blocks; 0 of 12 villages differ | **missed by a hair** |
| M9 price | near within 2 s, nine in ten | **5.2 to 16 s** nine in ten, 2.6 to 3.8 in the middle | **missed** by three times and more |

## 2. What speaks against it, first
0. **The quick air here is older than the law's.** `QuickAir` is that of #1701 and has not what a stream loses behind an edge (`wide` in `Gas`). So by it one charge is not the plain law: #1728 found 141, 514, 694, 854 lost in wood at 1, 4, 8, 19 kg for 172, 508, 763, 854. M1 holds for `SlowAir` alone, and every number here told as the quick air's (M4 to M9, the village and its price) has to be run again once the quick air has the edge.
1. **Equal charges on both sides of a wall still break it.** One brick wall between two rooms, 4 kg in each at one moment: by the equations nothing pushes it, the law takes 22 of its 28 blocks (**P**, `Beside`). That is the frozen law's fault and not the joining's: it asks each face by its own push alone, though section 6 says otherwise. One line cures it (`-Dsides=2`: a wall is pushed by the difference of its two sides): 0 of 28 in wood, brick and stone. It is off, for it moves one charge too: 7.6 % of charge in the mean of eight places, 16.5 the worst. The twenty stay 28 of 28, the real cases of #1699 37 of 49, others' cases 73 and 25 become 72 and 26 (**P**). Told on #1683.
2. **The price.** 60 houses and 100 charges cost some 50 s of a thread, half of it air; near the player some 26 (**P**). So 2 s there need about 13 free threads, or a third of the work (**R**). Houses that share a charge are one piece of work for one thread: the event of eight houses in one of the villages took 16 s alone. Warning ahead helps as in #1701; it was not run here.
3. **After 0.1 s a small room with a door sucks too long,** with one charge already: from 0.1 to 0.2 s -280 Pa s for the equations' -18 (at 0.5 m they say -116, so they have not settled). All of M3's large misses are that. Told on #1683.
4. **A push is remembered until the whole air is calm.** Two charges of 2 kg in the brick house take 26 blocks 1 s apart and 12 at 3 s. In wood two of 2 kg fell all of it up to 0.5 s apart and leave 200 standing at 1 s, for a building is asked once by all it was pushed by until then. Real walls swing back within some tenths of a second (**R**); a cure belongs to the plain law.
5. **Two can do less than one.** Holes that the first has made let the gas of the second out. An attacker's scenes lost over 5 blocks less in 3 of 16, the worst 170 for 291 (wood, 1.1, 1.3 and 4.7 kg a second apart). That this is the cause is **R**.
6. **A charge that comes later can join two houses into one event,** and that event is then worked from its beginning. Of what the push had already taken up to 4 blocks are others (**P**, 6 of 6 cases at 0.3 s, none at 0.05). A game keeps what is gone, and the rest goes by the new answer (**R**).
7. Not there: pieces of the first burst lying in the room of the second; oxygen used up by the first; slopes (`laws-hill`), tunnels (T15); the game itself.

## 3. The rule, for section 6 of the foundation
> **Several charges.** All charges that reach a building are one event in one air and one clock. Each gives its heat to that air at its moment and sends a front of its own through the land as it stands then; those of one place and moment are one. What the walls add is said of all of them together: the same charges at the same moments are worked on bare ground, those near enough to meet there in one air, and a wall feels the one less the other. Fronts add up at a face by time under the two ceilings below, and each one's suction gives back what that front was over the gas.
> **A later charge** finds gone what the push took, and what lost its hold long enough ago to have dropped a quarter of a metre (0.23 s). A push still going on stays one question: a wall is asked by all of it, and the building too, once nothing presses. When nothing presses any more, all is at rest: the building is asked, the air is cold and still, and the next charge begins anew on the ruin. What is still to come has no say in what goes on before it.
> **Who belongs together.** What touches is a building. A charge's gas belongs to the building nearest to it and to all within 4 m/kg^(1/3) of it; buildings that share a charge are one event. To all others, as far as a pane would break, it sends its front alone. So nobody who begins first or last changes the end.

"Bare ground" for several is thus the same charges on the same ground without the walls, and not the sum of each alone. Added up it is right in a room (0.1 %) and in a heap of eight (0.2 %), and wrong for a row of six before a house: 32 %, 236 blocks for 354 (**P**).

**Hot air left behind does not matter.** By the equations a second charge in the hall or room where a first went off 1.5 s before pushes as in cold air: 786 and 839 Pa s after 50 ms. Kept hot in our air it did too little after 0.1 s (337 for 514), begun cold 477 (**P**, equations at 0.5 m). So the air begins cold, which is the simpler.

## 4. The push on walls
`Walls .25`: walls that never break, 35 scenes, the equations at 0.25 m with their fronts given back by the curve, as in [near]; kept in `results/equations-25.txt`. Without what burns on after the burst, in both.

| Push from the later charge's moment until 10, 20, 50, 100 ms, Pa s, law / equations | |
|---|---|
| two in one room, 3 and 8 m | 93/101, 83/112, 210/217, 389/422 |
| two rooms and a door, one in each | 100/136, 207/271, 568/595, 884/851 |
| 4 kg and 1 kg at two sides of a wall, the difference | 459/315, 765/576, 1405/1315, 1503/1641 |
| one in, one out, the difference | -52/-79, 95/249, 378/415, 245/224 |
| the same at two sides, 0.1 s apart: what the later adds | -113/-113, -226/-230, -453/-391, -286/-279 |

The misses at 5 ms are the block: the law asks the front in the middle of the air before a wall, half a metre nearer than the wall.

## 5. One after another
Blocks lost by two charges, the second so many seconds later (**P**, `later.txt`, all 24 rows there):
| | first alone | 0 | 0.03 | 0.1 | 0.3 | 1 | 10 | on the ruin as found |
|---|---|---|---|---|---|---|---|---|
| wooden house, two rooms, 2 kg each | 277 | 510 | 510 | 508 | 508 | 304 | 304 | 302 |
| brick house, two floors, 8 kg | 95 | 185 | 185 | 155 | 102 | 101 | 101 | 101 |
| stone tower, two places, 2 kg | 84 | 139 | 137 | 115 | 104 | 84 | 84 | 84 |
| flats, two rooms, 8 kg | 412 | 935 | 922 | 427 | 423 | 430 | 422 | 422 |

At once they do clearly more than one after another: the second adds to a push that is still going on.

## 6. A village
`Hundred 60 100 24 4 2 5`: 60 houses of 854 blocks every 24 m, 100 charges of 1 to 19 kg at one moment, six in ten in rooms, four threads, compiled, the air of #1701. Five villages (**P**):
| within 64 m: middle, nine in ten, last | all: middle, last | events, the largest |
|---|---|---|
| 2.7, 6.1, 8.7 s | 5.2, 12.4 | 49, 4 houses |
| 2.6, 5.9, 10.0 | 3.4, 13.8 | 47, 5 |
| 3.0, 16.1, 16.2 | 4.0, 16.2 | 48, 8 |
| 3.8, 9.8, 13.3 | 6.3, 15.3 | 43, 6 |
| 2.6, 5.2, 5.8 | 3.5, 10.1 | 53, 2 |

That a far charge sends only its front, and only as far as a pane would break, moves less than 3 % more of each charge does in five of six villages, and in the sixth 46 blocks for 53 (**P**, `cuts.txt`).

## 7. What an attacker broke
Mended, and kept in `Broken`: goods or a fence beside a charge switched off the gas of the hall around it (1 block lost for 342), for the nearest block and not the building's box was asked; what a later charge overturned was told gone before it went off; the bare ground of a lone charge ran out of step when another came; a sum that did not close over a rest; empty lists, blocks listed twice, a charge at no moment. My own check after it found that a charge still to come changed what went on before it (2 of 18); now none.
Held: 25 shuffled lists, mirrors, workers, 20 charges 0.05 s apart, 0.001 to 400 kg, charges in a block, in the air, 5000 blocks off. Left: a layer of land that is listed joins the houses on it into one event, which costs work and one block.

## 8. To take it over
Each is one small change; none moves one charge, so the twenty, the real cases and untouched builds stay as they are.
1. `Many` for `Blown`, `Many.burst(world, blocks, charges)`; `Village.burst` for many buildings. `Sky` is the air's face, so `Gas` or the air of #1701 stands behind it.
2. In either air (`SlowAir` is `Gas`, `QuickAir` that of #1701): the gas of each moment burns by itself; the rim lets go what comes from several places; a box can grow with what goes on in it.
3. Apart, for it moves one charge: the far side of a wall (`-Dsides=2`).

```sh
cd probe/laws-two                                  # once before: as run.sh says
./run.sh ManyDoor b94c516                          # one charge against the frozen law, 3 minutes
OPT="-Dref=results/equations-25.txt" ./run.sh Walls .25
OPT=-Dquick=true ./run.sh Pairs b94c516 order turns rough step quarter halves gram heap bare later
OPT="-Dquick=true -Dlinks=4" ./run.sh Seam 1 2 3 4 5 6 7 8 10 12 14 16
OPT=-Dquick=true ./run.sh Hundred 60 100 24 4 2 5  # and: same, cuts
OPT=-Dquick=true ./run.sh Broken; OPT=-Dquick=true ./run.sh Beside
```
With the quick air unless said; the frozen law's air on the same trials: `results/pairs-frozen-air.txt`.
## 1. The mark, written before any run with two charges
| | Line |
|---|---|
| **M1 one charge unchanged** | T2's sixteen scenes and three houses at three places, five charges each: the same blocks and the same moments as `Blown`, all of them |
| **M2 push, several at once** | The push on a wall until 5, 10, 20, 50, 100 ms after the first burst, against the gas equations at 0.25 m whose fronts are given back by the curve as in [near]: two in one room, in two rooms joined by a door, at two sides of one wall (the difference of the two sides), one inside and one outside: **9 of 10 readings within 1.5 times or 30 Pa s**, which is what one charge has (67 of 70) |
| **M3 one after another** | The same walls, the second 0.1 s and 0.3 s later, its push counted from its own moment: the same line |
| **M4 order, halves** | Ten listings of the same charges shuffled: the same to the block. Two halves at one place and moment: as one whole, to the block. Two halves a block apart, or a millisecond: no farther from the whole than 3 % of charge moves it (T2's measure) |
| **M5 a later charge finds what the first left** | At 10 s: the first part is `burst` of the first to the block, and the second loses what `burst` of the second takes from the ruin, within T2's 3 % of charge. Between 0.1 and 10 s the whole loss goes from the one to the other without a step that a neighbouring time does not have |
| **M6 a charge of nothing** | A gram beside or after a charge moves its ruin by no more than 3 % of charge |
| **M7 T2's lines for two charges** | Half the step at most 3 %, a quarter 2 %, roughness 3, turned and mirrored within 2 blocks or 1 %, moved and shuffled the same, no row back by a tenth in more than 2 of 24 (scaled to the scenes run) |
| **M8 two houses, no seam** | Two houses 1 to 16 blocks apart, a charge in each, worked together and apart: where the rule lets them be worked apart, no more than 3 % of charge in the mean and 6 in any. Begun in either order: the same to the block |
| **M9 price** | 100 charges of 1 to 19 kg over 60 houses, four threads, warm: what is within 64 m of the player known within 2 s of its moment, nine blocks in ten, and the last said beside it |

A miss is a miss, with its number.
