# Trial: one blast for every size

Question: can one law and one way of working carry 1 TNT, 5000 TNT and a nuclear charge, with the same kind of ruins, without switching between modes?

**Verdict: yes for the wave and for what it breaks, in one form: coarse fields once, blocks by chunk on demand.** The same code with the same constants went from 1 kg to 1 Mt with no question about the size anywhere. It is not yet affordable for salvos and for a sudden great burst over a dense city, and it says nothing yet about holes, gases and falls (below). Two ways of today do not merely work differently: for one and the same charge they give ruins that differ five to six times.

Each statement is marked: **PROVEN** (measured here, or published), **REASONED**, **GUESS**. Machine for all numbers: a cloud virtual machine, 4 threads of an Intel Xeon at 2.1 GHz, 15 GB, no graphics card, Java 21. Three threads work, one is the server's.

## The claims about today, checked
All PROVEN, by reading the code and `TrialBench small`.
- `Wave.FURTHEST` = 64 blocks, `Charge.MOST` = 100 t. The limit bites long before 100 t: boards still give way at 78 m from 500 kg, 105 m from 1 t (on the ground), 624 m from 100 t. From about 300 kg on, today's wave is cut off, not weak.
- Glass beyond 64 m goes by a third way (`Far`, `Panes`), to 240 m, with one mean strength for all sides.
- Cells grow by the cube: 1.6 ms for one TNT (19 kg), 63 ms from 500 kg on, where the limit holds it.
- The nuke has a planner of its own by chunks. It has no shade: pressure is the open field's wherever the sky is within four blocks. It shares `Break` with the ordinary blast.
- **The two ways contradict each other.** The same charge in the middle of the same city, blocks broken by the wave alone (`trial_blast_same`):

| | ordinary | nuke's planner | one front |
|---|---|---|---|
| 1 t | 13,389 (311 not panes) | 67,934 (14,049) | 17,725 (83) |
| 100 t | 30,493 (8,871) | 187,283 (133,398) | 55,203 (6,827) |

  Wherever a switch between them were put, it would show.

## The trial
`mod/src/devtest/java/ua/zentix/incoming/trial/OneFront.java`, some 700 lines, not in the jar.

1. **Pressure and impulse** in the open: `Shock` (Kinney and Graham 1985) for every charge, times 1.8 on the ground.
2. **The front** is worked shell by shell from the charge. A cell takes from the shell before it along the ray: short characteristics ([Kunasz and Auer 1988](https://doi.org/10.1016/0022-4073(88)90021-0)).
3. **Round corners and through gaps:** the energy of the wave (the square of its share) spreads across the way by diffusion; the width of a shade's edge is the root of (0.7 · wave length · way) for the peak, 2 for the impulse. This is the form of the paraxial equation; the wave length is the push's duration times the speed of sound. A house shades 1 t and does not shade 1 Mt, by the same line of code.
4. **Load on a block:** the reflected blow until it clears (3·S/U), then what is before the wall less what is behind it, and drag (UFC 3-340-02, 2-15.3, as `WaveLoad` has it). What is behind is read from the front's own first pass, not from a rule "room or free". For a short push only the blow is left.
5. **What gives way:** `Break`, unchanged.
6. **Detail:** cell = max(1, way / 64) blocks, to a power of two. Each doubling of the way costs the same, so cells grow with the logarithm of the reach. Where cells are larger than a block, a chunk is looked at again in blocks, with 16 blocks of land on the side the wave comes from, and takes its rim from the coarse cells.
7. **By chunks:** a chunk's answer depends on the fields and the land only, so chunks go in any order, on any thread, now or when they come into memory.

## Is the law right?
| Check | Result | Mark |
|---|---|---|
| Shade behind a rigid wall, 0.2 to 4 wave lengths high, 66 places, against the Euler equations (`trial-blast/shade.cpp`) | peak within a factor 1.33 (rms), 20 % too high on the mean; impulse within 1.11 | PROVEN |
| Behind a slit of 2 and 8 m for pushes 5 and 20 m long, 64 places (`slit.cpp`) | peak within 1.4, impulse within 1.2 | PROVEN |
| Two numbers fitted to all 130 places, for all charges | see `TrialFit` | PROVEN |
| Today's wave behind the same walls | nothing at all for the first height of the wall behind it, where the equations give 0.3 to 0.7 of the peak and 0.5 to 1 of the impulse | PROVEN |
| Brick houses of Jarrett 1968 (constants as `FacadeTest` has them; the paper itself was not at hand), 50 kg to 1 Mt | at 9.6 (walls stand) no block goes at any size; at 3.8 (demolished) 11 to 42 of 54 blocks of the front, from 1 kt on 114 to 121 of the other 138 too; at 5.6 (half the walls gone or unsafe) 6 to 35, but **none for 2 and 10 t**: too little there | PROVEN |
| A wall across from a hole in 3-D, rooms one behind another | not checked against anything | open |

The first form of the law spread the pressure itself. It fitted the walls better (1.2) and let three to ten times too little through a gap; only the two checks together showed it.

**One curve for chemical and nuclear charges** (PROVEN, against `HobBlast`, a burst on the ground, 100 to 0.34 psi): the nuclear pressure is that of 0.41 to 0.70 of its yield in TNT, so with one share, 0.55, ranges agree within 10 %. The nuclear push lasts 1.2 to 2.6 times longer (0.34 to 100 psi). So the cause must bring its own open-air curve (pressure, impulse against range), and the way of working stays one. That is no switch: it is what "a mod invents the cause" means.

## Cost
Town of houses on a grid of 24, flat (`TrialBench scale`). "Fields" is once a charge; "a chunk" is one thread's.

| On the ground | walls give way to | panes to | fields | kept | a chunk | chunks to the last wall | blocks broken to there |
|---|---|---|---|---|---|---|---|
| 1 kg | 3 m | 13 m | 0.1 ms (2 with panes) | 0.1 MB | - | 0 | 0 |
| 0.02 t | 17 m | 66 m | 6 (107) | 2 MB | 7 ms | 0 | 55 |
| 1 t | 105 m | 366 m | 136 (224) | 4 MB | 7 ms | 100 | 2,700 |
| 100 t | 624 m | 2.0 km | 263 (308) | 4 MB | 8.5 ms | 4,900 | 180,000 |
| 10,000 t | 3.1 km | 10 km | 320 (356) | 4 MB | 8.4 ms | 119,000 | 5 million |
| 1,000,000 t | 14.5 km | 48 km | 369 (410) | 5 MB | 8.5 ms | 2.6 million | 140 million |

From 100 t to 1 Mt the fields cost 1.4 times as much for 23 times the reach (PROVEN). On hills of 40 m they cost five times more (2.2 s at 1 Mt) and a chunk 11 to 14 ms. While they are worked, a field takes about 17 bytes a cell, some 20 to 60 MB. Counts beyond 100 t are from a sample of about 600 chunks. Nobody can work 2.6 million chunks (6 hours of this machine's thread): the far ones must wait until they are in memory. That works, see below.

In a loaded world, a dense glass city (`trial_blast_ticks`, 25 × 25 chunks; writing by the ruins' own writer, 10 ms of a tick at most; the burst is sudden, nothing is prepared):

| | server's thread: snapshot, once | writing in all | most in a tick | whole tick, 95 % | other threads | blocks changed, most in a tick | blocks behind the front, middle / most |
|---|---|---|---|---|---|---|---|
| 0.02 t | 1.2 ms | 48 ms | 18 ms | 79 ms (few ticks) | 0.7 s | 730, 251 | 1.0 / 1.1 s |
| 1 t | 6 ms | 1.1 s | 30 ms | 45 ms | 7.9 s | 35,938, 2,510 | 4.3 / 5.3 s |
| 100 t | 6 ms | 1.7 s | 23 ms | 37 ms | 10.9 s | 251,685, 4,604 | 5.0 / 8.1 s |
| 10,000 t at 700 m | 40 ms | 2.5 s | 80 ms | 47 ms | 16.5 s | 383,326, 7,659 | 8.2 / 10.2 s |
| 1,000,000 t at 3 km | 7 ms | 1.7 s | 32 ms | 43 ms | 11.1 s | 382,996, 8,809 | 3.3 / 5.8 s |
| 100 × 0.02 t | 5 ms | 0.9 s | 21 ms | 33 ms | 35.7 s | 55,458, 1,702 | 11 / 13 s |
| 20 × 1 t | 7 ms | 3.1 s | 36 ms | 26 ms | 161 s | 120,692, 1,566 | 27 / 54 s |

- **The server's thread is held by writing, not by the law:** 2 to 5 ms a chunk of this city. It is the same writer and the same price whoever plans.
- **The background is too slow for a sudden burst:** the front crosses this city in about a second, three threads need four to six. In flight there is time to prepare; for a TNT heap there is not.

## Beside today's two ways
| | today | one front | Mark |
|---|---|---|---|
| Ordinary, 19 kg | 1.6 ms | 5 ms to the last wall, 107 to the last pane | PROVEN |
| Ordinary, 500 kg | 63 ms | 121 ms | PROVEN |
| Ordinary, 100 t to 64 m | 64 ms | 262 ms, and that is the whole field to 624 m | PROVEN |
| Nuke, a dense city's chunk, the wave alone | 3.1 ms (9 to 10 with the fall) | 15 to 16 ms | PROVEN |
| 5000 TNT lit at once beside houses, today's whole way with falls (`LAB_CITY=5000 LAB_PILE=houses LAB_LIT=true`) | worst tick 455 ms, first second at 110 ms a tick, 75,197 blocks | not comparable: no falls in the trial | PROVEN |

What would change in play (PROVEN for these scenes, town and city):
- **An ordinary blast near by** breaks about as much, a sixth less, and three quarters of the blocks are the same. It spares panes and inner walls behind a first wall, which today get a beam that does not spread.
- **It goes on beyond 64 m** as far as it really reaches: at 1 t boards to 105 m, at 100 t three times as many blocks as today within 160 m.
- **A nuke** breaks the same panes and two thirds to nine tenths of the blocks at 5 to 15 psi; at 2 psi a fifth of the panes stay, those the wave does not press. 95 to 100 % of what the front breaks the nuke breaks today too. Tall narrow things that topple and trees are not in the trial, a part of the difference.
- **The same house at the same pressure** (`TrialBench house`, brick, 70 kPa; blocks gone of panes 24 / front 60 / other walls 204 / floors 242):

| 0.02 t, 11 m | 1 t, 39 m | 100 t, 182 m | 10 kt, 847 m | 1 Mt, 3.9 km |
|---|---|---|---|---|
| 14 / 0 / 0 / 0 | 23 / 0 / 0 / 0 | 24 / 39 / 16 / 0 | 24 / 48 / 124 / 10 | 24 / 48 / 131 / 36 |

  The pressure is one, the push lasts from 5 ms to 1 s. That is the difference that should be: small charges break windows, long pushes take the house. With the charge raised by a third 57 times from 100 kg to 3 Mt (`TrialBench steady`) the count grows without a jump at 64, 128, 256 m …; the greatest step, 139 boards of 530, is where a boarded front gives way as a whole.
- **Through a gap and round a corner** (`TrialBench gap`, a rigid wall 12 m high, boards 5 m behind it, 35 kPa): 1 t breaks 3 boards behind a gap of 9 m and none behind narrower ones; 100 t 44, 50 and 117 for gaps of 1, 3 and 9 m; from 10 kt on 124 with or without a gap. Six metres behind the wall and 6 m into the shade 0.26 of the peak comes from 1 kg, 0.60 from 1 t, 0.75 from 100 t, all of it from 10 kt.

## Half the area not in memory
`TrialBench half`, every other four chunks missing (PROVEN):
- What is not there shades nothing, so 94 to 98 % of the blocks are the same and a few more go than should (4 % at 100 t, 12 % at 10 kt).
- When the missing chunks come later, the chunk is worked over them with the fields of the burst: 99.8 % or more the same as if all had been there. A second answer to the same question never differed.
- Nothing is loaded for the blast. What must be kept for later: the charge and 4 to 12 MB of fields, or the charge alone and the fields made anew, which then see the ruined land. **Open:** which of the two a save should hold.

## A hundred charges at once
It works and does not pay (PROVEN). Fields are 100 times one field: 5.5 s of the clock and 210 MB for 100 × 0.02 t. Beyond the fields every chunk asks every charge: 20 × 1 t took 161 s of threads, 100 × 1 t was not over in two minutes, 100 × 100 t would take some 5,000 s. The answer does not depend on the order, since all look at one snapshot.
REASONED, not built: charges nearer to each other than a coarse cell at that range, and in time than their push, are one charge there, as distant masses are in Barnes and Hut's tree. It is the same rule as the cells', and has the same logarithm. Until it is built and measured, a salvo is the weakest place of this design.

## Where a switch cannot be avoided
1. **From field to chunk, where a cell grows past a block.** Two resolutions meet. It is one law on both sides; the seam was measured on chunks worked both ways: 94 % of the blocks the same at 2 t, 90 % at 100 t, 99.5 % at 10 kt. A house on the seam may lose a block more or less. It is a seam of numbers, not of behaviour.
2. **Shown fall or settled ruin.** REASONED: rigid bodies are paid by the piece, and a tick has room for some thousands of blocks of any kind (above). What is far or not in memory must settle without motion. One law of support can serve both; whether it does was not tried. Today there are two (`Frame`, and the nuke's `Collapse`), and they are a second contradiction like the one of the wave.
3. **In memory or not.** The world's own switch; the design above turns it into "now or later".

Not switches: chemical or nuclear (the cause's curve), short or long push (the load's formula; the second look is left out only where it cannot change the answer).

## What the trial does not show
- Holes and craters by touch, gases in a room, toppling, trees, water, craft, falls. "The same kind of ruins" is proven for what the wave breaks, not for the heap that is left.
- The push on players and things and the sound: the fields hold peak and impulse at every place, so both can read them (REASONED).
- Reflections between houses: a street gets no more than the open field, as today.
- A real map with hills, forests and caves; other machines.

## What would overturn it
- A chunk's look that cannot be brought from 15 ms to about 5. The profile is flat (a third the ray, a quarter the spreading, the rest reading blocks), nothing in it is tuned. GUESS: two to three times is there. If not, a sudden great burst needs the nuke's cheaper rule near players, and then there are two ways again.
- Salvos: if merging charges by range changes the ruins visibly.
- A check in three dimensions of a hole in a wall that is off by more than a factor of two.
- If the fall cannot be one law, one wave changes little for the player: at 8 psi he sees the heap, not the front.

## How to repeat
```sh
docs/design/laws/trial-blast/reference.sh                          # the Euler cases, 3 min
cd mod && ./gradlew devtestClasses
java -cp <classes of mod main, devtest, effects base, blast, destruction, and fastutil> ua.zentix.incoming.trial.TrialBench scale small house steady gap jarrett seam half many
java -Dreference=../docs/design/laws/trial-blast/out -cp … ua.zentix.incoming.trial.TrialFit 0.7:2 2:2
./gradlew runGameTestServer -PgametestOnly=trial_blast_same        # then trial_blast_ticks; lines TRIAL
```
