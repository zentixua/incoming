# The core: account, time, guards, memory and saves with the real solvers

**DRAFT:** the words between @@ wait for the last full run.

**Для автора**

@@RU@@

---

For those who write the code. Step 1a of [foundation.md](foundation.md), outside the game. Program: `probe/laws-core` (`run.sh`, its mark in `EXPECTED.md`, written before the first run; outputs in `results/`). Marks: **P** measured here, **R** reasoned, **G** guess. Everything is in-game.
Real: the front (`OneFront`), the solid (`Stand`), both unchanged, as at f87e491c7. Plain stand-ins with real amounts: pieces fly by weight alone as single blocks, a fire burns evenly in steps of 5 to 80 ticks. Not there: gas, light, craft, pressure in tunnels (T15), steady gifts, a charge moved or called off.
Machine: cloud, 4 threads, 15 GB, Java 21.

## 1. What speaks against it, first
- **The size of the program is missed:** @@TOTAL@@ lines of core with its comments, @@CODE@@ without, where the mark says 1000; the largest class has @@LARGEST@@ where it says 250.
- **The leave ("let off waiting where copies already read show ...") brings nothing in ordinary play** (section 4, point 3). It is right and never changed an end, but a charge may throw a piece 400 blocks by the law's own greatest speed (60 m/s), so land has to be read that far round *both* events before it lets anybody off.
- **A great event that is late still holds up what is near it, and on a map that is not read it holds up everything:** six seconds of work at one charge made an event 1000 blocks off and five seconds later 7 s late, unless 480 blocks round both were read (**P** `leave.txt`).
- **The solid takes no new block into a building that is awake.** Of the questions to a shaken building about a third come after something was laid on it, mostly its own rubble; then it has to be taken as found anew, with a fresh proof. Section 6's "in a building that is awake no proof is taken" cannot be kept with `Stand` as it is.
- **The first version passed the whole of my own mark and was wrong.** An attack by somebody who had not seen my conclusion found six faults, I found two more; all are mended and are trials now (section 6). So "passed" means: passed by these scenes.
- Nothing here ran in the game; the disk, the game and its player are made up; land that was never made is only read as open, no piece ever came down in it.

## 2. The mark, line by line
@@TABLE@@

@@CONTROLS@@

## 3. How it is built
Five things, and no others. 16 files, @@LINES@@ lines, nothing but the JDK on the class path (compiled alone by `run.sh`), no static state.
1. **A step is a function.** It gets what came to some chunks in one tick and the world as it stood before that tick, and says what changes, what it sends on (to the next tick or later), who gave what to whom. It touches nothing. If it asks for something that is not there (land, a guard's answer, a chunk that belongs to another step) it is thrown away and begun again when that has come (`Missing`). So guards, disk and joining islands are one mechanism of some sixty lines, and "parks once more" needs no rule: it is asked again until nobody has anything new to say.
2. **Land remembers its changes by the tick** (`Page`): anybody can ask how it stood before any tick, however late he is or how far ahead somebody else has gone. The game's changes of a tick come before ours.
3. **Waiting is one number a chunk** (`Wait`): the earliest tick at which anything undone could still come there. All below it is settled for ever. It only ever moves on, so an old number is merely too careful and nobody has to be told when it changes. This is the conservative simulation of Chandy, Misra and Bryant (1977 to 1979), whose "lookahead" is the foundation's "never sooner than its kind can".
4. **One writer with a hand** (`Writer`, `Due`): what comes loose is taken into the hand under its number, and is laid or dropped only out of it. A write may fail, for the game has changed that block, or a guard keeps it. **A write that failed is a change of the game's at that tick**, and that one sentence covers the player who was quicker, the claim made later, and the claim in land that was away.
5. **All that is heard is one list of lines** (`Line`), and the log is that list. To play it again is to hear it again; there is no second way in. The account (`Books`) is in whole numbers (milligrams, hundredths of a joule, thousandths of N·s), so order cannot matter and "closes" means nought.

## 4. What has to be reworded, and what can go
| Foundation | What came out | Proposed |
|---|---|---|
| 4.2 "An island goes from *t* to *t* + 1" | **Needless.** Nobody has to walk through ticks in which nothing comes to him. What exists is things on their way, each with its tick; land with nothing on its way has no tick at all, asleep or awake | "An answer is given for a place and a tick at which something comes to it. It may be given when nothing undone can still come there by that tick" |
| 4.3 "one tick less where that is less", "open ground only", "land not yet read counts as no length" | **Needed**, each one shown by a control that fails without it. In one plain form: a chunk with something at its edge, and land not read, cost nothing to cross; any other costs the rows that are empty. What starts out may start at the very edge of its chunk | the same, said by chunks |
| 4.3 the leave | right, costs a third of the waiting rule and two questions to the laws, **and lets nobody off** unless 400 blocks round both events are read | drop it, or make it work: keep for every chunk of the save the two numbers the waiting asks for (how much of it is open, how far its stores reach), some bytes a chunk, so that no land is "not read" to it; and bound how far a piece flies. **R**, not built |
| 4.3 an old look | not in the text, and it bit: what was known of the waiting holds only till the world says something new (a gift, a block set) | "What is settled is settled for ticks before the first thing said since" |
| 4.3 a front quicker than 20 blocks a tick | a *gift* is known when given, so the head start of its own curve is allowed for. A *store* that goes off is known to nobody before | "What goes off by itself comes no sooner than 20 blocks a tick": 5 t is at most 0.06 s late by it, 5 kg 0.006 s |
| 4.3 what the front sees | `OneFront` answers its whole reach at once, so it sees all land as at the tick of the burst, not as at the moment it gets there. For a kilogram that is nothing; for 1 Mt, 7 s at 4 km, a wall that fell meanwhile still shades | say it, as an error with its size, or let the front go by rings of a tick (**R**) |
| 4.3 a building struck by a front | asked once, whole, at the tick the front first gets to it: `Stand` cannot be given a blow in parts. The far end of 200 blocks goes half a second early | say it |
| 4.4 guards | as written, and "parked once more" comes for nothing. But **asked once a tick they are what makes an event late:** in the street 1 s of work took 114 ticks, with questions answered between two ticks as well 56 | "The world's thread answers in its free time between ticks too, as the game runs other tasks there" |
| 4.1, 4.1.4, principle 7, 4.2 (taken meanwhile; claim made later; claim in land away) | **three rules become one:** a write that cannot be done is a change of the game's at that tick | that sentence |
| 4.1.4 "nothing is had twice" | true for every chest (48 of 48 runs with a busy player). **Not for what bursts or burns:** a store that went off in an event that is late, and that a player took away meanwhile, has gone off *and* is in his pocket | name it: "what has burst cannot be taken back; the game keeps it, and the account says so" |
| 4.3.2 "land in a slow step counts as come to the tick before that step's end" and "only there and at that tick is a slow step split" | **fall out by themselves:** a slow step is something on its way to its own end. Needed of the law is only that it can say how far it is at any tick between | "A slow law can be asked at any tick within its step" |
| (new) several chunks | whoever does anything to one block of a building answers for the whole building, all its chunks and whatever comes to them in that tick; else two steps of one tick take one block twice. And no law may look at what else is in its step | one sentence each |
| 9 the record | as written. "Every save of a chunk with the time the game gives it" has to be in the log **before** the save; spans from save to save tell which copy is on the disk | add "before" |
| 9 the log | two things were not said and bit: a line torn by the cut has to be cut off before the next is written; and the moment at which land is let go (nothing under way) is a line of the log too, or an event that was over is played again over its own ruins | two sentences |
| 3, 9 the account | whole numbers make "the sum closes" a test for nought. 64 bits in hundredths of a joule hold 22 Mt by one deed | "the account is kept in whole numbers" |

**What section 4 leaves as needed** is then four sentences: all from outside has its tick; an answer is given when nothing undone can still come; what may not be harmed is asked before; a write that fails is a change of the game's.

## 5. Cost
@@COST@@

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
| (mine) A piece's greatest speed was taken from all that was in the step, not from its building | found by reading, no run showed it | the laws |

What it could not break: @@UNBROKEN@@

## 7. Repeat
`./run.sh First -9 3` looks at the scenes; `./all.sh` runs everything here into `results/` (about an hour on four threads; what is timed runs alone at the end). Once before: `cd mod && ./gradlew :effects:joltData`, then in `probe/destruction-law`: `../../mod/gradlew -q classpath`. Names: `-1` to `-8` are the cases alone, `-9` the street with all in one place, from `0` towns drawn by chance.
