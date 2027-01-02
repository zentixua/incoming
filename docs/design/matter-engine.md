# Matter engine: smoke, dust and haze as one moving gas

Status: built and in use for every strike, blast and fire, the nuclear cloud and the smoke of a burning city. The goals are the
agreement approved by Artem (https://claude.ai/artifact/8a7h2An1cXzjvkTBA58SSF); this document says how they are met.
Prototype of the solver outside the game: `tools/matter_lab`.

## 1. The idea
Smoke has the shapes of the air that carries it. So the engine moves the air, not the shapes: it solves the flow of the
gas around the matter (heat rises, pressure pushes it round blocks, wind carries it), and the matter goes where the gas
goes. A cap, a column rooted in the ground, billows, dust flowing round a house and into a pit are results. Nothing in the
engine draws a cap or a stem.

A source (weapon, fire, blast wave) only puts matter, heat, gas and momentum somewhere for some time.

## 2. Why this method
| Method | What it gave | Verdict |
|---|---|---|
| Closed-form shapes (3.15.2) | parts with seams; cost grows with overlapping clouds; walls only as a mask | the shapes are the problem |
| Puffs moved by a prescribed vortex (#964) | stacked balls, narrow waist, flat dust disc; blocks unknown | every missing feature needs one more rule |
| Matter in cells moved by a prescribed flow (#963, #965) | no soap; but piles ×3.6-18 at walls, 7-9 sub-steps in a raid, wrong after a fast catch-up | the flow does not know pressure; explicit transport is bound by the fastest cell |
| **Matter in cells moved by a solved flow** (chosen) | lab, section 8: cap, column, billows and flow round houses appear by themselves | the three failures above have direct causes, each removed below |

What removes each failure:
- **Walls.** Pressure makes the flow divergence-free against closed faces, so air goes round a wall and matter does not
  pile without bound.
- **Raid cost.** The transports take steps of a few cells, the number of cells has a hard budget, and the budget coarsens the
  cells, which lengthens what a step may cross. Only violent moments are cut into shorter steps.
- **Catch-up.** The first 90 s of a cloud, which decide its height, run for a late joiner as they ran live; the rest of its past runs on
  coarse cells, never in long steps on fine ones: the split transport is exact while
  the flow deforms a cell's air by less than itself in a step (measured: exact to CFL 2, ×9 wrong at CFL 20).
- **Soap at range** came from cells sized by the distance to the eye while the matter was small. Here the cell follows
  the matter's own scale; the eye may only coarsen it below what a pixel shows.

This is how the published real-time tools work: a grid gas solver on sparse blocks (Stam 1999; Fedkiw, Stam and Jensen
2001; NVIDIA Flow and Dunn, GDC 2015: sparse bricks with latency-resistant allocation), two-way nested grids as in weather
models (WRF), one lit ray march over the result (Hillaire 2015; Schneider, Nubis 2015-2023).

## 3. The state
World-aligned cells in bricks of 16³, kept only where matter or stirred air is. Levels:

| Level | 0 | 1 | 2 | 3 | 4 | 5 | 6 | 7 |
|---|---|---|---|---|---|---|---|---|
| Cell, m (across × up) | 0.5 | 1 | 2 | 4 | 8 | 16 × 8 | 32 × 8 | 64 × 16 |

Per cell: velocity on the three low faces; soot, fine dust, coarse dust as extinction (1/m); buoyancy (m/s²); pressure
kept between steps; openness of the faces and air share (blocks). Water mist and dust colour: section 6.

**Three levels more for a cloud kilometres high:** 128 × 32, 256 × 64 and 512 × 128 m (`MatterGrid.LEVELS`), in use only from the step in which an event
marked `Event.vast()` begins until the air is clean (`MatterGrid.deepen`: the bricks there are get parents at once). Without such an event the engine solves and
draws with the eight, to the same bit. With them matter is drawn to 48 km (`REACH`), else to 12; their cells stand on the first surfaces, never on blocks read;
the picture hears of the new levels as their pages come (`run.sh vast` checks that smoke in the air stays seen); lumps in cells over 80 m come from a tiling of 16 km (`detail.glsl` `BROAD`). The page window of a level is 32 bricks high: over 4 km from the eye the march finds
matter through the coarsest one, and the light of a node there asks the coarser bricks.

`Event.vast(body)` also names a round body of the cloud, a ball at each age (called again, one more): within 1.3 of its radius no cells are finer than the event says for
that radius (`MatterEngine.whole`; for the mushroom a tenth of it while it is a ball, a fifth once it has grown), wherever the eye is. With cells that follow the eye alone the cap of a mushroom held together from 1400 m and parted into
three or four towers from 700 m (lab and game); the lumps on it are of the picture's detail either way, and there are fewer bricks.
The other way round, `Event.thin` names upright columns that need finer cells than the eye's distance asks for (`MatterEngine.thin`; coarser again as bricks run short): a stem two cells wide is a chain of lumps with
holes between, and a young cap in cells of 64 m is a tenth wider than its law.

**One matter, nested levels.** Where level L exists, level L+1 exists too and holds its average (two-way nesting). So:
- every place has one truth, its finest level; the coarser copies are the same matter seen from further away;
- dropping a fine brick changes nothing: its average already lives on below it. Adding one splits the coarse cells
  conservatively, by the open share of each;
- a renderer reads one level per sample, never a sum of overlapping clouds: a hundred overlapping strikes cost what one
  dense cloud costs;
- two strikes in one place stir the same air.

**Which level.** A source asks for cells of about a tenth of its radius. A brick is dropped to the next level when its
matter has no structure left at its scale (measured difference from its average) or when its cell is under half a pixel.
Within about 48 m of the eye, matter among blocks is kept at 1 m so walls and doors hold where the player can see them.
When the budget is full, the bricks with the smallest value on screen coarsen first. The budget is a number of cells, so
the memory and the time of a step have a ceiling whatever the raid. The cells grow by a tenth a step, too slowly for a great burst, whose first step may ask for ten times the bricks there are: what was
asked first then had them all, and the fireball's smoke stood as a square in its middle. Such a step asks again in larger cells before it reads anything (`MatterEngine.fit`; check: `run.sh surge crowd=1`).
Its ground is the most of what the render thread has to do for it. Where a great burst is known to come (`Matter.expect` with its events, `Matter.plan`), the surfaces under the widest cells are asked for in flight (`GameBlocks.await`),
and the bricks of its first half second are made beforehand, by the same pieces that prepare any step and whatever smoke is in the air (`MatterEngine.look`; how: `.claude/rules/matter-time.md`): made in the burst's first step, some 300 at
once, they left the smoke up to .7 s behind. The burst's own steps find them there; what is not ready, or all of it for a burst nobody knew of, comes with those steps.

## 4. One step
All levels step together at 1/20 s: coarse levels hold few bricks, and one clock needs no repair of the flow between steps of
different length. What a strike puts into the air lives in real time however slow the game is, so a frame takes the steps that are due (at most three), and where they are late one step makes up for all of it: up to .4 s long (.25 where the frames share its works), as far as the fastest air crosses two of its cells (`Matter.longer`); it costs what a short one does. Only what a card too slow for it is over 1 s and a frame and a half late, or, while something young bursts, .3 s and a frame, is let go. A client that draws nothing goes on in its ticks, there and for ten seconds after (until something bursts in sight) in steps as long as they take where ordinary ones bring less (`Matter.covers`), and a gap in which not even a tick ran is crossed at once by a fixed number of long steps (`Matter.strides`), however long it was, or by as many as a slow card does in a second (`Matter.fewer`; none over 6 s, or smoke is made; with a burst in sight less than 10 s old all of them, for 3 s at most); one in which the wind takes everything farther than they reach, some kilometres, begins the clouds anew (`Matter.parts`). In the lab (`run.sh gap`: three oil fires and a burst's cloud) what is there after a gap of 5 to 60 s has the matter of an engine that ran through it within .3 %, its height within 7 %, its place and width within 6 %; after 180 s 3 %, 10 % and 3 %, in 58 steps instead of 1800 (`matter/gap.jpg`: after 10 and 180 s, left the one that ran). The cloud of a small nuclear burst (`kt=15`) after 5 s: all within 2 %. Cells through which the parts of a step over .4 s could not carry the gas, three a part, go before it and their parents take what they hold (`MatterEngine.widen`): left in the air they made 12 % of all smoke after a pause of 7 s in a raid, .15 % without them. Not in a great burst's air, which has its own rule: there its cloud stood a tenth lower. A step is halved in a room (`Matter.indoors`), and a moment whose gas or
speed would cross more than six of its own cells (none counted under .7 m) is cut into up to six parts.
The steps are twice as long once nothing seen is younger than 2 s (4 s while some air, a great burst's or a jet's, would need more parts than the step may have) and no front has still to pass the eye, and while no air in a brick with a roof in it needs more parts than the long step may have, whatever its age and whoever drives it, a fire too (`MatterEngine.rushes`; a great burst's air has its own count, `shared`): of 15 kt in such steps from second 6 on, dust and widths by
height at seconds 20 and 30 are within a few percent (measured in the lab with the step held), and from second 2 on its height at seconds 4 to 8 is within .5 % and the dust in the air the same (long steps from second 2 against from second 4); a step costs the same.

1. **Velocity along itself:** semi-Lagrangian with the MacCormack correction, clamped (Selle et al. 2008). Beside ground or a wall, a face where the air is faster than both
   before and behind it gets no correction: a jet does not close again behind an opening, so what the air gained on its way in is lost there (Borda and Carnot). With the correction it got
   that back, and a lasting draught between houses or hills went ever faster, by the square of its speed: 12 m/s a hundred seconds into a fire storm, 600 two minutes later.
2. **Matter and heat:** flux-form semi-Lagrangian, one axis at a time (Lin and Rood 1996), van Leer slopes, each pass
   dividing by the air mass left by the passes before it, so uniform matter stays uniform. A flux stops at a closed face. In bricks with a roof in them heat is kept as warmth instead ("Warmth belongs to the air", below).
   Total matter is exact at any step length, never negative. Rounding to half floats is stochastic, in every pass that adds to a cell (`grain`, `grown`): plain rounding lost
   2 % a second in the lab.
3. **Sources** add matter, heat, gas volume and momentum.
4. **Forces:** buoyancy of heat, weight of dust and of thrown grains (air full of grains falls as they do), stable air
   (the rise stops at its height), a slow return to the world wind (a minute), and the change of the wind's eddies (`Gusts`):
   twelve waves without divergence, 240 to 14 m long, by Kolmogorov's spectrum, carried by the wind (Kraichnan 1970; Fung et al. 1992), equal for
   players who saw the same first strike while the wind holds. Without them old heads and rings keep their shape for minutes. A cell takes the waves at least four cells long.
5. **Pressure:** the levels are the multigrid. Coarse first, each level starts from the pressure of the one above plus its own
   detail of the last step and relaxes it (red-black, neighbour bricks read each other in every half-sweep); closed faces have
   no flow, the outer edge takes the coarse level's pressure, of its cells with air only (read with the ground's, it drew a draught along the ground wherever a level ends). Every cell with an open face has a pressure, however little air it holds, also when a byte rounds that to none: without one, air
   went in by the face and came out nowhere, 3 m/s faster each second (`run.sh hills`). No brick skips it: haze over a ridge without pressure piles up
   ×15 in half a minute (measured), with it ×1.0.
6. **Leaving:** what falls lies down, the air lays the rest down, and what nobody sees goes into the haze: "The account of matter" below.

### The account of matter
Every source of matter comes into one account, by kind, and leaves it by three laws: **born = in the air + settled + dispersed**. Each term is counted on the card where it happens (`account.glsl`, by `adv_m.csh`, `stray.csh` (over the outer border), `src_m.csh`, `wave.csh`) and stands
in the `[matter]` line with what the account misses. A term can be split by cause by giving it more words. The laws are in `Leaving` and `leaving.glsl`, one set of numbers, and none asks for a cloud's age or for whose matter it is. What leaves in a time is a
closed function of that time and of what the cell holds, so two steps take what one of their sum takes (`LeavingTest`).
So they need not be asked at every step: each axis has them, with the mixing, about every .4 s for all the time since, and the rays from the eye are cast as rarely (`Shifts`), in different steps, as weather models call their slow physics (WRF: radiation every `radt` minutes, cumulus every `cudt`, the flow every few seconds; on the errors of such splitting Gross et al. 2018, Mon. Wea. Rev. 146, 3505). At every step they cost a card half as much again as the way of all
matter; what goes on at every step is the way with the air and the fall of coarse dust and grains.

- **Born** is what the sources gave to open air. A source whose place was refused a brick waits for the next step (`MatterEngine.placed`): given into no brick it was lost, a ninth to a quarter of an evening's smoke. `soot given=`, what was asked for, is more
  only where there is no air.
- **Settled.** Coarse dust and grains fall at their speeds. Fine dust is grains of 3, 15 and 40 µm; by Stokes' law with slip and drag they fall at .0007, .018 and .12 m/s, and take .71, .21 and .08 of the light. The large go first and what is left falls slower, so
  the speed follows the density, .0137 m/s fresh and .0007 at last: one number a cell for the sizes, as one-moment schemes of weather models have it (Kessler 1969). Beside separate sizes the settled share is less than .08 off within an hour. So settling
  alone never clears the air: seven tenths of what fine dust hides would hang for a day.
- **Laid down.** Beside its fall the moving air lays fine dust down at .002 m/s and soot at .001 (est.: no primary source was read for these two). In the open that is little within an hour.
- **Mixed.** The wind's eddies stir what is in cells wide enough to hold them, at least four to a wave. Those too small for the cells mix what is in them, by the variance of each one's motion times the time it lasts (Taylor 1921; `Gusts.mixes`), up to the top of the
  mixed air, 900 to 1500 m (est.). In cells of 64 m no eddy was left, and an evening's haze stayed as deep as it came for as long as it was watched. One cloud in the wind (`run.sh puff`) is 101 m wide and 56 deep after 240 s; plumes over open land have 121 and 53
  there (Briggs 1973). Cells of 1 m and less hold all the eddies, so near the eye nothing changes.
- **Dispersed.** What is no longer seen goes into the world's own haze, a third of it in 24 s at most (`PASSES`, est., not physical: too slow for an eye coming nearer to see it go). Seen or not is asked of the whole way of a ray, never of a cell, for a thin sheet shows along its
  length: 1024 rays for each twentieth of a second, all of .4 s at once, go from the eye all round, shared with the eyes of other views, through the finest cells (`sheer.csh`), with the world's air before what is far, and each brick has the plainest of the last seconds. Under a contrast of .02 (Koschmieder 1924) all of it goes, over .05 (the WMO's
  for the meteorological optical range; Guide to Instruments and Methods of Observation, No. 8, vol. I, ch. 9) none, between them part. Matter past the 12 km to which it is drawn is not seen; 48 km while a cloud kilometres high is in the air. What a brick gives over a border where none is
  beside it, for want of slots or for being fainter than is worth one, counts here too (`strayed`); so does what a sleeping block still held (`still.csh`: under a depth of 1e-5 a cell), and what lies in ground that turned out higher than it was guessed, with no open cell near
  (`filled.csh`): after a leap of the eye that was a brick's smoke at a time, 15 000 m² in a second.
- **Rounded fairly.** Wherever a pass makes a new number of matter it is rounded to a half float by chance (`grain`, `common.glsl`), also in a new brick and in a parent that takes a finer one back. So is what goes over a face where it is less than such a number tells apart (`fair`, `adv_m.csh`), with one chance for a whole row, or a cell would
  give more over its two faces than it holds. In wide cells the air takes a hundredth of a cell's smoke in a step: rounded plainly a small fire's thin dust stood still there, its soot ran ahead, and a tenth of both was lost where one level gives to the next (`run.sh account`).

The dust that shades the land after a great burst is far over that contrast, so it stays for the minutes its own law gives it; settling takes some 4 % of a layer 150 m deep in ten minutes.

**The lasting check**, `run.sh hour`: play, ten quiet minutes, a late blast before the eye. It fails if over .6 of the matter is still in the air, if the store is still so short that cells are over 2 times wider than the setting's, if the account misses 1 %, or if the late blast has cells over 1.25 times wider than in clean
air. How many bricks are held says little: the store gives what is free to finer cells of what is left. The short form is an evening's haze given at once (`minutes=0 haze=20`). CI, which has no display, goes through the hour with the laws alone (`HourTest`).

**A battle without a pause** (`run.sh battle`: 100 blasts of 8 to 19 kg a minute, the eye 60 m off, the last minute after 29 others beside the same minute in clean air; the card's time reckoned by its bricks):

| Card | In clean air: bricks, ms a step, cells times the setting's | After 29 minutes |
|---|---|---|
| RTX 3050 laptop, .095 ms a brick | 287, 27.3, 3.94 | 301, 28.6, 4.00 (the most there is) |
| twice as fast | 353, 17.7, 3.10 | 414, 20.7, 2.79 |

So the smoke of the minutes before does not make a new blast coarse: that is the battle's own last minute, on the slow card by its time, on the quick one by the bricks. A game's log says the same: four times from the fifth second on, with 264 of 448 bricks. The old smoke goes to wider cells as it drifts off
(six tenths of all matter hangs past 3 km), as plume-in-grid models hand a plume to the grid once it is as wide as a cell of it, and gives way to what is fresh near the eye; it costs a step 5 to 17 % more. Finer cells in a battle would need a cheaper step.

**What levels know of each other's speed.** The laws at every edge between them, on all sides alike; two scenes hold them, an even wind and a town seen in a mirror (`run.sh even`, `run.sh mirror`). A fault here shows far off and late: a
runaway in a storm, a mushroom that leans. So a new place where one level reads another is tried on those two first.
- **A brick carries all its faces**, also those past its high sides (east, up, south) where its level ends (`ENDS`, `cells.glsl`): advected, driven, pushed and projected as the low ones are; the coarser level then has the mean of them. Left to
  the coarser level, or read from an apron of the last step, a side lost what the fine cells knew, and in a shaft between houses air went from 200 to 1200 m/s in half a second.
- **A cell's wind is the mean over its own height above the ground** (`mean`), so a coarse cell has just what the finer ones in it have together. The coarsest are 128 m tall: asked in one point, a cell cut by the ground was wrong by up to half.
- **The world's wind** (`WindProfile`, `mean`) grows with the height in the lowest 100 m (power .15) and is even above, as by day. A great cloud mixes the lowest air up to a height of its own (`Surroundings.Wind.stirred`; the nuclear one: .4 of
  its radius, `Mushroom.stirred`): that air then has one wind, everywhere at once, so nothing is drawn or pushed; the forces bring the air in the bricks to it in the same step (`even` mixes it higher and higher). Left to the slow return to the wind it came a minute late. Unmixed, a cloud 2 km up winds the slower air of the ground up in its ring for a minute, and its upwind side climbs out as a second head.
- **A cloud that rises as one ring** (`MatterEngine.whole`, `rolls`; only the nuclear one) is brought to the motion its law's speed and size give: Hill's vortex inside, the flow round a ball outside
  (`force.csh`, `roll`), narrower above than below (`EGG`), and its widening and growth with it, all of it in a seventh of the time it rises by its radius (est.; in .4 of it the hot ring outran the middle, and the cap was flat with a dent on top). Given the lift alone it had to wind itself up, and with five cells to its radius any unevenness tipped it over: a cap in front, a slanted funnel from the side.
  Inside one such cloud the air is that one's alone: the smaller one that follows under it held its middle back. The billows stay the flow's own.
- **Finer cells take what the air differs by from the wind of its level, over the wind of their own height** (`over.glsl`: at birth, in the aprons, in the advection that leaves the level). The coarse cell's speed itself blew 15 m/s half a metre over
  the ground where 8 belong. Of the coarser cells' open faces alone, 0 where all are shut (a face that a moving body covers is open and has the body's speed): shut ones hold 0 and took a quarter off the wind at each level (`run.sh rooms … only=ground`).
- **Air that comes in over an edge goes from the coarser speed to the finer within a cell** (`adv_u.csh`, `speed`). Taken from the coarser level at once, it lost what the last face knew at every step, however short.
- **A neighbour's cells are asked, not the brick's apron**, wherever a coarser level is read: the apron may be of the last step, or hold a guess (the pressure's, `p_init.csh`). A new brick has the face its neighbour had there, and both know it before
  matter moves (`MatterEngine.seams`).
- **Speeds are rounded by chance too** (`unrounded`): a driver that rounds half floats toward nothing took 3 % of all motion a second. So is how broken the matter is (`kept` in `coords.csh`): a step takes less off than a half float
  tells apart, and a storm's column lost its lumps in 100 s, three times too soon (`run.sh calm`). The chance is another each step (`TICK`): with the same one, what stands still would be rounded the same way for ever.

**Causes** give whole amounts for the step. A first pass sums the weights of the open cells a cause reaches in sight of its
middle, a second shares the amounts by them, so a step adds exactly its amounts at any cell size and nothing behind a wall.
A cell looks for walls only below the height over which no face in the bricks the cause reaches is wholly shut (`Brick.shut`, `Touch.clear`): a wide cell that the
ground cuts is not open air, but nothing in it stops a look. The answer is that of the full look but for two rare cases: a look of more than 96
faces, which gives up and counts as seen, now starts nearer and finds the wall; and a line exactly through a cell's edge may take the other side.
**What a cause cannot reach is left out before the card is asked** (`Touch.reaches`, `Touch.lies`), as clustered renderers cull lights by the cluster's bounds on the way to a mask of bits
(Drobot, *Improved Culling for Tiled and Clustered Rendering*, SIGGRAPH 2017): an eighth of a brick with no ground near enough under it for a layer, or past the lobes a ball of its unevenness can
have. A group asks its causes sixteen at a time between two barriers, for at each all 512 cells wait for the longest look of one. A step of a 100 kt burst seen from 3300 m (the lab's `mushroom`; pairs
of an eighth and a cause / cells whose shape is worked out / faces crossed by looks): 2406 / 1.12 million / 1.02 million at .55 s before, 916 / .38 million / 0 now; over hills of 60 m with a
town at .65 s 2676 / 1.15 million / 2.25 million before, 1256 / .44 million / 1.05 million now; the cells that get something are the same.
A blast wave's dust comes from a map of the ground under open sky (height, kind) taken when the wave starts.

## 5. Blocks
The openness of a coarse face is the mean of the finer faces under it, never a second reading of the blocks: levels that see
different openings pile matter at their edge.
Openness of each cell face is the share of block lines between two cell centres that gas can pass; a one-block wall
closes a cell of any size. A closed room is not air of a coarse cell: only air connected with the cell's outside counts, and a room
appears with its own (empty) air when 1 m cells come. A broken wall or a dug pit changes the openness, and the next step
flows through it. Distant terrain without blocks gives the ground height. Doors need no rule: a door is a face.

### Air shut in, and blocks that change
A blast in a house, its crater and the walls that fall after it are where a flow runs away first. These laws keep it (`run.sh rooms`, `run.sh raid`):
- **Shut air gives way.** Gas made in a room without an outlet has no pressure that solves it, so a pressure begun from the last step's grew unseen, and all of it acted in one step when a wall went (35 to 184 m/s). In a brick
  with such air (`Brick.under`) a cell that has a wall and a shut face over it takes the term of a pocket between bodies (`GIVE`, 1/16 1/m², at most 1/16 of the cell's own openings, `SHARE`; est., not physical). Air under open sky has none, on the ground beside a house or over a cave either.
  It gives way to the pressure over that of the level above there (`above.glsl`), never to the pressure's own height: 900 m from a burst of 15 kt that is 4000 everywhere, and by it every eave of a burning village
  drew in 250 1/s of air for nothing (up to 2100 m/s; `run.sh eaves`).
- **A way out is shared.** New gas leaves a room only as fast as its openings let it (`sources.md`). Each breath of a fire, and the gas that still waited from each breath before, had the whole opening for itself: ten of them blew through one hole at ten times the speed, steadily, for as long as the house burned
  (130 MW behind a hole of a block: 290 m/s and rising after 4 s; in a play 350 to 430). Now what one takes of it is gone for the others in its sight in that step (`Vents`), and a fire drives its gas at 30 m/s at most, not at a burst's 100: 31 m/s.
- **Gas comes against the pressure of its room.** What the ways out are is looked for by lines from the charge, and lines do not see all: a hall of 40 blocks counted as open land for 2 t, whose gas was looked for only 24 m far, so all of it came and had to leave by a hole of three blocks. Air is not pressed together
  here, so it left at 3300 to 4900 m/s, farther in a part than matter is carried, and 12 to 24 % of the smoke was made. Now gas born under a roof comes the less the more the air there is pressed, and not at all at the pressure that drives air through a hole at 100 m/s (half its square by Bernoulli; `Release.VENT`, `pent.glsl`). The term stands in the
  pressure's own equation at every level, so it needs no measure of any opening; what does not come is pressed together in the room and is not given later. 2 t in a cave or a hall: 234 m/s at most in the lab, 205 in the game, then falling, and no smoke made. While a wave throws dust (`hurl.csh` takes gas away there) the law rests. Check: `run.sh walls … size=40 hole=3 tnt=104`.
- **Shut air is no hotter than what heats it.** A fire in a shut room stored its heat without an end, 27 000 K after ten seconds in 27 m³, and when the room opened all of it went at once (a minute's worth: 200 m/s). What burns on and on under a roof now brings a cell to 4000 K at most (`HOT`, `src_m.csh`, est.): 75 to 95 m/s, however long it burned.
  A strike on a field or in a house and a nuclear burst are the same to the byte.
- **A part is no longer than the air takes through an opening.** The pressure gives the air of an opening in each part what it needs to pass it. Air that is there for less than a part gets that twice and more, goes farther in the next, and so on: calm at six cells a part,
  a steady blow of 100 m/s out of a hole of three blocks ran at 350 to 460 at ten and more, with no heat in it. So it was in part some five seconds after 2 and 10 t under a roof (the rest: "Warmth belongs to the air"): at 4 s the steps became twice as long whatever still blew, and a store of 350 bricks has no more than two or three parts for either. Now they stay short while it blows under a roof, but for a card that lags or saves steps (`rare`): there the next law alone holds it, at 160 to 195 (500 without).
  And the correction of the air's own way (step 1 above) gave back what was not lost: it goes there and back, and round an opening the two end at other places. In bricks with air under a roof it counts in full where they lie up to a cell apart and not at all from two on (est.). Without it 190 m/s and rising, torn into single cells
  (10 t in a hall: one at 250 beside others at 70); with it 106. Check: `run.sh walls … gas=900 full=1`. A strike on open land and a burst of 15 kt are the same to the byte; beside houses and over caves the bricks that hold a roof have both laws.
- **A roof is a roof however high.** A brick is some 16 cells high, and a room's ceiling may be in the one over its floor (`Brick.covered`). While a brick knew only its own, the three laws here held in the upper half of a room and not in the lower, and at the seam an evenly warm nook had cells four times as hot within a step: 10 t in a nook of three blocks came to rest at 8 m/s and then blew at 300 for good; now 126 once, as the rest of the charge comes, and 46 a fifth of a second later. In the running game 10 t in a cave and in a shut hall went from 130 to 525 and 615 m/s some five seconds on; now at most 120 and 134 (`matter/calm-roof.jpg`: cave before and now, hall before and now, after 1, 3 and 8 s).
- **Warmth belongs to the air.** In a brick with air under a roof the heat of a cell after each axis is what that axis brought over the air it brought (`G`, `adv_m.csh`), so evenly warm air stays so in a cell of any shape, and none gets warmer than what comes into it, but where torn air meets the edge of a level. Kept as an amount it gathered with nothing given, in three ways: where the air
  parts by more than a cell the axis is held back (`ordered`) and the next one counted the air by its speeds alone; a half closed cell, as over a slab, has twice the speed through its half open sides; and one that gives way (`GIVE`) has more come in than go. 2 t shut in the rock over rubble came to rest at 10 m/s, and from the third second on blew
  at 90 to 130 for good; now 4 to 9, and 13 to 14 in the game (`charge-rock-2`; `run.sh walls … slabs=2 calm=1.5:40`). The price: under a roof the sum of all heat is no longer exact (4 % less than as amounts after 6 s of that scene). Smoke and dust are amounts as everywhere.
- **A burst waits for its room.** Where what it has given would come to more smoke, dust or heat a cubic metre of the air its place sees than a sixteenth of what a cell can say (`DENSE`, est.), it is not given yet, for 1.5 s at most (`OPENS`, est.), and then comes at once, as what is told late does; what stays shut takes what it can hold, what it had before included, and the rest is lost in the rock (`Release.room`, `rest`). One TNT never waits, nor does a strike in a room of 75 m³ or more; several TNT as one in a nook wait until the rock has gone.
  Given at once, 96 t in a nook of a block had more smoke in its cells than a half float says (65504 a cubic metre): on a card that is infinity, a step later no number, and it went on from cell to cell by pressure and air. All smoke there was gone and the air ran at 1700 to 10 000 m/s until the engine began anew. It began at the faces: what goes over one is a half float too, and fast air takes six cells' worth over it, so from a sixth of that density on infinity was taken from infinity.
  So nothing that is rounded to half floats, in a cell or over a face, is more than one holds either (`grain`, `common.glsl`; `pack`, `adv_m.csh`): both cells beside a face have the same number, so none is lost by it. The CPU renderer stops at that number by itself, so there the same loses smoke and speeds up the air but makes no infinity (`run.sh walls … tnt=5000 size=1|3 opens=.25:40`).
- **Gas keeps its amount in coarse cells.** `restrict.csh` hands up the gas made, spread over the coarse cell's air as the card holds it: a hole of a few blocks under solid ground is less air than the least a byte can say (1/255), and the mean over the fine cells'
  air gave the coarsest cell many times the gas there was, a pressure of 14 900 there and jets of 900 m/s 30 m away.
- **Levels hear of a fallen wall at different times,** the coarse ones last. Until then a coarse cell that knew a crack where a room has opened takes no more gas than its air would hold at the fine cells' rate (`TOLD`, `restrict.csh`): the
  whole room's gas in that crack had a pressure of 18 500 and drove 450 m/s out of it, the finer level began from that, and as a burst's front passed a quarter whose houses broke the air shot between them at 1140 m/s for some steps (`run.sh unheard`: 2075 m/s without it, 187 with it).
  Where a coarse level knows less air for good (a row of blocks parts a flat cell, or the widest levels stand on surfaces alone) it takes less gas too: only its first guess of the pressure is weaker, the fine cells keep their gas.
- **A pocket that opens lets go of its pressure.** What is pushed from within while its walls stand has the pressure they hold, a million where a charge of tonnes lies in rock, and the step after they went began from that: five sweeps do not wear it off. A level keeps no more of its own than stops, over one cell, air at 400 m/s,
  the most the forces make (`STOPS`, `p_init.csh`); a blast in the open has up to 85. And soon after a violent source finer cells take nothing from a level that has not heard yet of blocks that changed in it (`MatterBlocks.heard`, `Brick.unheard`), until it has: they begin from the next coarser one that has, and from none where none has (`above.glsl`). The widest levels count too: with them left out the air went at 4800 m/s and 3.5 % was made. At other times they are trusted, for where a town burns they are behind most of the time and no gas pushes a pocket; houses that a great burst's front breaks have the two laws round this one alone. A cell makes at most four times its own air anew in a part of a step
  (`MAKES`, `push.csh`; an open burst's first parts come to two): where the blocks had gone and the cells did not know it yet, all gas came into the few that were open.
- **Finer cells give what they gave.** A busy step has fewer parts than its air asks for, and matter then goes six cells of its own level a part and no farther. The coarser cells beside finer ones, six times as wide a way, took out of those what they had not brought, and the difference was soot out of nothing. Over a face past finer cells
  goes what lies between and what these gave (`bounded`, `adv_m.csh`), asked only where they were held back.
  96 t in a pocket of five blocks whose rock goes at once (`run.sh walls … blown=.1:16`): 103 000 m/s and 2.5 % of the soot made; with the bricks told a step later each level, as in a game (`last=1`), up to 50 600 m/s and 26 % in one step. With these laws 420 to 880 m/s for a moment and .25 % at most; a strike on a field or in a house is the same to the byte where all bricks are told at once.
- **One face, one openness.** Bricks are read at different times, changed and fine ones first; one not read yet is guessed, by one height for a chunk that is not there. So two that share a side may know other ground: open air met a wall that was there for one of them only, and each solved its own. Air and smoke came
  out of such a wall, and where a level ends the coarser one's pressure drove the finer air at every step and was never relieved: five fires in a hilly town, wind 6 m/s, no blast, had 81 m/s and a leak of 10 1/s, in another soot grew by 17 % in 5 s. In players' games it was 270 to 1380 m/s, from the second a brick of the widest cells
  was born beside the others. Now a face on a brick's side is open as far as the less open of the two has it, and at the end of a level it is shut where the coarser cells have it shut (`ends.csh`, `MatterEngine.agree`): 25 to 34 m/s while the ground is guessed, 20 as over known ground once it is read, no soot made. It runs only in steps in which bricks came,
  went or were read; where all is read it shuts only a room apart at the end of its level, whose air no coarser cell keeps, and a strike on a field or in a house is the same to the byte.
- **Torn air makes no matter.** Where the flow parts by more than half a cell in a step (`tears`, `stats.csh`) the next step keeps the ways of the matter in order there, as beside a body: else more is taken from a cell than it holds.
- **Bricks come and go, matter stays.** A new brick shares each parent cell's matter out by the air of its own cells (`birth.csh`); by the parent's air it would be made or lost wherever the two know different ground, as where the player has left and blocks are only guessed. What lands in guessed ground goes to the nearest open cell. A brick that goes
  gives its parent all it holds, also the rooms its parent's averages leave out (`filled.csh`). Lab `far`: held stays within .5 % of given while the eye goes 3 km away and comes back.
- **Filled cells give theirs away.** What a cell held when blocks came to stand in it goes to the nearest open cell, up to four cells away (`filled.csh`; where finer bricks hold the place, they give theirs; at the edge of a level a cell whose only way leads over it loses its own), and air stands still at a face that was shut.

**Spoilt memory:** beside the account on the card stands a mark, read back with every reading. When it is another, or a term is more than all cells could hold, what the card kept was lost (`MatterEngine.mend`): the account begins anew from what the bricks hold, or, where their smoke is gone, all does (`Matter.again`). The log says `[matter] SPOILT`.

**Net:** `Runaway` looks at each reading and logs `[matter] RUNAWAY` at once: soot over 1.1 times what was given; soot that comes back, 1 % of what was given and 20 m² less missing than at a reading of the 10 s before (what a wall, the wind or a source without air took never returns); air over
250 m/s for .4 s, where a great cloud rises over what its own law asks of its axis (`MatterEngine.asks`: 415 m/s ten seconds after 300 kt, more than sound), and that at least 340; or cells that hold no number. The line ends with where: the bricks of the fastest air and of the worst leak in the world's blocks, and what was given last nearest to them. Some frames later a second line, `RUNAWAY, the fastest cell`, has that cell and the six beside it: air, pressure, heat, the gas born there, how open its faces are. They are copied on the card and read when they are there (`MatterStream.box`), so a play does not wait for them. The reading adds the cells up as exact numbers (`stats.csh`: whole 32s and 2⁻²⁴ parts of one in two counters): old smoke lies in cells of 64 m as a few millionths of a square metre in a cubic one, and counted in hundred-thousandths 1000 m² of it read as none and
20 000 as 22 400 (`run.sh rooms … only=thin`). What each pass makes or loses, and which brick, `Balance` tells in the lab (`only=born`, `only=street`): in rounding, over 10 s of a raid 7 m² of soot in 85 000.

### Moving bodies
Falling pieces, a craft, a door: solids that are no blocks of the grid. Who uses the engine gives each as one box or a few with its motion (`Matter.add(Solid, Motion)`).
- **Wall and speed.** Each step the bodies are drawn over the openness of the blocks: a face keeps the share the body leaves open, and its flux is the open share
  times the air's speed plus the shut share times the body's own speed there, turn included. The pressure solves for the open share only, so a body pushes the air
  ahead and draws it in behind through the divergence it brings. Practice: open shares of cells and faces in the pressure, scripted solids as infinitely heavy ones (Batty, Bertails, Bridson 2007), shares of faces rather than of cells
  (Ng, Min, Gibou 2009), the obstacle's own speed at its faces and nothing carried into it (Crane, Llamas, Tariq, GPU Gems 3, ch. 30). Boxes give the shares directly, so there is no level set.
- **No smoke through it.** Matter crosses a face with that whole flux, so what lies ahead of a body moves with it. The body is drawn over the whole way of the coming step: a fast
  one skips no cell up to 16 m a step, and one faster than 4 m a step among the matter cuts the step where the engine has room for it. What rounding still leaves in its cells goes back out through its nearest side, up to 4 cells away, in the finest cells of a place alone: with the coarse cells' mean beside them it went out twice over the side of a level, and falling pieces of houses made dust of nothing (`run.sh rooms … only=falls`). Round a body the matter's ways along one axis are kept in
  order (`ordered`, `adv_m.csh`): where the air parts by more than a cell in a step they would cross and make matter (10-27 % at 15-40 m/s).
- **Thin bodies.** A face is shut by what crosses the line between the middles of its two cells, as for blocks, so a slab thinner than a cell still shuts it.
  A box counts where the middle one of its three sizes is at least half a cell: a sheet of any thickness does, a beam under 0.25 m never, at coarser cells more are left out. A cell that a body stands across cannot
  tell its two sides apart, so against a wall or a floor, or where cells change their size, smoke may pass within one cell.
- **Air shut in.** Where bodies close a pocket and its walls move, no flow is without divergence: the pressure of the next step begins from the last one's and grew without end (6300 m/s in a heap of 26 m/s bodies). As in a real pocket the air there
  gives way: beside a body the pressure has a term of its own, 1/16 1/m² (`GIVE`, `parted.csh`; est., not physical: air's own is .0035 at a step of .05 s, too stiff for a pocket that opens within a step). A slab that drives air out of a shaft
  loses 7 % of the jet's speed by it (13 for 14 m/s), more the farther the opening: about half in cells of .5 m at 32 m (est.). In a slot of one cell, shut on both sides, the term is a quarter over its height squared (`SLOT`; est., not physical): there the cells cannot tell how narrow it is, and a storey that comes
  down on another, or leaves its ceiling, drove air at 300 m/s through it, 15 times its own speed; now at about twice. A cell shut in by a body keeps the pressure round it for when it opens.
- **Net.** In a brick with a body the air is held at 120 m/s + 4 times the fastest body + twice the fastest air elsewhere; `bounded` in the log line counts the readings that met it, 0 in every lab scene; gas of a blast that is faster only beside a body is cut by it. No point of a body counts as faster than 400 m/s.
- **What falls** (coarse dust, thrown grains) lies down on a body as on the ground and leaves the air.
- **Hand-over.** A body at block places shuts what those blocks shut. It stays where it stopped until the blocks changed by then are read, 1 s at most (`Body.stop`). One that breaks in the air leaves no blocks: `Body.vanish` opens its place at the next step.
- **Light** reads the same openness, so a body shades smoke as blocks do; the shadow on the ground is the world's own matter.
- **Price.** 64 bodies a step, those that look largest to the eye first. Only bricks a body touches are drawn (`solid.csh`), and only while there are some do the programs with `SOLID` run; without bodies the matter is equal to the byte and
  nothing is held on the card. With them: a volume of 4 bytes a cell, two passes more. In the lab 64 pieces in one cloud touch 159 of 250 bricks and make a step 30-40 % longer, 8 pieces 15-20 % (the CPU renderer; no card has been asked). The thread lists them in 1-3 ms a step; what the first
  listing costs is spent at world entry (`Bodies.warm`).

What holds, by `run.sh bodies` (`docs/design/matter/bodies-slab.png`, `bodies-fog.png`: a cut through the smoke, above without the body, below with it; `.jpg`: the picture):

| | without a body | with it |
|---|---|---|
| slab 6 x 1 x 6 m falls into a smoky hall, turns into blocks: smoke in its place at the hand-over | 4.7 % of all, then lost in the blocks | none; 0.01 % off in all |
| van, 12 m/s, through fog: fog in its place | 2.0 % | none |
| 64 bodies of up to 8 boxes that touch and overlap fall at up to 27 m/s and grind in a heap: fastest air | 550-890 m/s without the give | 38 m/s, nothing made |
| 300 of them for the 64 places, in a pit, cells of 0.5 and 1 m | 6300 m/s without the give | 58 m/s, nothing made |
| four storeys of 10 x 8 m that leave their ceilings and land on the next, 12 m/s | 52 m/s without the slot's term | 33 m/s, nothing made |
| a piece of 12 x 8 m that all but stands on uneven blocks for 20 s, wind 2 m/s: fastest air past the wind | 5.4 m/s without it | 5.1 m/s; .07 % of the dust lost a second, as much with the piece quite still |
| corner of a nine-storey block, hundreds of pieces at up to 21 m/s, in the game | 298 m/s and the net met 12 times without the slot's term | 39 to 44 m/s, the net never met; the dust held is .4 % under what was given |
| slab that fills a shaft, 1.3-40 m/s, 0.4-1 m thick, cells of 0.5-2 m: smoke that got past it | all it meets | under 1 % |

The last layer under a slab that lands on a floor (1.4 % of the hall's smoke) has no way out in that step; it goes out over the slab in the next.

## 6. The picture
- **March** at half resolution: a sample reads the finest level whose cell is not under the pixel's footprint; empty
  bricks are skipped; steps follow the cell. Temporal accumulation, with every random choice per sample.
  Thin dust lies far round every cloud: rays through it and nothing else took half of all samples of a small strike in a field, so an eighth of a brick is crossed in steps that
  pass over .01 of depth at most (`THIN`: a third fewer reads there, the mean of the picture .04 of 255 levels off).
- **Tiles.** The box round all the matter is most of the frame even when the cloud is a twentieth of it. So the bricks that hold something are laid on tiles of 16 pixels first
  (`tiles.csh`), and rays of the other tiles end at once; the rays mark the tiles where they met enough to be seen (over .001 of cover), and joining with the past, the wide window and
  the lookup at full size run only there and beside.
- **Detail below the cell:** noise that belongs to parcels of the gas and is never begun again (after Lagrangian texture advection,
  Yu, Neyret et al. 2010; `docs/design/matter/picture.md`), its strength by the flow's own shear, so calm haze stays smooth. It only
  redistributes matter inside a cell.
- **Light:** the sun's optical depth and the sky's openness are swept on a grid of two cells when the matter moves, not
  per pixel; multiple scattering by octaves (Wrenninge 2013); fireballs, fires and flashes as lights inside the matter. Colour
  belongs to the matter: soot dark, dust the colour of its ground (dust carries its colour as two low-resolution channels).
- **Shadow on the world** from the same sun depth.
- **Fireball and flash** stay separate; the smoke is there under them from the first frame and shows as they cool.
- Runs after the world, before the effects layer's quads, so vanilla and Iris packs get the same picture; camera feeds march the same
  state again.

## 7. All players, late join, replay
The server already sends events with seed, place and time; that is all the engine needs, and nothing new is simulated on
the server. The same events, wind and blocks give nearly the same picture; it is not equal bit for bit and need not be. A
joiner or a replay seek runs the past of the live events, a cloud's first 90 s as live and the rest in long steps on
coarser cells, then refines: about 10⁸ cell-steps
for ten minutes of a cloud. Of an older nuclear wave the dust its settling law leaves (`GroundWave.left`) is put into
the air at once where the wind has taken it, and of the fires only the last ten minutes of smoke: the haze farther downwind is missing
for that player. A slept night and a change of the Effects setting start the engine anew the same way. An event out of range is caught up in the same way when the player comes near.

## 8. What the lab shows (22.12)
llvmpipe, 1.0-1.25 m cells, no noise added, guessed source numbers:
- a missile-sized push at the ground makes a dome, then lobes, then a cap on a column that stands on the ground, with
  the low dust running out as a ring;
- in the open matter and heat totals stay constant to 0.1 % over 9 s (only heat spent on stable air and dust settled change);
- 50 kg beside two houses with a pit: dust climbs over and round the houses, stays in the pit longest (0.15-0.23 1/m
  against 0.03-0.07 outside), and does not grow in the closed house after the wave.

In the game (`INCOMING_MATTER=exact`, 512 bricks, CPU renderer; m² of extinction inside a box, wind of the scene):
- closed house: soot, dust and mist in the room 0 from 0 to 10 s, with up to 1080 m² at its wall;
- open door: 20 m² in the room of 384 m³ after 1 s, 60 after 4 s, 56 after 10 s;
- wall broken at 6 s: 0 before, 0.007 m² at 7 s, 1.2 at 14 s: the smoke comes in only as fast as air passes the hole;
- pit 6 m deep downwind of a missile on dry earth: dust stands in it from the first second, 200-330 m² in 720 m³ to 9 s
  (0.28-0.45 1/m), while the air over it swings between 0.45 and 2.0 1/m;
- hill 20 m high: 77 m² before it after 1 s, no soot behind it at any time;
- a joiner's cloud (Shahed-136, 90 m away, RTX 4060 Laptop) up to 90 s old is the live one; at 100, 200 and 300 s its middle is 173.5, 208.8 and 221.8 m
  high against 173.5, 208.5 and 221.4, its spread and the totals of soot and fine dust within 1.5 %.

![walls](matter/walls-game.jpg)

**Cost.** 424 texture reads a cell-step were counted in the first lab shaders; the budget of cells follows the measured time of
the frame. Real GPU time is a gate, not an estimate.

| Quality | Cells |
|---|---|
| LOW | 1.3 M |
| MEDIUM | 1.8 M |
| HIGH | 2.6 M |

Memory: `matter/picture.md`, "Memory on the card".

Limits of the whole engine, ms added to a frame, HIGH, RTX 4060 laptop, 2560 × 1600. They are ceilings with room: what is left goes into the look, and a
good look that does not fit is shown with its numbers, not cut.

| Near, first seconds | Near from 4 s | Inside | Far | Raid of 300 outside | Raid inside |
|---|---|---|---|---|---|
| 8 | 6 | 5 | 3 | 12 | 14 |

Strict: the engine makes no single frame more
than about 8 ms longer, strikes landing included; that is a matter of spreading work.
In the first three seconds after a great burst, when the whole game is at work and the frames are slow, a frame gives at most 8 ms (`Matter.BLIND`), and the smoke of a machine under
20 frames a second may run slower than the clock for that time. The memory of an engine is made while the strike that needs it still flies (`Matter.expect`): in the burst's own frame the driver took
15 to 100 ms for it.

Memory is counted without the frames of a view (162 MB at 2560 × 1600), and all of it is freed in clean air: `matter/picture.md`.

Needs OpenGL 4.3 with compute, and not from the driver nouveau (`Card`). Without it there is no engine matter, and with `effects_quality` OFF only a detonation's cloud; fire,
flash and debris stay. No second drawer is kept for that case.

## 9. Acceptance
In the game, one missile and a Grad raid:
1. **Near** (25 m, inside the dust): no grain, squares or soap; plausible beside footage.
2. **Blocks:** closed house stays empty (≤ 1 % of outside), an open one fills and clears, a pit holds dust, a wall broken
   in dust lets it in within a second; upwind face ≤ 2× the free stream after the first 2 s.
3. **Far** (Grad at 500 m, missile at 1 and 3 km): width and height within 10 % of the same strike at fine cells; no visible
   step when a level changes.
4. **Raid** of 300: cells under budget by construction, no strike without smoke, client thread ≤ 1 ms; GPU time on the
   laptop within the limits of section 8.
5. **Time:** totals conserved to 1 % over 10 minutes and across level changes; a late joiner's cloud has its height, width and
   place within 15 %.
6. **Smoothness:** everything visible changes continuously over the time that is shown. A curl can be followed by eye and is
   never swapped for another; no jump when a solution, a level, a brick or a source comes or goes. Blur is no cure: the
   cause is removed. Checked frame by frame on a film, since averages over a frame hide single jumps.

## 10. Parts
`mod/matter` (engine: `ua.zentix.matter`, its `source` and `blocks`; knows no weapon) and `client/matter/` of Incoming (events, laws). One
call in: `Matter.add(source, at)`.

Everything that smokes or raises dust goes through it: strikes, ground dust, collapse, ejecta, condensation, water blasts, launches, fires, the
nuclear cloud, wave and fire storm. Trails and wisps thinner than a cell are drawn as lines (`ThinSmoke`); the fireball and the condensation rings are light and
thin mist, drawn by their law (`nuke-mushroom.md`, `RingPass`).

## 11. Known risks
| Risk | Answer |
|---|---|
| Few cells across a small cloud | level 0 for Grad and debris; advected detail; the gate is the blind comparison |
| Flow at the edge between levels (matter lost or doubled) | averages upward every step; flux of the fine side counted into the coarse cell; gate 5 |
| Numerical smoothing of old smoke | matter only moves to a coarser cell when it has no structure left; eddies below the cell keep it uneven |
| Raid spread over kilometres: 8 m cells and coarser | the coarsest cells go to what is smallest on screen, detail from noise; gate 4 includes a raid spread over 3 km |
| The same strike higher and thinner in coarse cells (15-22 %) | mixing below the cell tuned until cells of 1, 2 and 4 m agree within 10 % |
| Air that never calms | no confinement; gate: under 1 m/s five minutes after a strike in still air |
| Other mods' GL state, weak drivers | one pass owner that saves and restores bindings; time watchdog lowers the cell budget |
| Chaotic difference between players | sources and seeds shared; small shapes differ, place, size and darkness do not |

## 12. The engine apart from Incoming
Artem's decision, 22.12: the engine is separate now, not some day. It must do its own work right for any smoke; Incoming only uses it. This parts
the responsibility (a fault is looked for on one side), keeps the code clean, and lets our other mods, or anybody's, use the engine later.

- **Form.** `mod/matter`, package `ua.zentix.matter`, shaders `assets/matter/shaders`: a Gradle project compiled against Minecraft and NeoForge without
  Incoming on its class path, a jar of its own (mod id `zentix_matter`) nested in the jars that use it: players install nothing new. Its lab and examples,
  `mod/matter/src/lab`, are built the same way. Incoming depends on it, never the other way.
- **What the engine is given.** Sources: matter, heat, gas and push over a shape and a time, by general quantities; dust lifted from the ground by a front given as
  numbers over distance and time. Surroundings: wind, blocks and heights, sun, sky, haze, lights inside the matter, other clouds in the frame. Settings:
  bricks, cell size, time of a frame. A clock for each source.
- **What stays with Incoming.** Charge, fuel, craters, plumes, fires, detonations and their laws; the choice of settings; the place of the pass in our
  effects layer.
- **Proof.** Examples that use nothing but the API (a campfire, a factory chimney, ground fog, a dust storm) stand in the lab as tests; their pictures show that the
  engine is general. The same strike before and after the split gives the same matter.
- **What use by others' mods still needs.**
  - a logo;
  - one reader of blocks and one `Matter` for several users: `ClientGas`, its `Land` and `Matter` are one a client; a second `Matter` is refused;
  - a default for who brings no light or pass of their own: `Surroundings.sky` from vanilla's sky, the light at the near blocks (ours: `OpenAir`), a hook after
    the level with a copy of the depth as distances (ours: `SceneDepth`), and the reading of the picture by others' shaders (ours: `matter_front.glsl`);
  - its own lines for the player when it turns itself off (ours: `OurSurroundings`);
  - one frame of several users: events of two mods in one `Matter`, not two engines on the card.
- **Not now.** Publishing, a promise that the API stays, data packs, guides for other authors.
