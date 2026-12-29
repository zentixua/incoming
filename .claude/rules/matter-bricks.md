---
paths:
  - "mod/matter/src/main/java/ua/zentix/matter/{Brick,Givers,Matter,MatterCost,MatterEngine,MatterGrid,Release}.java"
  - "mod/matter/src/lab/java/ua/zentix/matter/LabState.java"
  - "mod/src/test/java/ua/zentix/matter/{Givers,MatterBudget,MatterCost,MatterRaid}Test.java"
---

# Bricks and cells of matter, and whose give way

The engine: `matter.md`. Lab: skill `smoke-lab`.

- The Effects setting gives bricks, cell angle and time (`OurSurroundings.settings`); a slow card gets less of three things, never less matter (`MatterCost`): larger cells by the steps' part of a frame (`next`); once they are at their largest or the bricks are short, steps of .1 s only (`rare`); fewer rays by the picture's part (`rays`, down to a quarter; neither rays nor steps are given up at 50 frames a second). Each answers for its own time, together they keep to `allowed`. `cells= rays= steps=` in the log; `-Dmatter.cells=1`, `-Dmatter.rays=.25`, `-Dmatter.rare=true` hold them, in the lab `LAB_OPTS=-Dlab.rays=.25`. Where the bricks are short larger cells save nothing, for `tight` fills the store again whatever is asked for here (`weak.sh`: 298 bricks with cells x1 and x4): 33 ms a step at 350 bricks on an RTX 3050 Laptop, at 20 frames a second one in every frame. When
  bricks run short all cells grow (`tight`), and bricks that would go soon (empty, or finer than asked for or even and already seen as their parent) give their slot to new matter at once (`MatterGrid.spare`) but never those a neighbour's matter is about to enter, unless finer than asked for (`Brick.claimed`, `leaves`): dropped, the neighbour makes them again a step later, blocky, and those begun together did so in one beat, a flash of the whole cloud every six steps. A step costs by the brick, so a brick that holds nothing is the first thing to look for
  (`run.sh bench … facts=1`). Fine bricks whose blocks were read and are full are dropped and remembered (`MatterGrid.full`) until `reread` names them, never by an estimate (`run.sh tunnel`); a brick
  of cells over 1 m may look full over a closed room, so it is never dropped for that. A new brick count is taken when the air is clean.
- Matter that gives way (`Event.aside`, an engine's trail) has the bricks the others leave (`MatterEngine.may`) and cells of its own coarseness: the others' cells are kept as if it
  were not there, whatever hangs in the air (`MatterBudgetTest`), and it pays for the card's time first, unless the others' part is over the budget by itself (`MatterCost.next`, `MatterCostTest`). A source that does not know its ground says NaN: a made-up height buries what stands where no chunk is loaded. Whose a brick is, `Givers` tells by the nearest source's cloud, which rises, and by how far a front has run, never the bricks by each other: a launch's few passed their right on along the whole trail.
- What is old and far off gives way to a fresh strike near the eye (`Givers.look`, `far`; `MatterEngine.gaze`): from the strike's first step it carries the coarser cells that the shortage of bricks
  and the card's time had put on the whole view, and all else has the setting's cells again (`aStrikeAfterABurstHasItsOwnCells`). It comes back to its own cells once nothing near is fresh. A source is remembered for ten minutes, smoke whose source is forgotten is old (`Givers.forgot`). A fire's breaths (`Event.steady`) are never fresh, or a burning house held it so for hours; where the old holds under
  a quarter of the bricks nothing gives way.
  Not by age alone: old smoke near the eye keeps its cells; only what a front lifted gives way there too, for it lies over the whole land (a strike 2 minutes after 15 kt had cells 15 times wider than its own).
- A burst comes whole in its first step. It begins with a whole step though its moment lies inside one, and its sources are known (`Givers.add`, `gaze`) before they are fitted to the cells: by the old smoke's cells a strike's fire became a plume of 60 m. Parts of a step are paid from what quiet steps left over (`MatterEngine.credit`); what needs more is born in as much more room (`Release.roomier`), never bit by bit:
  the air round it took its throw and it lay as a heap, with fine cells too. Only a layer on the ground owes the rest (`share`). How old matter is, its event says (`Release.age`), not the moment it was given: a fuel fire's drifting smoke stayed fresh and kept a hundred bricks. A place refused for matter that does not give way counts as a shortage whatever the free slots say (`denied`), or a cloud shows its bricks' border as a straight cut. Bricks kilometres wide are not made in rock (`GameBlocks.buried`). A finer brick is rock with the wide
  one it lies in, else it asks for a parent that is never made and is refused in silence. An old stem keeps its cells only close round itself (`MatterEngine.STEM`): the air beside it held the bricks a strike
  needs, and the strike lay as a heap. The lab's flat known land has fewer old bricks than the game: a strike there is tried with some 60 more held.
  Check: the lab's `mushroom` with `states=119`, then `state=… strikes=120/shahed/0/4930`, beside `burst=0 strikes=1/…`.
- The coarser levels (cells of 128 to 512 m) come for a cloud kilometres high, and once smoke in the coarsest cells there are fills the slots that are the coarse levels' own (`MatterGrid.coarse`, `deepen`, `hand` where the store is full): with eight levels an evening's haze held the whole store in cells of 64 m,
  every blast was born in such cells, and a nuke found no slots for its levels and had no cap. They need slots for parents, so they come early, out of the coarse levels' own last slots; neighbours on every side only a great cloud asks for, and only where there is room. Check: `run.sh hour`.
- What is told to go counts as room only where nothing that stays holds it (`MatterGrid.going`): most of an old mushroom's bricks are held by finer ones beside them, and while they were waited for the strike's cells grew. Beside such a cloud a strike has some 180 of 448 bricks: enough for cells of 2 m at 70 m, not of 1 m.
- A fresh cloud is near by how much of the view it fills (`Givers.SEEN`), not by a distance: old smoke gives way to a great burst kilometres off as to a strike beside the eye.
- A launch's cloud (`Event.fades`) covers half the view for minutes and is looked at for seconds. Alone in the air it leaves up to `LEFT` of the bricks unused from `FED` to `FED + YIELDS` s after it was last fed
  (`MatterEngine.resting`): slowly, or the cells are seen to grow. Any other matter ends that at once, and what is made for an expected burst comes out of the unused ones first.
- A brick goes to coarser cells once its matter is even (`fine` of `stats.csh`: soot, dust and mist over their neighbours' mean). A kind of matter left
  out of that sum loses its cells while it still has a shape: fog was gone after 8 s (`docs/design/matter/mist.jpg`, before and after).
- Programs are compiled one a client tick from world entry and outlive the engine (`MatterGl.program`): never compile on a blast's frame.
- With the engine closed or idle nothing runs per frame.
- Every upload and reading of the pass goes through `MatterStream` (mapped memory, copies made by the card, fences asked without waiting): `glGetBufferSubData` may
  wait for all queued frames even after its fence, for the driver's own copy queues last. `MatterWaitsTest` counts such calls. How long the render thread is in
  each part: `-Dmatter.calls=true` (lines `[matter] CALLS`, a frame over 8 ms at once), and what each pass costs the card in the game: `-Dmatter.passes=true` (lines `[matter] PASSES`, no waiting), what holds a pass back: `tools/nsight.sh`, in the lab the line `CALLS` of `bench … busy=N`.
- Whether matter is lost or made: `StrikeLab sums` (a raid's soot given, summed by the card and read back whole; `hills=`, `sway=`).
