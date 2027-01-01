# Trial T15: does pressure go where air goes?

Trial T15 of the [exam](https://github.com/zentixua/incoming/blob/claude/laws-exam/docs/design/laws/exam.md) (scenes S2 and S6): one game charge in a tunnel with a corner, a closed room, a room with a door and a cave with two mouths, against published numbers.
The mark is the exam's: peak and impulse within 1.5 times **at every point**, and two mouths that differ in time as their distances do. Nothing in the mod was changed and the mark was not moved.

## Verdict: not passed
Two calculations were held against the tables. **Mod**: the laws players have today (`Wave` and `Room` of `mod/effects/src/blast`). **Core**: the foundation this exam judges (`probe/laws-one`: its front and its air, joined by the greater of the two, as `House` joins them).

| Place | Mod | Core |
|---|---|---|
| Tunnel with a corner, peak (24 gauges) | **0 of 24**; before the corner 0.25 to 0.54 of the published, round it 0 to 0.18 | **2 of 24**; 0.24 to 0.93 |
| Tunnel with a corner, impulse (18) | **0 of 18**; 0 to 2.8 times | 18 of 18; 0.81 to 1.44 |
| Closed room, peak of the gases (4) | 4 of 4; 0.98 to 1.06, but fitted to this very curve | 4 of 4; 1.02 to 1.40 |
| Room with an opening, peak of the gases (3) | 3 of 3; 1.21 to 1.28 | 3 of 3; 0.77 to 1.01 |
| Room with an opening, impulse of the gases (3) | **0 of 3**; 4.9 to 8.1 times too much | 3 of 3; 0.82 to 1.29 |
| Two ways out, peak (13) | **0 of 13**; 0.09 to 0.44 | **1 of 13**; 0.34 to 0.71 |
| Two ways out, impulse (13) | **0 of 13**; 2.8 to 3.6 times | **10 of 13**; 0.80 to 1.69 |
| Two ways out, how much later in the longer one: 1.62 ms published | **0.73 ms earlier** | 1.79 ms later (1.10 times) |

- **The core sends the pressure the right way:** impulse round the corner, arrival and the difference of the two ways come out. What it lacks is the sharp peak in a narrow tunnel: two to four times too low.
- **Today's mod does not:** its wave weakens in a tunnel as it does in the open, is all but gone two blocks round a corner, and its time is counted in a straight line through the rock.

## Why, by the code
- `Wave.peakAt` is the curve of a charge in the open at the straight distance, times a share of at most 1. In a tunnel the wave cannot spread, so it stays stronger than that curve allows. Round a corner each step keeps `BEND_PEAK` = 0.85 and the straight rays give nothing.
- `Wave.seconds` takes the straight distance, so the arm that turns is reached too early.
- `Room` empties a space by the speed of cold air (`OUT` = 340 m/s, `DISCHARGE` = 0.6, both marked est.); hot gas leaves several times as fast. In a tunnel it also gives one even pressure to a whole space.
- The core's front has the same curve and the same ceiling. Its air carries the push but works in pieces of a block, which smear a front into a slope. This is an explanation from the code, not a measurement.

## Sources
- **UFC 3-340-02** (5 December 2008, approved for public release; [WBDG](https://www.wbdg.org/FFC/DOD/UFC/ARCHIVES/ufc_3_340_02.pdf)), named in the exam from memory: open, and it **fits only in part**. Used: fig. 2-152, peak pressure of the gases in a nearly closed room, read off the curve (within some 3 %). It has curves for rooms with openings, and none for a charge at or in a tunnel with a corner or for two mouths.
- **Tunnels: WES Technical Report SL-84-22**, Britt and Little, *Airblast Attenuation in Entranceways and Other Typical Components of Structures*, December 1984 (ADA157002, approved for public release; [archive.org](https://archive.org/details/DTIC_ADA157002)). Measured peak, impulse and arrival, appendix D: shots 55 and 57 (corner of 90 degrees), shot 46, square tunnel (a side tunnel: two ways out).
- **Rooms with an opening: DDESB gas pressure tests**, C. Oswald, BakerRisk, IESSE 2025 ([slides](https://www.denix.osd.mil/ddes/denix-files/sites/32/2026/02/044_Gas-Pressure-Testing.pdf), slide 19): tests 66, 67 and 68, the three with TNT.

## How it was compared
- By the law of similarity: all lengths times one number, the charge by its cube; pressure stays, impulse and time grow with the length. WES's tunnel of 28.6 cm becomes one block wide, and its charge then is 16.4 kg of TNT, near the game's block of TNT (19.2 kg). Tables are at the scale of the tests.
- Walls never break, as the steel and concrete of the tests did not.
- C-4 counts as 1.127 of TNT, by the heats of detonation in UFC table 2-1.
- The corner lies in the middle of a block, 5.5 blocks from the mouth where the test has 5.9.
- Peak is the greater of wave and gases, and so is the mod's impulse. The core's impulse is the area under its first push, as in the report.
- To repeat: `probe/laws-t15/run.sh` (about a minute); what it printed: `probe/laws-t15/results`.

## Tables
✗: further off than 1.5 times. –: not published.

### Tunnel with a corner: WES shot 55, charge 3.06 blocks before the mouth
| Gauge | Peak published, kPa | mod | × | core | × | Impulse published, kPa·ms | mod | × | core | × |
|---|--:|--:|--:|--:|--:|--:|--:|--:|--:|--:|
| 1, before the corner, 0.76 m | 320 | 158 | 0.49 ✗ | 158 | 0.49 ✗ | 190 | 57.6 | 0.30 ✗ | 230 | 1.21 |
| 2, before the corner, 0.76 m | 290 | 158 | 0.54 ✗ | 158 | 0.54 ✗ | 160 | 57.6 | 0.36 ✗ | 230 | 1.44 |
| 3, before the corner, 1.07 m | 230 | 107 | 0.46 ✗ | 128 | 0.56 ✗ | 170 | 50.3 | 0.30 ✗ | 221 | 1.30 |
| 4, before the corner, 1.07 m | 240 | 107 | 0.44 ✗ | 128 | 0.53 ✗ | 160 | 50.3 | 0.31 ✗ | 221 | 1.38 |
| 5, round the corner, 0.61 m | 180 | 1.09 | <0.01 ✗ | 84.4 | 0.47 ✗ | 160 | 0.726 | <0.01 ✗ | 200 | 1.25 |
| 6, round the corner, 0.61 m | 170 | 1.09 | <0.01 ✗ | 84.4 | 0.50 ✗ | 190 | 0.726 | <0.01 ✗ | 200 | 1.05 |
| 7, round the corner, 0.91 m | 160 | 0.254 | <0.01 ✗ | 79.6 | 0.50 ✗ | 190 | 0.176 | <0.01 ✗ | 199 | 1.05 |
| 8, round the corner, 0.91 m | 140 | 0.254 | <0.01 ✗ | 79.6 | 0.57 ✗ | 170 | 0.176 | <0.01 ✗ | 199 | 1.17 |
| 9, round the corner, 1.68 m | 120 | 0.0086 | <0.01 ✗ | 68.9 | 0.57 ✗ | 180 | 0.00686 | <0.01 ✗ | 196 | 1.09 |
| 10, round the corner, 1.68 m | 130 | 0.0086 | <0.01 ✗ | 68.9 | 0.53 ✗ | 170 | 0.00686 | <0.01 ✗ | 196 | 1.15 |
| 11, round the corner, 2.29 m | 90 | 0 | <0.01 ✗ | 65.2 | 0.72 | – | – | – | – | – |
| 12, round the corner, 2.29 m | 70 | 0 | <0.01 ✗ | 65.2 | 0.93 | – | – | – | – | – |

| Gauge | Arrival published, ms | mod | × | core | × |
|---|--:|--:|--:|--:|--:|
| 1, before the corner, 0.76 m | 1.530 | 1.71 | 1.12 | 1.14 | 0.75 |
| 2, before the corner, 0.76 m | 1.530 | 1.71 | 1.12 | 1.14 | 0.75 |
| 3, before the corner, 1.07 m | 2.040 | 2.32 | 1.14 | 1.64 | 0.81 |
| 4, before the corner, 1.07 m | 2.000 | 2.32 | 1.16 | 1.64 | 0.82 |
| 5, round the corner, 0.61 m | 4.100 | 3.62 | 0.88 | 3.63 | 0.89 |
| 6, round the corner, 0.61 m | 3.950 | 3.62 | 0.92 | 3.63 | 0.92 |
| 7, round the corner, 0.91 m | 4.750 | 3.84 | 0.81 | 3.84 | 0.81 |
| 8, round the corner, 0.91 m | 4.640 | 3.84 | 0.83 | 3.84 | 0.83 |
| 9, round the corner, 1.68 m | 6.440 | 4.71 | 0.73 | 6.59 | 1.02 |
| 10, round the corner, 1.68 m | 6.400 | 4.71 | 0.74 | 6.59 | 1.03 |
| 11, round the corner, 2.29 m | 7.700 | 5.68 | 0.74 | 7.94 | 1.03 |
| 12, round the corner, 2.29 m | 7.700 | 5.68 | 0.74 | 7.94 | 1.03 |

### Tunnel with a corner: WES shot 57, charge 1.41 blocks before the mouth
| Gauge | Peak published, kPa | mod | × | core | × | Impulse published, kPa·ms | mod | × | core | × |
|---|--:|--:|--:|--:|--:|--:|--:|--:|--:|--:|
| 1, before the corner, 0.76 m | 1400 | 349 | 0.25 ✗ | 441 | 0.31 ✗ | 550 | 1292 | 2.35 ✗ | 474 | 0.86 |
| 2, before the corner, 0.76 m | 1150 | 349 | 0.30 ✗ | 441 | 0.38 ✗ | 500 | 1292 | 2.58 ✗ | 474 | 0.95 |
| 3, before the corner, 1.07 m | 950 | 286 | 0.30 ✗ | 362 | 0.38 ✗ | 460 | 1292 | 2.81 ✗ | 455 | 0.99 |
| 4, before the corner, 1.07 m | 950 | 286 | 0.30 ✗ | 362 | 0.38 ✗ | 480 | 1292 | 2.69 ✗ | 455 | 0.95 |
| 5, round the corner, 0.61 m | 560 | 50.1 | 0.09 ✗ | 196 | 0.35 ✗ | 390 | 894 | 2.29 ✗ | 379 | 0.97 |
| 6, round the corner, 0.61 m | 820 | 50.1 | 0.06 ✗ | 196 | 0.24 ✗ | 470 | 894 | 1.90 ✗ | 379 | 0.81 |
| 7, round the corner, 0.91 m | 510 | 50.1 | 0.10 ✗ | 179 | 0.35 ✗ | 420 | 894 | 2.13 ✗ | 372 | 0.89 |
| 8, round the corner, 0.91 m | 420 | 50.1 | 0.12 ✗ | 179 | 0.43 ✗ | 420 | 894 | 2.13 ✗ | 372 | 0.89 |
| 9, round the corner, 1.68 m | 320 | 50.1 | 0.16 ✗ | 143 | 0.45 ✗ | – | – | – | – | – |
| 10, round the corner, 1.68 m | 410 | 50.1 | 0.12 ✗ | 143 | 0.35 ✗ | – | – | – | – | – |
| 11, round the corner, 2.29 m | 280 | 50.1 | 0.18 ✗ | 128 | 0.46 ✗ | – | – | – | – | – |
| 12, round the corner, 2.29 m | 330 | 50.1 | 0.15 ✗ | 128 | 0.39 ✗ | – | – | – | – | – |

| Gauge | Arrival published, ms | mod | × | core | × |
|---|--:|--:|--:|--:|--:|
| 1, before the corner, 0.76 m | 0.6300 | 0.90 | 1.43 | 0.53 | 0.84 |
| 2, before the corner, 0.76 m | 0.6200 | 0.90 | 1.45 | 0.53 | 0.85 |
| 3, before the corner, 1.07 m | 0.9000 | 1.40 | 1.55 ✗ | 0.87 | 0.97 |
| 4, before the corner, 1.07 m | 0.8700 | 1.40 | 1.60 ✗ | 0.87 | 1.00 |
| 5, round the corner, 0.61 m | 2.200 | 2.58 | 1.17 | 2.59 | 1.18 |
| 6, round the corner, 0.61 m | 2.250 | 2.58 | 1.15 | 2.59 | 1.15 |
| 7, round the corner, 0.91 m | 2.680 | 2.83 | 1.06 | 3.12 | 1.16 |
| 8, round the corner, 0.91 m | 2.750 | 2.83 | 1.03 | 3.12 | 1.13 |
| 9, round the corner, 1.68 m | 3.880 | 3.79 | 0.98 | 4.77 | 1.23 |
| 10, round the corner, 1.68 m | 3.890 | 3.79 | 0.97 | 4.77 | 1.23 |
| 11, round the corner, 2.29 m | 4.820 | 4.84 | 1.01 | 5.94 | 1.23 |
| 12, round the corner, 2.29 m | 4.800 | 4.84 | 1.01 | 5.94 | 1.24 |

### Two ways out: WES shot 46, square tunnel
| Gauge | Peak published, kPa | mod | × | core | × | Impulse published, kPa·ms | mod | × | core | × |
|---|--:|--:|--:|--:|--:|--:|--:|--:|--:|--:|
| 1, before the corner, 0.76 m | 850 | 349 | 0.41 ✗ | 441 | 0.52 ✗ | 280 | 962 | 3.43 ✗ | 473 | 1.69 ✗ |
| 2, before the corner, 0.76 m | 850 | 349 | 0.41 ✗ | 441 | 0.52 ✗ | 310 | 962 | 3.10 ✗ | 473 | 1.53 ✗ |
| 3, before the corner, 1.07 m | 730 | 203 | 0.28 ✗ | 362 | 0.50 ✗ | 340 | 962 | 2.83 ✗ | 446 | 1.31 |
| 4, before the corner, 1.07 m | 510 | 203 | 0.40 ✗ | 362 | 0.71 | 270 | 962 | 3.56 ✗ | 446 | 1.65 ✗ |
| 5, straight on, 2.29 m | 310 | 137 | 0.44 ✗ | 151 | 0.49 ✗ | 320 | 962 | 3.01 ✗ | 280 | 0.88 |
| 6, straight on, 2.29 m | 440 | 137 | 0.31 ✗ | 151 | 0.34 ✗ | 350 | 962 | 2.75 ✗ | 280 | 0.80 |
| 8, straight on, 2.59 m | 330 | 137 | 0.41 ✗ | 137 | 0.41 ✗ | 310 | 962 | 3.10 ✗ | 274 | 0.88 |
| 9, round the corner, 0.61 m | 290 | 25.9 | 0.09 ✗ | 123 | 0.42 ✗ | 170 | 542 | 3.19 ✗ | 224 | 1.32 |
| 10, round the corner, 0.61 m | 230 | 25.9 | 0.11 ✗ | 123 | 0.54 ✗ | 150 | 542 | 3.61 ✗ | 224 | 1.49 |
| 11, round the corner, 0.91 m | 240 | 25.9 | 0.11 ✗ | 110 | 0.46 ✗ | 160 | 542 | 3.39 ✗ | 219 | 1.37 |
| 12, round the corner, 0.91 m | 210 | 25.9 | 0.12 ✗ | 110 | 0.53 ✗ | 160 | 542 | 3.39 ✗ | 219 | 1.37 |
| 13, round the corner, 1.68 m | 150 | 25.9 | 0.17 ✗ | 86.9 | 0.58 ✗ | 170 | 542 | 3.19 ✗ | 210 | 1.24 |
| 14, round the corner, 1.68 m | 150 | 25.9 | 0.17 ✗ | 86.9 | 0.58 ✗ | 170 | 542 | 3.19 ✗ | 210 | 1.24 |

| Gauge | Arrival published, ms | mod | × | core | × |
|---|--:|--:|--:|--:|--:|
| 1, before the corner, 0.76 m | 0.7200 | 0.90 | 1.25 | 0.53 | 0.73 |
| 2, before the corner, 0.76 m | 0.7200 | 0.90 | 1.25 | 0.53 | 0.73 |
| 3, before the corner, 1.07 m | 1.020 | 1.40 | 1.37 | 0.87 | 0.85 |
| 4, before the corner, 1.07 m | 1.000 | 1.40 | 1.40 | 0.87 | 0.87 |
| 5, straight on, 2.29 m | 2.500 | 3.77 | 1.51 ✗ | 2.57 | 1.03 |
| 6, straight on, 2.29 m | 2.500 | 3.77 | 1.51 ✗ | 2.57 | 1.03 |
| 8, straight on, 2.59 m | 3.000 | 4.51 | 1.50 ✗ | 3.10 | 1.03 |
| 9, round the corner, 0.61 m | 2.550 | 2.58 | 1.01 | 2.56 | 1.00 |
| 10, round the corner, 0.61 m | 2.520 | 2.58 | 1.03 | 2.56 | 1.01 |
| 11, round the corner, 0.91 m | 3.180 | 2.83 | 0.89 | 2.83 | 0.89 |
| 12, round the corner, 0.91 m | 3.070 | 2.83 | 0.92 | 2.83 | 0.92 |
| 13, round the corner, 1.68 m | 4.620 | 3.79 | 0.82 | 4.89 | 1.06 |
| 14, round the corner, 1.68 m | 4.620 | 3.79 | 0.82 | 4.89 | 1.06 |

The longer way out, gauge 14, is 0.76 m further than gauge 8 along the air and is reached 1.62 ms later. Mod: 0.73 ms earlier. Core: 1.79 ms later.

### Closed room: UFC fig. 2-152, peak pressure of the gases, kPa
| Case | Published | Mod | × | Core | × |
|---|--:|--:|--:|--:|--:|
| 12 x 6 x 12, 19.2 kg (TNT) | 130 | 133 | 1.02 | 133 | 1.02 |
| 9 x 5 x 9, 19.2 kg (TNT) | 236 | 250 | 1.06 | 284 | 1.21 |
| 5 x 4 x 5, 8.1 kg (creeper) | 363 | 368 | 1.01 | 486 | 1.34 |
| 6 x 5 x 6, 19.2 kg (TNT) | 458 | 449 | 0.98 | 640 | 1.40 |

`Room` was fitted to this curve, so the mod's agreement shows only that the fit holds.

### Room with an opening: DDESB, peak pressure of the gases, kPa
| Case | Published | Mod | × | Core | × |
|---|--:|--:|--:|--:|--:|
| test 66 | 122 | 148 | 1.21 | 93.4 | 0.77 |
| test 67 | 210 | 258 | 1.23 | 172 | 0.82 |
| test 68 | 104 | 133 | 1.28 | 106 | 1.01 |

### Room with an opening: DDESB, impulse of the gases, kPa·ms
| Case | Published | Mod | × | Core | × |
|---|--:|--:|--:|--:|--:|
| test 66 | 3723 | 18090 | 4.86 ✗ | 3051 | 0.82 |
| test 67 | 5557 | 28700 | 5.17 ✗ | 5764 | 1.04 |
| test 68 | 4171 | 33800 | 8.10 ✗ | 5377 | 1.29 |

Rooms of 405 and 900 blocks with an opening of 3.3 to 3.6 blocks, taken between runs with 3 and 4. A second source for test 66: UFC fig. 2-153 (read by eye, for a slightly denser charge) gives some 7,400 kPa·ms; the mod's 18,090 is too much by that as well, 2.4 times.

### Cave with two mouths, the charge inside (S6): no published number found
A hall of 9 x 5 x 9 with one TNT; mouths 10 and 39 blocks away by air, the far one round a corner.

| | Near mouth | Far mouth | Later by |
|---|--:|--:|--:|
| Mod: wave, kPa; its time, ms | 51; 15.2 | 0; 70.1 | 55.0 ms |
| Mod: gases, kPa | 110 | 36 | no time is given |
| Core: peak, kPa; its time, ms | 73; 15.2 | 51; 85.0 | 69.8 ms |

29 blocks take 84.5 ms at the speed of sound, less for a strong wave. The core's 69.8 ms is 415 m/s along the way, which fits. The mod's figure is the straight line through the rock, for a wave that does not arrive.

## Does the verdict hang on a choice of mine?
No run of these brings either calculation inside the mark.

| Changed | Mod | Core |
|---|---|---|
| Tunnel three blocks wide, same shape | peak 0 of 37, impulse 0 of 31 | peak 3 of 37, impulse 27 of 31; the later arrival 1.57 ms |
| C-4 as 1.37 of TNT | peak 0 of 37, impulse 0 of 31 | peak 5 of 37, impulse 21 of 31 |
| The core's charge burns out in 30 ms, not over some 0.3 s | the same | peak 15 of 37, impulse 13 of 31: what the peak gains the impulse loses |

The core measures the room its charge burns in along straight lines from the charge. With a door on such a line it takes the open for part of the room: in a first run, with the door there, test 66 fell to 0.49 of the peak. The doors above stand off that line. It is a fault of the core worth its own look.

## Not checked
- The sharp pressure of the wave on a room's walls, only the gases; points inside a room one by one, for the sources give one number a room.
- A charge inside the tunnel: in the WES shots used it lies before the mouth. S6 with the charge inside has no published number here.
- Second pulses (from the open end), the other shots of the corner and the side tunnel, round tunnels, the corner of 45 degrees.
- Where the opening was in the DDESB room: the slides do not say.
- WES's fig. 3.16 gives gauges 1 and 2 of shot 46 as 60.96 cm and as 30 in (76.2 cm); 76.2 was taken, as in the other figures.
- The running game: these are the laws alone, without blocks that break, entities or ticks.
