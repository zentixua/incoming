# A burst's air worked out ahead: a study

Status: a study for the update after 4.0.0, nothing of it is built. Question: could the client work out the coarse air of a nuclear burst while the
missile flies, keep it as a record and play it back after the flash, so that the first ten seconds have steady frames?

**Answer: most likely not, and not as a record of the air.** By an estimate from benches of the card the air's motion takes 4 to 16 % of the card's time in the first twenty seconds (medium setting), up to 18 % where the smoke makes up what it is behind:
under the fifth that was asked for, before the price of playing it back. One old measurement over a town allows up to about 26 % in seconds 2 to 4 (section 2), so half an hour on the laptop has to confirm it (section 7). The record itself would work: it is small and close to the live burst.
Advised first: that measurement, and long steps while the front is still far from the eye (section 6, way C), which gives a distant player more, with no record.

## 1. What the brief assumed, against the code
- **The client does not know the burst for 90 s.** Place, yield and wind come with `S2C.NukeApproach`, sent only during the fall: the last 30 s at most (`IcbmArrival.WINDOW`), 29.7 of a flight of 90 s, and once the
  target's ground is loaded. Before that `S2C.NukeWarning` tells the owner, and everybody where the early warning is on, the target and the time, not the exact burst.
- **Much is prepared in flight already** (`Matter.expect`, `MatterEngine.look`, `GameBlocks.await`, `MatterWarm`): the engine's memory, every program run once, the ground under the widest cells, the bricks and the wave's ground of the
  first half second. `run.sh foretold` checks it. `/incoming nuke now` has none of that: measure with `nuke at`.
- **An engine state of its own was given up on purpose** (`.claude/rules/matter.md`, Time): what is known to come is prepared by the works of ordinary steps, whatever smoke is in the air, so nothing has to be cancelled or taken over. A record brings that back.
- The world's wind is a function of time alone (`Wind.at`), so it is known ahead.

## 2. The work, second by second
Lab, the game's own burst on flat turf, 448 bricks (medium), eye 30 m up; near: 900 m from 15 kt, 1700 m from 100 kt; far: 6000 m. A cell reads: **steps a second x bricks: motion / rest of the solver and light, % of the card's time;
reads of one picture at 2560 x 1600, millions** (counted at 640 x 400, times 16).

| Second | 15 kt near | 15 kt far | 100 kt near | 100 kt far |
|---|---|---|---|---|
| 1 | 20 x 416: 10-15 / 14-24; 34 | 20 x 258: 6-10 / 8-15; 15 | 20 x 312: 7-12 / 10-18; 28 | 20 x 312: 7-12 / 10-18; 24 |
| 2 | 20 x 422: 10-16 / 14-24; 48 | 20 x 263: 6-10 / 9-15; 17 | 20 x 402: 9-15 / 13-23; 36 | 20 x 288: 7-11 / 9-16; 25 |
| 3 | 21 x 395: 10-15 / 14-24; 81 | 20 x 305: 7-11 / 10-18; 19 | 20 x 398: 9-15 / 13-23; 44 | 20 x 321: 7-12 / 10-18; 27 |
| 4 | 13 x 395: 6-10 / 8-15; 89 | 20 x 336: 8-12 / 11-19; 22 | 20 x 385: 9-14 / 12-22; 55 | 20 x 365: 8-14 / 12-21; 28 |
| 5 | 10 x 371: 4-7 / 6-11; 97 | 20 x 352: 8-13 / 12-20; 24 | 20 x 391: 9-14 / 13-22; 62 | 20 x 394: 9-15 / 13-23; 29 |
| 6 | 10 x 378: 4-7 / 6-11; 109 | 20 x 396: 9-15 / 13-23; 25 | 20 x 406: 9-15 / 13-23; 89 | 20 x 411: 9-15 / 14-24; 31 |
| 7 | 10 x 377: 4-7 / 6-11; 115 | 20 x 413: 10-15 / 14-24; 28 | 20 x 379: 9-14 / 12-22; 180 | 20 x 380: 9-14 / 12-22; 33 |
| 8 | 10 x 376: 4-7 / 6-11; 124 | 20 x 438: 10-16 / 14-25; 32 | 13 x 362: 5-9 / 8-14; 218 | 20 x 374: 9-14 / 12-21; 35 |
| 9 | 10 x 370: 4-7 / 6-11; 135 | 20 x 328: 8-12 / 11-19; 32 | 10 x 367: 4-7 / 6-10; 219 | 20 x 372: 8-14 / 12-21; 36 |
| 10 | 10 x 370: 4-7 / 6-11; 154 | 20 x 356: 8-13 / 12-20; 36 | 10 x 363: 4-7 / 6-10; 202 | 20 x 365: 8-14 / 12-21; 39 |
| 11 | 10 x 368: 4-7 / 6-10; 187 | 20 x 362: 8-13 / 12-21; 39 | 10 x 374: 4-7 / 6-11; 227 | 20 x 351: 8-13 / 11-20; 40 |
| 12 | 10 x 359: 4-7 / 6-10; 195 | 20 x 360: 8-13 / 12-21; 41 | 10 x 374: 4-7 / 6-11; 193 | 20 x 365: 8-14 / 12-21; 44 |
| 13 | 10 x 367: 4-7 / 6-10; 201 | 20 x 375: 9-14 / 12-21; 49 | 10 x 364: 4-7 / 6-10; 164 | 20 x 361: 8-13 / 12-21; 45 |
| 14 | 10 x 366: 4-7 / 6-10; 185 | 20 x 377: 9-14 / 12-22; 50 | 10 x 357: 4-7 / 6-10; 177 | 20 x 375: 9-14 / 12-21; 48 |
| 15 | 10 x 361: 4-7 / 6-10; 197 | 20 x 357: 8-13 / 12-20; 53 | 10 x 355: 4-7 / 6-10; 205 | 20 x 381: 9-14 / 12-22; 51 |
| 16 | 10 x 357: 4-7 / 6-10; 214 | 20 x 347: 8-13 / 11-20; 55 | 10 x 355: 4-7 / 6-10; 208 | 20 x 360: 8-13 / 12-21; 54 |
| 17 | 10 x 355: 4-7 / 6-10; 199 | 20 x 383: 9-14 / 12-22; 58 | 10 x 360: 4-7 / 6-10; 215 | 20 x 365: 8-14 / 12-21; 58 |
| 18 | 10 x 352: 4-6 / 6-10; 204 | 20 x 381: 9-14 / 12-22; 58 | 10 x 358: 4-7 / 6-10; 215 | 20 x 361: 8-13 / 12-21; 59 |
| 19 | 10 x 356: 4-7 / 6-10; 182 | 20 x 374: 9-14 / 12-21; 59 | 10 x 358: 4-7 / 6-10; 212 | 20 x 371: 8-14 / 12-21; 60 |
| 20 | 10 x 360: 4-7 / 6-10; 181 | 20 x 398: 9-15 / 13-23; 62 | 10 x 355: 4-7 / 6-10; 218 | 20 x 370: 8-14 / 12-21; 64 |

- **Counted:** steps, bricks, reads (`tools/matter_lab/reads.py`). A step reads 160 to 300 million texels for motion, 65 to 125 for matter, 30 to 80 for the picture's coordinates and light. By reads motion is some three fifths of a step; by time only 40 %, for its reads are plain
  fetches side by side.
- **Estimated:** the percentages. Thirteen benches of an RTX 4060 laptop (#989, #994, ordinary strikes) give each pass's time by the brick, much the same in all: motion 11.5 to 18.5 µs (of it 9.3 to 15.0 for its own passes, the rest its part of averages and aprons), matter 10 to 19, coordinates and light 6 to 9.5.
  The range is their median and their dearest, at the clock's own steps. What nuclear bursts have added since (`ROLL` in `force.csh`, `hurl.csh`, `wave.csh`) is not in those benches.
- **Against the two nuclear numbers there are, both of the laptop and neither by pass:**
  - 9 to 11 ms of solver a frame at 945 m from 15 kt (#1151), its frame rate not told. The dear end above gives 9.8 ms at 40 frames a second; were it 60, the solver would be 1.5 times dearer than here, and motion 22 to 27 %.
  - Over a town 25 to 28 frames a second in seconds 1 to 4, the engine 22 to 31 ms of each, 31 steps a second in place of 20 to make up what it was behind (#1208, before its cure; now about 23 in such frames). If that holds the picture too, motion is 12 to 18 % at 23 steps; if it is the solver alone, 16 to 26 %.
  - So in the near seconds up to the fourth the fifth may be passed. The lab takes exact steps and cannot show this.
- Motion: `adv_u`, `force`, `push`, `hurl`, `p_init`, `parted`, `smooth`, `project`, `p_apron`, and two thirds of `average` and `apron` (by their calls in a step).
- On the high setting (640 bricks) the same goes up to 1.4 times: 14 to 23 % in the dearest seconds. There the dear end passes a fifth.
- **Near, the load ends by itself:** once the front has passed the eye the steps are twice as long: second 4 for 15 kt at 900 m, 8 for 100 kt at 1700 m. After that the picture is the larger part, and no record touches it.
- **Far, it does not:** at 6 km the front arrives after 27 s, and all that time the solver takes twice the steps. A distant player pays more for the air than one beside the burst.
- Ground preparation is the thread's work, not the card's, and no cloud machine tells how long it takes there: `CALLS` on the laptop (section 7).

## 3. The record
The air alone: three speeds on the cells' faces and the gas made in them; matter, light, the lumps' coordinates and the picture stay live.

| 15 kt near | cells | half floats | bytes | bytes, packed (zlib) |
|---|---|---|---|---|
| all levels, one solution | 1.3 M | 8-10 MB | 3.9 MB | 1.3-1.6 MB |
| cells of 16 m and more, first second | 1.05 M | 7.0 MB | 3.2 MB | 0.9 MB |
| all levels, 20 s, all 234 solutions | | 2.0 GB | 0.9 GB | 0.34 GB |
| all levels, 20 s, one in .2 s | | 0.85 GB | 0.4 GB | 0.15 GB |
| all levels, 20 s, one in .4 s | | 0.43 GB | 0.2 GB | 75 MB |

100 kt is alike (1.1 to 1.4 M cells). Most cells are in the wide levels, so leaving out the finest saves little.

**Making it** costs the solver's work without light: 89 000 brick-steps near and 143 000 far for 20 s, 2 to 6 s of the card. Within 29 s of approach that is 7 to 20 % of it, while the player looks at the falling warhead. It needs a second engine beside the first if any smoke is in the
air (358 MB of the card at medium).

**How close it is.** The same 15 kt burst, near, live and with the air overwritten from the record before every step. Misplaced: the share of all matter that lies in another cell of 32 m. Picture: the mean difference over cloud and dust, of 255.

| | misplaced at 3 / 5 / 7 / 10 s, % | picture at 3 / 5 / 7 / 10 s |
|---|---|---|
| all of the record (does the method hold?) | .02 / - / - / - | - |
| a solution in .2 s | .7 / .6 / .6 / .4 | 4.1 / 1.8 / 2.0 / .9 |
| a solution in .4 s | 1.6 / 1.6 / 1.5 / 1.6 | 5.0 / 3.1 / 4.6 / 3.9 |
| cells of 16 m and more | .2 / .2 / .7 / 5.5 | 5.5 / 5.8 / 13.7 / 14.7 |
| the same, a solution in .2 s | .8 / .7 / 1.1 / 5.9 | 6.7 / 6.3 / 15.3 / 14.8 |
| the same, read evenly between the cells | .2 / .2 / .8 / 6.5 | 6.7 / 7.0 / 24.0 / 17.7 |
| the same, finer motion live over it | .02 / .03 / .03 / .03 | the measure |
| cells of 32 m and more | .9 / .8 / 1.2 / 10.6 | 8.0 / 8.3 / 26.2 / 22.1 |
| played for 2 s, then solved | .03 / .04 / .04 / .04 | .2 / .2 / .2 / .2 |
| **live, another player 60 m aside** (its own cells) | .1 / 3.5 / 4.1 / 3.3 | 2.8 / 5.9 / 13.5 / 8.2 |

The picture's measure is the run with live finer motion: its matter is the live one's to .03 %, and it was lit as seldom as the others.

![at 3, 7 and 10 s](matter/burst-ahead.jpg)
From above: live, the player 60 m aside, a solution in .4 s, cells of 16 m, cells of 32 m.

- **Time may be coarse:** a solution in .4 s is nearer to the live burst than what two players see of it.
- **Space may not, after some 7 s:** without the cells under 16 m the cloud goes its own way by second 10. The live finer motion cures that, but it is most of the solver again. So the record keeps all levels.
- Read so that no air is made or lost (even along a face's own axis, constant across it) it does a little better than evenly in all directions.
- Tried on flat ground, in the lab's exact steps, for 15 kt near only. Hills, a town and 100 kt were not played back.

## 4. What breaks it

| Case | What must be live |
|---|---|
| Wind that changes | Nothing for 20 s: it is known ahead, and turns over a day of 24 000 ticks. It goes by game ticks, so `/time` and sleep do not touch it; what moves the game time itself (`dev_client.sh skip`) throws the record away |
| Houses that fall with the wave | Bricks whose openness changes (`GameBlocks.reread`), with those beside them, from that step on, and their levels up: the pressure is one over all of them. In a town that is the ground's layer behind the front from the first second, the bricks a near player's eye is in. The solver can run on some bricks only if it learns to take the rest as a border; it cannot now |
| The player who moves | The air itself does not depend on the eye, the choice of cells does. New fine bricks take the record's nearest level (as at 16 m above); after some hundred metres those round the eye must be solved |
| A late joiner | All: it has no record. Its past is run as now (`Matter.PAST`) |
| A cancelled missile | Nothing: the record is dropped once the approach is told no more. In flight a player cannot recall it, an operator's `clear` can |
| Two bursts, other smoke | Everything both reach. A record holds one burst in clean air; two add up only where they are far apart. A fire's or a strike's smoke in the same bricks needs its own lift |
| A replay | Played forward it has the approach and could make a record; after a seek, and in an export, everything live |
| `nuke now`, a flight under the time the record takes | All live |

So the live way has to stay whole, and be as good at the worst moment: near, in a town. That is where the frames are slow, and where the record helps least.

## 5. Smaller steps
- **Ground under coarse cells, programs, memory:** done already (section 1). What may be left is the ground of the seconds after the first half: `CALLS` will say.
- **The first 2 s only:** played back for 2 s and solved from then on, the burst is the live one (.04 % misplaced). It is 40 of the 134 steps of the first ten seconds, near, and 80 MB in bytes at .1 s. But motion is 10 to 16 % of the card there too.
- **The whole solver for 2 s:** a record of matter and air together would save all but light and picture, 20 to 35 % of the card in those 2 s (est.). It is 24 bytes a cell, some 32 MB a solution, 1.3 GB for 40 of them; any smoke, changed block or moved eye breaks it at once. While
  the white ball stands (2.2 s for 15 kt, 3.2 for 100, on the ground) it hides the burst's inside, but the wave's dust round it is seen, so it cannot simply be left out.

## 6. Ways, and the one advised

| | Gain, % of the card | Cost | Risk |
|---|---|---|---|
| **A. Record of the air,** all levels, one in .2 to .4 s, 20 s | near 10-16 for 3 to 7 s, then 4-7; far 6-16; less what laying it on the cells costs (1 to 2, est.) | 0.2 to 0.4 GB of the computer's memory, up to 358 MB of the card in flight; a second engine, a player of records, a border between played and solved bricks: weeks | high: section 4, and two ways to do one thing |
| **B. Record of the first 2 s** | A's, for 2 s | 80 MB; the same machinery | the same, for less |
| **C. Long steps till the front is near the eye** | far 10 to 20 from second 4 until it comes (27 s at 6 km), 0 near the burst | one condition in `Matter` | low; the return to short steps before the front was not run |

**A and B are advised against,** unless the laptop says otherwise: by the estimate under a fifth of the card, for a few seconds near the burst, where section 4 leaves least of the record to play.

**C is advised.** The steps are short until the front has passed the eye (`Matter.early`, `Front.passes`), though a front four kilometres off is in cells of 32 m and more, and .1 s moves it 20 m. Tried in the lab with a changed copy of `Matter` (not in this pull request): short steps only from 3 s before the front comes (`early` is given 0 for `passes` while the age is under `passes - 3`). 15 kt at 6000 m, first 10 s:
120 steps for 200, and the light with them; the picture differs by 1.5 of 255 over cloud and dust at most, the outline by 4 %. The cloud's middle is 11 m lower at 10 s (715 for 726) and 9 % of the matter lies in another cell of 32 m: the trial let the long steps begin at second 2. The 4 s that `GREAT` has for violent gas should be kept
for every great burst, which costs little and should halve that (a guess). The trial ended at 10 s: the change back to short steps, at 25 s there, is still to be looked at. It gives nothing to a player beside the burst.

Near the burst no way of this study gives a steady frame. Once the steps are long (from second 5 for 15 kt, 8 for 100) the picture reads two to six times as much a second, at 60 frames, as the motion, so what is left there is the march and the composite, which others work on.

## 7. The first step: half an hour on the laptop
It proves or kills A at once, and says what C gives. Balanced power, the card alone.

```sh
# each pass on the card, a line a second: a step, the light, a picture of 2560 x 1600; the last word: distance
for at in "15 900" "15 6000" "100 1700" "100 6000"; do set -- $at
  LAB_OPTS="-Dlab.w=2560 -Dlab.h=1600" tools/matter_lab/run.sh ahead /tmp/ahead kt=$1 dist=$2 end=20 cost=1 | grep -E "COST|NVIDIA|llvmpipe" > cost-$1-$2.txt; done
# the game: the card by pass and the render thread by part, every 2 s, with what is prepared in flight
INCOMING_CLIENT_JVM="-Dmatter.passes=true -Dmatter.calls=true" tools/dev_client.sh start city --sodium
tools/dev_client.sh probe 'incoming nuke at <x> <y> <z> 15 ground' --from flash --seconds 20     # twice, `again` between: the first is cold
grep -E "PASSES|CALLS" mod/run/client/logs/latest.log
```
Without a display `run.sh` draws on the processor: on the laptop run it where `DISPLAY` is the card's (`tools/laptop_job.sh --gpu`), and look for its name in the first line of the output.

- Add up the motion's passes of section 2 and multiply by the steps the game takes in a second (about 23 while its frames are over 25 ms; the lab's 20 or 10 else); in the game `PASSES` tells it straight, ms a frame times frames a second. **Under 200 ms a second: A and B are dead.** Over 250 in the first four seconds near: worth another look, the record's facts are above.
- If the long frames of the first seconds are in `CALLS`, not in `PASSES`, no record of the air cures them.
- Then C: the condition, `run.sh ahead` at 6000 m before and after, a film of both.

**To decide (lead):** whether C goes into the next update; whether A is closed once the laptop has confirmed it.

## 8. How it was measured
```sh
python3 tools/matter_lab/reads.py /tmp/count                                                # shaders that count their reads
LAB_FIRST=/tmp/count tools/matter_lab/run.sh ahead /tmp/live kt=15 dist=900 end=20 record=/tmp/rec shots=1,3,5,7,10   # READS lines; 4 GB on the disk
tools/matter_lab/run.sh ahead /tmp/played kt=15 dist=900 end=10 play=/tmp/rec every=.4 shots=1,3,5,7,10
```
`LabAhead` says the words. On four cores 20 s of a burst take some 25 minutes alone. `shots=` writes the matter on an even grid of 128³ and a picture.
