# The core: account, time, guards, memory and saves with the real solvers

**DRAFT:** the words between @@ wait for the last full run.

**Для автора**

1. Счёт событий собран в одну программу с настоящим фронтом взрыва и настоящим расчётом домов: в каком бы порядке, с какой скоростью и на скольких потоках её ни гонять, ломаются одни и те же блоки, и ни один сундук не пропал и не раздвоился, даже если выключать питание перед каждой записью на диск.
2. Моя первая версия прошла все мои же проверки и всё равно была неверной: независимый проверяющий нашёл одиннадцать ошибок, все исправлены и стали постоянными проверками, но это значит, что в игре могут найтись новые.
3. Плохо, что большое опоздавшее событие по-прежнему задерживает маленькие рядом, а если земля вокруг не прочитана, то и далёкие: в опыте маленький взрыв за тысячу блоков ждал семь секунд; как это вылечить, предложено, но не построено.
4. Для игрока это значит, что дом после взрыва будет одинаковым и на быстром, и на медленном сервере; только если он сам успеет унести бочку взрывчатки, которая в опоздавшем событии уже взорвалась, она останется у него.
5. В самой игре ничего не запускалось: мир, диск и игрок здесь придуманные, а газа, света и кораблей в этой программе нет.

---

For those who write the code. Step 1a of [foundation.md](foundation.md), outside the game. Program: `probe/laws-core` (`run.sh`, its mark in `EXPECTED.md`, written before the first run; outputs in `results/`). Marks: **P** measured here, **R** reasoned, **G** guess. Everything is in-game.
Real: the front (`OneFront`), the solid (`Stand`), both unchanged, as at f87e491c7. Plain stand-ins with real amounts: pieces fly by weight alone as single blocks, a fire burns evenly in steps of 5 to 80 ticks. Not there: gas, light, craft, pressure in tunnels (T15), steady gifts, a charge moved or called off.
Machine: cloud, 4 threads, 15 GB, Java 21.

## 1. What speaks against it, first
- **The size of the program is missed:** 1282 lines of core with its comments, 929 without, where the mark says 1000; the largest class has 303 where it says 250.
- **The leave ("let off waiting where copies already read show ...") brings nothing in ordinary play** (section 4, point 3). It is right and never changed an end, but a charge may throw a piece 400 blocks by the law's own greatest speed (60 m/s), so land has to be read that far round *both* events before it lets anybody off.
- **A great event that is late still holds up what is near it, and on a map that is not read it holds up everything:** six seconds of work at one charge made an event 1000 blocks off and five seconds later 7 s late, unless 480 blocks round both were read (**P** `leave.txt`).
- **The solid takes no new block into a building that is awake.** Of the questions to a shaken building about a third come after something was laid on it, mostly its own rubble; then it has to be taken as found anew, with a fresh proof. Section 6's "in a building that is awake no proof is taken" cannot be kept with `Stand` as it is.
- **The first version passed the whole of my own mark and was wrong.** An attack by somebody who had not seen my conclusion found eleven faults, several of them in the rules themselves; all are mended and are trials now (section 6). The full run after that found three more. So "passed" means: passed by these scenes.
- **The plain run is no independent judge.** It uses the same laws and the same tables, and differs only in that nobody waits. What is counted apart from both is kilograms (blocks, items, what was given), the joules given and burnt, and the chests. Push and the work of weight are held only against the pieces' own mass and speed.
- **Three parts of the waiting rule are in the program and no run notices when they are taken out:** how far a store reaches, that a building in parts is still one, and the head start of a gift's front. The first belongs to the leave; the second is covered because such a step asks for all its land anyway; the third matters only far above 5 t (1 Mt is at 4 km after 140 ticks, the bound says 200). Kept on reasoning (**R**).
- **Not tried:** a chunk that leaves memory in the middle of an event; a claim made later; a player at work together with a kill; a charge moved or called off; steady gifts.
- Nothing here ran in the game; the disk, the game and its player are made up.

## 2. The mark, line by line
Each run is held against the plain one: every change with its tick, the blocks and chests at the end, the sums of every holder. Cases: eight small scenes and the street with seven of them at once; towns: drawn by chance.
| # | Line | Result |
|---|---|---|
| 1, 2, 4 | shuffled input; order of work by chance or always the latest first; guards to 40 ticks late, disk to 30 | **passed**, 180 of 180 cases, 80 of 80 towns; no block of a claim missing |
| 2 | 1, 2, 4, 8 threads | **passed**, 36 of 36 cases, 80 of 80 towns, 40 of 40 violent towns |
| 3 | 7 and 20 ticks a second by a real clock, laws slower than the clock | **passed**, 4 of 4, up to 113 ticks late |
| 5 | a store at the rim, its land late | **passed** (`rim`, among the cases) |
| 6 | a sleeping walk 200 long between a slow event and a quick one | **passed** (`walk`, `walk late`); the quick one's end hangs on the slow one |
| 7 | a slow step beside a quick one | **passed** (`fire`) |
| 8 | a piece thrown into another event's store | **passed** (`thrown`): the store goes off at tick 31 by a board, 11 ticks after the charge |
| 9 | a stop in the middle | **passed**, 180 of 180 cases, 200 of 200 towns (at the first full run 25 of these 380 failed: section 6) |
| 10 | a kill between any two writes | **passed**: every write of a run of every case and of the street, 9916 of 9916; 2000 of 2000 by chance in towns; two and three kills after each other 600 of 600; no chest lost, none twice |
| 11 | the sum closes | **passed**, exactly nought at every look, and the game counted apart agrees |
| 12 | the world moved | **passed**, 63 of 63, and 112 of 112 by eight other ways, over nought too |
| | *Simplicity* | **missed**: 1282 lines for 1000, a class of 303 for 250 |

**Controls** (the rule taken out; a control that nobody notices proves nothing):
| Taken out | Noticed |
|---|---|
| all waiting | 8 of 8 (`walk`), 6 of 8 (`fire`) |
| a building on the way costs no ground | 4 of 8, 2 of 8 |
| land not read can do anything | 1 of 8, 3 of 8 |
| a slow step is waited for to its end | 1 of 8 |
| an old look does not know what was said since | @@OLD@@ of 200 |
| the log is sure before a chunk is saved | 80 of 96 |
| land as it was first read is in the log | 24 of 96 |
| the leave | never, as it should be: it only shortens the wait |
| a store's reach; parts of one building; a gift's head start | **never** (section 1) |

## 3. How it is built
Five things, and no others. 17 files, 1282 lines, nothing but the JDK on the class path (compiled alone by `run.sh`), no static state.
1. **A step is a function.** It gets what came to some chunks in one tick and the world as it stood before that tick, and says what changes, what it sends on (to the next tick or later), who gave what to whom. It touches nothing. If it asks for something that is not there (land, a guard's answer, a chunk that belongs to another step) it is thrown away and begun again when that has come (`Missing`). So guards, disk and joining islands are one mechanism of some sixty lines, and "parks once more" needs no rule: it is asked again until nobody has anything new to say.
2. **Land remembers its changes by the tick** (`Page`): anybody can ask how it stood before any tick, however late he is or how far ahead somebody else has gone. The game's changes of a tick come before ours.
3. **Waiting is one number a chunk** (`Wait`): the earliest tick at which anything undone could still come there. All below it is settled for ever. It only ever moves on, so an old number is merely too careful and nobody has to be told when it changes. This is the conservative simulation of Chandy, Misra and Bryant (1977 to 1979), whose "lookahead" is the foundation's "never sooner than its kind can".
4. **One writer with a hand** (`Writer`, `Due`): what comes loose is taken into the hand under its number, and is laid or dropped only out of it. A write may fail, for the game has changed that block, or a guard keeps it. **A write that failed is a change of the game's at that tick**, and that one sentence covers the player who was quicker, the claim made later, and the claim in land that was away.
5. **All that is heard is one list of lines** (`Line`), and the log is that list. To play it again is to hear it again; there is no second way in. The account (`Books`) is in whole numbers (milligrams, hundredths of a joule, thousandths of N·s), so order cannot matter and "closes" means nought.

## 4. What has to be reworded, and what can go
| Foundation | What came out | Proposed |
|---|---|---|
| 4, point 2: "An island goes from *t* to *t* + 1" | **Needless.** Nobody has to walk through ticks in which nothing comes to him. What exists is things on their way, each with its tick; land with nothing on its way has no tick at all, asleep or awake | "An answer is given for a place and a tick at which something comes to it. It may be given when nothing undone can still come there by that tick" |
| 4, point 3: "one tick less where that is less", "open ground only", "land not yet read counts as no length" | **Needed**, each one shown by a control that fails without it. In one plain form: a chunk with something at its edge, and land not read, cost nothing to cross; any other costs the rows that are empty. What starts out may start at the very edge of its chunk | the same, said by chunks |
| 4, point 3: the leave | right, costs a pass of its own in every look and two questions to the laws, **and lets nobody off** unless 400 blocks round both events are read | drop it, or make it work: keep for every chunk of the save the two numbers the waiting asks for (how much of it is open, how far its stores reach), some bytes a chunk, so that no land is "not read" to it; and bound how far a piece flies. **R**, not built |
| 4, point 3: an old look | not in the text, and it bit: what was known of the waiting holds only till the world says something new (a gift, a block set) | "What is settled is settled for ticks before the first thing said since" |
| 4, point 3: a front quicker than 20 blocks a tick | a *gift* is known when given, so the head start of its own curve is allowed for. A *store* that goes off is known to nobody before | "What goes off by itself comes no sooner than 20 blocks a tick": 5 t is at most 0.06 s late by it, 5 kg 0.006 s |
| 4, point 3: what the front sees | `OneFront` answers its whole reach at once, so it sees all land as at the tick of the burst, not as at the moment it gets there. For a kilogram that is nothing; for 1 Mt, 7 s at 4 km, a wall that fell meanwhile still shades | say it, as an error with its size, or let the front go by rings of a tick (**R**) |
| 4, point 3: a building struck by a front | asked once, whole, at the tick the front first gets to it: `Stand` cannot be given a blow in parts. The far end of 200 blocks goes half a second early | say it |
| 4, point 4: guards | as written, and "parked once more" comes for nothing. But **asked once a tick they are what makes an event late:** in the street 1 s of work took 113 ticks, with questions answered between two ticks as well 55 | "The world's thread answers in its free time between ticks too, as the game runs other tasks there" |
| principle 7; 4, point 4; 4.1, step 4; 4.2 (taken meanwhile; claim made later; claim in land away) | **three rules become one:** a write that cannot be done is a change of the game's at that tick | that sentence |
| 4.1, step 4: "nothing is had twice" | true for every chest (48 of 48 runs with a busy player). **Not for what bursts or burns:** a store that went off in an event that is late, and that a player took away meanwhile, has gone off *and* is in his pocket | name it: "what has burst cannot be taken back; the game keeps it, and the account says so" |
| 4, point 3, and 4.3: "land in a slow step counts as come to the tick before that step's end" and "only there and at that tick is a slow step split" | **fall out by themselves:** a slow step is something on its way to its own end. Needed of the law is only that it can say how far it is at any tick between | "A slow law can be asked at any tick within its step" |
| (new) several chunks | whoever does anything to one block of a building answers for the whole building, all its chunks and whatever comes to them in that tick; else two steps of one tick take one block twice. And no law may look at what else is in its step | one sentence each |
| 9 the record | as written. "Every save of a chunk with the time the game gives it" has to be in the log **before** the save; spans from save to save tell which copy is on the disk | add "before" |
| 9 the log | two things were not said and bit: a line torn by the cut has to be cut off before the next is written; and the moment at which land is let go (nothing under way) is a line of the log too, or an event that was over is played again over its own ruins | two sentences |
| 3, 9 the account | whole numbers make "the sum closes" a test for nought. 64 bits in hundredths of a joule hold 22 Mt by one deed | "the account is kept in whole numbers" |

**What section 4 leaves as needed** is then four sentences: all from outside has its tick; an answer is given when nothing undone can still come; what may not be harmed is asked before; a write that fails is a change of the game's.

## 5. Cost
Three workers, all land handed over with the first event, each event a kilogram beside a hut. The account alone, without the laws' own time:
| | 1 event | 100 | 5000 | Mark |
|---|---|---|---|---|
| threads' time, all of it | 6 ms | 43 ms | **1.3 s** (4 % of the laws' 32 s) | 1 s: **missed** |
| memory | 2.3 MB | 2.5 MB | **125 MB** | 100 MB: **missed** |
| world's thread in a tick, the middle one | 0.04 ms | 0.08 ms | 0.55 ms | 1 ms: met |
| its longest tick | 4 ms | 10 ms | **331 ms** | none set; too long |
| the record | 1 kB | 60 kB | 2.1 MB | 20 MB: met |
| the log since the start | 10 kB | 0.2 MB | 8.4 MB | 20 MB: met |
| read and played again after a kill | 22 ms | 0.25 s | 7.2 s | 30 s: met |

- **Memory is the copies of land,** 12 kB a chunk of 24 blocks' height. A real chunk of 384 would be 200 kB kept like this: the copies have to be kept by sections, empty ones not at all (**R**). The record would hold the land in the game's own saved form (**G**: 5 to 10 kB a chunk).
- **The longest tick is the handing over** of 15,000 chunks and the writing of all blocks at once; the program has no budget for a tick here. In the game both have to be spread.
- **What makes an event late is not its work but its questions.** The street: 1 s of work, 113 ticks late when guards and disk answer once a tick, 55 when also between ticks, at 20 ticks a second.
- **Half the steps are begun in vain** (477 beside 975), for a step that lacks something begins again. The dear ones are the fronts: each is worked two or three times. To ask about all a front could take before it is worked would save that.

## 6. What the attack found
One fresh agent, told to break it and not what I thought of it, wrote fifteen kinds of scenes; they are `Attack` now and run with the rest. Found, smallest case, mended at the cause:
| Fault | Smallest case | Kind |
|---|---|---|
| The way out of a chunk was counted from its far side: a piece starting two blocks from the border came "too early" | a block pushed off a post onto a store over the border, a burning hut one chunk on (`leap`): 18 of 20 runs wrong | **the rule of waiting** |
| A fire, or a block that had just been laid, was handled without its whole building: two steps took one block | two waves over a town (`twice`) | the rule of islands |
| An event that was over was played again over its own ruins | two charges on one hut, 160 ticks apart, one kill (`two`): 4 of 60 | the log |
| After a kill new lines were written behind a torn one, and a second kill lost them | two kills in a town: 14 of 60 | the log |
| Two pieces dropped as items at one place in one tick had one name | a pane eight high (`drop`): 30 of 60 stop | the writer |
| Two pieces that come to one place at once were ordered by where in the world it is | a town moved by 5, 11 | the laws |
| (mine) An old look at the waiting was held to be good after something new was given | two charges two ticks apart in land away from memory (`after`): 19 of 60 wrong without the cure | the rule of waiting |
| A piece's greatest speed was taken from all that was in the step, not from its building | a town moved: 10 of 16 | the laws |
| A record written in the middle of a tick forgot how much of that tick had been said: one charge was given twice | a kill after such a record: 3 of 400 | the log |
| One blow over two chunks was answered by two steps | a long wall struck in both (`rest`) | the rule of islands |
| Blocks laid in land never made, or over the top of the world | `edge`, `top` | the laws, the pages |
| A building once struck was remembered for ever | 200 events, 3000 ticks later: 70 kB still there | the tables |
| (after it, by the count apart from the books) the last milligrams of a burnt block had no heat; a half-burnt block that was taken away or kept was counted twice; after a stop the world skipped part of its next tick | `fire`; 3 of 48 runs with a player; 25 of 380 stops | the laws, the writer, the trial |

Weak trials he named, and what became of them: kilograms, items and heat are now counted in the game and not only in the books; scenes go quiet and begin again; kills come two and three in a row and with threads; fires burn while the player is at work (48 of 48 whole). Still weak: section 1.



## 7. Repeat
`./run.sh First -9 3` looks at the scenes; `./all.sh` runs everything here into `results/` (about an hour and a half on four threads; what is timed runs alone at the end). Once before: `cd mod && ./gradlew :effects:joltData`, then in `probe/destruction-law`: `../../mod/gradlew -q classpath`. Names: `-1` to `-8` are the cases alone, `-9` the street with all in one place, from `0` towns drawn by chance.
