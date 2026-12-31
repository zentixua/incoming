# The foundation: one account of matter, laws behind a small fixed language

For those who write the code. What is proven, how, and what broke on the way: [proof.md](proof.md). In plain Russian: [owner.ru.md](owner.ru.md). Marks: **P** proven (measured, or a source), **R** reasoned, **G** guess; the
numbers in brackets are rows of proof.md. Made out of three independent designs (#1671, #1666, #1667), an exam (#1670) and three measured trials (#1672 air, #1668 blast, #1669 force). Nothing here is built.

**In one sentence.** A mod says what it puts into the world, how much, where and whose doing it is, in kilograms, joules and newton-seconds; one engine keeps the account of it, works out by a few laws what follows, and says what it changed.

## 1. What is ours
We make matter real: it has weight, strength, pressure and heat; it moves, breaks and turns into other matter. A mod invents the cause, we work out the consequences, alike for everyone. The world, water, creatures and rules stay Minecraft's.

A new idea is ours if all three answers are yes: Can it be said in kg, J, N·s, a substance and a place, without a name or a wish? Is it the same whoever caused it? Does Minecraft leave it undone? Otherwise it is a mod's (aiming, fuses, damage to health, a dose, what a tornado's wind looks like) or the game's (where water stands, crops, redstone).

## 2. Principles, each with what it forbids
1. **Amounts in, consequences out.** Nobody asks for "an explosion of power 4" or "a collapse". Explosion, fire, collapse, smoke and sound are what an amount looks like. No law knows a weapon, a mod, an effect or a size class.
2. **A change is judged, never the world as found.** What stood before stands, however impossible, until something touches it. A touch is: a block of ours lost or laid, a gift, a rule beginning or ending, `touched`.
3. **One owner for every amount.** Matter, heat and motion are handed over, never copied. What leaves goes to a named loss. The sum is a test that runs always.
4. **Later, never less.** A busy machine changes *when*, never *what*. How fine we work follows from the cause and the place, never from load, distance to a player or who looks (3.3).
5. **Three answers about the world:** matter, nothing, *not known*. Not known is never taken for either.
6. **One question, one law.** A cheaper way to an answer is allowed only as an early exit with a proven bound, or as the same law from another side whose agreement is a test (section 6).
7. **A refusal leaves matter where it was,** and that block is solid to every law from then on.
8. **A place has a frame,** and what differs from place to place (weight, air, wind) is asked of the place.
9. **The server decides, the client shows.**
10. **The language is frozen; the solvers are not.**

**Goals.** One TNT, 5000 and a nuclear charge by the same laws; scenes nobody wrote; vanilla builds and other mods untouched until reached; any solver replaceable without a change outside it.
**Not goals.** Exact outcomes for contraptions across versions; engineering numbers; chemistry beyond "burns with, gives, becomes"; electricity; water's level; a platform for strangers before our three mods have lived on it.

## 3. The parts
```text
 Incoming   Explosions   Fires   (one day: others)              Minecraft: blocks, creatures, water, claims
     | give, hold, touched        ^ news, reading, why                | copies               ^ writes, asked first
     v                            |                                   v                      |
 +-- LANGUAGE (frozen, no Minecraft or loader type) --------- OUTER LAYER (the only one that names Minecraft) --+
 |                                                                                                              |
 |   ACCOUNT  who owns each kg, J, N·s; whose doing; what is owed to land not in memory; each land's own tick   |
 |      |            |              |               |               |                                           |
 |    FRONT  ---->  AIR  <------  HEAT  ------->  SOLID  ------->  MOTION                                       |
 |  first instant  gas, flow,   warmth, what     what bears       what has come loose                           |
 |  of a burst     openings     turns to what    what              (rigid pieces)                               |
 +--------------------------------------------------------------------------------------------------------------+
     | amounts by opening, tracks of pieces, changed blocks, what was given
     v
 CLIENT: smoke, light, sound, shake; answers nothing back
```

### 3.1 What is stored: sixteen quantities
| Of a piece of matter (a block, or a block in flight) | Of a piece of air | Of a place, an event |
|---|---|---|
| 1 what is in it: kg by substance (wood, char, water, soot) | 8 kg of each gas, dust and oxygen | 12 rules in force: weight, ground's shaking, wind, factors |
| 2 warmth of its outer layer, J | 9 energy, J | 13 cause and what is still to be given |
| 3 strain: what it has already lost | 10 flow through each opening, m/s | 14 a front's fields: peak, push, arrival |
| 4 proof: what a joint bore before anyone touched it, only where that is more than its material does | 11 how far a flame has gone through it | 15 debts: what land not in memory is owed |
| 5 factors that stick to it, with their end | | 16 the tick this land has come to |
| 6 what lies on it, kg | | |
| 7 motion, when loose | | |

Only what differs from the plain world is stored. Calm air, whole walls and untouched land cost nothing. All are plain numbers in SI under string names; no solver's array is ever saved.

### 3.2 A tick
1. The world's thread closes the intake: all gifts, rules and touches since the last tick count as simultaneous, sorted by content, not by arrival.
2. It copies the block sections the running events have reached (already shared by all of a tick). From here on workers read copies only.
3. Workers move each piece of land from its tick *t* to *t* + 1: front, air, heat, solid, motion, in this order; each reads the others' state of *t* and posts transfers. A transfer takes from one owner and adds to the other in one act.
4. What came out is a list "this block, if it is still X, becomes Y, because of cause C". The world's thread asks guards and claims, writes what is allowed within its time, and tells. A block that is no longer X: that place is read anew and judged again.

No answer comes within a call or before the next tick. Nobody waits for a worker; no worker waits for the world's thread. "The world's thread" is the one that owns that land: on a server with regions there are many.

### 3.3 The event's own clock
This is what makes principle 4 more than a wish. **Every piece of land (a chunk column) carries the tick its laws have come to, and goes on to *t* + 1 only when its neighbours have come to *t*.** It is the way asynchronous cellular machines are kept exact
([Nakamura's rule](https://en.wikipedia.org/wiki/Asynchronous_cellular_automaton)); **P** [clock]: random order, 1 to 8 threads and one corner a hundred times dearer end the same to the last bit in 40 of 40 runs, also when saved in the middle.
- A great event runs behind the world's time; another event far away does not wait for it, since only neighbours do. Where two meet, the earlier one waits. So one nuke starves nobody.
- Work is given out by whose land is furthest behind and nearest to a player; each player's surroundings have an equal share. That changes only when.
- Everything that decides uses `StrictMath`, whole-kilogram sums or a fixed order of adding, and chance drawn from the event and the place within it.
- What a player or the game does meanwhile is a new cause and may change the end; the exam allows that and nothing can prevent it.
- Land not in memory does not hold its neighbours up: at that edge transfers go into the debt (3.5).

**Fineness.** Cells of the front: max(1, way / 64) blocks, by the charge and the way alone. Pieces of air: cut at narrow places, then by cubes of 8. Steps of air: so short that no piece loses over a seventh of its air. Steps of a fall: 1/60 s. None of these looks at load.

### 3.4 Threads
The world's thread: copy, ask, write, tell. Everything else is pure Java on plain arrays, on the pool that exists (`Cores`), with no Minecraft on its class path; the build proves that. No static state: all hangs on the world.

### 3.5 Land that is not in memory
Never loaded for a consequence. What crosses its edge is a **debt** of that chunk: which deed, the front as it enters (from the saved fields), and what was handed over through each face, in kg, J, N·s, with the substance's facts written out, not referred to. When the chunk comes into memory it is worked before it is sent to players, like a chunk not yet generated; if that takes longer than it may be held (section 7), the player sees it change, late, nearest first.
- The front owes nothing but the deed and its fields: a chunk worked later is 99.8 % the same as at once (**P** [half]).
- Air meets a *store*: one piece with as much air again as is known behind the edge (**P** [store], one tunnel). A building meets a hold: what touches unknown land counts as held there until the land is known, then it is asked again.
- Debts of one chunk are paid by event tick, so ten events in any order of loading end alike (**R**; pass mark in section 10).

## 4. The outer contract
Frozen as `ua.zentix.laws.v1` once the first step of section 10 has passed; experimental until then. It compiles with nothing but the JDK (`probe/laws-one/core/ua/zentix/laws/v1`), so a rename in Minecraft cannot touch it. A thin class per Minecraft version (`LawsOf.level(ServerLevel)`, `spot(Entity)`, block and item names) is outside the freeze.
```java
public interface Laws {                                  // one world's matter; only we implement it. Any thread may call
    Deed give(Gift gift);                                // amounts put into the world; they add up, order means nothing
    Deed hold(Rule rule);                                // a number is another one here while this lasts; both ends are a touch
    void touched(Place from, Place to, Cause by);        // I changed these blocks myself: judge again what they carried
    Reading read(Place at);                              // the last finished step; never waits, never loads
    AutoCloseable hear(String what, Consumer<News> ear); // after the change: "broken" "laid" "turned" "struck" "done"
    AutoCloseable guard(Guard guard);                    // before it
    Iterable<News> why(Place at);                        // cause, what bore on it, what it could bear; kept some minutes
}
public interface Gift {                                  // unchangeable: each call returns another
    static Gift at(Place middle, double radius, Cause by);
    Gift put(String substance, double kg);               // below 0 takes, at most what is there
    Gift heat(double joules);                            // carried by matter; below 0 cools
    Gift light(double joules);                           // goes by sight, stops at what it meets
    Gift push(double x, double y, double z);             // N·s on what is put, else on what is there
    Gift over(double seconds);                           // totals over this time; 0 at once; infinite: for each second
    Gift from(UUID body);                                // comes out of it and spares it
}
public interface Rule {                                  // factors multiply, additions add: order means nothing
    static Rule at(Place middle, double radius, Cause by);
    Rule times(String quantity, double factor);          // "density" "strength" "weight" "air" ...
    Rule plus(String quantity, double x, double y, double z); // "weight" m/s², "ground" m/s², "wind" m/s
    Rule sticks();                                       // on the matter there now, and goes with it; else on the place
    Rule over(double seconds);
}
public interface Deed { UUID id(); void change(Object giftOrRule); void end(); }
public interface Cause {                                 // whose doing, through any chain, also after a restart
    static Cause of(String mod);  Cause by(UUID player);  Cause spares(String kind);
    UUID id(); String mod(); UUID player(); boolean may(String kind);
}
public interface Place { static Place of(String world, double x, double y, double z); static Place on(String world, UUID frame, double x, double y, double z);
    String world(); UUID frame(); double x(); double y(); double z(); }
public interface Reading { boolean known(); double get(String what); double[] way(String what); String text(String what); }
public interface News { String what(); Place at(); Cause cause(); double get(String number); String text(String name); }
public interface Guard { boolean keeps(String what, Place at, Cause by); }   // the only thing a mod implements
```
Units: m (a block is one), s, kg, J, N·s, Pa, K. `NaN` as an answer: not known here, or no such question. `NaN` or an unknown substance as an argument throws at once.

**Data**, open to anyone: substances (`density` kg/m³, `burns` J/kg, `air` kg of oxygen a kg, `lights` K, `speed`, `becomes`, `soot`, `melts`, `bursts`) and, by block, what it is made of (`substance`, `kg`, `pull` `crush` `shear` Pa, `gives`, `open` share of each face, `stands`: only stands there and is not joined). A block nobody described is guessed from hardness, sound, shape and tags.

| Frozen for ever | Open, and said to be open |
|---|---|
| the names above, units, what each word means | every solver, cell, step, thread |
| gifts and rules add up; order of calls means nothing | how much later an answer comes |
| never within the call, never before the next tick | which block breaks, from version to version |
| not known is neither empty nor solid | new words for quantities, news and guards; new substances and facts |
| one refusal keeps the block | the numbers of substances |
| what is saved is read by every later version | packets, the client's picture |
| within one version: same world, place and cause, same blocks | |

**How it grows.** By a new word, or by a new method on an interface only we implement; both leave old jars running (**P** [grow]). `Guard` gets only default methods. No public record, enum, sealed type or loader event. Already foreseen as additions, so that they need no change: `foresee` (a forecast), ties between blocks that are not neighbours (ropes), a foreign moving body lent by its mod. A true break becomes `v2` beside `v1` over one core.

**Bands, not outcomes.** People build on what a thing does, whatever it promises ([Hyrum's law](https://www.hyrumslaw.com/)). Some thirty public scenes with ranges ("a brick house without one wall stands") are run on every version. Leaving a band is a major version.

**The game's explosion.** The Explosions mod turns it into a gift. Two deviations are said there and nowhere else: the game's own push on lit TNT, items and carts stays the game's, and so does its rule that water saves blocks. So cannons work, and no law has an exception.

## 5. The laws: ten
| Law | What it says | Source, state | Needed by three unlike scenes |
|---|---|---|---|
| **Account** | what one loses another gets; nothing vanishes | conservation; closes to 1e-9 kg in the rough core (**P** [core]) | all |
| **Front** | the first instant of what is given faster than sound crosses it: a measured curve of peak and push by distance, led round and through what stands there; what breaks lets it on | [Kinney and Graham] in `Shock`; short characteristics and spreading, checked against the gas equations at 130 places: peak within 1.4, push within 1.2 (**P** #1668) | TNT in a house, a nuke, a jet's cone |
| **Flow** | air goes from high to low pressure through openings, with its weight, and takes gas, smoke, dust and warmth along; dust falls out of it | semi-implicit network flow, after [Harlow and Amsden; Kwatra 2009](https://portal.mardi4nfdi.de/wiki/Publication:1025167), as [CONTAM](https://nvlpubs.nist.gov/nistpubs/TechnicalNotes/NIST.TN.1887r1.pdf) (**P** #1672) | a cave, a fire's breath, a gas leak |
| **Jet** | past an opening, and past a source, a stream keeps its speed for six widths and then thins out as 1 / distance | [review](https://arxiv.org/html/2612.19538) (**P** #1672) | who stands in a cave's mouth, a rocket, a silencer |
| **Press** | on everything with a surface: difference of pressure on its two sides, wind, weight of what lies on it; bodies are pushed by the same | mechanics | a window, a roof under ash, a dam |
| **Bear** | forces and moments through the joints of blocks, followed in time with the blocks' own mass; a joint past pull, crush or shear gives; proof counts as strength | applied element method; sums by hand agree (**P** #1669); followed in time (**P** [fall]) | a mined house, an earthquake, a bridge |
| **Move** | what nothing holds flies and falls by the weight of its place, meets what is below with its energy, lies down as blocks | rigid bodies (Jolt behind a wall) | a tower, a thrown car, a volcano's bombs |
| **Warm** | heat goes from hot to cold, by touch, by air and by sight | heat balance | lava, frost, a nuke's flash |
| **Turn** | matter warm or cold enough, with what it needs at hand, becomes other matter and gives or takes heat | burning, melting, boiling, freezing: one rule over data | wood, methane, ice |
| **Hear** | what reaches an ear is the pressure that reaches it: strength, delay, dulled by what it passed | [`speeds-and-hearing.md`](../speeds-and-hearing.md) | a blast, a shot next door, a creak |

State changes strength in one place only: how hot, wet, strained or burnt a piece is changes what its joints bear. So "freeze it, then hit it" needs no rule for the pair (**P** [core]).

**Front and air: who decides.** All of a gift's heat goes into the air at once; the front has *no energy of its own*, it is that air's first instant, which no grid carries. A wall is given, at each moment, **the greater of the two, never the sum**. Against the full gas equations in a room, shut and with a door, 1 to 20 kg, the push after a tenth of a second is right within 1 to 20 %; the sum is up to 27 % too high then and up to 48 % at 20 ms (**P** [seam]). What a front spends on breaking walls is taken from the air behind it.
**A cause brings its own curve** only as a fact of its substance: a nuclear charge's push lasts 1.2 to 2.6 times longer at the same peak (**P** #1668). That is data, not a second way.

**Which air is worked.** Air that a wall parts from the open sky within one cube, and what joins it. Open air has no state: it is a border with the world's pressure and wind, to which the jet and the front speak (**P** #1672: after half a second nothing is left to keep). Air wakes where a transfer changes it by over 200 Pa or 5 K and sleeps below half of that (**G**, open: section 9).

**Holding up.** The answer at rest comes first: where, after the loss, no joint bears more than it can at rest, nothing gives, and the fall in time was never different (0 of 94 cases, **P** [sift]). Only the rest is followed in time. This is the early exit of principle 6.

## 6. Where two ways meet, and who decides
| Seam | Rule | Test, and state |
|---|---|---|
| front and air at one wall | the greater at each moment | [seam] passes |
| front in cells and in blocks | same law; a chunk worked in blocks takes its rim from the cells | 90 to 99.5 % same blocks at the seam (#1668) |
| server's air and the client's smoke | the server says how much leaves each opening; the card says how it looks | not measured |
| rest and time in the solid | rest may only say "stands" | [sift] passes |
| in memory and not | debts | front passes (99.8 %); solid and air not measured |
| a fall that is seen and one that nobody sees | the same law; unseen pieces are not drawn, but are worked | cost does not pass yet: section 9 |

## 7. Limits, and what is given up first
There is no limit on an outcome. There is time: 10 ms of the world's thread in a tick, the cores that `Cores` leaves, and memory. Given up in this order: detail of the picture; promptness of what is far; promptness of what is near. Never: amounts, claims, authorship, the end. Past the memory set for events new deeds wait, and the log and `why` say so. Known limits: a block is the smallest solid; gas is known by pieces of up to 8 m, so a small cloud in a large hall is thinner than it should be; open air has no smoke to breathe but by the jet's and plume's formula; how a crowd of falls looks is bounded by what the network carries.

## 8. Saves and network
**Saved** with the chunk: quantities 1 to 6 where they differ, pieces in flight, disturbed air, debts, its tick. With the world: causes, open deeds, rules, fronts still owed. Each record is `{type, version, data}` under string names; unknown types and words are kept and written back. Two halves of an exchange across chunks carry one number and are matched at loading: a half without its other is undone. State has an end: strain and proof go with their block, soot and ash with time, a deed when its last debt is paid. No blocks or items of ours, so without the mod an ordinary world opens; lost are only warmth, strain, what is in the air and what is owed.
**Sent:** what was given, changed blocks the game's own way, tracks of pieces, amounts by opening near a player. Never cells ([Teardown](https://blog.voxagon.se/2026/03/13/teardown-multiplayer.html) tried and choked the line). Who comes later gets the state with its age. Packets are private; both sides carry the same major version.

## 9. Risks, the number that decides each, and what then
| Risk | Now | Must be | If not |
|---|---|---|---|
| A fall costs too much | 1100 blocks: 2.5 to 3 s of one thread for 1.3 s of play; 8500: 9.5 s for 0.9 s | 1000 blocks no slower than play on one thread, 8500 on three | near falls stay; for land no player sees the same law may take steps of 1/20 s, if ≥ 90 % of buildings end alike |
| A nuke's city | front 15 ms a chunk, solid some 0.1 to 0.3 s a dense chunk (reckoned from [sift]) | ≤ 50 ms a chunk on one thread, all in | preparation in flight; a sudden burst is late, from the player outwards. Not a second law |
| Salvos | 20 × 1 t took 161 s of threads (#1668) | 100 × 19 kg ≤ 2 s on three threads | a chunk asks the strongest front first and stops where the open field's peak, which no shade raises, can break nothing more |
| Strengths | one corner falls at 0.3 of the strength and stands at 1 | bands of ten known buildings all hold with one table | the joint's form is wrong, not its numbers |
| Gas out of a cave | within 15 points of the charge's gas at all 20 places of two caves | within 15 in ten caves | cut finer near mouths |
| Long tunnels | near half 40 to 80 % too high after 0.1 s (#1672) | within 1.5 | the front hands its heat over along its way and not at the source |
| Waking of joined caves | not tried | 100 kg in a real cave system: ≤ 2 ms of a worker a tick after 5 s | a higher threshold, the loss named |
| The proof forgives what is mined slowly | proof belongs to the building as it was first touched (**P** #1669) | saved, dropped with its block | – |

## 10. Order of building
Each step ends with its mark or stops; nothing later starts on a failed one. Today's code goes on running the mods until the step that replaces it has passed, and is then deleted: never both in a release.
| # | Step | Passes when |
|---|---|---|
| 0 | The language and the rough core as they stand, given to strangers | three people or sessions who have not read this write three mods each from ideas drawn by a fourth: 0 lines changed in the language |
| 1 | Account, clock, copies, one writer, debts | shuffled input, 1 to 8 threads, 7 and 20 ticks a second, a stop in the middle: the same blocks; the sum closes; an idle builders' map costs ≤ 0.1 ms a tick and changes nothing |
| 2 | Front, in place of `blast/law/Wave`, `Far`, `Panes` and the nuke's `WaveLoad` | #1668's tables again in the game; salvos as in section 9 |
| 3 | Air, in place of `blast/law/Room` and `fire/law/Rooms` | the eight scenes of #1672 at all places; a real cave; push on players; the 6000-block limit is gone |
| 4 | Solid in time, in place of `Frame` and the nuke's `Collapse` | hand sums, ten buildings in bands, turns and moves the same, cost as in section 9 |
| 5 | Heat and turning, in place of `fire/law/Fire` | today's fire tests; a shut room smothers, an opened one wakes |
| 6 | All together | the exam's forty scenes again, now run and not argued; 5000 TNT not worse than today's 26.5 ms (95 %) and 173 ms (longest) |
| 7 | The nuke on it; its planner, `HobBlast` as a law and `Collapse` go | exam T12 |
| 8 | Freeze v1 | our three mods live on it alone for a release, no private door; step 0 again |

## 11. From today's code
| Today | Becomes |
|---|---|
| `Cause`, `WorldRules` | `Cause` with `spares`; the outer layer fills in the world's rules |
| `BlockWindow`, `Shot`, `UNKNOWN` | stays, in the outer layer: the copies of 3.2 |
| `BlockFacts`, the data map | the data of section 4; pull, crush and shear instead of one strength |
| `BlockWriter`, `ClaimAsk`, `OwnExplosions` | stays: the one writer, and how claim mods are asked |
| `WorkBudget`, `Cores`, `UnitQueue` | stays; the order of work comes from the clock |
| `Detonation`, `Heat.Pulse`, `Heat.Fall`, `Load`, `Consequences` | gifts and news; `Consequences` was the wiring by hand of what the account now joins |
| `Shock`, `Break` | stay as laws |
| `Wave`, `Far`, `Panes`, `WaveLoad` | one front |
| two `Rooms`, `Room` | the air |
| `Frame`, `Collapse` | the solid in time |
| Jolt, `Falls`, `Wreck` | motion, behind its wall |
| `Matter`, `Scene` | the client; `Release.indoors` with its 100 m/s goes, the server tells |
| `WeaponSpec` | the mod's: from it Incoming makes gifts |

## 12. Decisions, and what was rejected
| Decided | Rejected, and why |
|---|---|
| One language and one account, several solvers (all three designs, apart) | one solver for all: a grid that carries gas loses three quarters of the peak and costs 500 times more (**P**, three times apart) |
| Two ways to act: *give* amounts and *hold* a number different | amounts alone (all three designs): dust that takes weight, turned gravity, an earthquake and wind could not be said. It is the one notion added here |
| No Minecraft type in the language | `Vec3`, `BlockPos`, `ServerLevel` in it (b, c): Minecraft renamed `ResourceLocation` in 1.21.11, and every mod built on us would break with it |
| Order means nothing | order (event, given) (a): it leaves threads to the caller |
| Coarseness by cause and place | coarser cells under load (a, b, c): the end would depend on the machine. All three had this fault |
| The event's own clock | "or later" alone: two late events could then meet in either order |
| Air cut at narrow places, cubes of 8, short steps | cubes alone (a, b, c): a door inside a cube is lost; rooms by search: need a limit; finer cells: 500 times the price and no better |
| No whirls in the air | tried as a law of mixing: with the cut at narrow places it moved the result by 1 to 3 points; not worth a stored quantity |
| The front has no energy of its own | handing energy from front to air as it weakens (b, c): needs to know what a curve does not say. Tunnels may bring it back |
| The solid in time | at rest, the worst joint first (#1669): one setting decided whether 112 or 621 blocks fell; coarse beams: blind where it breaks; load as one number: a brace does nothing |
| Joints as an exact factor kept over a fall | tried: same blocks, twice as quick, not enough |
| `touched` by those who want it | judging mined blocks for everyone: a weapon mod would change building |
| Outcomes in bands | promising blocks (freezes solvers), promising nothing (nobody can test) |
| `foresee`, `lend`, faces and depth of a charge left out | each can be added; none was needed by forty scenes. A buried charge is a gift whose middle lies in matter; a jet is a push on what is put; a casing is iron put with it |
