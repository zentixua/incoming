# The split into libraries and mods

What the engine is, its words (mods, engine, game; laws, scene, base, bridge) and which law is on: [laws/foundation.md](laws/foundation.md). Here: the parts as they are built, their borders, shared types and calls. They are older than those words and keep their names.

Goal: one universal chain of cause and effect. A missile, TNT, a fireplace or another mod's launcher gives a cause; the same laws decide what breaks, falls, burns
and smokes. It is a sandbox of simple laws: we write laws, never scenarios, and scenarios come out of the laws meeting each other. The test: something nobody
planned happens and is right, with no line of code for that case. Every part has one responsibility and can be used without the others' weapons.

## Who does what
| Part | Its work | Not its work |
|---|---|---|
| Volume (client, own jar) | shows matter, heat and push as smoke, dust, fog | where they come from |
| Explosions | wave, gases, harm to mobs and players, fireball, flash, blast sound, heat given, dust lifted by the wave | whether a block breaks |
| Destruction | strength, what breaks, crater, thrown and falling pieces (one model), support, blows below, rubble pile, its dust and sound | why the load came |
| Fires | what burns, spread, soot, charring, putting out, flames, roar, its smoke | falling of what burnt through |
| Laws (`mod/laws`, pure Java) | account of matter, time, and the solvers of what follows, behind a small language ([for mods](../dev/engine-language.md)) | anything of Minecraft's |
| World (`world`, the bridge) | the engine in a world of the game: copies of land, what is written and owed, saves, mods' way in (`LawsOf`) | any law |
| Base, with a client half (scene) | block facts, air and wind, clocks, work budget, chunk readiness, one block writer (claims, light, far terrain), the cause of an event; client: the one volume engine, light, sound mix | no look or gameplay of its own |

Mods: Incoming (all; only its strikes; nuke, blackout, weapons); Explosions mod (explosions + destruction); Fires mod (fires + destruction). All with volume.

## The mods of the world's explosions and fires
`mod/explosions` and `mod/fires` (working ids `zentix_explosions`, `zentix_fires`, provisional until the first release) hold no law of their own: which events are theirs, whose they are, and what follows from them.
- Explosions: all ordinary ones, but what an author's tag leaves out, `zentix_explosions:keeps_its_explosion` for entity types (what explodes) and for damage types (an explosion without an entity). A mod lists its own there, so neither
  needs the other; Incoming lists its rounds and strikes.
- Fires: every block of the game's fire warms what it touches (`Fires.warm`) by the law of a touching flame instead of the game's chance; once something burns, our fire goes on and the game's block goes, except on what
  feeds a fire for ever (a hearth). Lava, lightning, flint, dispensers and other mods' fire need no case of their own: all end in that block. Campfires light nothing, burning mobs and arrows stay the game's, and so does fire on a Create craft: our fires do not reach into one.
- Together: the explosions mod hands its heat to fires when it finds that mod; without it an explosion that lights leaves the game's fire.

## Rules of the border
- Volume depends on nothing of ours. Calls go down only: explosions -> destruction; all -> base; fires reach destruction through the caller; client halves -> volume through scene.
- Libraries never look for each other or for installed mods. A mod registers once what follows from its own events (heat, weakened block), found by the origin in the `Cause`, so Incoming + Explosions mod leaves TNT fire vanilla.
- Explosions -> destruction: ask, offer the list to claims, then an open event that removes blocks in portions and starts support when closed; plus a load field for far glass.
- Laws work on snapshots of blocks, not only on the live world: the nuke keeps its own planner and uses the same laws.
- Every fire cell, fall and explosion keeps its cause in the save; that is how "only ours" is told apart. World mods never take our own explosions twice; other mods' ordinary explosions are taken by default, with a tag list of exceptions (install it and any weapon mod is transformed). Three levels for a foreign weapon: alone = vanilla; with our mods = taken over, charge estimated from the
  vanilla power; direct integration through the API = real charge, direction, place of burst. The libraries' licence must allow the third level: it is decided before
  publishing, and until then no foreign GPL code goes into a library.
- Every library keeps a small documented `api` package apart from its inside, with an example that uses nothing else.
- The libraries ship inside our own mods and are not announced or offered to other authors until our mods have proven them and the concept, borders and `api` have settled; Artem says when. Every outside user turns a change of the `api` into somebody's broken mod. Until then the `api` may change, as long as our released mods of
  mixed versions still run together; from the libraries' own public release on it changes only by addition or with a new major version.
- Two nested jars: volume, and one effects library with the other parts as modules inside, borders held by the compiler. Each library is a Gradle subproject with its real version: a jar of a bare source set gets a hash for a version, and the loader cannot merge the copies of two mods. One version and release for all mods. Test: mods of mixed versions.
- Neutral new ids, old public ones still read. Libraries add no blocks, items or entities (the falling-piece prototype may challenge this).

## Imports
May import: laws -> the JDK alone; base -> laws, Minecraft, NeoForge; all others also laws; world -> base; scene -> base, matter; destruction, fire -> base (client halves: scene); blast -> base, world, destruction (client half: scene);
Incoming and world mods -> all. Nothing else; the class path of each subproject holds it. No weapon, nuke or `incoming` word in a library.

## Shared types (`ua.zentix.base.api`; the client half `ua.zentix.scene.Scene`)
A change of a type changes this section in the same PR. SI units everywhere, places in blocks. `mod/effects/src/lab` `Example` uses nothing else.
- `Cause`: id of the event, origin (which mod), who (player, entity type or none) and `WorldRules`: what the world allows, taken when the event is ordered. Saved with every running fire, fall and pool.
- `BlockWindow`: block states of a box; a `Shot` is readable off the server thread, shares its sections with the other shots of the tick, answers `UNKNOWN` for what is not in memory and whether a place
  has changed since (`current`); `without` shows it with blocks gone; `empty` tells when a whole section is air for sure, so a reader passes over it. **All laws take this, never `ServerLevel`.**
- `BlockFacts`: `Material` (strength, mass, limits, what it becomes in a pile), share of a full block, fuel in kg, alive, wet; one shared object per state, no allocation. The data map `zentix_effects:facts` first, then a guess from the block's traits.
- `Load`: peak, impulse, seconds, the way it pushes and the face it comes to (a zero way: gas pressing from inside a room). `Load.Field`: load by place and time, for wide sweeps (glass).
  Whether the back is free is read from the window by the one who answers.
- `Heat`: `Pulse` (energy with the place of its source, so a wall shades what is behind it) or `Fall` (fuel, embers or a burning charge that comes down: kg, place, spread).
- `Consequences`: receivers a mod registers once for its origin, found by the event's `Cause` (code cannot be saved, a fire after a restart must still find them): `heat`, `weakened`, `charred`, `moved`, and `spreads`, whether its fire may light what it was not put on; `question`: the explosion claims are asked with, where a mod's own has a source and damage of its own. Default: nothing, and fire spreads. A library never looks for another or for a mod.
- `OwnExplosions`: marks an explosion a library started and every claim question, with its `Cause` and, for a charge, its kilograms (`kg`): whoever listens to `ExplosionEvent` reads them there.
- `ClaimAsk`: a question to claim protection, sent only by its `ask`: entities, sounds, explosions and block changes other mods answer it with stay out of the world.
- `BlockWriter`: the only way a library changes the world: asks claims with the `Cause` (one refusal closes that chunk for the event), leaves a chunk that is not ready (`ready` tells it from a refusal) and a block that is another now. Neighbours react to `set` only when told: `wake`. `watch`: a mod that keeps something about blocks beside the game (far terrain, light at the edge of what is loaded) is told every change. `log`: a mod that keeps a block log is told what stood there, what stands now, what a chest held and the `Cause`, for each block of `set` and of a mod's own write wrapped in `logged`: no event of the game tells of these, while `exploded` and `wake` go the game's own way and are heard there. `exploded` removes with the
  vanilla `Explosion` (drop rule, the block's own reaction). `may` answers beforehand.
- `Running`: the one way in which what goes on is told to players: an event's state to those near, or to whom the event's own rule names (`Hearers`), late joiners included, each with its age; and `News`, what moves or changes every tick, in an event (`Event.tell`) or on a piece of land (`tell` by chunk): all of a tick, whoever's, in one packet to each player, in the order it was told. `newcomers`: what a late joiner gets in place of the news he missed (null: asked again on the next tick). Falls, explosions, burnt blocks and gas all go this way; no part has packets of its own.
- `Vents`: gas by the openings it goes through (`Vent`: place, way, size, kilograms a second, speed, warmth, soot, dust; below 0: in), from whatever law works air out: it says every tick what goes where, players are told only when the stream is no longer what it would be by itself. `Openings` makes holes out of single faces of blocks (`Struck.Out` of `mod/laws` names them; `Inside`: which air was a room's). The client half (`scene`): a jet of smoke and dust out of each, and its roar (`JetNoise`, `scene/sound/Roar`). A charge whose gases are told of so gives only the rest where it stands (`Detonation.stays`).
- `WorkBudget`: one per server, sized by the mod that has a setting for it; a part registers a lane: a simple worker, or one with a queue (`UnitQueue`), its own `WorkClock` and an early window before the worlds tick; `background` for laws on a shot, each kind of work under a name of its own, for the kinds go by turns; `helpers`: whose threads, and how many, such work may cut itself into parts for (destruction's `Split`).
- `Cores`: makes pools of background threads (`pool`), a new one always here: each has its own size and queue, together no more work at once than the server's thread, the picture and the game's own work leave cores for, what a player waits
  for first. A task never waits for one of another pool.
- `Air`, `Wind`, `Stability`, `LocalWind`, `StandardAtmosphere`: the one air of a world, the same on both sides without a packet; `Sea.of(level)`: where heights above the sea start (a client is told).
- `Curves.smooth`: the one smoothstep. `Pois`: beds, bells and workplaces the world has no record of, written down before one goes.
- `CleanAir`: all smoke and dust of a server taken away at once, for every player; nothing is ended, and who joins later is not shown what went. Its command `/clearsmoke` is the library's, one however many mods ask: a library alone gives a
  server no command, each of our mods asks for it in its constructor. Who shows smoke beside the volume hears of it by `Scene.cleared`.
- `Moment`: something a command does to all worlds of a server at once (`/clearsmoke`, `/clearfire`): when it was last done, saved and told to players.
- `WorldClock`: the clock of what stays on the ground, saved with the world; an event's own clock is its part's.
- `Indoors`: how far the air of a room is counted and how one too large for that passes into the open, for a blast's gases and a fire's smoke; `Roofs`: how far up the roof over a place is.
- `Shock`: the law of the wave in air (peak, impulse, phase, arrival, reflection), used by blast, destruction, hearing and the nuke.
- `Scene`: the only `Matter` of the client (`host`: Incoming lends its engine; without it the scene runs a plain one), `add` a source, `dust` of a block, `lamps` (they light smoke, and blocks through the game's own light engine), `paint` for flames before glass and smoke, `flash`, `shake`, `sound` with its delay by distance (every event of every part and mod in one mix, `scene/sound/Ear`: one ceiling, quiet ones become a rumble), `add(Body)` for a moving solid. `Shadows`: what is neither a block nor an entity casts a shadow under a shader pack (`iris/IrisShadowMixin`). `scene.view` is what lies in the frame, for whoever draws after the world: `SceneDepth` (distance to the world, LOD mods included, and to a see-through surface before it), `SeeThrough` (that surface's light and tint), `OpenAir` (light of the sky, of lamps and of lights in hand near the eye), `FxViews` (camera feeds and screens of other mods: what a view keeps of its own), `ShaderPack.on()`. `scene.light` is the light and the air by distance: `WorldLight` (sun, sky, weather and haze as smoke takes them), `Daylight`, `Sight`. Incoming's layer and the plain scene read the same; Incoming only gives its own sun, which a detonation's top sees longer. `SmokeSetting`: how fine smoke is where the scene draws it itself, one setting of the library, opened by the button of each mod on it.
- `Craft`: craft of Create Aeronautics (Sable): a place on one to the world and back, craft near a place, whether a place is in the far corner where their blocks lie. `push`: a speed given to it at a point, `velocity` its own there, `plotCells` its blocks. The writer refuses such places except through `explodedOn` and `brokenOn` (without an explosion), which ask claims about where they are in the world.
- `base/api/sound`: how a sound of known power comes to an ear (air, ground, shadow, background), the wave as the ear gets it and its dose, the same for a server that asks who hears it and a client that plays it.
- Stay in Incoming, as only the nuke, the blackout or engines use them: its delivery of whole chunks, pace of loading, recovery clock, light repair, engine sounds, the law of deafness.

## Calls between parts
1. blast -> destruction. Pure, no allocation on the hot path: `ask(BlockWindow, pos, Load)` breaks or not, share let through, starting speed; `contact(BlockWindow, face, axis, depth, kg)` the hole,
   the share that goes in, the crater (callable on the client too); `support(BlockWindow, removals)` what will fall and the pile it leaves, without motion, for the nuke and for falls nobody sees.
   Then blast offers the whole list to claims and to `Detonate`. Then `open(Cause)` -> event, `event.remove(portion, speeds)` nearest first in one front with the bodies (pieces fly at once), `event.close()`:
   support starts. Blast closes when the front has left the zone where it breaks walls, not after far glass, else a house hangs in the air; an event left open closes itself after 20 ticks (est.) with a log line. All blasts of one tick over one area ask before any removes; destruction keeps the list of open events. Also `sweep(Load.Field)` for far glass.
   A mod -> blast: `Detonation.of(at, kg, cause)`, then what is known (`flying` with the blocks it pierced, `on` a face and how deep, `fuel`, `by` whom, `unseen` if the mod shows it itself), `go(level, answer, gone)`; `gone` comes when the last block it took has left the world: light and break nothing there earlier.
   A mod that shows its strike itself (`unseen`) tells the client half what went off (`Shot`: charge, soot, fuel, way) and gets the same cloud: `LandBlast` over `Soil`, `WaterBlast` over water.
   The fire is one law too (`Fireball`): `BlastClient.fires` lets one mod draw the fire of ordinary explosions with the picture it has for its own; without one `FireDraw` draws it.
   blast -> destruction, far away: `Destruction.sweep(level, Load.Field, Cause)`: only glass on the street goes, as the wave comes to it; a charge does it by itself.
   a wave -> what of a fall is in the air: `Destruction.gust(level, from, near, far, Gust)`, once a tick for the ring it has crossed: it pushes the pieces there and breaks them as any blow does. What stands stays the sender's own.
   All charges of one tick are counted over the same world and only then break it. Fuses, the way into the target, fragments and what fuel does stay with the mod: blast only gives `Heat.Fall`.
2. fire -> destruction: `weakened` or removed, through `Consequences`, wired by the caller.
3. blast -> its caller: `Heat`; the caller hands it to fire, to vanilla fire or to nobody.
4. destruction, on commit: removed blocks -> support -> falling pieces -> blows on what is below -> one rubble pile, in the same running event.
5. client: each part gives `MatterSource`s, lights and sounds to scene; scene holds the only `Matter`. Every running event sends its state to a late joiner.
6. Base marks every explosion a library started and every claim question; the explosions mod takes only unmarked ones, all ordinary ones by default, exceptions by tag.

7. Matter for the picture: nothing is counted twice. Crater soil: destruction's pure law, computed on the client by blast and put into one source with its soot. Broken walls, falls and the pile:
   destruction's own dust from what was really removed, crater soil excluded. Blast adds gases, soot and what the wave lifts from ground left whole. scene alone turns soil into matter. One source per fire, pool, pile or front, never per block:
   at most 1024 sources act in a step, the card's budget is common. Light inside smoke is given only by the owner of the flame.

8. One ear, one shake and one flash per client live in scene; blast and the nuke give the dose and the light.
9. Ore and contents are never lost: a broken block drops by the explosion's rule (one list per event) or gives its item when its rubble is mined; chests and machines spill where they stood.

10. `Consequences.moved(from, to, piece)`, so fire travels with a flying wall and goes on in the pile; whoever changes a block's look (charring) tells destruction, so its pieces look
   the same; blast gives its `Heat` before blocks are removed; the block gone and the piece born reach the client in one packet; the tick of the burst itself is portioned (one house took 49 ms in one tick).

11. Falling and flying pieces are walls for matter too. Destruction's client gives scene its big pieces as moving solids: boxes with place, turn and speed, small pieces not at all; at most 64, big and near first. A piece becomes a solid in the frame
   its blocks vanish (of a great fall some frames later, rather than hold the frame), and the other way round when it settles, else a hole opens for a moment. Also serves craft and doors. The engine's side: `Matter.add(Solid, Motion)`.
