# The front between walls

How a burst's front goes along a mine, a corridor, a cave or a street of the game: one rule, where it comes from, what it was held against and what it does not cover. Code: `probe/laws-one/house/java/front/Ways.java`, asked through `OneFront` and, for a city, through `Sweep` of `probe/laws-fast`: one text for both. Results are for blocks, mobs and player characters.

## The rule
**A front weakens by the air it has swept for the strength it carries.** It is as strong as in the open at the radius R of a ball of that much air: `R² dR = f ds`, where s is the way by the air and f the width of its way.

| Sides of the way that are shut | f grows as | So it weakens |
|---|---|---|
| none: open ground | s² | R = s: the open curve, nothing changes |
| one: a street under the sky | s | slower |
| both: a tunnel | not at all | slowest |

Nobody asks what the place is. Each block of air knows how far it is from wall to wall along the three axes, and a side counts as shut once the front has come 0.7 of that width, where the ball and the filled way hold the same air. What follows from that:

- **Turns and forks.** Aside goes what the pressure p pushes, straight on what pressure and wind push, p + ρu². What has one way on takes it whole; a dead end shorter than its own width takes nothing.
- **Crossings.** A gap in the walls no wider than two and a half ways does not let the front go. It goes over it as one, and the side ways take their share.
- **The push lasts as long as the way,** not as the ball that is as strong: the open push at R, times s/R.
- **Direction and arrival** go along the way: whoever asks the front for its strength asks it for these too (`onto`, `seconds`), or reflects it by a straight line through the houses.
- **A room is not a way.** The rule counts from three widths of length on, wholly from four; below that the front is the open one and the echoes are the gases' matter.

Where the open front is stronger it stays.

**What a way is,** and what five faults of the first form came from: it took how far one can see for how long a way is.
- **Its length is how far its walls go on,** block by block along every way through a place, the longest counting; where the width changes to another thing it ends by degrees. A hole in a house's wall is a way one block long, however wide the yard before it.
- **Its own direction is no side of it.** A wall the front runs along counts whole, one it runs towards not at all.
- **A wall is more than one row of blocks:** of three rows side by side the middle width, if that is the wider.
- **The box that is worked ends nothing.** Widths are read on past it, and where an answer hangs on what lies there, a larger box is worked, to 64 blocks. So it does not show who asks or how far they look.

**Sources.** That a front between walls falls by the width of its way is textbook (Glasstone and Dolan, *The Effects of Nuclear Weapons*, 1977, chapter 4; WES SL-84-22 measures it in tunnels). The share by p and p + ρu² is momentum across a control surface. The way by the air is fast marching (Sethian 1996). **One number is fitted:** in a way with both sides shut the swept air counts half (`SHUT`), to our own solution of the gas equations and not to T15.

## What came of it
The mark of trial T15, not moved: peak and push within 1.5 times at **every** place. **It is missed.**

| | Peak without the rule | Peak | Push without | Push | Furthest off |
|---|--:|--:|--:|--:|---|
| T15, shot 55, a corner | 2 of 12 | **11 of 12** | 10 of 10 | 10 of 10 | peak 1.54 times |
| T15, shot 57, a corner, charge nearer | 0 of 12 | **12 of 12** | 8 of 8 | 8 of 8 | peak 1.44 |
| T15, shot 46, two ways out | 1 of 13 | **11 of 13** | 10 of 13 | 10 of 13 | peak 1.96, push 1.69 |
| The same three, tunnel three blocks wide | 3 of 37 | **34 of 37** | 25 of 31 | 25 of 31 | peak 1.92 and 0.65, push 0.60 |
| Town: streets of 6, houses 12 high, 1 t | 6 of 32 | **22 of 32** | 5 of 32 | **27 of 32** | peak 2.61 and 0.48, push 0.46 |
| Our solution of the gas equations, 105 places | | **95** | | | peak 0.25, in a cave's mouth |

The town by the fast front, at the places and with the program of line M4 (`probe/build-city`, #1727): each share is the same to the second digit. That program reflects the front before a wall by a straight line from the charge; so it counts 17 and 21, and 22 and 27 with the front's own direction (`f.sweep.onto(x, y, z, 1, 0, 0)` for its `cos`). **The great wave from far off, 15 kt: not a digit changed,** 20 and 28 of 28.

**Why it misses.**
- Shots 46 and 57 have the same charge at the same distance, yet their published push before the corner differs by up to 2 times, and two gauges across from each other give 510 and 730 kPa. One value cannot be within 1.5 of all of them.
- **A charge on a crossing:** 9 blocks off half the push is missing. It is not the start: by the air it sweeps, a front in four arms is the open one until one and a half street widths on. Tried, it changed none of the 32 places. What is missing is what the corners throw back.
- **The near wall of a side street,** in its first width: the real wave clings to the far wall. The rule makes the section even, so by the near wall it is two to two and a half times too strong, at the far one right.
- **A cave's first ways out,** under three widths long: still the open front, 0.25 to 0.4 of the equations; and 0.4 to 0.6 in the long way behind a hall. The first form had 0.55 to 1.04 there, for it took the hall for a tunnel.

## The five faults
Found by a fresh reader of the first form (#1780). `run.sh faults`: drawn towns, crooked streets, mazes, caves and pillars, 200 each.

| | Was | Is | Without the rule |
|---|--:|--:|--:|
| A charge in a house's wall, houses across a yard: over 1.5 times the open front there | 24 of 48 | **0** | 0 |
| The reader's own case of it, in the whole law | 5102 kPa | **21** | 21 |
| Answers that are no number | 56 of 400 | **0 of 800** | 0 |
| The reader's 5400 corridors | some | **0** | 0 |
| Turned or mirrored another front, by over 1 in 100 | 11 of 100 | **3 of 200** | 0 |
| Another front within 5 blocks when the asker looks farther | 70 of 100 | **0 of 200** | 0 |
| One block that touches no way changes a place 9 off or more by over 1.5 times | 89 of 200 | **34 of 200** | 9 |

**The last is not gone.** What is left: a place close to three widths of length is a way or a room by little, and one block makes it the one or the other. A gentler step between the two was tried and did not help beyond chance.

## What did not get worse
With the rule and without it, in the whole law: the twenty buildings 27 of 28 both ways; the other authors' cases 73 of 78 and 26 of 32 both ways, one row by one block; gas walls 67 of 70 both ways. Open ground, closed rooms and rooms with a door: the same.

## Time of the front alone, ms. The mark, a tenth over what it cost without the rule, is missed where there are ways

| | Before the rule | The rule, first form | Now | of it without the rule |
|---|--:|--:|--:|--:|
| open ground, 48 blocks | 7.8 | 8.2 | **7.0** | 7.9 |
| house in the open | 23 | 25 | **22** | 18 |
| tunnel | 33 | 38 | **52** | 19 |
| street | 28 | 34 | **61** | 24 |
| grid of tunnels | 39 | 57 | **90** | 24 |
| town, 1 t | 63 | 167 | **133** | 49 |

The front itself costs a seventh to two fifths less wherever anything stands, with the same answers to the last bit. The first form was brought to 23, 25, 38 and 100 ms in the last four rows, also to the last bit; mending the faults cost what is over that. In the first three of these the front now has to go to 64 blocks where 48 were asked for.

**In a village** (`Hundred 60 100 24 4` of #1753: 100 charges, 60 houses; thread seconds for all charges coming, two to five villages):

| | A charge coming | Near the player, nine blocks in ten late by |
|---|--:|--:|
| #1753 as it is, without the rule | 4.3 to 7.3 | 3.0 to 8.0 s |
| this front and each column of land read once for all charges (`for-two/columns.patch`), the rule off: the same blocks at the same moments, 8 villages | **3.2 to 4.6** | not told apart from the above |
| **with the rule** | **24 to 28** | **7.2 to 11.1** |

**So as it stands the rule makes a village about twice as late.** Of 100 charges 97 ask for a larger box, and two thirds of the time goes into the rule in it, though only its inner 20 to 30 blocks were asked for. Tried without gain: a larger box only where the way is over 5 % stronger than the open front, and growing by 12 or 20 blocks instead of twice. Not tried: to stop following ways once all that was asked for is known. And the front and the land together were a fifth of the village's time, so they alone cannot bring it within 2 s.

## One front for near and far?
`laws-hill-2` has shells by true distance (#1752) that are right under a cliff's edge and were too dear far off. Worked only in a strip between charge and house (`run.sh shells`, one house behind a wall or under a cliff, walls that do not break):

| | Whole ball | Strip, blocks to each side | Out at the house by | Today's front |
|---|--:|--:|--:|--:|
| 19 kg, 40 m, cliff | 83 ms | 24: 34 ms | under 1 % | 37 ms |
| 450 kg, 50 m, cliff | 153 | 16: 39 | 2 % | 204 (timed beside other work) |
| 450 kg, 90 m, cliff | 416 | 24: 112 | 1 % | 52 |
| 450 kg, 90 m, wall | 334 | 24: 74 | 1 % | 54 |

**Their price is no longer the reason against them, but they are not one front for both yet:**
- **A town is not one house.** With houses all round, the strip is the whole ball: 0.9 to 5.4 s for 450 kg at 50 to 120 m, where today's large cells take 0.3 to 0.6 (#1752).
- **Through long slits their push is off by 0.40 for today's 0.20,** and at 5 kg they are at 89.5 % of the equations where 90 are asked (#1752). A street is a long slit.
- The rule between walls stands on today's blocks. On shells it was not tried, nor was the strip with walls that break.

So two fronts stay: today's with its large cells, and where a cliff's edge lies between one house and its charge, shells in a strip are worth a trial of their own.

## The seam of front and air
T15's push is the greater of the two pushes, the front's and the air's, and no longer their maximum at each moment: by section 6 of the [foundation](foundation.md) the front is the gas's first instant and not a push beside it. `-Djoin=old` gives the old way.

## Not covered
- **Farther than 64 blocks** from the burst: the front there is as it was, in streets too.
- **Walls that break.** What the stronger front breaks is given out, but it is not led on through the hole; the open front is.
- Winding, ragged caves are not held against the equations. Low wide halls stay rooms.
- `Sweep` lacks two later changes of the law's front, the slant and the sky over roofs, so the two no longer break the same blocks with the rule or without. Many small charges over a town no longer end early within 64 blocks there, for a faint open front may be strong in a way; what that costs was not measured.
- The running game: this is the law alone.

## To repeat
`probe/laws-ways/run.sh` (the equations' places, the town, the far wave), `run.sh time`, `same`, `faults`, `shells 450 90`, `judge` (works the equations again); `probe/laws-t15/run.sh`. `OPT=-Dways=false` before any of them: the front without the rule.
