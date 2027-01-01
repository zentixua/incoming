# Wants

`whole`: said directly (a thing left to the library on trust is still `whole`; DIARY says how much trust). `detour`: works, but roundabout or by a fiction. `not`: the library has no word for it (the mod still does it its own way). Nothing was run, and every substance name is a guess.

| # | Want | Whose job | How said | Verdict |
|---|---|---|---|---|
| 10.1 | One bag does nothing much, small heap melts and smokes, only a great hot closed stock explodes | mod (the chemistry arguably library) | `read(bag).get("warmth")`, own thresholds, `game.enclosure`, `give(...put("smoke").steady())` | detour: the mod writes the explosive's law itself; wanted a declared substance `ammonium_nitrate` with melt, decompose and confinement laws, or `Laws.substance(...)` |
| 10.2 | Smoke grey to red-brown, pops and sparks, minutes to leave | mod | `change(Gift...put("smoke"/"nitrogen_dioxide"))`, `give(heat(5000).light(500))`, own 240 s count | whole |
| 10.3 | Water stops it, bags spoiled but safe | library (cooling), mod (spoiled) | `give(...put("water", kg))`, `read` warmth, `game.spoil` | whole (on trust that water cools) |
| 10.4 | White mist dome; blast heard across town noticeably after the flash | library (front), mod/game (dome, sound) | `heat(J).light(J)`; sweep `read(p).get("pressure")` every tick | detour: wanted `hear("arrived", place)` or a front news with radius |
| 10.5 | Silos shelter the streets behind | library | `give(...heat(J))` | whole |
| 10.6 | Windows break far; glass hurts the exposed, not those behind a wall | library | `give(...heat(J))` | whole |
| 10.7 | Quay gone, sea pours in, ships thrown, reddish cloud stays | library (blast, cloud), game (water flows) | `heat(J)`, `put("nitrogen_dioxide", kg).heat(J).over(5)` | whole |
| 1.1 | Torch flame grows tall and blue before the gas catches | mod | `read(tip).get("kg/methane")`, `game.blueCap` | whole |
| 1.2 | Fire starts at my torch and runs along the ceiling and round corners | library | `give(Gift.at(tip,0.3,by).heat(200).steady())`, `change` | detour: a flame said as 200 W of warming; wanted `Gift.flame()` / `Gift.spark(J)` |
| 1.3 | Thin pocket singes, right mixture blows out props and rails | library | `put("methane", kg)` | whole |
| 1.4 | A shaft drains the pocket | library | nothing; `seam` and `pocket` only | whole (on trust that gas rises) |
| 1.5 | Doors and wool keep gas back; opening spreads it | library | nothing | whole (on trust, wool least) |
| 1.6 | Furnace, sparking lamp, blaze, flint all set it off | library (ignition), game (what is a flame) | `game.flames()` → same steady heat; `strike` → `heat(5).light(0.1)` | detour: same as 1.2 |
| 1.7 | Bird slumps before I choke | mod | `read(at).get("kg/methane")`, `game.slump`, `game.choke` | whole |
| 5.1 | Grey curtain over hills, reaches me minutes later from that side | mod, game (curtain) | own front; `game.curtain`; `give(...put("water",kg).over(1))` | whole |
| 5.2 | Snow deep in the lee, thin windward | library | `hold(Rule...plus("wind",...))`, `put("snow", kg)` from y=220 | whole (on trust that falling and lying snow drifts) |
| 5.3 | Puddles, mud that slows, drying in sun | library (puddles, drying), mod (mud) | `put("water")`, `read(block).get("lies/water")`, `put("water", -kg)`, `game.mud` | detour: rain is balls on a grid and drying is the mod taking water off; wanted `Gift.over(area)` per m2 and the sun |
| 5.4 | No rain under any roof; drumming by material | library (shelter), mod (sound) | rain from above; `read(roof).text("matter")`, `game.drumming` | whole |
| 5.5 | Smoke, banners, leaves, sail show one wind | library, game | `plus("wind")`, `read(p).way("wind")`, `game.lean` | whole |
| 5.6 | Deep snow slides off and buries | library | `read.get("lies/snow")`, `put(-kg)`, then `put(moved).push(...)`, `hear("struck")` | detour: the mod takes the snow off and throws it; wanted snow that slides by its own shear, or `Gift.loosen()` |
| 5.7 | Open door in a blizzard: drift inside, fire burns low | library | `put("snow").push` at the door, `heat(-J)`, `read(fire).get("wind")`, `game.flameHeight` | detour: snow is injected indoors; wanted wind that carries snow through openings, and fire that answers to it |
| 15.1 | Marble speeds up, slows, flies off ramps | library (written in the mod) | own integration, `read.way("weight")` | not: wanted a mod's own body, `Laws.body(shape, mass)` |
| 15.2 | Marbles bump; iron knocks wood off | library (written in the mod) | own impulse code | not: same word, a body |
| 15.3 | Ice, wool, slime, honey differ | library (written in the mod and game) | own table, `Touch.roll/bounce` | not: wanted `Rule.times("friction"/"bounce", ...)` and `read` of them |
| 15.4 | Any blocks make track | game | `game.touches` collision shapes | whole (the library has no shapes of blocks) |
| 15.5 | Marble rings, presses, opens, tips | game | `game.hit`, `laws.touched` | whole |
| 15.6 | Same start, same run | mod | fixed steps, join order, no chance | whole |
| 15.7 | One block each while rolling, not on a marble | mod, game | `place(...)`, `laws.touched` | whole |
| 20.1 | Rooms move with me inside each hour | game (contraption) | `game.lift/pose/settle`, `touched(..., cause.spares("falls"))` | whole (the library has no way to move blocks or make a frame) |
| 20.2 | Furniture, cats, builds move; ball rolls on tilt | game; library (gravity) | `game.pose`; `read(ball).way("weight")` | detour: whether gas, heat and lying matter go along is unsaid |
| 20.3 | See the house change; hear gears through the ground | game, library (shake) | `hold(Rule...plus("ground",...).over(0.5))`, `game.sound` | whole |
| 20.4 | Obsidian jams it, strains, stops | library (does it bear), mod | `give(Gift...push(N).steady())`, `read(block).get("load")`, `game.obstruction` | whole |
| 20.5 | Weights sink; unwound, it slows and stands mid turn | mod | own height | whole |
| 20.6 | Players meet only at some hours, pass at windows | mod, game | `Room.turnsAtHour` schedule | whole |
| 20.7 | Changing a gear changes the wing | mod | `read(gear).text("matter")`, `get("bears")` | whole |
