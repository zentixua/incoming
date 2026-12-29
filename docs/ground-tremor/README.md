# The ground trembles before the nuclear wave

Films and tables of pull request 1365 (task `ground-tremor`). Never merged. In-game scenes of the Minecraft mod Incoming.

## Films
24 frames a second, 854×480, silent, default style, day, burst on the ground, the game's wave (0.6 of sound), a standing player. Drawn on a processor with a coarse smoke engine: the clouds are rougher than in the game. The first frame is the flash; the front comes at the second in the table.

| Film | Scene | Front, s from the first frame | First push, s |
|---|---|---|---|
| `mine-after`, `mine-before` | 15 kt at 1.5 km, a gallery 20 blocks down, torches | 5.27 | 0.75 |
| `out-1500-after`, `out-1500-before` | 15 kt at 1.5 km, two village houses | 5.27 | 0.75 |
| `out-3000-after`, `out-3000-before` | 15 kt at 3 km | 12.56 | 1.50 |
| `out-100kt-after` | 100 kt at 5.5 km | 24.39 | 2.75 |

`before`: the same with the setting `ground_tremor` at 0. `first-look/`: the first version.

How far the whole picture moves from frame to frame, the strongest in a half second, pixels of 480:

| Film | first push | 2 s before the front | last half second before it | at the front |
|---|---|---|---|---|
| `mine-after` | 4.2 | 3.1 | 6.2 | 14 |
| `mine-before` | 0.1 | 0.1 | 0.1 | 0 |
| `out-1500-after` | 3.7 | 2.8 | 6.2 | 93 |
| `out-1500-before` | 1.6 | 0.1 | 0.1 | 115 |
| `out-3000-after` | 2.6 | 1.4 | 4.2 | 37 |
| `out-3000-before` | 0.2 | 0.1 | 0.1 | 34 |
| `out-100kt-after` | 2.6 | 1.9 | 4.6 | 30 |

Taking them oneself: `tools/sandbox.sh start --exact --size 1280x720`, then `tools/sandbox.sh fx clear 'stance stand' 'moment world' 'hud off' 'time day' 'cam 8 -18.38 0 -17.4' 'film mine 24 -5.27 3' 'nuke 15 ground near 1500 mine'`; outside `'cam 10 1.62 10 2'`, `'film out 24 -5.27 3' 'nuke 15 ground near 1500 yard'` (3000: from −12.56; 100 kt at 5500: from −24.39). The film's clock has the front at 0.

## What two fresh viewers said
They knew nothing of what they were shown. Mine: "something huge passing overhead, or an earthquake"; noticed first: the falling grit; natural: the slow build and fade; weak: the shake ("a leaky ceiling, not danger"), flat squares near the camera. Both were cured after that (the view shakes 1.6 times as hard underground, no grain within 2.5 blocks of the eye); the film here is the later one and no fresh viewer has seen it. Outside at 3 km: "tremble starts, dust trickles from the eaves, then the big jolt"; at 1.5 km the shaking before the hit was seen, the trickles not named.

## Cost
A client tick of it: median 0.1–0.2 ms, the worst 0.2–0.5 ms once the code is warm, up to 2.8 ms the first time in a session (this processor, which also draws the picture). The server does nothing. What the grains cost a card is not measured.

## Third look
`third-look/`: grit and a wisp of dust in place of the game's pale flakes, which on a card looked like snow; the films above still have the flakes. The mine is without the smoke engine (it gives nothing there), 1280 wide, and its dust is a quarter fainter than in the code now. What fresh viewers called it, one after another: "crumbs, square grey and brown bits; the dust looks like embers" (the ball's light fell on it through rock: cured); "the grey ones look like snow or midges" (paler than their ceiling: cured); "soil and stone grit; very faint dust". The last has not seen the final state, which only adds more grit at the pushes and denser dust.

## Times and ground speeds
Soil on the surface, rock below; the game's front. cm/s, peak, as in life; the style CINEMA shows them 2.2 times as strong, at the same times.

| Burst, distance | depth, m | first push, s | its speed | front, s | 1.2 s before it | at the front | sharpest, g | swings, Hz |
|---|---|---|---|---|---|---|---|---|
| 15 kt, 1000 m | 0 | 0.50 | 1.39 | 2.84 | 0.89 | 2.38 | 0.92 | 4.3 |
| 15 kt, 1000 m | 20 | 0.50 | 0.70 | 2.84 | 0.38 | 1.02 | 0.39 | 4.3 |
| 15 kt, 1000 m | 60 | 0.50 | 0.70 | 2.84 | 0.30 | 0.79 | 0.30 | 4.3 |
| 15 kt, 1500 m | 0 | 0.75 | 0.94 | 5.27 | 0.53 | 1.42 | 0.41 | 4.3 |
| 15 kt, 1500 m | 20 | 0.75 | 0.47 | 5.27 | 0.24 | 0.64 | 0.18 | 4.3 |
| 15 kt, 1500 m | 60 | 0.75 | 0.47 | 5.27 | 0.20 | 0.53 | 0.15 | 4.3 |
| 15 kt, 3000 m | 0 | 1.50 | 0.48 | 12.56 | 0.22 | 0.59 | 0.10 | 4.3 |
| 15 kt, 3000 m | 20 | 1.50 | 0.24 | 12.56 | 0.10 | 0.28 | 0.05 | 4.3 |
| 15 kt, 3000 m | 60 | 1.50 | 0.24 | 12.56 | 0.09 | 0.25 | 0.04 | 4.3 |
| 100 kt, 5500 m | 0 | 2.75 | 0.49 | 24.39 | 0.32 | 0.61 | 0.11 | 2.3 |
| 100 kt, 5500 m | 20 | 2.75 | 0.24 | 24.39 | 0.16 | 0.29 | 0.05 | 2.3 |
| 100 kt, 5500 m | 60 | 2.75 | 0.24 | 24.39 | 0.15 | 0.28 | 0.05 | 2.3 |
| 1000 kt, 11000 m | 0 | 5.50 | 0.52 | 50.84 | 0.47 | 0.67 | 0.12 | 1.1 |
| 1000 kt, 11000 m | 20 | 5.50 | 0.26 | 50.84 | 0.23 | 0.33 | 0.06 | 1.1 |
| 1000 kt, 11000 m | 60 | 5.50 | 0.26 | 50.84 | 0.23 | 0.32 | 0.06 | 1.1 |

Where the numbers come from:
- **Speed at the front, and its fall with distance:** measured at Jangle Sugar, 1.2 kt on Nevada alluvium: 37.7, 24.5, 12.6 mm/s at 299, 457, 711 m ([LLNL-TR-787576](https://www.osti.gov/servlets/purl/1642492), table 5), scaled by ∛W. 15 kt at 1 and 1.5 km lie within the measured scaled range (281–669 m/kt^⅓); the rest is drawn on up to 1.8 times farther (est.).
- **Beside it:** Sauer's law of outrunning motion ([Brode, RAND P-1951](https://www.osti.gov/servlets/purl/4747702), table 3, +60 −40 %) gives 1.2 to 2.8 times as much in ground of 2000 m/s; the test holds a factor of 3.
- **First push:** the first displacement measured at Sugar (.319, .225, .136 mm) times the swing's angular frequency (est.: the quotient of Sauer's speed and displacement, 6.67/∛W for W in Mt). Contained bursts in tuff ([SAND74-0252](https://www.osti.gov/servlets/purl/4227056-mJXWlC), eq. 3.9), taken ten times weaker for a surface burst (LLNL-TR-787576, §5.1), give 0.6 of it. AFWL-TR-72-19 (p. 28) puts it weaker still along the surface.
- **Its time:** 2000 m/s along the ground (est.: weathered rock under soil).
- **Height of burst:** no first push where the fireball leaves the ground, 180·W^0.4 ft (Glasstone and Dolan §2.128); between, by the square (est.).
- **Depth:** Newmark's 1/(1 + d/L) (RAND P-1951, p. 30) for the wave's push. The first one comes from the side and is not weaker below.
- **Rock** moves half as much as soil (est.). **Growth before the front:** half at c/πf metres of the front's way (est.).
- **Sharpest acceleration:** Sauer's, at the upper bound of its spread (×4), for whether grains hop.
