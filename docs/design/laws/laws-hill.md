# laws-hill: a house on a slope, by a cliff, over a cellar

## Для владельца

Дом на склоне, у обрыва, под скалой, над погребом и на сваях над водой считается тем же правилом, что и на равнине, а на самой равнине ни один блок ответа не изменился. Холм между домом и взрывом по-настоящему прикрывает, сам не ломается, а скала рядом со стеной держит дом, но не приклеивает его к себе. Нашлась и исправлена грубая ошибка самого этого правила: вынутый рядом с домом над погребом один блок земли мог обрушить весь дом. Плохо то, что прямо под краем обрыва удар волны пока в три-четыре раза слабее настоящего (лечение найдено, но для больших взрывов издалека оно ещё слишком медленное), а там, где взрыв давит заметно, сила совпадает с точным расчётом примерно в трёх случаях из четырёх, на равнине так же. В игре это значит, что под обрывом сейчас безопаснее, чем должно быть, а в остальном холмы ведут себя правдоподобно.

## What speaks against it first

1. **The push (H1) meets its mark at 5 kg and misses it at 19, and the count flatters.** 5 kg: 1578 of 1750 readings, 90.2 % where 90 were asked. Two readings in three are of walls where nearly nothing comes; of those with more than 30 Pa s in either answer **75 %** are right, on the plain 70 %. 19 kg, in five scenes picked to be hard: 82 % and 59 %; on the plain 78 % and 70 %. Stilts at 19 kg are at 70 %, under the floor of 80.
2. **Right under the edge of a cliff the front is too weak**, 3.5 to 4 times in peak and 2.5 in push. The law's new way round a slant does not mend it; shells by true distance would (below).
3. **More takes less, on stilts** (older than this work, *Bear*'s): brick on log stilts, charge inside, 9.73 kg takes 268, 9.78 kg takes 127. Brought to its smallest: the same blocks blown out but **one more block of the ceiling over the charge**, no push asked at all, and 141 fewer fall. `java/Atk.java`, word `jump`.
4. **A house at its limit flips by a per cent of charge**, on the plain as on a hill: the wooden house falls whole from 7.9 kg on, a slope moves that by 3 to 9 %. One block of land is worth up to some per cent of charge there.
5. **Not answered:** what a charge in water does (the water is open to it, as before). In a pit round the house, 5 kg, 21 of 36 pressing readings are right; at the bottom of a shaft 5 of 11.

## The rule, for section 6 of the foundation

> **Land and building are told apart only where it must be said who can fall.** Front and gas see all that stands as it stands. *Land* is soil, rock or water three blocks wide or more at its height; land that need not be asked throws a wave back and is not broken by it. Narrower it is a wall or a curtain: soil is asked as the stuff it is, water shuts nothing in.
>
> **Bare ground is a plain.** The front's curve was measured on one and has in it what the gas does there. So the same charge is worked a second time on a plain as near under it, in whole blocks, as the land is on the mean for three metres round it; and at each place as much of that is taken off as the front has a share there. A place that lies lower than that plain lies on it, as far from the charge. Nothing asks what is inside, what is a hill and what is a house: a cliff's echo, a gorge that shuts the gas in and a room are one thing.
>
> **Land beside a thing bears it as far as their joint goes, stands in the way of what leans or is pushed into it, and pulls nothing back, nor is it pulled along.** Each face that touches gives what its joint bears, and against tipping that times its height: a soil column or a low bank holds no tower, a cliff does. As below, so beside; whether the land is listed or not.
>
> **A charge set into the face of soil or rock throws that block open**; deep under, its gas stays shut in.

The caller's duty stays that of section 6: what hangs over a hollow is no ground and has to be listed to where full land begins. So has soil narrower than three, as any wall: unlisted it only stands in the way (a boards tower 5 x 5 x 12 that leans on a column of it: 183 fall unlisted, 33 listed, before the last mend).

## By the mark

All on the law of 1ea806602 (#1755: a smaller ball of bare ground, the front on the slant, no gas where every wall holds) with the rule of this page, after the examiner's mends; the law has changed since in the solid and was not run again on land.

| | Result | |
|---|---|---|
| H1 push against the equations | 5 kg: 90.2 % of all readings, lowest land 87 %: met. 19 kg: 82 %, lowest 70 % | **missed at 19 kg** |
| H2 flat land | **168 of 168 runs the same blocks**: three houses, the twenty, T2's sixteen scenes at 2.3, 8 and 19 kg, free and on listed land 1 and 7 deep. The twenty 28 of 28, #1699 37 of 49, others' cases 73 of 78 and 26 of 32, T2's walls mined, shakes and turns: line for line the same | met |
| H3 turned, mirrored, moved, lifted | 0 of 1232 out of the mark; 0 of 176 differ | met |
| H4 the front on land | 113 of 130 within 1.5 times (110 before the law went round the slant); with shells 117 | **missed** |
| H5 a hill is no wall | no block of land lost in 220 runs; land that changes 12 m off: 12 of 12 as on the plain | met |
| H6 leaning | listed by 0, 1, 3 blocks: the same blocks and the same shakes in 20 cases | met |
| H7 one block of land | at 8 kg 960 of 960; at limits, by a harder line, 519 of 528: brick 264 of 264; wood 255, the 9 others by 8 to 31 blocks with the charge outside, and once by three over the line where the whole house is at its limit; on the plain as on hills | met |
| H8 untouched | 22 of 22 | met |

**The step (T2's sweep)** was not run on the rule: its scenes are flat, and on flat land they give the same blocks as the law without them.

## The fault that one block of land showed

Brick house over a cellar, 9 kg inside, one block of soil taken two blocks beside the wall: 132 lost became 628, all there is; on two of the four sides, at every weight. Without land listed, or with the older solid, it did not happen: it came with "land beside bears". The soil left at the rim of the hole was pushed off its foot, and what was then said to hang together with it was the house, though its foot had been worked without the house. Now both are asked by the same joints: 133 and the one block of soil. This was also the earlier session's one real miss (wood, 7.03 kg, 239 blocks). `run.sh Hole1`.

## The slant and the brow

On slopes, before and on ridges and behind a brow of 1:1 the front is right in most places. Two cures were held against the equations at 0.25 m, 130 readings:

| | of 130 | screen at 45°, peak right behind | under the cliff's edge, peak / push |
|---|---|---|---|
| as it was | 110 | 0.15 for 0.25 | 0.07 for 0.38 / 0.17 for 0.51 |
| **the spread across the way by the slant (`build-craft`'s, since d103dbd7b the law's)** | 113 | 0.19 for 0.25 | 0.10 / 0.20 |
| shells by true distance (`java/Shells.java`) | 117 | 0.14 for 0.25 | 0.28 / 0.51 |

**Behind a screen the slant is cured on every bearing**, by one general rule at no price. The cliff's edge wants shells.

**Shells, as they stand** (`-Dshells=true`, walls break in them as in today's front):

| | Today's front | Shells |
|---|---|---|
| the 130 places here; the shells' two numbers were set on these | 113 | 117 |
| the 130 places #1668 fitted today's front to, new to the shells; off by, root of the mean square of the logarithm | peak 0.33 behind walls, 0.33 through slits; push 0.11 and 0.20 | peak **0.25, 0.25**; push 0.13 and **0.40**, too strong through long slits |
| H1 at 5 kg; at 19 kg, five scenes; stilts at 19 kg | 90.2 %; 82 %; 70 % | 89.5 %; 84 %; **78 %** |
| the twenty; #1699; other authors | 28 of 28; 37 of 49; 73 of 78 and 26 of 32 | the same counts |
| T2, draw a2de302: half the step, a quarter, worst building, roughness | | 0.8 %, 0.4, 2.5, 0.3, 12 of 16 live: all inside; one row back by more than a quarter where none may, as today's law has it too |
| turned, mirrored, moved | 0 out | 0 of 616 out, 0 of 88 differ |
| T2's scenes; houses on land | | at most 6 blocks; of 220 runs 99 differ, 3 by more than 5, at most 12 |
| the front alone, one house, charge up to 20 m off | 8 to 210 ms | 18 to 330 ms, 450 kg as 19 |
| **450 kg at 50, 90, 120 m** | 0.27, 0.45, 0.60 s | **0.86, 3.2, 5.4 s** |

Against them: no ruin under a cliff changed by more than three blocks, for there little breaks either way; what they mend is the blow itself, which people and light things feel. And far off they are too dear, for every cell to the charge is a block and all round is worked. What should mend that, not tried: only the cells between charge and house, and as far aside as a shade spreads.

## The questions

1. **Slope, terrace, cliff, cellar, stilts.** With the charge in the house the land does not matter: wood 310 to 312 of 510 at 4 kg, all at 19, on every slope. Outside, 19 kg three blocks uphill of a wooden house takes 76 on the plain, 130 at 1:4, 108 at 1:2, 48 at 1:1, where the charge is high over the floor; downhill 86, 39, 17, 15; below the edge of a cliff of 12 blocks 4; between house and cliff 154. In sixteen even steps of the slope nothing leaps but the wooden house at its limit (point 4 above) and where the charge itself comes to lie a block lower or higher.
2. **The front over a brow:** above.
3. **A hill is not broken** and shuts gas in only as far as it does: that follows from the rule and has no case of its own.
4. **A house that leans on its hill.** Before, one touch of land on one side held a house from every side: a wooden house by a cliff stood any shake to 8 g. Now 1.37 g by a cliff and 1.31 free, and 1.8 in a pit, held all round. Dig the soil beside it away: nothing falls, in all 16 cases. Dig out the ground under its free half: that half falls, wood 170 of 510, brick 106, as on the plain. Take the foot of the wall on the hill's side: the joints with the hill bear what stood on it; on the other side as on the plain. That soil presses on a cellar's wall is not in it.
5. **One block of land:** the row H7.

**Cost.** One plain for a charge, as on flat land. First burst of 450 kg at a slope of 1:2 5.3 s, on the plain 3.4; 19 kg 1.0 and 1.5; each again 1 to 3 s (one thread of a machine at work on four other things, so these are rough). Memory was not measured.

## For laws-lead-2

The rule is in the law since fa373f1 (front and gas) and a4829e6 (the solid), both of #1755. Left: `for-lead/3-front-shells.patch`, the shells behind a switch, off. In the solid two faults of the law as it was came out with it: an answer's name did not say what touches the house; and in a push a wall with *listed* soil before its first block was not counted at all, so a brick house in a listed pit fell at 0.94 g and in an unlisted one at 1.52. Not run: lands that share one air (`With`) on a hill. Beside that, the solid's own: point 3 at the top.

## Which bare ground: six ways tried

On the older air, 5 kg, ten lands, 35 scenes (`results/push-5kg-ways.txt`); 19 kg, five scenes (`push-19kg-ways.txt`). "Out by" is the mean of all readings, Pa s. The last way is since then the law's own on the plain.

| What is taken off | all | of what presses | out by | 19 kg: all | out by |
|---|---|---|---|---|---|
| a plain under the charge, whole | 78 % | 69 % | 53 | 64 % | 76 |
| this very land without the house | 73 % | 66 % | | | |
| a plain laid along the land | 75 % | 66 % | | | |
| that, by the share of the front over land alone | 76 % | 69 % | 55 | 47 % | 92 |
| **that, by the share of the front over all that stands** | **89 %** | **72 %** | **42** | **81 %** | **35** |

What is still out is mostly late, at 100 ms, where the equations pull a little and the law pushes: the open gas itself, on the plain as on a hill.

## How it was checked

`probe/laws-hill/run.sh <class>`: `Push` (H1; the equations' answers are kept in `results/equations.txt`), `Flat` (H2, `OLD=1` for the lead's law), `Ruin table turns far jump sharp steps still`, `Lean` (H6), `Brow` (H4), `Hole1`, `Limit` (one block of land by weight of charge), `First` (cost), `Atk`, `Atq` (an examiner's). **Measured:** all numbers above. **Guessed:** three wide, three metres round the charge. The equations are a grid of 0.25 m: near the charge their front is weaker than the curve, which favours neither way. Tunnels (T15) were left out, as told.

## What a fresh examiner found

It was not told the result. It found four faults and no crash; the first two were the worst.

| | Before | Now |
|---|---|---|
| A charge in a soil block at the face of a bank, 2 m from a wooden house, 19 kg: its gas stayed shut in for ever | 55 lost; the same cell empty 137 | 137 and 137 |
| `hangs()` did not say what touches the house: soil or concrete beside it, one name, 160 and 28 lost. A kept answer could be a wrong one | | the name holds what it is |
| One touch of soil held any tower: solid, 5 x 5 x 24, three fifths of its foot gone, a column 1 x 1 x 2 or a bank 2 high beside it | 585 fall on flat land, 0 there | 585 and 585; a bank 5 high holds it |
| Narrow soil listed or not | differs | the caller's duty, above |

**Left:** the joint of wall and soil bears 0.5 MPa by the table (soil has the strength of brick there), real soil a tenth to a third of it: so a 5 high bank holds too much. That is a number of the table (**G**), not the rule. A great charge high up is dear: 450 kg 70 m up 20 s and 256 MB for its plain; the smaller ball would mend that. 40 kg on a cliff's top, house at its foot: 9 of 13 pressing readings right, the cliff's edge again. Two cases of its own, water and deep shafts, it did not reach.

## The mark, written on 2 January 2027 before any run on land that is not flat

Everything is in-game blocks. `Law` is `Blown.burst` with `Stand`; `equations` are the full gas equations of #1672 (`Euler`), at 0.25 m, with the same heat given in the same time.

| | What | Met if |
|---|---|---|
| H1 | **Push on the walls of a house on land**, walls that cannot break: on slopes of 1:4, 1:2, 1:1, on a terrace, at the edge and the foot of a cliff, on stilts over water, over a cellar; charge inside, uphill, downhill, behind the brow. Push at each wall until 5, 10, 20, 50, 100 ms, against the equations | within 1.5 times or 30 Pa s (the rule of [near]) in 90 % of all readings, and in no kind of land in fewer than 80 %. The same house on the plain is measured beside it: what is out there already is not the hill's |
| H2 | **Flat land unchanged** | the three houses at 1, 4, 19 kg, the twenty, T2's sixteen scenes at 2.3, 8, 19 kg: no block differs |
| H3 | **Turned, mirrored, moved sideways and up** with its land | moved: no block differs; turned: two blocks or 1 % (F2's line) |
| H4 | **The front on land without a building**: peak and push over slopes, over a brow, behind it, before a cliff; and behind a screen at 0 to 45 degrees | within 1.5 times of the equations at every gauge where more than 1 kPa comes |
| H5 | **A hill is no wall**: no block of land is lost to push; a hill too far to matter (land that begins to rise or fall 12 m past house and charge) changes nothing | 0 blocks of land; two blocks or 1 % of the house |
| H6 | **A house that leans on its hill**: the same ruin and the same limit of a shake whether the soil beside it is listed or not; the soil dug away: what then falls is named, and a house that leaned on nothing but habit stands | F2's line; shakes within 3 % |
| H7 | **No jump**: one block of land put or taken, anywhere within 8 m of house or charge | the loss moves by no more than 5 % more or less charge moves it, or two blocks or 1 % |
| H8 | **Untouched houses stand** on every land | 0 blocks |

A miss is told as a miss. What a rule costs in time is told beside it.
