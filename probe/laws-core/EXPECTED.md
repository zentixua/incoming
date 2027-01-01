# What is expected, written before the first run (1 January 2027)

The program: the account, waiting, log, guards, land away from memory and the record, over a made-up world and disk, with `Stand` and `OneFront` as they stand at f87e491c7, pieces in flight, and a fire in slow steps. No gas, no light, no craft.

**"The same"** means, against the *plain run* (one thread, tick after tick, nobody waits, guards and disk answer at once): every change of every block with its tick, what stands in the made-up game at the end
with every chest by its number, every item, and the sums of each holder of the account. One differing bit is a failure. Nothing is compared "within".

**"The sum closes"** means exactly nought, in whole numbers, and not only in the books: kilograms in the books against what is counted in the blocks, the pieces and the items; joules and newton-seconds of what flies against its mass and speed.

| # | Line | Passes when |
|---|---|---|
| 1 | shuffled input | the same, gifts and changes of a tick handed in in 20 orders |
| 2 | 1, 2, 4, 8 threads, order of work by chance | the same in every run, 20 towns drawn by chance and the street made by hand |
| 3 | 7 and 20 ticks a second, by a real clock, with solvers that are slower than the clock | the same |
| 4 | guards that answer late (0 to 40 ticks) | the same; no block of a claim is ever missing in the game |
| 5 | a store at the rim of what is read, its land late from the disk | the same; the store does go off |
| 6 | a sleeping building 200 long between a slow event and a quick one | the same; the quick one's end does hang on the slow one |
| 7 | a slow step beside a quick one | the same; the quick one does fall into the middle of the step |
| 8 | a piece thrown into another event's store | the same; the store does go off by the piece and not by the front |
| 9 | an orderly stop in the middle, at 20 moments | the same after going on |
| 10 | a kill between any two writes of the disk: each one of a run of the street, and 2000 by chance in drawn towns | the same after going on; no chest lost, none twice |
| 11 | the sum closes | exactly, at the end of every run above, and at every record |
| 12 | the world moved by 5, 0, 11 blocks (other borders of chunks) | the same, moved |

**Controls.** Each rule is taken out once, and the program has to *notice*: no waiting at all; distance counted straight through buildings; land not read taken for harmless; a slow step held to be done to its end; chunks saved before the log;
first-read land left out of the log. A control that is not noticed means that the scene does not try the rule, or that the rule is needless: which of the two is then to be shown.

**Measured, with what I hold to be good enough:** the account alone (no solver's time) for 1, 100 and 5000 events at once: at most 1 s of a thread in all for 5000, at most 100 MB, at most 1 ms of the world's thread in a tick in the middle; the save for 5000 events at most
20 MB; played again after a kill in at most 30 s.

**Simplicity.** Core without solvers at most 1000 lines, no class over 250, compiled with nothing but the JDK. Every rule of sections 4 and 9 gets one of: built as written, built plainer, needless (shown), not buildable plainly.

What I think will break (guess): the building that is awake and gets new blocks, since `Stand` takes no block in; the front, which answers its whole reach at one tick and not ring by ring.
