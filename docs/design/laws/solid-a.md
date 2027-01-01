<!-- RU -->

# The solid by road A: forces and moments in time, with joints that spend energy

@@VERDICT@@

Marks: **PROVEN** (a program named here, or a source), **REASONED**, **GUESS**. Everything is in-game blocks. Programs: `probe/laws-solid-a` (`run.sh <program>`), what they printed: its `results/`. Law frozen at commit `7cf7afe66` before the mark of T2 was drawn.

## 1. How others decide it

| Who | What decides | What it cannot do |
|---|---|---|
| Teardown | Only whether a piece is still connected. Its author names the fault himself: a house left on one voxel stands, "in reality it should just break" ([interview](https://pod.wave.co/podcast/software-engineering-daily/teardown-and-voxel-based-rendering-with-dennis-gustafsson-0b4d6e9b), EXCERPT) | no weight, no push |
| 7 Days to Die | Load a block hangs on over the load its side may hold ([wiki](https://7daystodie.fandom.com/wiki/Structural_Integrity), EXCERPT) | one number, no side, no lever |
| NVIDIA Blast | Forces spread over the bonds of blocks by rounds, separate limits for pull, crush, shear ([docs](https://nvidia-omniverse.github.io/PhysX/blast/docs/api/extensions/ext_stress.html), EXCERPT) | at rest; the rounds are a setting, so the setting decides what goes first |
| Today's `Frame` | An amount of load through bonds, a reach, a balance rule | no side of a push; fast and proven in play |
| Engineers, one member lost | Alternate path: take the column away, let hinges turn up to a limit, load raised for its suddenness ([GSA 2016](https://www.gsa.gov/system/files/Progressive_Collapse_2016.pdf), EXCERPT) | not for 1000 joints at once |
| Engineers, to the ground | Applied element method: rigid blocks, springs on their faces, explicit steps ([overview](https://en.wikipedia.org/wiki/Applied_element_method)) | slow; this law is its relative |
| Block codes UDEC, PFC, 3DEC | The same with damping by the force that is out of balance, which leaves steady motion alone ([PFC manual](https://docs.itascacg.com/pfc600/pfc/docproject/source/manual/numerical_simulations_with_pfc/pfc_formulation/energy_and_dissipation_mechanisms.html), read) | |

How Red Faction: Guerrilla does it is not published by its makers that we could find. Two results carry this law:
- **A joint that holds while it stretches makes the limit unique.** For bodies that flow before they part, the load at which they fall is bracketed from both sides and is one number ([limit theorems](https://en.wikipedia.org/wiki/Plastic_limit_theorems)); stiffness and the order of events drop out of it (REASONED from the theorems for our joints, which flow for a while and not for ever). A joint that snaps has no such number: who goes first decides.
- **Breaking costs energy per face,** not one stretch (the cohesive crack of Hillerborg, 1976; its length is E·G/f², [review](https://www.ias.ac.in/article/fulltext/sadh/034/02/0345-0367), EXCERPT). Here the face is always one block, so strength times way *is* the energy, and the size of the block is in it.

## 2. The law

A block is rigid, with its own mass and turn. Each face two blocks share is **four small springs at its corners**. Each spring:
1. pulled, bears up to its strength; goes on bearing it while it is drawn out; over the second half of its way the strength runs down to nothing. What it was drawn out it keeps, so nothing springs back and the crack closes without force;
2. pressed, bears until it crushes, and after it has parted presses on as two faces that lie on each other;
3. slides only past its cohesion and the friction of what presses it; sliding spends the same way.

Bending, tipping over an edge, rubbing and a cracked wall that still stands need no rule of their own: they are four corners. Blocks that touch along an edge alone have half a joint.

**Strength and way are the mod's own material table,** no new one: the moment a face bears is `bend · thickness² / 6` of `Material`, the way is its `turn`, or for brittle ones a quarter of its thickness (the arching limit `Break` uses, over a span of four). One set for all below.

| Chosen number | Value | What it is | Does the outcome hang on it |
|---|---|---|---|
@@NUMBERS@@

**What stands is proven by its block, not by its joint.** As found, a building carries its weight in the shape it has; that is its straight shape. What one face of a block has been seen to bear (2.4 times), the block's stuff bears at every face, and a joint is as good as the weaker of its two blocks; the material's own strength comes on top. This is what saves a free stair: when one edge block goes, its neighbours' sides, which had borne nothing before, are as good as the faces that had carried the whole flight.

**What hangs in the air as found** is held by its place, block by block; cut, the hold stays with the larger part (as in foundation.md).

**The step** is half a millisecond, a constant of the version, halved up to four times while some joint opens by more than a millimetre in it: what is thrown by a blast is followed finer than what sags. It depends on the building's own motion alone.

**Damping.** What whole joints tie to the ground loses its sway into it (4 a second); what has cracked free keeps its motion and loses only three tenths of what is out of balance. So a wall stops shaking and a tower still tips at its own pace.

**What comes loose falls** on what stands below, gives it its blow over 20 ms and lies there as weight. This is a plain stand-in for Move, each block by itself. A cracked-free body of which one block has come half a block from its place goes as one: it cannot be shown where it was.

**The same everywhere, bit by bit.** What joints give a block is added in whole numbers (a millionth of a newton), so order cannot show; inside a joint only sums that do not know left from right are used; the answer at rest comes from rounds whose sums are whole numbers too.

**Sleep.** A block out of balance by less than 0.2 % of its weight, slower than 1 mm/s and pushed by nothing is not worked. At 2 % it went wrong: over a mast of 48 blocks it adds up to a fiftieth of its weight sideways.

## 3. What was sharp, and what cured it

@@CURE@@

