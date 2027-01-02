# The solid, road C: reach, rubble, joints and foot

> **State: as its author left it on 1 January 2027, before the lead mended the law** (joints as one flow, whole numbers, a foot's edge on both ends). The law that stands is described in [foundation.md](foundation.md), section 6. Three numbers below are of the older law and no longer hold: masts 1, 2, 3 logs thick go over at 31 m/s each and not at 31, 68, 136; the braced shed bears 0.80 g and not 1.16 or 4.4; the twenty-fold table of section 4 has other misses. Weak spot 9 of the ten lines (a tower hung on a cottage by a stack of hay) is mended.

**Десять строк для Артёма**

1. Упадёт ли блок, решают четыре вопроса: далеко ли он от опоры, что на него свалилось, выдержат ли его соседи, если он на них висит, и держит ли низ дома вес и толчок сбоку.
2. Один и тот же взрыв всегда даёт одни и те же руины, как дом ни поверни, ни отрази и ни сдвинь: 5566 проверок, ни одного отличия.
3. Один TNT весом 1 кг открывает комнату деревянного дома, вторая половина стоит. 19 кг в комнате кладут дом почти весь, и деревянный, и кирпичный.
4. Один выбитый блок в обычном доме почти ничего не роняет. Если он был единственной опорой, падает то, что на нём стояло.
5. Мост без одной опоры теряет два пролёта, остальные стоят. Башня, подрубленная с одной стороны, стоит, подрубленная почти вся падает целиком.
6. Раскосы, рёбра и стены вдоль толчка работают: каркас с раскосами держит тряску в три с половиной раза сильнее.
7. Это быстро: дом считается за 1–7 тысячных секунды, девятиэтажка за 20, быстрее сегодняшнего закона, чаще всего в 2–4 раза.
8. Слабое место: иногда заряд побольше ломает меньше, потому что перекошенный остаток уже снесён и валиться нечему. Заметно это у 15 мест из 136.
9. Второе слабое место: закон складывает все опоры разом, даже далёкие. Поэтому башня, у которой из низа остался один стог сена, может висеть на соседнем домике, а мельница падает от одного блока. Тряску дома держат крепче, чем ждёшь, а падают целиком.
10. Закон говорит только, что упадёт. Полёт кусков, пыль и звук остаются сегодняшними. В самой игре он ещё не запускался.

Everything here is in-game: buildings of blocks, the game's TNT. **PROVEN**: run `probe/laws-solid-c/run.sh <Name>`, output in `results/`. **REASONED**: an argument or a source. **GUESS**: a number chosen here.

## 1. Verdict

The road holds as a law of **what falls**. It has no time step, no rounds and no tolerance, so the fault that sank the foundation's solid cannot occur: there is nothing to refine. It pays in depth: it knows no cracks, no swaying and no order of collapse.

**Where it is still wrong:** joints and feet are added up over a whole connected part, so a strong hold far from the load hides an overload, and losing it unmasks one. That gives absurd leftovers and absurd falls in some buildings (section 11, 1). The road is worth going on with; it is not finished.

| Asked | Got | |
|---|---|---|
| 1. same input, same blocks | 242 events, each laid in 23 other ways and shuffled: 5566 runs, 0 differ; shifts by 10⁷ and two threads by the examiner, 0 of 4718 | PROVEN `Same`; the examiner's buildings `Again`, 1673 runs, 0 |
| 2. nothing hangs on a solver; more charge is not less; no hair | no solver; a hundredth more charge moves under 0.35 % of the building at nine charges in ten, but up to 45.7 % at a single one; more charge loses over 2 % less at 15 of 136 places, worst 21 % of a house | PROVEN `Charges`; **partly met** |
| 3. direction | table in section 5 | PROVEN `Ways` |
| 4. what stood stands | 36 buildings of the examiner's: nothing falls untouched; section 6 for one mined block | PROVEN `Examiner`, `Again`, `Mined` |
| 5. expectations | 47 of 50 | PROVEN `Run`; section 4 |
| 6. time | 0.4 to 7 ms a house, 16 to 19 ms for 8532 blocks; section 7 | PROVEN `Against`, `City` |

## 2. How others decide it

| Who | Rule | What it costs them | |
|---|---|---|---|
| [Valheim](https://gamever.io/knowledge-base/why-your-valheim-build-collapsed-stability-support-and-the-numbers-behind-it) | support runs out with distance from the ground, sideways faster than upwards, by material | no weight: any mass hangs on one beam | excerpt |
| [7 Days to Die](https://7daystodie.fandom.com/wiki/Max_Load) | what hangs sideways may weigh so much for each face | no lever, no push | excerpt |
| [Teardown](https://www.pcgamer.com/au/teardown-review/) | falls only what is cut off | a house stands on one voxel | excerpt |
| [NVIDIA Blast](https://nvidia-omniverse.github.io/PhysX/blast/docs/api/extensions/ext_stress.html) | forces in every joint by rounds, 25 a frame by default, graph merged for speed | the answer hangs on the rounds | excerpt |
| [Red Faction: Guerrilla](https://www.redfactionwiki.com/wiki/GeoMod_2.0) | stress in pre-broken buildings | no description of the sum found | excerpt |
| today's `Frame` | load by rounds, reach, balance | near its limits as Blast | read |
| alternate path method ([UFC 4-023-03](https://www.wbdg.org/FFC/DOD/UFC/ufc_4_023_03_2009_c4.pdf)) | take a support away, ask whether the rest bridges the gap | static, by element | title and summary read |
| limit analysis ([Heyman's theorem and where it fails](https://epito.bme.hu/sites/default/files/page/Manuscript_Bagi_SafeTheorem_website.pdf)) | it stands if some way to carry the load exists, whatever the real one is | needs a program of its own | excerpt |
| handbooks | a storey as a beam's end: weight, moment, shear; a rigid floor shares the push | whole storeys at once | REASONED |

So: Valheim's distance, 7 Days to Die's weight on joints, the handbook's storey. All three are sums without rounds.

## 3. The law

`java/Stand.java`, about 900 lines with comments. Everything added up is a whole number, and all that must go at one look goes together. So neither order nor turn can matter.

1. **Reach.** Up and down is free, sideways costs by material and by the height of the run (`Frame`'s formula and number, unchanged). Farther than one reach, and by half a reach farther than it stood: it falls. What was held from two opposite sides and now is from one has half a reach. Two sides count while both ways together are two reaches or about what they were: a beam on two holds bears in its middle what one sticking out half as far bears at its hold, qL²/8 = q(L/2)²/2 (REASONED).
2. **Rubble.** What fell lands in its column on what stands. A floor with room under it breaks if the blow is more than its plate takes (`Break`).
3. **Joints.** What goes down nowhere by itself hangs on its joints. If it weighs more than they bear together, it falls.
4. **Foot.** At every height, what hangs together above stands on its foot: weight holds it down, material holds it together. If its weight lies too far out, a push tips it or folds its posts, all above goes. Posts fold by their free height, walls along the push bear by their length squared, a slant of three blocks or more, with air beside it and joined at both ends, bears by its section.

**A plate under a blow** is judged by `Break`, once, as built. It passes on to the building what it bore until it broke, so its push does not grow with the charge; the blow meets the building whole.

**What stood stands.** Joints and feet fail only past their material *and* past 2.4 times what they bore as found (`Frame`'s margin); everything has stood in a wind of 20 m/s (GUESS).

**One end** (PROVEN `Order`, REASONED). Losing blocks only lengthens ways and only puts more rubble on a floor, so reach and rubble end in the same place by any order: 2000 random holes, none differs, nor with joints and foot. Who loses more keeps nothing that who loses less has lost; 2 exceptions of 2000, for blocks taken away are no rubble. For joints and foot that is **not** so (13 of 2000, 100 blocks): less weight above can spare them.

**Numbers of ours**, all GUESS: brick 5 MPa pressed and the rest by `Hold.crush`; a tenth of that shorn; brick and stone pulled by a tenth of `Break`'s bending strength; wind on both sides 1.3; rock overhead holds from `pull` 2. None was changed after the first run. What was changed were rules: section 8.

## 4. The buildings

Expectations were committed before the law existed (commit e236a2d). First run 41 of 50 (`results/first.txt`), now 47 (`results/run.txt`). The three misses are left as misses:

| Case | Expected | Got | Who is wrong |
|---|---|---|---|
| wood, 1 kg 3 m outside | at least 0.5 % | 2 panes, 0.2 % | the guess |
| brick wall alone, 3 kPa for 0.1 s | goes over | stands; goes at 3.09 kPa | the guess, by 3 % |
| shed on four posts, 0.6 g | falls | stands; goes at 1.16 g | open: log posts may be too strong |

Two cases pass by their numbers and **miss their words**: at twelve storeys of panels the corner over the lost walls stays (Ronan Point's fell: its joints were weak, ours are whole concrete); the braced shed at 0.6 g says nothing, as the bare one stands too.

| Some of them | Lost |
|---|---|
| two storeys, 1 kg in the left room: wood, brick, stone | left half 39, 5, 21 %; right half 3, 0, 3 % |
| the same, 19 kg: wood, brick | 94 %, 100 % |
| five storeys, one inner post; three edge posts; all but two | none; the strip over them; all |
| tower, one side cut; five sevenths cut | none; all |
| bridge without a pier | both its spans, no other |
| nine storeys, 19 kg in a corner flat | 261 of 8532 (today's `Frame` on the same hole: 2235) |

## 5. Direction (`results/ways.txt`)

| Goes at | Weak way | Strong way |
|---|---|---|
| brick wall 13 × 5, push of 0.1 s: bare, with ribs | 3.1 kPa | 47 kPa |
| the same wall, push of 1 s: across, on its end | 0.6 kPa | 400 kPa |
| the same push for 1, 0.1, 0.01 s | 0.6, 3.1 kPa | 29 kPa |
| five storeys on posts: bare, with slants along the shake | 0.15 g | 0.51 g |
| those slants, shaken across them | 0.17 g | |
| shed: bare, braced | 1.16 g | 4.4 g |
| log mast 20 high: 1, 2, 4 wide | 31 m/s | 68, 136 m/s |

A heavy deck on four posts (the examiner's, `results/examiner-braces.txt`): bare 0.07 g, knee braces 0.18, steep 0.34, full slant 1.25. **A K-brace gives almost nothing, 0.09, and a slant with one joggle nothing:** wrong, not mended.

A shake is a push that stays; how often and how long it shakes does not count, nor the building's own swing.

## 6. One mined block

Seventeen of the author's buildings, every block (every fifth of the largest two): at most 7 blocks follow, 44 of 1980 for a corner post; but for the plate on its post. In `results/examiner.txt`: ordinary houses at most 8. More goes where one sees why: a column of a colonnade (13 %), a log of a greenhouse (14 %), the post of a spiral stair, the bridge between two floating slabs (48 %), a windmill (58 %): its upper ring of 66 t stands on a floor of planks beside the lower ring, and the one stack of stone that carried it was mined; the planks then get 2.8 times what they bear. A player sees a mill fall from one block, and will call it wrong.

A free stair 16 high, which lost 89 of 96 blocks to one in the third judgement, loses 1 more at most.

## 7. Time and memory, one thread

| | This law | Today's `Frame` |
|---|---|---|
| houses, 87 to 1980 blocks | 0.4 to 7 ms, under 2 MB | 0.5 to 19 ms, under 2 MB |
| nine storeys, 8532 blocks | 16 to 19 ms, 5 MB | 30 to 91 ms, 5 MB |
| dense town, 94,000 to 163,000 blocks looked at (`Frame`: 120,000) | 0.35 to 0.61 s, 52 to 101 MB | 0.5 to 1.0 s |
| the whole town, 554,494 blocks | 3.3 to 4.5 s, 350 MB | looks at 120,000 at most |

`Frame` is timed from its look to its rest; it also hands out pieces as they come. Half of this law's time is "as found", which can be worked ahead. In four events of the town, up to 13,135 blocks lost, a look that ends 16 or 32 blocks from the hole gave the same blocks as the whole town. A great city therefore goes block by block in the background.

## 8. What the trials killed on the way

Each was a wrong rule, not a number: a side that did not count how long the span is; a hold "on both sides" that lay straight ahead; x judged before z (24 of 5566 differed); a broken plate that stopped pushing; rubble that did not land on the next floor; a slant as strong across as along. Corner posts that outlived 19 kg were the stand-in's fault.

A fresh examiner then refuted the version so mended, and was right: lamps, fences and chains fell by themselves; a tower of 243 t without a foot hung on a hut of 8 t; a platform cut from a rock roof stayed in the air; only full-height braces counted; a shake from the other side was misread. Mended; question 3, the joints, is from there. In a second pass the examiner found that a torch under the tower held it again, that a filled pier counted as a brace, and the sum over far joints: the first two are mended, the third is not.

## 9. The mark T2

`Mark`, a rehearsal by [`mark-t2.md` on `claude/laws-lead`]: our own buildings, drawn places, 28 sweeps. **It would not be passed.**

| | Line | Got |
|---|---|---|
| F3, F4 half and quarter of the step | 3 %, 2 % | 0: there is no step. Not refined, a flaw by its own rule: the blast's ways go by blocks |
| F5 roughness T | ≤ 3 | 0.41 in the blasts (1.26 on an earlier draw) |
| F6 steps back | ≤ 2 rows over 10 % | 0 rows, greatest 69 of 842 |
| F7 live scenes | 12 of 16 blasts, 6 of 8 others | **9 and 3: failed.** The flats lose too little; a third of a wall mined fells no house at half the strength |
| proportion | median gap ≤ 0.6 | **0.68: a flaw** |
| old mark, 1 % of charge | 3 % of the lost | up to 48 % at a single charge |

## 10. Front and gas

`Blast.java` is a stand-in: the front by the shortest way through air, the gas by today's `Room.pressure`, each plate judged by either, **never their sum and not "the greater at each moment"**; the lead's advance with its suction was not used. Every charge above hangs on it. It takes no crater, and does not lead gas on through walls that broke.

## 11. Open, worst first

1. **Joints and feet are summed over a whole part,** near and far alike. A stone tower 26 high whose foot is gone but for one stack of hay stays up by the cottage it touches (`Again2`); of two brick houses with one wall between them, 236 t hang off that wall at four storeys, and at eight both houses fall whole; a windmill loses 193 of 330 blocks to one mined block. The cure to try next: ask joints and feet by what lies near them, a reach wide, and not by the whole.
2. **All or nothing at one blow.** Above a failed foot everything goes. For a tower that is real; a large house under a shake would in truth lose a part.
3. **More charge, less ruin** at 15 of 136 places. Summing the ruins of all smaller charges would end it by force, and was not done: it would bring a step back.
4. **Houses too strong in a shake** (brick 1.0 g, wood 2.3 g), and too strong near the edge in `Mark`. The table of strengths is for a judge with real cases; it was not touched.
5. **Scraps of walls** one block wide still hold a storey: the examiner's brick house keeps 306 blocks on a corner post and a piece of back wall.
6. K-braces and joggled slants; planks that may be too weak as joints (the windmill); cracks and weakened blocks (`Break.strain`, heat), which the law does not read yet.
7. **Not run in the game,** nor on players' maps; rooms, slabs and partial blocks count as whole ones.
8. Which way a part falls and what it hits beside it stays with `run/Collapse`; rubble here goes straight down.

**For the owner:** the weight of a TNT block. The law keeps its order over 1 to 19 kg; at 1 kg one block opens a room, at 19 kg it levels the house.

## 12. To run it

`probe/laws-solid-c/run.sh Run` (Java 21). `JARS` is a folder with fastutil 8.5.12 and jetbrains annotations 24.1.0, `build/jars` if not said; `BUILT=1` skips compiling. The door for comparison is `ua.zentix.destruction.law.Door.lost(...)`: safe from several threads, `fine` changes nothing, `g` is a push that stays. A house takes 1 to 11 ms, nine storeys about 20.
