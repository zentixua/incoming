# Trial: does the solid need the direction of force?

**Verdict: yes.** The direction, place and duration of a push belong in the outer contract from the first day, and the law to go for is one flow of **forces and moments through the joints of
blocks**. Today's scalar flow cannot be widened into it: it has no place for a side or a lever. Coarse beams are no substitute, they miss the joint that fails.

The vector law is a sound answer for **what a load does at rest and what gives first**: it agrees with sums by hand, and braces, ribs, buttresses, a tilt of the weight and a wall mined out all follow from one rule.
It is **not proven for how a fall goes on**: how much comes down in a partial collapse hangs on a setting of the solver, and a whole fall costs over a hundred times what today's costs. So today's solver may stand
behind the contract, saying that it ignores the side, until both are solved.

PROVEN: measured here (the command is named) or published (link). REASONED: argument only. GUESS: neither.
Code: `probe/laws-trial-force` (`run.sh <part>`; what each part printed: `results/<part>.txt`). A fresh reviewer tried to refute the first version; what it broke is corrected here, its runs are `run.sh counter <part>`. No production code or rule is changed.

Machine: cloud container, 4 threads of an Intel Xeon 2.10 GHz, 15 GB, no graphics card, Java 21. Times differ by up to a factor of two between runs. Today's law uses all four threads on a
large building, the two others one.

## What was compared

| | Law | Who does it so |
|---|---|---|
| **A** | Today's `Frame` as it is: an amount of load flows through the joints, more of it the stiffer way; reach and balance are rules of their own | Relatives, simpler still: [7 Days to Die](https://7daystodie.fandom.com/wiki/Max_Load) (mass against a load limit sideways), [Valheim](https://valheim.gaming.tools/structures/obsidian_pile) (support lost by the metre) |
| **B** | Blocks are rigid cubes; each shared face is a spring with six stiffnesses that carries a force and a moment and is judged by pull, crush, and shear with friction | The [applied element method](https://en.wikipedia.org/wiki/Applied_element_method), which engineers use up to collapse; in games [NVIDIA Blast's stress solver](https://nvidia-omniverse.github.io/PhysX/blast/docs/api/extensions/ext_stress.html), which passes linear and angular momentum through bonds with separate limits for tension, compression and shear |
| **C** | The same on coarse members: what hangs together in a cell of 4 x 4 x 4 is one node, the faces between two cells are one section that stays plane | Frame programs; Blast's graph reduction is a relative (its page calls that experimental) |

A fourth way, only equilibrium without stiffness ([Whiting, Ochsendorf, Durand 2009](https://people.csail.mit.edu/ewhiting/resources/pubs/WhitingOchsendorfDurand-09.pdf)), was read and not built. It too needs forces with a direction.
How Red Faction: Guerrilla and Medieval Engineers do it inside was looked for and not found published.

B solves by conjugate gradients with coarser levels of itself. Its strengths are game numbers (est.), set so that a one-block course breaks half a block past today's reach (4 for
brick and boards, 6 for concrete and logs) **when every block of it also carries a brick block's weight**, the allowance today's law makes too. Weights are the shared material's. So every number below in kN or g is a number of this model, not of a real house.

**Proof of what stands.** Before an event the load at rest is worked out once; a joint then bears at least 1.5 times what it bore, separately for pull, crush and shear. The worst joint gives
first, then all is worked out again. "Worst first" means here: all joints within 10 % of the worst give together.

## The claims

| Question | A, scalar | B, forces and moments | C, coarse beams |
|---|---|---|---|
| Agrees with sums by hand (`hand`) | no moment in it | moment of an overhang exact (balance alone, whatever the stiffness), its tip sinks 22, 11, 5 % too far at 4, 8, 16 blocks; portal frame 5-8 % too soft; a bar's share of stiffness 2-4 % low | right where two cells meet, blind between: for an overhang of 4 it reads 2 of the 38 kN m at the root |
| Mast 3, 6, 12, 24, 48 high in the wind, kN/m² at the fall (`mast`); by hand 27.8, 7.0, 1.77, 0.45, 0.12 | 12.0, 7.2, 4.8, 3.6, 3.0: 25 times too strong at 48 | 28.2, 7.0, 1.77, 0.46, 0.12 | 24 high: 0.45 |
| Mast 24 on ropes, first joint; by hand 0.89 | cannot be asked: a rope is no block. On stairs of blocks 9.9 against 3.6 bare: more ways down do help it (B: 3.26 against 0.45) | 0.97; falls at 1.70 | first 0.98, but the fall is never seen (196) |
| Push on a wall with buttresses behind, from the front / from behind / along, kN/m² (`push`) | 15.9 whatever the side | 28.8 / 18.7 / 46.2; without buttresses 5.2 / 5.2 / 38.7 | 35.7 / 22.4 / 84.1 |
| Push on the front of a brick hut, the same sides | 22.5 | 85.6 / 105.6 / 125.6 | 212.9 / 220.5 / 202.0: twice too strong |
| Five storeys pushed by their own mass, share of g at the fall (`brace`): bare, stairs of blocks as braces, a wall in the bay | 1.25, 1.25, 1.34 of its weight on every block: the brace does nothing | 0.31, **0.65**, 0.83 | 0.31, 1.09, 1.38 |
| Longest bridge that survives the loss of its middle pier, plain / with ribs, own weight only (`bridge`); by hand 26 / 34 | 11 / 15, an outer pier goes too when it falls | 25 / 31 (falls at 27 / 33) | 29 / 35, a pier goes too |
| The same with a brick's weight on every block of the deck (`counter reach`) | 11 / 15: it always counts that weight in | 17 / 23 | not tried |
| House foot mined block by block, falls when so many are gone (`mined`): hut of 27, brick house of 28, cottage of 35, tower of 24 | 12, 12, 9, 8 | 24, 20, 31, 12 | 24, 20, 31, 12 |
| The same if every look takes what it finds for proven | 14, 14, 18, 11 | 25, 23, 31, 15 | 25, 23, 31, 18 |
| Same blocks fall in any order of input (`order`, 3 shuffles) | yes | yes; with holds in the air only since their choice was made by place (`counter house`) | yes |
| Same blocks fall when turned or mirrored (7 ways), five storeys | 0 of 7: 859 to 1069 fall. Without its strength drawn by place still only 1 of 7 (`EVEN=1`) | **7 of 7** | 1 of 7 |
| Same when moved by 1, 2, 3 blocks | 2 of 3 | 3 of 3 | 0 of 3: depends on where the cells lie |

All of the table is PROVEN for these buildings. The order and turning rows cover three buildings; on the two that go almost whole (cottage, tower) every law passes.
B also passes all 13 variants where a part falls: a bridge pier, a cottage's front, a corner of the storeys (`counter inv`).

What the sums by hand prove: that B is worked out rightly. They use B's own strengths, so they do not show that these strengths are right, nor by themselves that today's numbers are wrong. Against A stand the *shape* of
the mast's row (a mast twice as high bears a quarter, not five sixths) and the side of a push.

"A" in the push rows is `Frame` alone, whose `press` is a weight from above. In the mod a blast on a wall is judged by `Break`, which knows the axis (free wall 0.5 across, 16.3 along) but not front from behind of a buttressed
one (0.6 and 0.6, `counter break`), and toppling by `Poise`, which has a lever for weight. So today three rules share what one law should do, and none of them passes the push on to the rest of the building.

**A brace against hand calculation.** Bare, the frame sways 5.49 mm at 0.1 g. By hand 2.75 mm if floors do not bend; with floors that bend over a third to a half of their width, and
shear in the posts, 5.0 to 6.1 mm (REASONED: the width is a rule of thumb). First joint by hand at 0.24-0.30 g, model 0.21, fall 0.31. Straight bars of the same section
halve the sway (2.70 mm; by hand 1.11 if neither floors nor posts give, so that sum is too stiff to test it) and lift the fall to 0.51 g; a stair of blocks, two thick where it steps, gives 3.07 mm and 0.65 g. So a brace built of blocks really is a brace: **2.1 times the push**.

**An earthquake** is the same solver with the weight tilted: no new code. **Wind and blast** need time as well (`blow`, a mast whose own time is 218 ms):
- 1 kN on every block for 2 ms does 0.08 of what it does at rest, for 120 ms 1.93 times (one mass on a spring by hand: 0.06 and 2.00);
- the same 20 N s bends it 2.3 times harder within 2 ms than within 30 ms;
- a pier that goes at once loads the bridge 2.1 times as much as one that is gone at rest. Engineers double the load for this ([UFC 4-023-03, 2005, appendix](https://stg.wbdg.org/FFC/DOD/UFC/ARCHIVES/ufc_4_023_03_2005.pdf)). The falls in this trial are worked out at rest, without that factor.

## Old builds that never obeyed physics

PROVEN (`falls`, `wild`): 337 buildings of 60 blocks and more, 332 of the game's own and 5 of our reference ones, 115 000 blocks.
- If only the material counts, all 165 village houses stand, even at half the strength. 15 of the other 172 lose blocks: city and mansion pieces cut out of a larger whole. Doubling the strength still
  leaves 11, so no choice of strength saves them.
- Seven builds made to be impossible (a 41 x 41 plaza on one post, a pyramid on its point, a tower on one post, a roof on four corners, a bridge of 80, an arm of 30, a house in the air): by material six fall. With what stood
  taken for proven none of the seven loses a block at rest, which follows from the rule itself.
- Joints that need this: 1165 of 261 747 (0.4 %) in 18 buildings. With the margin of 1.5 the proof changes 1651 joints of the vanilla pieces, 0.8 % (`counter store`): a short list, small enough to be kept with the world.
- One low block mined, 4044 times: more than 8 blocks fall in 0.2 % of cases in village houses for A and for B alike; in the other vanilla pieces 2.2 % for A, 0.9 % for B.
  Half the building and more goes 18 times for A, 10 times for B (5 with a margin of 2.4, `falls-margin-2.4.txt`).
- **Mined right at their hold, impossible builds are worse off with B** (`counter wild`, every block round the hold; random blocks missed them). Whole builds lost: plaza 8 of 8, tower on a post 8 of 8, pyramid 4 of 8; A loses none.
  With a margin of 2.4 the plaza and the pyramid stand, the tower still goes 8 of 8. So 1.5 is refuted, and no margin tried saves everything. Whether a tower on one post *should* fall when its hold is cut is a question of taste.
- **Holds in the air are not solved.** The house in the air has four, and falls whole when one certain of them is mined (`counter house`). A few held blocks are not enough, whoever picks them.

What this does not show: these are the game's buildings, not players'. No library of player builds was at hand here.

**Mining out a wall shows that proof must be kept.** If every look takes the present state for proven, each block mined forgives the one before: the tower stands to 15 instead of 12, today's cottage to 18
instead of 9. The proof belongs to the building as it was built, not to the look.

## Time and memory

| `speed`, `near`, `whole` | Blocks | A | B | C |
|---|---|---|---|---|
| Made and first load, ms | 173 / 1120 / 8532 / 110 560 | 0.7 / 2.2 / 29 / 488 | 1.7 / 16 / 112 / 2925 | 0.3 / 2.0 / 12 / 232 |
| One block gone, answer for all of it, ms | the same | 0.1 / 0.5 / 5.5 / 77 | 0.9 / 15.5 / 71 / 1684 | 0.2 / 1.4 / 6.0 / 184 |
| One block gone, only 10 blocks round it asked, ms | 11 056 / 110 560 | not tried | **20 / 29**, no joint off by more than 1.6 % of its strength *in this tower full of walls* | not tried |
| Memory, MB | 8532 / 110 560 | 4 / 46 | 7 / 110 | 5 / 81 |
| A whole fall to its end, ms | 1120 / 8532 | 165 / 94 | **18 800 / 30 300** (172 and 129 answers) | nothing falls |

- Time and memory grow about in step with size for all three; B needs a few more rounds in a large building (24 at 8532, 41 at 110 560). PROVEN.
- The time of the answer near one lost block does not depend on how large the building is. PROVEN for one block. **Its accuracy depends on the building** (`counter near`, 10 blocks round): flats, cottage and deck off by 0.012 and less;
  a frame of posts by up to 0.32 of a joint's strength, its worst joint at 0.18 where 0.39 is true; an arm of 20 at 4.2 where 19.7 is true. What the border takes over warns of the frame (0.5-0.8), hardly of the arm (0.29). So the near answer
  is a first guess that may be far too low, never a verdict that all stands.
- The whole fall is the open problem. The number of answers is what costs, and each gets dearer as joints soften and the building comes close to moving freely: 100 to 300 rounds instead of 30.
  The two sides were not equal: B ran at 0.3 of its strength so that something falls, and 7821 fell against 3012 in the larger case.

## What the trial taught about the law itself

1. **How a fall goes on is not determined yet.** Blocks fallen of 1104 when the corner of the five storeys is lost, at 0.3 of the strength (`counter group`), by which joints give together:

   | Within so much of the worst | 20 % | 15 % | 10 % | 5 % | 1 % |
   |---|---|---|---|---|---|
   | Joints that snap | 912 | 646 | 636 | 908 | 998 |
   | Joints that give (used in all other tables) | 621 | 127 | 493 | 313 | 112, not settled |

   Today's law drops 636; that one cell shows the same is chance. All giving at once takes 1079 and 700 (`sweep`). A bridge pier is stable, 210 to 231 in every setting (today 232). This is a fault of form, not of numbers: a chain of answers at rest does not
   say what goes first. The likely cure is to follow the movement in time, which `blow` shows the same solver can do (GUESS: it was not tried on a fall).
2. **An answer must be exact to 1e-4.** At 1e-3 the end of a fall changes (503 instead of 493, 803 instead of 624); from 1e-4 to 1e-6 the count is the same in every case tried (`exact`). It makes a fall repeatable, not right.
3. **Strength is still to be set.** At full strength B leaves standing much that falls today: a corner without its four posts, a cottage without its front half. The step from a fallen corner to none lies between 0.3 and 0.5 of the strength with joints that
   give, between 0.7 and 1 with joints that snap. One reason is the brick's weight above: B's floors carry only themselves in these runs.
4. **Large partial falls are not right.** Twelve blocks of the ground floor gone from the flats: today 3012 of 8340 fall, B takes 7821 at 0.3 and none at 0.6. Open, with point 1.

## What the outer contract carries from the first day

Whoever causes or reads something in the solid sees this, whatever solver is behind it:

1. **A push is a vector at a place, with its time:** force along x, y, z, and how long it lasts or its impulse. Never an amount "in block weights", as `Frame.press(node, load)` takes now. PROVEN necessary: `push`, `blow`.
2. **Weight is a field with a direction,** so an earthquake is a change of that field and not a kind of event. PROVEN sufficient at rest: `brace`.
3. **A material has pull, crush, shear with friction, stiffness, weight and how far it gives,** each in its unit. Not one "strength". REASONED from the joint's rule; A's own numbers already split the first three.
4. **A part let go comes with its movement and by what it broke** (pull, crush, shear, turn), so that whoever moves it need not guess the way it topples. REASONED.
5. **Proof is stored state:** per joint, only where it bore more than its material does with the margin, saved with the world, dropped when the block changes. No look may renew it by itself. PROVEN: `mined`, `wild`.
6. **A tie between two blocks that are not neighbours** (rope, chain, strut) is part of the solid. PROVEN useful: `mast`.
7. **An answer comes in two steps and later than the question:** near the event soon, the whole building when it is known. The first is provisional and may be far too low. Nobody may rely on an answer within the call. PROVEN by the times and errors above.
8. **A hold in the air** is a thing of its own in the contract, stored like a proof and chosen by place, never by order of input. PROVEN necessary (`counter house`); how it is spread so that no single block carries it is open.
9. **A solver says what it ignored.** Today's one behind this contract answers "side and duration ignored".

What must not stand in the contract: joints, cells, rounds, stiffness scales, the reach in blocks. They are the solver's.

## What would overturn this

- **The course of a fall.** If no rule for what gives next makes the count steady when its settings move by a few per cent, the vector law stays for pushes and first damage only.
- **Cost.** If a whole fall of B cannot be brought to about a second for 1000 blocks, working near the event and on several threads, the same: a cheaper law must run the fall. The contract does not change either way.
- **Player builds.** If on a few hundred real ones B with kept proof fells more on one mined block than today's law does, the margin or the proof is wrong. On builds made to be impossible it already does.
- **Strengths.** If no one set gives both a partial fall of the flats and a standing village house, the joint's rule is wrong, not only its numbers.
- **C with sections looked at inside each cell** might become usable; as tried it is about ten times faster than B and wrong where it matters. It is good as B's own coarser level, which it already is.
- For the scalar law to win, someone must show a mast whose strength falls with the square of its height without giving it a lever. That is a moment by another name.

## Still open

- Bending under its own weight as it leans (a thin mast that buckles) is in none of the three. By the published formula a brick post one block thick would buckle past some 60 m here (REASONED).
- Stiffness and movement together were tried on a mast and one bridge only, always unbroken.
- Glass, doors and leaves: glass and doors are weak joints here, crowns were left out. Slabs, stairs and fences count as whole blocks of their material, fences as thin posts.
- Two falls at once, craft, water and heat were not touched.
