# Wants

Nothing here was run against a working engine. "whole" means the calls say the want, trusting the library to do what its comments suggest.

| want | whose job | how said (calls) | verdict |
|---|---|---|---|
| 5.1 rain front seen, arrives from its side | mod (front), game (curtain) | `give(put("water").steady())` from the sky, `Deed.change` to move it | detour: a front is a grid of balls |
| 5.2 snow deep on the lee side | library | `hold(Rule.plus("wind"))`, `give(put("snow").steady())` | whole |
| 5.3 puddles, mud, drying | library (water lies), mod (mud, sun) | `read("lies/water")`, `put("water", -kg)`, `touched` | detour: evaporation is a removal the mod says; wanted sun or evaporation in the library |
| 5.4 dry under any roof, drumming | library (dry), mod (sound) | `read(roof)`: "matter", "lies/water" | whole for dry; detour for the sound: no news of rain landing |
| 5.5 one wind for smoke, banners, boats | library, game | `hold(plus("wind"))`, `read.way("wind")` | whole for this mod; others must read the library |
| 5.6 snow slides off and buries | library | `hold(times("bears/snow"))`, `give(push)` | detour: the mod picks slopes and starts the slide |
| 5.7 drift through an open door, low fire | library (drift), mod (fire) | the wind rule and snow; `give(heat(-J))` on the hearth | detour: depends on walls shading a wind rule, which nothing promises |
| 7.1 ice path that grows and thaws | library | `give(heat(-J).over(1))` on block after block | detour: growth is the mod's sequence of balls |
| 7.2 light boulder, falls when the spell ends | library | `hold(times("density").times("shear").sticks().over())` | detour: weakening shear stands in for "light enough to push"; wanted a way to loosen a joined block |
| 7.3 two streams meet in fog | mod | `give(heat(±W).steady())`, `change`, `put("steam")` | detour: meeting point and fog are the mod's |
| 7.4 cold cracks hot furnace or lava | library ideally | `read("warmth")`, `times("pull")`, `heat` | detour: a fiction of weakness plus a small blast; wanted thermal shock |
| 7.5 light player carried by gust | library | `times("density")` radius 0 on the player's frame, `plus("wind")` | whole, if creatures obey density |
| 7.6 other mods' machines and carts | game (machine), library (cart) | `read("warmth")`; the density rule on the cart | detour for the machine; cart unverified |
| 7.7 place stays marked for days | mod | `hold(times("weight",0).sticks().over())`, `give(heat.steady())` | detour: wanted `Rule` on "warmth"; the cold sleeps after a restart |
| 13.1 tide bares the beach | library ideally | game `setWater` + `touched` | detour: wanted a water level, e.g. `hold(Rule.plus("level", ...))` |
| 13.2 boat tilts on mud, floats again | game | `read("matter")` under the boat | whole (floating is the game's) |
| 13.3 waves, calm behind breakwater | mod | `read.way("wind")`, fetch by `read("matter")`, `give(push)` | detour: waves exist only for boats; wanted waves in the library or a ray query |
| 13.4 pools, creatures, driftwood, cargo | mod, game | none; game `spawnShoreFind` | whole (not the library's job); cargo is a named find only, not the sunken ship's real load |
| 13.5 sandcastle crumbles, footprints go | library, game | `hold(times("bears/sand"))`; `washFootprints` | whole |
| 13.6 gate holds water, turns a wheel | library ideally | mod's own basin arithmetic, game `driveWheel` | detour: wanted flow news or work taken from moving water |
| 13.7 door leaks below high water | mod | `read("pressure")`, `give(put("water").steady())`, `end` | detour: water is made inside; wanted a crack or permeability rule |
| 18.1 bell pitch and rattle | mod | own formula | whole (mod's job); metal density is the mod's own table |
| 18.2 swing, delay, echo | library ideally | `read("warmth")`, own delay, game `surface` | not: wanted `Gift.sound(joules, hertz)` with news of its arrival |
| 18.3 snow and forest soft, hall rings | library ideally | `read("lies/snow", "matter")`, Sabine in the mod | not: same word; the mod only imitates it |
| 18.4 resonance | mod | own comparison of pitches | whole (mod's job) |
| 18.5 whispering dishes | library ideally | game `otherDish` | not: wanted sound that reflects off shaped blocks; this is a scripted link |
| 18.6 birds, villagers, bear | game | `disturb` | detour: reach is the mod's guess, not a heard level |
| 18.7 still cold mornings, wind | library ideally | `read("warmth")` at two heights, `way("wind")` | detour: own rule of thumb |

## 2. Ironsights (2.1 to 2.7)
Not done. No code, diary or rows.
