# The dust wave of a nuclear burst

The picture agreed on (the reference and its numbers: `wave-passport.md`; it is a presentation, marked so in the code): a great unseen pipe lies along the whole front and rolls with it, at its full height from the first moment to the last. Dust is torn from the ground at the front, climbs the pipe's round dark face, tips
over the crest and stays behind; the crest's edge is lit from behind; the mass behind it lives at once, its parts rising and sinking each its own way. The dust does not run on with the front.

**One law for every burst.** It is told in the front's own measures: a length by the crest (`Front.top`), a speed by the throw (`Front.up`), an age by a throw, crest over speed up. So it holds near and far, for any yield and pace of the clock; the
reference has a crest of 25 m, thrown at 50 m/s. What a wave gives (mass by ground, crest, throw, arrival) stays `GroundWave`'s: 15 kt at 1.9 km has a crest of 20 m thrown at 36 m/s ; in the default world its front runs at 206 m/s there, the reference's at 204.

## From the prototype to the engine
The prototype solves the flow in cells of .08 crest with the mean motion of the roll put in as a law, and carries 7 million grains in it, each with a weight and a tone of its own.

| Prototype | Engine |
|---|---|
| Mean air of the roll by age and height: ahead, up, turning, held at the crest | `rolled()` (`thrown.glsl`), by tables of the same shape. Its pace and speeds are constants there (`SLOW`, `RUNS`, `CLIMBS`, `SINKS`), set by the reference and not by the prototype, whose roll was too fast. `hurl.csh` sets it anew each step: the air now less the roll a step ago where that air came from, plus the roll here now. What churns is all that is left to the solver, and the pressure is told the roll's own sources |
| Pushes that turn 3.5 times a throw, whirls two crests to a fifth of one | `eddies()` (`hurl.csh`), two sets without sources, in turn |
| Dust lies up to .7 of the roll's height and shows when the round face comes to it | `risen()` (`wave.csh`): born on the face, a height at its moment; over a quarter of it later, at the ground (`AFTER`), or who stands there sees bare ground and the sky. From under the turf it is darker (`SOIL`), so the face reads by day too |
| Weight of a grain, given at its birth: clumps | `clump()` (`wave.csh`) for what the cells hold, below that the engine's detail |
| Height of the roll along the front: long ridges with lesser ones on them, never a gap | `stands()`: a height for every place, with a trough right behind the crest and swells that grow behind it. The dust is held to it within bounds (`FALLS`, `MOST_`): one height for all made a lid, and without bounds the hold pumped a circulation of the whole mass |
| The edge ragged by .2 of a throw | `late()`; what a cell cannot hold is its mean, or one cell alone stands ahead of the front |
| Grains go with the flow, so a lump is matter | The engine's carried coordinates (`coords.csh`): in the roll they go wholly with their air |
| Fine cells that ride with the front | Bricks: the roll has cells of its own (`Waves.widest`), as wide as the setting gives at that distance and never wider than a fifth of its crest while bricks last. All rolls together have at most .4 of the bricks (`MatterEngine.ROLLS`), and from the moment bricks are short they pay before the cloud, down to .16 (`rolling`) |

**Why cells and not another carrier** (tried on 15 kt from 1.9 km, 448 bricks): in cells nearly as wide as the crest is high the same law was one flat band, with the face and the mass in one light; half as wide it had the dark face, the lit
edge and the mass. Grains on the card would be a second kind of matter: lit, shaded, stopped by walls and handed over to the haze by code of its own. A finer grid that rides with the front would need the walls, the light and the march a second
time. Bricks have all that, and the pattern below a cell is carried already.

## What goes away
Patches of the front that wait up to .75 of the wind's time, tongues the dust stood up in, heaps of up to 4.8 crests in wide cells, the swell under the front, the wind that carried the dust on for three wind times, rolls along the way and
their whirls: all of the old `thrown.glsl` and `hurl.csh` but the weight of the dust, which settles it to the haze of 9 to 24 s as before.

## Cost
No new pass, texture or value in the march. `hurl.csh` asks nine slopes of noise a cell where the old one asked twelve and more. The roll's bricks come out of the same number as all others, so a step's cost has the bound it had, whatever the
number of strikes. The cloud does not pay for them: 15 kt from 1.9 km on 448 bricks leaves it cells 4.0 times wider than the setting's at 6.5 s and 7.2 at 8.25 s, the wave before this one 4.0 and 7.1. After the front has passed the eye it is the far part of the roll that is coarse.
