# Trial: the mod's own engine, its great motion from an air table worked out beforehand
**Changed** (trial.patch, worktree ../trial2, branch trial2-local, not committed). `force.csh burst()` takes the place of Hill's vortex, DRAWS and the lobes, when `-Dmatter.burst=<file>`. Table 48 r x 64 z x 48 times (log, 1.5 to 150 s), two floats.
Lengths by the cloud's own radius and top, speeds as the remainder in the frame that grows with it; the engine puts it into the radius and top of the mod's law. **So top, and roughly the cap's width, are given, not found.**
`-Dincoming.trialDust`: stem strands and their heat replaced by the slice's dust lying at 2 s (shares by radius), 29 t/kt (LaCrosse), no lift.
**Kept as in main:** heat of the cap (lift, thin), buoyancy, baked eddies (on top of the table), how firmly the air is held (ROLLS 20), bank, foot, drops, picture.
**Source of the air:** solve.py --round --mix .05 --till 150 --cell 18 --device cpu --volumes .5 (146 s on one core).

**Commands:** `uv run table.py flow18v burst.bin`; `mush.sh base 0,1,2 hold=.1 fires=0`; `show.sh <out> <log> 3 wind=-2`; `uv run marks.py <folder>`.
**Both runs are not quite the game:** steps of .1 s (hold=.1), the ground wave and fires left out, MEDIUM bricks, CPU.

| s | main stem/cap | table stem/cap | main stem m | table stem m | main top/cap | table top/cap | depth on stem axis, main / table |
|---|---|---|---|---|---|---|---|
| 10 | .40 | .21 | 400 | 168 | 1.33 | 1.61 | 36 / 142 |
| 14 | .32 | .15 | 400 | 176 | 1.30 | 1.40 | 37 / 110 |
| 22 | .17 | .13 | 288 | 180 | 1.32 | 1.60 | 30 / 91 |
| 25 | .17 | .14 | 288 | 192 | 1.37 | 1.70 | 28 / 79 |
| 30 | .15 | .14 | 256 | 208 | 1.53 | 1.76 | 24 / 73 |
| 40 | .12 | .13 | 256 | 240 | 1.59 | 1.76 | 16 / 70 |
| 60 | .07 | .11 | 192 | 288 | 1.43 | 1.65 | 10 / 60 |

Main is calm, the table column is the show run (wind 2 m/s); the calm table run to 40 s gives the same within .02. Stem: median width between 15 and 30 % of the height (ways/measure.py).
**Not run:** 60 to 150 s of either, seeds 2 and 3, strong wind, a card.

**Numbers chosen by me:** table edges fade r 2.2 to 3 radii, height 1.15 to 1.35 tops; outline of the slice's cloud at .05 of its most gas; quartic fits of its size; dust released .5 to 2 s, layer .35 radii high, uneven .6; dust amount by LaCrosse, a ground burst, while this one is at 160 m.

**Show** (../show/air): a-0000..0347 and b-0000..0060 (30 to 60 s only). Differs from SHOW.md: perspective from 6 km (b: 10.3 km), the mod's renderer, sky and colours, sun at SHOW's angle;
the engine's wind is even over 100 m, so 2 m/s at 10 m is 2.8 m/s at every height above, not 5 at 5 km. The flash ball is not the engine's and is missing: seconds 1 to 6 show its hot gas alone.
State at 60 s to go on from: ../trial2-work/show-states/mushroom-60.state.
