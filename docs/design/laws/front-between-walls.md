# The front between walls

How a burst's front goes along a mine, a corridor, a cave or a street of the game: one rule, where it comes from, what it was held against and what it does not cover. Code: `probe/laws-one/house/java/front/Ways.java`, asked through `OneFront`. Results are for blocks, mobs and player characters.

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
- **Direction.** The front meets a wall at the angle it comes along its way, not along a straight line through the houses.
- **Arrival** is counted along the way with the speed of the front there.
- **A room is not a way.** The rule counts from three widths of length on, wholly from four; below that the front is the open one and the echoes are the gases' matter, as before.

Where the open front is stronger it stays. What each block of air has is mixed with what its whole section has, by one over the section's size in blocks, for the waves that run across a way make it even.

**Sources.** That a front between walls falls by the width of its way is textbook (Glasstone and Dolan, *The Effects of Nuclear Weapons*, 1977, chapter 4; WES SL-84-22 measures it in tunnels). The share by p and p + ρu² is momentum across a control surface. The way by the air is fast marching (Sethian 1996). **One number is fitted:** in a way with both sides shut the swept air counts half (`SHUT`), to our own solution of the gas equations and not to T15. Of 96 places of that solution 92 are right within 1.5 times with 0.4, 94 with 0.5, 85 with 0.6, 77 with 0.7.

## What came of it
The mark of trial T15, not moved: peak and push within 1.5 times at **every** place. **It is missed.**

| | Peak before | Peak now | Push before | Push now | Furthest off now |
|---|--:|--:|--:|--:|---|
| T15, shot 55, a corner | 2 of 12 | **11 of 12** | 10 of 10 | 10 of 10 | peak 1.54 times |
| T15, shot 57, a corner, charge nearer | 0 of 12 | **12 of 12** | 8 of 8 | 8 of 8 | peak 1.44 |
| T15, shot 46, two ways out | 1 of 13 | **11 of 13** | 10 of 13 | 10 of 13 | peak 1.96 and 1.67, push 1.69, 1.65 and 1.53 |
| The same three, tunnel three blocks wide | 3 of 37 | **30 of 37** | 25 of 31 | 26 of 31 | peak 2.08, push 0.60 |
| Town: streets of 6, houses 12 high, 1 t | 6 of 32 | **22 of 32** | 5 of 32 | **27 of 32** | peak 2.61 and 0.48, push 0.46 |

The town is the one of `probe/build-city` (#1727), against the equations' values printed there. "Before" is this branch's front without the rule; that trial's own front, of `laws-fast`, had 0 and 2 of 32. All places one by one: [trial-t15.md](trial-t15.md) and `probe/laws-t15/results`.

**Why it misses.**
- Shots 46 and 57 have the same charge at the same distance, yet their published push before the corner differs by up to 2 times, and two gauges across from each other give 510 and 730 kPa. One value cannot be within 1.5 of all of them; the push there has not changed by this rule.
- In the town the first places, 9 blocks from the charge, have half the push: the charge stands on a crossing and the rule starts it as in the open. In the first width of a side street the real wave clings to the far wall; the rule makes the section even, so by the near wall it is two to two and a half times too strong, at the far one right.

**Our solution of the gas equations** (`probe/laws-ways`: straight ways 1, 3 and 5 wide, streets of 5 and 7, corners, side ways): 94 of 96 places within 1.5 times, before 15. The two: 1.55 behind a corner three wide and 1.69 in the way five wide, four blocks from the charge. It smears a front, so places are compared by how far in the open the same solution is as strong.

## What did not get worse
- **Open ground:** the same, the rule finds no walls. **A great wave from far off in streets** (the nuclear one, whose push was right at 28 of 28): the same to the last bit over 56,000 places, for the rule works within 64 blocks of the burst.
- **Rooms and houses:** the nine joined houses and the twenty buildings are the same to the block; closed rooms and rooms with a door in T15 too. Of thirty-odd cases with a charge in a yard one differs by a block of 510: a garden wall behind the charge makes a street of it.
- **Time of the front alone, ms. Not met where there are ways:** in the open and at a house it is up to 1.6 ms, under one hundredth of a whole house burst (250 to 650 ms); in streets a fifth slower, in mazes a half, in a dense town nearly three times.

| | Before | Now |
|---|--:|--:|
| open ground | 7.8 | 8.2 |
| house in the open | 23.2 | 24.8 |
| tunnel | 33.2 | 38.2 |
| street | 28.1 | 33.9 |
| grid of tunnels | 39.2 | 57.1 |
| town, 1 t | 62.6 | 167.1 |

## The seam of front and air
T15's push is now the greater of the two pushes, the front's and the air's, and no longer their maximum at each moment: by section 6 of the [foundation](foundation.md) the front is the gas's first instant and not a push beside it. Without the rule this changes the tables by 1 % at most; with it the old way counts the push twice. `-Djoin=old` gives it.

## Not covered
- **Short ways,** under three widths, out of a room: still the open front, in a cave's mouth of two widths 0.25 to 0.4 of the equations. The far end of the same cave's long way is at 0.55.
- **Farther than 64 blocks** from the burst: the front there is as it was, in streets too.
- **Walls that break.** What the stronger front breaks is given out, but it is not led on through the hole.
- Winding, ragged caves are not held against the equations. Low wide halls stay rooms. The engine's faster copy of the front (`laws-fast`) has no such rule.
- The running game: this is the law alone.

## To repeat
`probe/laws-ways/run.sh` (the equations' places, the town, the far wave), `run.sh time`, `run.sh judge` (works the equations again); `probe/laws-t15/run.sh`. `OPT=-Dways=false` before any of them: the front without the rule.
