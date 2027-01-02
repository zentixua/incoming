#!/usr/bin/env bash
# The matter engine's laws on a CPU display (Mesa llvmpipe), about twenty minutes: run after a change of the engine's steps or shaders.
#   tools/matter_lab/check.sh [output folder]
# Each line is a scene of run.sh that fails past its own limit; "FAILED <scene>" in the output says which and by how much.
set -uo pipefail
cd "$(dirname "$0")" || exit 1
out=${1:-$(mktemp -d)}; failed=0
lab() { ./run.sh "$1" "$out/$2" "${@:3}" || { echo "FAILED: $*"; failed=1; }; }

lab rooms far only=far guess=0          # the eye goes away and comes back: soot and dust stay within 1 % of what was given
lab rooms falls only=ground,falls       # houses fall through their dust, none is made or lost; wind in the lowest cells of a new brick
lab account chimney only=chimney minutes=1 finest=2 angle=.03 slots=90 rate=.02   # the thin smoke of a small fire stays in the account (8 % of its dust gone in a minute where faint smoke was rounded to nothing), and its soot and dust drift alike (.005 of their way apart, .037 where what goes over a face was rounded plainly)
lab account leap only=leap minutes=.2 after=16 finest=2 slots=160                 # the eye goes 8 km off over known ground and comes back (.001; .002 before faint smoke was rounded fairly: a guard, what a leap lost in a game is the scene risen)
lab account risen only=risen minutes=.1 after=1 finest=2 slots=160                # land that was only guessed turns out higher than the smoke over it: that smoke is told of (all of it gone unsaid without)
lab walls cave size=40 rock=4 end=1 limit=0 keeps=.97                                    # a blast in a shut cave: nothing of it, its wave's dust included, is over the rock (64 % without its law)
LAB_OPTS=-Dmatter.calm=0 lab walls house place=house size=5 rock=1 coarse=64 eye=50 end=1.5 limit=0 keeps=.97       # in a shut house in cells as of crowded air (all of it in the street without)
lab walls later place=house size=5 rock=1 end=10 wave=0 grow=.5:16 limit=0 keeps=.97          # cells that grow while a shut house holds smoke (16 % without)
LAB_OPTS=-Dmatter.calm=0 lab walls opened size=15 rock=2 end=3 tnt=1 coarse=64 opens=.5:1 limit=.01             # a hole of a block comes in the roof over the burst: the rest of the roof still holds
LAB_OPTS=-Dmatter.calm=0 lab walls full place=house size=5 rock=1 end=1 coarse=64 eye=50 crowd=200 slots=48 keeps=.97   # no brick is left: the smoke of a shut house waits inside
lab walls nook rock=24 size=1 tnt=5000 eye=60 opens=.25:40 end=.6 most=800 miss=.02     # 96 t in a nook of a block, the rock opens later: no smoke is lost, the air is a burst's (340 m/s, and .1 %; 15 700, and two thirds lost, when it did not wait)
lab walls nook-wide rock=24 size=3 tnt=5000 eye=60 opens=.25:40 end=.6 most=800 miss=.02     # and of three (cells without a number when it did not wait)
lab walls nook-shut rock=30 size=3 tnt=5000 eye=60 end=2 most=800 miss=.02     # the rock never opens: what fits comes after 1.5 s, the rest never
lab walls blown rock=6 size=5 tnt=5000 eye=60 blown=.1:16 last=1 end=.3 most=1000 miss=.01     # the rock round 96 t goes at once and the coarse cells hear of it last: no soot is made (26 % in a step, in air of 50 000 m/s)
LAB_OPTS=-Dmatter.rare=true lab walls blown-rare rock=6 size=5 tnt=5000 eye=60 blown=.1:16 end=.5 most=1000 miss=.005     # the same told at once, in the long steps of a busy card (2.5 %, 103 000 m/s)
lab swept swept                         # what lies on a street once: a blast in a shut yard leaves it there, a second one finds the rest, a joiner told newest first sees no more of it
LAB_OPTS=-Dmatter.rare=true lab mushroom city kt=15 hob=592 dist=490 stand=50 azimuth=0 quarter=-160:336:320:20:7 hearths=40 shots=99 end=2.8 tally=1.9:2.8 small=52 wide=6 parts=14     # a burst over a burning town: few small cells, and they do not cut the step for all (23 parts a second without)
lab walls breaths rock=4 size=5 hole=1 coarse=2 eye=100 fire=130e6 radius=16 soot=1.6e-7 end=4 most=60     # a great fire behind a hole of a block: its breaths share the way out (290 m/s when each had it alone)
lab walls stored place=house rock=1 size=5 coarse=2 eye=100 fire=2600e6 radius=16 soot=2e-8 opens=3:2 end=4.2 most=130     # a room opens after the heat of a minute's fire in it (206 m/s when its air had no hottest)
lab walls wide-cave rock=4 size=40 hole=3 tnt=500 coarse=2 eye=100 end=1 most=300     # 10 t in a cave 40 m wide with a hole of three: the gas comes out at its own pace (4500 m/s when the cave was taken for the field)
lab walls wide-small rock=4 size=40 hole=3 tnt=104 coarse=2 eye=75 end=.25 most=400 miss=.01     # 2 t in the same cave, whose walls are farther than its gas is looked for: it comes against the pressure of its room (200 m/s; 3000 when all of it came, and in fine cells 4500 and 14 % of the soot made)
lab walls blow rock=4 size=12 hole=3 eye=30 gas=900 full=1 end=1.2 most=170     # a steady blow of 100 m/s out of a cave in a full store: the air is calm and stays so (464 m/s without the two laws; 399 in steps that grow long while it blows, 192 with the air's correction where the way back is another)
lab walls pocket rock=12 size=7 tnt=104 eye=40 slabs=2 end=3.7 calm=1.5:40     # 2 t shut in the rock over rubble: the hot air comes to rest and stays so (10 m/s; 125 from the third second on when a cell half closed or one that gives way kept the heat of air that had gone)
lab walls floor rock=30 size=3 tnt=500 eye=60 end=2.2 most=800 miss=.02 calm=1.75:90     # 10 t in a nook whose ceiling is in the bricks over those of its floor: what comes late stirs it once and it calms down (46 m/s; over 300 for good when a brick knew only the roof in itself)
lab unheard unheard                     # walls fall, and the coarse bricks hear of it after the fine ones: the air is as fast as with all told at once (1.5 times at most; 9 times without its law)
lab raid ground end=5.5 mixed=600 hearths=6 watts=3e5 every=0 side=60 near=60 wind=5 windz=4 angle=.08 late=1 chunky=1 cx=-120 cz=880 seed=3 relief=40 city=60    # fires in a hilly town, half of the bricks still guessed: no smoke is made (17 % without one openness for a face)
lab raid unread end=6.5 mixed=100 hearths=5 watts=3e5 every=0 side=60 near=60 wind=6 windz=5 angle=.12 late=1 chunky=1 cx=-90 cz=930 seed=6 relief=60 city=90 slots=300 most=30    # the same, read within ten seconds: the air stays as fast as over known ground (25 m/s; 41 without, and 67 later)
lab raid far-raid every=.2 end=2 hearths=0 seed=5 near=2800 steps=25     # what is far off is solved in long steps, young as it is (46 in short ones)
lab hills hills                         # wind and fires over hills in coarse cells: air does not leak away
lab draught draught                     # a burning quarter: draughts between houses do not gain speed for ever (4.6 m/s)
lab sides sides                         # one push moves the air alike where finer cells begin and end (.01 apart)
lab leap leap                           # fast matter goes whole from a step of short parts into a long one (.005 lost)
lab foretold foretold                   # a burst that was foreseen finds its bricks, whatever smoke is in the air (4 born in its first half second, 261 without)
lab joined joined                       # who joins 4 s after a burst has its cloud at once; a wall broken meanwhile does not begin its past again
lab joined joined-ball ball=1            # where a ball stood in for it, it fades in
lab clocks clocks                       # the air's clock goes on by 3 s at once and a burst's own does not: the burst is the same, pixel by pixel (its fire 3.7 times as high, a column over the ball, where the engine goes by the air's alone)
lab clocks clocks-catches catches=1     # and its clock comes up to it at three times the pace
lab grounds grounds                     # a burst's stem draws in as much air when something over other ground gives its matter beside it (.02)
lab gap gap gaps=30                     # a gap of 30 s in the clock takes no more steps than any other, and what is there after it is what an engine has that ran through it
lab spoilt spoilt                       # the card loses what the engine keeps there: the smoke that is left has its account again, smoke that is gone comes again from what still burns (gone for good, and a wrong account to the end, without)
export LAB_OPTS="-Dmatter.exact=false -Dlab.hidden=true"
lab slow slow-card gaps=37 card=5 seconds=4 longest=320   # 37 s behind another window, a step takes the card a quarter of a second: the smoke is as old as the clock (8 s behind without its law)
lab slow slow-thread gaps=37 card=2 thread=1500 seconds=6   # the same where the thread that prepares a step holds it (4 s behind, and 5.5 after 6 s of play)
lab slow slow-still gaps=37 still=1 card=.6 wind=4 seconds=3   # the client stood still: crossed within a second in sight
lab slow slow-bursts gaps=7.4 still=1 card=5 wind=8 seconds=5 bursts=.15 slots=192 lost=.005 most=99 longest=9999   # the client stood still in a raid and the card crosses it in steps of seconds: no smoke is made (.1 %; 1.2 % without cells that such steps can follow, 12 % after 14 s)
lab slow slow-hitch gaps=0 card=.1 game=33 bursts=1 hitch=.9 seconds=5 step=.45   # one long frame on a good card: no long step in wide cells for the bursts in sight
lab slow slow-play gaps=0 weighs=1 card=.6 game=20 bursts=.3 hearths=3 seconds=8 longest=100 rate=.95   # a raid in sight on an RTX 3050 laptop: the smoke keeps up with the clock, by what the card is relieved of (1.0 s of it a second)
unset LAB_OPTS
lab even even end=1                     # an even wind stays even across every edge between levels (.01)
lab mirror mirror                       # a town in the wind and its mirror image (.07 of the fastest air apart)
lab hour hour minutes=0 haze=20 dt=8 finest=5   # an evening's haze leaves the air and the store in ten quiet minutes, and the account of all matter closes (1 %)
lab calm calm                           # lumps of a great cloud at rest smooth by their law (.0002 off)
lab within within                       # the eye in a fireball and dense dust, or right before its face: all rays tell one veil (dots 30 of 255 darker, or 6 % of the picture, when a ray's first sample counted whole before the face)
lab sunny sunny                         # the sun in the zenith is on all of a cloud's upper half (.8 of the top's light at least)
lab brink brink                         # no line in smoke before the edge of the drawn land (steps by .2 of 255, 1.6 where rays are not joined over it)
lab rim rim                             # the outline of a cloud that goes faster than its gas is no stairs (17 % of it over half a pixel off a smooth line, 32 where the window counts rays plainly)
lab eaves eaves                         # under a roof no air comes from nowhere beside a great burst (a leak of 1.8 1/s)
lab surge surge check=1 trees=0 finest=2 slots=320 from=1.5                           # a great front throws its dust ahead, it has its height at once, runs on for a second and stays behind
lab column column                       # a great front over ground whose air has cells of two levels: no dust comes in clean air (5 puffs of it where each cell took the height by its own width)
lab surge crowd crowd=1 trees=0 finest=0 vast=1 dist=700 v=600 from=1.1 dt=.9         # a late first step has bricks for all it asks
lab surge streets town=1 check=1 law=1 vast=1 trees=0 finest=2 from=.7 dist=700 v=620 lasts=.5 ahead=89 up=89     # calm air in streets
# the front has run from 700 m on before it is judged: begun 1300 m out it had bare land behind it, as no burst has, and its crest stood against that. The sides are left out: there the lab's ruled horizon is seen through the thin ends
lab surge foot blinks=5 sides=.2 law=1 vast=1 trees=0 finest=2 angle=.03 from=5.4 dist=1900 v=220 lasts=.94 top=19.5 ahead=36 up=36 stand=33     # far dust does not blink (.2)
lab surge ground blinks=20 sides=.2 under=.47 law=1 vast=1 trees=0 finest=2 angle=.03 from=5.4 dist=1900 v=220 lasts=.94 top=19.5 ahead=36 up=36 stand=1.62     # nor its foot before a player's eye (4; 162 where its lumps were told to come from under the ground)
lab surge hills hills=50 stands=.12 law=1 vast=1 trees=0 finest=2 angle=.03 from=5.4 dist=1900 v=220 lasts=.94 top=19.5 ahead=36 up=36 stand=40 w=640     # over hills a front does not jump as one piece (.05 to .1 of its crest a frame on flat ground, .25 where all of it took one height), its dust fills the low ground, and its top is even (4 m; 24 where the dust copied the land)
lab surge rises hills=20 stands=.12 law=1 vast=1 trees=0 finest=2 angle=.03 from=5.4 dist=1900 v=220 lasts=.94 top=5 ahead=36 up=36 stand=40 w=640 bald=20     # rises of some 15 m are no hills, far from the burst either, where the crest is low: its dust covers them (15 % of the places lie bare, 29 where they stood out; 9 % are out of sight of the scene on flat ground)
lab fire smoke scene=house weapon=shahed view=near from=1.3 seconds=1.4 seed=11       # smoke changes evenly from frame to frame, its shadow too as the shadow's square grows (1.43 at frame 10 when its cells went twice as wide at once)
uv run jumps.py hold=.115 "$out/smoke" || { echo "FAILED: jumps"; failed=1; }
lab town town                             # a burning town in cells as coarse as a crowded sky has them (64 times coarser): no part of the smoke goes at once (.5 % of its patches when all lumps turned at one pace, .1 now)
NOBUILD=1 ../gl_rubbish/run.sh lab "$out/rubbish" || { echo "FAILED: rubbish"; failed=1; }     # nothing is read that nobody wrote
uv run jumps.py patch=.25 "$out/town" || { echo "FAILED: jumps of the town"; failed=1; }
lab fire vent scene=vent heat=.1 from=8 seconds=6 fps=20 width=480     # a slow stream out of a hole in the ground, the owner's own: its lumps flow on and none is exchanged
uv run beat.py hold=6 "$out/vent" || { echo "FAILED: beat"; failed=1; }
lab fire flows scene=vent heat=.1 from=8 seconds=3 flows=.35          # the same by numbers: how much of the matter has another piece of the noise a second
exit $failed
