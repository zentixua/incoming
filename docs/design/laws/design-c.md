# The engine's foundation, design C

Independent proposal; nothing here is decided or built. **[P]** proven: measured here (`Trial`, run by the header of [design-c/Trial.java](design-c/Trial.java)) or in a linked source. **[R]** reasoned. **[G]** guess.

**In short.** A mod gives *amounts* (kilograms, joules, newton-seconds) at a place, with a cause. One engine keeps one account of them and works out the rest at three speeds: a *front* inside a tick, a *net of air bodies* and moving pieces every tick, what stays on the ground at the world's pace. Blocks stay Minecraft's. Six verbs and the meaning of the units are frozen; every solver behind them can be thrown away.

## 0. What the machine carries
4 threads of a 2.1 GHz Xeon, Java 21, plain code; a home processor may be a few times quicker [G].

| Asked | Answer [P: Trial] | So |
|---|---|---|
| Real gas dynamics on blocks of 1 m, one TNT (19 kg) | impulse 0.8 to 1.2 of the measured law, **peak only a quarter**; 0.13 to 0.4 s on 4 threads | walls may live on it, ears, glass and bodies not |
| The same, cells of 0.25 m | peak still about half, 27 s | finer cells are no way out |
| The same, as fast as air lives | 4 to 7 thousand cells a thread | not even one large hall |
| 1 TNT, 5000 TNT, 19 kt on as many cells | same time, same shares | cost may follow resolution, not size |
| Four threads or one | same result to the last bit, 2.7 to 3.2 times quicker | threads need not cost repeatability |
| A cave with a tunnel: 13,800 cells solved, against a net of 59 air bodies | pressure over 2 s within 5 kPa (28 against 27 at first); gas out 16 % against 24 %; wind in the mouth about half | a net carries pressure and venting; **its jets are too weak** (decision 1) |
| Net of 20,800 bodies (a town of 320 × 104 × 320 m) | 7 to 21 ms a step, one thread | a town each tick beside the server |
| Way to the ground for 1.7 million blocks | 50 to 110 ms, one thread | support can be asked in the background |

The server thread has 50 ms for everything; ours is copying sections, asking claims, writing blocks and telling. All else runs beside it.

## 1. Notions
| Noun | Without it |
|---|---|
| **Substance**: an id with facts (density, heat given, strength, what it becomes) | each weapon and block needs its own code |
| **Gift**: kg of substances, J, N·s, in a ball, over a time | TNT, a fire and a wind charge need three doors |
| **Cause**: who, which mod, what the world allows | claims, death messages and "only ours" cannot be answered |
| **Body**: blocks or a foreign craft in motion | nothing falls, a craft is not hit |
| **Air**: what differs from calm air | rooms do not fill, caves do not vent |

Pressure, fire, collapse and sound are no nouns: they are consequences. A flash is heat that travels as light.

Verbs: **give, read, foresee, hear, guard, lend**.

**The rule for a new idea.** Ask in order; the first "no" sends it away:
1. Can it be said in kg, J, N·s, a substance and a place, without a name or a wish? No: a mod's (aiming, recipes, radiation sickness, "this wall is magic").
2. Would it be the same whoever caused it? No: a mod's.
3. Does Minecraft leave it undone? No: Minecraft's (flowing water, crops, mobs' wits, redstone).
4. Can a player see, hear, feel or use the difference? No: nobody's.

A mod may register its own substance (contaminated dust): the engine carries and settles it without knowing what it does.

## 2. The outer contract
```java
package ua.zentix.laws.v1;
/** One per level. Every call on the thread that ticks this level, unless @AnyThread. Metres, kg, J, N·s, Pa, K, s. */
public interface Laws {
    static Laws of(ServerLevel level) { return Core.of(level); }
    Deed give(Gift gift);                               // begins this tick; all gifts of a tick are simultaneous
    @AnyThread Reading read(Vec3 at);                   // the air as of the last finished step
    @AnyThread CompletableFuture<Forecast> foresee(Gift gift);   // changes nothing; prepares a later give
    <T extends News> Handle hear(Class<T> what, String mod, Consumer<? super T> ear);   // after the change
    Handle guard(String mod, Guard guard);              // before the change: may refuse, never edit
    Handle lend(Body body);                             // a foreign moving thing, until closed
}
public interface Gift {                                 // immutable; each call returns a new one
    static Gift at(Vec3 centre, double radius, Cause cause) { return Core.gift(centre, radius, cause); }
    Gift matter(String substance, double kg);           // "zentix:tnt": its heat is a fact of the substance
    Gift heat(double joules);
    Gift light(double joules);                          // heat that goes by line of sight
    Gift push(Vec3 newtonSeconds);
    Gift over(double seconds);                          // default 0: at once
}
public interface Cause {
    static Cause of(String mod, @Nullable Entity who) { return Core.cause(mod, who); }
    UUID id();
    Cause sparing(String kind);                         // "blocks", "creatures", "fire": what the world forbids
}
public interface Deed { UUID id(); boolean running(); void stop(); }    // stop: gives no more; what was given lives on
public interface Reading { boolean known(); double overpressure(); double kelvin(); Vec3 wind(); double density(String substance); }
public interface Forecast { long[] broken(); double overpressure(Vec3 at); double impulse(Vec3 at); }
public interface Guard { boolean refuses(BlockPos at, Cause cause); }
public interface News { Cause cause(); Vec3 at(); }
public interface Broken extends News { BlockState was(); }
public interface Laid extends News { BlockState now(); }
public interface Burnt extends News { BlockState was(); }
public interface Struck extends News { Entity who(); double overpressure(); double impulse(); double joules(); }
public interface Handle extends AutoCloseable { @Override void close(); }
public interface Body {                                 // the only type others implement besides Guard
    double mass(); Vec3 centre(); Vec3 velocity(); List<AABB> boxes(); void push(Vec3 at, Vec3 newtonSeconds);
}
```
**Order in tick T.** Before the level ticks: finished results are asked of guards and claims, written, told as `News`. Then the game and mods tick and give. After it: T's gifts are closed as one, sections copied, work sent off. No answer comes before T+1; it may come later on a slow machine. Order of calls within a tick means nothing.

**Failures.** A malformed gift (NaN, unknown substance) throws at once. The world's refusals never throw: the block stays, the rest goes on. Air in unloaded land answers `known() == false`.

**Saved.** In the chunk: strain, char, heat, soot by block, shut-in air, flying blocks with their way. In the level: open deeds, fronts not yet met by every chunk, causes. Substances and blocks by string id; each section with its own number; an unknown key is kept as it was read. No blocks or entities of ours: remove the mod and an ordinary world remains.

**Sent.** Deeds with seed and time, tracks of bodies, a summary of air near the player; blocks go the game's own way. Never cells of air. [Teardown](https://blog.voxagon.se/2026/03/13/teardown-multiplayer.html) tried sending voxels and choked the line [P]. It replays commands instead, which needs the same world on both sides; Minecraft already sends blocks, so we need no lockstep [R]. Client and server carry the same jar.

| Frozen for ever | Free to change |
|---|---|
| Names and meaning of `v1`, units, additivity of gifts | all solvers, cell sizes, threads |
| Thread and order rules, "not before T+1" | how much later than T+1 |
| String ids, meaning of existing fact keys | values of facts; new keys, unknown ones ignored |
| Old saves are read; removal leaves vanilla blocks | the form of saves and packets |
| Refusal wins, whoever asks last | **outcomes: which block falls is never promised** |
| | the client's picture API: marked experimental |

**Growing.** The engine implements all but `Guard` and `Body`; those two gain only default methods. No enum and no record in the API: Java warns that a new constant can break a compiled `switch`, and a new component a compiled record ([JLS 13.4.26–27](https://docs.oracle.com/javase/specs/jls/se21/html/jls-13.html)) [P]. New needs become a new method, `News` type or substance. A true break becomes package `v2` beside `v1`, both over one core ([import compatibility rule](https://research.swtch.com/vgo-import)); `v1` stays. Two checks hold it: a binary comparison in CI, and a small foreign mod, compiled once against 1.0 and never again, run on every release. "For ever" is per Minecraft version: the game renames its own types, `ResourceLocation` became `Identifier` in [21.11](https://neoforged.net/news/21.11release/) [P]; hence strings for ids. Until 1.0, nothing is frozen and no outsider is invited.

## 3. Inside
```text
 mods: Incoming | Explosions | Fires | others          Minecraft: blocks, creatures, water
        | give                 ^ news                     | copies          ^ writes (level thread only)
        v                      |                          v                 |
   +--------------------------- LEDGER: kg, J, N·s, by place and cause -------------+
   |  FRONT          AIR              SOLID             MOTION          BURNING      |  background,
   |  one pass       net of bodies    strength,         rigid pieces    fuel, char,  |  pure Java,
   |  per deed       each tick        support           (Jolt)          water        |  no Minecraft
   +--------------------------------------------------------------------------------+
        | deeds, tracks, air summary
        v
   client: fine flow on the card, light, sound        (never decides anything)
```
**One owner each.** Solids at rest: the block itself. Strain and char: Solid. Gas, smoke, heat in air: Air. Anything flying: Motion. Fuel left: Burning. A part never reads another's inside. It posts transfers: *from, to, kg, J, N·s, cause*. Each part reads the state of the last step and writes the next, so threads cannot change the result; and a sum over the ledger catches a part that makes matter.

**Why a ledger and not calls.** Today calls only go down, from explosions to destruction ([modules.md](../modules.md)). Real chains are loops: fire weakens a wall, it falls, pushes air, and that feeds the fire [R]. Air is also counted by several laws today: the blast's `Wave` and `Room`, the fire's `Rooms`, and the client's flow [P: `mod/effects/src/blast/.../law`, `fire/.../law`, `mod/matter`]. So a blast cannot blow smoke out of a burning room unless somebody writes that pair.

**Air bodies.** Air that hangs together inside a cube of 8 blocks is one body; the faces between two are an opening. A changed block remakes one cube: no search for "rooms", no limit on a hall. In the open, cubes join to 16, 32, 64 m where air is even. A body also holds the height of its smoke layer and its oxygen. Only disturbed air exists; calm air costs nothing.

**Many causes, one air.** Gifts add up, so cost follows the disturbed volume and not the number of charges. The price is authorship: each air body and load keeps the shares of its causes. A change is asked in the name of every cause with a share over 5 % [G]; one refusal keeps the block; the largest share is named in a death.

**Claims.** Asked at the write, as only then the answer is true. A refused block becomes a wall for that deed and is not asked again. Known error: what passed it in that one step stays passed.

**Unloaded land.** Never loaded for a consequence. Air meets it as open sky over estimated ground; what flows there is booked "beyond". A great deed is saved as the *deed*, not its results: a chunk that loads later meets the fronts it has missed before anyone sees it. This makes the nuke's ruins an ordinary case.

**Threads.** Disturbed islands are jobs; islands that touch become one. Only the thread that ticks a level writes it; we say this and not "the server thread", because [Folia](https://github.com/PaperMC/Folia) has no main thread and its authors expect practically no plugin to survive that [P].

**When the machine is weak,** given up in this order: detail of the picture; promptness (results come later, nearest to players first); size of air bodies far from players and openings. Never: amounts, claims, authorship, what is saved. A slow machine thus gives a *late* result, not another one, save for far air. Memory is the only cap: past it, deeds wait in a queue and the log says so.

## 4. Laws
| Law | How others do it | Ours, and why no deeper |
|---|---|---|
| **Shock** | Measured curves (Kinney and Graham, already in `Shock`); CFD with cells far under a metre | One pass outward over blocks from the measured curve: spreading, walls, openings, what breaks lets it on. Section 0 shows blocks cannot carry a peak [P]. |
| **Gas in rooms** | Safety codes treat gas pressure apart from the shock and let it out as through a nozzle ([Oswald](https://ndia.dtic.mil/wp-content/uploads/2018/intexpsafety/OswaldPaper.pdf)) [P]; [CONTAM](https://nvlpubs.nist.gov/nistpubs/TechnicalNotes/NIST.TN.1887r1.pdf) joins well-mixed zones by orifices [P] | The net of section 3, with the weight of moving air. The front hands over its energy less what it spent, once. |
| **Support** | [7 Days to Die](https://7daystodie.fandom.com/wiki/Max_Load): load against mass, block by block. Teardown lets a building hang [by one voxel](https://www.pcgamer.com/teardown-review/) [P] | Way to the ground, load on bonds, reach of a span: today's `Frame`, the most proven part we have. True elasticity needs joints and steel that blocks do not show [R]. |
| **Motion** | Rigid-body engines | Jolt, as now; [deterministic](https://jrouwe.github.io/JoltPhysics/) under stated conditions [P]. |
| **Fire** | [CFAST](https://pages.nist.gov/cfast/): two layers a room [P]; [FDS](https://nvlpubs.nist.gov/nistpubs/SpecialPublications/NIST.SP.1018e6.pdf): slow hot flow on a grid | Fuel and warmth by block; heat, smoke and used oxygen go to Air. A shut room then smothers its fire, an opened door wakes it, and nobody wrote either [R]. |
| **Smoke** | Films and FDS solve the flow | Server: how much and how low, by the net. Client: today's flow on the card, fed by deeds and by the wind the net gives in openings. |
| **Creatures** | Wind and pulse on a body | Push from wind and impulse; harm by one rule for all, given as the game's damage so armour and other mods answer. |
| **Sound** | Pressure over distance | From the front's peak and length at the ear; muffled by what it passed. |

"By one system" means one ledger and one set of laws. It does not mean one cell size: a nuclear front in blocks would be billions of cells. Far away the same front law is asked once a chunk, not once a block.

## 5. How others broke their dependents
| What happened | What prevents it here |
|---|---|
| NeoForge 20.3 split capabilities, which mixed data with behaviour, [after years of use](https://neoforged.net/news/20.3capability-rework) [P] | `give` (deeds), `read` (data) and `hear` (events) are apart from the first day |
| Factorio 2.0 replaced its fluids: flow depended on [length and build order](https://factorio.com/blog/post/fff-416), and players had built on it [P] | order never matters; gifts add; tests shuffle them |
| PhysX 3.4 [deprecated particles, then cloth](https://docs.nvidia.com/gameworks/content/gameworkslibrary/physx/guide/Manual/MigrationTo34.html) for other libraries [P] | no solver is named in the API; Jolt never leaks out |
| [Hyrum's law](https://www.hyrumslaw.com/): with enough users every behaviour is depended on [P] | see below |

The last one is the real danger, because "like Redstone" invites machines built on exact outcomes. We promise *tendencies* instead: a set of public scenes with bands ("a shut room bursts at the window first", "a cave blows out of its mouth"). They are the behavioural contract; numbers may move only inside them. Outcomes also vary slightly by seed from 1.0 on, so nobody can lean on one exact block [R].

## 6. Decisions most likely to be regretted
1. **A front plus a net, not one fine solver.** *Against:* energy can be counted twice at the seam, and jets are weak: about half the wind in a cave's mouth, a sixth to a third less gas out [P: one cave]. *Trial:* give each body momentum; run ten rooms, caves and stairwells in `Trial` against the solver. Pass: pressure within 20 %, mouth wind and gas out within 30 %, energy exact. If it fails, use the fine solver for the first half second round the charge; the contract does not notice.
2. **Outcomes are not promised.** *Against:* players love exact machines, and a TNT door that fails once in twenty is a bug to them. *Trial:* three machines (door, smoke valve, blast cannon), twenty seeds, two sets of numbers. All must work every time by tendency alone.
3. **Only amounts, no "power 4, spare blocks".** *Against:* mods think in wishes, and some explosions are magic. *Trial:* write twelve foreign explosions as gifts, on paper. More than two that cannot be said: add a verb before 1.0.
4. **One air for all causes.** *Against:* authorship becomes a share, and a neighbour's small fire could shield or blame somebody. *Trial:* two owners, two charges, one claim edge, with the claim mods already in our tests.
5. **Never an answer in the same tick.** *Against:* the game's explosion is instant and cannons time by it; today a small charge is counted within its tick for that reason. *Trial:* our cannon tests with block loss one tick late. The game's own push of TNT and items stays untouched either way. If they fail, small gifts may resolve at the end of their tick, which "not before T+1" must then say **before** the freeze.

6. **A block is the smallest solid.** *Against:* a board and a metre of stone fill the same cube, so thickness lives in facts, and no half-broken wall exists. *Trial:* today's façade tests against photographs of real damage, with strain shown as cracks. Finer pieces would cost our "vanilla blocks remain", so I would not trade it.

## 7. Is one engine right?
**Yes, as one core inside our mods; no, as a platform for others now.**

- *Against separate mods:* the wanted scenes are exactly the loops between them. With separate engines each pair needs glue, and pairs grow as the square [R].
- *Against using what exists:* rigid bodies exist (Jolt, which we use; [Velthoric](https://modrinth.com/mod/velthoric) wraps it) and craft exist (Sable, lent through `Body`). For rooms with gas there is [ZAS³](https://github.com/west3436/zas-cubed/wiki), zones with pressure and oxygen on our game version. I found nothing joining gas, support and fire in a short search. Its licence, speed and code were not examined: **read it before writing Air**.
- *The best case against one engine:* one fault breaks three mods, and a general engine is easily built for users who never come. Hence the smallest contract, three real users first, and parts that can each be switched off, leaving vanilla behaviour.

**What would change my mind:** trial 1 failing both ways, or trial 3 finding many causes that amounts cannot say.

**Order of proof, before any production code:** trials 3 and 5 (cheap, and they touch the frozen part), then 1, 4, 2, 6. Then the core with one scene nobody planned: a charge in a burning cellar under a claimed house.

## Still open
- The rule for adding several fronts at one wall, and for joining touching charges.
- The 5 % share, the 8 m cube and the order in which far air coarsens are guesses.
- `Trial` has no gravity, no afterburning and no heat lost to walls; its cave is one shape. Hot smoke rising out of a cave is untested.
- Whether a chunk can meet missed fronts fast enough when a player flies into old ruins.
- All costs come from one cloud machine; none from a server with players, and none from a card.
