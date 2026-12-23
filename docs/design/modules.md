# The split into libraries and mods

Goal: one universal chain of cause and effect. A missile, TNT, a fireplace or another mod's launcher gives a cause; the same laws decide what breaks, falls, burns
and smokes. Every part has one responsibility and can be used without the others' weapons.

## Who does what
| Part | Its work | Not its work |
|---|---|---|
| Volume (client, own jar) | shows matter, heat and push as smoke, dust, fog | where they come from |
| Explosions | wave, gases, harm to mobs and players, fireball, flash, blast sound, heat given, dust lifted by the wave | whether a block breaks |
| Destruction | strength, what breaks, crater, thrown and falling pieces (one model), support, blows below, rubble pile, its dust and sound | why the load came |
| Fires | what burns, spread, soot, charring, putting out, flames, roar, its smoke | falling of what burnt through |
| Base, with a client half (scene) | block facts, air and wind, clocks, work budget, chunk readiness, one block writer (claims, light, far terrain), the cause of an event; client: the one volume engine, light, sound mix | no look or gameplay of its own |

Mods: Incoming (all; only its strikes; nuke, blackout, weapons); Explosions mod (explosions + destruction); Fires mod (fires + destruction). All with volume.

## Rules of the border
- Volume depends on nothing of ours. Calls go down only: explosions -> destruction; all -> base; fires reach destruction through the caller; client halves -> volume through scene.
- Libraries never look for each other or for installed mods. The caller passes consequences (heat, weakened block) on, so Incoming + Explosions mod leaves TNT fire vanilla.
- Explosions -> destruction in three steps: ask, offer the list to claims, commit; plus a load field for far glass.
- Laws work on snapshots of blocks, not only on the live world: the nuke keeps its own planner and uses the same laws.
- Every fire cell, fall and explosion keeps its cause in the save; that is how "only ours" is told apart. World mods never take our own explosions twice; other mods' ordinary explosions are taken by default, with a tag list of exceptions (install it and any weapon mod is transformed). Three levels for a foreign weapon: alone = vanilla; with our mods = taken over, charge estimated from the
  vanilla power; direct integration through the API = real charge, direction, place of burst. The libraries' licence (GPL now) must allow the third level: decide before publishing the API.
- Two nested jars: volume, and one effects library with the other parts as modules inside, borders held by the compiler. One version and release for all mods. Test: mods of mixed versions.
- Neutral new ids, old public ones still read. Libraries add no blocks, items or entities (the falling-piece prototype may challenge this).

## Imports
May import: base -> Minecraft, NeoForge; scene -> base, matter; destruction, fire -> base (client halves: scene); blast -> base, destruction (client half: scene);
Incoming and world mods -> all. Nothing else; the class path of each source set holds it. No weapon, nuke or `incoming` word in a library.

## Shared types (in base, written first)
- `Cause`: who (player, entity, block or none), an id of the event, whose event it is (which mod). Saved with every running fire, fall and pool.
- `Blocks` (a window): block states of a box, readable off the server thread; from the live world or from a snapshot. **All laws take this, never `ServerLevel`.**
- `BlockFacts`: strength class, mass, thickness, span, fuel class, soil; by tags and a data map, one answer per state for all parts.
- `Load`: peak pressure, impulse, duration, direction; or contact charge in kg on a face. SI units.
- `LoadField`: load as a function of place and time, for wide sweeps (glass).
- `Heat`: a pulse (energy on a surface) or fuel (kg, kind, place, spread).
- `Consequences`: receivers the caller gives with an event: heat, lost support, sources for the picture. Default: nothing. A library never looks for another or for a mod.
- `BlockWriter`: the only way a library changes the world: asks claims with the `Cause`, waits for ready chunks, never the craft plot grid, light, notice to far-terrain mods, budget.
- `WorkBudget`: one per server; parts register lanes with a share. `Air`: wind, density, sound; `Clocks`.

## Calls between parts
1. blast -> destruction: `ask(Blocks, Load)` pure: breaks or not, share let through; blast gathers the list; `offer` to claims; `commit(removed, speed of each piece, Cause)`. Also `sweep(LoadField)`.
2. fire -> destruction: `weakened(place, share of strength left, Cause)` or removed, through `Consequences`, wired by the caller.
3. blast -> its caller: `Heat`; the caller hands it to fire, to vanilla fire or to nobody.
4. destruction, on commit: removed blocks -> support -> falling pieces -> blows on what is below -> one rubble pile, in the same running event.
5. client: each part gives `MatterSource`s, lights and sounds to scene; scene holds the only `Matter`. Every running event sends its state to a late joiner.
6. Base marks every explosion a library started and every claim question; the explosions mod takes only unmarked ones, all ordinary ones by default, exceptions by tag.
