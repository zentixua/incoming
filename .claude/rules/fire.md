---
paths:
  - "mod/effects/src/fire/**"
  - "mod/effects/src/test/java/ua/zentix/fire/**"
---

# Fires (`mod/effects/src/fire`, package `ua.zentix.fire`)

Borders and calls: `docs/design/modules.md`. Agreed with Artem (23.12.2026): a house burns down whole in minutes and starts small enough to be put out; a neighbour
catches only close by or downwind; a dry wood burns wide, a wet one hardly; indoor smoke suffocates from the ceiling down, so one crouches under it; logs stay
as a charred frame, leaves, wool and thin boards are gone. The tests in `FireTest` hold these; a change of a number that breaks one is a change of the agreement.

- `law/` knows no Minecraft: `Place` answers what stands where (null: chunk not ready, the fire waits there), `Fire` steps, `Gone` hears what burnt through. It is never
  told that it burns a house, a tree or after which weapon. Times are game numbers (`Stuff`), heat is in shares of a touching flame.
- The outcome must not depend on the step (0.1 to 1.2 s give the same house) nor on hash order: cells are kept in a linked map, chance comes from place and seed.
- Smoke in rooms is two layers per room (`Rooms`), not a simulation: air at the edge of a roof is out of doors, else the smoke of a house gathers under its eaves
  and never fills the room. The client's volume shows the smoke; both must agree on the height of the layer.
- A step is cut into parts (`begin`, then `work` until true) for `WorkBudget`; how it is cut never shows. Only cells something happens to are looked at (`active`): a cold ruin
  is free. What a flame reaches is found every 3 s and kept as cells, so a town of 38 000 burning blocks costs about 9 ms a tick and a wood of 12 000 about 1 (est., measured beside
  another load). Never add a scan of the world to every step.
- Flames go round wood but not through stone or a whole pane (`walled`). Water stops a block with the fuel it has left: it keeps its strength and burns again when dry.
- Every cell carries `by`, the caller's number for who is behind it, from block to block. `Cell.Saved` is all a save needs. A block that is no longer what the cell says drops its cell.
- A hall over 6000 places of air counts as open: no smoke layer anywhere in it.
- `glow` carries fire over a gap; blocks lose warmth all the time, which is what makes a distance safe. Raise `GLOW` and whole villages burn.
- A trunk is told from a post by leaves over it (`grows`): only what grows burns by the dampness of the place.
