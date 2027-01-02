# How the matter is seen

`MatterPicture` of the engine (`mod/matter`) and its shaders, `assets/matter/shaders/` (`coords`, `light`, `march`, `wide`, `resolve`, `shade`, `composite`). It reads the
solver's state and never changes it. The engine: `docs/design/matter-engine.md`.

```java
engine.step(...);                                  // the picture's carried fields go with the step
engine.picture.at(time);                           // each frame: the moment shown, between the last two solutions
engine.picture.shine(sunX, sunY, sunZ, balls);     // when the later solution's time has come: the next one takes over; at the same time: when a light changed
engine.picture.draw(view, behind, screen);         // each view; one Screen a view
```
`Screen.picture` is the light to add and the share of the frame kept, or the finished frame when `Behind.world` is given.
`Screen.shadow` is what a world pixel keeps of its display values, and the light of the dust on it. `Screen.front()` with `front.glsl` gives anyone the matter's
light and transmittance in front of a point (layer quads, probes, glass).

## Detail below the cell
- The cell holds e, its densest neighbourhood m. The share e / m is the chance that a normal threshold is passed
  (`detail.glsl`). Octaves of billows that are drawn are the known part of the threshold; octaves hidden by the cell, the
  pixel or calm are its unknown part and soften the edge. The mean stays e whatever is drawn, so nothing jumps where a level
  or a range begins.
- Billows are round lobes with creases (cell noise, squared distance), 4 octaves in one texture, tiled at 1024, 64 and 4 m:
  the same billow in every level. In cells of 60 m and more they part by .6 of it (`HOLDS`): the band of half filled cells
  round a cloud is wider there than its own billows, and the whole spread tore a mushroom's cap into scraps. There lumps of 128 m weigh most and none is larger than 256 (`KNOBBED`); in a cap still young, of cells under 35 m, those of 64 and 32 m (`KNOBS0`), or it stood in a few large patches.
- A billow shades itself (`march.csh`). In cells up to 30 m by the matter that the detail adds or takes on the way to the sun. Clouds kilometres high (`VAST`; the
  light's nodes over 30 m, from 10 m a crossfade) are solid bodies of round knobs on film, and have the light of such a body:
  - A knob is lit by its slope (`KNOB`, `NEAR_`): towards the sun where the sun comes, towards the sky in the shade. Compared with a place a knob away, light and shade fell in patches, as on cotton wool.
    It goes by the lumps of 32 m and up (`knobs`): finer ones turn within the step, and were a fur of light and shade on every knob. A young cap has half of that light (`ripe`): its skin is still whole, and by all of it the cap was a hide of two colours.
  - A cap whose fire is out is lit by its own lobes, those of the gas: each node of the light goes by how the smoke's skin is turned to the sun there (`faced`, `light.csh`), and the knobs drawn on it keep an eighth of their light (`GRAIN`,
    `march.csh`), both where `EASE` says. A slope has no size: by the full light of the knobs a small one had as much light and shade as a great one, whatever its weight, and the cap was an even field of them, the "brain", with any gas under it.
    There a cell also shows a little of its parent (`SPREADS`, `look.csh`): the gas's skin goes up in steps of a cell, and by this light the side of one was a panel with straight edges.
  - In the shade what is turned to the sky takes up to 5 times its light (`SHADED`, presentation): dark smoke there is darker than the air before it is light, so its knobs were all there and the face looked flat.
  - Only the bottom of a crease is dark (`DEEP`, `CREASE`, `DIM`), to a limit: a wide hollow was a black crescent.
  - A cell that nobody sees through is full, however much denser its neighbours are (`FULL`): by the share e / m alone gas beside a dense stem was cut away, a stem came out half as wide, and a second cap in pieces.
    So it is with dust: a wave's billows are as wide as it is thick, and cut it through to the ground. Its lumps, and those of a cap whose fire is out, go by one law (`RELIEF`): each as high as it is wide by the same share, up to four cells wide; wider shapes are the engine's to make. A lump moves an edge by its weight times the cell, so the weight goes by the cell, or the relief would change with it. By weights near one another it was dry grass on a hillside. The dust's edges are soft (`EDGES`): an eighth of its lumps' spread is left unknown and softens them, for with edges as sharp as smoke's every small lump had a bright hem and the dust was moss. Near the eye a gap between its lumps keeps half of the cell's dust (`march.csh`, beside `VEIL`): cut to clear air, they left one who stood in it a clean floor under a ceiling of dust. In cells wider than `ALIKE`, more from afar (`AFAR`), its lumps are those of cells so wide, steps and shade too, and above them only ones up to twice as wide (wider ones, hollow, are black slabs on level ground): cells grow for the whole view together, and a band of dust exchanged all its billows for ones twice as wide within half a second. The shade of a deep hollow in it has a limit, or it was a black hole; that of shallow folds is whole.
  - Nothing of a cell is spread over its parent's (`WIDE`): beside a body full to its edge the parent's mean of it stood as a flat slab over the cap.
  - The sky (`OPEN`), the ground and the light inside (`WITHIN`) give less: half of the brightness was the sky's, the same from all sides, and the cap was flat and pale.
- **The lumps belong to the gas; none is ever begun again** (`parcel.glsl`, after Lagrangian texture advection, Yu, Neyret et al. 2010). The gas is made of parcels, balls some six cells wide that fill it as cells fill a leaf. Each
  has its piece of the noise for all its life and goes as one body the bulk's way (the flow three levels coarser), so no shear draws a lump into hair and there is nothing to begin again for. Where the gas shears parcels slide past each
  other; one squeezed to nothing is gone; where the gas widens, or fresh gas comes in, a new one stands in the gap and goes on with the piece of its nearest neighbour, so it is not seen to come. Air that nobody was in has one piece for all.
- On the engine's own nodes: a node keeps the parcel it lies in (`coords.csh`), found among those that the nodes round the place its gas came from had. Two volumes of whole numbers on one lattice for all nodes of a level, so every copy
  of a parcel is the same to the last bit; copies that were rounded each its own way would drift apart. A sample of the march finds its parcel as it finds
  its matter: in the one of the two solutions that its ray sees, where what is here was or will be, by the nearest node and one of the eight round it, whichever has the nearer parcel (the nearest node alone cut
  parcels along the nodes, one picked by chance alone blurred them). So nothing is worked out for a frame, and a parcel that only
  one of the solutions has comes or goes with that one's share. Looked for among all nodes round, frame by frame, the two nearest cost an RTX card 7 ms and were no sharper.
- Why not patterns that take turns (Max and Becker 1995; Neyret 2003): two pieces of the noise, the one fading in while the other fades out, are two different clouds. Each lump was exchanged for another within .2 s every 1.5 s, and in a stream as
  narrow as a lump much of it at once (a quarter of it in .15 s, at worst four fifths). However smooth or seldom, that is seen as smoke worked out anew. One pattern for good is drawn out into strands.
- Measured where the gas is steady, a slow stream out of a hole two blocks wide (`run.sh fire scene=vent heat=.1`, `beat.py`): the cover of the whole stream swayed by 11.7 % with the turns, by 2.4 % with parcels, by 2.8 % with one pattern for good.
  `jumps.py` did not see it: it looks for frames that differ from their neighbours, and a lump that is exchanged in five frames is in none of them. `run.sh fire … flows=` follows the lumps by numbers.
- All levels carry one pattern: a coarse node goes on from what the finest brick at its place carries (`coords.csh` `deep`). Each level for itself drifted apart, and
  a brick that gave way to coarser cells changed its pattern, metres wide, within one frame.
- Lumps are drawn below the cell, so the same smoke has larger ones in larger cells. A brick begins and ends with the lumps of its parent and moves to its own and back
  over four steps (`Brick.grain`, in the size its nodes carry, so lumps do not end at a face). All else of it goes over the same way, sample by sample: as many fourths of the samples in it are taken from the
  parent (matter, light, flow, the densest neighbourhood, the level broken matter is spread over). The share of a cell in its neighbourhood is less in a parent, whose neighbourhood is wider, and with the lumps alone gone
  over, thin edges vanished in the frame in which a brick went. A brick with walls or a moving body keeps its own matter, for its parent's leaves out what is in a room, and only the level it is spread over goes with it. One that a source
  makes in clear air has its own at once, and one whose slot is needed goes at once.
- No brick is made finer than is asked for at its place, and one that stands goes only when a tenth less would be asked too (`MatterEngine.levelFor`). Else a
  neighbour's claim made them again a step after they went, forty at a time. One that is asked for stays while matter beside is about to enter it (`Brick.leaves`).
- Fire light on matter above a quarter of white is held back (`light.csh` `FIRELIT`) and shaded by the billows' folds: cut at white, a
  cloud at night was one flat orange, brighter than its fire.
  A great burst lights two things: its own smoke, from within, by that law; and the dust and smoke beyond it, by the light that leaves the cloud, as a wall there is lit
  (`beyond`), of which what the matter gives back is held back, and less (`BALLLIT`). By one law for both either the dust stood black before the ball or the cap was one flat orange.
  Dust round the burst lets that light through easily (`CLEAR`, `NEARBY`); smoke that hangs apart (soot and drops: a launch's column) is shaded by all its own body (`BODY`), and what is held back is the light it stands in, not what comes through: else both its sides were alike.
- A cell's own share moves the surface by less than a cell, too little for lumps two to four cells wide: broken matter takes 0.7
  of its share from the parent cell (`WIDE`), a band twice as wide with the same matter.
- `w` beside the speed of a parcel is how broken the matter is: made by shear and wherever a source or a wave gives matter (over a disc or a ring it fades, up to half its radius high and in its outer third: ended at one height, a burning town drew a straight line through its cloud),
  carried by the gas, spent in `calm` seconds. How it is made and spent goes by the cell: an eddy twice as wide turns 2^⅔ times slower and lives as much longer
  (Kolmogorov), so a raid's cloud in cells of 8 m keeps its billows, and a mushroom's stem in cells of 128 m. Old haze smooths in `calm` × cell^⅔ (1.5 minutes in cells of 16 m, 6 in 128 m), a young front is crisp. It is carried by the matter, not by
  volume: clean air has no say, or outlines, where air and matter mix, would go smooth first.

## Light
Nodes two cells apart, 10³ a brick. The sun's depth, five sky directions, the sunlit ground below, and up to 64 balls of
light are each traced through matter and block faces; a closed face shuts the way, so a room is lit through its door. A
node inside a block answers for the air beside it. In dense matter a node near a face takes the light of the air before that
face: it looks for it up to three cells of the picture's size out, the way the matter thins, cell by cell as far as no face or
block shuts the way. A fire's and a lamp's light it takes at its own place, for they stand near. Not towards the eye: a face that stands aslant then has the light of a place still inside, and a
cloud under a high sun is lit only where it faces the viewer, with straight edges (`run.sh sunny`). The air beside matter has
its light too, for a face lies between nodes in the matter and nodes in the air. The march adds what a node cannot hold: the billow's own shade toward the
sun and in its creases.

**Lamps** (`light.csh` `lamps`). The game's block light near the eye (`Surroundings.Near`) says how bright the lamps leave a place and, by where it
grows, which way they are; what the matter on that way takes is ours. It ends 54 to 72 blocks from the eye (18 to 24 up and down), inside
the box the game gives, adds nothing where the open sky already lights as much, and is held
back together with a fire's, whose burning blocks are lamps too. Where the game gives no box (a world without a sky: Nether, End) lamps light no matter. Soot of a closed room
is still black: light goes centimetres into it.

The sun's depth of every node is found each step. By great clouds (`TOP > 7`) it goes up to the coarsest level from cells of every size, or a cloud's shadow on dust a kilometre off ends in squares (3 % more reads). The sky and the ground, which change slowly, are read by a quarter of the nodes in turn
(`TURN` in `light.csh`; at once where matter is new or the sun moved): 45 % fewer reads, at most 4 levels of 255 off at 0.5 s.

The sky's light fades on its way down by colour, as the matter's albedo has it (diffusion: √((1 − a)(1 − 0.6a))): under dust it is warm, not blue. Dust of albedo 0.7 is the
measure (0.42 of the depth, `light.csh`, in the matter's own share: walls shade all alike); paler matter, spray and snow, passes more on and stays
white in the shade. Darker matter passes less on, on its way and in its folds: in clouds with `vast` parts, in cells under 10 to 30 m (`DARK`); ordinary soot keeps the measure's. The
air before a dark underside gives light too, 3 % of the horizon's over 300 m, more than the matter there does. All the way to the horizon it is the
horizon's colour; near, it is daylight scattered once, by what haze and clean air take of each colour: with the game's saturated horizon for it the
middle of a raid's clouds was blue-black. Deep inside, a share of daylight is always left, dark and warm (`LAST`, presentation); none
where no sky light reaches the eye, so smoke in a shut room stays dark.

**Where the cells change size** the picture has no edge. Three things go over from one size to the next within a node of the border, on both sides:
the light (coarse nodes take that of the finer ones in their place, the ring round the finer ones that of the coarser, `light.csh`); how far before
a dense sample the light is looked for; and which waves the detail has. The last two go by a size of cells kept on the nodes. Each cell size alone
finds its light a little otherwise, and a border seen along its plane stood as a straight edge in the smoke.

**Colour of the light** (`scene/light/Daylight`). The light on open ground is the game's; `Daylight` parts it into the sun's beam and the sky by the
mod's own air, along the beam's slant way: what clean air takes out of the beam comes back from the sky, half of it down, and four fifths of what haze takes.
The eye is adapted to both alike: the game's ground is hardly darker by a low sun than at noon, so at 10° the beam is 2.0, 1.6 and 1.0 of the light on open ground and the sky 0.65, 0.72 and 0.83 (![low sun](low-sun.jpg) below, sun at 10° from the left; above, for comparison, a sky that makes up for all the beam loses). Lower than that
the beam is held to what the frame shows: a sun blazing on the horizon through clear air, beside ground that has a hundredth of a noon's light. By the haze of 20 km it lit nothing, and a cloud before a
sunset was grey all round; now (`Daylight.low`) it is 2.9, 1.2 and 0.1 of the light on open ground at 1.4°, and goes out as its disc sets. Overhead
the sky gives 0.17, 0.20 and 0.27 of the light in red, green and blue, so the shade is 1.6 times bluer than red. The frame's own sky colour is 5.3
times bluer and must not light matter: it is what the eye sees of the sky, saturated by the game, and made clouds violet.
Nor is that sky even: the half with the sun is bright, the other dim. Matter in the shade of its own body looks at the dim half, so there the sky gives .6 of its mean by a sun at 5 to 12° (`AWAY` in `march.csh`,
presentation; .6 to .8 on a wall under a clear sky, est.), .7 to .8 in rain and storm, and all of it by a sun over 37° and at night. On the face of a wave of dust with the sun behind it four fifths of all light came from that sky, alike
from every side; darkest to lightest there is .10-.20 of linear light now, in the reference .09-.13.

**Colour of the ground's dust** (`Dust.red`, `blue`). `BlastTarget.Matter` holds what a thick layer shows on the screen. Light meets many grains
before it leaves, so the grains are paler than the light of the cloud they make: albedos are the shown values to the power 1.4, scaled to the brightest.

Judged against photographs of charges and ammunition blown up on sand and soil (DVIDS, public US military photographs, not kept here):
blue over red of the seen side 0.80 to 0.92, of the shade up to 0.90, soot-rich smoke over 1. A Shahed-136 after 1 s in the lab, noon and 10° sun:
turf 0.93 and 0.90, sand 0.85 and 0.85, stone 1.05 and 0.98 (mostly soot, for stone gives a seventh of the soil's dust); by the old light and
albedo turf had 1.10 and a missile's cloud 1.30 in its shade. The display curve keeps the hue. Turf, sand, stone from above, after 1 and 2 s, at noon, in the evening and by
the moon: ![colours](colour-lab.jpg)

In the game (CPU renderer), a Shahed-136 after 1 and 2 s on turf, sand and stone, at noon, with the sun at 10° and at night: blue over red of the
cloud's middle after 2 s 0.91, 0.85, 1.05 at noon, 0.87, 0.84, 0.97 in the evening. Below, a closed room: from outside with pieces and ball passing
the roof, then held in; from inside, the burning pieces fall and go out: ![game](colour-game.jpg)

### Fire of a great cloud
A mushroom's gas shines by its temperature. The engine carries heat with the air already (`e.m`, w: buoyancy); an event names at most a few bodies of gas so hot (`Matter.Event.hot`: middle, radius, temperature where
no air is mixed in yet, its buoyancy there, how far the skin has come apart), four in all (`HOT`, `CORE` in `hot.glsl`).
- `light.csh` turns a cell's heat over its extinction, a mean over the cells round it, into a temperature, and inside such a body writes it to `LIGHT.w` in place of the ground's light. Heat by density alone showed the cells
  as steps at the edge of the matter. Dust in the gas takes its share of the heat (`LOADED`). In the rim of a body `LIGHT.w` is part temperature, part the light of the ground: only the place
  inside it shines (`shines`), or every lump that stood out through the rim wore a ring of fire. While the skin is whole a body shines through what cold air its edge has taken in (`YOUNG`).
- `march.csh` (`VAST`) gives each sample light by its temperature on a film curve (`burns`, presentation), the knobs cooler and the creases hotter as the skin comes apart (`TORN`), by lumps a fifth of the ball's radius wide and no wider than 64 m (`FINER`, `MatterPicture.cracks`), and lets burning gas hide more than its
  smoke does (`BLINDS`), or the sky stands in its thin places.
  Its bodies are those of the solution the ray sees, at the time shown (`MatterPicture.at`): the later one's taken at once, the edge of the fire leapt with every step. What is over white has the hue of the drawn ball.
  Each body comes apart by its own share: by that of the hottest one the others stayed smooth. Haze dims the fire and never shows before it, and thin mist does not dim what is many times white.
- `look.csh` (`GREAT`): a cell's apron over a neighbour covered by finer bricks takes at most four times what the cell on this side holds, or a dark square scrap stood in clear air over the cap.
- Where bricks are short the bodies of `MatterEngine.thin` keep their cells while the rest goes up to `SPARED` times coarser: the mist of the burst took them, and the mushroom was coarse and smooth.
- No new volume, no more reads: ordinary smoke and fires are drawn to the bit as before.

## Between two solutions
- The picture shows the time between two solutions, not the time after one. By one alone it knows only that matter moves: that it thins, grows, mixes and is lit
  otherwise came all at once, 20 times a second, and a near burst changed three times as much in that frame as in the others (`StrikeLab seam`). No better guess of the future cures that.
- Each volume the march reads (`looks`, light, glow, flow, the parcels) has two halves in z, one a solution (`node.glsl` `halfAt`). When the time of the later one comes, it is the earlier of
  the next pair: the same data, so nothing leaps by construction. The solution that waits for its turn is still in the solver's own volumes, there is no third copy.
- A ray sees one of the two all its way, the later with a share that goes from 0 to 1 over the step (`MIX`), and the past averages them; in it matter goes on from the earlier with its velocity,
  or back from the later. The front volume has no past: there each sample of a ray sees one of the two, each of its own, and an eighth is skipped only if both
  hold nothing, so one ray gives the mean of both. The ground's shadow takes the mean too.
- The lumps are read in the solution that the ray sees, like the matter: a parcel goes on from the first with its own speed and back from the second, so both have it at one place, nearly where the gas speeds up, and nothing is worked out for a frame.
- One table of bricks serves both. A brick made meanwhile takes what its parent shows of each (`halves.csh`), in its ground too, towards which matter thins, and has its own light with the next solution.
- So the solver runs ahead (`Pairs`): a step whose works the frames share is begun three frames, .05 to .1 s, before the time shown reaches its beginning, and is done by then. None begins over a
  solution that was not shown yet: where preparing takes several frames each would else take the place of the last, and the smoke would stand still. Too late, the rest of a step comes in one frame;
  but where frames are longer than 25 ms (`eases`) the solver makes up what it is behind, under a second, by 15 % more than the time that goes: 1.3 steps in each frame held 27 frames a second for
  a second and a half after a burst over a town, and half a second less of smoke is not seen.
  The moment shown is behind the clock as much and goes on with every frame (`shown`).
  Sources are laws of their age and are asked ahead. What bursts while the solver is ahead gives at once what it owes, and is seen from the next pair on: in smoke that stands (steps of .1 s) at
  most .15 s after the flash and whole after .2 at 60 frames a second, .05 s later at 30 (computed). A solution that comes late leaves the last one going on with its velocity.
- The frames of a step share its time on the card, not a list of shares: how the works compare depends on the card and the bricks, so the card stamps each work and `Costs` keeps its usual time
  (`works=` in the log). The light of a solution comes in the last frame, after the works, and counts there. A work is not divided: a frame may have half a work more than its part.

## March, past, composite
- What light meets in a cell (soot, dust, water by their colours and weights) is summed once a step into one volume (`look.csh`); a sample reads it
  in place of the matter's two.
- One jittered ray for every fourth pixel of the half-resolution picture, another of the four each frame (`sparse`), from brick to brick by their links; eighths of a brick that hold nothing are
  skipped (`walk.glsl`). Coarser levels begin at a dithered range.
  After the light every eighth passes what it holds up to all above it (`raise.csh`): the ray comes down from the coarsest brick, and that one's own cells do not know of smoke in a room apart.
- **Fronts.** A step of half a cell cuts lobes finer than itself at random depths; averaged over frames that looks like brush
  strokes. So a step that turns out too opaque is taken back and repeated in short ones (down to .08 cell); every ray finds the
  same surface. A faint sample may not stand for a long step either: the limit is an optical depth of .1 at the front, more
  as less is seen. Deep in matter steps grow again.
- The detail is a third of the march on a card. It is left out behind nine tenths of cover, and its own shade where a sample gives under 3 %:
  a tenth of a brightness step of 255 near, two tenths in a raid. Measured dearer and not used: noise from coarser levels of the texture, one flat
  loop of samples, the tilings read by index, a brick's record kept from sample to sample.
- **On a card that falls behind** the picture has fewer rays (`Screen.rays`, `Relief.rays`): fewer pixels in the same textures, down to half as many each way. The past goes on, read by its place on the screen (`LAST` in
  `resolve.csh`), and detail finer than a pixel fades by its own law, so a change shows neither in shape nor in light, only in how sharp the folds are. Rays go first because that is seen least: longer steps of a ray eat thin smoke, and light refreshed later
  stands still while the smoke moves. The front volume keeps its size, for others read it.
  All rays and short steps on the left, a quarter of the rays on the right, below with steps of .1 s too (a missile after 1 and 2 s): ![weak card](weak-card.jpg)
- The past is found by the matter's own motion, so the distance a ray reports is never behind the eye: a step back from a dense front stops where the march
  began, or a view from inside loses its past and shows dots. The motion is stored as an offset: a place in half floats is a fifth of a pixel
  off, and a still picture gathered that way breaks into blocks.
- The jitter pattern wanders from frame to frame: a pattern that stands leaves its columns as stripes in dense haze. The past is
  judged by a window of 5 x 5 pixels: the four fresh neighbours alone cut it into scales. With one ray in four pixels that window holds 4, 6 or
  9 rays by its place among them, so its bounds jump from pixel to pixel, and grain in dust that moves close to the eye was cut to them: a net of dots.
  There (a pixel of the half picture under 3 to 8 cm) a soft window 13 pixels wide judges, but only where rays are grain: a ray differs from the next as much as from any.
  Where neighbours agree there are folds, and the wide window blurred them (at 20 m 0.42 of the detail kept for 0.57; with this test 0.55). With
  time held (.4 s on) and the eye still nothing gets it. The nearest matter among the rays beside finds the
  past for them all: by its own ray a pixel whose ray slipped by a near lobe had none while its neighbour had one, and old and new picture stood as a net
  when the head turned. What crosses the screen fast (from .01 to .04 rad a frame: 4 to 16 pixels of the half picture at 1080) has it without that test: no fold is seen there, and edges of lobes pass for them. There the past is also held close to the window: pasts of near and far lobes side by side are a net too. With no past at all the whole window gives the picture, or a lone bright ray is a dot.
  Thin haze that flies past the eye before a far wall of dust calls the wide window too. A ray that ends in the far wall and one that goes on into the sky are not averaged then, nor is a past
  judged by both (`apart.glsl`): the wall was smeared over the sky, the haze came late along its edge, and the true sky stood there as a bright broken line ([before, after](edge.jpg)). That haze is near is read from the
  nearest matter of the group of rays: a ray itself tells the mean distance of all it crosses. Rays that stop at different things are joined only where the further one meets hardly more
  matter (`alike.glsl`), or the sky shines round every chip in thick dust. That the matter stands before the nearer thing is enough, close to it too, and the composite asks the same (`hidden`):
  or smoke is cut by a straight line where the drawn land ends in the fog behind it (lab, `brink`; [before, after](land-edge.jpg): the bunker-buster at 3 and 5 s in the game, two different strikes, a missile and a wall's corner in the lab). The wide
  window is counted once a ray, a quarter of the pixels, in a pass of its own (`wide.csh`) and only in tiles where matter is near; the join reads it at the four rays around a pixel. Memory
  shared by a group of pixels, to read rays once for all of them, cost a card more than every read it saved: 1.4 ms a frame with no smoke in view (RTX 4060).
- **Outlines in motion.** The outline of a young mushroom's cap goes twice as fast as the gas in it, so its past is always behind and lies where the window of this frame's rays holds it. So the window's rays count by a quadratic B-spline as wide as
  three of them (`bell` in `resolve.csh`): the mean and the spread go evenly from pixel to pixel wherever a pixel lies among its 4, 6 or 9 rays. By plain counts the bounds jumped with that number, and the cap's edge was stairs of 2 and 4 pixels
  ([before, now, all rays](cap-edge.jpg) at 10, 25 and 60 frames a second; what lies near is as it was: [a strike, a turning head, the land's edge, a wall](outline-near.jpg)). The past gives way towards the window's mean, light and cover by one share: each held to bounds of its own they came apart, red and green dots on the edge. The motion of
  the densest ray beside, taken for the whole edge, gave nothing more. Check: lab, `rim`.
- Far ground seen at a slant ends one ray a tenth of its way further than the next, so rays and pasts belong together there by the height they end at, not by the distance (`ground`, `resolve.csh`).
  By the distance alone each lone ray of far dust's foot shows as it comes: 125 pixels a frame light up for one frame alone, by the height 4 (lab, `surge blinks=`).
- An empty place beside matter costs one read: a node knows the densest matter two cells around, and the ray skips them.
- New pixels start from their neighbours, not from noise.
- The composite weighs the four rays by the surface behind them, only as far as the matter reaches that surface; where the matter hides both surfaces
  alike all four count. That fades out as the further one meets more behind the nearer one's end (`pastEnd`: it lets less through and sees its matter further off); and the more their cover differs, the further before the nearer surface the matter must stand (`WELL`), for dust that hugs a wall lay in dots on its corner. Else the sky behind a chip in dark smoke draws its outline.
- The game's layer quads stand among the matter: `fx.fsh` reads the front volume at their depth (`MatterPass.bindFront`,
  `matter_front.glsl`), so a trail behind the cloud is hidden and one in it fades.
  The volume is coarse, so it only gives the share of the matter that stands before the quad; shape and light are the
  composite's own picture (`matterFrontSeen`). With the volume's light alone a fireball behind soot showed as a smooth disc in it.
- The shadow is drawn in squares of 384 texels across the sun (`MatterPicture.shadow`, `shade.csh`): one round all the matter, and once that is
  over 1.5 times as wide, squares round the eye of 96, 384 and 1536 m to a side before it, each fading into the next. With one alone, two strikes
  3 km apart drew the shadow at the eye in cells of 16 m, a dark patch with straight edges. A frame draws only those in use: one for a lone cloud. As the
  widest grows its cells go over to twice as wide ones within a second (`MatterPicture.level`; a texel's way is then read twice): done at once, the shadow leapt out from under every puff.
- In a great burst what stands in its dust or above it also loses the sky's light the dust hides (`roofed`), and is veiled by the finest dust in the dust's own colour and light
  (`HAZY`, `DUSTY`, presentation; the colour is the right half of the shadow's squares). The veil is of the surface (`Screen.shadow`), not of the matter: a spark before a ruin is not in it. By the sun's shadow alone ruins stood grey and sharp on the brown, as if cut from paper.
- The shadow takes only light the surface has from the open sky (`Behind.open`, in the game `OpenAir`): nothing in a room, and
  lamps keep theirs.

## Pictures
Strike at 1 s, 4 s in low sun, 2 s at night with a fire inside, 6 s: ![strike](m2-strike.jpg)
House, 50 kg, 2 s, from 40 m and at the pit: ![house](m2-house.jpg)
A Shahed's burst in the game at 1.2 s, day and night: ![game](m2-game.jpg)
In the game's views (CPU renderer; Photon with its `SH_SKYLIGHT` off, which that renderer cannot compile): ![views](m3-views.jpg)

## Cost
Texture reads, counted by `check count=1` (strike of 150 kg, 210-300 bricks); the lumps' place in the other solution adds a tenth
(calm cloud: 122 to 134 a pixel from the middle distance, 130 to 146 near):

| view | a ray | a ray that meets matter | rays in matter |
|---|---|---|---|
| 25 m | 280-290 | 280-290 | all |
| 90 m | 135-185 | 245 | 36-66 % |
| 500 m | 13-24 | 225-245 | 4-8 % |
| inside | 165-315 | 165-315 | all |

At 2560 x 1600 a frame has 512 000 rays: about 150 million reads with matter over the whole screen, 70-95 million at 90 m. The light
takes 130 reads a node (a node in lamp light up to 19 more steps: 7 of the box, 12 of the way; by count, not measured), 31 a cell, 27-39 million for 210-300 bricks, once a step. At 50-100 billion filtered reads of a half-float
volume a second (est., RTX 4060 laptop) that is 1.5-3 ms and 0.7-1.9 ms a frame, and 0.3-0.8 ms a step; `run.sh strike … bench=1`
measures it on a GPU.

## Memory on the card
`MatterGl` counts every texture and buffer it makes; the count is `held` in the log line `[matter] t=…`, and `run.sh bench` prints it
without a view (`memory on the card`): measured at 320, 448 and 640 bricks.

| Effects quality | Bricks | Cells | By the brick, 0.59 MB | Fixed | Together |
|---|---|---|---|---|---|
| LOW | 320 | 1.3 M | 188 MB | 59 MB | 247 MB |
| MEDIUM | 448 | 1.8 M | 263 MB | 59 MB | 322 MB |
| HIGH | 640 | 2.6 M | 375 MB | 59 MB | 434 MB |

Moving solids add 23 KB a brick (7, 10, 15 MB), made with the engine. Fixed: waves, noise, page table, shadow map and the buffers of the sources. Each view adds its frames: 20 bytes a pixel, 81 a half-resolution pixel and the volume in front of things, in all 41 bytes a pixel: 16 MB at
854 x 480, 82 MB at 1920 x 1080, 162 MB at 2560 x 1600. A brick: 365 KB are 18³ cells (one of its neighbours all round) of 64 bytes
(two copies of velocity and of the two matter volumes and the vortex force in half floats, pressure in a full one, block faces), 91 KB
a solution what light meets in each cell (`look.csh`), 139 KB the picture's nodes, most of them of two solutions, 8 KB what passes between levels.

The setting's count is the most. Before an engine is made the driver is asked how much of the card is free (NVIDIA and AMD tell), and it takes as many bricks as fit beside 300 MB
kept for the game, 256 at least, and from the first front that throws in a session on also beside the 215 MB of its grains (`Matter.meets`; an engine at work is not made anew for it, so they come out of the 300 MB) (`MatterMemory`; graphics without 2 GB of their own that say so count as not telling): a card that runs out moves textures to and fro and holds frames, larger cells do not. The log says `bricks of`.

Nothing is made before the first strike. All of it goes when the air has been clean for 3 minutes (a salvo's rounds share one
engine), when the player goes to another world or leaves, and when the engine is switched off; the log says `[matter] <why>: N MB freed, 0 bytes held`.

## In the game's frame
`MatterPass` has the engine (`Matter.draw`, `MatterDraw`) draw the picture in the effects layer, after the world and after a shader pack's passes, under the layer's quads.
- **The world's state.** `GlKeep` reads every binding and switch the pass touches and puts it back; a sandbox run (`INCOMING_MATTER=exact`)
  compares after each frame and logs `[matter] left changed` when anything differs.
- **See-through blocks.** Matter behind glass, ice or water is seen through the pane's tint, matter before it lies over the pane: `SceneDepth.glass()`. The
  front volume says only how the picture divides at the pane (`before` in `composite.csh`), so nothing changes where all matter is before it. Its rows are
  16 pixels tall: under water, matter close to a surface seen at a slant divides with a blurred edge. With a shader
  pack and in camera feeds such blocks hide the matter, as every effect of the layer (`client-fx-passes.md`).
- **A cloud that is not the engine's, with the engine's gas inside it** (the nuclear fireball). Rays go on through it and keep what they had met when they came to its face (`stops`, `met` in `march.csh`;
  `face.glsl`), as at a flame; `beforeFace` in `composite.csh` takes the mean of the rays around. A step of a ray ends at a flame or a face, and nothing is before one the eye stands in: a sample counts for its whole step, and one that chance put before the face told all the smoke behind it, dark dots over a flash (`run.sh within`). The front volume cannot divide there: a slice of it is a third of its distance deep and sixteen
  pixels wide, and it knows no fire, so smoke before a white ball changed its strength at the edge of the engine's fire inside, a disc within a disc. Rays that end at the face, some by chance while the
  ball gives way, are worse: the picture sparkled for a tenth of a second and far land showed through the ball. A flare in the eye is dimmed only by what stands before such a ball (`fx.fsh`, `closed`).
  The volume has 37 slices, to 15.6 km: past the last everything stands before everything, and with 32 (4 km) a burst seen from ten kilometres had its dark column over its ball.
  What of the picture is white hot (`blaze` in `composite.csh`) is seen through such a cloud wherever its face is, never dimmer than alone. Without
  it burning gas stood grey while the ball before it gave way to it. A cloud that lets nothing through yet hides it: gas that burns white in places stood on the
  whole ball as white pillars. The mist of a condensation ring behind such a ball takes none of its light (`ringLaid`, `fx_rings.fsh`): it lay across the ball as a dark band ([before, now](ball-ring.jpg)).
- **The world's fog.** Fog that begins well before the edge of the drawn world (under water, in lava, in the Nether, blindness) hides matter as it hides
  blocks (`FOG` in `march.csh`, `FxFrame.Fog.thick`); and takes its shadow from what is hidden too; fog that only closes the edge does not. A world without a sun has no shadow of the matter.
- **The colour of a shader pack's air** (`PackAir`, `FarAir`; the sandbox's `diag packair=0` leaves the game's fog colour). The pack's haze never touches the matter, and the game's fog colour, which a pack ignores, made of a far cloud
  in rain a flat violet cut-out. So far matter fades to the light of the pack's own far air, read from the pack's finished picture before the layer draws: 96 x 54 of its pixels and which of them are sky, some 16 times a second,
  some frames late and never waited for. It is the light of the lowest sky over the land, by sixteen ways round the eye in the world (`Sky.round`, `AIRS` in `march.csh`), so it is the same whichever way the eye turns; a look over a
  hill, where the sky is darker, is left while a better one is remembered. What was read is kept as a share of the open sky's light and given up as that light changes: a dawn's horizon is no such share of the day's. In rain, with that thickness, the cap of a far cloud is one even patch of the horizon's light, a
  little paler than the sky behind it: [rain and sunset, Photon and BSL, before and after](pack-air.jpg).
- **The thickness of a shader pack's air** (`LandAir`, `PackAir.PART`). Near the ground a pack's air is some ten times thicker than ours, and low: under Photon at noon land 3 km off keeps a twentieth of its contrast, and smoke beside it kept .85 to .9 by our
  air. The land in the small picture tells colour, thickness and height together: with distance it goes over to one colour. Every law (air that thins to a third in 12 to 600 m, 22 thicknesses) is asked how well it explains the land, and all answer by how likely
  they are. So neither comes without the other, and blue sky over a hill is not taken for an evening's haze. Smoke takes the colour and the height as they are and .35 of the thickness (presentation, the owner's choice: by all of it a strike at 3 km is almost gone): under
  Photon some .57 of a strike's contrast is left at 3 km and .3 at 6; the foot of a far mushroom sinks into the haze, its cap stands over it. It goes over in 3 s and is kept while the eye turns or looks through binoculars; where no land is seen over some hundreds of
  metres ours stays. That air has the far air's light from the eye on (`NEARS` in `march.csh`), not daylight's. Our picture holds back what is over .6 of white and the pack's is shown already, so the light is told so much brighter (`FarAir.lifted`).
  Thin smoke, the nuclear ball and its rings take the same air. Heights are kept as the world's, and every view works out the air at its own eye (`FarAir.thicken`): an eye that rises leaves low air on the land. What is seen at the sea's level is not
  asked: water seen flat gives back the horizon, which reads as haze. Not followed: fog of a pack that is darker than its sky (Photon's rain); a lake high over the sea is taken for land. [By our air and by this](pack-air-thick.jpg): Photon, 3 and 6 km, noon and evening.
- **The white of a shader pack's picture** (`PackWhite`, `Sky.white`, `WHITE` in `march.csh`; `diag packwhite=0` leaves ours). The matter is lit by the game's sun and sky, and the pack tones its picture and colours its evening by laws of its own: in
  a late evening under Photon spray showed 223 207 183 on a card, where the brightest clouds over it showed 186 148 115. So how white that picture shows white matter is read from the same small frame: the bright tenth of its sky, which is clouds or else the low
  air, by the way it is seen, 20° and more off the sun; half as much light again for a thick cloud in the open (by the brightest places of those clouds), never more than by ours and never under half of it, which grey dust shows. It stays while no sky is in view, goes over in 2 s, and is measured against our light of the hour and the weather alone, without lightning or a potion. A world without a sky has ours. It is a share of the daylight, by colour, and goes by how much light the matter gives back: albedo up to .55 (soot, smoke, soil) keeps its light, from .93 on (drops, snow) has
  all of the pack's white, pale dust stands between. A fire's light on the matter is left, and so are the great clouds and waves of a detonation. (but for the white spray of such a wave where the front volume parts it at glass or water, which cannot tell it.) Where clouds are as white as our spray, as under Photon at noon, nothing changes. A frame taken before Photon has smoothed its clouds over some
  dozen frames shows them as a dark weave, a fifth darker than they are: let the moment stand before it is measured. Snow and water at noon, in the evening and at night, before and after each: ![the pack's white](pack-white.jpg)
- **The land its edge's fog has hidden** (`reach.glsl`, `SceneDepth.edge`). Over the last tenth of the drawn land the game's fog gives it the sky's colour, and its depth is solid still: a tower there cut a sky-coloured hole into the smoke
  behind it, and under the foot of a strike on it ran a pale line. So rays go on past land the fog has begun to hide, and `composite.csh` lays that land over them by what the fog leaves of it: `before` divides the picture at the land as at a pane. Its
  shadow goes with it. What reads the picture by depth counts on past such land too (`matterPast`, `matter_front.glsl`). Only the matter does so: light on the ground, glare and flames go by the land's depth. Not under a shader pack or with an LOD mod, whose fog nobody tells. Flat land that ends nearer than the smoke's foot leaves the strip between them
  in the fog's colour: that is land not drawn, and nothing of ours is painted there.
  A strike on that edge and two towers before one, before and after: ![hidden land](hidden-land.jpg) Lab: `brink`.
- **Time.** The past is found by the time of the matter, not of the clock: with `/tick freeze`, a pause or a slow `/tick rate` the picture stands and
  sharpens. The past is dropped where the eye was put elsewhere (over 8 m in a frame and faster than 1000 m/s): a camera on a projectile keeps it.
  Where the sixteen pixels round the place it is taken from see the scene at one distance it is read by a curve (Catmull-Rom, `resolve.csh`): read evenly it is blurred anew by every frame, and slow far matter in motion lost a quarter of
  its folds of 2 to 4 pixels against the same matter standing still. Where the ground or a wall behind it changes, and in grain close by, the even one stays.
- **Other views** (camera feeds) have their own `Screen` and past (`ViewState`) and never step the engine. Their time counts in the frame's cost.
- **Another world, a seek of a replay, leaving:** `Matter.reset` or `leave`; nothing of the old world stays, its level included.
- **A leap across the world:** the engine's origin stays while matter is in the air. Over 65 thousand blocks from it (`Matter.far`) floats are too coarse, so what was left behind is dropped and
  what is near the eye begins anew at a new origin.
- **Effects quality OFF** leaves only the sources given by `Matter.keep` (a detonation's cloud), at LOW: the switch, either way, frees the engine and gives what is
  left anew at its age; other sources and bodies are refused, and without a kept cloud, in the air or coming, nothing is held but the programs.
- **Off.** Without OpenGL 4.3 or on nouveau (`Card`), after a stall of over a second (`MatterCost`, `GpuWatch`) or an error (a shader, no memory) the engine frees all
  and stays off until the game restarts: one log line `[matter] off for this session: <why>` and one chat line (`incoming.matter.*`), which
  the guide's FAQ describes. No older model takes its place. After a stall, which may be another program's, only
  the programs stay and nothing runs; it comes back in its coarsest cells after a minute (two the second time, never the third) once 600 frames in a row were under 50 ms (`MatterDraw.Rest`).
