# Diary

## 6. Twister

**First reading.** I went through Laws, Gift, Rule twice before I saw the split: gift = an amount, rule = a number. After that the shape is pleasant. What is missing is any list of *words*.

Guessed
- `Rule.plus`: *"'wind' m/s, along the axes of the place's frame."* I took it for: the air there moves so, and moving air presses on blocks and bodies. Nothing says that wind presses on anything; it could as well only carry smoke. The whole mod stands on this guess.
- *"It covers the blocks whose middles lie in the ball ... and the creatures there."* So is the wind also on in a closed cellar inside the ball? By the sentence, yes: the number *is* another one there, walls or not. So I set the lowest balls on the ground of their own column and never into it. It could also mean that the wind is laid on open air only. "Safe in a cellar" hangs on a trick of mine, not on the hatch; and a house with closed doors inside a ball has a storm in its rooms.
- *"what holds in a ball is (the world's own + all additions) x all factors."* A whirl is not one wind but one per spot, so it is 76 balls. Because additions add, overlapping balls give double wind, and balls cannot fill space without overlap. I took a hexagonal packing that touches; the gaps between balls have no wind. It turns out right only because the whirl moves over every place.
- *"Its beginning, its end and a change of it are a touch."* 76 changes five times a second: 380 touches a second. Is this meant? Cheap or ruinous? Nothing is said about cost anywhere.
- *"'air': how dense the open air is, its pressure and oxygen with it."* Used for the low pressure in the core, hoping that closed houses then burst outwards. "Open air" might mean that rooms keep theirs (what I want), or only that a rule in a room does nothing.
- `Laws.hear`: *"A piece that flies has an id, in 'broken' and 'laid' alike"*, while `News` says *"'piece': the same for all that broke off or came down together"*. I took `text("piece")` to be that id, as a UUID string. It may be some other token, or the id may be in `"body"`. I parse and ignore failures.
- *"{@link #read} there tells its speed."* `Reading` lists every word and none is speed. I wrote `way("speed")`; if the word is another, I get NaN and fall back to a made-up 35 m/s. This is a plain contradiction between two files.
- `put("water", ...)`: no list of substances exists. I guess "water". An unknown one throws, so a guess can crash the mod.

Could not say
- "The wind dies": `times("wind", 0)` is not among the words of `times`. I read the wind, then add its opposite. If the world's wind turns in that minute the calm is wrong, and I cannot read the world's own wind without my rule in it.
- "Whirls round this axis": no such rule or gift. See above.
- A block of planks does not fly at 70 m/s by honest numbers. I lowered "weight" to a third in the funnel. That is a fiction, and it also makes walls in it lighter to carry and weaker to hold down.
- Who draws a flying piece? Not said. I took it that the library shows it and I only add sound.

Read wrongly at first
- I meant to use only rules. *"It holds for land not in memory too, but there the touch is not owed: it is judged once, when the land comes back, as the rule is then."* So a storm over unloaded land leaves nothing. But a gift *is* owed. So over unloaded land I say the same gust as a `push`. Two ways for one wind, and it took three readings of that sentence.
- I had left the rules endless. After a crash of the server 76 winds would blow on for ever ("its rules hold on"). Now `over(3)`, renewed with each change. I rely on *"seconds count from the change"*, said for gifts ("New amounts and seconds") and, I hope, for rules.

Looked for and not found
- Turning grass to bare earth: *"blocks are never dug by it"*. So it is mine plus `touched`. Fine, but is bare earth then owed the library's dust?

## 7. Spellweather

Guessed
- `Gift`: *"Amounts, put evenly into the blocks whose middles lie in a ball"*. Evenly = the same J in each block, air or water alike? Then a ball of cold half over a lake puts as much into the air (1.2 kg) as into the water (1000 kg), and the air would go below 0 K. It could also mean "by mass". I avoided it: every cold is a ball of radius 0 on one block. The path of ice is therefore ~100 single gifts, where one moving ball would be natural.
- `heat`: *"below 0 cools. At once it is a blast"*. Is cold at once an implosion? I give it over 1 s to be safe.
- That water of a lake, once it has lost 334 kJ/kg, becomes ice I can walk on ("turned"), and melts from the edges. Nowhere said; the library names no change of state at all except that powder *"is a substance that becomes it when lit"*.
- `Rule.sticks`: *"On the matter that is there when the rule first comes to it, and goes with it (a creature is followed by its frame instead)"*. For a cart I took "its frame" with radius 0.5. But `Place` says *"a ball about it lies in the world where the frame is now and holds for all in it, whatever its frame"*: so lightening a player also lightens the plank under their feet and the friend beside them. With radius 0 it would be "the one its middle is in" (the block; then is the creature in?). There is no "this body and nothing else" for a rule, though a Cause can *spare* exactly one body. Odd: I can name one body only to leave it out.
- "density" of a player: does a rule on density reach creatures? *"... and the creatures there"* says so for all quantities. What does "bears" mean for a cow?
- `"steam"`, `"water"`, `"stone"`: substance names guessed again. For fog I needed a word for vapour in air and have no idea if "steam" exists, or whether cooled steam becomes fog one sees.

Could not say
- Fog from cold meeting heat: two streams in the air give nothing but a net heat. I add steam to have something to condense. A "warmth" at which things are blown (cold air of 250 K at 20 m/s) cannot be given: `put` has no temperature.
- "Cold cracks a hot stone." No sentence says thermal stress exists. I did not want to decide the break myself, so I weaken the block by a rule (pull, shear x0.05) and give a 50 g blast a tick later. If the library already does this, mine is a second bang. That is the worst kind of not knowing: I may be doing its work twice.
- "Frost that will not melt": no rule on "warmth". I give -2 kW for three days. In the shade it goes ever colder, in the sun it may melt.
- Boulder: a boulder is a word for "what is joined to each other and to nothing else". The library must know this ("what is joined bears it"), but there is no way to ask or to say "the whole piece here". The game stub has to find it.
- A frozen machine: no news when a block gets colder than something; I poll `read("warmth")`.

Noticed later
- First I took "weight" for lightness. Then a boulder weighs nothing and still has 20 t to get moving. "density" does both. But then a stone is lighter for the wind too, which I like (7.5), and it falls with little force until the spell ends. Neither word says whether what flies keeps its speed or its N·s when the density comes back in mid-air. Kept N·s would make it crawl to a stop.
- I used `Place` as a key in a map. Nothing says two equal Places are equal. I wrote my own key.
- After a restart `deeds("spellweather")` gives me streams and marks mixed. A `Deed` tells neither its place nor its amounts nor whether it is a gift or a rule. I had to hide the kind in half of the cause's UUID.
- Cold on a furnace: its fire is the game's. Does the library know it is hot inside? I ask the game and take the greater.
- Order: pebbles in a place without weight need the rule first. *"The order of calls means nothing"*, so I give the pebbles 0.05 s later. Is a rule held now there before a gift given now? Not said.

## 4. Afterburner

Guessed
- That a craft is moved by a push. *"on all matter and bodies there, a total that they share by the face they turn to it"*: a push at the middle of a frame, radius 0: does it push the *block* in the middle (and tear it out?) or the whole craft? *"What is loose flies ..., what is joined bears it"*: for a craft in the air "bears it" must mean that all of it is pushed, but that is not said. The whole flight rests on it. If it is wrong, my thrust of 127 kN pulls the seat out of the jet.
- Does a push off the middle turn a craft? Nothing about turning anywhere (no N·m·s). I let the game turn it.
- *"along the axes of the place's frame"*: which axis is a craft's nose? I declared x right, y up, z nose and made the game give me the axes.
- Boom: *"At once it is a blast, and very little of it a sound: what is heard is the pressure that arrives"*. I took it that the front runs at the speed of sound and is heard only on arrival, also for 1 MJ every tick on a moving frame, and that 20 fronts a second make a cone. I like this very much if it is true: silence, then boom, with no code. Is the front heard by the library's own sound, or must I play it? "What is heard is the pressure" says who decides, not who plays.
- A gift *at once* on a moving frame "lands" at which moment: where the frame is in the next tick, I think.
- The cause spares the jet by id (*"or the id of one body"*). Is a craft a "body"? And *"pushes stay"* is said in the sentence on creatures; for a spared id I do not know. If pushes stay, my own exhaust and boom shake my own tail.
- "kerosene": a substance I need and cannot look up. I wrapped it in a catch of RuntimeException, because "throws" names neither the exception nor whether `put` or `give` throws. Fallback: plain heat.

Could not say
- Density of the air: `Reading` has "pressure" but *"over that of the open air"*, so there is no absolute pressure or density to fly in, even though `Rule` can change "air". A jet in thinned air flies here as if nothing had happened. I use exp(-h/8500).
- Hitting a tree: "struck" is for *"a front, a flying piece or a fall"*. A craft that is flown into something is not in the list. I take the contact from the game and push both sides by hand. That is a fiction of a law the library surely has for pieces.
- Mass and speed of the jet: no reading. The game must know.
- Weight of the fuel: I add it to the push. Putting 3000 kg of kerosene into the tank block as loose matter was tempting (it would weigh, slosh out and burn by itself), but "all else falls and lies" made me fear a puddle on the wing.

Read wrongly at first
- I said the exhaust anew each tick in the world. Then I saw that a *steady* gift in the jet's frame goes along by itself. So it changes only with the throttle. This is the nicest thing in the library.
- I thought `heat` in a steady gift would be a row of small blasts; *"What is to warm says over what time"* settles it.

Looked for and not found
- A parachute, or any drag of a body in the wind: does the "wind" in a place push a falling body by itself? If yes, my parachute doubles it a little. I read the wind and push.
- The gear: whether a leg bears a jolt is asked of the library by a push of a sixth of m·v on the block, and answered by "broken" with `at().frame()` = the jet. I hope `at` is in the craft's frame and not in the world: not said.

## 17. The Herd

Nearly all of it is the mod's: minds, paths, memory. I used the library in four places, and two of them by a guess.

Guessed
- `way("wind")` at the beast's nose: the wind there, in the world's axes. This one is clear and did just what I wanted.
- `read(...).get("bears")`: *"Pa of the way it is loaded now, else the least of pull, crush and shear"*. I compare fence posts by it to find the weakest. But a post that carries something answers in "crush" and one that does not in the least of three, so two equal posts may give two numbers. I could not ask "how much does it bear when pushed sideways".
- Six beasts push with 18 kN on one block: *"on all matter and bodies there, a total that they share by the face they turn to it ... what is joined bears it"*. I assume the library knows the post stands on the ground and bends at its foot. The beast at the fence: is it within the ball and pushed too? Radius 0 and the post's block: I hope not.
- "ice" in `text("was")`: *"the game's blocks with their state"*. I look for the letters "ice" in it ("minecraft:ice[...]"?). Is "melted" a "turned"? I listen to both words.

Could not say
- The river. The library knows water (depth counts in "pressure"), but there is no word for its current: "wind" is only air. So the drag of the river on a calf is my own formula and my own push. I felt I was doing the library's work here; the comments gave me no way to leave it to it, and if it does drag bodies in streams, my calf is pulled twice.
- Scent as a substance: I wanted `put("herd:scent", ...)` and `read("kg/herd:scent")`, which would go round corners and behind hills with the wind. *"a mod's own word or substance has its name before it"* says I may have one, but nothing says where I tell what it is (gas? powder? does it burn?). Where is a substance declared? I went back to the dot product.

Read wrongly at first
- I had the herd break the fence by a rule "bears x 0.2" and a small push. The reading of `push` with `steady` (*"Given for each second it is a force in N"*) made that needless.

Good
- `Cause.player()` in the news of broken ice tells who freed the beast, even if by a fire lit beside it. Trust came for free.
- `touched` for the trodden track: clear. But for tracks made in land not in memory I have to wait and change them later, as the game cannot either.

## 19. Slow Glass

Guessed
- `Gift.light`: *"J that go by sight and stop at what they meet"*. I took it as heat radiation: it warms what it meets. Does it also *shine* (the game's light level, wheat, blind eyes)? The word "light" promises it, the unit says warmth only. I do the game's light level and the blinding myself and give the joules to the library beside them. So half of 19.2 is said twice, in two languages.
- Where does it start? *"All of it lands there"* (in the ball) against *"go by sight and stop at what they meet"*. If I give it in the pane's own block, does the pane stop it? I put it in the air block behind the pane.
- Harmless flash: about 0.4 MJ for each stored day at one metre would hurt by honest numbers. I spare "creatures", "fire", "blocks". *"'creatures' (it deals them no harm ...)"* fits well. "fire" I take as "lights nothing".
- "broken" for my pane: I compare the block of `at()` with mine. `at` may be the block's middle or its corner; I floor both, which works for either in the world, but in a craft's frame (middle 0,0,0) blocks may sit at halves. Not said.
- *"After a start its endless gifts sleep until they are said again by Deed.change"*: clear, and it works by giving the pane's id to the cause. But `deeds` matches by cause id only because I chose so; the Deed's own id I would have to save.

Could not say
- Light with a direction. A sunbeam through a window is the whole point of 19.2, and `light` has no "that way". The warm patch on the floor is only the game's picture; the library warms all round the pane.
- Light that *comes in*: no reading for the W/m2 that fall on a block, so I work it back from the game's level 0 to 15. The library cannot be asked what it knows of the sun.
- Light as something to take: a slow pane should take the light that falls on it out of the world. `light` is "not below 0".

Looked for and not found
- A clock. `News.tick` has the *"engine's own count, one for the save"*, which is just what a store of time needs, but it is only told in news. I count and save my own ticks.

## All five together (and what I noticed last)

- **No list of words.** Substances, `hear` words (five given), `guard` words ("only about the words named here": the same five?), quantities. An unknown word throws, so every guess is a crash. I would have paid for one page of names, or a method that says whether a word is known.
- **The exception** of "throws" has no name, and it is not said whether `Gift.put` or `Laws.give` throws.
- **Threads.** "What is heard and guarded comes on the thread that owns the place": several threads, then? I queue all news and work on it in `tick`. News therefore reach me a tick late.
- **Ids in texts.** "body", "piece" are Strings, frames are UUIDs. I assume `UUID.toString`. `spares(String)` the same.
- **`hear` is a fire hose:** no ear for my own deeds or a place. In four of five mods I hear everything in the world and throw nearly all of it away.
- **A test of my own.** I ran all five against an empty stand-in for `Laws` and the games (thrown away since). It proved only that my code runs: about 20 rule changes a tick for the twister, no NaN sent. It found one fault of mine (a storm's id packed into doubles became NaN). I have seen nothing of what the library does.
- I never used `guard`, `why`, `moved`, `load`. `moved("heat")` would have told me how much cold really went into the lake, but I read it only after the path was written.
