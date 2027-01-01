# Diary

## Before any mod (first read of the interfaces)
- There is no list of substances. "a word nobody knows in what is given ... throws", and the only substance name I meet anywhere is `iron` ("bears/iron"). Every other name I pass to `put` is a guess that may throw on first use. Looked for: a list, a constant, a way to ask (`Reading.get("kg/x")` gives NaN for "not known, or no such word", which cannot tell the two apart).
- "a mod's own word or substance has its name before it, `mod:word`". I see no way to define one (density, phase, colour, whether it burns or bursts). I took it to mean: `mod:x` is accepted as anonymous loose matter that I can weigh and read back. It could also mean it must be declared in a data file this interface does not show.
- `Laws` has no way to create a body or projectile, and `Reading` has no position. So whatever the engine flies, I only learn of it when `hear` says it hit something.
- `hear` takes "broken", "laid", "turned", "struck", "done". I looked for sound or pressure arrival at a listener and found none, although `heat` says "what is heard is the pressure that arrives". Who hears it? I assumed nobody plays sounds for me.
- Nothing says what the engine does on its own: drag, fire spread, water flow, waves, creature harm, heat conduction, suffocation, torches going out. I had to assume.

## Ironsights
- The bullet. Quote: "kg of a substance, loose: ... all else falls and lies" and "N·s along the axes of the place's frame: on what is put here" and "What is loose flies and hits what it meets by its weight and speed". I took `put("lead", 0.0095).push(m*v)` to be one projectile of 9.5 g at 820 m/s. It could just as well be 9.5 g of lead dust spread through one cubic metre ("put evenly into the blocks whose middles lie in a ball, or the one its middle is in"), which pierces nothing. This guess carries the whole mod. No way to say shape, calibre, hardness or "one piece".
- "or the one its middle is in": with radius 0, does the loose lead start at my exact muzzle point or at the block middle? For aiming this is the difference between hitting and missing. I assume the exact point.
- `spares(player.toString())`: "or the id of one body". I assume the string form of the UUID, and that a player's body id is his UUID. Needed because the bullet starts 0.8 m from his eye.
- Muzzle blast: "J, into the air and the matter there ... At once it is a blast, and very little of it a sound". Is 3.5 kJ into one block a bang, or a fire starter on a wooden loophole? Left it in.
- First read "what is heard is the pressure that arrives" as "the library plays the bang at the ears". There is no listener anywhere in the API, so I delay the sounds myself by distance/343 m/s. If the library does sound after all, players hear two.
- Crack past the ear: the library has the bullet, I cannot ask where it is. I recompute a straight line and ignore drop and drag.
- Ricochet: nothing about bouncing, angle or direction. `News` of "struck" has "push" but no direction or surface normal, and only comes when the thing met is hurt or cracked, which iron at a shallow hit would not be. I could not leave it to the library; I fire a second fictitious lead from a ray-cast of the game.
- Splash and loss of speed in water: I assume drag in water is the library's ("hits what it meets by its weight and speed" does not say so). No news of a piece entering water, so splash comes from the same ray-cast.
- "struck ... has met with more than it takes to hurt or crack it": unknown whether a barrel or TNT block hit by a pistol bullet crosses that. If not, no news, no leak, no boom.
- `hear` is "told after it is done": a TNT block may already be broken into pieces when I prime it.
- Leak: `put("water", kg).over(s)` I took as a trickle from that block. "water" is a guessed substance name; it might be a puddle of `lies/water`, not a game water block.

## The Device
- "At once it is a blast": I give half the yield as `heat` into a 15 m ball 300 m up and trust the library to make a front that travels, reflects, is shadowed by hills and goes through rock. Only the first word ("blast") is promised. The radius is a free guess: 15 m or 100 m may give very different craters and front strength.
- "light(joules): J that go by sight and stop at what they meet". I took it as thermal radiation that heats surfaces, falls off with distance, casts shadows and ignites wood. It could be only the game's light level (illumination). Nothing says it ignites, nor how `over(1)` changes that.
- Whether light is also something players see: no word. I draw the flash in the game.
- "Of over and steady the last said holds" and one `over` per `Gift`: so blast (at once), light (1 s) and hot bubble (15 s) are three gifts. Is `put` inside a gift with `over` also spread over the time? I assume yes.
- "What is heard is the pressure that arrives": again no way to hear it; sounds are mine, by distance.
- Dust front: there is no news of a front passing over open ground ("struck" is only of things hurt). I poll `read(...).get("pressure")` along 72 rays every tick. I do not know whether a front lasts long enough to be seen in "the last finished step", or how much the reading costs.
- "ground" m/s2 of its shaking now: it is a `Rule` word and not in the `Reading` list. I wanted to ask how hard the bunker shakes and gave up; shake strength is by distance. Also I could not tell whether a blast makes ground shaking by itself.
- Cloud: "smoke" is a guessed substance name. Does smoke rise with the heat, drift with "wind", and exist above build height or outside memory? `read` says "not in memory" for the far parts, so the far cloud is my own drawing.
- Fallout: nothing says loose matter drifts with wind while falling, or how fast a mod substance falls, so I do not give it at altitude and hope; I compute arrival by wind speed and lay patches with `give(gift, in)`. `thedevice:fallout` is accepted by the rule "a mod's own ... substance has its name before it"; how it behaves (falls? washes? blows away?) is unknown.
- `change` on a deed that has not started: "Until its tick it may be moved or made another by Deed.change". First I thought `change` would also restart the delay; the sentence "Its moment is moved by ending it and saying it again" tells me it does not.
- `deeds(mod)` after a restart: I cannot tell which deed is the blast, which the light, or when it is due: `Deed` has id, cause and `moved` only. An armed device survives in the library but my countdown, flash and sounds do not unless the game saves them.
- `hear("done")` does not give the deed's id, so I time the detonation by counting my own ticks.

## Thin Hull
- Vacuum: `times("air", 0)`: "how dense the open air is, its pressure and oxygen with it". I took "open air" to mean only air not shut in, so a sealed ship built in that world keeps its air. But "A ball about it lies in the world ... and holds for all in it" could empty the cabins too. Also unknown: how a ship's room ever gets its first air in a vacuum world (I rely on the tanks), and whether a radius of 3e7 m is allowed.
- "pressure Pa over that of the open air at this place": in vacuum I read it as absolute, in atmosphere as gauge. On re-entry the same cabin would read differently outside and inside space, and my vent logic only works in space. The same number means two things in one mod (see "Read wrongly" below).
- Nothing promises that air flows out of a hole, drags bodies and items, stops at doors, or is refilled. 8.4 to 8.6 are pure trust in the words "nearest its open faces join" and "wind".
- Is "air" a substance name? `kg/<substance> in a cubic metre of air` uses "air" for the medium, and `put("air", ...)` may throw. No word for oxygen either.
- Heat per block: `Gift.at(block, 0, ...)` "or the one its middle is in". In a frame, is the block at (x,y,z) of the frame? Assumed. Aerodynamic heating and drag by the library: nothing says so; I compute Sutton-Graves myself. If the library does it for a moving frame, my heat doubles it.
- Heat shield: looked for a rule word for heat resistance, melting point or insulation; `Rule` has density, bears, pull, crush, shear, weight, air, ground, wind. None. So I give a shield block less heat, which is a fiction: a shield behind or beside the flow is not honoured by the library.
- `heat(J).steady()` "heat in W": fine. `change` each 5 ticks: "New amounts and seconds count from the change": good.
- Ending sleeping gifts after a restart: `Deed` does not say what it gives. I guess from `moved("heat")`, `moved("air")`, and my own cause. This is shaky: a deed that has moved nothing yet stays asleep for ever, and `moved` "0 for what it did not touch".
- The vacuum rule is recognised after a start by a cause id I make from the world's name. There is no other way to ask "is my rule already here".
- `moved("air")` to charge the tank: nice. Whether air that could not go anywhere counts as moved ("else it waits in the matter") I do not know.
- Torches out, water boiling or freezing: I assume the library does both from pressure and oxygen. Not written anywhere except "oxygen with it". I did nothing.

## Falling Star
- I wanted to hand the whole flight to the library (put iron high up and push it). Dropped: `Reading` has no position, `hear` tells only hits, so I could not draw a trail, decide the breakup or know where it is. Also unknown whether anything flies correctly at 15 km and 3 km/s, or in unloaded land ("Land not in memory is owed what is given to it": does a flying piece count?).
- The hit. "What is loose flies and hits what it meets by its weight and speed" against "At once it is a blast". A real hypervelocity hit is both. I split the energy: half as the speed of `put("iron", m).push(...)`, half as `heat`. If the library turns the push's energy into heat itself, fine; if the loose iron just falls as a heap, the crater is half size. I cannot know which.
- `push` is momentum, so to give half the energy I scale speed by sqrt(1/2), which also cuts momentum by 30 %. No word for energy of motion.
- "blocks are never dug by it" stopped me for a minute: it is about negative `put` only.
- Does a blast throw up a rim and lay the local soil on top ("laid", "flying piece")? I trust "broken"/"laid" with pieces; it is not promised. Glass from sand, steam pool, ring wave in the sea: nothing in the comments mentions phase change or water moving. "turned" is the only hint of the first.
- I could not find "melt" or "turns into" anywhere; what a block becomes at a heat is the library's secret.
- The stone: the library has no body I can make of a mod block; the game places it, I `touched` and `heat` it. Is "warmth" of a block kept and cooled by the library over minutes? Assumed. In a player's pocket it is gone from the world, so I cool it myself.
- `heat` for warming: "What is to warm says over what time". Is 1 s enough not to be a blast with 1.2 GJ? Guess. And `heat` at radius 0 goes "into the air and the matter there": how much of it reaches the stone?
- Pull to lodestone: `plus("weight", ...)` on a ball would pull everything, not only meteoric iron; there is no filter by substance except "bears/iron". I move the item myself.
- Trail wind: "wind" m/s at 10 km is presumably "not in memory" or just ground wind; I add my own jet.

## Warehouse Twelve
- "One that bursts goes off as it is put; powder that is to lie there is a substance that becomes it when lit": the library clearly has explosive substances and I do not know a single name, nor whether ammonium nitrate is one. Nothing lets me say that my bag *block* is made of a substance, so the library cannot melt, burn or detonate it. I watch `warmth` and write the chemistry myself, which is exactly the work I expected the library to do.
- "warmth K of the block that is there": does a neighbouring fire heat my mod block? What is its heat capacity, does it itself burn away? Assumed it warms like other matter.
- `heat` negative "cools". A water bucket is a game change of blocks; whether the library's water cools the bags unaided I do not know, so I add the cooling by hand (possibly double).
- Smoke colour: nothing. `mod:word` substance has no colour I can set. I put "smoke" for the motion and have the game draw the colour.
- `thedevice:fallout` and `warehousetwelve:nitrogen_dioxide`: is a mod substance a gas? "gas into the air ... all else falls and lies". An unknown one probably falls and lies, which ruins a brown cloud.
- Blast: `heat` into a ball of radius cbrt(3n/4π). "put evenly into the blocks whose middles lie in a ball": the walls of the hall may be inside the ball and take heat directly.
- `touched` "To be said in the tick of the change": my game interface must remove blocks at once, and I give the blast in the same tick. Whether the blast "in the next tick" sees the room already opened up by removing 1000 blocks I do not know.
- Mist: same polling of "pressure" as the Device. Four bearings only, to spare reads.
- Silos shelter, glass hurting, sea pouring in, ships thrown over: nothing for me to call. I looked for any word about water flowing after a hole or about craft being tipped (a push with torque); only "on all matter and bodies there".
- `hear("struck")` could have told me who was cut by glass; I had nothing to do with it.

## Read wrongly, noticed later
- "pressure Pa over that of the open air": first used as absolute in Thin Hull's hearing, which would have made every crewman on the ground deaf. Fixed by adding the outside pressure back when not in space.
- "Until its tick it may be moved or made another": read `change` as restarting the delay; it keeps the moment.
- "what is heard is the pressure that arrives": read as a promise of sound; there is no way to receive it.
- "Reading ... 'weight' m/s2": I expected "ground" to be readable because `Rule` has it; it is not listed.

## Looked for and did not find (all mods)
- Names of substances, and how to define one or say what a mod block is made of.
- The position and speed of a flying thing (`read` "tells its speed" for a piece by its frame, but `Reading` has no position and a put substance gives me no id at all).
- A news of a contact that does not damage, with direction and normal.
- An ear for sound or pressure arriving at a point, or a way to ask when and how strong.
- A word for heat resistance, colour, or energy of motion.
- Which `Deed` is which after a restart (what was given, where, when).
