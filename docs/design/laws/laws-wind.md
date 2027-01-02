# Wind, shakes and small houses by the same law as bursts

**Given to the law: seven rules,** each one commit of `probe/laws-solid-c` on 1ea80667f (#1754, goes on from #1712): 7d3360e wind by faces, 187a669 mortar shorn by its load, 008ce57 a shake has beat and length, 1fa53d3 mortar needs two holds, eee6838 a plate goes on over a step, cd778e0 a wall is tied to its ground, 6ba5142 what swings slowly is pushed less. **Kept back: two** (3 and 9), for trial T2 or a house does not hold with them. They and the switches `OFF=n` live on in `probe/laws-wind`.

**Пять строк для Артёма**

1. Ветер теперь берёт дом по частям, как в жизни: у деревянного дома сначала улетают доски с края крыши, потом вся крыша, и только потом валятся стены. Но маленькая хижина ещё опрокидывается целиком, вместе с крышей.
2. Если ветер дует час или налетает сто раз, дом от этого понемногу не рассыпается: что выдержало один порыв, то и стоит.
3. Землетрясение теперь различает короткую дрожь и долгую качку, и кирпичный дом с бетонными полами падает примерно как настоящий, а не стоит до последнего.
4. Взрыв в маленькой хижине всё ещё оставляет «клетку» из углов. Правило против этого есть, но с ним большой кирпичный дом падает целиком от среднего заряда и стоит при большом, поэтому я его не отдал.
5. Плохо пока вот что: с тяжёлых каменных домов крышу срывает слишком поздно, очень высокая тонкая труба падает от слабоватой тряски, а низкий заборчик, приставленный к деревянному дому, делает его крепче, чем должен.

Everything here is a building of blocks in the game; nothing of it ran in the game. `mod/` is untouched. Marks: **P** measured here, **S** read in a source's summary or table, **R** reasoned, **G** guessed.

## What speaks against it, first

0. **The hut of 3 x 3 keeps its cage** (**P**): 43 of 71 from 1 kg on, as before. The rule that cures it, 9, takes a brick house whole with 10 to 15 kg and not with 19, so it is kept back.
1. **The roof of a heavy house holds too long** (**P**). Board roofs on brick and stone first go at 62 to 90 m/s where 45 to 60 is usual (**R**, EF scale for wooden houses). Panes that flying things break, and the sharp suction at a roof's corners (-1.8 and more in EN 1991-1-4), are not there.
2. **A brick chimney 28 high falls at 0.15 g** (tower 38 high 0.20; before rule 10 they fell at 0.13 and 0.14). Asked for were 0.17 to 0.3. A single log pole 40 high now stands more than one 20 high, 0.50 g against 0.34.
3. **A garden wall one block high that touches a wooden house makes it stronger,** 69 to 90 m/s (the examiner's case): what hangs together has one foot, and the wall lends it its lever. That is the foot's law and is older than this work; I have no cure.
4. Rule 5 takes back a sentence of the foundation ("what stands on soil is not pulled back by it").

## The rules

In the order they are given, each on top of those before it (**P**, law of 1ea80667f; `Turned 4000` 0 otherwise and the twenty 28 of 28 in every row):

| | #1699, of 49 | its second sitting, of 15 | comes in | goes out |
|---|---|---|---|---|
| the law before | 37 | 10 | | |
| 1 wind by faces | 37 | 9 | 23a | 19a, 23b' |
| 8 mortar is shorn by its load | 37 | 9 | limits of shakes move | |
| 7 a shake has beat and length | 38 | 9 | 23c | |
| 2 mortar needs two holds | 38 | 10 | 21b' | |
| 4 a plate goes on over a step | 39 | 10 | 19a | |
| 5 a wall is tied to its ground | 41 | 11 | 19b, 21a, 19b' | |
| 10 what swings slowly is pushed less | 41 | 11 | towers fall at 0.20 g, not 0.14 | |
| *kept back:* 9 a wall leans on its corners | 41 | 11 | the hut of boards goes whole | a brick house, see below |
| *kept back:* 3 boards lie on their edges | 43 | 10 | 7b, 17c | 19b' |

Each rule alone and each left out, with 3 and 9 in, on the law of `cdd7334`: `results/each.txt`. One of 113 plans as found loses something, a plate of 11 x 11 on one post, in a shake of 0.03 g; untouched and in 20 m/s none does, nor did 600 drawn buildings.

The rules in words:
- **1. Wind by faces** (`Airs`, `Stand.wind`). Every cell of air beside a building has one pressure, as a share of half the density times speed squared: before a wall +0.8; close behind anything -0.5; along a face -0.7, in its first two blocks -1.2 (**S**, EN 1991-1-4 tables 7.1 and 7.2). In a room as much comes in as goes out by its openings; a shut one breathes by its seams. Then the three questions of a burst: does a plate bend, does the lift find enough weight and ties, does a foot tip or fold, the air's own weight on roofs counted in. **The gust rises:** the weakest gives first, is gone, and the air is worked anew. A tie bears 4 kN a metre in boards (two toe nails bear 1.52 kN a rafter, [tests on old houses](https://ascelibrary.com/doi/10.1061/41016%28314%29132), **S**; the number itself **G**).
- **2. Mortar needs two holds.** What is mortared bears by its arch between two holds; held on one side it has a tenth of that, the number the joints use already, and its weight.
- **3. Boards lie on their edges** and do not bend over them: 8 in place of 16 in the strip's formula. **Kept back:** it stands a wooden house on a knife's edge (at [11, 0, 4] 215 to 238 blocks are pushed out at any step, and whether the rest topples hangs on a few), and T2's quarter step is then 3.7 % for 2.
- **4. A plate goes on over a step.** A roof of stairs is one plate from eaves to ridge, held where it is folded; what sticks out past the gable hangs on the strip beside it.
- **5. A wall is tied to its ground** by what a footing weighs, 6 kN a metre (**G**), or by its own joint if that is less. Without it a wooden house goes over whole at 30 to 49 m/s before its roof can leave; for stone it is nothing beside the weight. Listed and unlisted soil alike.
- **7. A shake has strength, beat and length.** What bears the push moves nowhere, however often. What does not moves a little with every swing ([Newmark's sliding block](https://en.wikipedia.org/wiki/Newmark%27s_sliding_block), **R**) and goes when that adds up. It grows like a gust, asks plates too, and the building's own swing adds a half (**G**: 1.3 to 2 give the same cases; EN 1998-1 has 2.5 over 1.5 to 2, **R**). Unsaid: twice a second for 10 s.
- **8. Mortar is shorn by what holds it and by what lies on it:** its pull plus 0.4 of the load (EN 1996-1-1, 3.6.2, **R**), in place of a tenth of its crushing. This was why brick with concrete floors stood 1 g.
- **9. A wall that goes has leaned on what holds it** with all it can bear itself and no more; a corner gets that from both walls at once. **Kept back.** The hut of boards then goes whole at 1 kg, and the brick house of two storeys with 9.8 to 14.6 kg at [7, 0, 5] goes whole too (508 of 510, without the rule 130) but at 19 kg loses 207. I tried three forms: the blast itself handed on, what the wall can bear, and that whatever the sum of pushes on its two sides; all do this. Not found why; by my reading the corners go, the one foot tips, and with a greater charge less is left above to tip. That is the foot's all or nothing, and the place to look.
- **10. What swings slower than the ground is pushed less.** A building swings once in 0.05 s times its height to three quarters, and past half a second it adds the less of its own (EN 1998-1, **R**); the ground's own push is left to it. All up to 21 blocks high is as it was. Height is that of its weight, so a fence post on the roof or a ladder in the cellar changes nothing.

Number 6 is missing: I tried to trust the "usual wind of 20 m/s" without its margin of 2.4. It brought 21b' in and threw the tree of 20a down, so it is left out.

**To the language:** `wind` needs nothing new. `ground` says strength and, by `over`, length; the beat needs one more word, which may come later, with two a second when unsaid.

## Against the mark

| | Result with the seven | |
|---|---|---|
| W1 | 19b, 19b' and 21b' in, 21a too; none of 19, 20, 21 goes out | met |
| W2 | roofs of boards mostly before walls, not on every side; the first boards of the cottage go at 27 and 29 m/s (line 35), the barn's at 37; the 7 x 7 hut and two sides of the judges' wood go over whole, roof on | **missed in part** |
| W3 | 0 in all: a hundred gusts more (the mark says a thousand), three times looked at anew, raised by 1 m/s | met, but for the count |
| W4 | 3 s and for ever the same; shorter takes less, but one step back (brick hall, 80 m/s, 0.1 and 0.2 s) | met but for that one |
| W5 | never less than its strongest gust from its own side; nothing under 20 m/s | met |
| W6, W7 | 0 in 1008 runs and 0 of 4000 drawn; 0 | met |
| S1 | all five stay; brick with concrete floors 0.50 to 0.62 g; wood stands 0.84 | met |
| S2 | 200 long shakes a hundredth under the limit take 0; longer takes no less but for a few blocks of the 6 x 5 stone house (149, then 118) | met but for that one |
| S3 | tower 0.20 g, **chimney 0.15**; nothing under 20 high moves | **missed** for the chimney |
| H1 | the hut of boards 43 of 71 from 1 to 8 kg (with rule 9: 71) | **missed** |
| H2 | 7a and 7c stay; **7b 1.2 % for 2, 17c 0 for 3, 17d 43 % for 60** | **missed** |
| A1 | **41 of 49** for 42, **11 of 15** for 12, 28 of 28; 100 of 110 for 99 | **missed by one and one** |
| P1, P2 | 1.1 s a side, 0.001 ms a tick; 0.7 s | met |

**Trial T2 with the seven** (places drawn by `1ea8066`, 1600 blasts, `results/t2-seven.txt`): half the step 0.6 % (3), a quarter 1.3 % (2), worst building 1.6 (6), roughness 0.3 (3), 2 rows of 24 back by a tenth (2 allowed), none by a quarter; turned, mirrored, shuffled, moved 0; mined and shaken step 0.0. **Passed.** In shakes the roughness is 3.5; the mark sets no line there, and it comes from one tower asked within a hundredth of the g at which it falls. At other places (`a2de302`) 0.8 and 0.2 %, one row back. With 9 as well 1.5 and 0.8 %, but 3 rows back and one by more than a quarter. With 3 and 9 on the law of `cdd7334` 2.2 and 3.7 %; without 3 1.1 and 0.8 %.

## Every miss that is left

| # | Got | Kind |
|---|---|---|
| 1 Ronan Point | 0 % | unfair question: loose plates are one block here |
| 5c stone beam over 4 | falls | wrong number: stone's reach x 1.25, known since #1699 |
| 6' the same, as heat let go | its house 43 % for 60, neighbours 3 % for 10 | the law before has it out too |
| 6 Heysham | its house in band, neighbours 1.6 % for 10 | wrong law, not ours: nothing throws weight sideways |
| 8b stone house at 0.629 g | 69 % for at most 50 | unfair question: it now falls at 0.45 g, between the two strengths that are known |
| 7b boards at 13 kPa | 1.2 % for 2 | wrong number: boards bend as if built in at both ends; rule 3, kept back |
| 17c and 17d, at 0.1 and 0.05 s | 0 % for 3; 43 and 24 % for 60 | the same number for 17c; the wave's length is a guess |
| 23b, 23b' thick posts | 1.54 times for 2; 3.48 for 3.5 | unfair question: a mast that by hand falls in 5 m/s is held to 20 by the promise that what stands has stood; and a hair |

Small houses that still lose less than their authors expected, 1 kg inside: brick cabin 5.8 % for 20, small stone house 7.9 % for 30, the barn of road a nothing for 5, with 4 kg 13 % for 30. A brick hut with a concrete roof loses nothing at 1 kg: by this law brick between two floors bears 30 kPa. That is the strength table's to say (step 0a).

## Price

Three workers, 250 houses of twelve kinds, 137,000 blocks (`results/price.txt`), four cores of a cloud machine: what each bears from one side 1.1 s, kept until its blocks change; then a day of wind costs 0.001 ms a tick, for only a number is compared. All sixteen sides 18 s, to be spread over minutes. A storm of 60 m/s that comes at once 1.4 s for 20,000 lost blocks. A shake of 0.8 g on all at once 0.7 s for 68,000.

## What a fresh examiner broke

He was not told what I thought of it. Repaired and run again on his own random buildings: a 3 s gust stronger than another took nothing (a sign); glass roofs as found lost blocks at 20 m/s (now 0 of 600 buildings); quarter turns changed the ruin by up to 394 blocks (now 0 in 254 buildings in wind and shakes, 35 in bursts, and 0 of 4000 by the lead's `Turned`); glass shaken along its own wall broke by the wall's weight; a log 40 m upwind sheltered a house (now three times its size). Two faults are in the law as it is, too: `prove` never ends on a listed block that bears nothing, such as one `UNKNOWN` on the ground; and a run of mixed stuff bears by the thickness of its first block, so its mirror image bears otherwise. Left as they are: points 1 and 3 at the head.

A second one attacked rules 9 and 10 (`attack/second`, `results/examiner-*.txt`). Repaired and run again on his cases: a crash where only a slice of a high building is listed; a push that went to the wrong block where a wall steps; a fence pole or a ladder that made a house stand twice the shake; a pole that stood the more the taller it was (now no more than half as much again). Known and left: a torch in the gap between two towers joins their feet (the foot's law, older); more charge can take less where a wall goes sooner and lets the gas out (older; seed 155: 522 at 0.5 kg, 465 at 1 kg). Of his 131 random houses 9 kept one to five blocks that fell without rule 9.


## Not run

Pressure in tunnels (T15) was left out, as agreed. Snow and wind together, wind on slopes and between houses of a street (each house stands alone in the wind), the low pressure in a tornado's middle, things that fly and break panes, houses finer than a block, a second machine, the game.

## The mark

Measured against the law of `b94c516` and the cases of #1699 (`751b38c`): 36 of 49, 10 of 15, 28 of 28. No band and no plan is touched.

| | What | Line |
|---|---|---|
| W1 | Real cases of wind | 19b, 19b' and 21b' come in; no case of 19, 20, 21 that is in goes out |
| W2 | What goes first, in six houses (cottage, hut, judges' wood, stone, brick with board floors, brick with concrete) | where the roof is of boards it loses something at a lower speed than any wall does; first loss of a wooden house between 35 and 60 m/s, half of it gone between 50 and 90 |
| W3 | Asked often | an hour of one wind, and a thousand gusts up to it and down again: the same blocks as one gust, 0 difference. Raised by 1 m/s at a time: within a tenth of the house of the same wind at once |
| W4 | Length of a gust | never less by a longer one; 3 s and an hour within 2 % of the house; 0.05 s takes less than 3 s in at least one house |
| W5 | A tornado passing by, wind turning through half a circle | at least what its strongest straight wind takes, and nothing falls where it is under 20 m/s |
| W6 | Turned, mirrored, listed in another order | 0 blocks |
| W7 | As found | every plan at hand in 20 m/s from eight sides, and untouched: 0 fall |
| S1 | Shakes | 8a, 8c, 9, 10, 11 stay in; brick with concrete floors loses a twentieth or more first between 0.3 and 0.8 g (1.0 now); wood stands 0.84 |
| S2 | Length and beat | one way of saying them; what bears a push bears it however often; above that more swings never take less |
| H1 | Hut of 3 x 3 inside | 80 % or more at 1 kg, never less by more charge (43 of 71 now) |
| H2 | Small houses | 7b, 17c and 17d in; 7a and 7c stay in |
| A1 | All together | 42 of 49, 12 of 15, 28 of 28; the other roads' 110 rows no fewer than now |
| P1 | 250 houses, wind all day | the first question for all of them within 2 s on three workers; afterwards, below what they are known to bear, under 0.1 ms a tick |
| P2 | 250 houses in one shake | 2 s on three workers |
| S3 (added 2 January, before its run) | Tall things in a shake: what swings slower than the ground is pushed less (EN 1998-1, own swing 0.05 H^(3/4) s, weaker as 0.5 s over it) | tower 38 high and chimney 28 high lose a twentieth first between 0.17 and 0.3 g (0.14, 0.13); nothing under 20 high moves; the real cases, the twenty and the 110 as before |
