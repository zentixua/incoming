# More than one charge in a house and in a village

**Для автора**

1. Сколько угодно зарядов в одном доме, в связке домов и в деревне считаются одним правилом, а один заряд ломает ровно то же, что и раньше, блок в блок.
2. Две половинки в одном месте равны одному целому, порядок поджига в списке и поворот дома ничего не меняют, второй взрыв видит дом таким, каким его оставил первый, с уже погнутыми стенами.
3. Стена, на которую с двух сторон давят поровну, теперь стоит, а кирпичи, вылетевшие из одного дома, бьют соседний.
4. Плохо: сто зарядов на деревню из шестидесяти домов всё ещё не успевают; утром возле игрока девять блоков из десяти опаздывали до двадцати семи секунд, теперь на три–восемь, а нужно две.
5. В самой игре эта скорость ещё не проверена; дом, который и так на грани, может упасть или устоять от мелочи, и это свойство самого закона, а не сложения взрывов.

---

For those who write the code. The trial is `probe/laws-two` on the law of `laws-lead-2` and `laws-quick` joined (2cea7b50b and 99e5663e8), all numbers at 8f810fd32. Marks: **P** measured here, **R** reasoned, **G** guess. All is in-game. Machine: a cloud virtual machine with 4 shared cores, Java 21; runs of the same work differ by a fifth.

**In short.**
| | Line | Got | |
|---|---|---|---|
| M1 one charge | the same blocks and moments as `Blown` | 245 of 245, among them slopes, a cellar, water, a charge in the soil | met |
| M2 push, several at once | 9 of 10 readings within 1.5 times | **33 of 40**; 37 with the curve asked where the law asks it, half a block nearer. One charge has 58 and 63 of 80 in the same measure | **missed**; met only in the second measure |
| M3 one after another | the same | **37 of 55** (38). What the later charge *adds* to the first: 43 of 50 (43) | **missed**, by the first charge's own suction (section 2, 2) |
| M4 order; halves | the same to the block; 3 % | 0 of 120 and 0 of 120 differ. Halves a block apart **4.9 %**, a millisecond apart **4.6 %** | order met; halves **missed**, by one row of eight (section 2, 3) |
| M5 a later charge | first part to the block; at 10 s within 3 % of the ruin as found | 0 of 18 differ; 23 of 24 rows within 5 blocks; one 424 for 399 | met but for that row, and for one step (section 2, 4) |
| M6 a gram | 3 % | 0 to 0.1 % at 0, 0.02, 0.1, 0.5, 2 s | met |
| M7 T2's lines | 3, 2, 3, turns, order, steps back | half the step 0.4, a quarter 0.3, roughness 0.4, 0 of 168 turned, 0 of 120, 0 of 12 | met |
| M8 two houses | 3 % in the mean, 6 in any; order the same | 0 to 1.8 %; 5.9 in any, at 6 blocks; 0 of 12 villages differ | met, the worst by a hair |
| M9 price | near within 2 s, nine in ten | **2.8 to 7.9 s** nine in ten, 2.2 to 4.6 in the middle; before the quick air 7.7 to 26.7 | **missed** |

T2 itself, the twenty and the real cases were run on the wall that forgets (section 5), not on the joined state. They are `laws-lead-2`'s to sit once.

## 2. What speaks against it, first
1. **The price.** A village costs 16.5 to 28.5 s of a thread, and it stood at 18 to 21 until large cells were put off to .16 s for the truth of T2 (**P**). Of 28.5: air 6.0, a charge coming (front and setting up) 6.7, bare ground 5.2, faces 4.8, solid 3.6, fronts 2.2. For 2 s near the player it takes half of that again (**R**).
2. **After 0.1 s a small room with a door sucks too long,** with one charge already: from 0.1 to 0.2 s some -260 Pa s for the equations' -18 (at 0.5 m they say -116, so they have not settled). All of M3's large misses are that.
3. **A house near its limit is sharp.** The stone tower at 2.5 kg loses 1013 or 185 by a hair, and moving the *whole* charge a block up does the same to it (31.2 %). That one row makes the halves miss: it stands at 31.4 %, the other seven at 0 to 3.8, 1.1 in the mean. A heap of eight against one charge of all: 11.8 %, by the same.
4. **From some moment on two are no longer one.** The stone tower with two of 2 kg falls whole (1037) up to 0.1 s apart and loses 171 from 0.2 s on; the walls have been stopped by then. Physical in kind (**R**), sharper than life in degree (**G**).
5. **The ruin as found is a little stronger than the ruin that was made:** the trial that builds it anew forgets how bent the walls are. Flats with two of 8 kg: 424 for 399. That this is the cause is **R**.
6. **Each charge works only the air its gas reaches.** Against all the air from the first on: 4 of 1648 and 10 of 3296 blocks others in rows of separate houses; where houses touch, 44 of 2463, at most 20 in one row (**P**, an attacker's runs on f2df15443).
7. **What flies from one event to another strikes when that one's own push is over,** by its own moment, or later if the push lasts longer. In a game that hands pieces to *Move* this step falls away.
8. Not there: pieces of the first burst lying in the room of the second; oxygen used up by the first; tunnels (T15).

## 3. The rule, for section 6 of the foundation
> **Several charges.** All charges that reach a building are one event in one air and one clock. Each gives its heat to that air at its moment and sends a front of its own through the land as it stands then; those of one place and moment are one. What a charge has cut or flown through, and the block it is set into, is gone at its moment, before its front. What the walls add is said of all of them together: the same charges at the same moments are worked on bare ground in the same box, and a wall feels the one less the other, as far as their fronts come there. Fronts add up at a face by time under the two ceilings below, and each one's suction gives back what that front was over the gas.
> **A later charge** finds gone what the push took, and what lost its hold long enough ago to have dropped a quarter of a metre (0.23 s). The walls that stand are as bent as they were left. A push counts only while a wall moves under it. The building is asked once nothing presses; then all is at rest, the air is cold and still, and the next charge begins anew on the ruin. What is still to come has no say in what goes on before it.
> **Who belongs together.** What touches is a building. A charge's gas belongs to the building nearest to it and to all within 4 m/kg^(1/3) of it; buildings that share a charge are one event, in which each charge works the air of its own buildings only. That air is kept from one charge to the next, and let go where it is calm. To all others, as far as a pane would break, a charge sends its front alone. What flies out of one event strikes in the next. So nobody who begins first or last changes the end.

"Bare ground" for several is thus the same charges on the same ground without the walls, and not the sum of each alone. Added up it is right within 0.9 to 3.6 % in a heap and wrong for a row of six before a house, 15.5 % (**P**).

**Hot air left behind does not matter.** By the equations a second charge in the hall or room where a first went off 1.5 s before pushes as in cold air: 786 and 839 Pa s after 50 ms (**P**, at 0.5 m). So the air begins cold, which is the simpler.

**Link of 3 in place of 4** would make smaller events: 0.8 to 2.5 % in the mean, but 9.2 in one pair at 5 blocks (**P**, at 3, 5 and 8 blocks between, on f2df15443). Left at 4.

## 4. The push on walls
`Walls .25 0..34`: walls that never break, 35 scenes, the equations at 0.25 m with their fronts given back by the curve, as in [near]; kept in `results/equations-25.txt`. Without what burns on after the burst, in both. Each scene stands in `results/walls.txt`, law / equations at 5, 10, 20, 50, 100 ms after the later charge. The misses at 5 ms are the block: the law asks the front in the middle of the air before a wall, half a metre nearer than the wall.

**Equal charges on both sides of a wall** now hold each other: 4 kg in each of two rooms take 0 of the 28 blocks of the wall between them, in boards, brick and stone; before, 22 of brick's (**P**, `beside.txt`).

## 5. One after another: the wall that forgets
It was found with two charges and is the law's now (`laws-lead-2`, 1b6d853a). A push counts only while the wall moves under it: from the moment it is pressed by more than it bears for ever until what holds it has taken that motion back. No number in it, for what it bears for ever comes from `Break`. Before it a wall kept every push until the whole air was calm: brick, two of 2 kg, lost 38, 28 and 18 at 0.1, 1 and 3 s; with it 16, 16 and 17, on one state (**P**).

Blocks lost by two charges, the second so many seconds later (**P**, `pairs-later.txt`):
| | first alone | 0 | 0.03 | 0.1 | 0.3 | 1 | 10 | on the ruin as found |
|---|---|---|---|---|---|---|---|---|
| wooden house, two rooms, 2 kg each | 292 | 426 | 510 | 339 | 299 | 310 | 310 | 313 |
| brick house, two rooms, 2 kg | 27 | 59 | 50 | 27 | 28 | 29 | 29 | 29 |
| brick house, two floors, 8 kg | 108 | 194 | 196 | 137 | 110 | 110 | 111 | 111 |
| stone tower, two floors, 2 kg | 171 | 397 | 265 | 209 | 175 | 176 | 179 | 179 |
| flats, two rooms, 8 kg | 378 | 539 | 474 | 394 | 386 | 395 | 424 | 399 |

## 6. Many at once
`Hundred 60 100 24 4 2 5`: 60 houses of 854 blocks every 24 m, 100 charges of 1 to 19 kg at one moment, unannounced, six in ten in rooms, four threads, compiled. Five villages (**P**, `hundred.txt`):
| within 64 m: middle, nine in ten, last | all: middle, last | events, blocks of the largest | thread seconds |
|---|---|---|---|
| 2.9, 5.2, 7.4 s | 3.9, 7.4 | 49, 3416 | 28.5 |
| 2.9, 3.7, 6.3 | 3.2, 6.3 | 47, 4270 | 22.5 |
| 3.4, 7.9, 8.8 | 4.1, 8.8 | 48, 6832 | 24.7 |
| 4.6, 5.5, 7.1 | 5.0, 7.1 | 43, 5124 | 28.2 |
| 2.2, 2.8, 4.2 | 2.4, 4.2 | 53, 1708 | 16.5 |

Pieces from one house in another take 800 to 1800 blocks more, in 0.3 to 0.6 s at the end.

**Chains and linked houses,** one warm thread, seconds (**P**, `chain.txt`, `row.txt`):
| | before | now |
|---|---|---|
| 24 charges of 4 kg, one a tick, two houses | 21 to 27 | 3.2 |
| 8 linked houses, 50 kg each, every .25 s | 35 | 6.3 |
| 8 linked houses, 50 kg each, every 2 s | 11 for four | 5.4 |

What did it: bare ground goes on when a further charge joins (exact: 0 blocks others than from the beginning, in four chains); each charge works the air of its own houses; `laws-quick`'s air, in which the quiet sleeps and large cells take over once the waves have crossed, and which goes back to single blocks where a further charge comes.

## 7. What three attackers broke
Mended, and kept in `Broken`, 19 checks: goods or a fence beside a charge switched off the gas of its hall; what a later charge overturned was told gone before it went off; bare ground ran out of step; a cut in a house the charge does not reach was lost; a push of fronts alone was taken for rest; nothing but land listed never ended; a piece flew through a wall that stood when it came; pieces of different moments struck as one; a speck of 1e-6 kg began the clock of all the air anew (146 blocks in one house); a charge 3 km off took minutes.
Held: random buildings against `Blown`, 453, with 0 blocks others; heat through 3113 changes from blocks to large cells and back, 1.7e-8 off; 246 villages by any order and number of threads; 27 odd inputs.
Left: the sum of heat leaves out what is shut in a solid block (the books, not the law); a net push can go below a vacuum, some -1.7e5 Pa, for bare ground is taken off air that is thin already.

## 8. To take it over
`Many`, `Village`, `Lie` and `Read` of `probe/laws-two/java` on `Blown`, `Air`, `Rooms`, `Break`, `Stand` of the same commit. `Many.burst(world, blocks, charges)` is one event, `Village.burst` any number; whoever works events apart calls `Many.on(until)` for each and `Village.pieces()` when all are over. `Blown.pushed` is open to the package for it.
**Proposal:** let `Many` be the law and `Blown.burst` its plain case. Two copies have to be brought together after each change of the law; that was done five times on 2 January.

```sh
cd probe/laws-two                                  # once before: as run.sh says
./run.sh ManyDoor 99e5663                          # one charge against Blown, 1 minute
OPT="-Dref=results/equations-25.txt" ./run.sh Walls .25 $(seq 0 34)
./run.sh Pairs b94c516 order turns rough step quarter halves gram heap bare later
OPT="-Dlinks=4" ./run.sh Seam 1 2 3 4 5 6 7 8 10 12 14 16
./run.sh Hundred 60 100 24 4 2 5                   # and: same, cuts
./run.sh Chain 4 1 8 16 24; ./run.sh Row 50 .25 4 4 8; ./run.sh Broken; ./run.sh Beside
```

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
