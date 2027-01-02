---
paths:
  - "mod/effects/src/fire/**"
  - "mod/laws/src/main/java/ua/zentix/fire/**"
  - "mod/laws/src/test/java/ua/zentix/fire/**"
---

# Fires (`mod/effects/src/fire`, package `ua.zentix.fire`)

Borders and calls: `docs/design/modules.md`. Agreed with Artem (23.12.2026): a house burns down whole in minutes and starts small enough to be put out; a neighbour
catches only close by or downwind; a dry wood burns wide, a wet one hardly; indoor smoke suffocates from the ceiling down, so one crouches under it; logs stay
as a charred frame, leaves, wool and thin boards are gone. The tests in `FireTest` hold these; a change of a number that breaks one is a change of the agreement. What it is measured against, and where it misses: `docs/design/laws/fire.md`.

- The law is `ua.zentix.fire.law` in `mod/laws`, with nothing but the JDK (places by `laws/keys`, no fastutil); behind the engine's seam it is `Burning` (`seam/Heat`). It knows no Minecraft: `Place` answers what stands where (null: chunk not ready, the fire waits there), `Fire` steps, `Told` hears what burnt through. It is never
  told that it burns a house, a tree or after which weapon. Numbers are of the world: kg and J of a block, W/m² on a face, K; a number of the game's own says so.
- **One act:** a face burns by the heat on it and by its char (`gives`), takes its oxygen out of the piece of air before it and gives heat, soot and what did not burn to the same piece (`turn`). Nothing else makes heat, smoke or poor air,
  so a room that has no air goes out, smoulders and wakes when it gets some. How little oxygen a flame needs falls with the warmth of the air and with the heat on its fuel (`least`, `lives`).
  A burning face keeps of the heat only what its gas and its wood take (`face`), or a room on fire never gets hot. Smothered wood has coals for a quarter of an hour (`Cell.coals`) and lights again in fresh air.
- **Bursts:** `Heat.Pulse.burst` is the charge; its front tears flames off what it reaches straight (`Fire.front`), its gas goes into the air of a room that burns (`Fire.gas`), never into a room without fire.
- **The day** (`time.md`): a flame spreads in real time; what has nothing new to light takes its fuel at the day's pace (`pace`, 72 on a vanilla day). So a fire that grows is never hurried, a lone block lasts a minute or two, and what waits for a chunk waits.
- The outcome must not depend on the step (0.1 to 1.2 s give the same house) nor on hash order: cells are kept in a linked map, chance comes from place and seed.
- Air of rooms: `Halls` cuts what lies under a roof into pieces a block high and up to eight wide, `Draft` moves mass, heat, oxygen, unburnt gas, soot and steam between them by pressure, solved for the step's end, so a step may be a second. Air at
  the edge of a roof is out of doors, else the smoke of a house gathers under its eaves and never fills the room. The account of joules and oxygen closes to the last digits (trial `Account`); whatever moves something takes it from one piece and gives it to another.
  The client's volume shows the smoke; both must agree on the height of the layer.
  A hall read anew gets its air over place by place, and airs are in the chunk's save (`Halls.Air`).
  Harm asks for the smoke at a point (`Fires.smoke`): the eyes of one who stands and of one who crouches are in the same block, and the edge of the layer hangs between them.
- A step is cut into parts (`begin`, then `work` until true), so that it can be stopped; how it is cut never shows. Reading a hall (`Halls.Reading`) and moving its air (`Draft.work`) are cut as well: the longest part is a few ms in a hall of 120,000 places (trial `Units`). Only cells something happens to are looked at (`active`): a cold ruin
  is free. What a flame reaches is kept as cells and looked over every 3 s. Never add a scan of the world to every step. A flame outside that can light nothing takes one step in four, as long as all of them (`quiet`): what gives heat to cells in every step is taken in the mean.
- **What burns through goes by moments** of 15 s for each neighbourhood of 256 blocks (`moment`), and the word that blocks are weaker with it: the falls ask about a whole quarter of a town each time. Spread over every second it was half of what a burning town costs.
- What was read is kept until a block becomes another: blocks (`Known`), what a flame reaches, and halls with all that stands round them. So whoever changes blocks must tell the law (`Fire.changed`, by cubes of four in `Changes`): in a world `Became` does it for every `setBlock`, `Became.wrote` (and `gust`) for sections written past the world,
  `Field.refuse` for the claims; a test's `Yard` does it in `put`. What nobody tells of is read again by age, within about 80 s. Whoever calls from outside is answered by the `Place` itself.
- A step works beside the tick (`inside/Beside`, a thread of `WorkBudget.background`, the falls' own); the tick hands it the world and carries out what comes of it. While it runs all of the law, and `gone` and `marks`, are its thread's:
  - It sees blocks by copies of sections (`BlockWindow.shot`), kept from step to step until `Became` or `wrote` tells of a change there or `Known` drops the cube for its age. It lists at the start what the step will look at and asks for it at once;
    what else it lacks it asks for and waits, for the tick answers once a tick (`serve`). Biomes it reads from the chunks themselves.
  - What it tells (`changed`, `gone`, `faint`, `forgotten`) is written down and heard by the tick, in that order. A block that is another by then is no matter: `through` and `finish` ask the world again before they write.
  - Whoever needs the law at once (heat, a chunk with fire that comes or goes, `/clearfire`, the stop of the server) calls `mine` first: the step stands still at the end of its unit and goes on from there afterwards, so a unit stays short. What
    needs no answer is put off till then (`Beside.after`). Never call `mine` for what comes every tick: a step taken back
    waits for a thread again, and a large fire then loses its time (pieces that move are put off, a save reads the cells as they are, `burns` and `smoke` answer beside it). Measure it by the time lost between steps in the biggest fire (raid100, 300 s after), not by ms a tick alone.
  - A step that has not got to work for as long as lies between two (`Fire.every`), however often it was given and taken back meanwhile (the falls keep them all busy, or the machine is small) is done in the tick, in units of the lane, as is `finishOut`. Both ways give the same fire (`aHouseBurnsTheSameBesideTheTickAndInIt`).
  So ms a tick is reading and writing alone; what a step costs is seen in how many ticks lie between two.
- One lit block must light the next before it is burnt out (`oneBlockIsEnough`): its flame creeps over it and on by itself (`creeps`), quicker under others' heat. Quicker by itself it doubles the first minute, which has to stay small.
- Flames go up; the way down is what falls (`fall`): a block that burnt through drops burning on the first block under it. Without it a fire on a roof or on top of a heap in a wind
  takes only the row it was lit at.
- Flames go round wood but not through stone or a whole pane (`walled`). Water stops a block with the fuel it has left: it keeps its strength and burns again when dry.
- A puff (`Fire.puff`, a wind charge) ends flames below .6 of full strength and leaves the rest and poured fuel: a fire just lit can be blown out, a wall on fire cannot.
- Whether a fire lights others is asked once for each `by` (`Told.spreads`, `Consequences.spreads`): one that may not burns where it was lit and dies.
- Every cell carries `by`, the caller's number for who is behind it, from block to block. `Cell.Saved` is all a save needs. A block that is no longer what the cell says drops its cell.
- A hall has no size at which its smoke goes: a larger one spreads the same smoke thinner. Past 130 000 places of air, by the way from where the hall was found, it is the yard (`Halls.MOST`, by its measured price), and a large hall is read anew the seldomer the larger it is. Its roof is looked for 64 blocks up (`Roofs`): a hall higher than that is out of doors. `Place.top` ends the look at once where nothing stands above.
- `glow` carries fire over a gap; blocks lose warmth all the time, which is what makes a distance safe. Raise `GLOW` and whole villages burn.
- A trunk is told from a post by leaves over it (`grows`): only what grows burns by the dampness of the place.

## The world's half (`Fires`, `inside/`) and the client's (`client/`)
- `Fires.warm` is a flame that is not ours touching a block; a block of the game that answers fire itself (`onCaughtFire`: TNT) is told, not burnt.
- A cause is numbered only with what it warms, for every explosion is a cause; a number nothing carries is taken back and given out again (`Field.forget`), so whatever carries one is looked through there: `Fire`'s cells and halls, the airs kept for the save, `aloft`, `gone`, `news`.
- `Fires` is all others may call. One `Field` a level, in a non-persistent attachment, steps every `Fire.every` ticks on the lane `fire` of `WorkBudget`; a place whose chunk is not ready
  waits. The save is `Burnt`, an attachment of the chunk: three ints a cell, five longs more for one that is warm, the airs of rooms, and the causes once.
- `light` where the chunks round a place are not in memory stands lit in the save and starts when they are. A caller that writes whole sections past the world tells it with
  `gust`: cells whose block is another now go, and what its wind denies goes out. `touched` says a chunk's blocks may have burnt away; `seen` is what a client sees burn.
- A chest nobody has opened falls out with its loot unrolled (`base.api.Unopened`) before it is taken away: the game would roll it, and that may search the world for a structure.
- Burnt blocks stay the blocks they are: no blocks of ours, so any mod's wood burns and removing the mod leaves whole blocks. `Seen` is what a client knows, one number a place
  (`Looks`), sent when it changes and with the chunk; it drops a mark when another block stands there.
- Smoke uses up air like water does (`Harm`), so the bubbles warn before it hurts; only then the damage type `zentix_effects:smoke`.
- `Charred` wraps every block model and draws char and embers as a second skin at the same depth. It reads `Seen` on the threads that build sections: that map is replaced, never changed.
- `Flames` keeps burning blocks in boxes of flowing gas (`Flow`): a block stays in its box while it burns, or its flame would start anew. Cells are 1/6 m near, coarser far, 5 million in all. A box grows with room to
  spare, one new volume a frame; a volume given up is deleted some frames later (`Flow.sweep`), because deleting one the card still works on stops the frame.
  Only tiles of eight cells that fire reaches (`Flames.reach`) are solved and looked through, so an empty corner of a box costs memory only; a tile fire has left is cleared.
  The picture goes by a finer map (`look.glsl`, two cells): rays leap what holds no flame, and what the wind of the place leads no flame to before the next step. Its margin is how far gas goes between two steps, so a longer `STEP` or a higher limit of speed needs a wider one.
  The price of the picture is what the rays read of volumes: speed, two of gas and three of noise at each place in a flame. Boxes are drawn from the nearest on and a ray ends where nearer ones let nothing through, or in a wide fire a third of all reads are for what nobody sees; so colour
  goes to the frame once, at the end (`lay.fsh`). `tools/flame_gl.py <commit>` tells without a card whether the picture stayed and how many reads it takes.
  What stands round a cell is asked once a step (`div.glsl`) and kept for the steps of the pressure, which are the greater part of the price.
  Drivers make a program ready at its first use: `Flames.warm` uses each once on the way into a world, and a new one belongs there too.
  Steps are 1/30 s; the picture is one behind and lies between the last two (`S0`, `S` in draw.fsh): carried on from the last alone, the flame swelled by a tenth till the next step and fell back, a flicker 30 times a second.
  Its clock (`Pace`) is this client's ticks and the part of one, added as doubles: the world's time is the server's, which sets it a tick on or back, and a long and a float make a float, so in a world of 290 hours flames moved ten times a second.
  Rays begin at `TrueEye`, not at the camera: the sway of a walk puts .1 m between them, and the ray's way is read .1 m before the eye, so the flame stood blocks beside its fire or out of the picture. Look at both with `lab fire-foot`, `walk … aside`, `bob`.
  It draws before glass, water, clouds and particles and writes depth where it covers a quarter, or they would draw over it. Smoke would end at that depth, and its shadow darken it like a wall in the sun, so smoke is given the world behind the flames (`SceneDepth.bare`), the flames are kept apart as well (`OwnLight`) and the engine lays them
  among the smoke as two see-through layers (`Matter.Shine`): each ray tells how much smoke it met before either (`FLAMES` in march.csh). With one layer the thin rim of a near flame stood where the far one behind the smoke does, and vanished in a hard edge. The coarse front volume cannot: smoke a metre before a flame and a metre behind are one to it, and fire shone through smoke in patches.
  A camera feed has flames too: its own `OwnLight`, drawn into its own framebuffer (`FxViews.surface`). The gas is one for all who look, its cells as fine as the nearest eye of the
  last 2 s needs (`Flames.eyes`): by the eye that asks, a feed far off made the player's flames anew in every frame.
- Without OpenGL 4.4 (macOS), on nouveau (`Card`), or when a driver refuses the programs, `GameFire` puts the game's own fire on the open sides of burning blocks: a fire that hurts is never unseen. Near the eye all of it, thinner with distance (`Sparse`) out to 256 m, about 4000 blocks at most; a mesh a chunk, looked at by turns within a share of the frame's time. The work goes by frames, not ticks: resources may be reloaded in a paused game. Scene `lab fire-wide`. Try it: `MESA_GL_VERSION_OVERRIDE=4.1`
  with the later extensions switched off (`MESA_EXTENSION_OVERRIDE`), `tools/sandbox.sh start`.
- What water ends looks wet (`Looks.wet`), so the client gives steam and a hiss only there (`Seen.quenched`): a flame that burns out leaves none.
- `Hearths` joins burning blocks into sources of smoke, light, embers (`Ember`, a particle of ours without a registry entry) and sound; in a town they grow until 48 are enough.
  A piece of smoke is `Matter.Event.piece()`, for every giver: it begins a little later than it is told of, for the solver runs ahead of the clock, and only in a live game (the lab waits for each step). Told of late, a fire gives nothing for a step, then twice as much.
  On blocks a source shines from each side its flames are on, in the air there and with its whole strength (the game takes the strongest light, not the sum): a lamp in the middle of a wall
  lights neither the room nor the yard. In smoke it is one light, for smoke takes 64 in all. The game's light loses one a block,
  and a lamp stands halfway up its wall: grass at the foot of a tall house on fire is dimmer than beside glowstone. That is the game's limit, not a fault of the lamps.
- Fuel that was poured (`Heat.Fall` LIQUID) is `Stuff.POOL`: its place is air, so ask `Stuff.fits`, never compare the block with the cell's stuff. It runs down from where it lands, a step
  up at most; how long it burns follows from kg and places. Rain and splashes do not put it out, a block, slab or water in its place does.
  `Stuff.HOLDS` is what gas passes but fuel lies on (slabs, stairs, lava).
- A fire beyond a player's chunks is told to them as a short list (`Seen.Far`), so its smoke, and only that, stands on the horizon, until haze closes (`Visibility.CLEAR`; the 48 nearest); within their chunks they see the blocks themselves.
- `/clearfire` (`Fires.out`, `inside/PutOut`): the law puts out all it holds as a step begins; the game's fire blocks are looked for by chunk palettes, on what burns for ever they stay. A chunk written before the last putting
  out (`LastUpdate` of its save against `Moment.at`) loses its fires when it comes, so none is loaded for it. An event that lights in chunks written later asks `Fires.outSince` (a nuclear flash, the client's storm).
- `doFireTick` off: nothing is lit and what burns goes out; char stays.
