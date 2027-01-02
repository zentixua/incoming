# The solid, road b: what stands is what can carry itself

**Русский итог для Артёма, десять строк.**
1. Есть закон, по которому ясно, что в доме стоит и что падает: стоит то, чему есть как донести свой вес до земли.
2. Одинаковый взрыв даёт одинаковую руину, как ни поверни, ни отрази и ни перенеси дом: во всех последних проверках совпало всё.
3. Точность расчёта меняли в сто раз, и не сдвинулся ни один блок. Но у самого предела, при одном заряде в кирпичном доме, более тонкий счёт дал другую руину.
4. Больше заряд, больше разрушений почти всегда. Но не всегда: купол потерял 279 блоков, а при чуть большем заряде 147. Это свойство самого закона.
5. Один килограмм в деревянном доме вскрывает комнату, дальняя половина стоит; в кирпичном доме вылетают только стёкла.
6. Один выбитый блок не роняет ни лестницу, ни «невозможную» постройку. Отрезанное падает, в воздухе ничего не висит.
7. Направление важно: стена с рёбрами держит в 12 раз больше, крыша с подкосами вдвое.
8. Из 38 ожиданий, записанных заранее, сбылись 30 при полной прочности и 36 при половинной.
9. Медленно: «дом стоит» считается обычно до полусекунды, большое падение от секунды до минуты, девятиэтажка полминуты. Сегодняшний расчёт быстрее в десятки и сотни раз.
10. Вывод: как мерило правды закон хорош, в игру вместо сегодняшнего его ставить рано.

Everything is in-game: blocks, buildings of blocks, charges of the game. Labels: **P** proven (repeat by the program named, or a source), **R** reasoned, **G** guess. Programs and their output: `probe/laws-solid-b`, `README.md` there.

## 1. Verdict
**The road holds in part.** One convex question gives one answer, free of order, turning and the solver's settings (near its limit one brick house still changed when the law's own small numbers were halved, section 5); direction counts; what stood stands; what is cut off falls. **Two demands are not met** (and the mark T2 is passed in its lines on the step, not in all):
- *Monotone by construction.* What is proven to grow with the cause is the load that cannot be borne, not the number of blocks. A referee's dome loses 279 blocks at one charge and 147 at a charge 16 % greater. Making each charge include the ruins of all smaller ones cures it and costs a run for each rung.
- *Time.* That a house stands takes up to half a second as a rule and not a few ticks; large falls take from one second to nearly a minute, nine storeys half a minute.

I would keep it as the yardstick against which a fast law is judged, and not put it into the game as it is.

## 2. How others decide it
| Who | What decides | Taken from it |
|---|---|---|
| 7 Days to Die | each block a mass and a greatest load sideways; upright bears without limit ([players' account](https://steamcommunity.com/app/251570/discussions/0/3810656323963286462)) | amounts without direction are fast and readable, but a brace does nothing. Today's `Frame` is of this kind |
| Red Faction: Guerrilla | approximations instead of the engineers' matrix method, which its developer called "very formal, expensive, but ultimately unnecessary for a game" ([quoted here](https://unsw-irace.blogspot.com/2009/10/turning-failure-simulation-into-success.html)) | a warning about price, and it is right (section 7) |
| Medieval Engineers | integrity of a voxel castle from its mass and structure ([report](https://attackofthefanboy.com/news/medieval-engineers-structural-integrity-preview-released/)) | that players accept it. How it is worked out was not found |
| Whiting, Ochsendorf, Durand 2009, [masonry buildings that stand](https://people.csail.mit.edu/ewhiting/resources/pubs/WhitingOchsendorfDurand-09.pdf) | rigid blocks; the forces in the joints are unknowns of one quadratic program; what cannot be in balance shows as pull, and the least of it measures how far the building is from standing | the nearest relative: one convex question instead of a history |
| Limit analysis, [Drucker, Prager and Greenberg 1952](https://www.ams.org/qam/1952-09-04/S0033-569X-1952-45573-2/) | a body stands if any field of forces within its limits is in balance with the loads; more material or strength never lowers what it bears ([the theorems](https://en.wikipedia.org/wiki/Plastic_limit_theorems)) | the law itself, and why it is monotone |
| Rigid blocks with limited joints, [Portioli and others 2014, in this list](https://arxiv.org/pdf/2106.12982) | the same as cone programs, for real masonry | that it is ordinary practice |
| Sequentially linear analysis, [Delft](https://repository.tudelft.nl/file/File_8e38d513-74aa-43db-9938-014aa7fa61cb?preview=1) | the worst joint is weakened, all is solved again, and so on | not taken: the order of events decides, which is the fault to be cured |
| Loss of a column, [UFC 4-023-03](https://www.wbdg.org/FFC/DOD/UFC/ufc_4_023_03_2009_c4.pdf) | the building without it must carry twice its loads at rest, for the suddenness (GSA 2003, as an appendix there quotes it; today's value was not checked) | half the strength (section 5) |

## 3. The law
Blocks are rigid. The joint of two blocks bears pull, push, shear, bending and twisting, each up to a limit. Under every block hangs a net which takes the block's load once it has given way by one unit.

> **Of all ways in which the joints can bear, the one is taken that leaves least to the nets. If nothing is left to them, all stands. If something is, all that broken joints part from the ground falls, and the rest is asked again.**

Nothing moves, nothing has a history. As mathematics: the place `u` of all blocks (move and turn) at which `joints' work(u) − loads' work(u)` is least. A joint's work grows as a spring's up to its limit and then in proportion to the way; a load's work grows with the way and ends at the net. Both make the whole **convex**, so there is one least place, whoever looks for it and however. Steps, rounds and order belong to the search, not to the law.

**A blow** is the same question with pushes in place of weight. A pulse of pressure `p` and push `i` asks of a plate the steady resistance that would stop it within the way the plate can give: `Break`'s own formula, turned round. Two differences, both from the fact that *a blow ends and weight does not* (**R**):
- a blow is over before the house has moved, so what it does not touch counts as held;
- of what it touches only the blocks that lost their push are blown out. Under weight everything that broken joints part from the ground falls.

The second rule was learnt from a picture: with least loss for both, a tower without half its foot saved itself by dropping one outer skin of blocks, cut through whole joints.

**Found state.** Before the first loss the building is solved once. Each joint is made to bear 2.4 times what it bore as found, if that is more than its material's, and then whichever way it is loaded next. What hangs in the air as found is held by the place, and the hold stays with the larger part.

### Numbers
| Number | Value | From |
|---|---|---|
| bending over the thin side | `bend · thickness² / 6` | `Material`, as `Break` uses it: one set for blast and weight |
| bending over the breadth | `bend · thickness / 6`: a section one metre deep | geometry. Which side is thin is read from the neighbours |
| pull | `bend · thickness / 10` | **G**: brick 0.17 MPa, concrete 0.84 MPa; real ones are of that size |
| shear; push | 2 × pull; `3 · bend · thickness` | **G** |
| over an edge (no third block joins the two) | half the pull, a quarter of the bending | **G** |
| margin of what stood | 2.4 | the foundation's; at 1.5 one edge block brings down 13 blocks of a free stair (**P**) |
| strength of everything | × 0.5 | the factor two for sudden loss in practice. **I had seen the results at 1 and at 0.5 before proposing it**; both are given throughout |
| numbers of the search, kept sharp | pull reached at 10⁻⁴ of the way to the net; slope 10⁻⁶ past the limit; net 0.1 wide; loose from 1 %; broken at 0.003 | section 5: halved or doubled they move at most 0.9 % of what is lost |

## 4. What is proven on paper
**The same blocks for everybody.** The function is convex; with its small slope past the limit it is strictly so wherever a block hangs on something. One least place exists, and it does not depend on numbering, turning, mirroring or shifting (**P**, one line of convexity). Only rounding is left.

**Taking away more never mends.** Let `U` be what the joints cannot bear, the greatest over all `u` of loads' work less joints' work. Take blocks `D` away. Keep the old best `u` for the rest: the rest loses the load's work of `D` and only *gains* by the joints that went. So `U(rest) + load of D ≥ U(before)`. In words: what is not borne, with what was taken, never shrinks (**P**; checked on some 660 losses in 8 buildings at two strengths, `Laws value`). The same holds for weaker joints, and by convexity for a push that grows in one direction from a building at rest, but for the hair by which the push first lifts the building's own sag.

**What this does not prove:** that each single *block* lost to a smaller cause is lost to a greater one. No law can have that if joints are shared and fallen parts weigh no more: two arms on one weak post, take one arm off and the other stands (**P**, by example). So the *amount* is proven and the *blocks* are measured (section 5). A road that promises it block by block must either let posts be shared for nothing or let what fell go on weighing.

**"Stands" comes with its proof.** The forces found are in balance and, to about 1 %, within the limits, so by the first theorem of limit analysis the building stands. It can be checked in one pass over the joints without trusting the solver.

## 5. What was run
All of it: `./trials.sh`, output in `probe/laws-solid-b/results`. In brackets the program.

**Sums by hand** [Books]. Longest arm in blocks: boards 8, brick 2, masonry 2, concrete 4, rock 5; the law gives the same five. A strip of brick between floors: 14 % over the sum at three blocks, 1 % at six. A square plate: 26 to 30 % over, because blocks cannot fold along a slant.

**Direction** [Books]. Free wall of brick: 2.2 kPa across, 236 along. With ribs: 25.8 across. A heavy roof on log posts bears 1.84 g along its braces against 0.92 without them, and 0.68 across them, where they only weigh. A barn whose braces lean on fence posts bears *less* wind with them (2.54 against 2.69 kPa): they add a face to the wind and the posts are too weak to use them.

**Thirty-eight expectations**, written down and committed before the solver existed [Scenes, EXPECTED.md; what stands where: Where].

**30 of 38 at full strength, 36 at half.** Not met at either: a stone house loses 8 panes to 1 kg (0.9 %, expected 1 % or more); a cottage whose front half of the ground floor is taken keeps its whole roof, where I expected 5 % and `Frame` drops 122 blocks. Not met at full strength only: 1 kg in a cabin (19 %, expected 20), a hall, a brick house and a village house (panes and little else); five storeys keep the corner whose four posts are gone; a free wall stands in 2 kPa, for `bend` counts an arch between floors which a free wall has not.

At half strength a tower without half its foot falls whole, a bridge without a pier loses 20.9 %, a plate without its post falls, and the free stair, the impossible arm, the impossible roof and the island lose nothing with an edge block. Of what had to stand elsewhere (far half, far spans, opposite corner, back wall) all did, at both strengths.

**The same building in another guise** [Laws same]: 36 blows, each shuffled, moved by 10⁶, turned three ways, mirrored, mirrored and turned: all 504 runs at the two strengths the same block for block. The referee's 600 losses, each turned or mirrored: the same.

**The search** [Laws solver]: exact to 10⁻³, 10⁻⁵ or 10⁻⁷ kN, and three ways to begin: 72 of 72 blows the same at each, 0 blocks of 14,842. No solve failed to arrive in any trial. This was not so at first: an earlier search stalled in 2 of 36 blows, and then the order of the blocks showed. The cure was in the search and the count of such solves is now printed by every trial.

**Numbers that are neither strength nor search** [Laws numbers]: halved or doubled: joints' stiffness 0.1 to 0.7 % of the lost blocks, the net 0 to 0.4, the way at which a joint is broken 0 to 0.5. Loose from 5 % or 0.2 % and not from 1: 0.2 to 0.9. Ten times softer past the limit: 0.2 to 0.6; ten times *stiffer* there: 5.2 and 14.0, because then it is strength of its own.

**More charge, more ruin** [Laws charge]: 12 places in 8 buildings, 20 charges each from 0.5 to 16 kg, at both strengths.

In all 24 rows the count never falls: deepest drop 0.0 %. Blocks a smaller charge took and a greater left: 12 and 33 in all. Half strength: wood 74 blocks of 856 at 0.5 kg, 114 at 1, 306 at 5, 633 at 16; brick 8, 35, 163, 828; the tower 74 at 1.5 and 1001 at 1.8.

**But on the referee's buildings it does fall** [Referee blows]: a dome of brick, half strength, 279 blocks and then 147 (47 %); a hall with metal posts 12 and 15 %. The other eight: 0. The law is at work there and not a fault of the program: less is left to weigh, so more stands.

**Ever larger cuts at the foot** [Laws cuts]: nine buildings, from one side and at random, ten sizes each, at 1, 0.5 and 0.25 of the strength: 540 cuts; deepest drop 4.6 %. At full strength a house falls whole only when some seven tenths of its foot are gone: our houses are stiff boxes, and when they go they go at once.

**By a hair** [Laws hair]: 72 blows, 1 % more charge: 0 to 3.5 % of the lost blocks by building, at most 20 at once. Charge moved by 5 cm: 0 to 0.7 %, but for the cottage, 12 and 6 %, at most 65 of 295.

**The mark T2** of `claude/laws-lead`, its places and charges drawn from the hash `f8edbf8` (the law's code is that of `8c6bc0b`), at strength 0.5. As "what buys only accuracy" counts here every number of the last row of section 3 and the spacing of the sight rays, all halved and quartered together [Mark].

| Line | Wood, brick, tower | Passes |
|---|---|---|
| F1, F2 identical; turns | 504 of 504 [Laws same]; one thread a building, so more workers change nothing. Other processors and orders of building not run | in part |
| F3 half the step, blast | 1.4 % of the cause in the mean of 9 live scenes (line 3); a quarter against half 0.01 (line 2). By building: wood 0.45, brick 3.7, tower 0.1 (line 6) | yes |
| F3 without blast | 0.2 % and 0.0 of 4 live scenes | yes |
| F4 converges | yes in every mean | yes |
| F5 roughness T | 1.0 in the mean (line 3; 1 is a law that is only sharp) | yes |
| F6 steps back | 4 and 7 blocks at most in these; **but the referee's dome goes back by 47 %**, over the 25 % that none may pass | **no**, counting the dome |
| F7 enough happens | 9 of 12 blast scenes live; without blast 4 of 6 live, where wood and brick lose nothing to what the mark asks | **no** |

One scene stands out: brick, charge in the middle below, e = 10.0 %, T = 5.2. Near the charge where the whole house goes, half the step moved the count by 67 % at one charge; a quarter against half moved 0.1 %. By the **old mark**, per cent of the lost blocks at one charge: mean 0.0 to 3.6 %, worst 67 %.

The flats (five storeys, 2400 blocks, no symmetry) were stopped after 98 minutes on four cores without an end. By the mark's own rule a part left out is a part failed.

## 6. What does not hold, and what I doubt
1. **More can do less** (above). The proof covers the load that is not borne. Taking a loaded arm's end off a T brings down 80 blocks, taking more of the arm none: the post is relieved. That is true of real buildings too, and it breaks "pushing harder never saves a block". The cure tried [Referee ladder]: a charge also takes what every smaller one on a fixed ladder takes. Then no count ever falls, by construction. It costs a run a rung: 0.2 to 22 s for 25 rungs.
2. **Rubble.** So that the load of what was blown off cannot save a building in that instant, it goes on weighing until the event is settled, on joints of six times its own weight; then all is settled again without it. It mended a tower that lost 705 blocks at one charge and 265 at the next. It changes none of the other 72 blows, so it is one rule for one kind of case. That it weakens every joint the more is taken is true but for those few kN (**R**).
3. **Least loss under a blow, whole parts under weight**: two rules where one would be better.
4. **Large charges are as good as my stand-in for the air.** It gives a wall the *greater* of front and gas, not the lead's advance of the gas; it has no time in it. Each block is pressed once.
5. **The pull, shear and edge numbers are guesses** of the right size. Weight pressing on a joint gives it no extra hold against shear or bending, so low floors of tall buildings are too weak against a push.
6. **A joint is one point.** Blocks cannot crack along a slant; plates are up to 30 % too strong.
7. **"Within the limits" is true to about 1 %**, and a building may sag up to one unit before the net. Very tall ones (some 300 blocks) come near that by their own shortening (**R**).
8. **No swinging, no second blow of what fell.**
9. **Two processors.** All runs were on one. Java's arithmetic is the same everywhere, but `Math.pow` and `cbrt` in the charge are not promised to be: `StrictMath` there before any use.
10. **My own buildings.** Three of the four in the mark are of my drawing; the referee's ten found in a quarter of an hour what mine had not.

## 7. Time and memory
One thread, code warm, strength 1; `Frame` through `Fall.after`, from the mod's own sources [versus.sh].

| Case | Blocks | Falls here | ms | `Frame`: falls | ms |
|---|---|---|---|---|---|
| house of brick, 6 of its wall | 856 | 0 | 410 | 0 | 7 |
| five storeys, one post's foot | 1520 | 0 | 226 | 0 | 7 |
| five storeys, four posts of a corner | 1520 | 0 | 826 | 664 | 12 |
| tower, three blocks of its foot | 1037 | 0 | 595 | 0 | 4 |
| tower, half its foot | 1037 | 965 | 1531 | 965 | 6 |
| bridge, an inner pier | 1047 | 210 | 556 | 232 | 6 |
| free stair, an edge block | 96 | 0 | 8 | 8 | 2 |
| cottage, its front half | 295 | 0 | 54 | 122 | 3 |
| flats, 12 m of the front | 8532 | 0 | 35,521 | 0 | 27 |
| flats, a corner | 8532 | 0 | 40,010 | 0 | 43 |

The two agree on the tower, the bridge, the posts, the plate, the tree and the island to within a few blocks.

**Not met.** Small buildings take under a tick or two; a house of 850 blocks 5 to 12 ticks when it stands; the longest falls of houses took 10 to 36 s and of the five storeys on posts 54 s (four runs at once). The first look at a building, which can be done ahead, costs 3 to 50 ms, 2.5 s for the flats, 1 s for impossible ones. Memory of a solve: 26 MB for a house, 732 MB for the flats. So a city block by block is minutes to hours: **`Frame` is faster by 30 to 1300 times.**

Where it goes: each step takes the stiffness apart anew, 0.2 thousand million sums for a tower and 12 for the flats, and a fall needs 40 to several hundred steps.

A quick check round the loss alone was 3 to 6 times faster for houses and agreed in 1152 of 1152 random losses. The referee then built a metal beam on posts of leaves where it says "stands" and 176 of 179 blocks fall, so it is off. Random trials do not prove such a shortcut.

## 8. The referee
A fresh agent was asked to refute all this, with buildings of its own. It found two fatal faults, three serious ones and overstated claims: hovering blocks, the quick check, a ruin that changed when turned, more falling when asked again, and more doing less. The first four are mended; on its ten buildings 600 losses and 500 blows now give 0 blocks that hover, 0 that fall when asked again and 0 that differ when turned. The fifth is the law's. Its buildings and cases are `Referee.java`.

## 9. What it would mean for the foundation
- It can stand where the foundation has the solid in time, behind the same contract: cause in, blocks out. What falls goes to the mod's rigid bodies, as today.
- Front and gas have to be joined to it. They need answers *while* they pass: which walls are gone. Here that is asked in rounds (what is seen and pressed now, then what has been opened).
- A falling part that lands on a floor is a blow like any other (**R**, not run).
- An earthquake is a steady push both ways at its peak: no build-up by swinging. The foundation's solid in time has that, this has not.
- Price: with it a burst among houses is late by more than with `Frame`. I would try it behind `Frame`: `Frame`'s quick "nothing happens" cannot replace it, since it knows no direction.

## 10. Changes made after seeing results, in order
1. A joint's section: thin or broad by its neighbours. Before, a mast fell in a light wind.
2. Gas with the foundation's 15 MJ/kg; panes by `Break`'s own rule; gas goes on into opened rooms; one broken wall dims a blow once. All four are in the stand-in for the air, not in the law.
3. Under weight all that is parted falls (the tower's skin).
4. Margin 1.5 to 2.4, and for all directions of a joint (the free stair).
5. The search (stalled solves), three times.
6. Strength 0.5 proposed beside 1.

7. Rubble goes on weighing (a tower that lost less to more).
8. After the referee: settled again without rubble (blocks had hovered), a sign for rubble on the ground (a turned building differed), the quick check off, equal halves of an island both stay.

No expectation was changed.
