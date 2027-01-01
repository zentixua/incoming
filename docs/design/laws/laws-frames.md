# Things that move: a craft in a hangar

Step 1c of the [foundation](foundation.md) and its section 4.4. Written down on 1 January 2027 **before the first run**; results come below it.

## The rule on trial
**Every point of space belongs to one land:** to the craft whose hull holds it, else to the world. A craft holds its own blocks and the open blocks of its grid that have its blocks on both sides along two of the three axes. Of two lands that both would hold a point the smaller has it. All else follows from that one question:
air of a block is the part of it that is the land's own; the open face of a craft's block is an opening to whoever owns the places just outside it; a face is pressed by whoever owns the places before it; the front meets the blocks of whoever owns the place.

## The mark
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
