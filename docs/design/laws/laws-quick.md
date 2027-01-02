# The same answer, many times sooner

The trial is `probe/laws-quick`, on the law of `laws-lead-2` at 89220c7dd; section 1 was written at cdd733443. **P** measured here, **R** reasoned, **G** guess. All is in-game. Machine: a cloud virtual machine, 4 cores of an Intel Xeon at 2.1 GHz with AVX-512, 15 GB, Java 21.

## 1. The mark, written before the first change

| | Line |
|---|---|
| **Q1 speed** | 100 houses of 854 blocks (`Houses`), a charge in each, three workers, warm, from the first call to the last answer: **≤ 2 s** at 1, 4 and 19 kg. With 100 different weights it is told, not judged. The worst of three runs counts |
| **Q2 same ruin** | `Apart`, T2's sixteen blast scenes, 20 charges each: the new law no farther from the law before than that law is from itself at half the step, in the mean over the live scenes. On seed cdd7334 that is 1.46 % of the charge; a second seed is drawn from the frozen commit |
| **Q3 lawful by itself** | T2's lines for blasts: half the step, a quarter, roughness, turns, order, workers |
| **Q4 to the bit** | What is called the same work in another order: 0 of 320 runs other, and the same with any number of workers |

A miss is a miss, with its number.

## 2. What came out (**P**, `probe/laws-quick/results`)

| | Before (89220c7) | Now | Line | |
|---|---|---|---|---|
| **Q1** 100 houses, 3 workers, worst of three, 1 / 4 / 19 kg | 12.9 / - / 15.7 s (one run) | **3.8 / 3.6 / 3.5 s** | 2 s | **missed** |
| 100 houses, all weights different | not run | 5.2 s | told | |
| One house, one thread, best of nine, 1 / 19 kg | 324 / 444 ms | 80 / 96 ms | | 4.0 and 4.6 times |
| **Q2** from the law before, T2's scenes of seed a3f27c0 | half its step: 2.89 %, 1493 blocks | 1.16 %, 484 blocks | no more than the step | met; one scene is 12.5 %, a wooden house at the edge of going whole, where half the step moves it 13.5 |
| **Q3** T2, blasts: half the step, a quarter, worst building, roughness | 2.9, 1.3, 5.9, 2.1 | 2.5, 1.3, 4.5, 1.9 | 3, 2, 6, 3 | met |
| T2: turned and mirrored, moved and shuffled, workers | not run | 0 of 336, 0 of 160, 0 of 32 | 0 | met |
| 100 drawn houses turned seven ways | not run | 0 of 700 other | | |
| The twenty; other authors' cases | 27 of 28; 73 of 78, 27 of 32 | the same | | |
| **Q4** the first two commits alone | | 64 bursts push by push, 400 drawn buildings: 0 other | 0 | met |
| Halls of 30 to 90, round houses, a dome, 30 small rooms (`Halls`) | half the step .49 %, 279 blocks | large cells .43 %, 157 from the metre grid | | |

Not run: T2's mined walls and shakes, the cases of `laws-cases`, anything in the game. In the engine's tests (`claude/stihiya` at 9ffac4e) 63 of 66 pass. Two fail without this change too. One is new: `aHouseAloneIsAnsweredAsByTheLawItself`, for `Together` works the shared air the old way; a land alone should be asked by `Blown` itself.

## 3. Where the time went, and what takes its place
60 to 80 % of the air's steps came after .2 s: rooms that swing as a whole, and pieces that creep the last of their quarter metre.

| What | Moves ruins |
|---|---|
| A plate is measured once a face (`Break.plate`), the solid's steps and joints once a building, its flow goes on while capacities only grow, `falls` asks copies | no, to the bit |
| What presses on the faces and what they have had lies in the order of the faces, in plain loops | no, to the bit |
| Air nothing has come to is not worked, and the box is three blocks wider than the house for any charge | a little |
| **Large cells** (`Rooms`): the same equations on cells of some four blocks, cut wherever a passage is narrower than half of what it opens into, so doors, windows and holes stay what they are. Made anew only where a block goes | a little |
| A step is a hundredth of the time gone by, without an end; a house calm for .2 s is not asked for air | hardly |

**When the large cells take over:** 3.5 times the time a wave needs over the free way in the building, never before .16 s; with a charge outside, counted from when its front has gone over the whole house.

## 4. What was tried and is not so
- **The hundred are not held up by aliasing.** JDK 26 runs the same kernel as fast as 21 (63 and 65 million cells a second with all awake): the neighbours are copied already. Wide instructions are used; what is left is some forty arrays through the nearest memory. One array a layer gained a few per cent and broke the shared air, and is out.
- **One state a room and a flow law an opening** was not needed: cells of four blocks are as cheap and keep the swing of a hall.
- **Steps by room:** not tried.
- **Longer steps of the air while the walls keep their short ones:** 4 ms a house for 1 % of the charge. Out.
- **Cells of 8 or 16 later on:** no fewer rooms, for most are small ones at doors and holes.
- **Handed over at .08 s** it looked good by the mean of one draw (.2 %) and was not: halls 2.4 %, half the step 5.3 %, and a far charge lost 97 blocks for 66 because its wave had not come yet.
- **T2 does not see a difference of fewer than three blocks in a cube of four,** so the plain number of blocks is given beside it. It once hid a house that lost 130 for 89.

## 5. What is left to gain
Of 80 ms at 1 kg some 50 are the metre grid and the faces up to .2 s, 13 the large cells, 16 the solid. Two seconds for a hundred need a half again off all of it (**R**). Open: identical houses once; the building as found kept from one burst to the next (6 ms); the grid only where waves are.

```sh
cd probe/laws-quick && ./run.sh Houses 100 3 1,4,19 new 2 3      # the hundred; When: one house by the moment; Same, AsBefore: to the bit; Dump and Apart: from another law; Halls, Away, Turns
```
