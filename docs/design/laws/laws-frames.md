# Things that move: a craft in a hangar

Для Артёма, простыми словами:
1. Корабль, который стоит наклонно в ангаре, летит или разваливается, можно считать теми же законами, что и дома, отдельных правил для него не нужно.
2. Газ выходит из его двери, давит на стены ангара и толкает сам корабль не хуже, чем если бы всё стояло ровно на одной сетке блоков.
3. Плохо то, что взрывы и так считаются грубо, по блокам в метр: десяти процентов точности, которых мы хотели, нет ни у корабля, ни у обычного дома.
4. Если повернуть всю сцену на четверть оборота, ломаются ровно те же блоки, а при любом другом угле несколько блоков из сотни оказываются другими.
5. В игре это значит: взрыв в корабле, корабль, перебитый пополам, и пробоина на высоте получатся сами из общих законов, но сколько это стоит серверу в каждом тике, ещё не доказано.

Step 1c of the [foundation](foundation.md) and its section 4.4, tried outside the game on 1 January 2027. Programs and what they printed: `probe/laws-frames` (`all.sh`). Marks: **P** measured here, **R** reasoned, **G** guess. Nothing ran in the game. Pressure in tunnels (T15) is left out.

## The rule, as the foundation would print it
> **Every point of space belongs to one land: to the craft whose hull holds it, else to the world.** A craft holds its blocks and the open blocks of its grid that have its blocks on both sides along two of the three axes; a wall is there whoever holds the place, and what is open belongs to the smallest land that holds it. All else is asked of that.
> - *Air.* A block's piece of air is the part of it that is its land's own; what has less than 0.3 left goes to the neighbour it has most of a face with, so a hull does not leak and a narrower gap is none. Where a craft's open block looks out of the craft there is an opening to whoever owns the places before it, its speed counted against the hull's. Made anew once a tick, from the pose in its middle.
> - *Its way.* What a hull covers presses the air there, what it leaves lets it out, evenly over the tick, and the work is named. An opening that the hull had shut until then begins with the hull's speed.
> - *Push.* A face is pressed by whoever owns the places before it. All faces together are the craft's push, handed to its mod as a change of speed.
> - *Front.* It goes in the axes of the land whose block is nearest to the charge and meets everywhere the block that owns the place; whether that breaks is asked in the block's own land.
> - *Joints.* A craft stands on nothing: it is carried where its mod says it is, and every block takes the same speed up. A joint bears by how it lies to the weight, pressed or pulled across it, shorn along it. What no joint ties to the rest is a craft of its own; where nothing carries a part nothing in it is asked.

One law serves both. What was missing is the first sentence, and the joints: `Stand` knows only a weight that goes straight down.

## Against us first
1. **The 10 % of F2 is missed, and no single grid of a metre keeps it either.** With a hull at 30° two thirds to three quarters of the readings lie within a tenth, the worst are far off. The same scene drawn into *one* fine grid in two ways (along the hangar, along the hull) already disagrees with itself in 11 to 25 % of the readings. Most of the worst lie where the hull's pressure swings through nothing; but at 30° about a slant 27 % too much smoke is out of the door after 0.1 s, and one grid of a metre, straight, has 51 % too much. That is the metre's fault, not the joint's.
2. **The price is not shown (F10).** The looks alone cost 0.3 ms a tick for 500 blocks. Our own program, which makes lists and maps anew, takes about 10 ms for the same hull, and asking who presses its faces 1 ms more. A lean form is work still to do.
3. **A scene turned by any angle:** against a mark of 3 %, 2.2 % of the lost blocks are others in the mean with the charge in the hull and 5.0 % with it beside; the worst turn 6.5 %. 3 % more charge changes 6 and 3 blocks, a turn 2 to 10 and 2 to 6. Near a limit it can be more: in an earlier state of the program a rim of 48 roof blocks went at two turns of seven and stood at the others. Hangar and hull turn together here, so only the open air's grid is another.
4. **The front's shade (F9) is missed: peak by 13 to 53 %, push by 8 to 37.** On the sides that face the charge it is right within 3 %, whatever axes it runs in. In the shade it is 20 to 39 % off in the hull's own axes too, so it is the front's known fault on the slant and not one of frames.
5. **A hull that flies presses too much air:** at 20 m/s some 14 kN on 25 m² where a box has about 6, and for moments up to 5.5 kPa beside a hull that spins. Its mod has a drag of its own, so while gas works near it a craft is braked twice.

## What came out (P)
Readings within a tenth of the scene in one grid of 0.25 m, those next to nothing in both left out:

| | charge in the hull, 30° about z | the same, about a slant | charge beside it |
|---|---|---|---|
| **two grids of 1 m, joined by openings** | **49 of 65** | **48 of 66** | **45 of 68** |
| hull drawn into the hangar's grid, 1 m | 29 of 66 | 36 of 67 | 37 of 68 |
| hangar drawn into the hull's grid, 1 m | 40 of 65 | 44 of 67 | 40 of 66 |
| two grids of 0.5 m | 59 of 65 | 51 of 67 | 56 of 66 |
| the fine grid against itself, along the hull | 54 of 65 | 50 of 67 | 59 of 66 |
| for measure: all straight, one grid of 1 m | 51 of 64 | | 47 of 68 |

So two grids are as good as a straight scene on one, and get better as blocks get finer: the joint adds no error of its own that can be told from the grid's. Drawing one into the other is simpler and worse.

| | Result | Mark |
|---|---|---|
| F1 | hull on the hangar's blocks: the same numbers as one grid. Half a block off: 57 of 63 and 58 of 70, where one grid has 30 of 65 and 53 of 69 | half a block: missed, by the metre |
| F2 | the table; door against the wall: 28 of 29, and no gas gets out | missed |
| F3 | 1 m/s: gas 7 %, gone out 1, push 3. 20 m/s: across the door 8, 6, 4; door ahead 9, 3, 7; door behind 19, 12, 9. The drag is taken off on both sides. At 30° against 0.5 m it cannot be told from the metre's own error | passed but for the door behind |
| F4 | kg to 1e-13, J to 1e-12 of what was given, in all scenes and in the attack's: hulls that come out of a wall, spin, fill a tunnel. A shut hull driven down a shut tunnel as a piston: 699 kPa, by hand 700 | passed |
| F5 | three scenes, seven turns and mirrors each: no other block in 21 of 21. Any angle: above | quarters passed, any angle missed |
| F6 | 4 kg on a deck between two cabins: 13 blocks lost, two crafts of 112 and 114. The same parts when turned by quarters; turned freely up to 3 blocks near the limit differ. Gas in a cabin goes over to the new craft with no kg or J lost and its pressure within 1.3 %, but the swing in its door begins anew. That the pushes of parts add up is so by construction | passed |
| F6, joints | hand sums for one joint at 0, 30, 60 and 90°: right to the block in 8 of 8. A craft laid on its side against one built on its side: 200 of 200 the same | |
| F7 | 400 pieces against a hull turned anyhow: the same blocks whoever flies, kg m/s to 1e-15. True by construction, since only the speed between them enters | passed, proves little |
| F8 | hole of 1 m², half the difference gone after 79 ms on two grids and on one, straight or turned; by the sum 92 ms at the very best, 115 with a usual hole's loss. 4 m²: 28 and 23 to 29 | frames passed; **the law empties through a small hole 14 to 31 % too fast** |
| F9 | above | missed in the shade |
| F10 | 773 blocks of the world cut, some 1600 of its openings narrowed, 20 to 30 between hull and world | not shown |

**How much is enough.** 2 looks a side are too few (43 of 65, 41 of 68), 3 nearly do, 4 are taken. Openings made anew four times a tick change nothing that counts (door behind: 62, 8, 14 %): **once a tick is enough.**

**What broke on the way, and stays as rules.**
- A cut piece of air is as wide as the uncovered part of its face, not as its room: taken by room, 28 to 37 % too much gas went out.
- Who owns the place before a door is asked a little off it. Asked at the door itself, it was shut for a tick whenever it passed from block to block.
- Of two neighbours alike a sliver goes to the one nearer the charge. By the order of a list, a quarter turn cost up to 5 other blocks.
- A wall is there, whoever holds the place: a craft's open block had wiped out the world's wall in it.
- The gas a hull covers is *pressed*, never handed to where the hull has been: that was cheaper, closed every sum, and carried gas through shut walls.

## What the game gives (Sable 2.0.6, read in its jar, not run)
- **Pose, speed and spin** each tick, and a scale (`Craft.minScale`); a craft not at full scale was not tried.
- **Where it is carried:** forces recorded by place and kind (balloon, wing, propeller, levitation), if asked to keep them. A craft that rests on the ground or is held by another has no such answer: what touches the ground would have to count (**R**). Told of no lift, `Hull` asks no joint.
- **Its mass is no kilogram:** 1 for most blocks, 0.25 to 4 for others. So a push goes over as a change of speed by *our* kilograms, as `Craft.push` has it, which takes at most 30 m/s.
- **It parts a craft by itself** when no face or edge ties its blocks, the same 18 neighbours as ours, and can make a craft of any blocks given. So only what a *joint* lets go has to be said.
- **Air by height** has a function of its own there; whether ours or its is asked has to be one answer.
- Create's moving parts on a craft have a place and a turn within it: a land within a land, by the same rule (**R**, not tried).

**What is worth being exact about** (**R**). Hulls there are of full blocks, slabs, sails and moving parts. To the air a slab or a sail is a whole wall or none (half its face decides), so a hull's leaks are known to a block at best: being exact below a third of a block buys nothing. Worth it are the area of an opening (25.00 m² for a gate of 25 in all of 300 turns), the sums, and that nothing shut leaks.

## What it cannot do
- A wall of blocks that touch by edges only is shut on its own grid and leaks when it lies aslant: up to 1.9 m² of 16. A wall of full faces never did, in 600 places; nor did a round hull whose edge-joined sides are backed by its own inside.
- A gate less than 0.2 m from a wall is shut.
- Of two overlapping crafts of one size the first in the list has the open places.
- A craft's strength is proven for how it lies when it is touched. One that banks far while an event goes on has to be asked anew: an L of brick, proven level, lost 10 blocks at 60°.
- The joints bear weight, not the blast's uneven push, which could break a craft's back (not worked).
- A hull that goes over a block a tick, a craft that brakes, an event in which craft come and go many times: not tried. The front with the hull moving: not tried. In all F5 scenes the hull stands still.

## How it was checked
The fine grids were worked once and kept while the program changed: the changes did not touch what they use but for how sums are rounded. One land alone in this program loses what the lead's `Blown` does: 70 and 70 blocks, 188 and 186. A fresh reader attacked the rule without being told the outcome; its programs are `Attack1` to `Attack4`, run with the rest. It found gas carried through walls, kg that vanished, air of negative mass, the wiped-out wall, and four tests that could not fail; the first four are mended, the tests are named above for what they are.

## What should change in the foundation
4.4: the first sentence of the rule, "a wall is there whoever holds the place", and the joints by how they lie, in place of "asked in its own frame"; `Stand` as it is cannot take a weight on the slant. Section 10, row "Frames": tried; the metre's error is greater than the joint's; open are price and front. Row 1c of section 11: 10 % cannot be held by one grid of a metre, so the mark should be "no worse than the same scene straight in one grid".

## The mark, as written before the first run
"Within 10 %" is |two frames - one frame| over the larger of the one frame's value and a tenth of the largest of its kind in the scene. Read at 5, 20, 100 and 300 ms.

| | Scene | One frame it is held against | Passes when |
|---|---|---|---|
| F1 | charge in the hull; charge beside it; hull straight, its blocks on the hangar's, and half a block off | the same law on one grid of 1 m, for the half block of 0.5 m | gas, push, what goes through the door: 10 % |
| F2 | the same two, and the hull with its door against the wall, hull tilted by 30° | the same law on one grid of 0.25 m into which both are drawn. Beside it, to know what a grid alone is worth: the straight scene on one grid, 1 m against 0.25 m | gas in hull and hangar, push on each side of both, push on the hull as a whole, kg through the door: 10 % |
| F3 | hull moves at 1 and 20 m/s, gas leaves it | the same hull at rest in a wind, one grid | kg out, pressure, push on the hull: 10 % |
| F4 | all | | kg to 1e-9; J to 1e-6 of what was given, with the work on the moving hull named |
| F5 | front, gas, walls and joints together: the whole scene turned by quarters, mirrored, moved; then turned by any angle (the hangar a craft too) | the scene as it was | quarters, mirror, whole blocks: no other block lost; any angle: at most 3 % of the lost blocks are others |
| F6 | a craft cut in two by a burst | | every block is in one part or lost; what the parts are pushed by adds up to what the craft was; turned: the same parts |
| F7 | a piece of the world flies into the hull | the piece at rest and the hull flying at it | the same blocks lost; momentum to 1e-9 |
| F8 | a hole in a hull where the air is thin | the sum for a vessel that empties through a hole; one grid | time to half the difference, 10 % |
| F9 | the front on a tilted hull: what its sides get, what it shades | the front run in the hull's own axes; and on a grid four times finer | peak and push by side and in the shade: 10 % |
| F10 | price: a hull of 500 blocks, every tick | | links made anew in at most 0.5 ms of a worker |

And the simplest rule that keeps it: fewer looks at each face and block (1, 2, 4 a side), links made once a tick or at every step, no links at all (the hull drawn into the world's grid).
