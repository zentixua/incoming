# The exam a foundation must pass

This is written before any design of the foundation was seen, and names none. A design is judged by it; it is never bent to fit a design. Everything here is in-game:
blocks, entities, player characters.

**The promise under test:** "We make matter in Minecraft real: it has weight, strength, pressure and heat; it moves, breaks and turns into other matter. A mod invents the
cause, we work out the consequences, alike for everyone. The world, water, creatures and rules stay Minecraft's."

**How sure a statement is.** PROVEN: measured here (section 7 says how to repeat it) or published, with its link. REASONED: argument only. GUESS: a number chosen by us.
What a scenario must show is a demand, not a claim, and has no label. Every threshold has one.

## 0. How the exam is sat

1. The design hands in, before it reads section 1 again: its **list of quantities** (what is stored for a piece of matter, for a gas, for a place), its **list of laws**, its
   **public calls**, and its list of known limits. The lists are frozen by a commit.
2. For every scenario it writes a **trace**: which cause, which laws in which order, what is stored and where, who owns it, how far it reads, what it costs, what is lost. "The system
   handles it" is no trace. A trace that names a quantity, law or call missing from the frozen lists is counted as **growth**.
   A law that only one scenario uses is no law but that scenario's name: it counts as growth too, and for each law the design names three unlike scenarios that need it.
3. Marks for a scenario: **3** falls out of the frozen lists. **2** one new law, quantity or call, added without touching the others. **1** something frozen had to change.
   **0** the fault named under "Fails" happens.
4. **Crossing.** The examiner draws ten random pairs out of the forty after the lists are frozen (a gas room inside a craft, a dam in an earthquake) and asks for ten more
   traces. Nobody can prepare for these.
   Each trace, here and above, works out one number by hand (a pressure, a load, a time), so that it can be checked. Where a verdict is split, the CARRY half is marked by itself.
5. The answers are read by somebody who did not make the design, and then by the owner with section 2 in hand.
6. An answer that says "it depends" has mark 1. It must take a side and say what would change it.
7. The exam may be wrong too, and section 8 says where we know it to be weak. A design may contest a question, once, in writing, with its reason; the owner decides, not the design.

### Seven contradictions inside the wish

They are in the promise itself, whatever the design. A design that does not say which side it takes will be broken by the first question about it. Our side is REASONED.

| Two wishes | The side this exam takes | What would change it |
|---|---|---|
| One law for all matter; buildings of the game that defy it must stand | The law judges a change, never the world as it was found: what stood before stays until something touches it | a world type where players want everything judged from the start (S26): the same law, another cause |
| No made-up limits; a tick has 50 ms | Limits are of time, never of outcome: a large event ends later, not smaller | a measured case where late is worse to play than less |
| Same outcome for all; the server may be busy | The outcome may not depend on the machine or its load. How fine it looks may | none |
| Matter is conserved; a claim, an unloaded chunk or another mod may refuse a change | A change refused beforehand leaves the matter where it was. Matter already in the air when it is refused rests at the nearest place that is allowed or known; where there is none it waits, saved, or becomes items of the cause's author. The account shows which. Never vanished, never doubled | none |
| Every explosion by our laws; the game's machines work as before, and a TNT cannon is TNT going off in water beside TNT | The game's push on the game's own things (lit TNT, items, arrows, carts) stays the game's, and so does its rule that water saves blocks from an ordinary explosion. Both are said by whoever turns the game's explosion into a cause, named as deviations; the law has no exception | players who prefer lawful TNT to working cannons |
| Real numbers; a game where a block is a metre of anything | Laws take real units. Game factors are few, named, the same for every cause and size, and sit at the material or the cause, never in a law | a factor needed inside a law: then the law is the wrong one |
| Water stays Minecraft's; matter is real | Water pushes, is thrown and cools by our laws. Where it stands afterwards is the game's | a mod for which the flood is the point (S35): it must be possible to add water as moving matter later without changing a public call |

## 1. Forty scenarios

**Verdict.** CARRY: the engine must do it out of its laws, no line for the case. DOOR: a mod does the main part; the engine must have the call it needs (a cause to give or an answer to
read). NO: not the engine's; it must stay out of the way and must not have to be changed when a mod does it.
Verdicts are REASONED.

### Ordinary

**S1. One TNT on the ground floor of a wooden house.**
Happens: planks near it go, glass bursts outward, part of the upper floor loses its hold.
Sees: gas and dust leave by door and windows before the wall opens; the floor comes down in pieces, once; the far room is dirty and whole.
Fails: the house vanishes in a ball; the roof hangs in the air; furniture and a chest's content are gone without a trace; a stone house needs another setting.
**CARRY.** The most frequent event there is. A foundation tuned for the nuke and clumsy here is of no use to anyone.

**S2. A creeper in a mine, one block wide, a player round the corner.**
Happens: rock holds the blast in; pressure runs along the tunnel, round the corner, weakened.
Sees: a push and a dull blow round the corner, dust coming along the tunnel; rock hardly hurt, ladder and torches gone. With the game rule `mobGriefing` off all blocks stay and the push remains.
Fails: harm by straight distance through rock; the same crater as on grass; an ore lost; the game's rules (`mobGriefing`, `doFireTick`, those for drops) known to one part and not to another.
**CARRY.** Smallest test that pressure goes through air and not through a radius.

**S3. A house on fire in the rain.**
Happens: roof wet, inside dry; it burns through, rain gets in; a beam loses strength and falls while it burns.
Sees: steam and dark smoke, the fire dying where the roof opened, a black frame left; a bucket thrown in helps there and only there.
Fails: rain puts out the inside through a whole roof; fire stops because its chunk is not watched; a burning beam falls and is a fresh plank again.
**CARRY.** Heat, water, strength and motion on one block. The hardest of the ordinary ones: four subsystems must hold one state of one block.

**S4. A player takes his own house down, block by block, by hand.**
Happens: he mines the lower wall away from under two floors.
Sees: with a weapons mod alone, exactly plain Minecraft. With a mod that wants it (S26), a creak, a crack, then the fall.
Fails: hand mining has another law, where only the mod that asks for the check should differ; one block mined starts a search through a whole city; or a player's old hanging bridge falls on login.
**CARRY** the law, **NO** to switching it on for everyone. Untouched buildings are the players' property.

**S5. A cannon, a flying machine, a piston door and a sand trap, running ten metres from a blast.**
Happens: they depend on the game's exact order, push and tick.
Sees: they work as before until something actually reaches them; a cannon hits the same block.
Fails: any difference in a machine that nothing touched; TNT for cannons counted into a charge.
**CARRY** as a prohibition. Contraptions are why many people play.

**S6. A charge inside a cave with two mouths.**
Happens: gas and smoke look for the way out.
Sees: a jet out of the near mouth, later a weaker one from the far mouth; dust hanging in the hall for minutes; a player in the mouth thrown out, one in a side pocket not.
Fails: smoke through rock; both mouths give the same jet; the jet is an effect placed at a found "exit"; nothing if the cave is larger than a set box.
**CARRY.** The owner named it. It shows whether pressure, matter and what is seen are one thing.

**S7. Two hundred cows driven over a plank bridge.**
Happens: living weight on a structure (about 600 kg a cow, REASONED).
Sees: with a building mod, the bridge is loaded past its limit and falls; without, nothing.
Fails: weight counts only blocks; or every cow's step starts a look at the bridge.
**DOOR.** Entities stay Minecraft's, but "a load of N newtons on this face" must be a call anyone can make, and must cost nothing when nobody does.

**S8. A blast under a pond, and a hole into a cellar beside it.**
Happens: water carries the blow further than air, a column rises, the bed opens.
Sees: a column that falls back, wet ground, the cellar filling; steam where the fire was.
Fails: water shields all blocks from a real charge (the game's own rule for its own TNT is another matter, section 0); a hanging cube of water; water thrown up is both in the air and still in the pond.
**CARRY** the blow and the thrown water; the level afterwards is the game's.

### Extreme

**S9. 5000 TNT under a city block.**
Happens: one lit, the others follow; towers lose their feet.
Sees: a chain, a rolling burst, towers going down over seconds, the server at 20 ticks.
Fails: a second system from some number on; the count capped; the outcome of 4999 and 5001 visibly different; players disconnected.
**CARRY.** Trial T1.

**S10. A nuclear burst over a city, kilometres across.**
Happens: the same pressure, heat and weight as S1, at a millionth of the detail for each building.
Sees: the wave arriving, near walls first; ruins in the shape of the buildings that stood; who comes a day later finds ruins, never an intact city turning into one.
Fails: another code path that only shares names; a ring where the coarse way meets the fine one; ruins ready before the wave; everything within a radius flat; the law is quick and the game's own work after it (light, neighbours, chunks saved, sent and built anew) stops the server.
**CARRY.** A cell-by-cell answer is out of reach: about 8·10⁸ cells of 1 m in a zone 1.6 km in radius and 100 m high need 0.35 to 0.5 s for one plain pass on four threads (REASONED from section 7), and
that is a floor: one pass over plain numbers is no solution and reads no blocks. The design must show how it stays affordable; if it has several finenesses, that they agree (T3).

**S11. A hundred strikes in one tick on one district.**
Happens: craters overlap, one tower is hit from four sides.
Sees: every strike seen and heard, one rubble heap, no block broken twice.
Fails: the result depends on the order in the list; the hundred-first is dropped; items double; each fall looks at the tower anew.
**CARRY.** Events that touch the same matter must merge or wait by a rule stated beforehand.

**S12. Half of the area is not loaded.**
Happens: a tower stands on the border of what is in memory; its foot is in memory, its top is not.
Sees: later, whoever walks there finds what the event did, as if all had been there.
Fails: a chunk loaded from the tick; the unknown taken for air (tower falls) or for rock (gas stops for good); a straight cut at the chunk border.
**CARRY.** "Unknown" must be a third answer of the world beside matter and nothing. If a design has only two, this is fatal, and cannot be added later: every law reads the world.

**S13. The server stops in the middle; then the same with the plug pulled.**
Happens: half a tower is in the air, a fire is burning, gas is in a room.
Sees: after the start the fall goes on or has ended; no hole, no copy, no wall left hanging; the fire burns on.
Fails: matter in the air exists only in memory; saved state that a newer version cannot read; a stop that takes minutes.
**CARRY.** T5. A pulled plug may cost the last autosave, as in the game, and half an exchange (block gone, piece not saved) is recognised at loading and settled.

**S14. The same server two years later.**
Happens: a thousand old craters, burnt woods, cracked walls, five versions of the mod.
Sees: ruins as they were; the start as quick as on the first day.
Fails: state that only grows; cracks kept for walls that no longer exist; a table by block number; a law changed by an update that makes old ruins fall at login.
**CARRY.** What is stored must have an owner, an end and a version.

**S15. Twenty players, twenty places, twenty events, four cores; and one player in single-player, where server and picture share the machine.**
Happens: each has a fight of his own.
Sees: each gets an answer in his own place at once, slower in full, none starved.
Fails: first come, first served, so that one nuke holds the queue; threads taken from chunk loading; a worker waiting for the server thread, which waits for it.
**CARRY.** Fair shares are a part of the foundation; built on later they change the order of results.

**S16. A player arrives late: by login, by portal, by elytra at full speed.**
Happens: the tower is half down, smoke is ninety seconds old, a room holds gas.
Sees: the same as the others, at the same moment of its life, without flash and bang.
Fails: he sees a whole tower and walks into invisible rubble; the event restarts for him; sending him the state cuts off his line.
**CARRY.** The state must be told from any moment on, not only from its beginning.

### Beside other mods

**S17. A Create drill rig bores under a tower; a train crosses a bridge that is hit.**
Happens: contraptions are blocks that are entities for now.
Sees: the rig is a wall to the blast and weight on its rails; the train falls with the bridge or stops by Create's own rules; assembled again it has all its blocks.
Fails: blocks inside a contraption do not exist for pressure; or we take them out of it and Create puts them back: doubled.
**CARRY** as a solid body with weight that shades and is pushed; **NO** to breaking it unless Create's own ways allow it.

**S18. An airship of Create Aeronautics, tilted 30°, hit from inside its hull, in a hangar.**
Happens: its blocks lie in a far corner of the world and turn in this one.
Sees: a hole on the side that was hit, gas filling the tilted room, the ship pushed and turning, the hangar's wall hit by what came through the hole.
Fails: distances taken in the far corner; laws that know only the world's axes; gas stays behind when the ship moves; "down" for its floors is the ship's and not the world's.
**CARRY.** A place must be (frame, position), with a frame that moves. If places are bare block positions this is fatal: every signature changes.

**S19. A blast, its gas, its fire and a falling tower at the border of a claim.**
Happens: the cause is outside, the owner of the claim is offline.
Sees: his blocks stay; the wave is felt; the tower outside falls and lies down outside or on his roof without harming it.
Fails: the question asked with the wrong author; asked per block, thousands a tick; a falling piece changes a claim since only the first blast asked; matter refused is lost.
**CARRY.** Each change carries who caused it, through any chain of consequences, across restarts.

**S20. The Nether, the End and a sky-island dimension with nothing below.**
Happens: a roof of rock, seas of lava, water that boils off, islands that hang on nothing.
Sees: a hall blast that echoes; the island stays, a piece cut off it falls into the void and is gone.
Fails: "ground is what goes down to the bottom" (islands fall, or nothing does); sea level, height or air of the overworld written into a law.
**CARRY.** Gravity, air and what counts as ground must belong to the place.

**S21. Three thousand blocks of a mod we have never heard of.**
Happens: reinforced glass, a machine of 27 blocks with one inventory, a cable, a block whose hardness is −1, a block with a shape that moves.
Sees: heavy looks heavy, glass is weak unless the mod says otherwise; the machine breaks as one or stays; its content lies there.
Fails: everything unknown is stone; a crash on a shape that asks for a neighbour from a worker thread; the machine half gone and still running.
**CARRY.** A guess from what the block already says of itself, then data that anyone can add without our code. T8.

**S22. Another mod's explosive: one that uses the game's explosion, one that has its own ray loop, one that just sets blocks to air.**
Happens: three ways to destroy, none ours.
Sees: the first by our laws, if a mod of ours takes it; the second and third as their author made them, with what stood on it falling only if a mod asks for that.
Fails: taken over twice; the author's own rules (drops, damage, "breaks no blocks") lost; we guess from a block set to air that it was an explosion.
**CARRY** the first, **DOOR** for the others.

**S23. Two mods in one game carry two versions of the engine; a third moves the same blocks by its own physics; the server ticks regions side by side.**
Happens: what a modpack is.
Sees: one engine runs, the newer; the older mod works; the foreign physics keeps its blocks.
Fails: two engines answer one event; a crash at start; state in statics; "the server thread" taken for granted in a public call.
**CARRY** the first, **NO** to the second beyond keeping hands off, **DOOR** for the third: see C4.

### Ideas nobody planned

**S24. Magic dust: what it touches weighs a tenth for a minute.**
Happens: a mod changes a quantity of matter in a place, for a time.
Sees: a dusted wall drifts when pushed and flies far in a blast; when the dust ends the hanging part comes down.
Fails: weight can be set per kind of block only; the change is not noticed until something else touches the wall; after a restart the wall is light for ever.
**CARRY.** The best single test of "a mod invents the cause": an override of a quantity, by place and time, with an end that counts as a touch.

**S25. An earthquake along a line of 2 km for forty seconds.**
Happens: the ground accelerates sideways; no blast, no missing block.
Sees: tall and brittle houses go, low wooden ones hold; dust from every wall; hanging rock in caves comes off; far places a little later.
Fails: load can come only from pressure or missing hold; each house judged as if alone in the world 800 times; everything within a radius falls.
**CARRY.** A push on the mass of things, moving in time. A design whose support is "is it connected to the ground" cannot answer it at all.

**S26. A world type in which houses must be engineered: braces, masts, foundations.**
Happens: the player builds a mast without guy ropes, then with them; a cantilever, then a brace under it.
Sees: before he builds, or while he does, where it is weak; the brace helps by what it is, not by a list of brace blocks.
Fails: span is a number per material with no account of thickness or shape; result depends on the order of building; a whole tower checked at every block placed.
**CARRY** the law, **DOOR** for showing it: the load of a block and its limit must be readable, cheaply, by a mod.

**S27. A gas room: a leaking pipe, a lamp switch.**
Happens: light gas gathers under the ceiling, spreads through a door left open, and burns or bursts by how much is there (methane burns between about 5 and 15 % in air).
Sees: nothing (or a shimmer the mod draws), then either a flash along the ceiling or the walls going out; upstairs harmed by the way the gas took.
Fails: a room is a list of blocks found by a flood fill with a limit; a gas is a colour; the mod must itself start "an explosion" at one point.
**CARRY.** A named share of a gas in air, moved by the same air as smoke; burning gives pressure where the gas is. If one point source is the only kind of cause, S27 and S32 are out of reach.

**S28. A rocket engine on a stand, then in space without air.**
Happens: a steady jet for minutes; then the same where there is no air at all.
Sees: on the ground flame, dust and a hot pit, the stand pushed back; in space a wide pale plume, no sound, no wave, still a push; a burst there throws pieces and hurts little by pressure.
Fails: division by an air density of zero; push made by "air behind it"; only short events possible; sound without a medium.
**CARRY.** Air is a quantity of a place, and zero is a legal value. Steady sources are as basic as bursts.

**S29. A submarine at 200 m, a hatch not quite shut.**
Happens: about 2 MPa outside (water, 9.81 kPa a metre, REASONED), 0.1 inside; water comes in, the air is squeezed, the hull goes.
Sees: creak, jet of water, compartments that hold by their doors, an implosion inwards.
Fails: pressure is an event and never a standing state; a wall knows one pressure, not two sides; the pressure of water is asked for block by block up to the surface at every tick.
**CARRY** a standing pressure difference on a wall; **DOOR** for flooding and pumps, which a mod moves by giving and taking matter.

**S30. A volcano that grows for three game days.**
Happens: pressure below opens the ground, lava flows and becomes rock, ash falls on roofs up to a kilometre away.
Sees: tremor, a crack, fountains; new land; roofs that fail when enough ash lies on them, minutes to hours later.
Fails: matter can only be broken, never laid down; ash on a roof has no weight; three days keep the area loaded and the server at work; a restart ends it.
**DOOR.** The volcano is the mod's. What must exist: matter that is added, that turns from liquid to solid by heat, that weighs on what is below, and events that sleep.

**S31. A tank of cold gas bursts in a greenhouse; a frost magician.**
Happens: heat goes out of things instead of in; water freezes and swells, plants die, steel grows brittle.
Sees: white fog along the ground, ice from the edges, a pipe split; a blow that would dent a warm wall shatters the cold one.
Fails: heat has only one sign; "burning" is stored and not temperature or energy; cold fog rises like smoke.
**CARRY.** Costs nothing if heat is energy, impossible if heat is a stage of fire.

**S32. A vacuum bomb: a cloud of fuel, then fire through all of it.**
Happens: fuel mist enters windows and trenches, then burns within a tenth of a second; long pressure, then a pull.
Sees: mist, flash inside the houses it had entered, walls out, then in; those in a cellar with an open door not safe.
Fails: the cloud is a ball at a point and ignores walls; no phase of low pressure; a weapon's name in a law; more special cases than S27.
**CARRY.** It must be S27 with another fuel and a faster flame. If the design needs a new part for it, its laws are not laws.

**S33. A sealed bunker with people, a filter, and something burning outside.**
Happens: the air inside is used up; smoke comes in where it leaks; a wave outside presses on the door.
Sees: safe for as long as the mod says; a stuffy warning; a fire inside kills sooner than breathing; opening the door lets smoke in at the top.
Fails: "sealed" is searched for every tick; a door ajar counts as shut; a chunk border opens the room.
**CARRY** shut and leaking rooms and a share of a gas in them; breathing is the mod's (**DOOR**): a mod takes oxygen out and gives another gas. Real people in 75 m³ would last days (REASONED), so the pace is
a game choice, made at the cause and not in the law.

**S34. A tornado crossing a village for five minutes.**
Happens: air turns, lifts sand, roofs, cows; it wanders.
Sees: a funnel of what it took up and not of paint; roofs off upwards; things come down elsewhere; trees lean before they go.
Fails: wind is one number for the world; a thing in the air is not pushed by moving air; what it lifts is lost or doubled; each roof is searched each tick along its way.
**CARRY** the push of moving air on everything and the lifting of loose matter; the wind's shape is the mod's cause.

**S35. A dam of concrete, a lake of 200 × 200 × 40, one crack at the foot.**
Happens: 392 kPa at the foot (REASONED), the crack grows, a slab goes out, the lake follows.
Sees: jet, groan, breach that widens, a front of water taking houses, an empty lake bed.
Fails: the wall "is glued" so water weighs nothing; or it breaks as soon as anyone builds a dam in the plain game; 1.6 million blocks of water updated in one tick.
**CARRY** the wall and its load, **DOOR** for the flood. A lake that runs empty is not the plain game's water; the mod that wants it brings moving water, and the engine must let it push and drown as other matter does.

**S36. Rust: iron in acid rain loses a hundredth of its strength each game day.**
Happens: a slow change over weeks, mostly in chunks nobody is in.
Sees: colour changes first, one day a bridge fails under what it always carried.
Fails: slow change needs the chunk to tick; steps so small that they vanish in rounding; a million blocks each with a timer.
**CARRY** the strength that depends on a state of the block; the pace is the mod's, worked out when looked at, from the time that has passed.

**S37. A gun with a silencer fired in the next room; a jet passes faster than sound.**
Happens: a small steady source and a moving one; walls, a door, a street.
Sees (hears): a dull thud through the wall, clear through the open door, late from far, a crack when the jet's cone passes.
Fails: sound is a file with a radius, chosen by the kind of event; walls do not count; the door does not count; sound made by the server.
**CARRY** loudness, delay, tone and way from the pressure; what a gun sounds like close by is the mod's recording. The owner asked that sound come from pressure.

**S38. An airship lifted by hydrogen, a hole, a spark.**
Happens: lift from the difference of densities (about 1.1 kg for a cubic metre), gas leaves upward, then burns.
Sees: it sinks slowly, or flames run along the top; the frame falls.
Fails: lift is a block's property "lifts 10"; a leak needs another system than S27; or honest numbers (1000 m³ lift one tonne, less than half a block of stone) make every craft of the game useless and nobody says so.
**CARRY** gas in a hull that moves (S18 and S27 crossed); the craft's lift is its own mod's.

**S39. A field in which down is up, ten blocks wide, in the middle of a house.**
Happens: a mod turns gravity for a place.
Sees: furniture falls to the ceiling, dust too; at the edge a floor is pulled both ways and tears.
Fails: gravity is a constant, or "below" is `y − 1` in the law of support.
**CARRY** if gravity is asked of the place. We say so because a planet with less weight, S20 and S28 need the same; a design may answer 2 here, not 1.

**S40. Lightning in a power line: current, short circuit, a transformer burns.**
Happens: charge moves, wires get hot, oil burns.
Sees: spark, fire, light gone.
Fails: the engine grows a law of current; or the mod cannot say "this wire takes 5 MJ now".
**NO.** Weight, strength, pressure and heat do not make electricity. The mod gives heat and a spark, the rest follows. A foundation that says yes to everything has no border, and that is a fault as well.

**Tally of verdicts:** the engine carries at least a part of 37; S7 and S30 are the mod's behind a door; S40 is none of ours. This is the exam's claim about where the border runs, and a design may contest it by rule 7.

## 2. Questions that break a design with one sentence

A good answer is one or two plain sentences and holds for every case. "Fails" is the answer that loses.

| # | The question | A good answer must contain | Fails |
|---|---|---|---|
| Q1 | Why is strength a thing and not a property? | what matter *has* (numbers of a material and of this very block), what laws *do* with it, and that nothing else exists | "it is a module" |
| Q2 | Why does the wall not fall when I mine it? | who asks for a look, and that the law is the same when someone does | "mining is not an explosion" |
| Q3 | Why is there a limit of N blocks? | there is none on the outcome; what is limited is the time a tick gives | any N whose reason is not a measurement |
| Q4 | What happens to block N + 1? | the same, later | silence, "it stays" |
| Q5 | My floating island: will it fall? | not by itself; a piece cut off it will | "it depends on its size" |
| Q6 | And if I put one torch on it? | a rule for what counts as a touch, by strength of the touch | the island comes down |
| Q7 | Why did half my tower stay up in the air? | it cannot, or it is a named fault with a test | "the search ended there" |
| Q8 | Is one big TNT the same as a hundred small ones? | same energy, same laws, another shape of the source; where they differ and why | a threshold |
| Q9 | Where does the smoke go? | out by the way the pressure takes, and where it ends (settled, thinned, blown off), with the amounts adding up | "it fades after 30 s" |
| Q10 | Why does the glass break and the door does not? | two numbers and one law | "glass is on the list" |
| Q11 | If the server lags, do I lose more of my house? | no; it takes longer | "slightly" |
| Q12 | Is it the same if I do it again? | same world, same place, same cause: same blocks; where chance comes in, it comes from the place and the event | "mostly" without a number |
| Q13 | And if I build the same house turned by 90°? | the same, within the number of T2 | "we never tried" |
| Q14 | Why did it stop at the chunk border? | it did not: the rest is waiting and is done when that part is there | "it was not loaded" |
| Q15 | What does it cost while nothing happens? | nothing that can be measured (T4) | "very little" |
| Q16 | What if I remove the mod? | a plain world with ordinary blocks; what of ours is lost is listed | holes, unknown blocks |
| Q17 | What if I remove it while a tower is falling? | the pieces' blocks are somewhere in the save or are listed as lost | "nobody does that" |
| Q18 | Can I put out the fire of a nuke with a bucket? | yes, one block of it, by the same law | "that fire is another fire" |
| Q19 | Why is a block of planks weaker than a block of stone when both are a metre thick? | what a block stands for, one rule for all, open to be changed by data | "we tuned it" |
| Q20 | Who pays when my mod's bomb breaks his claim? | the first cause, through any chain | "the engine" |
| Q21 | Can I make lead that burns? | yes, by data, without your help | "ask us for a list entry" |
| Q22 | Can I make a gas you have never heard of? | name it, give weight, what it burns with; no code of yours | an enum |
| Q23 | Why does my door stop the blast and not the smoke? | how open a face is, one number for both, and the time each needs | two lists |
| Q24 | What does a blast do in space? | throws its own gas and pieces, no wave, no sound | a crash, or a bang |
| Q25 | Does a cow weigh anything? | yes when somebody asks | "cows are entities" |
| Q26 | If I freeze it and then hit it? | the state changes the strength; order of causes does not need a rule for the pair | "freezing is not supported with blasts" |
| Q27 | Why are there three systems for one thing? | there is one; or it is written which will go, and when | "for performance" |
| Q28 | What if Mojang makes this tomorrow? | which part steps back, and what still stands (C7) | "they will not" |
| Q29 | How do you know? | a trial, its number, how to repeat it | "it is physically correct" |
| Q30 | What can it not do? | a short list, ready | "nothing" |
| Q31 | What would make you throw it away and begin again? | the trials that could still fail, named before they are run | "it cannot happen" |
| Q32 | Can I explain it to a friend in a minute? | the promise and at most a handful of laws, without a word of code | a diagram |
| Q33 | Why did *this* block fall? | the game can say it: cause, author, load against limit, for every block changed in the last minutes; the author of a mod and the owner of a server need it as much | "the solver decided" |

## 3. Ten changes of the next ten years

Survives means: untouched, not "easily adapted". Column 2 says why we believe the change comes.

| # | The change | Grounds | What must survive | The test today |
|---|---|---|---|---|
| C1 | Minecraft renames and reshapes what we touch, several times a year | PROVEN: in 1.21.2 `Explosion` became an interface and `neighborChanged` lost its neighbour's position ([primer](https://docs.neoforged.net/primer/docs/1.21.2)); versions follow the year now ([26.4](https://minecraft.wiki/w/Java_Edition_26.4)) | laws, numbers, saves, public calls | build the laws and their tests with no Minecraft on the class path; count the files that name a Minecraft class: only the outer layer |
| C2 | OpenGL goes, Vulkan is the default | PROVEN: default in 26.4 ([wiki](https://minecraft.wiki/w/Java_Edition_26.4)); Mojang tells mods to move away from OpenGL ([TechSpot](https://www.techspot.com/news/111417-minecraft-java-edition-finally-moving-opengl-multi-threaded.html), excerpt) | everything the server decides; what a cloud *is* (amounts, motion), apart from how it is drawn | run a whole event with no graphics at all and get the same world; draw it by a second, crude drawer |
| C3 | The loader changes its own interfaces, or is replaced | PROVEN: NeoForge split off in 2023 and redid capabilities ([20.3](https://neoforged.net/news/20.3capability-rework)) and transfer ([21.9](https://neoforged.net/news/21.9-transfer-rework/)) | laws and public calls: no loader type in a signature | list the public calls' types; a loader's or an event's class among them fails |
| C4 | Worlds tick on several threads, in regions | PROVEN on servers: Folia, "there is no main thread anymore" ([README](https://github.com/PaperMC/Folia)). GUESS for the game itself | the order of results, the ownership of state, events that cross regions | run two worlds' events on two threads at once and in turn: same blocks; no static state, no "server thread" in a call's contract |
| C5 | Worlds grow: taller, deeper, places seen at 10 km | PROVEN that height changed once, in 1.18; the rest GUESS | no number for the height, the bottom, the sea or the size of a section in a law or a save | run the tests in a world of −512…1520 and one of 0…64 |
| C6 | We write a better solver ourselves | REASONED: every engine in section 4 did | the meaning of a material's numbers, the public calls, saved events, the pictures players know | T9: swap in a second solver, however crude, and change nothing else |
| C7 | Mojang makes a part itself: real falling, better fire, moving blocks | PROVEN as a pattern: the game's own light engine caught up: "Starlight and Vanilla are close enough on 1.20 that this test is also useless", says a famous replacement's author ([Starlight](https://modrinth.com/mod/starlight)) | the other parts | switch each part off in turn: the others work, vanilla's takes its place |
| C8 | Blocks change what they are: new shapes, components, blocks that hold others, names | PROVEN: numbers and metadata were abolished in 1.13 ([Flattening](https://minecraft.wiki/w/Java_Edition_1.13/Flattening)) | saves of ours; data others wrote for us | save an event, rename a block and remove another, load: no crash, the matter accounted for |
| C9 | Machines: many slow cores, ARM, servers without a card, players with weak ones | REASONED: Java's plain arithmetic is the same everywhere since Java 17, but `Math.sin`, `exp` and `pow` may differ by platform; that the freedom is used is PROVEN on one machine (`Math.sin` is not `StrictMath.sin` in 3.4 % of arguments, section 7), a second platform was not tried | the outcome | the same event on x64 and ARM: same blocks. No `Math.sin`, `exp` or `pow` in a law that decides; nothing the server decides needs a card |
| C10 | Others build on it, and we are not there one summer | REASONED | their mods, for two years without a rebuild; the right to fix it (licence, no closed part) | T10 and T11; within one Minecraft version a jar built against the first public release runs on the newest; across versions its source compiles again unless Minecraft itself broke it |

## 4. How foundations really failed

**Read:** we read the source's own words. **Excerpt:** seen as a search result's extract; the link was not opened by us, treat it as weaker. The test is our conclusion (REASONED).

### Physics engines

| # | What failed | Source | The test it gives us |
|---|---|---|---|
| H1 | **A material that changes with the solver's settings.** Position-based dynamics had the "long-standing problem of iteration count and time step dependent constraint stiffness": tune the quality and wood becomes rubber | [XPBD, Macklin et al. 2016](https://matthias-research.github.io/pages/publications/XPBD.pdf), read | Double the rounds, halve the step: the same blocks break (T2). A strength is in pascals or kilograms, never "what works with 8 rounds" |
| H2 | **Physics on the clock of the picture.** Fallout 76 let players run faster with more frames; the beta was then locked at 63 frames | [KitGuru](https://www.kitguru.net/gaming/matthew-wilson/fallout-76-ties-physics-to-frame-rate-allowing-for-speed-hacks-on-pc), read; [TechSpot](https://www.techspot.com/news/77302-fallout-76-beta-has-locked-63-fps-90.html), excerpt | Server at 20, at 7 ticks and in `/tick sprint`; client at 20 and 240 frames: one outcome |
| H3 | **Order decides.** Threads that finish in another order change the order of contacts, and the solver is sensitive to it; `atan2f` differs between compilers; fused multiply-add must be off; and even then the engine cannot be rolled back | [Box2D, Determinism](https://box2d.org/posts/2024/08/determinism/), read | 1, 2 and 8 threads; shuffled input; x64 and ARM. The design says which of the three kinds of sameness it promises (run, machine, going back) |
| H4 | **Numbers far from the origin.** Kerbal Space Program keeps the craft near zero and moves the world instead; before that, craft shook themselves apart far out | [KSP API: Krakensbane](https://www.kerbalspaceprogram.com/ksp/api/class_krakensbane.html) and its forum, excerpt | S1 at 0, at 10 million blocks and in Sable's far corner: the same blocks. No single-precision world coordinate in a law |
| H5 | **The engine under the engine is replaced.** Unreal 5 put Chaos in PhysX's place, as announced by Epic; it behaves differently from PhysX, runs on a thread of its own, and projects have to adjust | [Epic, 2021](https://forums.unrealengine.com/t/chaos-physics-in-ue5-ea-and-beyond/231748), read; [migration guide](https://dev.epicgames.com/documentation/en-us/unreal-engine/unreal-engine-5-migration-guide), read | Whatever library moves our pieces, its name, types and numbers stay behind one wall (T9) |
| H6 | **Hidden, unlawful flow.** Factorio's fluid was "unpredictable, unintuitive"; throughput depended "on the order that the pipes were built"; a fix was "a band-aid to hide a problem". The cure was *less* realistic and better | [FFF 416](https://www.factorio.com/blog/post/fff-416), read | Same building, blocks placed in ten orders: one answer. And: can a player foresee it? A lawful surprise is worth less than a simple rule |

### Game engines and destruction

| # | What failed | Source | The test it gives us |
|---|---|---|---|
| H7 | **Destruction without weight.** In Teardown a building can hang on one voxel; mods fake the collapse | [PC Gamer review](https://www.pcgamer.com/teardown-review/), excerpt | S1 and S9: nothing connected by one block carries a house |
| H8 | **State too large to send.** Teardown's first network trial sent changed voxels and "completely choked the connection when large objects were destroyed"; it was rebuilt on commands and fixed-point numbers, and joining late is possible only "up to a certain amount" | [Gustafsson 2026](https://blog.voxagon.se/2026/03/13/teardown-multiplayer.html), read | Decide *before* building what goes over the line: causes or results. T7 |
| H9 | **Old scripts cannot learn a new world.** The same author: "there was simply no way to make older scripts automatically support multiplayer" | same, read | Several players, several worlds and moving frames are in the first public call, even if unused |
| H10 | **Out of step.** Age of Empires ran one simulation on every machine; "very subtle differences would multiply over time", a deer out of place became a wrong amount of food minutes later | [1500 Archers](https://www.gamedeveloper.com/programming/1500-archers-on-a-28-8-network-programming-in-age-of-empires-and-beyond), read | If clients compute anything the server also decides: a checksum every second, and a way back that the player does not see |
| H11 | **The promise larger than the delivery.** Crackdown 3's destruction, shown in 2015 on many servers, came in 2019 in one mode only, with larger, simpler pieces | [GameSpot](https://www.gamespot.com/articles/crackdown-3s-destruction-could-be-limited-by-your-/1100-6429679/), [TweakTown](https://www.tweaktown.com/news/64825/crackdown-3-destruction-watered-down-2015-vs-2019-footage/index.html), excerpt | Nothing is promised that no trial has shown on a player's machine. Trials before the design is accepted |
| H12 | **A support rule nobody can read.** In 7 Days to Die upright support has no end, sideways a count; one step onto the last block of a full row drops it; a player takes out one block of a roof and "the whole thing comes crashing down" | [Players on the Steam forum](https://steamcommunity.com/app/251570/discussions/0/3810656323963286462), read | S26: the player can see the load. A loss is never larger than its cause explains |
| H13 | **Structure bolted on late.** Medieval Engineers, a game about building castles, answered faults of its support rule with "we are going to look at structural integrity in the next major update"; the team was later folded into another game. Teardown, too, showed a first support system years after release | [Keen support](https://support.keenswh.com/medievalengineers/topic/structural-integrity-errors-with-roofs) and [80.lv](https://80.lv/articles/this-real-time-voxel-building-demolition-is-so-satisfying/), read; [Wikipedia](https://en.wikipedia.org/wiki/Medieval_Engineers), excerpt | Support is in the first trial, not in a later stage |
| H14 | **A part taken away under its users.** Unity's UNet was deprecated, then removed; projects had to move to another interface | [Unity](https://discussions.unity.com/t/unet-including-low-level-api-now-removed-from-unity-2022-2-find-links-to-alternatives-here/877316), excerpt | What we lean on has a second source, or is ours, or can be lost with a stated harm |
| H15 | **An old part outside its range.** Ariane 5 took over Ariane 4's guidance; a value "much higher than expected" did not fit its number, and the conversion had been left unprotected | [Inquiry board, 1996](https://www-users.cse.umn.edu/~arnold/disasters/ariane5rep.html), read | Each law states the range it holds in and what it says outside. Run each at 1000 times above and below |

### Minecraft: the game, its platforms, its mods

| # | What failed | Source | The test it gives us |
|---|---|---|---|
| H16 | **A hidden order became part of the game.** Redstone dust powers its neighbours in an order that depends on where it lies; the report has been open since 2013 at the latest; when another order was tried, some players asked for the old one | [MC-11193](https://mojira.dev/MC-11193), read; [feedback](https://feedback.minecraft.net/hc/en-us/community/posts/28929729298317), excerpt | T2: move by one block, turn, mirror. What players can observe becomes a promise, so choose the order on purpose |
| H17 | **A bug that cannot be fixed any more.** Pistons react to power two blocks up; Mojang in 2016: "we aren't planning to remove quasi-connectivity" | [MC-3610](https://mojira.dev/MC-3610), a comment quoting Mojang, read | The first public version is for ever. Wrong corners are found before it |
| H18 | **Identity by number.** Block numbers and four bits of metadata were abolished in 1.13; everything that stored them had to be translated | [Flattening](https://minecraft.wiki/w/Java_Edition_1.13/Flattening), read (names and numbers); the four bits from memory | Names in saves, never an ordinal; a state may gain and lose properties (C8) |
| H19 | **Copies of one interface.** Mods packed their own copy of the Redstone Flux classes; an old copy won, others crashed, until the library refused to start beside copies | [Redstone Flux](https://www.curseforge.com/minecraft/mc-mods/redstone-flux), read; [Forge forum](https://forums.minecraftforge.net/topic/99300-redstone-flux-crashes-minecraft-please-help), excerpt | T10 |
| H20 | **Reaching past the interface.** Bukkit plugins used the server's insides; each version broke them; when the version left the package names, code that parsed it stopped. Paper expected "almost every plugin using internals to break" | [Paper](https://papermc.io/news/important-dev-psa-future-removal-of-cb-package-relocation), read | Everything a user could want is in the public calls (T11): what is missing there will be taken from inside, and then cannot change |
| H21 | **One thread, assumed by all.** Folia's authors: "I expect every single plugin that exists to require some level of modification" | [Folia](https://raw.githubusercontent.com/PaperMC/Folia/HEAD/README.md), read | C4: the contract of each public call says from where it may be called |
| H22 | **An interface people skipped.** Sodium, in nearly every pack, did not support the loader's rendering interface; an extra mod had to, until Sodium 0.6 took it in | [Sodium 0.6](https://modrinth.com/mod/sodium/version/SzAjFUSx), read; [Indium](https://modrinth.com/mod/indium), excerpt | Run beside those who replace what we rely on, before the design is fixed. A mechanism that works only by the plain path is a guess |
| H23 | **A foundation of years, redone.** NeoForge's capabilities were rebuilt "fixing all the issues that were found in the previous iteration after years of usage", item and energy transfer likewise | [20.3](https://neoforged.net/news/20.3capability-rework), [21.9](https://neoforged.net/news/21.9-transfer-rework/), read | One call did two jobs (data and behaviour). Each public call has one job, said in one sentence |
| H24 | **Reaching over the chunk border.** World generation that touched a neighbour made that chunk, which touched the next: "cascading worldgen lag" | [Forge forum](https://forums.minecraftforge.net/topic/60801-112-cascading-worldgen-lag/), excerpt | T6: count of chunks loaded by us from a tick: 0 |
| H25 | **One long list.** All block entities of a world in one list, taken out one by one: leaving a full area stopped the server | [MC-117075](https://bugs-legacy.mojang.com/browse/MC-117075), [Paper's patch](https://ayakael.net/mirrors/papermc/commit/f1fd83ac7aba857235f423e1974b36e98d12bc7d), excerpt | Each step's work grows with what changes, not with what exists. Double the world: same cost |
| H26 | **Rights withdrawn.** In 2014 one contributor's copyright notice took CraftBukkit and Spigot off the net: GPL code around a closed game | [Slashdot](https://games.slashdot.org/story/14/09/06/1323225/dmca-claim-over-gpl-non-compliance-shuts-off-minecraft-plug-ins), excerpt | Licence and origin of every part are settled before others build on it |
| H27 | **Blocks in a frame that others do not know.** Mods measured distances to blocks on Sable's craft in the wrong place; a row of small repair mods followed | [Waystones: Sable](https://www.curseforge.com/minecraft/mc-mods/waystones-sable), [compatibility mod](https://modrinth.com/mod/create-aeronautics-compatability), excerpt | S18: a place without its frame does not compile |
| H28 | **The first ship engine thrown away.** Valkyrien Skies 1 is at its end of life; version 2 is another engine | [VS1](https://github.com/ValkyrienSkies/Valkyrien-Skies), read | Q31: the trials that could force this are run now |
| H29 | **The game's own work after ours.** One vanilla explosion of power 60 at the core of this mod's nuke stopped the server for 5 s; relighting and saving the neighbours of ruined chunks took 27.5 % of the server thread | this repository: `docs/DESIGN-nuke.md` (deviations, §3.5), `.claude/rules/work.md` with `server-chunks.md` (light), read | T1 and T12 count until light, chunks and the players' picture have caught up, not until the law has |

**What they have in common** (REASONED). No failure here is a wrong formula. They are: something observable that was never promised (H1, H3, H6, H16, H17), an assumption about place, thread, clock or range that was true at first
(H2, H4, H15, H18, H21, H24, H27), a border that others went round (H14, H19, H20, H22, H23), and size met too late (H8, H11, H25, H29). So a review of formulas cannot find the fault that will kill this foundation. The trials below can.

## 5. Pass marks

### Fatal: one is enough, the design goes back
- **X1.** A mark of 0 or 1 in any scenario with CARRY; a 0 behind a DOOR; a 0 in any crossing, or a 1 in more than two of the ten.
- **X2.** With nothing else touching the scene, the final blocks depend on speed, threads, load, order of a list or who is watching. (What a player does while an event waits for its turn may change it; which worker ends first may not.)
- **X3.** Matter is lost or doubled without a line in the account: at a border, a refusal, a restart, a change of fineness.
- **X4.** A law, a stored value or a public call names a weapon, an effect, a mod or a size class ("large", "nuclear").
- **X5.** Two ways to work out one consequence, with no proof that they agree where they meet, or no rule for who decides.
- **X6.** Only two answers about the world (matter, nothing) where a third is needed: not known.
- **X7.** A place without its frame, dimension and time in a public call or a save.
- **X8.** An untouched world changes, or a machine nobody touched works otherwise.
- **X9.** A limit on the outcome, or a delay past T1's deadline, which is the same to a player.
- **X10.** The server waits: a chunk loaded from the tick, the server thread waiting for a worker, a tick over 60 s (the game's own watchdog stops the server there, [Paper](https://docs.papermc.io/paper/reference/server-properties)). A tick over 1 s is a flaw at once (GUESS).
- **X11.** A trial of section 6 marked "before acceptance" was not run, or failed.
- **X12.** A Minecraft, loader or library type in the laws or in what others compile against, except in the outermost layer, from a written list of plain values (block state, position, name of a dimension, number of an entity or a player).
- **X13.** The known limits are not written down, and a reader finds one that the authors must have known.
- **X14.** More than 12 laws, 16 stored quantities or 25 public calls (GUESS). Forty scenarios by forty laws is the script the owner refuses, whatever it is called.

### A flaw: accepted with a date and an owner
A mark of 2 in a CARRY scenario, up to seven of them (GUESS: one in five; more means that the lists were not the laws). A mark of 1 behind a DOOR. A law of electricity, against S40. A look that is not yet good. A cost over its number by less than a third
where the cause is known. A guess of a material that is wrong for one block and can be cured by data. A sound, a sight or a push that is right in kind and off in amount.

### Out of scope: no mark, and pointing it out is no objection
Electricity, radiation's harm, living bodies, chemistry beyond "burns with, gives, turns into"; the level of water at rest; weather; exact engineering numbers (a player's eye is the judge, a real building code is not); the same picture on
every card; mods that replace the same thing with their own physics; anything before 1.21.1; cheating clients. A design that takes one of these in must say what it pays for it.

### Passing
No fatal, the trials before acceptance passed, at least 30 of the 37 CARRY scenarios with mark 3 (GUESS), at least 8 of 10 crossings with 2 or 3 and none with 0 (GUESS), and the owner has asked his own questions and was not told "it depends".

## 6. What only a measured trial can settle

No argument is accepted for these, however good. "Before acceptance" means a rough trial of the design's own core, not of today's code, and without its looks. If a trial cannot be built in days, the design is not yet concrete enough to accept (REASONED).

| # | The question | The trial | The number that decides | Where the number comes from | When |
|---|---|---|---|---|---|
| T1 | Does size need a second system? | 1, 500, 5000 and 10,000 TNT by houses: section 7's bench, 4 cores, median of 3 runs, watched until the last piece rests and light and chunks have caught up; then 5000 in single-player on a player's laptop, picture drawn | on the server: ticks ≤ 50 ms in 95 of 100 and on average in the worst 10 s; longest ≤ 250 ms; all at rest within 120 s. A rough core may take twice as much if it names the cause of the gap; the finished one is not worse than today's code | ticks PROVEN reachable: today's code with 5000: 26.5, 28.7 and 173 ms (section 7); 10,000: longest 190 and 201 ([#1629](https://github.com/zentixua/incoming/pull/1629)). 120 s and twice GUESS: today's run was not at rest after 95 s | before |
| T2 | Is the outcome lawful? | One tower and one charge: 1, 2, 8 threads; list shuffled; 7 and 20 ticks a second; moved by 1, 16 and 10⁷ blocks; turned by 90°; built in ten orders; step halved, rounds doubled | set of lost blocks **identical** for threads, shuffle, speed, order of building and moves of whole chunks; ≤ 1 % of them different for the other moves and turns; ≤ 3 % for step and rounds | identical: H3, H10. Percentages GUESS. Loads exactly on a limit: whole kilograms never flip with the order of adding, thirds of them do in half of the cases (PROVEN, section 7). Chance is taken from the event and the place *within* it, so that a move does not change it | before |
| T3 | Do coarse and fine agree? | The same burst over the same 200 m of city, worked out at each fineness the design has; then a row of charges from 1 kg to 1 Mt in steps of √2 on even ground, across every point where the design changes its way of working | where a third to two thirds of the buildings fall: ≥ 90 % of those that fall and ≥ 90 % of those that stand are the same ones; the crater's radius follows a smooth curve, its power of the charge between 0.25 and 0.36, with no step off the line by more than 10 % or one block, whichever is larger | cube-root scaling gives 0.33 and weight of the ground lowers it (REASONED); the rest GUESS | before |
| T4 | Is it free when idle? | An old, dense builders' map, ten minutes, mod in and out, five runs each | 0 blocks changed; added tick time below the spread of the runs and ≤ 0.1 ms; 0 bytes sent | no measurement yet: section 7's bench has our libraries loaded in both rows. 0.1 ms GUESS | before |
| T5 | Does it survive a stop? | S9 stopped in order at ten moments and killed at ten; then loaded | orderly stop: 0 blocks, items or chest contents lost or doubled, ≤ 10 s. Killed: no more lost or doubled than in the plain game killed the same way, since it saves chunks, entities and players apart; every exchange of ours is recognised at loading and settled one way; nothing hangs | the zeros are demands; 10 s GUESS | before for the stored form, full later |
| T6 | Does the unknown work? | S1 and S10 with every second region not in memory, loaded afterwards | 0 chunks loaded from the tick; ≤ 5 % of lost blocks differ from the run with all in memory; no straight edge longer than 8 blocks at a chunk border | 0: H24. Others GUESS | before |
| T7 | Can it be told to players? | S9 with 20 clients, one joining in the middle, each line held at 10 Mbit/s | nobody disconnected; what moves and what stands agree with the server within 1 s; ≤ 1 Mbit/s a client more than in the same run without the event; the one who joins is measured apart | about what Teardown gives its moving objects (H8, PROVEN); 10 Mbit/s and 1 s GUESS | before |
| T8 | Is the guess about foreign blocks good? | 200 blocks drawn at random from ten content mods; three players sort them by weight and strength without seeing ours | ≤ 5 % grossly wrong (off by more than one of five classes); 0 crashes, also from worker threads | GUESS | before release |
| T9 | Can the solver be exchanged? | A second solver, as crude as you like, by someone else | 0 files changed outside it; old saves load; the T2 tower falls in the same direction | C6, H5 | before |
| T10 | Can versions live together? | Two mods with an older and a newer engine; then the mod taken out during S9 | starts, one engine runs, both mods work; the world opens without us, without unknown blocks | H19 | before first release |
| T11 | **Does a stranger get what nobody planned?** | Someone who has not seen the design gets the public calls and one page, one day each, for three ideas drawn after the lists are frozen from a list by people who know neither the design nor this exam. S24, S27 and S34 are for practice only | three working mods; **0 lines changed in the engine**; 0 uses of its insides | the owner's wish "like Redstone", as a number | before, on the rough core |
| T12 | Does the nuke keep up with its wave? | S10 over a dense city, 15 kt and 1 Mt, a player where walls just fail | ruins behind the front p99 ≤ 1 s, at most 2 s; tick p95 ≤ 50 ms; preparation ≤ 60 s; memory of the server ≤ 8 GB; no save holds the world over 1 s; late arrivals see ruins at once | the goals agreed for today's code (`.claude/rules/nuclear-world.md`) | rough before, full later |
| T13 | Is it smooth to look at? | S1, S9, S10 on a player's laptop card, frame by frame, before and after | no frame longer by more than 8 ms through us; the limits of `docs/design/matter-engine.md`, section 8 | goals of today's code | before release |
| T14 | Does a player understand what he saw? | Ten people see clips of S2, S3, S6, S27, S35 without a word | 8 of 10 say what happened and why; nobody calls it a script | GUESS | before release |
| T15 | Does pressure go where air goes? | One charge in a tunnel with a corner, in a closed room, in a room with a door, in a cave with two mouths (S2, S6), against published tunnel and vented-room tables | peak and impulse within a factor of 1.5 at every point measured; the two mouths differ in time as their distances do | GUESS; tables such as UFC 3-340-02 (named from memory) | before |

**If only three can be run,** run T11, T2 and T3: laws that strangers can use, that give one answer, at every size (REASONED). Speed can be won later; none of these can.

**What argument may settle:** names, borders between parts, the wording of calls, which verdicts of section 1 are right. **What nobody can settle now** (GUESS, whatever a design says): how the game will tick in ten years, and whether other
authors will come. A design earns no credit for being ready for them, only for not being in the way.

## 7. Measured here

Cloud machine, 4 cores of a Xeon at 2.30 GHz, 31.12.2026, `main` at 1084880, one run each: the size of things, not a comparison to the percent. PROVEN for this machine.

### A pile of TNT by houses, the plain game and today's code
`cd mod && LAB_CITY=<n> LAB_PILE=houses LAB_GAME=<true|false> ./gradlew runPartsServer`; lines `CITY` (`mod/effects/src/lab/java/ua/zentix/lab/City.java`). The bench builds the city's
streets of powder that hangs in the air, on purpose.

| TNT | Whose explosions | Ticks a second till the last | Longest tick, ms | 95 % of ticks, ms | Worst 10 s on average, ms | Last TNT after, s | Blocks gone |
|---|---|---|---|---|---|---|---|
| 1 | the game | – | 58 | 15.5 | 9.7 | 1.0 | 309 |
| 1 | today, ours | – | 56 | 13.6 | 3.6 | 0.2 | 1,022 |
| 500 | the game | 15.2 | 254 | 38.3 | 22.6 | 2.6 | 12,072 |
| 500 | today, ours | 20.0 | 85 | 27.1 | 16.4 | 0.5 | 65,140 |
| 5,000 | the game | 2.5 | 1,400 | 22.2 | 122.6 | 21.6 | 59,251 |
| 5,000 | today, ours | 20.2 | 173 | 26.5 | 28.7 | 3.7 | 96,366 |

In the rows "the game" the game's own explosions run, with our libraries loaded and idle.
With 5000 the bench stopped looking after 95 s; small falls may have gone on. With one charge ticks a second say nothing, for it is over within one.

What it says for a foundation:
- The plain game is no safe floor: with 5000 it stands almost still for twenty seconds. "As in vanilla" is an excuse for behaviour, never for speed.
- With the game's own explosions **one** TNT made powder fall 59,673 times over the whole city (falls, not blocks: one block may fall twice), by the game's own chain, on streets built to do so. REASONED: what an ordinary
  touch sets off in a world as found is the first thing players will blame on us (S4, S5, Q6).

### The price of looking at every cell, the order of adding, Java's sine
`java Scale.java` with the program below, Java's default options.

| | |
|---|---|
| one plain pass over 33.5 million cells, each with its six neighbours | 55.5 ms on 1 thread (1.65 ns a cell), 14.6 and 22.0 ms on 4 in two runs (0.44 and 0.65 ns) |
| 64 loads whose exact sum is the limit, added forwards and backwards in single precision, 100,000 times | the verdict differs in 0.0 % for whole kilograms and for quarters of them, 49.5 % for thirds, 42.3 % for any fractions |
| `Math.sin` against `StrictMath.sin` | differ in 3.37 % of 10 million arguments |

The loads lie exactly on the limit on purpose, which equal blocks and equal spans make common (REASONED). Whole units take the fault away as long as sums stay below 2²⁴; shares that are no power of two bring it back.

```java
import java.util.stream.IntStream;
public class Scale {
    public static void main(String[] a) {
        int nx = 512, ny = 128, nz = 512, n = nx * ny * nz;
        float[] p = new float[n], q = new float[n];
        for (int i = 0; i < n; i++) p[i] = (i * 31 & 255) / 255f;
        for (int t : new int[]{1, Runtime.getRuntime().availableProcessors()}) {
            double best = 1e9;
            for (int r = 0; r < 12; r++) {
                long s = System.nanoTime();
                int parts = t;
                IntStream s2 = IntStream.range(0, parts);
                (t == 1 ? s2 : s2.parallel()).forEach(k -> sweep(p, q, nx, ny, nz, 1 + (nz - 2) * k / parts, 1 + (nz - 2) * (k + 1) / parts));
                best = Math.min(best, (System.nanoTime() - s) / 1e6);
            }
            System.out.printf("one 6-neighbour sweep, %d cells, %d threads: %.1f ms, %.2f ns a cell%n", n, t, best, best * 1e6 / n);
        }
        java.util.Random rnd = new java.util.Random(1);
        String[] kinds = {"any fractions", "whole kilograms", "whole kilograms cut in quarters", "whole kilograms cut in thirds"};
        for (int kind = 0; kind < 4; kind++) {
            int flips = 0, trials = 100000;
            for (int k = 0; k < trials; k++) {
                float[] w = new float[64]; double sum = 0;
                for (int i = 0; i < 64; i++) {
                    w[i] = kind == 0 ? rnd.nextFloat() * 3000 : rnd.nextInt(3000) / (kind == 1 ? 1f : kind == 2 ? 4f : 3f);
                    sum += w[i];
                }
                float up = 0, down = 0, limit = (float) sum;
                for (int i = 0; i < 64; i++) { up += w[i]; down += w[63 - i]; }
                if ((up > limit) != (down > limit)) flips++;
            }
            System.out.printf("64 loads of %s on a bond exactly at its limit, two orders: verdict differs in %.1f %%%n", kinds[kind], 100.0 * flips / trials);
        }
        int diff = 0, m = 10_000_000;
        for (int i = 0; i < m; i++) { double x = i * 1.7e-3; if (Math.sin(x) != StrictMath.sin(x)) diff++; }
        System.out.printf("Math.sin differs from StrictMath.sin in %.2f %% of %d arguments%n", 100.0 * diff / m, m);
    }
    static void sweep(float[] p, float[] q, int nx, int ny, int nz, int from, int to) {
        for (int z = from; z < to; z++) for (int y = 1; y < ny - 1; y++) {
            int o = (z * ny + y) * nx;
            for (int x = 1; x < nx - 1; x++) { int i = o + x;
                q[i] = p[i] + .1f * (p[i - 1] + p[i + 1] + p[i - nx] + p[i + nx] + p[i - nx * ny] + p[i + nx * ny] - 6 * p[i]); }
        }
    }
}
```

## 8. What stands open in this exam

A fresh reader tried to refute this text; what the reader broke is mended above. This is left:

- **Most thresholds are guesses**, and are marked so. T1 and T12 have a measured or agreed root; the others should be moved by the first rough trial, once, before a design is judged and not after.
- **The verdicts are one reader's view of the border.** S7 (living weight), S35 (the flood) and S39 (gravity by place) are the ones most likely to be contested. The side taken on TNT cannons (section 0) is a matter of taste for the owner.
- **The examiner is not named.** Whoever draws the crossings and the ideas of T11 must not have made a design.
- **The marks of section 1 rest on written traces.** Only S1, S2, S6, S9, S10, S12, S13 and S16 are covered by a trial before acceptance; the other thirty-two are judged by reading.
- **The bench is one run on one machine,** and idle cost (T4) and platforms other than x64 (C9) were not measured at all.
- **13 entries of section 4 rest at least partly on extracts of pages,** marked "excerpt"; their quotes and versions want opening before anyone cites them elsewhere.
- **The forty lean towards blasts, buildings and air.** Machines that live on pressure and heat all day (boilers, engines, pipes of other mods) appear only in S28 and S29.
- **Two answers of the exam pull against each other and are left so:** a result that is lawful and one that a player can foresee (H6). T14 is the only judge between them.
