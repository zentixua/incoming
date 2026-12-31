# The foundation: one account of matter, laws behind a small fixed language

For those who write the code. What is proven, how, and what broke on the way: [proof.md](proof.md). What fresh judges said: [the first](judgement-1.md), [the second](judgement-2.md), [the last](judgement.md). In plain Russian: [owner.ru.md](owner.ru.md). Marks: **P** proven (measured, or a source), **R** reasoned, **G** guess; a word in
brackets is a row of proof.md. Made out of three independent designs (#1671 a, #1666 b, #1667 c), an exam (#1670) and three measured trials (#1672 air, #1668 blast, #1669 force). Nothing here is built, and by the exam's own rule it is not accepted yet: most of the trials it asks for need the first steps of section 11.

**In one sentence.** A mod says what it puts into the world, how much, where and whose doing it is, in kilograms, joules and newton-seconds; one engine keeps the account of it, works out by a few laws what follows, and says what it changed.

## 1. What is ours
We make matter real: it has weight, strength, pressure and heat; it moves, breaks and turns into other matter. A mod invents the cause, we work out the consequences, alike for everyone. The world, water, creatures and rules stay Minecraft's.

A new idea is ours if all three answers are yes: Can it be said in kg, J, N·s, a substance and a place, without a name or a wish? Is it the same whoever caused it? Does Minecraft leave it undone? Otherwise it is a mod's (aiming, fuses, a dose,
what a tornado's wind looks like) or the game's (where water stands, crops, redstone).

## 2. Principles, each with what it forbids
1. **Amounts in, consequences out.** Nobody asks for "an explosion of power 4" or "a collapse". Explosion, fire, collapse, smoke and sound are what an amount looks like. No law knows a weapon, a mod, an effect or a size class.
2. **A change is judged, never the world as found.** Every law works on the *difference* from what was there: what stood before stands, however impossible; a dam as found holds its water; boards that have lain beside lava for a year do not light because a creeper went off next door. What the game or a player changed without asking counts as found, but in a building that is awake (shaken, burning through or falling, section 6).
3. **One owner for every amount.** Matter, heat and motion are handed over, never copied. Until a change is written the block is still the game's, with all that is in it. What enters or leaves has a name: a deed, the game (its lava, its fire, its rain), the open sky. The sum is a test that always runs.
4. **Later, never less, and by the inputs alone.** The end follows from what came in and at which tick it came, and from nothing else: not from load, threads, distance to a player or who looks (section 4). How fine we work follows from the cause and the place.
5. **Three answers about the world:** matter, nothing, *not known*. Not known is never quietly taken for either; what a law assumes there is written down with its error.
6. **One question, one law.** A cheaper way to an answer is allowed only as an early exit that is never wrong, or as the same law from another side whose agreement is a test (section 7).
7. **A refusal leaves matter where it was,** and to that deed, saved with it, the block is solid from then on; another deed asks anew. Matter already in flight rests at the nearest place that is allowed; where there is none it becomes items there. Never lost, never doubled.
8. **A place has a frame,** and what differs from place to place (weight, air, wind) is asked of the place.
9. **The server decides, the client shows.**
10. **The language is frozen; the solvers are not.**

**Goals.** One TNT, 5000 and a nuclear charge by the same laws; scenes nobody wrote; vanilla builds and other mods untouched until reached; any solver replaceable without a change outside it.
**Not goals.** The same block breaking in every version; engineering numbers; chemistry beyond "burns with, gives, becomes"; electricity; where water stands; a platform for strangers before our three mods have lived on it.

## 3. The parts
```text
 Incoming   Explosions   Fires   (one day: others)              Minecraft: blocks, creatures, water, claims
     | give, hold, touched        ^ news, reading, why                | copies, changes      ^ writes
     v                            |                                   v                      |
 +-- LANGUAGE (frozen, no Minecraft or loader type) --------- OUTER LAYER (the only one that names Minecraft) --+
 |                                                                                                              |
 |   ACCOUNT  who owns each kg, J, N·s; whose doing; the tick of everything that came in; what is owed          |
 |      |            |              |               |               |                                           |
 |    FRONT  ---->  AIR  <------  HEAT  ------->  SOLID  ------->  MOTION                                       |
 |  first instant  gas, flow,   warmth, what     what bears       what has come loose                           |
 |  of a burst     openings     turns to what    what              (rigid pieces)                               |
 +--------------------------------------------------------------------------------------------------------------+
     | amounts by opening, tracks of pieces, changed blocks, what was given
     v
 CLIENT: smoke, light, sound, shake; answers nothing back
```
**One TNT in a house, from start to end.** The Explosions mod gives 2 kg of `tnt` (its number for one block, section 6) at a place, in the name of who lit it. At the end of the tick the intake closes. The front runs once from the place through doors and past corners (some 8 ms of a
worker): every block, pane and body gets its peak and its push. What cannot bear it goes; claims were asked about that list first. The heat and the gas are in the room's air from the start: it presses on what still stands, leaves by the holes,
takes smoke and players along. The house is followed in time from the first blow, by its own weight and stiffness, until nothing in it gives any more. Pieces fall, meet the floor below with their energy, lie down as blocks. Warm boards that have air burn. Each
change is written, told, and can be asked "why". When nothing changes any more, nothing is worked and nothing is stored but what differs.

### 3.1 What is stored: sixteen quantities
| Of a piece of matter (a block, or a block in flight) | Of a piece of air | Of a place, an event |
|---|---|---|
| 1 what it is: the game's own block with all it holds, and kg by substance (wood, char, water) | 8 kg of each gas, dust and oxygen | 12 rules in force: weight, ground's shaking, wind, factors |
| 2 warmth of its outer layer, J | 9 energy, J | 13 causes and their shares, of an event and of a piece of air or matter it moves; what is still to be given; what was refused it |
| 3 strain: what it has already lost | 10 momentum by axis, kg m/s | 14 a front's fields: peak, push, arrival |
| 4 proof: what a joint bore before we came, only where that is more than its material does; for what hangs in the air, its hold | 11 share a flame has gone through | 15 debts: land not in memory, and what it is owed |
| 5 factors that stick to it, by deed | | 16 the land's log: its tick, and what stood where before each later change |
| 6 what lies on it, kg by substance | | |
| 7 motion: how far and how fast it has moved from its place, loose or not | | |

Only what differs from the plain world is stored. Calm air, whole walls and untouched land cost nothing. All are SI numbers of matter or place under string names. A solver may put a record of its own beside them (speeds in single openings) that only the same version reads, for an exact going on; without it the event goes on from the sixteen.
**The block is never taken apart.** A chest, a machine or a mod's block travels with what it holds; broken, it drops by the game's own rule, one list a deed; a machine of many blocks is asked through its own block, as the game does when it breaks. What bursts inside a container bursts when the container is lost or as hot as it lights at, by the data of its items. Blocks the game says cannot be broken never break.

## 4. Time: why the end does not depend on the machine
Three draft designs and the first form of this one failed here. The rule that holds:
1. **All that comes from outside carries the tick at which it happened:** a gift, a rule, a block the game or a player changed, a refusal, land that came into memory. Land under an event takes it when it comes to that tick. The tick is the engine's own count, one for the save: it is saved and never goes back, whatever the game's clock does. For all this the outer layer logs what stood there before each change, back to the oldest tick of any event not let off there.
2. **An answer belongs to an island:** all that one solver answers at once, a building, the air of a cave, a flying piece and what it meets. Islands form, join and part by themselves. An island goes from *t* to *t* + 1 when all of it has come to *t* and point 3 lets it; never ahead of the world.
3. **Waiting follows from cause alone.** What leaves an island in its step from *t* to *t* + 1 comes to another at *t* + 1 at the earliest, and never sooner than its kind can: a front by the arrival curve of its own cause, which is known when it is given (1 Mt is at 4 km after 7.0 s); gas, and what the laws themselves throw, at 20 blocks a tick (400 m/s, **G**); a piece that was given a quicker push by a mod at the speed it was given, which its deed says. These are bounds for waiting and no wish: gas that would be quicker is stopped at the edge of what it could reach in that tick and goes on in the next, nothing of it is lost; what a push of gas throws is no quicker than the gas. So an island may take that step when every unfinished thing at a distance *d* has come to *t*, or to *t* + 1 less the ticks its quickest kind needs for *d* where that is less. *d* is counted over open ground only: a building or a cave on the way, asleep or awake, is answered as a whole and carries an effect from end to end in one step, so it counts as no length, and neither does land not yet read. That is always safe, needs no knowledge, and never locks. **It is let off waiting where copies already
   read show that nothing there can ever come to it:** the front's field is too weak at that distance, its pieces cannot fly so far, no store that could burst lies in it. The leave is judged for all that is unfinished together, by what they may do to each other's land too, and again when one of them enters land it had not; "too weak" means that the law itself gives nothing there. Land not yet read counts as able to do anything; an input there (a tank filled, a tower built) ends the leave from its tick on. Nothing is guessed; reading only shortens the wait. *Light* has no way to go: land where a gift's light, unshaded, could still matter does not pass that tick until its light is reckoned; it is the first thing reckoned.
4. **Guards are asked when land is first reached,** about all that may break there: the front's list as it would be with nobody refusing, a building when it is first in doubt. That island is parked, the worker does other work. What may not be harmed is solid from the start, so nothing passes through it first and is taken back later. The answer holds at the island's tick; no answer or a fault in the asked mod means "keep". A claim made after that is noticed at the write and holds from there: what was broken before stays broken, what is not yet written stays. A block that comes
   in doubt without having been asked about (a refused wall kept the pressure in) parks its island once more. Land not in memory cannot be asked, for claim mods look at the chunk and would load it: it is worked as if allowed and asked when its debt is paid; what is refused then stays, and what had passed through it has passed (as with the nuke today).
5. **Copies of land not in memory are read from its save in the background,** as the nuke does today (`DiskShots`), with what it is owed already worked in, in order. Only land never made is *not known*.
6. **What our change lets loose at once is ours:** sand, gravel and lit TNT over a hole fall and burn in the island, at the event's tick, and are written with it. What bursts there is data on the block or thing (substance, kg, fuse), which the Explosions mod brings, so the island needs to ask no mod. The game never sees the moment between. Without that mod lit TNT is handed to the game and is one of the exceptions below.

**P** [all]: islands of up to 38 lands that form and part, a building over eight lands, a disk and guards that answer when they like, the game changing blocks, two stores that set each other off, a slow great event and two quick small ones, 1 to 8 threads, together under this rule with one speed for all: 16 of 16 runs the same to the last bit as the plain run in which nobody waits; with unread land taken for harmless only 10 of 16. How much sooner a small event far from the great one is done was not settled: a clear gain in two of five runs. [time], [cone]: the parts alone, and stopped in the middle, saved and loaded, 20 of 20. The laws in these runs are stand-ins that read their neighbours; that the real solvers keep it too is step 1a of section 11 (**R**).

**What this does not promise.** The game, a craft's own physics and other mods answer our writes and pushes by the world's clock: water runs in, a ship drifts, TNT without the Explosions mod goes off, when they are told. Their answers come back to us as inputs. If an event is late, so are they, and then blocks of ours near them may end otherwise than on a quicker machine. So: *without water, craft, machines, mobs or a player in the scene, and with land that stays in memory or out of it alike, the same blocks on every machine; with them, or where a claim lies in land not in memory or a guard's answer changes with time (point 4), the same as long as
the event keeps up.* `why` and every news name the lateness of a change ("late", ticks). Creatures live in the world's tick: a front meets them where they stand when its field is ready.
Everything that decides uses `StrictMath`, sums in a fixed order, and chance drawn from the cause's id and the place within the event.

**Order of work.** Each author, and each player's surroundings, has an equal share of the workers, however many events are his; within an event the land furthest behind, then the nearest to a player. This changes only when.
**One order, one corner.** Every island counts its blocks from its own lowest corner, by height, then x, then z: who listed them first, or where the place lies in the world, is no part of the answer.
**Fineness.** Cells of the front: max(1, way / 64) blocks. Air: **block by block where it presses on a building that is awake**, as fine as the building itself; everywhere else, and there too once the building sleeps, cut at narrow places and then by cubes of 8 on the grid of its frame. From cubes to blocks a piece gives evenly, from blocks to cubes all is added up. No grid may have a say in what breaks: with cubes under a house the block they were counted from moved the ruin by 14 % of the house in the mean and by up to two thirds (the ninth round), and it did not settle with their size. Cubes only carry gas, smoke and what is left of the pressure, and that error is named (section 10). Its steps: no piece loses over a seventh of its air in one. A fall: steps as long as its stiffest joint lets a push be followed, some 0.1 ms; what hangs on nothing is let go 240 times a second. These are numbers of the version, like the table of strengths. Chance is drawn from the place *counted from the cause*. Nothing here looks at load.

### 4.1 A tick
1. The world's thread closes the intake: all gifts, rules and touches since the last tick are simultaneous, sorted by content.
2. It hands over block sections newly reached, the log of changes, and answers of guards.
3. Workers bring islands forward: front, air, heat, solid, motion in this order; what passes from one part or island to another is taken from one owner and added to the other in one act.
4. The world's thread writes what is due, in the order of the event, within its time, and tells. **What a late event takes, it takes as it is at the write:** the log says whether that very block still stands there (not one like it put back since), and its contents are those of this moment. What a player has taken away meanwhile is his: the flying piece loses it, as a change at that tick. A piece drops or lies down only after it was taken from where it stood; where somebody has built meanwhile it lies as at a refusal (principle 7). So nothing is had twice and nothing new is eaten.

No answer comes within a call or before the next tick. The world's thread waits for no worker. It is the thread that owns that land: on a server with regions there are many. No static state. The parts are pure Java on plain arrays without Minecraft on their class path; the build proves that.

### 4.2 Land that is not in memory
Never loaded for a consequence. What is worked from a saved copy goes by the rules in force at that tick, like all land. Only the *touch* that a rule's beginning, change or end is, is not owed: it is judged once, when the land comes back, as the rule is then. What is given is worked from its saved copy like any other, and what should be written becomes a **debt**: written when the chunk comes into memory, before it is sent to players, if that takes no more than 2 s (**G**); else in sight, nearest first. Creatures saved with it are struck then.
Debts are kept with the world, by chunk, for a chunk not in memory cannot be written. A debt names its deed with its facts written out, and holds the old land its answer was made of: over neighbours that are already ruins a front agrees only in 78 to 98 % of blocks (**P** #1668). A deed that goes on without end leaves a span of time, not a list. What an old payment sends back over its border is a change of today: judged and asked today. An operator can list deeds and debts, end the one and write off the other as a named loss.
Land never made is open country to the front, at the cost of too many broken blocks behind it, a quarter more at 100 t with half the land missing (**P** #1668); to the air a store as large as what is known (the mouth gets its air within 6 %, but 25 kPa stand in the tunnel after half a second where none should, **P** #1672, one tunnel); to a building a hold. It is owed like all other land: once the game has made it, the debt is worked on it, so a crater's rim does not end at the edge of the explored map.

### 4.3 Sleep, and long times
Land with nothing under way has no tick and is waited for by nobody. Two kinds of happening differ here:
- **At once:** pressure, falls, flight. Worked wherever it reaches, from the saved copy if need be (4.2).
- **Slowly:** burning, melting, cooling, drying. In steps whose length follows from the age of the fire, the same for eyes and none. What happens at once first brings slow land that it reaches, asleep or not, to its tick; only there and at that tick is a slow step split. For everybody else's waiting land in a slow step counts as come to the tick before that step's end, until it is worked. Land that leaves memory sleeps with it; when it comes back the time away is worked off in the same steps, before the land beside it goes on, and what would have crossed the border crosses it then. That land left and came is an input with its tick, like any other. What never ends (a mod's steady gift to
  land of the world) is worked off in the same steps; once a step changes nothing more, the rest of the span is skipped.

**One time for all that is exchanged: seconds of the world's ticks.** Fire, air, heat and gifts run in them alike, so no heat is made or lost between two clocks. The owner's rule that what stays on the ground ages by the world's day (`docs/design/time.md`: a fire never flares when the day is short, it gives less in all) enters in one place: once the *show* is over the day takes fuel and soot away beside what the laws do, *k* - 1 times as fast as they go by themselves, and the account names that receiver "the day". The show is the span of that document's rule 5 (20 minutes for a detonation, till the crater's fuel is burnt for a missile),
a fact of the cause's substance; for heat given bare it lasts as long as the fire it lit still catches new matter (its growth then goes by ticks, where that document's rule 3 has it by the day: a deviation, for the owner); what several causes feed is in its show while any of them is. A night slept through is an input for each dimension by its rule 7: the hours it jumps are taken so, and the air of rooms is worked to rest. Doses and wounds are the mods', by the same clock.

### 4.4 Moving craft
A craft is land of its own, borne by what its mod reports (lift, thrust, wheels) and by no hold: its blocks, its air and its joints in its own axes, asked in its own frame, with the world's weight and wind turned into them. Its pose comes from its mod each tick, as an input with that tick. Beside it lies whatever land its hull is in *in the world*, not what lies beside its blocks in the far corner where they are kept: openings between hull and hangar are links of the air like any other, made anew
as it moves, and a claim is asked where it *is*. What presses on it goes back to its mod as push at a place; what our laws part from it is given to that mod as a craft of its own, or falls by Move if it takes none. Trains, rigs and craft are lent to the laws by our outer layer (Create, Sable), as `Craft` does today. One that goes through a portal takes the state of its matter along; the gas in it is a named loss, and a deed on it waits. All of this is **R**: no trial had a frame in it.

## 5. The outer contract
Frozen as `ua.zentix.laws.v1` at the last step of section 11; experimental until then. It compiles with nothing but the JDK (`probe/laws-one/core/ua/zentix/laws/v1`, with the full comments), so a rename in Minecraft cannot touch it. A thin class for each Minecraft version (`LawsOf.level(ServerLevel)`, `spot(Entity)`, names of blocks and items) lies outside the freeze.
```java
public interface Laws {                                  // one world's matter; only we implement it. Any thread may call
    Deed give(Gift gift);                                // amounts put into the world; they add up
    Deed hold(Rule rule);                                // a number is another one here while this lasts; both ends are a touch
    void touched(Place from, Place to, Cause by);        // I changed these blocks in this tick: judge what they carried, in my name
    Reading read(Place at);                              // the last finished step; never waits, never loads
    List<Deed> deeds(String mod);                        // that still go on; after a start endless gifts sleep until said again by change; rules hold on
    Handle hear(String what, Consumer<News> ear);        // after it, once a block or body: "broken" "laid" "turned" "struck" "done"
    Handle guard(Guard guard, String... what);           // before it, only about these words
    List<News> why(Place at);                            // cause, what bore on it, what it could bear; kept some minutes
}
public interface Gift {                                  // unchangeable. Evenly into the blocks whose middles lie in the ball, or the one its middle is in; all of it, once
    static Gift at(Place middle, double radius, Cause by);
    Gift put(String substance, double kg);               // loose: gas into the air (none there: the nearest its open faces join, else it waits in the matter), all else falls and lies; below 0 takes what is loose, never digs
    Gift heat(double joules);                            // shared by the air and the matter there; below 0 cools
    Gift light(double joules);                           // goes by sight, stops at what it meets
    Gift push(double x, double y, double z);             // N·s, axes of the place's frame; on what is put; if nothing is, shared by all there: loose flies, joined bears it
    Gift over(double seconds);                           // totals over this time; unsaid: at once
    Gift steady();                                       // for each second, until ended
}
public interface Rule {                                  // what holds = (the world's own + all additions) x all factors; for matter and creatures there
    static Rule at(Place middle, double radius, Cause by);
    Rule times(String quantity, double factor);          // "density", "weight", "air"; "bears" or one of "pull" "crush" "shear"; "bears/iron": of one substance only
    Rule plus(String quantity, double x, double y, double z); // "weight" m/s², "ground" m/s² now, "wind" m/s
    Rule sticks();                                       // to the matter there now, and goes with it (a creature is followed by its frame); else to the place
    Rule over(double seconds);
}
public interface Deed {                                  // saved with the world
    UUID id();  Cause cause();
    double moved(String what);                           // what really was: kg by substance, "heat", "work" of a rule
    void change(Gift gift);  void change(Rule rule);     // from the next tick on so, counted from then; it ends by itself when its frame is gone
    void end();
}
public interface Cause {                                 // whose doing, through any chain, after any restart
    static Cause of(String mod, UUID event, UUID player);// the same id is the same event
    Cause spares(String what);                           // "blocks" "creatures" "fire" "falls", a mod's word, one body's id
    UUID id(); String mod(); UUID player(); boolean may(String what);
}
public interface Place { static Place of(String world, UUID frame, double x, double y, double z);   // frame: whatever moves and has an id, a craft or a creature; null: the world itself, said on purpose
    String world(); UUID frame(); double x(); double y(); double z(); }
public interface Reading { boolean known(); double get(String what); double[] way(String what); String text(String what); }
public interface News { String what(); Place at(); long tick(); Cause cause(); double get(String number); String text(String name); }
public interface Guard { boolean keeps(News proposed); } // true: it stays. The only thing a mod implements
public interface Handle extends AutoCloseable { void close(); }
```
Twenty-five things to say (`change` counted once); twenty-five more methods only read what came back: fifty in all. Units: m (a block is one), s (of the world's ticks), kg, J, N·s, Pa, K. A plain word nobody knows, a place in another world, `NaN` or a radius below 0 throws in the call that brings it, never later in a tick. A mod's own words and substances carry its name, `mod:word`, so none of them can become one of ours. As an answer `NaN` says "no such number here".

**Data**, open to anyone: substances (`density`, `burns` J/kg, `air` kg of oxygen a kg, `lights` K, `speed`, `becomes`, `soot`, `melts` and `boils` with the heat they take, `soaks` kg of water, `kept` kg/m³ from which open air keeps a gas for a mod, `bursts`, `curve` of its burst) and for blocks what they are made of (`substance`, `kg`, `pull` `crush` `shear` Pa, `gives` how far a joint stretches before it parts, `slides` friction, `slope` and `clings` how it lies when loose, `airborne` kg/m³ of its dust that air holds, `yields` how fast it sinks under a load it does not break from, `open` share of each face, `stands`: only stands there, joined to nothing, like a crate).
Readings: "pressure" (over the open air's there, standing water's by its depth included), "warmth", "wind", "weight", "bears", "load" (share of it in use), "matter", "kg/<substance>" in the air, "lies/<substance>" on the block asked. A block nobody described is guessed from hardness, sound, shape and tags. A save carries the facts of every substance it names, so a removed mod's gas goes on as it was; names that changed are data (`was`), wherever they were saved: in matter, deeds, rules and a mod's own name. Data that is there wins over the saved facts, but in a debt already reckoned.

| Frozen for ever | Open, and said to be open |
|---|---|
| the names above, units, the one sentence beside each | every solver, cell, step, thread |
| sums and factors as written; the order of gifts and rules means nothing; changes of one deed count in their order | how much later an answer comes |
| never within the call, never before the next tick | how heat is shared between air and matter in the ball |
| not known is told as not known, never as empty or solid | new words for quantities, news and guards; new substances and facts |
| one refusal keeps the block | the numbers of substances |
| the list of 3.1 as saved is read by every later version | packets, the client's picture |
| in one version: the same world, place, cause and ticks, the same blocks, but for what section 4 excepts | which block breaks, from version to version |

**How it grows.** By a new word or a new method on an interface only we implement; both leave old jars running (**P** [grow]). No public record, enum, sealed type or loader event. Foreseen as additions: `foresee` (a forecast; also shows where a plan is weak before it is built), ties between blocks that are not neighbours (ropes), shapes other than a ball, a pull toward a point, a box to read at once, the warmth of what is put, a guard that says by itself that its answer has changed, a moving body lent by a stranger's mod. A true break becomes `v2` beside `v1` in one jar over one core, one account.

**The same each time:** chance comes from the cause's id, and from ticks since the deed began, so a map maker who gives the same id over the same blocks gets the same ruin on every visit.

**Bands, not outcomes.** People build on what a thing does, whatever it promises ([Hyrum's law](https://www.hyrumslaw.com/)). Some thirty public scenes with ranges ("a brick house without one wall stands") are run on every version. Leaving a band is a major version.

**The game's things, said in the outer layer and nowhere else.**
- Its explosion becomes a gift, if the Explosions mod is there. The game's own push on lit TNT, items and carts stays the game's, and so does its rule that water saves blocks from TNT. Cannons fly as before. Two TNT of one tick are simultaneous to us: a shot whose first charge opens the wall for a second *of the same tick* will differ, and we say so.
- Its fire, lava and campfires stay its own; to us they are sources of the cause "minecraft" that warm what is beside them. With the Fires mod the game's fire block becomes a gift of heat and is gone, but where the game burns for ever (netherrack, a hearth), which stays as it is. No wood is burnt twice, for only one of the two has it.
- Its rain and water: open faces get wet in rain; standing water weighs and presses (section 6). Where water runs is the game's.
- Sand and gravel fall by the game when the game drops them, by us when we let them loose.
- Harm to a creature is dealt once, by one table in the outer layer that turns peak, push, heat and blows into the game's damage, in the name of the cause. Who stands where a piece lies down is hit by it and stands on it after. A mod that wants its own harm spares "creatures": no harm is dealt, the push stays, and it still hears "struck".

## 6. The laws: ten
| Law | What it says | Source, state | Needed by three unlike scenes |
|---|---|---|---|
| **Account** | what one loses another gets; what enters and leaves has a name | conservation; closes to 1e-9 kg in the rough core (**P** [core]) | all |
| **Front** | the first instant of what is given faster than sound crosses it: a measured curve of peak and push by distance, led round and through what stands there; a wall that a plate's rule (`Break`) says is lost lets it on | Kinney and Graham in `Shock`; short characteristics and spreading, checked in two dimensions against the gas equations at the 130 places its two numbers were fitted to: peak within 1.4, push within 1.2 (**P** #1668); on the slant behind a screen a third of the peak it should have (**P**, a fault) | TNT in a house, a nuke, a shot |
| **Flow** | air goes from high to low pressure through openings, with its weight, and takes gas, smoke, dust and warmth along; dust falls out of it; heavier air over lighter changes places with it | semi-implicit network flow after Harlow and Amsden and [Kwatra 2009](https://portal.mardi4nfdi.de/wiki/Publication:1025167), as [CONTAM](https://nvlpubs.nist.gov/nistpubs/TechnicalNotes/NIST.TN.1887r1.pdf) (**P** #1672) | a cave, a fire's breath, a gas leak |
| **Jet** | past an opening, and past a source, a stream keeps its speed for six widths and then thins out as 1 / distance | [review](https://arxiv.org/html/2612.19538) (**P** #1672) | a cave's mouth, a rocket, a silencer |
| **Press** | on everything with a surface: the difference of pressure on its two sides, that of standing water by its depth included, wind, and the weight of what lies on it; bodies are pushed by the same | mechanics (**R** for water) | a window, a dam, a roof under ash |
| **Bear** | forces and moments through the joints of blocks, followed in time with the blocks' own mass; a joint past pull, crush or shear bears no more than that and loses stiffness **by how far it is stretched**, never by how often it is asked; parted, its two faces **still lie on each other**: they press and rub, they do not pull, until they have moved 0.1 m apart or slid by half a block | applied element method, explicit steps; sums by hand agree (**P** #1669); settled in time (**P** [fall]) | a mined house, an earthquake, a bridge |
| **Move** | what nothing holds flies and falls by the weight of its place, meets what is below or in its way with its energy, lies down as blocks; what lies loose goes to the lower place beside it while it is steeper than its substance lies | rigid bodies (Jolt behind a wall); loose matter **P** [slope] | a tower, a thrown car, a volcano's bombs |
| **Warm** | heat goes from hot to cold, by touch, by air and by sight; standing water takes it and gives steam, on the account of the game | heat balance | lava, frost, a nuke's flash |
| **Turn** | matter warm or cold enough, with what it needs at hand, becomes other matter and gives or takes heat | one rule over data | wood, methane, ice |
| **Hear** | what reaches an ear is the pressure that reaches it: strength, delay, dulled by what it passed, and the sum of all that arrives | `docs/design/speeds-and-hearing.md`; the crack of a fast jet comes out of the sum by itself (**P** [boom]) | a blast, a shot next door, a jet |

State changes strength in one place only: how hot, wet, strained or burnt a piece is changes what its joints bear. So "freeze it, then hit it" needs no rule for the pair (**P** [core]).

**A charge burns out only where there is air.** At the burst it gives its own heat (TNT 4.6 MJ/kg); the rest, up to 15, comes by *Turn* as its gas finds oxygen in the room, so 1 kg in a cubic metre gives less than in a hall (by 2.7 times, #1672), as today's `Room.pressure` has it by a cap (**R**; [cave] and #1672 gave all 15 at once).
**Front and air: who decides.** All heat of a gift is the air's and the matter's at once; the front has *no energy of its own*, it is that air's first instant, which no grid carries. A wall is given, at each moment, **the greater of the two, never the sum**. Against the full gas equations in one room, shut and with a door, 1 to 20 kg in its middle: the push after a tenth of a second is 5 % low to 20 % high, at 20 ms 14 % low to 24 % high, at 10 ms, while the front arrives,
up to 1.7 times (**P** [seam]). The sum is up to 48 % high at 20 ms. What breaking costs is taken from the air there; in the open, where air has no state, it is a named loss.
**Several fronts at one face.** Their pressures add up by time, each with the suction behind it. Two ceilings: never above the peak that one charge of all that press at that moment would have from the nearest of them; nor above the push of one charge of all that have pressed since this push began. A push is over when nothing presses any more. Where the charges have different curves the joined one has that of the greatest share. The two sides of a wall are two faces, so equal charges on both sides hold each other. No groups and no number at which many become one: in a heap 5000 TNT
are one great charge, in a street 5000 small ones. Against the gas equations, two to nine charges of 5 kg in a heap, behind and beside each other, and twenty in a row: peak and push at most 3 % too high, up to 40 % and 31 % too low, broadside to a row and behind it (**P** [two]).
**Whose doing** a pressure or a fall is when several gave to it (to a fall by the load that each one's lost blocks had carried): an island keeps the shares of its causes. A cause that spares "blocks" adds nothing to what presses on them. Shares are summed by mod and player. For a block the greatest is always asked, then the next, until those asked bring 95 % (**G**) of what bears on it; one refusal keeps it. The greatest is named, ties by id, and `why` lists all.
**A blow becomes heat and a front by itself.** What a falling thing loses when it is stopped goes, after what breaking costs, as heat into the matter and air there, like a gift at that place; given within the front's instant it has a front. So a meteor is a push on what is put, and nothing more.
**The medium.** Peak and push scale with the pressure around (Sachs, as in Kinney and Graham; **R**): thin air a weaker wave, none at all no wave, only thrown gas and pieces. Water is a medium with a curve of its own, data. **A cause brings its own curve** as a fact of its substance: a nuclear charge's push lasts 1.2 to 2.6 times longer at the same peak (**P** #1668). Bare heat given at once has that of TNT; what is to warm slowly says over what time.
The front is asked from 0.05 m/kg^(1/3) (**G**) out to where it is sound; nearer it is the hole's law (`Break.contact`).

**Which air is worked.** Air that a wall parts from the open sky within one cube, and what joins it. Open air has no state: it is a border with the world's pressure and wind, to which front, jet and plume speak (**P** #1672: after half a second nothing is left to keep). Air wakes when an opening of it changes, whoever changed it, and where what has come to it since it slept makes over 200 Pa or 5 K, so a candle wakes a room in time, and sleeps below half of that; what it still has of heat then goes to its walls; in the open it wakes too where a gas is over a tenth of what lights, or over its fact `kept` (**G**, its cost not measured).

**Light and heavy gas.** Calm air whose density differs by over a hundredth from place to place, or into which something so light or heavy comes, is cut into slices one block thick. 2 kg of methane let out under a ceiling in a room of 256 m³ gather there: 4.5 to 30 % in the top metre after 20 s where the room's mean is 1.1, by how wide the pieces are. How long it stays there is **not settled**: after 90 s pieces 8 wide still have 4.5 % on top, pieces 1 wide are mixed (**P** [layer]). S27 is a 2 for that.
**Loose matter.** What was `put` and is no gas falls and lies, as kilograms on a face. It goes to a lower place beside it while it is steeper than its substance's `slope` (0 for a liquid, 0.7 for sand or ash; melted matter has 0), as fast as its own height drives it, and a film of `clings` kg/m² stays: 200 kg of fuel reach a door 3 m off after 1.6 s and lie in the end on 175 m², a sixth of it out by the door and down the steps (**P** [slope]). So fuel leaks, lead drips and snow slides by one rule. Where a whole cubic metre of a substance that is a block has come together it becomes that block, the place asked of the guards as for a piece; less stays what it is and weighs. Water of the game's own stays the game's. A piece lighter than the water it lies in is pressed up by it (*Press* by depth on its two sides) and floats: a sentence, not tried. Dust that is `put` with `airborne` (kg/m³ it stays up with) goes into the air as smoke does and falls out of it by *Flow*: so flour in a mill is a fuel like a gas.
**Room that is filled** (**R**). When a block, a piece or the game's water takes the room of worked air, that air is pressed into what is left of its own piece; if nothing is left, into the pieces beside it, by its open faces; where it has none it stays in the matter as a waiting gift and comes out by the first opening.
**Holding up.** Every blow, shake and gust goes in time at once: they build up (at rest a frame on posts bears 0.2 g; at 0.3 of its strength it loses 164 blocks when 0.2 g comes twice a second, **P** [quake]). One early answer at rest is allowed, and only where the only change is that matter is gone: where the building comes to lie, and as far beyond that again, the far end of its swing. If no joint bears more than it can at either, nothing gives; the fall in time was never different (0 of 328 such buildings; of 24 long decks and arms made to break it 19 fell, and it had cleared none of them, **P** [sift]). Half of hurt buildings end there. The same answer for a blow (both ends of the swing under the most that ever presses) was never wrong either, but it clears only blows under some 2 kPa (10 of 55 that stood, **P** [blow]): it spares the outskirts of a great burst and nothing near it.
**A joint that has parted still lies there.** Without this rule a cracked wall was no wall any more: 19 kg took every block of any house, and flats of 8500 blocks fell whole or not at all (the second judge). With it, and with weight that tips what leans, the known falls go in order of the strength: the flats without 12 m of their ground floor lose 2411, 1223 and 785 blocks at 0.3, 0.4 and 0.5 (**P** [fall], [table]).
**Together, in one house** (**P** [house]): front, air and this solid, coupled at every step: each face is given the greater of front and gas, the air behind the face pays the work, what comes loose opens the wall. A house of two storeys and 854 blocks, 2 kg in the left room downstairs, 0.4 of the strength: of wood it loses 376 blocks, 3 of them in the far half; of brick 12; of stone 260, 88 of them far. Shuffled and moved: 70 of 70 the same block for block; turned and mirrored, the same or within 0.4 % of the house at the weight of a TNT, up to 12 % at nine times that. Joules, newton-seconds and kilograms close to 1e-9 of what passed. The cost: a building of 1000 blocks some ten to twenty seconds of a thread for each second of play, most of it for the air in blocks.
**What a block of TNT weighs is a game number.** 19 kg, the weight the trials took, flatten a wooden house of 854 blocks to the last one, as they would a real one, and two thirds to three quarters of a brick one. The exam's first scene, one TNT in a wooden house whose far room stays whole, comes out at 2 kg. So the Explosions mod gives 2 kg for a block (marked "not physical", **G** until step 0a), a creeper less; nothing in the laws knows it. The owner is asked.
**A house near its limit is sharp, and we say so.** Without a blow half the step, and a quarter, move the count by at most 3 % of the building, but at six of 54 strengths by 5 to 10 %. With a blow, at the table's strength, half the step moves it by 1.0 to 2.1 % of the house in the mean of 8 charges, in wood, brick and stone; one hundredth more of the charge by 0.9 to 3.7 %. At 0.3, with charges up to 19 kg, it is 2.6 to 9.8 % by the step and 3.3 to 9.0 % by the charge, and single charges reach half a house, where one hanging part falls or does not (**P** [sharp]). So the step is fixed by the building, is the same for everybody, and is part of the version, like the table of strengths.
**What the front may pass at once.** The front needs to know within its own instant which walls will be gone behind it. A plate's quick rule (`Break`: thickness, span, push) tells it that and *nothing else*: whether a block is lost only the joints say. At the strengths the table works at the joints lose nearly all blocks the rule opens too: 611 of 615 in three houses (**P** [two ways]). So here and there the front passes a wall that stays. At three times that strength it opens walls the joints would keep: the rule lives on the same table and this test holds the two together. Panes, leaves and grass, which have one joint or none, go by the rule itself.
*Proof* is what stood before: of each joint that bears more than its material could, what it bore, with a margin of 2.4 (at 1.5 half of an impossible plaza went when a block was mined, at 2.4 it stands; no margin saves every impossible build, **P** #1669). It is taken when we first touch a building, and taken anew for what the game or a player changed since without asking; both only while the building sleeps. In a building that is awake no proof is taken: a log mined out of a falling bridge is a loss like any other. A load borne for ten seconds without a loss (**G**) lets it sleep, so a mod's wind that never ends does not make mining count. So digging under one's house for a year is forgiven each time, as Minecraft forgives it, and never comes due at the next small bang; a mod that calls `touched` makes digging count.
*Ground* is matter that need not be asked: full cubes of 8 of rock and soil, as long as full cubes join them to the world's floor or to land beyond what is asked (**G**, cost not measured). What a loss parts from that is asked like any building; what hung in the air as found goes by its hold, however thick. *How far is asked:* in rock and in a great building only as far as the loss is felt: ten blocks round one lost block no joint farther is off by more than 1.6 % (**P** #1669), and the border moves on while something at it changes.
*A hold:* what hangs in the air as found is held by the place: its rock and soil, each block by its share; where it has none, every block. A hold bears what it bore, times the margin of proof, and factors on "bears" hold for it and for proof as for all. Cut, **the hold stays with the larger part** (of equal ones, with the one that has the lowest place) and the others fall: a creeper on an island takes what it breaks and nothing more, half of it mined away changes nothing, an arm cut off falls (**P** [hover], where every block held). A house on such an island stands on its soil and falls when it loses its posts, like any house. What stands on something, be it one pillar of earth, is a building and not a hanging island: knocked off its pillar by a blast it falls, taken off it by hand it hangs, as found. What a cause that spares "falls" leaves hanging is taken into proof and hold as found, and no later bang brings the bill; that is so in a building that is awake too, before the losses of the others are judged. That is a question of taste, put to the owner.

## 7. Where two ways meet, and who decides
| Seam | Rule | State |
|---|---|---|
| front and air at one wall | the greater at each moment | [seam] |
| front in cells and in blocks | same law; a chunk worked in blocks takes its rim from the cells | 95 to 99.6 % same blocks; far off, a wider margin changes up to 16 % (#1668): not settled |
| server's air and the client's smoke | the server says how much leaves each opening; the card says how it looks | not measured |
| rest and time in the solid | rest may only say "stands", of lost matter or a faint blow | [sift], [blow], [rest] |
| the front's rule for a wall and the joints | the rule says where the front goes on, the joints what is lost | [two ways] |
| in memory and not | the saved copy, debts | front 98 % over the old land (#1668); solid and air not measured |
| a fall that is seen and one that nobody sees | the same law; what nobody sees is not drawn | costs too much yet: section 10 |

## 8. Limits, and what is given up first
There is time: 10 ms of the world's thread in a tick, the cores `Cores` leaves, and memory. Given up in this order: detail of the picture; promptness of what is far; promptness of what is near. Never amounts, claims, authorship or the end. Past the memory for events (a quarter of the server's heap, **G**) a deed that can meet nothing running waits, its author's own first, keeps its tick, and `why` says so; one that can joins what runs, for that waits for its tick; what is still too much goes to the disk. A server's owner switches what each of our mods may do in each world; that arrives as `spares`.

**What it cannot do.** A block is the smallest solid: it has no thinner side, does not lean and leaves no footprint; a door does not swing by our laws. Gas is known by pieces of up to 8 m, and by slices of 1 m where it is light or heavy: a small leak in a large hall is thinner than it should be, and how long a layer lies under the ceiling is not settled. Smoke in the open can be seen but not breathed, but by the plume's formula. A mast does not buckle by leaning. Exact machines out of blasts may change between versions. Water that has run out of a broken dam runs as Minecraft lets it. How many falls can be shown at once is bounded by the network. What the game carries as an item, or moves by a piston, is the game's: warmth, cracks and factors do not go with it.

## 9. Saves and network
**What rests** is saved with its chunk: quantities 1 to 7 where they differ, and air that is shut in and still. Each record is `{type, version, data}` under string names; an older engine keeps a newer record untouched, does not run it, lists it among the deeds, asleep, and logs it. A record that holds something of the game (a block, a chest in flight, old land) carries the game's data version too and goes through the game's own upgrader; a renamed block is no other block.

**What is under way** is saved by one idea, which section 4 gives for nothing: *the end follows from the inputs, so it is enough to keep one true moment and what came in since.* For the whole save, all its worlds, there is
- **one record:** all that runs, whole, islands at their ticks, with the blocks of the land they work on, causes, deeds, rules, debts. Land and paid debts stay in it until the game has saved that chunk after our last write, and that save is on the disk. Written beside the old one and then put in its place, with the game's own saving and at an orderly stop;
- **one log after it:** every input with its tick, land as it was first handed to an event among them (whole, with its contents, its tick and its last-saved time, from memory or from its save), every guard's answer, a yes too, every write we made into blocks, every thing handed to the game or taken from it with its id, what was told, every save of a chunk that concerns us with the time the game gives it. It is made durable before any such chunk is saved.

After a cut of the power the engine takes the record, plays the log's inputs again and so knows what should stand; a chunk that is older is brought there. Playing again asks nobody, tells nobody and harms nobody a second time; an item or a creature is made again only if its id is missing and nothing in the log took it. No bookkeeping between islands, no half exchange. **P** [kill], in the small: 20,000 kills between any two writes, no chest lost, none had twice; the same in 2000 where the event reaches ever new land. Without the first-read land in the log 963 of those 2000 went wrong, with chunks saved before the log 11382 of 20,000, with each chunk saving its own part 19875. What the game itself loses in such a cut (a player's pockets, which it saves apart) it loses still: 15,796 of 20,000 cuts, against 19,948 without us; with a line in the log for what a player took from us it would be none (measured by the first judge). That line is an addition for step 1b.

**When a record or a debt still speaks of this land:** the game's own last-saved time of the chunk is any that record, log or debt knows as ours; an older one of ours is brought forward. If it is one they do not know, somebody changed it without us (the world was played without the mod, a region was put back or came from elsewhere): then that chunk counts as found, and what the record, the log or a debt holds of it is dropped as a named loss. A debt half paid stays owed, for that save was ours. Land that was never made is known as such and may since have been made by the game.
State has an end: strain and proof go with their block (to mend a wall is to replace what is cracked, and `read` shows where), soot and ash with time, a deed when its last debt is paid or written off.
What today's mod has saved (fires, ruins ahead, blackouts) is read once at the first start and said anew as gifts, rules and debts; what cannot be said is let go and logged. No blocks or items of ours, so without the mod an ordinary world opens; lost are warmth, strain, what is in the air, what is owed, and blocks in flight at that moment. A stop saves them with their motion; who wants to take the mod out first tells it so, and it lays down what flies and writes what it owes for the land in memory.
**Sent:** what was given, changed blocks the game's own way, tracks of pieces, amounts by opening near a player. Never cells ([Teardown](https://blog.voxagon.se/2026/03/13/teardown-multiplayer.html) tried and choked the line). Who comes later gets the state with its age. Packets are private; both sides carry the same major version.

## 10. Risks, the number that decides each, and what then
| Risk | Now | Must be | If not |
|---|---|---|---|
| **A fall costs too much** | 1100 blocks: 2.2 s of one thread for 1.6 s of play; 8500: 35 s on four threads for 4.4 s (**P** [fall]); with a blow, front and air in blocks, 13 to 20 and 40 to 56 s for 1 to 2 s | 1000 blocks no slower than play on one thread, 8500 on three | air in blocks only while its pressure still matters, some tenth of a second (**G**, not tried); the same steps in plain arrays of small numbers, eight joints at once (some 4 to 8 times, **G**); asked only as far as the loss is felt; then falls of great buildings are late. Never coarser steps |
| **The step decides** | without a blow at most 3 % of the building at 48 of 54 strengths, once 10 %; with a blow at 0.4 of the strength and up to 8 kg 1.0 to 2.1 % in the mean, at 0.3 and up to 19 kg 2.6 to 9.8 % | in the mean of 30 charges in each of three houses, at the final table, ≤ 3 % (exam T2) | the step stays one of the version's numbers. If a real house is found less sharp than ours, the joint gives too suddenly: its `gives` is wrong |
| **More does less** | in brick 5 kg took 201 blocks and 8 kg 194 | over a row of charges the loss never drops by more than a tenth | a part that pulls on its neighbour, or a wall that opens late: find which |
| **A sudden great burst is late** | front 12 to 24 ms a chunk, fields 0.5 to 4 s, blocks 5 to 15 s behind the front (#1668); solid and its air, all in time, 3 s a chunk of huts to 20 s a dense chunk (reckoned from [house]): 5000 TNT of 2 kg among houses, some 200 chunks, 3 to 5 minutes on three workers; of 19 kg 10 minutes and more | within 64 blocks of a player ≤ 2 s behind, all in memory ≤ 120 s | **missed by about two times for all and by over fifty near a player, the worst number here.** First the arrays above; what flies is prepared in flight, as today; a heap of TNT is late, from its middle outwards. A second, cheaper law is not taken |
| Salvos | 100 × 19 kg 67 s, 20 × 1 t 214 s of threads (#1668) | 100 × 19 kg ≤ 6 s | a chunk asks the strongest first and stops where no sum of the rest could break more; the ceiling of section 6 gives that bound |
| The front on the slant, in dense streets, in three dimensions | a third of the peak at 45°; a dense city breaks 56 % less at 1 t than today; no reference | ≤ 1.5 on every bearing and against a solver in three dimensions | shells by true distance; then the law is wrong, not its numbers |
| **One table for all** | at 0.4 and 0.45 of the strength all eight known cases do what one expects, the flats lose the part over the hole (1223 and 952 blocks), and the wooden house of the exam keeps its far room at 2 kg (**P** [table], [house]) | ten known buildings all in their bands with one table | the joint's form is wrong, not its numbers |
| Gas out of a cave | twelve caves: within 18 points of the charge's gas at every place | within 15 | cut finer near mouths |
| **Pressure in the first third of a second in small ragged caves** | after 0.1 s 0.15 to 0.9 of the reference, after 0.3 s still far off in some (ten caves) | push on walls within 1.5 | the front gives its heat along its way and not at the source; also for long tunnels, 40 to 80 % too high near the charge |
| **Which air has walls round it** | "within one cube of a wall", tried in made-up caves only | on a real map no street or wood is worked as a room, no hall is missed | how much of the sky a cube sees |
| Waking of joined caves | not tried | 100 kg in a real cave system: ≤ 2 ms of a worker a tick after 5 s | a higher threshold, the loss named |
| Frames | not tried | a charge in a hull tilted 30° in a hangar: hull, hangar and push within 10 % of the same scene at rest | craft are solid bodies that shade and are pushed, their inside later |
| Cost of the log, the copies and the record | not tried in the game | ≤ 0.3 ms of the world's thread a tick for 625 chunks; the record and the first-read land of a nuke's city written beside the tick, played again after a cut within 30 s | the log keeps each tick whole for one tick, for `touched`, and longer only where an event is |

**What would make us begin again:** strangers who cannot say their ideas in the language (step 0b); a step 1a whose end still depends on the machine; no one table of strengths that serves both a village house and the flats (step 0a); a count of fallen blocks that at the final table still moves by over 3 % in the mean with half the step.

## 11. Order of building
Each step ends with its mark or stops; nothing later starts on a failed one. Today's code goes on running the mods until the step that replaces it has passed, and is then deleted: never both in a release.
| # | Step | Passes when |
|---|---|---|
| 0a | One table of strengths for ten known buildings, with the solver as it is, outside the game | ten cases with their ranges, four of them with a charge, written down by somebody other than the one who tunes, before the first run; all ten in them, at the step and at half of it. The dearest way to fail, so it comes first |
| 0b | The language and the rough core as they stand, given to strangers | three people who have not read this write three mods each from ideas drawn by a fourth: 0 lines changed in the language |
| 1a | Outside the game: account, waiting, log, guards, memory, record and log, a made-up disk and world, with one real solver that answers whole buildings (the solid as it is) | shuffled input, 1 to 8 threads, 7 and 20 ticks a second, late guards, a store at the rim, a sleeping building 200 long between a slow event and a quick one, a slow step beside a quick one, one event that throws a piece into another's store, a stop in the middle, a kill between any two writes: the same blocks; the sum closes |
| 1b | In the game: hooks, the one writer, debts, record and log | the same; a chest emptied and a wall mended while an event is late, a world played without the engine and given back to it: nothing had twice, nothing new broken; an idle builders' map costs ≤ 0.1 ms a tick and changes nothing |
| 1c | A tilted hull in a hangar with the air's trial, outside the game | gas, push and openings between two frames within 10 % of the same scene in one frame |
| 2 | Front, in place of `blast/law/Wave`, `Far`, `Panes` and the nuke's `WaveLoad` | #1668's tables again in the game, the slant mended, salvos as in section 10 |
| 3 | Air, in place of `blast/law/Room` and `fire/law/Rooms` | the scenes of #1672 at all places; a real cave; push on players; the 6000-block limit is gone |
| 4 | Solid in time, in place of `Frame` and the nuke's `Collapse` | hand sums, ten buildings in bands, a hundred builds of players untouched, turns and moves the same, cost as in section 10 |
| 5 | Heat and turning, in place of `fire/law/Fire` | today's fire tests; a shut room smothers, an opened one wakes |
| 6 | Craft and trains in the game | the hangar of section 10 |
| 7 | All together | the exam's forty scenes, now run and not argued; 5000 TNT not worse than today's 26.5 ms (95 %) and 173 ms (longest) |
| 8 | The nuke on it; its planner and `Collapse` go | exam T12 |
| 9 | Freeze v1 | our three mods live on it alone for a release, no private door; step 0b again |

## 12. From today's code
| Today | Becomes |
|---|---|
| `Cause`, `WorldRules` | `Cause` with `spares`; the outer layer fills in the world's rules |
| `BlockWindow`, `Shot`, `UNKNOWN`, `DiskShots` | stays, in the outer layer: the copies of 4.1 |
| `BlockFacts`, the data map | the data of section 5; pull, crush and shear instead of one strength |
| `BlockWriter`, `ClaimAsk`, `OwnExplosions` | stays: the one writer, and how claim mods are asked |
| `WorkBudget`, `Cores`, `UnitQueue` | stays; the order of work comes from section 4 |
| `Detonation`, `Heat.Pulse`, `Heat.Fall`, `Load`, `Consequences` | gifts and news; `Consequences` was the wiring by hand of what the account now joins |
| `Shock`, `Break` | stay as laws |
| `Wave`, `Far`, `Panes`, `WaveLoad` | one front |
| two `Rooms`, `Room` | the air |
| `Frame`, `Collapse` | the solid in time |
| Jolt, `Falls`, `Wreck` | motion, behind its wall |
| `Matter`, `Scene` | the client; `Release.indoors` with its 100 m/s goes, the server tells |
| `WeaponSpec` | the mod's: from it Incoming makes gifts |

## 13. Decisions, and what was rejected
| Decided | Rejected, and why |
|---|---|
| One language and one account, several solvers (all three designs, apart) | one solver for all: a grid that carries gas loses three quarters of the peak and costs 500 times more (**P**, three times apart) |
| Two ways to act: *give* amounts and *hold* a number different | amounts alone (all three designs): dust that takes weight, turned gravity, an earthquake and wind could not be said |
| No Minecraft type in the language | `Vec3`, `BlockPos`, `ServerLevel` in it (b, c): the game renames its types, and every mod built on us would break with it |
| All that comes in has a tick; waiting by cause, let off by what is read | coarser cells under load (a, b, c); "later" alone (a, b, c); each chunk waiting for its neighbours (our first form): one nuke held up the whole map, and refusals and falling sand let load into the end; a reach worked out beforehand (our second to fourth): it had to be mended three times, for what a store, a forest or a chunk not yet read may do is not known in time |
| Guards asked when land is reached | asked when writing (a, b, c): what a refused wall let through cannot be taken back |
| Unloaded land read from its save | taken for nothing until it comes: a quarter more broken than should be |
| Air in blocks at a building that is awake; else cut at narrow places, cubes of 8, short steps | cubes under a building (a, b, c, #1672; our eighth): where they are counted from decides the ruin; cubes alone for gas: a door inside a cube is lost; rooms by search: need a limit; blocks everywhere: 500 times the price and no better for gas |
| No whirls in the air | tried as a law of mixing: moved the result by 1 to 3 points once narrow places were cut |
| The front has no energy of its own | handing it from front to air as it weakens (b, c): needs what a curve does not say. The first tenth of a second may bring it back |
| The solid in time, by small explicit steps | solving the whole building at each 1/60 s: a joint lost strength once a step, so the step decided (0 to 626 blocks for one building between 0.34 and 0.36 of its strength; the first judge); a parted joint as nothing (the second judge); at rest, the worst joint first: one setting decided whether 112 or 621 blocks fell (#1669); coarse beams: blind where it breaks; load as one number: a brace does nothing |
| Unasked changes count as found | proof kept from the first touch (#1669's advice): right for a mod that judges mining, but it would send a year's digging as one bill to a player who never asked |
| The hold stays with the larger part | a hold at one block in sixteen (today): the island falls when that block is mined |
| One record of all that runs, and a log of what came in since | each chunk with its part of what runs, exchanges matched by number, a journal of islands (our second to fifth): each round found another cut that lost or doubled |
| Outcomes in bands | promising blocks (freezes solvers), promising nothing (nobody can test) |
| Faces and depth of a charge left out | a buried charge is a gift whose middle lies in matter; a jet is a push on what is put; a casing is iron put with it |
