# The engine's foundation, design C

Independent proposal; nothing here is decided or built. **[P]** proven: measured here by [design-c/Trial.java](design-c/Trial.java) (its header says how to run it) or in a linked source. **[R]** reasoned. **[G]** guess.

**In short.** A mod gives *amounts* (kilograms, joules, newton-seconds) at a place, with a cause. One engine keeps one account of them and works out the rest at three speeds: a *front* once per charge, a *net of air bodies* and moving pieces every tick, what stays on the ground at the world's pace. Blocks stay Minecraft's. Six verbs and the meaning of the units are frozen; every solver behind them can be thrown away.

## 0. What the machine carries
One cloud machine, 4 threads at 2.1 GHz, Java 21, plain code.

| Asked | Answer [P] | So |
|---|---|---|
| Real gas dynamics on cells of 1 m, one TNT (19 kg), open air | impulse 0.8 to 1.2 of the measured law, **peak a quarter**; 0.15 to 0.4 s | ears, glass and bodies cannot live on it |
| The same, cells of 0.25 m | peak about half; 28 s | finer cells are no way out |
| The same, as fast as air lives | 4 to 7 thousand cells a thread | not one large hall |
| Four threads or one | the same to the last bit, 2.5 to 3.3 times quicker | threads need not cost repeatability |
| A town of 320 × 104 × 320 m as a net: 27,000 air bodies, 74,000 openings | 8.5 ms a step, 38 at worst, one thread | a town each tick, beside the server |
| Which of 1.7 million blocks hang together with the ground | 50 to 110 ms, one thread | can be asked in the background |

**A charge in a cave with a tunnel** [P], the net at six positions of its cubes, against the solver at 0.5 m:

| After | Pressure, kPa: solver / net | Wind in the mouth, m/s | Charge's gas out, % |
|---|---|---|---|
| 0.05 s | 26 / 24 to 27 | 68 / 53 to 109 | 0 / 0 to 1 |
| 0.1 s | 20 / 15 to 21 | 95 / 117 to 184 | 0 / 0 to 6 |
| 0.25 s | 0 / −12 to −2 | 91 / 105 to 119 | 7 / 5 to 37 |
| 0.5 s | −5 / −11 to 0 | −37 / −47 to −110 | 15 / 9 to 38 |

The net stays calm at a whole tick a step. It has the pressure; its wind is up to twice too strong, and **how much gas leaves depends on where the cubes happen to lie**. That is not good enough yet: decision 1.

A charge of any size on equally many cells costs the same (blast scales by the cube root), so cost can follow resolution, not power [R].

The server thread only copies sections, asks claims, writes blocks and tells. All else runs beside it.

## 1. Notions
| Noun | Without it |
|---|---|
| **Substance**: an id with facts | each weapon and block needs its own code |
| **Gift**: kg, J, N·s in a ball, over a time | TNT, a fire and a wind charge need three doors |
| **Cause**: who, which mod, what the world allows | claims, death messages, "only ours" have no answer |
| **Body**: blocks or a foreign craft in motion | nothing falls, a craft is not hit |
| **Air**: what differs from calm air | rooms do not fill, caves do not vent |

Pressure, fire, collapse and sound are consequences, not nouns. Verbs: **give, read, foresee, hear, guard, lend**.

**The rule for a new idea.** The first "no" sends it away:
1. Can it be said in kg, J, N·s, a substance and a place, without a name or a wish? No: a mod's (aiming, recipes, radiation sickness).
2. Is it the same whoever caused it? No: a mod's.
3. Does Minecraft leave it undone? No: Minecraft's (flowing water, crops, mobs' wits).
4. Can a player see, hear, feel or use the difference? No: nobody's.

A mod may add a substance of its own (contaminated dust): the engine carries and settles it without knowing what it does.

## 2. The outer contract
```java
package ua.zentix.laws.v1;
/** One per level. All calls, ours to you too, on the thread that ticks this level, unless @AnyThread. Metres, kg, J, N·s, Pa, K, s. */
public interface Laws {
    static Laws of(ServerLevel level) { return Core.of(level); }
    Deed give(Gift gift);                               // all gifts of a tick are simultaneous
    @AnyThread Reading read(Vec3 at);                   // the air as of the last finished step
    CompletableFuture<Forecast> foresee(Gift gift);     // changes nothing, prepares a later give; never wait for it here
    <T extends News> Handle hear(Class<T> what, String mod, Consumer<? super T> ear);   // after the change
    Handle guard(String mod, Guard guard);              // before the change
    Handle lend(Body body);                             // a foreign moving thing, until closed
}
public interface Gift {                                 // immutable; each call returns a new one
    static Gift at(Vec3 centre, double radius, Cause cause) { return Core.gift(centre, radius, cause); }
    Gift matter(String substance, double kg);           // "zentix:tnt": its heat is a fact of the substance
    Gift heat(double joules);                           // below zero: takes heat away
    Gift light(double joules);                          // heat that goes by line of sight
    Gift push(Vec3 newtonSeconds);
    Gift on(BlockPos block, Direction face, double depth);   // lies on this face, or so deep behind it
    Gift along(Vec3 way, double share);                 // this share of it leaves that way, the rest evenly
    Gift from(Entity carrier);                          // comes out of it and spares it
    Gift over(double seconds);                          // default 0: at once
}
public interface Cause {
    static Cause of(String mod, @Nullable Entity who) { return Core.cause(mod, who); }
    Cause sparing(String kind);                         // "blocks", "creatures", "fire": what the world forbids
    UUID id(); String mod(); @Nullable UUID player(); @Nullable String entityType(); boolean spares(String kind);
}
public interface Deed { UUID id(); boolean running(); void move(Vec3 centre); void stop(); }   // what was given lives on
public interface Reading { boolean known(); double overpressure(); double kelvin(); Vec3 wind(); double density(String substance); }
public interface Forecast { long[] broken(); double overpressure(Vec3 at); double impulse(Vec3 at); }
public interface Guard {                                // what: "break", "burn", "lay"; removes from the list what it refuses
    void filter(String what, List<BlockPos> places, Cause cause);
    default boolean spares(Entity creature, Cause cause) { return false; }
}
public interface News { Cause cause(); Vec3 at(); }
public interface Broken extends News { BlockState was(); List<ItemStack> contents(); }
public interface Laid extends News { BlockState now(); }
public interface Burnt extends News { BlockState was(); }
public interface Struck extends News { Entity who(); double overpressure(); double impulse(); double joules(); }
public interface Handle extends AutoCloseable { @Override void close(); }
public interface Body {                                 // blocks in its own frame; copied, never read from another thread
    double mass(); Vec3 centre(); Vec3 velocity(); Quaterniondc turn(); Vec3 spin(); BlockGetter blocks(); AABB bounds();
    void push(Vec3 at, Vec3 newtonSeconds); void remove(List<BlockPos> broken);
}
```
**Order in tick T.** Before the level ticks: finished results are asked, written, told as `News`. Then game and mods tick. After it: T's gifts (those given in an ear included) close as one, sections are copied, work is sent off. No answer comes before T+1; later on a slow machine. Order of calls means nothing.

**A world that changed meanwhile.** A block is written only if it is still what the copy showed; else it is left and read anew. Copies show what is already taken as gone, so a later charge never hits it twice. Creatures are struck where they stand when the front is delivered.

**Where a gift is.** Its ball fills the air it covers. With its centre in a solid, or by `on`, it is shut in there and must break its way out. Mass is never negative.

**Facts** are data: `zentix_laws/substance/*.json` and a data map on blocks. Keys, frozen in meaning: `density` kg/m³, `thickness` m of real material in a block, `strength` Pa, `blast_heat` and `burn_heat` J/kg, `ignites` K, `soot` share, `becomes` id. A block without facts is guessed from its hardness and sound.

**Things.** A broken block drops by its own loot rule; ore and contents are never lost.

**Failures.** A malformed gift (NaN, unknown substance) throws at once. The world's refusals never throw. Air in unloaded land answers `known() == false`.

**Saved.** In the chunk: strain, char, heat, soot by block, shut-in air, flying blocks. In the level: open deeds, causes, fronts some chunk has not met. Ids are strings; each section has its own number; an unknown key is kept as read. No blocks or entities of ours: without the mod an ordinary world remains.

**Sent.** Deeds with seed and time, tracks of bodies, a summary of air near the player; never cells. [Teardown](https://blog.voxagon.se/2026/03/13/teardown-multiplayer.html) tried sending voxels and choked the line [P]. Blocks go the game's own way. Client and server carry the same jar.

| Frozen for ever | Free to change |
|---|---|
| Names and meaning of `v1`, units, gifts add up | all solvers, cell sizes, threads |
| Thread and order rules, "not before T+1" | how much later |
| String ids, meaning of fact keys | values; new keys (unknown ones are ignored) |
| Old saves are read; removal leaves vanilla blocks | the form of saves and packets |
| One refusal keeps the block | **which block falls: never promised** |
| | the client's picture API: experimental |

**Growing.** Others implement only `Guard` and `Body`; those gain only default methods. No enum and no record: a new constant can break a compiled `switch`, a new component a compiled record ([JLS 13.4.26–27](https://docs.oracle.com/javase/specs/jls/se21/html/jls-13.html)) [P]. New needs become a method, a `News` type or a substance. A true break becomes package `v2` beside `v1` over one core ([import rule](https://research.swtch.com/vgo-import)). Two checks hold it: a binary comparison in CI, and a small foreign mod compiled once against 1.0 and run on every release. "For ever" is per Minecraft version: the game renames its own types ([`ResourceLocation` to `Identifier`](https://neoforged.net/news/21.11release/)) [P]. Until 1.0 nothing is frozen and no outsider is invited.

## 3. Inside
```text
 mods: Incoming | Explosions | Fires | others          Minecraft: blocks, creatures, water
        | give                 ^ news                     | copies          ^ writes (level thread only)
        v                      |                          v                 |
   +-------------------------- LEDGER: kg, J, N·s, by place and cause --------------+
   |  FRONT          AIR              SOLID             MOTION          BURNING     |  background,
   |  one pass       net of bodies    strength,         rigid pieces    fuel, char, |  pure Java,
   |  per charge     each tick        support           (Jolt)          water       |  no Minecraft
   +--------------------------------------------------------------------------------+
        | deeds, tracks, air summary
        v
   client: fine flow on the card, light, sound        (never decides anything)
```
**One owner each.** Solids at rest: the block. Strain: Solid. Gas, smoke, heat in air: Air. What flies: Motion. Fuel and char: Burning. A part never reads another's inside; it posts transfers (*from, to, kg, J, N·s, cause*), reads the last step's state and writes the next. So threads cannot change the result, and the ledger's sum catches a part that makes matter.

**Why a ledger and not calls.** Today calls only go down, from explosions to destruction ([modules.md](../modules.md)) [P]. Real chains are loops: fire weakens a wall, it falls, pushes air, that feeds the fire [R]. Air is also counted by several laws: the blast's `Wave` and `Room`, the fire's `Rooms`, the client's flow [P]. So a blast clears a burning room of smoke only if somebody writes that pair.

**Air bodies.** Air that hangs together inside a cube of 8 blocks is one body; the faces between two are an opening. A changed block remakes one cube: no search for "rooms", no largest hall. In the open, cubes join to 16, 32, 64 m where air is even. A body also holds momentum, the height of its smoke and its oxygen. Calm air costs nothing.

**Many causes, one air.** Cost follows the disturbed volume, not the number of charges. The price is authorship: bodies and loads keep shares by cause. Shares are first summed by player or mod; the largest is always asked, and all over 5 % [G]. A cause that spares blocks adds no load to them; it does not shield them.

**Claims.** The front's list is asked before anything is written; with refusals the front runs once more with those blocks as walls, so nothing behind a claimed wall is hit through it. The write asks again. Claim mods that do not know us are asked by the game's explosion event, as today.

**Unloaded land** is never loaded for a consequence. Air meets it as open sky over estimated ground. A great deed is saved as the *deed*: a chunk that loads later meets the fronts it missed before anyone sees it. The nuke's ruins become an ordinary case.

**Threads.** Disturbed islands are jobs; islands that touch become one. Only the thread that ticks a level writes it. We say this and not "the server thread": [Folia](https://github.com/PaperMC/Folia) has no main thread, and expects basically no plugin to survive that [P].

**A weak machine** gives up, in order: detail of the picture; promptness (nearest to players first); size of air bodies far from players and openings. Never amounts, claims, authorship or what is saved. A late result differs only by what changed in the world meanwhile, and by far air. Memory is the only cap: past it deeds wait, and the log says so.

## 4. Laws
| Law | How others do it | Ours, and why no deeper |
|---|---|---|
| **Shock** | Measured curves (Kinney and Graham, in our `Shock`); gas dynamics on far finer cells | One pass outward over blocks from the measured curve; what breaks lets it on. Blocks cannot carry a peak (section 0). Not run in `Trial`: today's `Wave` is the precedent. |
| **Gas in rooms** | Safety codes count gas apart from shock and let it out as [through a nozzle](https://ndia.dtic.mil/wp-content/uploads/2018/intexpsafety/OswaldPaper.pdf) [P]; [CONTAM](https://nvlpubs.nist.gov/nistpubs/TechnicalNotes/NIST.TN.1887r1.pdf) joins well-mixed zones by orifices [P] | The net. The front hands over its energy less what it spent, once. |
| **Support** | [7 Days to Die](https://7daystodie.fandom.com/wiki/Max_Load): load against mass. Teardown lets a building hang [by one voxel](https://www.pcgamer.com/teardown-review/) [P] | Way to the ground, load on bonds, reach of a span: today's `Frame`. Elasticity needs joints and steel that blocks do not show [R]. |
| **Motion** | Rigid-body engines | Jolt, as now; [deterministic](https://jrouwe.github.io/JoltPhysics/) on conditions [P]. |
| **Fire** | [CFAST](https://pages.nist.gov/cfast/): two zones a room [P]; [FDS](https://nvlpubs.nist.gov/nistpubs/SpecialPublications/NIST.SP.1018e6.pdf): slow hot flow on a grid | Fuel and warmth by block; heat, smoke and used oxygen go to Air. A shut room smothers its fire, an opened door wakes it, and nobody wrote either [R]. |
| **Smoke** | Films and FDS solve the flow | Server: how much and how low. Client: today's flow on the card, fed by deeds and by the net's wind in openings. |
| **Creatures** | Wind and pulse on a body | Push by wind and impulse; one rule of harm, given as the game's damage, so armour and mods answer. |
| **Sound** | Pressure over distance | The front's peak and length at the ear, muffled by what it passed. |

"One system" means one ledger and one set of laws, not one cell size: far away the same front is asked once a chunk, not once a block.

## 5. How others broke their dependents
| What happened | What prevents it here |
|---|---|
| NeoForge 20.3 replaced capabilities, which mixed data with behaviour, [after years of use](https://neoforged.net/news/20.3capability-rework) [P] | doing, reading and hearing are apart from the first day |
| Factorio 2.0 replaced fluids whose flow depended on [length and build order](https://factorio.com/blog/post/fff-416) [P] | order never matters. **Place still does in the net**: trial 1 must end that |
| PhysX 3.4 [deprecated particles](https://docs.nvidia.com/gameworks/content/gameworkslibrary/physx/guide/Manual/MigrationTo34.html) for another library [P] | no solver is named in the API |
| [Hyrum's law](https://www.hyrumslaw.com/): with enough users, every behaviour is depended on | below |

The last is the real danger, because "like Redstone" invites machines built on exact outcomes. We promise *tendencies*: public scenes with bands ("a shut room bursts at the window first"), passed at every offset and turn. Numbers may move only inside them. Outcomes also vary slightly by seed from 1.0 on, so nobody can lean on one exact block [R].

## 6. Decisions most likely to be regretted
1. **A front plus a net, not one fine solver.** *Against:* section 0: gas out is off by up to five times by mere position, and energy can be counted twice at the seam. The solver is no rescue: half a second of one cave took it 21 s. *Trial:* give bodies momentum, or cut them at narrow places; ten rooms, caves and stairwells, each at 20 offsets and turns, against the solver at 0.5 m. Pass: pressure within 5 kPa, wind within half, gas out within 10 points, energy exact. *If it fails:* the server keeps pressure and venting, and gas is only a picture; the contract stays.
2. **Outcomes are not promised.** *Against:* a TNT door that fails once in twenty is a bug to its builder. *Trial:* door, smoke valve, blast cannon; 60 seeds each, two sets of numbers; no failure (which shows under 5 %).
3. **Only amounts, no "power 4, spare blocks".** *Against:* mods think in wishes, and some explosions are magic. *Trial:* on paper, all of Incoming's weapons and twelve foreign explosions as gifts. More than two that cannot be said: a new verb before 1.0.
4. **One air for all causes.** *Against:* authorship becomes a share. *Trial:* a claim edge with two owners, with 30 equal owners, and with a harmless fire beside a charge, under the claim mods our tests already run.
5. **Never an answer in the same tick.** *Against:* the game's explosion is instant, cannons time by it, and today a small charge is counted within its tick. *Trial:* our cannon tests with block loss 1, 3 and 10 ticks late; the game's own push of TNT and items stays. If they fail, small gifts resolve at the end of their tick, and the rule is changed **before** the freeze.
6. **A block is the smallest solid.** *Against:* a board and a metre of stone fill the same cube, and no half-broken wall exists. *Trial:* today's façade tests against photographs of real damage. Finer pieces would cost "vanilla blocks remain"; I would not trade it.

## 7. Is one engine right?
**Yes, as one core inside our mods; no, as a platform for others now.**

- *Against separate mods:* the wanted scenes are the loops between them; each pair needs glue, and pairs grow as the square [R].
- *Against what exists:* rigid bodies exist (Jolt; [Velthoric](https://modrinth.com/mod/velthoric) wraps it), craft exist (Sable, lent as `Body`). [ZAS³](https://github.com/west3436/zas-cubed/wiki) has rooms with pressure and oxygen on our game version. A short search found nothing joining gas, support and fire. Its licence, speed and code are unexamined: **read it before writing Air**.
- *Best case against one engine:* one fault breaks three mods, and general engines get built for users who never come. Hence a small contract, three real users first, and parts that switch off to vanilla behaviour.

**What would change my mind:** trial 3 finding many causes that amounts cannot say. Trial 1 failing would shrink the engine, not split it.

**Order of proof, before production code:** trials 3 and 5 (cheap, and they touch what is frozen), then 1, 4, 2, 6; then the core with one unplanned scene: a charge in a burning cellar under a claimed house.

## Still open
- The net's dependence on position; joining small bodies to neighbours was tried and does not cure it [P].
- How several fronts add at one wall, and when touching charges are one.
- The front on blocks, the hand-over to the net and the loops through the ledger were never run.
- `Trial` has no gravity, afterburning or heat lost to walls: hot smoke rising out of a cave is untested.
- Whether a chunk can meet missed fronts fast enough when a player flies into old ruins.
- The 5 % share and the 8 m cube are guesses. All costs are from one cloud machine, none from a server with players or from a card.
