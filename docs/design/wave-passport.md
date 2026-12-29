# The reference wave in numbers

The dust wave of Silo S3E09 (01:00:26 on), the model for the wave of a nuclear burst: 91 frames at 24 a second, from 3.3 s before the front meets the camera to .45 s after. Numbers alone; no picture of the series is kept here. The
tools that take them are in `tools/wave_passport/` and measure any other take the same way: ours is judged by its numbers beside these, never by these alone.

**How it stands.** The camera is 33 m up (est., ±7: the scale of every height and speed near by), its lens 94° across, the burst 30.6° left of the middle at the start and 38.2° at the end. The burst is 4.9 km away (est.: only so does the front reach as
far across the frame as it does). The front runs at 204 m/s. The camera's own turn is solved frame by frame and foretells still points to .7 pixel over half a second; taken as an even turn it was 5 to 6 pixels off, and all speeds far away
were wrong with it. Ages are seconds since the front came to a place; ahead is the way the front runs. A crest is 25 m, a throw (a crest over the 50 m/s the dust is thrown with) .5 s: for another yield or distance lengths go by
the first and ages by the second.

## The front
| What | Number | Error, how |
|---|---|---|
| Crest far away | 25 to 28 m | by the solved camera, 1.6 to 2.8 s; near by 23 m (18 to 28) |
| Dust stands 20 m high after | .15 to .2 s | |
| Spread of the edge along the front | .23 s at most | our own error is in it |
| Humps of the crest line in 100 m | 1.0, each 3.9 m high; the line uneven by 3.5 m | `far.py`; ±.2 and ±.6 between two ways to smooth it |
| Dark face, % of the frame's height, 0/.5/1/1.5/2 s | 2.2/2.9/4.0/4.8/5.6 | `crest_light.py`; ±.6 at one place, its foot is marked by eye |
| Right end of the front, % of the frame's width | about 75 from the start | haze hides what is farther |

## Lumps over the far crest
Followed by a template, forth and back, 1.6 to 2.8 s, 350 to 110 m away (`far.py`): 75 pass the crest from below, none the other way.

| From the crossing, s | -.2 | -.1 | 0 | +.1 | +.2 | +.3 | +.4 |
|---|---|---|---|---|---|---|---|
| Ahead, m/s | 26 | 10 | 6 | 17 | 18 | 14 | 7 |
| Up, m/s | 38 | 17 | 8 | -4 | -10 | -9 | -4 |

±1 to 3 m/s by the scatter. Held against a pipe of known turn under the same camera the way has the right sign and is up to 25 % too small. So the front runs at 204 m/s and its dust hardly goes ahead: it climbs the dark face, sinks a little behind the
crest and stays there. A whole turn, down behind and ahead again below, is not seen.

## A puff near the eye
Dense flow chained from frame to frame, 17,700 puffs (`near.py`).

| Age, s | .08-.12 | .12-.17 | .17-.25 | .25-.35 | .35-.5 | .5-.7 | .7-.9 |
|---|---|---|---|---|---|---|---|
| Ahead, m/s | 38 | 41 | 33 | 22 | 7 | -2 | -6 |
| Up, m/s | 14 | 31 | 29 | 24 | 14 | 4 | 4 |

In .9 s some 9 m ahead and 10 m up. ±3 m/s in the scatter, ±6 by where the front is taken to be: with another reading of its place .12-.17 s gives 35 and 21.

## The mass behind the front
| What | Number | Error, how |
|---|---|---|
| Churning at .15/.3/.5/.8/1.3 s | 18/16/15/11/12 m/s | `near.py`, speed beside the neighbours' median; ±3; it does not fade |
| Way of its parts, .6 to 1.6 s | 29 % ahead, 24 % up, 29 % back, 18 % down | |
| In .25 s sank or rose by over 1 m | 28 %, 40 % | another way to pick the places gives 29 and 33 |
| Turning over swelling, lumps 5/10/20/40 pixels wide | .92/.88/.82/.76 | the mass swells and sinks more than it turns level |
| A lump is known again after 2/4/6/8/12 frames | 81/33/17/10/3 % | `near.py` |
| Relief by size, 1.5/3/6/12/24/48 m | 3/6/13/20/22/35 % | seen from above, 100 by 100 m |

## Light
| What | Number | Error, how |
|---|---|---|
| Face far away, behind the crest, BGR | 37 55 74, 42 72 114 | `far.py` |
| The crest's edge over the face | 1.44 left, 1.42 right | `crest_light.py` |
| Across the crest, 28/8/4 pixels behind it, 12 under | 102/89/96/67 | a thin bright strip, a shade right behind it, then the bright mass |
| Light to dark within 20 m near by | 2.2 | `near.py`; 2.9 by the places of another run: compare only takes measured by one tool |

## What disagrees in it
Near the eye the dust goes ahead at 26 to 40 m/s from .12 to .35 s, over the far crest at 6 to 17. One law gives the one or the other. Ours goes by the far crest, which is what a player sees longest, and lies between them near by.
