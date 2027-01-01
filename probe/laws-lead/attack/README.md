# An attack on `Stand`, `Door` and `Joined`

Everything is in-game blocks. Own buildings: `Site.java`, 20 of them (33 to 1299 blocks), and hand-made cases. Run `./run.sh <Class>` once
`../../laws-solid-c/run.sh Run` has built the law. Yardstick: `SolidB`, strength 0.5. Nothing outside this folder was changed.
`cure.patch`: trial cures of 1, 2, 5 and 6 for `Stand.java`, tried on a copy; not applied.

## Findings, worst first

| # | | What | Numbers | How |
|---|---|---|---|---|
| 1 | FATAL, rule | **A block of `Form.FIRM` (obsidian, anvil, bedrock, barrier) that hangs under anything fells the whole building, untouched.** Its `bend` is 0, so its pulled joint bears 0; `prove()` multiplies `spare` past the largest double, 0 × endless = NaN, and every joint it reaches rounds to 0 | room 9x9: 242 of 242 fall; two rooms: 430 of 430 | `Odd`, `Why2` |
| 2 | FATAL, rule | **Long thin things fall untouched:** `prove()` stops after 200 rounds, and a chain of joints needs a round each. What is left unproven is taken by `joints()` at the first event anywhere | walk 1 wide on one foot: 200 long stands, 300 loses 101 of 302, any material; stone road 3 wide held at one end, 300 long: 297; at both ends, 600: 1777 of 2181; free spiral ramp of 321 blocks: 119 by joints, then more; walk folded in 21 rows, 352 blocks: 151; 20 floors of 30x30 on one post each: 18018 of 18020 | `Long`, `Why2`, `Worst` |
| 3 | FATAL, rule | **Floating islands:** only the largest soil part of a thing that hangs is held (`afloat`), ties are all held. Two equal islands with a plank bridge: one grass block dug makes one the smaller, and it falls | 212 of 439 for one block, at 384 of 439 blocks tried; bridge of an uneven pair cut: 184 of 391; stone sky base, one block of its walk mined: 84 of 267 | `Odd`, `Look` |
| 4 | FATAL, rule of `Joined` | **Gas exists only if something solid is in the column right over the charge** (`roof`) | brick hut, one hole over the charge: 1 kg loses 0, 4 kg 8; charge one block aside: 55 and 127. Shaft 3x3x10 open above: 0, 0, 0, 4 at 1, 2, 4, 8 kg; one board in its mouth, 8 of 9 cells open: 17, 33, 77, 85 | `Who`, `Air shaft` |
| 5 | SERIOUS, rule | **Ground pulls.** The foot counts the bending strength of blocks that only stand on the soil, so a light hut holds a tower that leans | tower 5x5x26, four rows out but for the side at a board hut 5x5: 0 falls, 248 t left; alone or beside a brick hut all falls; yardstick 347. By hand: 245 t × 2 m = 4.8 MNm against 2.7 t × 3 m = 0.08 MNm | `Glue`, `Yard "tower half"` |
| 6 | SERIOUS, rule | **The order of the list changes the answer.** `edges` is written only on the plate's side, so `flood` from a pane that touches a wall along an edge calls it floating, from the wall not | post and pane: 3 or 4 lost; slant of glass on a mined wall: 0 or 7 lost, by shuffling alone | `Turn` |
| 7 | SERIOUS, rule and number | **Three deck blocks fell a whole arch bridge.** The deck's stub of 2 blocks had two holds, now one: half a reach; it drops, breaks the arch, and the halves go by reach and foot | 225 of 225 left; yardstick 0. By hand the stub needs 13 kNm a metre: the stone bears 2.4 by the law's tenth, 24 by `Break`'s own strength. So it is the tenth and the half reach. A larger hole there, 9 blocks, loses 0 more | `Why2`, `Yard "arch row"` |
| 8 | SMALL, number | **Too long a gap in high walls:** reach falls with the height of the run, and no span is asked for its moment | rampart 3x7x21, foot out but for a row at each end: 0 falls, 253 t over 19 m; yardstick 342. By hand 1.1 MPa pulled against 0.16 | `Yard ramp` |
| 9 | SMALL, rule | More loss, less ruin | 3000 pairs of nested holes: 14 clearly less (over 2 % and 5 blocks), worst 96 % (arch, 7), 64 % (crane); 394 ladders of 1 to 19 kg with the stand-in blast: 3, worst 23 % of a 57-block crane | `Mono` |
| 10 | SMALL, rule | `Joined` and the stand-in blast are not quite the same when turned | joined: 3 of 120 runs, at most 4 blocks; stand-in 2 of 1584, at most 4. The push differs, not the solid (`Who`) | `Turn 200 joined` |
| 11 | SMALL, trial only | `Joined` takes no building beyond x, z ±128 (`tops`): out of bounds | moved to x 140 and -140 | `Air far`, `Air minus` |
| 12 | SMALL, rule | A slant that meets a post one block under its top is not `joined`: rows under it count no brace | wall 9 high, strut to y 7: row 0 bears 55 kN, the one row that counts it 255 | `Strut` with `OPT=-Dlimits=true` |
| 13 | SMALL | Looked at afresh after every block, a cantilever grows without end, since each look takes what it finds as proven | board wall undermined block by block: 18 long afresh; in one look it begins to fall at 5 | `Odd` |

## Smallest general cures

- **1.** Every joint bears something pulled: where `pull` is 0, a tenth of `crush`. And no `spare` may become endless. Tried: 0 fall.
- **2.** No round limit; after 60 rounds the whole stuck part is raised, not its rim alone. Tried: nothing of `Worst`, `Long`, `Why2` falls untouched, and
  the slowest "as found" drops from 2.3 to 1.1 s. Without the second half the 9000-block snake did not end in a minute. Cost: inner joints of such a part are proven too strong.
- **5.** `if (!based[i])` before the foot's `af` sum. Tried: all those towers fall; the lead's twenty go from 26 to 27 of 28 (the watchtower comes in). **Price:** in `Run` the
  4x4 mast now goes over in 45 m/s where it was expected to stand, and the lone wall comes right: 47 of 50 as before.
- **6.** Write each edge on both blocks. Tried: one answer in all orders.
- **3.** Not tried. We cannot know what holds a floating thing, so a cut does not show that a part lost it: hold each soil part that was a part as found, and of man-made
  ones every part above a small size. At the least, never compare sizes that one block can turn.
- **4.** Not tried. Always make the air; its own openings then decide what stays in.
- **7.** Not tried. Ask the stub as what it is, one that sticks out, by the reach a new one would have.

## Tried hard and not broken

- Untouched: none of the 20 buildings loses a block. One mined block: barn, castle, dome, tree house, cellar, cabin, water tower lose 0 or 1 more. Elsewhere large falls are posts, masts and jibs that were the only hold (crane, ship's mast, spiral).
- Order, turn, mirror, shift of the solid itself: 1584 runs, no difference but 6 and 10. Two steps against one look: 2500 pairs, 1 clearly apart, by 6 blocks.
- Heavy parts on thin holds: 3000 random holes, a sum by hand of weight × lever at every plane: 1 over what it could bear 2.4 times (castle, 37 t, 5.1 times). That check sees only parts without a foot, so not 5 or 8.
- Overflow: none found but by 1. Zero thickness, fences, torches, leaves, blocks along edges, 3D chequerboard: no fault but 6.
- Time, one thread: 30,000 blocks at most 1.1 s as found (cube on one foot); 2.3 s the floors on one post each; settling under 65 ms. A 20,000-block tower 0.9 s. Memory was not measured.
- `Joined`: energy and mass hold to 1e-13 in vault, tunnel, cellar, outdoors; nothing broken came back; 37 ladders of 1, 2, 4, 8 kg: none clearly less. Few tries, for it takes 1 to 6 s each. Large buildings were not tried.
- Direction: ribs of full height 3 times, stepped 4 times, double thickness 5 times, a return wall 5 times the wind of the bare wall (576 Pa, which is the "stood in 20 m/s" floor, not strength); slants in a frame 3 times along, less across for the wind they catch.
