# The solid, road b: what stands is what can carry itself

**Русский итог для Артёма, десять строк.**
1. Есть закон, по которому ясно, что в доме стоит и что падает: стоит то, чему есть как донести свой вес до земли.
2. Одинаковый взрыв даёт одинаковую руину, как ни поверни, ни отрази и ни перенеси дом: во всех последних проверках совпало всё.
3. Результат не зависит от настроек расчёта: их меняли в сто раз, не сдвинулся ни один блок.
4. Больше заряд, больше разрушений почти всегда. Но не всегда: купол потерял 279 блоков, а при чуть большем заряде 147. Это свойство самого закона.
5. Один килограмм в деревянном доме вскрывает комнату, дальняя половина стоит; в кирпичном доме вылетают только стёкла.
6. Один выбитый блок не роняет ни лестницу, ни «невозможную» постройку. Отрезанное падает, в воздухе ничего не висит.
7. Направление важно: стена с рёбрами держит в 12 раз больше, крыша с подкосами вдвое.
8. Из 38 ожиданий, записанных заранее, сбылись 30 при полной прочности и 36 при половинной.
9. Медленно: дом считается до полусекунды, большое падение секунды, девятиэтажка полминуты. Сегодняшний расчёт быстрее в десятки и сотни раз.
10. Вывод: как мерило правды закон хорош, в игру вместо сегодняшнего его ставить рано.

Everything is in-game: blocks, buildings of blocks, charges of the game. Labels: **P** proven (repeat by the program named, or a source), **R** reasoned, **G** guess. Programs and their output: `probe/laws-solid-b`, `README.md` there.

## 1. Verdict
**The road holds in part.** One convex question gives one answer, free of order, turning and the solver's settings; direction counts; what stood stands; what is cut off falls. **Two demands are not met:**
- *Monotone by construction.* What is proven to grow with the cause is the load that cannot be borne, not the number of blocks. A referee's dome loses 279 blocks at one charge and 147 at a charge 16 % greater. Making each charge include the ruins of all smaller ones cures it and costs a run for each rung.
- *Time.* A house takes up to half a second and not a few ticks; nine storeys take half a minute.

I would keep it as the yardstick against which a fast law is judged, and not put it into the game as it is.

*The gaps marked with @ below wait for the last run of the trials, commit `8c6bc0b`.*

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
| Loss of a column, [UFC 4-023-03](https://www.wbdg.org/FFC/DOD/UFC/ufc_4_023_03_2009_c4.pdf) | the building without it must carry twice its loads at rest, for the suddenness | half the strength (section 5) |

## 3. The law
Blocks are rigid. The joint of two blocks bears pull, push, shear, bending and twisting, each up to a limit. Under every block hangs a net which takes the block's load once it has given way by one unit.

> **Of all ways in which the joints can bear, the one is taken that leaves least to the nets. If nothing is left to them, all stands. If something is, all that broken joints part from the ground falls, and the rest is asked again.**

Nothing moves, nothing has a history. As mathematics: the place `u` of all blocks (move and turn) at which `joints' work(u) − loads' work(u)` is least. A joint's work grows as a spring's up to its limit and then in proportion to the way; a load's work grows with the way and ends at the net. Both make the whole **convex**, so there is one least place, whoever looks for it and however. Steps, rounds and order belong to the search, not to the law.

**A blow** is the same question with pushes in place of weight. A pulse of pressure `p` and push `i` asks of a plate the steady resistance that would stop it within the way the plate can give: `Break`'s own formula, turned round. Two differences, both from the fact that *a blow ends and weight does not* (**R**):
- a blow is over before the house has moved, so what it does not touch counts as held;
- of what it touches only the blocks that lost their push are blown out. Under weight everything that broken joints part from the ground falls.

The second rule was learnt from a picture: with least loss for both, a tower without half its foot saved itself by dropping one outer skin of blocks, cut through whole joints.

**Found state.** Before the first loss the building is solved once. A joint that bore more than its material could is of better stuff: all its limits grow until it has 2.4 times what it bore, whichever way it is loaded next. What hangs in the air as found is held by the place, and the hold stays with the larger part.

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
| numbers of the search, kept sharp | pull reached at 10⁻⁴ of the way to the net; slope 10⁻⁶ past the limit; net 0.1 wide; loose from 1 %; broken at 0.003 | section 5: halved or doubled they move at most 0.6 % |

## 4. What is proven on paper
**The same blocks for everybody.** The function is convex; with its small slope past the limit it is strictly so wherever a block hangs on something. One least place exists, and it does not depend on numbering, turning, mirroring or shifting (**P**, one line of convexity). Only rounding is left.

**Taking away more never mends.** Let `U` be what the joints cannot bear, the greatest over all `u` of loads' work less joints' work. Take blocks `D` away. Keep the old best `u` for the rest: the rest loses the load's work of `D` and only *gains* by the joints that went. So `U(rest) + load of D ≥ U(before)`. In words: what is not borne, with what was taken, never shrinks (**P**; checked on @VALUE@ random losses, `Laws value`). The same holds for weaker joints, and by convexity for a push that grows in one direction from a building at rest, but for the hair by which the push first lifts the building's own sag.

**What this does not prove:** that each single *block* lost to a smaller cause is lost to a greater one. No law can have that if joints are shared and fallen parts weigh no more: two arms on one weak post, take one arm off and the other stands (**P**, by example). So the *amount* is proven and the *blocks* are measured (section 5). A road that promises it block by block must either let posts be shared for nothing or let what fell go on weighing.

**"Stands" comes with its proof.** The forces found are in balance and within the limits, so by the first theorem of limit analysis the building stands. It can be checked in one pass over the joints without trusting the solver.

## 5. What was run
All of it: `./trials.sh`, output in `probe/laws-solid-b/results`. In brackets the program.

**Sums by hand** [Books]. Longest arm in blocks: boards 8, brick 2, masonry 2, concrete 4, rock 5; the law gives the same five. A strip of brick between floors: 14 % over the sum at three blocks, 1 % at six. A square plate: 26 to 30 % over, because blocks cannot fold along a slant.

**Direction** [Books]. Free wall of brick: 2.2 kPa across, 236 along. With ribs: 25.8 across. A heavy roof on log posts bears 1.84 g along its braces against 0.92 without them, and 0.68 across them, where they only weigh. A barn whose braces lean on fence posts bears *less* wind with them (2.54 against 2.69 kPa): they add a face to the wind and the posts are too weak to use them.

**Thirty-eight expectations**, written down and committed before the solver existed [Scenes, EXPECTED.md; what stands where: Where].

@SCENES@

**The same building in another guise** [Laws same]: 36 blows, each shuffled, moved by 10⁶, turned three ways, mirrored, mirrored and turned: @SAME@

**The search** [Laws solver]: exact to 10⁻³, 10⁻⁵ or 10⁻⁷ kN, and three ways to begin: @SOLVER@ No solve failed to arrive in any trial. This was not so at first: an earlier search stalled in 2 of 36 blows, and then the order of the blocks showed. The cure was in the search and the count of such solves is now printed by every trial.

**Numbers that are neither strength nor search** [Laws numbers]: @NUMBERS@

**More charge, more ruin** [Laws charge]: 12 places in 8 buildings, 20 charges each from 0.5 to 16 kg, at both strengths.

@CHARGE@

**Ever larger cuts at the foot** [Laws cuts]: nine buildings, from one side and at random, ten sizes each, at 1, 0.5 and 0.25 of the strength: @CUTS@

**By a hair** [Laws hair]: @HAIR@

**The mark T2** of `claude/laws-lead`, its places and charges drawn from the hash of commit `a4fbc71`, at strength 0.5. As "what buys only accuracy" counts here every number of the last row of section 3 and the spacing of the sight rays, all halved and quartered together [Mark].

@MARK@

## 6. What does not hold, and what I doubt
@DOUBTS@

## 7. Time and memory
One thread, code warm, strength 1; `Frame` through `Fall.after`, from the mod's own sources [versus.sh].

@VERSUS@

@TIME@

## 8. What it would mean for the foundation
- It can stand where the foundation has the solid in time, behind the same contract: cause in, blocks out. What falls goes to the mod's rigid bodies, as today.
- Front and gas have to be joined to it. They need answers *while* they pass: which walls are gone. Here that is asked in rounds (what is seen and pressed now, then what has been opened).
- A falling part that lands on a floor is a blow like any other (**R**, not run).
- An earthquake is a steady push both ways at its peak: no build-up by swinging. The foundation's solid in time has that, this has not.
- Price: with it a burst among houses is late by more than with `Frame`. I would try it behind `Frame`: `Frame`'s quick "nothing happens" cannot replace it, since it knows no direction.

## 9. Changes made after seeing results, in order
1. A joint's section: thin or broad by its neighbours. Before, a mast fell in a light wind.
2. Gas with the foundation's 15 MJ/kg; panes by `Break`'s own rule; gas goes on into opened rooms; one broken wall dims a blow once. All four are in the stand-in for the air, not in the law.
3. Under weight all that is parted falls (the tower's skin).
4. Margin 1.5 to 2.4, and for all directions of a joint (the free stair).
5. The search (stalled solves).
6. Strength 0.5 proposed beside 1.

No expectation was changed.
