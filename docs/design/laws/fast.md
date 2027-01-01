# A great sudden burst that is not late

**Для автора**

1. Внезапный взрыв 5000 динамита среди домов теперь успевает: рядом с игроком блоки ломаются в среднем на 0,6–0,8 секунды позже, чем должны, самые поздние примерно на 2 секунды. Раньше расчёт обещал минуту-две.
2. Весь город из 254 домов досчитывается за 19–37 секунд, дальние дома последними.
3. Сто зарядов по килограмму в разных местах тоже успевают. Сто самых тяжёлых (19 кг) пока нет: рядом с игроком 2,3 секунды в среднем, до 4.
4. В очень плотной застройке с самым тяжёлым динамитом каждый пятый блок рядом с игроком опаздывает больше чем на 2 секунды.
5. Разрушения от спешки не меняются: при любом порядке работы, на одном, двух, трёх и четырёх потоках ломаются одни и те же блоки.
6. Помогло четыре вещи: считать понемногу все дома сразу, а не один за другим; начинать с тех, что рядом с игроком; переписать расчёт так, чтобы процессор считал по восемь чисел; шагать настолько широко, насколько позволяет само здание.
7. Если о взрыве известно заранее, всё считается во время фитиля. Если за секунду до взрыва кто-то сломал стену, пересчитываются только затронутые дома, итог тот же.
8. Нашлась ошибка в прежнем замере: дом далеко от взрыва разваливался от газа, который до него не долетал.
9. Плохая новость для тех, кто ищет закон прочности: около предела итог меняется от любой мелочи, даже от округления, примерно на десятую часть упавших блоков. Мелкий шаг это не лечит.
10. В самой игре ничего не запускалось. Полёт обломков, свет и сеть сюда не входят, они добавят своё время.

---

For those who write the code. The trial is `probe/laws-fast`, on the foundation of #1673 as it stands. Marks: **PROVEN** (measured here; the program is named, its output lies in `results/`, `all.sh` and the last section repeat it), **REASONED**, **GUESS**. Everything is in-game.
Machine for every number: a cloud virtual machine, 4 threads of an Intel Xeon at 2.8 GHz, 15 GB, no graphics card, Java 21. Workers: 3, as the fourth thread is the world's, unless said. Blocks are at 0.4 of the strength.

## 1. Answer
**The burst asked for is on time near a player; no second law and no limit was needed.** Lateness of a block is the clock on the wall when it is known to be lost, less the moment the law says it is lost. "Near": within 64 blocks. Town: 400 × 400 m (25 × 25 chunks), houses of some 850 and 1100 blocks of four stuffs, 254 of them every 24 m, or 480 every 18 m.

| Scene, 3 workers | near: middle | nine in ten | the last | all done |
|---|---|---|---|---|
| 5000 × 1 kg in a heap, player 110 m off | 0.6 s | 0.6 | 1.2 | 19 s |
| 5000 × 19 kg, 150 m off | 0.7 | 0.9 | 1.8 | 37 s |
| 5000 × 19 kg, 85 m off | 0.8 | 1.3 | **2.1** | 37 s |
| 5000 × 1 kg, 480 houses, 100 m off | 0.5 | 1.2 | **2.2** | 32 s |
| 5000 × 19 kg, 480 houses, 150 m off | 1.4 to 1.6 | **2.1 to 2.3** | **4.1 to 4.4** | 67 s |
| 100 × 1 kg apart, every other one in a house | 0.7 | 0.8 | 1.6 | 18 s |
| 100 × 5 kg apart | 1.4 | 2.0 | **2.6** | 25 s |
| 100 × 19 kg apart | **2.2** | **3.2** | **4.2** | 35 s |

PROVEN (`Burst`, `Salvo`; `burst.txt`, `salvo.txt`, `written.txt`; repeats within 0.1 s). Bold is over the 2 s asked for. "All done" is under the 120 s everywhere. With the writing of blocks by the world's thread counted in, 500 a tick (taken from #1668's 20 µs a block, not run here), the three scenes of 254 houses read 0.6, 0.7 and 1.1 s in the middle and the last blocks come no more than 0.05 s later.

**The honest least time** on this machine is some 0.5 s: 0.4 s for the fields of the front on three threads, which everything waits for, and the first look at a house. Below that only a warning helps (section 5).

**What these times leave out**, all of it real cost in the game: the copy of the land (7 ms by #1668), falling pieces as bodies and what they strike, light, packets, other work on the same threads. The first burst after a start is some half a second later, until the compiler has done its work; an engine can run a small one at start (REASONED).

## 2. Where the minute went
The foundation reckoned 2 s of a thread a chunk of houses from a charge *inside* a house. Three things were wrong with that.
1. **Outside houses were flattened by gas that never came** (PROVEN, by reading `House` and running it). `House` gives all heat of its charge to the nearest piece of air in the house's box, wherever the charge is. A house 120 m from 5 t, past the 60 m to which that program works its front, got no push at all and lost all 854 blocks. By the foundation's own section 6 open air has no state, so `Plot` gives gas only to a house the charge is in. The air was also most of the cost: 4.3 to 5.2 s of 5 to 6.
2. **Most of the time went into houses in which nothing more happened.** In half to all of the blocks' number, losses come in the first tenths of a second: in the 5 t town half of them within 0.01 to 0.3 s of the front and nine in ten by 0.6 s, at every distance. But each house is followed until half a second has been quiet. So "house by house to its end" is the wrong order (section 4).
3. **The sums themselves were slow** (section 3).

## 3. The same law, cheaper
| Part | Was | Is | Same result? |
|---|---|---|---|
| Solid, 32 houses, 95 t | 110 s of threads | 22 s | the same law, rounding and step differ: below |
| Solid, 64 houses, 5 t | 147 s | 23 s, compiling included | as above |
| Front's fields, 284 m | 1.2 s | 0.9 s on one thread, 0.40 on three | **to the last bit**, and what breaks in the same order (`Fields`) |
| Air of a house, 0.3 s after 1 and 19 kg | 1.7, 3.1 s | 0.54, 0.96 s | pressures within 0.05 kPa, pushes within 0.1 % at four places (`Breath`) |
| To begin with a house | 27 ms rest state + 8 front | 0.3 to 4 + 8 | rest state hangs on the building alone |
| Front of one of 100 small charges | worked to 60 m: 24 s for all | 0.2 s | 364 and 365 blocks near the player, 5617 and 5686 farther off |

PROVEN. How:
- **Flat arrays, eight at once.** In plain Java 21 the compiler turns a loop into vector instructions only if every array in it has the same plain index; one array read at another offset and it does not (3 to 5 times slower). So neighbours are first copied in runs, then worked. Numbers next to nothing (below 1e-38) cost the air a third to a half of its time; they are made nothing. No native code, no flag.
- **A joint carries its force along** and adds what each step stretches it, where `Quick` works it anew from the places of both ends. `Swift` is the proof that the arrays themselves change nothing: it keeps `Quick`'s order of sums and gives every place and speed the same to the last bit in four known falls, at 0.8 to 1.9 times the speed. `Light` is the quick form: 32 bits, 2.4 to 7.4 times.
- **The step a building allows.** `Quick` takes the sum of all stiffness round the stiffest block as its bound. The quickest sway a whole building really has allows steps 1.76 to 2.02 times as long (`Stiff`, seven buildings). `Rest.step` finds it by rounds, once a building, and takes 0.85 of it. This is standard: Abaqus/Explicit begins with the cautious estimate by element and goes over to [one of the whole model](https://abaqus-docs.mit.edu/2017/English/SIMACAEGSARefMap/simagsa-c-nlnautomaticexp.htm). It is no coarser step under load: it follows from the building alone and is the same for everybody.
- **A front ends where it can break no pane any more,** by the strongest share left anywhere in its shell.

**Is it the same ruin?** Not block for block, and no cheaper form could be: **any disturbance moves the ruin as much as another.** In shares of what is lost (`Steps`):

| Against | 5 t, 64 houses | 95 t, 32 houses |
|---|---|---|
| `Quick` and the quick form | 9.0 % | 5.6 % |
| the quick form and half its step | 10.1 % | 6.8 % |
| half and a quarter of the step | 9.5 % | not run |
| lost in all, `Quick` and quick form | 3827, 3805 | 14475, 14260 |

With a charge *in* the house (`Indoors`, twelve places of the third judge, 1 kg) it is less clean. Wood loses 1503 for 1611, masonry 1678 for 1619, block for block 42 and 44 % apart where `House` at half its step is 33 and 26 % from itself. Brick agrees at eleven places; at one it loses 107 for 21. There `House` itself goes from 8 to 119 with 6 % more or less of the charge (`Nudge`), so it is a cliff; but a shift of ours worth a few per cent of the charge cannot be ruled out. **Open.**

**For those who seek the law of the solid** (PROVEN for this solver in these towns): a finer step does not settle the ruin. From double to a quarter of the step, and from 64 to 32 bits with the step kept, 8 to 12 % of the lost blocks always change. A law that is to pass "half the step moves 3 %" has to be less sharp near its limit; no number of steps will do it.

## 4. The order of work
| 5 t, player 110 m off, 3 workers | near: middle | nine in ten | the last | ruin |
|---|---|---|---|---|
| from the place outwards, house by house (the foundation's reckoning) | 6.3 s | 7.5 | 13.7 | `0bed100c87956600` |
| nearest to the player first, house by house | 0.5 | 2.0 | 2.1 | the same |
| **a little of each, by who is most behind** | 0.6 | 0.6 | 1.2 | the same |

PROVEN. The rule (`Burst`, order "doubt"): houses within 64 blocks of a player before all others; among them a hundredth of a second of play at a time to the one whose clock is furthest behind; a house in which nothing has given for a while waits up to 2 s more, for it seldom loses anything. It is a rule of *when* only. Without the bound of 2 s one house that paused and then fell came 20 s late.

**The ruin is the same to the last bit** (which blocks, in which order, at which moment) in every order tried, on 1, 2, 3 and 4 threads, with rest states known before or found during the burst: PROVEN for 5 t and 95 t. It follows from the building's inputs alone. What was not run with it: waiting between islands (#1673's `core` has that, with stand-in laws) and pieces of one house that strike another.

| 95 t, 150 m off | 1 worker | 2 | 3 | 4 |
|---|---|---|---|---|
| near: middle / last | 2.2 / 6.5 s | 1.2 / 3.1 | 0.6 / 1.7 | 0.6 / 1.3 |
| all | 109 s | 55 | 37 | 28 |

## 5. What can be done ahead
**Rest states** hang on the building alone. They may be found when land near a player comes into memory, 27 ms a house in the background. With none known and no two houses taken for alike the 95 t burst is 0.3 s later (0.9 s in the middle, 2.0 the last): PROVEN.

**A fuse** (`Ahead`, 95 t, 3 workers, 254 houses). Everything is worked on copies as if it had gone off, the houses near the player first. To make it hard, players take twelve blocks out of walls one second before the burst. Then the front is worked again, and an answer stands if the house has the same blocks under the same loads, to the last bit.

| Warning | ready at the burst | answers kept / worked anew | near: middle, last | all done after |
|---|---|---|---|---|
| none | 0 | | 0.64, 1.35 s | 36 s |
| 4 s | 14 | 3 / 17 | 0.00, 0.16 | 35 s |
| 30 s | 164 | 160 / 70 | 0.42, 1.03 | 18 s |
| 3 min | 254 | 180 / 74 | 0.34, 0.92 | 12 s |

PROVEN: **the ruin is the same in all four,** the changed town's. Some 40 s of warning are enough for everything here. Two things to mend when it is built (REASONED): the second look goes through all houses before it works any, so a late change costs 1.4 s where near houses first would cost a fraction; and twelve blocks spoil 74 answers, mostly by changes of a load in its last digits. Rounding loads coarser would keep more answers but is a change of the law's numbers, so it has to be fixed for the version, not for the hurry.

## 6. What was looked at and did not pay
- **One house worked for equal houses:** of 254 houses none had equal blocks *and* loads with another (PROVEN, `Foretold`). Only the rest state is shared.
- **Chunks told at once, nothing stands or all is gone:** no rule needed. A house close to 95 t costs 0.1 to 0.2 s of a thread, as what has gone leaves the sums (PROVEN, `All`, not in `results/`). For "nothing happens" no safe early answer was found: at 5 t 61 houses lose nothing, but the one test at rest that was never wrong (#1673, [blow]) clears only blows under 2 kPa, and the weakest here are about 6.
- **Far charges joined into one front** (Barnes and Hut): not needed. At 1 and 5 kg all fronts together are under 1 s of threads, at 19 kg 8 of 105. It would be a second way to one answer.
- **The card.** Small steps suit it, but the ruin would hang on the maker of the card, and a server has none (REASONED).
- **Native code:** perhaps half the time again (GUESS); three systems to build for, and the same bits on all of them to be proven.

## 7. What the client may show at once
The front's own rule for walls (`Break`) is ready with the house's box, before any joint is asked. Of the blocks it takes 89 % (5 t) and 87 % (95 t) are lost in the end, and they are 29 and 41 % of all that is lost (`Foretold`, PROVEN). So **dust, flash and sound may start there at once; a block may not vanish there,** for one in eight stays. Panes are the server's at once in any case. That dust over the first second hides what is late is likely (REASONED); nobody has looked at it.

## 8. With today's `Break` and `Frame` instead
The same front and order of work, and `Fall` (settled, without picture) for what holds: near houses are answered 0.7 to 0.8 s after the front in the middle and 0.9 to 1.0 at most, the whole town in 2.5 to 3 s; a house costs 9 to 16 ms, 86 at most (`Today`, PROVEN). So with any quick law of the solid the front is what remains, and the order of work, the fields and the fuse serve whichever law wins. Order of work from section 4 needs one thing of a law: that it can be stopped and gone on with. `Frame` need not be, it is over in one piece. It breaks other blocks: 7968 for some 17,900 at 5 t. Which is right is not asked here.

## 9. How others do it
- **Explicit codes** for crashes and collapse: the step by the whole model's own sway, as above ([Abaqus](https://abaqus-docs.mit.edu/2017/English/SIMACAEGSARefMap/simagsa-c-nlnautomaticexp.htm)). They also make small parts heavier to lengthen the step ([mass scaling](https://abaqus-docs.mit.edu/2017/English/SIMACAEANLRefMap/simaanl-c-massscaling.htm)); that changes the answer, so it was left alone.
- **NVIDIA Blast** gives its stress solver [a set number of rounds a frame](https://docs.omniverse.nvidia.com/extensions/latest/ext_blast.html) and may [merge nodes](https://nvidia-omniverse.github.io/PhysX/blast/docs/api/extensions/ext_stress.html) for speed, with sparser cracks. That is exactly what the foundation forbids: an end that follows from the time there was.
- **Unreal's Chaos** can [record a fall and play it back](https://dev.epicgames.com/documentation/unreal-engine/API/Plugins/ChaosCaching/AChaosCacheManager): the fuse of section 5, but for a world that does not change meanwhile.
These pages were read as search excerpts only. No published engine was found that keeps both the one end and the time.

## 10. What is left, worst first
1. **100 × 19 kg near a player** (2.2 s in the middle) and **95 t in a dense town** (a fifth over 2 s) are late. In the salvo the near houses wait for some 30 fronts and for the air of the rooms, 0.5 to 1 s of a thread a house. Two more workers would do by the table of section 4 (REASONED). The air is what to make cheaper next.
2. **Indoors the quick form is not shown to be the same as `House`** within its own chance.
3. **Nothing ran in the game,** and falling pieces, which cost today's mod most in such a burst, are not in any number here.
4. Two ceilings are laid on fronts that meet (foundation, section 6); `Salvo` adds fronts up without them, so where several meet it breaks too much rather than too little.
5. One flat town, seven kinds of house (three stuffs two ways round, and five storeys), none of a player's making. Odd joints (edges of stairs and roofs) are still worked one by one: a cottage gains only 2.4 times.
6. Several players: each has an equal share of the workers by the foundation, so near one of four players it is about as with a quarter of the threads (REASONED).

**For the foundation:** the row "a sudden great burst is late" can read: near a player 0.6 to 0.8 s in the middle and some 2 s at most for 5000 TNT of 1 to 19 kg among 254 houses, 100 charges of 1 kg likewise, not yet for 100 of 19 kg. "Said ahead" goes from REASONED to PROVEN for the solid and the front of one burst.

## 11. Repeat
```sh
git fetch origin claude/laws-trial-force && git archive FETCH_HEAD probe/laws-trial-force | tar x
cd mod && ./gradlew :effects:joltData && cd ../probe/laws-fast
./run.sh Burst 95000 150 0 3 known doubt     # kg, player's x and z, workers, rest states known|once|each, orders
./all.sh                                     # everything in results/ but written.txt, some 35 minutes, nothing else running
```
`written.txt` is `Burst` and `Salvo` once more with the writer's ticks. What each program does stands at its head.
