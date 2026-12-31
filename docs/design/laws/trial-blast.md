# Trial: one blast for every size

Question: can one law and one way of working carry 1 TNT, 5000 TNT and a nuclear charge, with the same kind of ruins, without switching between modes?

**Verdict: yes, in one form, for the wave and for what the wave breaks: a coarse field once a charge, blocks chunk by chunk on demand.** The same code with the same constants went from 1 kg to 1 Mt and never asks how strong the charge is. **The trial itself is not fit to be built in as it stands:** it is four to seven times dearer than the nuke's planner, too dark on the diagonals, unchecked in dense streets, and salvos do not pay. It does not cover holes, gases and falls. So: build on this form, not on this code, and only after the four checks under "What would overturn it".

Marks: **PROVEN** (measured here, or published), **REASONED**, **GUESS**. Machine for all numbers: a cloud virtual machine, 4 threads of an Intel Xeon at 2.1 GHz, 15 GB, no graphics card, Java 21. Times vary by a fifth from run to run.

## The claims about today, checked
PROVEN, from the code and `TrialBench small`.
- `Wave.FURTHEST` = 64 blocks, `Charge.MOST` = 100 t. The first bites long before the second: on the ground boards still give way at 78 m from 500 kg, 105 m from 1 t, 624 m from 100 t. From about 300 kg on, today's wave is cut off, not weak.
- Glass beyond 64 m goes by a third way (`Far`, `Panes`), to 240 m, with one mean strength for all sides.
- Cells grow by the cube: 2 ms for one TNT (19 kg), 65 ms from 500 kg on, where the limit holds it.
- The nuke has a planner of its own by chunks. It has no shade: pressure is the open field's wherever the sky is within four blocks. It shares `Break` with the ordinary blast.
- **The two ways do not agree where they could meet.** A charge in the middle of a dense glass city, blocks broken by the wave alone within 64 m (`trial_blast_same`; the planner is given the nuclear yield with the same wave pressure, whose push is longer, and was never made for such small ones; panes are included):

| | ordinary | nuke's planner |
|---|---|---|
| 1 t | 13,389 | 30,747 |
| 100 t | 30,401 | 87,178 |

  Two to three times: a switch between them would show wherever it was put.

## The trial
`mod/src/devtest/java/ua/zentix/incoming/trial/OneFront.java`, not in the jar.

1. **The open wave comes from the cause** (`OneFront.Wave`): pressure and impulse by range. TNT: Kinney and Graham 1985 (`Shock`), 1.8 times on the ground. Nuclear: `HobBlast` and its own push. The front does not know which it has.
2. **The front** goes shell by shell from the charge. A cell takes from the shell before it along the ray: short characteristics ([Kunasz and Auer 1988](https://doi.org/10.1016/0022-4073(88)90021-0)).
3. **Round corners and through gaps:** the energy of the wave (the square of its share) spreads across the way by diffusion; a shade's edge is as wide as the root of (0.7 · wave length · way) for the peak, 2 for the impulse. The form is that of the paraxial wave equation; the wave length is the push's duration times the speed of sound.
4. **Load on a block:** the reflected blow until it clears (3·S/U), then what is before the wall less what is behind it, and drag (UFC 3-340-02, 2-15.3, as `WaveLoad` has it). What is behind is read from a first pass of the front itself.
5. **What gives way:** `Break`, unchanged.
6. **Detail:** cell = max(1, way / 64) blocks, to a power of two. Each doubling of the way costs the same. Where cells are larger than a block, a chunk is looked at again in blocks, with 16 blocks of land on the side the wave comes from, and takes its rim from the coarse cells.
7. **By chunks:** a chunk's answer depends on the fields and the land only.

## Is the law right?
| Check | Result | Mark |
|---|---|---|
| Shade behind a closed rigid ring wall, 0.2 to 4 wave lengths high, 66 places, against the Euler equations (`trial-blast/shade.cpp`) | peak within a factor 1.36 (rms), too high on the mean, worst (about 1.5) for walls of 2 to 4 wave lengths; impulse within 1.11 (places where the run ended before the push did are left out) | PROVEN |
| Behind a slit of 2 and 8 m, pushes 5 and 20 m long, 64 places (`slit.cpp`), along an axis | peak within 1.4, impulse within 1.2 | PROVEN |
| Two numbers for all 130 places | `TrialFit` | PROVEN |
| Today's wave behind the same walls | nothing at all for the first height of the wall behind it, where the equations give 0.3 to 0.7 of the peak | PROVEN |
| **The same screen on every bearing** (`bearing`, 20 wide, 8 m behind it) | even to 15°, a fifth less at 30° at 30 m; **at 45° only a third of the peak at 30 m, two thirds at 90 m** | PROVEN fault |
| Brick houses of Jarrett 1968 (constants as `FacadeTest` has them; the paper was not at hand), 50 kg to 1 Mt | at 9.6 (walls stand) no block goes at any size. At 3.8 (demolished) the front loses 11 to 42 of 54, but the other walls **0 of 138 up to 10 t**, 14 at 100 t, 114 to 121 from 1 kt on. At 5.6 (half the walls) 6 to 35, none for 2 and 10 t | PROVEN; right at the far rim and for great charges, **too little for small ones**. Whether falls or `Break` are missing there is open |
| Many houses one behind another; a hole in three dimensions | not checked against anything | **open** |

The first form of the law spread the pressure itself. It fitted the walls better (1.2) and let three to ten times too little through a gap; only both checks together showed it.

**The diagonal fault** comes from working in cubic shells: on the slant a shell cuts through a wall instead of lying behind it, and nothing can come round. Shells by true distance would cure it (REASONED, not built).

**Chemical and nuclear** (PROVEN, against `HobBlast`, a burst on the ground, 100 to 0.34 psi): the nuclear pressure is that of 0.41 to 0.70 of its yield in TNT, and the push is 1.2 to 2.6 times longer. One curve for both would be wrong in the push, so the cause brings its own. That is no switch: it is what "a mod invents the cause" means.

## Cost
Town of houses on a grid of 24, flat (`TrialBench scale`), "chunk" on one thread.

| On the ground | walls give way to | panes to | field, to the last wall (pane) | kept | a chunk | chunks to the last wall |
|---|---|---|---|---|---|---|
| 1 kg | 3 m | 13 m | 0.1 ms (2) | 0.1 MB | - | 0 |
| 0.02 t | 17 m | 66 m | 8 ms (440) | 4 MB | 12 ms | 0 |
| 1 t | 105 m | 366 m | 0.5 s (1.4) | 12 MB | 12 ms | 100 |
| 100 t | 624 m | 2.0 km | 2.2 s (2.5) | 14 MB | 12 ms | 4,900 |
| 10,000 t | 3.1 km | 10 km | 2.8 s (3.4) | 14 MB | 12 ms | 119,000 |
| 1,000,000 t | 14.5 km | 48 km | 3.4 to 4.2 s, in the loaded city | 14 MB | 22 to 24 ms there | 2.6 million |

- **The field grows with the logarithm:** from 100 t to 10,000 t a quarter more for five times the reach. That is what makes one way possible (PROVEN).
- The field is dear because it carries the open sky to the top of the world, where nothing stands. Cutting the box at the highest roof was five to ten times cheaper and wrong: the forced sky lit far houses, and one mast far away changed them.
- While it is worked, a field takes some 17 bytes a cell, up to 70 MB for a level.
- Nobody can work 2.6 million chunks (nine hours of a thread). The far ones must wait until they are in memory; that works, see below.

In a loaded world, a dense glass city of 25 × 25 chunks (`trial_blast_ticks`; three background threads; written by the ruins' own writer, at most 10 ms of a tick; the burst is sudden, nothing is prepared):

| | server's thread: snapshot, once | writing in all | most in a tick | whole tick, 95 % | other threads | blocks changed, most in a tick | behind the front, middle / most |
|---|---|---|---|---|---|---|---|
| 0.02 t | 2 ms | 0.09 s | 53 ms | 51 ms (few ticks) | 0.9 s | 720, 623 | 1.4 / 1.5 s |
| 1 t | 7 ms | 0.1 s | 28 ms | 27 ms | 10.8 s | 5,843, 1,534 | 3.5 / 4.9 s |
| 100 t | 7 ms | 1.5 s | 28 ms | 37 ms | 15.0 s | 76,547, 3,115 | 7.7 / 9.1 s |
| 10,000 t at 700 m | 27 ms | 3.1 s | 54 ms | 46 ms | 21.9 s | 385,403, 5,584 | 11 / 15 s |
| the same, half of the chunks unknown | 9 ms | 1.3 s | 22 ms | 37 ms | 9.6 s | 178,419, 4,001 | 5.8 / 7.5 s |
| 1,000,000 t at 3 km | 16 ms | 2.2 s | 36 ms | 37 ms | 19.5 s | 395,000, 7,166 | 6.3 / 9.5 s |
| 100 × 0.02 t | 6 ms | 1.2 s | 30 ms | 25 ms | 66.6 s | 56,480, 1,431 | 21 / 23 s |
| 20 × 1 t | 8 ms | 0.9 s | 27 ms | 16 ms | 214 s | 46,664, 1,380 | 38 / 72 s |

- **The server's thread is held by writing, not by the law:** 2 to 5 ms a chunk where a city breaks. The writer is today's, so the price is the same whoever plans.
- **The background is too slow for a sudden burst.** The front crosses this city in one to two seconds; the blocks come 5 to 15 s after it. A missile leaves time to prepare, a heap of TNT does not.

## Beside today's two ways
| | today | one front | Mark |
|---|---|---|---|
| Ordinary, 19 kg | 2 ms | 6.5 ms to the last wall | PROVEN |
| Ordinary, 500 kg | 65 ms | 390 ms | PROVEN |
| Ordinary, 100 t | 67 ms, to 64 m | 1.7 s, to 624 m | PROVEN |
| Nuke, a dense city's chunk, the wave alone | 3.5 ms (10 to 11 with the fall) | 22 to 24 ms | PROVEN |
| 5000 TNT lit at once beside houses, today with falls (`LAB_CITY=5000 LAB_PILE=houses LAB_LIT=true`) | worst tick 455 ms, the first ones 110 ms each, 75,197 blocks | not comparable: no falls in the trial | PROVEN |

What would change in play (PROVEN for these scenes):
- **Ordinary blast, houses apart (town):** as many blocks within 64 m or up to a fifth fewer, three quarters of them the same. Spared are panes and inner walls behind a first wall, which today get a beam that does not spread.
- **Ordinary blast, dense city:** 56 % fewer at 1 t (5,844 for 13,389, nearly all panes), a third fewer at 100 t. House behind house takes the wave away. Nothing was checked against a reference there, so this may be the law's error as well as today's.
- **Beyond 64 m** it goes on as far as it reaches: walls to 105 m at 1 t, to 624 m at 100 t.
- **Nuke:** the same panes down to 5 psi, a fifth fewer at 2 psi. **Of everything else it breaks 42 to 46 % of today's at 15 and 8 psi, 34 to 42 % at 5, a tenth at 2.** Nearly all it breaks goes today too. Both had the same nuclear wave. The planner also topples tall thin things, opens rooms in further rounds, takes plates through their whole thickness and knows no shade; how much each of these makes was not separated.
- **The same house at the same pressure** (`house`, brick, 70 kPa; gone of panes 24 / front 60 / other walls 204 / floors 242):

| 0.02 t, 11 m | 1 t, 39 m | 100 t, 182 m | 10 kt, 847 m | 1 Mt, 3.9 km |
|---|---|---|---|---|
| 14 / 0 / 0 / 0 | 23 / 0 / 0 / 0 | 24 / 39 / 15 / 0 | 24 / 48 / 124 / 10 | 24 / 48 / 131 / 36 |

  The pressure is one, the push lasts from milliseconds to over a second. That is the difference that should be: small charges break windows, long pushes take the house. With the charge raised by a third at a time from 100 kg to 3 Mt (`steady`) the count grows with no jump where cells double; the greatest step, 139 boards of 530, is where a boarded front gives way as a whole.
- **Through a gap** (`gap`, a rigid wall 12 m high, boards 5 m behind it, 35 kPa): up to 0.02 t nothing breaks. 1 t breaks 7 boards behind a gap of 9 m and none behind less; 100 t 55 with no gap, over the wall, and 69, 105, 124 for gaps of 1, 3, 9 m; from 10 kt on 124 to 131 whatever the gap.
- **Round a corner,** 6 m behind that wall and 6 m into the shade: 0.26 of the peak from 1 kg, 0.60 from 1 t, 0.78 from 100 t, 0.99 from 10 kt.
- **In the air** (`up`): over the town 1 t breaks 1,210 blocks at 1 m, 575 at 90 m, none from 120 m; 10,000 t as many from 400 m as from the ground.

## Half the area not in memory
`TrialBench half`, every other four chunks missing (PROVEN):
- What is not there shades nothing: 94 % or more of the right blocks go; at 100 t a quarter more go than should.
- Missing chunks that come later, over the field of the burst: 98 % or more of the right blocks, up to 4 % too many.
- **But only over the land as it was.** If the neighbours are already ruins when the late chunk is worked, only 78 to 98 % agree. So the blocks a blast has taken must be kept beside the chunk until its neighbours are done, as the nuke's `RuinWindow` does today.
- Nothing is loaded for the blast. To keep: the charge, those blocks, and the field (4 to 14 MB) or the means to make it again over the old land. **Open:** what a save should hold.

## A hundred charges at once
It works and does not pay (PROVEN): 100 × 0.02 t took 67 s of threads and 404 MB, 20 × 1 t 214 s. Beyond the fields every chunk asks every charge. In an earlier, cheaper form of the trial 100 × 1 t was not over in two minutes.
REASONED, not built: charges nearer to each other than a coarse cell at that range, and in time than their push, are one charge there, as distant masses are in Barnes and Hut's tree. It is the cells' own rule and has the same logarithm.

## Where a switch cannot be avoided
1. **From field to chunk, where a cell grows past a block.** Two resolutions meet, one law on both sides. On chunks worked both ways 95 to 99.6 % of the blocks are the same (`seam`). Detail is not converged at far range: in the reviewer's runs of the form before the last repairs, a wider margin than 16 blocks took up to 16 % of the blocks away.
2. **Shown fall or settled ruin.** REASONED: rigid bodies are paid by the piece, and a tick has room for some thousands of blocks of any kind (above). What is far or not in memory must settle without motion. One law of support could serve both; that was not tried. Today there are two (`Frame`, the nuke's `Collapse`).
3. **In memory or not.** The world's own; the design turns it into "now or later".

Not switches: chemical or nuclear (the cause's curve), short or long push (one formula; the second look is left out only where it cannot change the answer, checked in 15 scenes).

## What the trial does not show
- Holes and craters by touch, gases in a room, toppling, trees, water, craft, falls. "The same kind of ruins" is shown for what the wave breaks, not for the heap that is left.
- The push on players and things and the sound: the field holds peak and impulse at every place, so both could read them (REASONED).
- Reflections between houses. A real map with forests and caves. Other machines.

## What would overturn it
1. **Price.** If a chunk cannot come from 22 ms to about 5, and a field to some 100 ms, a sudden burst needs a cheaper rule near players, and there are two ways again. GUESS: possible, nothing is tuned and most of the field is empty sky; not shown.
2. **Shells by true distance** that do not cure the diagonals.
3. **A reference for a dense street** (Euler in three dimensions, or published tests of blast in streets) that is off by more than two.
4. **Salvos:** if merging charges by range changes the ruins visibly.
5. If the fall cannot be one law, one wave changes little for the player: at 8 psi he sees the heap, not the front.

## What an independent reader broke
A fresh agent was asked to refute the first version. Mended in the code: a charge in the air broke nothing below and crashed; coarse cells missed walls one block thick; the shade on the slant (mended to 30°, open at 45°); the height of the highest roof anywhere lit far houses; the nuclear load was TNT's. Mended in the text: comparisons that counted beyond 64 m or hid behind panes, Jarrett's inner walls, the late chunks. The numbers above are from after the repairs, except where said.

## How to repeat
```sh
docs/design/laws/trial-blast/reference.sh                          # the Euler cases, 3 min
cd mod && ./gradlew devtestClasses
# class path: classes of mod main and devtest, of effects base, blast and destruction, and fastutil
java -cp … ua.zentix.incoming.trial.TrialBench small house steady gap bearing up jarrett seam half     # scale and many take minutes
java -Dreference=../docs/design/laws/trial-blast/out -cp … ua.zentix.incoming.trial.TrialFit 0.7:2 2:2
./gradlew runGameTestServer -PgametestOnly=trial_blast_same        # then trial_blast_ticks; lines TRIAL
```
