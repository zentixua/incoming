# A great sudden burst that is not late

**Для автора**

1. Внезапный взрыв 5000 динамита в обычном городе теперь почти успевает: рядом с игроком блоки ломаются в среднем на 0,5–1 секунду позже, чем должны, самые поздние на 1–2,5 секунды. Раньше расчёт обещал минуту-две.
2. Это верно для «разогретого» сервера. Самый первый такой взрыв после запуска опаздывает почти на 5 секунд; лечится прогревом при старте, но в игре это не проверено.
3. В очень плотной застройке часть блоков рядом с игроком опаздывает: до 4–5 секунд, при среднем и тяжёлом динамите от пятой части до трети блоков дольше двух секунд.
4. Сто зарядов по килограмму, разбросанных по всему городу, успевают; по 5 кг на грани, по 19 кг нет (в среднем 2,6 секунды). Если все сто рядом с игроком, не успевают и килограммовые: 4 секунды в среднем, до 7.
5. Разрушения от спешки не меняются: при любом порядке работы и любом числе потоков ломаются одни и те же блоки. Проверяющий нашёл тут настоящую ошибку, она исправлена.
6. Помогло четыре вещи: считать понемногу все дома сразу, а не один за другим; начинать с тех, что рядом с игроком; считать по восемь чисел сразу; шагать настолько широко, насколько позволяет само здание.
7. Если о взрыве известно заранее, рядом с игроком он не опаздывает почти совсем, даже если за секунду до него кто-то ломает стены: итог тот же, заново считаются от пятой части до половины домов.
8. Нашлась ошибка в прежнем замере: дом далеко от взрыва разваливался от газа, который до него не долетал.
9. Плохая новость для тех, кто ищет закон прочности: около предела итог меняется от любой мелочи, даже от округления, примерно на десятую часть упавших блоков. Мелкий шаг это не лечит.
10. В самой игре ничего не запускалось. Полёт обломков, свет и сеть сюда не входят, они добавят своё время.

---

For those who write the code. The trial is `probe/laws-fast`, on the foundation of #1673 as it stands. Marks: **PROVEN** (measured here; the program is named, its output lies in `results/`, `all.sh` and the last section repeat it), **REASONED**, **GUESS**. Everything is in-game.
Machine for every number: a cloud virtual machine, 4 threads of an Intel Xeon at 2.8 GHz, 15 GB, no graphics card, Java 21. Workers: 3, as the fourth thread is the world's, unless said. Blocks are at 0.4 of the strength.

## 1. Answer
**In an ordinary town, with the code compiled, the burst is about on time near a player, without a second law and without a limit. It is not in a dense town from some 5 kg a TNT on, nor with many charges in houses near the player, nor for the first burst after a start.** Lateness of a block is the clock on the wall when it is known to be lost, less the moment the law says it is lost. "Near": within 64 blocks. Town: 400 × 400 m (25 × 25 chunks), houses of some 850 and 1100 blocks of four stuffs, 254 of them every 24 m, or 480 every 18 m. Rest states are known before (section 5).

| Scene, 3 workers | near: middle | nine in ten | the last | over 2 s | all done |
|---|---|---|---|---|---|
| heap of 5000 × 1 kg, player 110 m off | 0.6 to 0.7 s | 0.6 to 0.8 | 1.2 to 1.4 | 0 % | 20 s |
| 5000 × 2 kg, 110 m | 0.5 | 0.7 | 1.1 | 0 | 22 |
| 5000 × 5 kg, 110 m | 0.8 | 1.2 | **2.5** | under 1 | 29 |
| 5000 × 10 kg, 110 m | 1.0 | 1.4 | **2.4** | 2 | 34 |
| 5000 × 19 kg, 150 m | 0.6 | 0.9 | 1.6 | 0 | 37 |
| 5000 × 19 kg, 85 m | 0.9 | 1.4 | **2.3** | under 1 | 37 |
| 480 houses, 5000 × 1 kg, 100 m | 0.6 | 1.2 | 1.8 | 0 | 32 |
| 480 houses (another town), × 2 kg, 95 m | 1.3 | 2.0 | **3.5** | 8 | 42 |
| 480 houses, × 5 kg, 110 m | 1.7 | **2.9** | **4.7** | **38** | 47 |
| 480 houses, × 19 kg, 150 m | 1.5 | **2.3** | **4.6** | **21** | 71 |
| 100 × 1 kg over the whole town, every other one in a house | 0.7 | 0.8 | 1.6 | | 17 |
| 100 × 5 kg, two draws | 1.4, 1.5 | 1.8, **2.1** | **2.1**, **2.8** | | 27 |
| 100 × 19 kg | **2.6** | **4.0** | **5.0** | | 37 |
| 100 × 1 kg within 160 × 160 m round the player | **4.3** | **5.6** | **7.4** | | 12 |
| 100 × 5 kg, the same | **6.5** | **8.5** | **9.8** | | 15 |
| **just started,** 5000 × 1 kg, 110 m | **3.8** | **3.9** | **4.6** | **100** | 23 |
| **just started,** 5000 × 19 kg, 150 m, three times | **4.6 to 4.8** | **5.0 to 5.2** | **5.6 to 5.9** | **99** | 41 |

PROVEN (`Burst`, `Salvo`; `burst.txt`, `salvo.txt`, `cold.txt`). Bold is over the 2 s asked for; "all done" is under 120 s everywhere. With the writing of blocks by the world's thread counted in, 500 a tick (taken from #1668's 20 µs a block, not run here), nearly all rows move by under 0.1 s; where the player stands in the middle of the 19 kg ruin the middle goes from 0.9 to 1.6 s.

**The first burst.** All rows but the last two were measured after some 25 s of other bursts on the same shapes of house, so that the compiler had done its work. Without it everything is 3 to 4 s later, 2.3 to 2.9 s of that in the fields alone. A great burst is rare, so without a remedy the cold row is what a player gets. The remedy is to run small bursts in the background at start; that the warm rows follow from it is measured, how short it may be is not.

**The honest least time** on this machine, compiled, is some 0.5 s: 0.4 to 0.5 s for the fields of the front on three threads, which everything waits for, and the first look at a house. Below that only a warning helps (section 5).

**What these times leave out**, all of it real cost in the game: the copy of the land (7 ms by #1668), falling pieces as bodies and what they strike, light, packets, other work on the same threads.

## 2. Where the minute went
The foundation reckoned 2 s of a thread a chunk of houses from a charge *inside* a house. Three things were wrong with that.
1. **Outside houses were flattened by gas that never came** (PROVEN, by reading `House` and running it). `House` gives all heat of its charge to the nearest piece of air in the house's box, wherever the charge is. A house 120 m from 5 t, past the 60 m to which that program works its front, got no push at all and lost all 854 blocks. By the foundation's own section 6 open air has no state, so `Plot` gives gas only to a house the charge is in. The air was also most of the cost of such a house, 4 to 5 s of 5 to 6 (seen in a first program that is not kept); for a charge inside it is half (`Airs`).
2. **Most of the time went into houses in which nothing more happened.** Losses come in the first tenths of a second: in both towns, at every distance, half of them within 0.01 to 0.26 s of the front and nine in ten by 0.9 s (`All`, PROVEN). But each house is followed until half a second has been quiet. So "house by house to its end" is the wrong order (section 4).
3. **The sums themselves were slow** (section 3).

## 3. The same law, cheaper
| Part | Was | Is | Same result? |
|---|---|---|---|
| Solid, 32 houses, 95 t | 105 s of threads | 23 s | the same law, rounding and step differ: below |
| Solid, 64 houses, 5 t | 145 s | 26 s, compiling included | as above |
| Front's fields, 284 m | 1.2 s | 0.9 to 1.0 s on one thread, 0.40 to 0.60 on three | **to the last bit**, and what breaks in the same order (`Fields`); the same on three threads in 36 of 36 fresh starts with the processor overloaded (`cold.sh`) |
| Air of a house, 0.3 s after 1 and 19 kg | 1.8, 3.2 s | 0.54, 0.95 s | pressures within 0.05 kPa, pushes within 0.1 % at four places of one house in which nothing breaks (`Breath`) |
| To begin with a house | 27 ms rest state + 8 front | 0.3 to 4 + 8 | rest state hangs on the building alone |
| Fronts of 100 charges of 1 kg | worked whole to 60 m: 27 s | 0.2 s | 388 blocks near the player for 366, 5637 for 5629 farther off (`reach.txt`): within what any disturbance does, not equal |

PROVEN. How:
- **Flat arrays, eight at once.** In plain Java 21 the compiler turns a loop into vector instructions only if every array in it has the same plain index; one array read at another offset and it does not (3 to 5 times slower). So neighbours are first copied in runs, then worked. Numbers next to nothing (below 1e-38) cost the air about a third of its time; they are made nothing. No native code, no flag.
- **A joint carries its force along** and adds what each step stretches it, where `Quick` works it anew from the places of both ends. `Swift` is the proof that the arrays themselves change nothing: it keeps `Quick`'s order of sums and gives every place and speed the same to the last bit in four known falls, at 0.9 to 1.8 times the speed. `Light` is the quick form: 32 bits, 2.6 to 7.1 times.
- **The step a building allows.** `Quick` takes the sum of all stiffness round the stiffest block as its bound. The quickest sway a whole building really has allows steps 1.76 to 2.02 times as long (`Stiff`, seven buildings). `Rest.step` finds it by rounds, once a building, and takes 0.85 of it. This is standard: Abaqus/Explicit begins with the cautious estimate by element and goes over to [one of the whole model](https://abaqus-docs.mit.edu/2017/English/SIMACAEGSARefMap/simagsa-c-nlnautomaticexp.htm). It is no coarser step under load: it follows from the building alone and is the same for everybody.
- **A front ends where it can break no pane any more,** by the strongest share left anywhere in its shell.

**Is it the same ruin?** Not block for block, and no cheaper form could be: **any disturbance moves the ruin as much as another.** In shares of what is lost (`Steps`):

| Against | 5 t, 64 houses | 95 t, 32 houses |
|---|---|---|
| `Quick` and the quick form | 9.1 % | 6.1 % |
| the quick form and half its step | 10.0 % | 5.5 % |
| half and a quarter of the step | 10.5 % | not run |
| lost in all, `Quick` and quick form | 3811, 3819 | 14599, 14637 |

With a charge *in* the house (`Indoors`, twelve places of the third judge, 1 kg) it is less clean. Wood loses 1502 for 1611, masonry 1664 for 1619, block for block 42 and 43 % apart where `House` at half its step is 33 and 26 % from itself. Brick agrees at eleven places; at one it loses 105 for 21. There `House` itself goes from 8 to 119 with 6 % more or less of the charge (`Nudge`), so it is a cliff; but a shift of ours worth a few per cent of the charge cannot be ruled out. **Open.**

**What the front is told.** In the towns it passes every wall that `Break` takes, as the foundation has it, though one in eight of those blocks stays by its joints; `Indoors` shuts walls to it, as `House` does. It matters: with walls shut the 5 t town loses some 15 % fewer blocks (the refuter's run, before the last repairs).

**For those who seek the law of the solid** (PROVEN for this solver in these towns): a finer step does not settle the ruin. Between the longest step and a quarter of it, and between 64 and 32 bits, 9 to 11 % of the lost blocks change at 5 t and some 6 % at 95 t, and not less with finer steps. A law that is to pass "half the step moves 3 %" has to be less sharp near its limit; no number of steps will do it.

## 4. The order of work
| 5 t, player 110 m off, 3 workers | near: middle | nine in ten | the last | ruin |
|---|---|---|---|---|
| from the place outwards, house by house (the foundation's reckoning) | 7.5 s | 8.1 | 14.7 | `4f1dee38f406254e` |
| nearest to the player first, house by house | 0.8 | 2.1 | 2.2 | the same |
| **a little of each, by who is most behind** | 0.6 | 0.6 | 1.2 | the same |

PROVEN. The rule (`Burst`, order "doubt"): houses within 64 blocks of a player before all others; among them a hundredth of a second of play at a time to the one whose clock is furthest behind; a house in which nothing has given for a while waits up to 2 s more, for it seldom loses anything. It is a rule of *when* only. Without the bound of 2 s one house that paused and then fell came 20 s late.

**The ruin is the same to the last bit** (which blocks, in which order, at which moment) in every order tried, on 1, 2, 3 and 4 threads, with rest states known before or found during the burst, compiled or just started: PROVEN for 5 t and 95 t. It was not so in the first form: the sides of one shell of the front were worked at once, and at its corners one side looks at a cell of the next. With slow threads that gave another ruin in 5 of 11 fresh starts. The sides now go one after the other, each cut over the threads. It follows from the building's inputs alone. What was not run with it: waiting between islands (#1673's `core` has that, with stand-in laws) and pieces of one house that strike another.

| 95 t, 150 m off | 1 worker | 2 | 3 | 4 |
|---|---|---|---|---|
| near: middle / last | 2.3 / 6.3 s | 1.1 / 2.7 | 0.6 / 1.6 | 0.6 / 1.2 |
| all | 108 s | 56 | 37 | 28 |

## 5. What can be done ahead
**Rest states** hang on the building alone. They may be found when land near a player comes into memory, 27 ms a house in the background. With none known and no two houses taken for alike the 95 t burst is 0.3 s later (0.9 s in the middle, 1.8 the last): PROVEN.

**A fuse** (`Ahead`, 95 t, 3 workers, 254 houses). Everything is worked on copies as if it had gone off, the houses near the player first. To make it hard, players take twelve blocks out of walls one second before the burst. Then the front is worked again, and an answer stands if the house has the same blocks under the same loads, panes and moments, to the last bit; houses near the player are looked through and worked first.

| Warning | ready at the burst | answers kept / worked anew | near: middle, last | all done after |
|---|---|---|---|---|
| none | 0 | | 0.70, 1.39 s | 39 s |
| 4 s | 13 | 3 / 17 | 0.00, 0.11 | 37 s |
| 30 s | 151 | 151 / 67 | 0.00, 0.20 | 21 s |
| 3 min | 254 | 180 / 74 | 0.00, 0.16 | 15 s |
| 60 s, three other draws of the twelve blocks | 254 | 202 / 52, 132 / 122, 146 / 108 | 0.00, 0.00 to 0.72 | 9 to 20 s |
| 60 s, nothing changed | 254 | 254 / 0 | 0.00, 0.00 | 0.3 s |

PROVEN: **the ruin is that of a burst over the changed town that nobody announced, in all of them.** Some 40 s are enough for all 254 houses. What a fuse gives far off hangs on what changes: twelve blocks anywhere spoil a fifth to a half of the answers (up to nine in ten in the refuter's draws), mostly by the last digits of a load, and not only in the houses touched. Rounding loads coarser would keep more, but that is a number of the law, to be fixed for the version and never for the hurry.

## 6. What was looked at and did not pay
- **One house worked for equal houses:** of 254 houses none had equal blocks *and* loads with another (PROVEN, `Foretold`). Only the rest state is shared.
- **Chunks told at once, nothing stands or all is gone:** no rule needed. A house close to 95 t costs 0.06 to 0.12 s of a thread, as what has gone leaves the sums (PROVEN, `All`). For "nothing happens" no safe early answer was found: at 5 t 61 houses lose nothing, but the one test at rest that was never wrong (#1673, [blow]) clears only blows under 2 kPa, and the weakest here are about 6.
- **Far charges joined into one front** (Barnes and Hut): not needed. At 1 and 5 kg all fronts together are under 1 s of threads, at 19 kg 8 of 110. It would be a second way to one answer.
- **The card.** Small steps suit it, but the ruin would hang on the maker of the card, and a server has none (REASONED).
- **Native code:** perhaps half the time again (GUESS); three systems to build for, and the same bits on all of them to be proven.

## 7. What the client may show at once
The front's own rule for walls (`Break`) is ready with the house's box, before any joint is asked. Of the blocks it takes 88 % (5 t) and 87 % (95 t) are lost in the end, and they are 30 and 40 % of all that is lost (`Foretold`, PROVEN). So **dust, flash and sound may start there at once; a block may not vanish there,** for one in eight stays. Panes are the server's at once in any case. That dust over the first second hides what is late is likely (REASONED); nobody has looked at it.

## 8. With today's `Break` and `Frame` instead
The same front and order of work, and `Fall` (settled, without picture) for what holds: near houses are answered 0.9 to 1.0 s after the front in the middle and 1.2 at most, the whole town in 2.5 to 3.4 s; a house costs 9 to 17 ms, 70 at most (`Today`, PROVEN). So with any quick law of the solid the front is what remains, and the order of work, the fields and the fuse serve whichever law wins. Order of work from section 4 needs one thing of a law: that it can be stopped and gone on with. `Frame` need not be, it is over in one piece. It breaks other blocks: 7968 for 17,246 at 5 t. Which is right is not asked here.

## 9. How others do it
- **Explicit codes** for crashes and collapse: the step by the whole model's own sway, as above ([Abaqus](https://abaqus-docs.mit.edu/2017/English/SIMACAEGSARefMap/simagsa-c-nlnautomaticexp.htm)). They also make small parts heavier to lengthen the step ([mass scaling](https://abaqus-docs.mit.edu/2017/English/SIMACAEANLRefMap/simaanl-c-massscaling.htm)); that changes the answer, so it was left alone.
- **NVIDIA Blast** gives its stress solver [a set number of rounds a frame](https://docs.omniverse.nvidia.com/extensions/latest/ext_blast.html) and may [merge nodes](https://nvidia-omniverse.github.io/PhysX/blast/docs/api/extensions/ext_stress.html) for speed, with sparser cracks. That is exactly what the foundation forbids: an end that follows from the time there was.
- **Unreal's Chaos** can [record a fall and play it back](https://dev.epicgames.com/documentation/unreal-engine/API/Plugins/ChaosCaching/AChaosCacheManager): the fuse of section 5, but for a world that does not change meanwhile.
These pages were read as search excerpts only. No published engine was found that keeps both the one end and the time.

## 10. What is left, worst first
1. **The first burst after a start** is 4 to 5 s late until the engine warms itself up.
2. **Many charges in houses near one player** (4 to 7 s in the middle for 100 within 160 m). What counts is how many rooms have gas near him, not what a charge weighs: a room's air costs 0.5 to 1 s of a thread. It is what to make cheaper next.
3. **A dense town from some 5 kg on** (a fifth to two fifths of near blocks over 2 s). One or two more workers would do by the table of section 4 (REASONED).
4. **Indoors the quick form is not shown to be the same as `House`** within its own chance.
5. **Nothing ran in the game,** and falling pieces, which cost today's mod most in such a burst, are not in any number here.
6. Two ceilings are laid on fronts that meet (foundation, section 6); `Salvo` adds fronts up without them, so where several meet it breaks too much rather than too little.
7. Flat towns, seven kinds of house (three stuffs two ways round, and five storeys), none of a player's making. Odd joints (edges of stairs and roofs) are still worked one by one: a cottage gains only 2.6 times.
8. Several players: each has an equal share of the workers by the foundation, so near one of four players it is about as with a quarter of the threads (REASONED).

**For the foundation:** the row "a sudden great burst is late" can read: near a player 0.5 to 1 s in the middle and 1 to 2.5 s at most for 5000 TNT of 1 to 19 kg among 254 houses, compiled; up to 5 s in a dense town or just started; 100 charges on time only while few of them stand in houses near him. "Said ahead" goes from REASONED to PROVEN for the front and the solid of one burst.

**What a fresh reader broke.** The threads at the corners of a shell (above); the cold start, the crowded salvo and the middle weights, none of which the first report had; a comparison of answers that left out panes and moments; 300 Pa that stayed on a building after the calm; the second look that began far off. All mended or said here, and every number is from after the repairs unless it says otherwise.

## 11. Repeat
```sh
git fetch origin claude/laws-trial-force && git archive FETCH_HEAD probe/laws-trial-force | tar x
cd mod && ./gradlew :effects:joltData && cd ../probe/laws-fast
./run.sh Burst 95000 150 0 3 known doubt     # kg, player's x and z, workers, rest states known|once|each, orders
./all.sh                                     # everything in results/, over an hour, nothing else running
```
What each program does stands at its head.
