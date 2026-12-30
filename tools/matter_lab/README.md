# Matter lab

`strike.py` and `house.py` run a prototype of the matter engine's solver and a simple renderer outside Minecraft (OpenGL 4.3 compute; Mesa llvmpipe on the CPU is
enough), so a law or a source can be tried in a minute. The equations and their reasons: `docs/design/matter-engine.md`; sources: `docs/design/matter/sources.md`.

```sh
apt-get install -y libegl1 libegl-mesa0 && ln -sf libEGL.so.1 /usr/lib/x86_64-linux-gnu/libEGL.so \
  && ln -sf libGL.so.1 /usr/lib/x86_64-linux-gnu/libGL.so                       # cloud container
MATTER_LAB_OUT=/tmp uv run --with moderngl --with numpy --with pillow tools/matter_lab/strike.py   # 9 s of a missile strike, ~2 min
MATTER_LAB_OUT=/tmp uv run --with moderngl --with numpy --with pillow tools/matter_lab/house.py    # open and closed house, pit
```
`lab.py`: `Sim(cells, cell size, wind, open_cells)`, `step(dt, sources, wave)`, `view(...)` (a frame), `stats()` (total matter,
largest speed and divergence, height). `strike.py`: how a source is written. Shaders: `shaders/`.

The engine itself, with the mod's own sources (`client/matter/source`) and its own shaders, runs in `run.sh` (devtest `StrikeLab`, `LabScenes`):
```sh
tools/matter_lab/run.sh strike /tmp/out weapon=missile ground=turf end=8   # grad, shahed, missile, buster on any Ground; sheet at 0.5 … 30 s
tools/matter_lab/run.sh house /tmp/out weapon=shahed ground=sand end=4     # closed house, open house, pit, wall
```
A line every ten steps gives what the sources put in (soot, fine dust + the wave's, coarse + the wave's, heat) and what the engine
holds. About half a minute of CPU for a second of a missile strike; keys below.

## A strike or a detonation: the game's own code
`run.sh strike`, `house`, `film live=1`, `fire`, `late`, `launch` and `mushroom` make nothing of the cloud themselves: the events are the game's (`Struck`, `Detonated`), and the game's `Matter` steps them (`LabPlay`), with its seeds, steps, wind, cells and bricks (448, those of the MEDIUM setting); a detonation ages by the game's own clock. So what they show is what the game does, but for these things:
the land is flat, a scene's walls, or as `relief=`, `town=`, `map=` (a square of shorts 16 m apart, `origin=` of the grid), `pit=` say, no crater is dug and nothing falls or breaks; fires that a strike lights are not there unless `fires=` names them; every step is waited for, while a game that falls behind takes longer steps and larger cells; the sky's light is the lab's.
How close, on the CPU, matter of the same cells: a Shahed and a missile at .4 s .2 % at most, a 15 kt burst at 1 s .2 %, and 1 % in the few cells of level 4 (two runs of the game itself part as much).

- **A strike seen in a game:** its log says `[matter] in the lab: tools/matter_lab/run.sh strike <out> weapon=… seed=… eyes=…`. Run that line, with `end= shots= states=`; of a raid the log tells the first ones only.
- **A strike by hand:** `weapon=` or a bare charge of `kg= fuel=`, `ground=` (`earth=` and `land=` where the strike's own ground is not what lies round it), `high= way= raid= under= soaked=`; `wind= windz=` (low air, m/s). `slots=` and `few=` are settings of the player's, `angle= conf= load=` and such trials: the log says that they are not the game's. `dt=` and other words of the game are errors.
- **A burst seen in a game:** its log says `[matter] in the lab: tools/matter_lab/run.sh mushroom <out> kt=… seed=… eyes=…`. Run that line; the eye counts, for the cells go by the distance from it.
- **A burst by hand:** `kt= hob= size= x= z= base= wind= windz=` (low air, m/s) `seed= wave= earth= fires=`; the eye by `dist= azimuth= stand=` as in the sandbox's `cam`, or `eyes=x:y:z`. A word it does not know, or one that is the game's to say (`dt=`, `vast=`, `finest=`, `turn=` and such), is an error.
  `slots=` is a setting of the player's; `angle= rolls= stable=` are trials, and the log says that they are not the game's.
- **An ICBM's launch:** `run.sh launch <out> dist=160 stand=12 end=90 shots=3:4:20 states=4 cams=62/45 light=noon`, by the sources of the game's flight (`Jets.struck`, `Jets.trail`); the thin tube is only counted. A line a second: bricks by level, whose they are, smoke a metre of height by bands
  (`cams=` height looked at/field of view/distance, `burn=` s, `slots= few= angle= wind= windz= ground=`). Near by, the first seconds take minutes each; from 1500 m a second takes ten.
- **Whose dust is where, and which way it came:** `air=1` writes the dust and the air's speed round the eye to `air.bin` each second (added to what the folder has; 128 by 128 places 64 m apart at eight heights, little-endian floats: `LabAir`), `dye=wave/bank` gives one giver's dust
  red and another's blue (`wave`, `bank`, `stem`, `soil`, `gas`, `cap`; all other black), which the flow does not know of (soot, drops and spray have no colour; only the rounding of the last bit differs); `alone=1` leaves out the cloud and the fires, and the wave runs by itself. A run so dyed is for its numbers, not its pictures.
- **A city in its way:** `quarter=x:z:side:tall:seed` puts houses of real blocks with rooms, windows and flues on the land (the low corner at the world's x and z on whole chunks); they stand solid until `opens=` s, and `breaks=` pieces a step fall behind the wave;
  `apart=` is how many steps apart the bricks hear of it, at most, and `last=` how many later each coarser level does, as the game's do, which reads the coarse ones last (both 0: all at once, which hides whatever comes of that). `tell=300` prints each step's fastest air and worst leak, and where it is faster than so many m/s what stands there.
- **What a burst over a town costs:** `hearths=n` fires on every storey of the n houses of `quarter=` nearest to the eye, `tally=from:to` the mean bricks by level, `tight`, steps and parts of steps a second between those seconds (`small=` the most bricks of cells up to 2 m, `wide=` the least `tight`, `parts=` the most parts a second, or it fails), `rooms=0` the same as if nothing were under a roof.
- **Pictures and numbers:** `shots=` seconds, `cams=height/zoom` a shot (a third number turns the look so many degrees right of the burst), `light=morning haze=` (`glow`: an evening with its light behind the burst, as in the reference of the nuclear wave), `run=24 per=3` the last steps before a shot frame on frame as the game draws them, each kept with `film=1` (a take for `wave_passport`); `where=2` where the bricks are, `ages=1` the wave's dust by its age since the front; `where=1 since=` the fastest air beside the ground and how broken the matter is; `states=a:b` kept at these seconds, `state=` goes on from one.
  A state of the game goes on too: `INCOMING_MATTER_STATES=6,12 INCOMING_MATTER_STATES_TO=<folder> tools/sandbox.sh start`; it needs the burst's own words and `slots=` with the game's number of bricks.
  `film=` seconds from a state on, `fps=` a second, by the first of `cams=`: `f000.png` on, frame after frame with its past as the game draws them; `truth=24` the last instant again in so many frames of all rays.
- **Whether its shape goes by the frames:** `shape=3:6:10:20` measures the cloud at these seconds (`LabShape`: height, cap, stem, the room it fills; `shape-<s>.bin` has how thick it stands before the sky, from the south and from the west). `rate=15` draws so many frames
  a second, whose steps are then the game's own (`LAB_OPTS="-Dmatter.exact=false -Dlab.hidden=true"`; what the processor takes to prepare a step counts for nothing); `hold=.1` makes every step that long (not the game's). `like=<folder of another run>` compares with its shapes and fails where over 2 % of the outline is of one alone (60 and 15 frames a second: .9 at 10 s, 10 frames a second: 2.3 at 20 s); its first 8 km of height are measured, under two minutes of 100 kt.
- **A puff that comes from nothing:** `afloat=` s, from then on every step is asked for matter that came in clean air away from any, and fails if there was; a line for each with its place, height and cells (`LabAfloat`). From a time when the cloud itself has begun.
- **Whether that still holds:** `tools/matter_lab/same.sh [seconds] ['nuke 15 ground'|'blast missile']`, a strike in the game and the same in the lab, cell by cell (three to five minutes). `run.sh same <out> one= two=` compares any two states. Walls, air and matter are judged by level, each kind of matter (soot, dusts, heat, mist, grains) by itself over all levels.

The scenes below that try the engine itself (`surge`, `rooms`, `bodies`, `bench` and such) step it by themselves: they judge its laws, not a take.

- **A strike after a burst:** `states=119`, then `state=… strikes=120/grad/0/4870 dist=5000 azimuth=0 stand=2 shots=121,123,130`, and the same alone with `burst=0 strikes=1/… shots=1,3,10` (its seconds run from the strike): a line `OUTLINE` a shot, how high and wide its smoke is, over how many m its edge fades, the longest upright piece of its left and right side, its cells and `tight`.

## The engine itself
`run.sh` runs the mod's engine and picture without the game: `mod/matter/src/lab` is the engine's own lab, built without Incoming (`MatterLab`, `LabExamples`), `StrikeLab` and `LabScenes` in `mod/src/strikeLab` add our strikes; `NOBUILD=1` skips Gradle.
```sh
tools/matter_lab/run.sh strike /tmp/m end=9                          # or house; saves strike-<seconds>.state and pictures
tools/matter_lab/run.sh hour /tmp/h minutes=60 quiet=10 save=/tmp/h/hour.state   # an hour's play, ten quiet minutes, a late blast: fails if the old smoke stays in the air or the store, if the account of matter does not close, if the late blast has coarse cells; long steps and wide cells (dt=, finest=), so not for a look
tools/matter_lab/run.sh hour /tmp/h minutes=0 haze=20 dt=8 finest=5 rays=1   # the same with an evening's haze given at once, minutes of computing; rays=1: what the eye still sees of it
tools/matter_lab/run.sh puff /tmp/p finest=4 dt=2 minutes=15   # one cloud in the wind: its spread beside that of measured plumes, and how plain it is to the eye
tools/matter_lab/run.sh view /tmp/v state=/tmp/m/strike-2.0.state view=near,mid,far,inside light=day,low,night,dull,back width=1280
                       # light also noon, evening, dark: the game's own light and display (judge colour by these)
                       # house also room, pit, top, cell (a strike in a closed room: given against held); crop=30: field of view; eye=0:14:-70:0:12:0:70: eye, target, field of view; frames=8; on=1.5: go on first; save=<file>
                       # ball=x:y:z:radius:r:g:b: a fire among the matter. States of one call are of one scene
tools/matter_lab/run.sh film /tmp/f state=… move=turn|walk|still     # frame by frame, how far from a 64-frame picture
tools/matter_lab/run.sh film /tmp/f state=… live=1                   # 60 frames a second, the matter goes on
                       # move=pan degrees=120: a second; eye= as in view; truth=20: the last instant again, 20 frames of full rays
tools/matter_lab/run.sh seam /tmp/s weapon=missile view=near from=.5 seconds=.3   # what the picture leaps by where two solutions hand over to the next two, beside what it moves in a frame (state=…; even=1: how even it goes between them)
tools/matter_lab/run.sh fire /tmp/f fire=oil from=3 seconds=4          # a steady fire at 30 frames a second (fps=; or weapon=missile view=near from=.4; state=…); then `uv run tools/matter_lab/jumps.py /tmp/f`: whether the pattern changes all at once
tools/matter_lab/run.sh town /tmp/f                                 # hearths and blasts seen in cells coarse= times wider, as a crowded sky has them (or few slots=, a real shortage); then `uv run tools/matter_lab/jumps.py patch=.25 /tmp/f`: whether a part of the smoke goes at once (hearths= strikes= every= spread= watts= from= seconds= state=)
tools/matter_lab/run.sh check /tmp/c state=… count=1                 # texture reads a node and a pixel, on a solution's time and between two, samples (taken back, in holes, in clear air); define=A,B_.1
tools/matter_lab/run.sh check /tmp/c state=…                         # matter with and without the detail, front volume against rays
tools/matter_lab/run.sh fall /tmp/f                                  # every kind of matter falls through the levels: fails when 1 % is lost or made
tools/matter_lab/run.sh unheard /tmp/f                               # houses open while gas is given, and the coarse bricks hear of it late= steps after the fine ones: no jets (log=1 step by step; off= times as fast as with all told at once)
tools/matter_lab/run.sh raid /tmp/f end=6.5 mixed=100 late=1 chunky=1 every=0 hearths=5 relief=60 city=90 cx=-90 cz=930   # an evening of play: strikes every= s, hearths= fires, nukes=s:kt:m, gaps=s:length:strikes, over houses, hills or caves whose bricks are read late and unevenly, as the game's are: fails when the air runs away (most= m/s) or smoke is made; haze=20 in a full sky, look=5 where it leaks; words: the header of LabRaid
tools/matter_lab/run.sh walls /tmp/f place=house rock=1 size=5 hole=0 tnt=1 coarse=64 limit=0      # what of an explosion's soot and dust is outside a cave, house, tunnel or stairwell, by its true blocks (hole= its opening, coarse= how much wider the cells are, eye= deep= crowd= grow=s:times away=s:m back=s opens=s:blocks late= shots=)
tools/matter_lab/run.sh corner /tmp/f                                # a far source beside a corner of the coarsest cells: its smoke stays with it
tools/matter_lab/run.sh hills /tmp/f                                 # wind and fires over hills in coarse cells: no air is lost in cells that hold hardly any
tools/matter_lab/run.sh mushroom /tmp/f kt=15 hob=0 dist=1900 stand=80   # a detonation as the game has it, below; storm=1 its fire storm, map=h.raw a real land
tools/matter_lab/run.sh swept /tmp/f                                 # dust that lies on a street once (kg=): after a blast in a shut yard, after one in the street, for a joiner told newest first; a minute
tools/matter_lab/run.sh joined /tmp/f                                # a player joins `late=` s after a small burst: its cloud is whole in the next frame, and its past is run once
tools/matter_lab/run.sh gap /tmp/f gaps=10                         # fires and a burst's cloud after a gap in the clock that no step was taken in, against an engine that ran through it: the same matter, height, place and width, in as many steps for any gap (from= wind= hearths= only=0|1)
LAB_OPTS="-Dmatter.exact=false -Dlab.hidden=true -Dlab.leap=held" tools/matter_lab/run.sh gap /tmp/f only=1   # the same leap frame by frame, pictures leap-*.png: steps in a frame, and whether the picture stands until the end; lab.leap=free: all in one frame
LAB_OPTS="-Dmatter.exact=false -Dlab.hidden=true" tools/matter_lab/run.sh slow /tmp/f gaps=5,37,145 card=5   # the smoke's age on a weak card whose time is reckoned, not measured: hidden (still=1: the client stood still; gaps=0: ordinary play, bursts=1), card= ms a brick, thread= us a piece of what prepares a step, log=1 each frame; fails over 1 s behind
LAB_OPTS="-Dmatter.exact=false -Dlab.hidden=true" tools/matter_lab/run.sh slow /tmp/f gaps=0 weighs=1 card=.6 bursts=.3 hearths=3 seconds=16   # seconds of smoke a second of play on a weak card (line LAG), with the cells, steps and rays it gives up as in the game: card= ms a brick (64 bricks at .6 cost what 350 do on an RTX 3050 laptop), kt=15 from=0 dist=400 slots=96 card=.36 a great burst from its flash on, game=900 one frame a second
LAB_OPTS=-Dlab.bound=true tools/matter_lab/run.sh strike /tmp/m end=.6   # any scene: whether every program writes only into the engine's own buffers and images, with foreign ones beside them (Bound); its last line
tools/matter_lab/run.sh grounds /tmp/f                               # a small burst alone, then with a pinch of dust from `from=` s on over ground `high=` m higher: the air under its cloud rises as fast (log=1 step by step)
tools/matter_lab/run.sh draught /tmp/f where=1                       # a burning quarter in coarse cells: draughts between houses keep their speed; where=1 the fastest air beside walls by level
tools/matter_lab/run.sh sides /tmp/f                                 # one push on the air over several levels: as fast where finer cells begin as where they end
tools/matter_lab/run.sh even /tmp/f                                  # an even wind over flat ground stays even across all levels while bricks come and go (base= height of the ground, finest= far=)
tools/matter_lab/run.sh mirror /tmp/f                                # a town in the wind and the same in a mirror: the air does the same (steps= town= push=; cell=l:x:y:z what a cell has at every step)
tools/matter_lab/run.sh calm /tmp/f                                  # a great cloud at rest: its lumps smooth by the law of their cells, however short the steps (dt= end= angle=; log=1 by height)
tools/matter_lab/run.sh sunny /tmp/f                                 # a cloud under a sun in the zenith from three sides: all of its upper half is lit (dust= angle= off=)
tools/matter_lab/run.sh brink /tmp/f                                 # smoke before the edge of the drawn land, from five places: beside the same picture without that edge no line is seen in it (soot= dust= off=; `film`, `fire` and `mushroom` take ends= blind= for the same land)
tools/matter_lab/run.sh rim /tmp/f                                   # a dense cloud rises before the sky by pace= half pixels a frame, its gas by half of that: its outline is no stairs (off= % of it at most over half a pixel from a smooth line; pace=0 what the cloud itself has)
tools/matter_lab/run.sh eaves /tmp/f                                 # fires under roofs while a great burst pushes the air from 900 m off: no air comes from nowhere (dt= end= off=)
tools/matter_lab/run.sh surge /tmp/f                                 # a great burst's front runs over a wood at a camera 28 m high: speeds and height of its dust by the time since it came, pictures (shots= s from its coming, ahead= up= top= dust= dist= v= lasts=; check=1 only the speeds; film=<state> frames from there on, as the game draws them, seconds= fps=, count=1 samples and reads a ray too; crowd=1 whether a late first step finds bricks for all; town=1 streets of houses in place of open ground, with check=1 how fast their air gets, law=1 a front weaker with the distance; rough= uneven ground of so many m; blinks= far dust on ground seen at a slant, fails when more pixels a frame than that light up for one frame alone; `-Dlab.sway=1` draws the world from another place within its pixel each frame, as a shader pack does)
tools/matter_lab/run.sh column /tmp/f                                # a great front over even ground whose air has cells of two levels: fails when dust comes in clean air away from any (dist= from= to= angle= log=1 keep=1)
tools/matter_lab/run.sh tunnel /tmp/f                                # blocks that arrive late: smoke still goes into a tunnel, none is lost
tools/matter_lab/run.sh examples /tmp/e only=fog                      # campfire, chimney, fog, storm (all without `only`; a minute or two each): general sources alone, checked, with pictures
tools/matter_lab/run.sh bodies /tmp/b only=slab                       # moving solids: piston (what gets past a slab in a shaft; speed= thick= finest= step= for one case), slab (falls, turns into blocks), fog (a van drives through), pile (a heap of bodies crushed into one another: the air must stay about as fast as they are), storeys (plates come down on one another), rest (a piece that all but stands makes no wind); fails by numbers, with pictures and cuts
tools/matter_lab/run.sh rooms /tmp/r only=crater end=.2               # shut air and blocks that change: house (hot gas in a shut house, walls break at breaks= s, rubble fills cells; kg= bricks=), crater (gas over a hole that opens in the ground), falls (houses come down in big pieces through their own dust, few bricks; balance=1: by pass and brick; also in CI), apart (an old cloud 3 km away, then ten blasts along houses that break, few bricks; 9 min, only by name), and by name: thin (old smoke in the coarsest cells: what the reading says against the cells), born (bricks come and go among houses, blocks late= steps after them), far (the eye goes 3 km away and comes back, guess= height of the ground new bricks are told meanwhile; also in CI), street (a tower, charges, breaking blocks, smoking fires; charges= gap= bricks= end=): both print what each pass and brick made and lost every tell= steps or s; fails when the air runs away or matter is made; log=1
tools/matter_lab/run.sh bodies /tmp/b only=price n=64                 # what so many bodies add: bricks, passes, the thread; its sum is the same on every run
tools/matter_lab/run.sh bench /tmp/b state=/tmp/s/strike-1.0.state view=near march=now,PLAIN,A+B_.1 save=1
                       # a GPU: the march alone with sets of switches the shader knows (`#ifdef A`, `B` as .1), in turn, twice; ms, how far
                       # the picture is from the first set's, `save=1` the pictures. PLAIN, no detail, is always there: the detail's share
tools/matter_lab/run.sh bench /tmp/b state=/tmp/s/strike-1.0.state view=near play=2 busy=4 | grep CALLS
                       # the render thread's time by part of the pass, while the card also draws the picture 4 times more a frame, as under a
                       # shader pack: a part that waits for the card grows with `busy`, the others do not (on a CPU renderer all of them are work). The lines PLAY `a frame` and `by pass` include the extra pictures
                        # its line "step's part of the frame": how even the frames are that share a step
tools/matter_lab/run.sh bench /tmp/b state=/tmp/s/strike-1.0.state view=near frames=0 warm=9 steps=16   # the step by pass; warm= steps before that are not counted: a program is compiled at its first run, and the slow laws come every eighth step (Shifts)
tools/matter_lab/bench.sh /tmp/states /tmp/b                 # a GPU: what a frame of the game costs, near, inside, far, raid; the step by pass
```
