# Wants

Nothing was run: `whole` means the interface has words for it and the code says them, not that it was seen to work.

| Want | Whose job | How I said it | Result |
|---|---|---|---|
| 3.1 flash lights the night, hard shadows | game (renderer) | `game.sun`; the energy itself is 3.2 | whole |
| 3.2 facing side chars and burns, shadow stays untouched | library | `give(Gift.light(7.5e11).over(0.4))` | whole |
| 3.3 silence, then a front of dust | library; drawing it is the mod's | `Gift.heat(2.1e12)`; front found by `read("pressure")` on 48 lines each tick | detour |
| 3.4 nothing, then no roofs, then only windows | library | the same `heat` | whole |
| 3.5 cloud rises for minutes, seen from afar, leans | library (air), game (drawing) | puffs moved by `read.way("wind")`; beyond memory by their mean | detour |
| 3.6 ash downwind for hours, crops and animals | library (fall, wind); mod (dose) | `put("thedevice:ash")` at once, and `steady` from the moving cloud; `read("lies/thedevice:ash")` | detour |
| 3.7 bunker: survives, shaking, lights out, sound through rock | library; lights are the mod's | front by `heat`; `hold(Rule.plus("ground"))`, `read("pressure")` at the ear, `game.lightsOut` | detour |
| 4.1 long runway, wrecked gear | mod (wing, wheels), library (gear breaks) | `push` steady; blow by `push` from contacts; `hear("broken")` | detour |
| 4.2 shake, stall, recover | mod | wing law in the mod, said as `push(...).steady()` and `change` | whole |
| 4.3 silence, then a boom that cracks windows | library | `heat(0.8 MJ)` each tick behind the tail; `read("pressure")` at the ear | detour |
| 4.4 jet wash pushes, burns, blows away | library | `put("air", 45).push(...).heat(...).steady()` | whole |
| 4.5 tree tears off a wing | library | `push` on both touching blocks from the game's contact; `hear("broken")` | detour |
| 4.6 eject, empty jet flies on, parachute | mod; library for push, wind and crash | `push(0, 1440, 0)`; `way("wind")`; fuel `put("kerosene")` and `heat` | whole |
| 4.7 refuel, rearm, walk on the wing | mod, game | `refuel`, `rearm`; walking is the craft's | whole |
| 9.1 trail for a minute, bent by high winds | mod (drawing), library (wind) | points moved by `way("wind")`; made-up wind where unknown | detour |
| 9.2 break-up, several booms, scatter of stones | mod (break-up), library (rest) | 3 × `heat` with `in`; 24 × `put(...).push(...)`; `hear("laid")` | detour |
| 9.3 bowl, rim, layers thrown out | library | `heat` at once under the ground | whole |
| 9.4 glass, steaming pool, ring wave that floods | library | `heat(...).over(10)` for glass and pool; 16 × `push` for the ring; flooding is only hoped for | not: a word for water that flows (`water` as a liquid), and `push` outwards from the middle |
| 9.5 hot stone glows, burns the floor | library (warmth, fire), mod (carrying) | `read("warmth")`, `heat(J).over(5)` with a guessed heat capacity | detour |
| 9.6 forged, lodestone, compass | mod; recipe is data of the game | `push` on the item; `game.compass`; recipe not written (a data file) | detour |
| 9.7 lines cross where it landed | mod | `note(...)`, least squares | whole |
| 12.1 tired soil, clover heals | mod | `harvest` | whole |
| 12.2 water seeps downhill, bog | library | own Darcy step in the mod; only water on the surface by `put("water")` | not: `read("holds/water")` and water that soaks into a block |
| 12.3 hard path | mod | `step`, `dig`, `touched` | whole |
| 12.4 rain washes soil, roots hold | library | own count of lost earth; block removed by hand, `put("dirt").push`; `times("shear", 0.5)` when soaked | not: flowing water that carries loose matter, and a rule quantity such as "washes" |
| 12.5 plants lean, shade | mod | rays in the mod | whole |
| 12.6 bees | mod | `beeVisits` | whole |
| 12.7 animals break a fence, graze, tracks, dung | library (fence), mod (rest) | `push(...).over(1)`; the gap is then used by the game's animals | whole |
| 16.1 brush and dial, step by step | mod | `paint`, `dial`, `stop`; `Deed.change` for the rot | whole |
| 16.2 moss and streaks where water runs | mod | `wet` from sky and gutters | whole |
| 16.3 beams rot, sag, come down, heap | library; rot and sag are the mod's | `hold(Rule.times("bears", f))` for each wooden block | whole |
| 16.4 worn steps and thresholds | mod | `walked` | whole |
| 16.5 trees, ivy, lifted paving | mod | `green`, `touched` | whole |
| 16.6 cared-for part, neat edge | mod, with the library's guard | `guard(...)` answers true in the box | whole |
| 16.7 other mods' blocks; one undo, chests full | library (substance), mod (undo) | `text("matter")`; snapshots from `guard`; `put(..., -1e7)` for rubble | detour |
