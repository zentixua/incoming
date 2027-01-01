# The engine's foundation: independent design A

**P** proven: measured here, or a source opened. **R** reasoned; unmarked design sentences are R. **G** guess. A link without **P** was seen only as a search excerpt. Trials: `trial-a/`, plain Java beside the mod: `java Gas.java <part>`, `java Rooms.java <part>`; 4 cores, 2.8 GHz.

**In one line:** freeze a small language of kilograms, joules and newton-seconds; freeze no algorithm and no outcome.

## 1. Notions

| Scene nobody scripted | What it needs |
|---|---|
| TNT in a cave: gas leaves by the mouth and throws a player out | air with mass, pressure, motion; openings |
| A closed room's fire dies; an opened door revives it | air as matter that fire uses up |
| A burnt beam gives way, the floor breaks the one below | heat weakens; support; falling mass strikes by the same law |
| 1 TNT, 5000 TNT, a nuke | strength measured by the charge's own scale |
| A nuke over ground nobody loaded | an answer given later |
| A floating island stands for years, falls when a blast cuts it | the engine judges a **change**, never what it finds |

Five nouns, three verbs:

| Notion | Without it |
|---|---|
| **Substance**: data (density, strength, stored J/kg, what it becomes) | each block needs code |
| **Deed**: matter, heat or push put at a place, or blocks taken | each weapon gets its own entry, then its own law |
| **Place**: position in the world or on a moving craft | craft are a special case everywhere |
| **Cause**: event, mod, who answers, what it may do | no claims or blame; one mod changes another's events |
| **Reading**: value, fineness, or "not known" | unloaded ground looks like air |
| **give**, **read**, **watch** | no cause; no use by gameplay; mods hook our insides |

Pressure, collapse, fire, smoke and sound are results, not notions.

**Border test.** Say the idea in kilograms, metres, seconds, joules and a place, without who, why or fair. Still whole, and true for everyone: ours. If it needs a name, purpose, health, reward or taste: the mod's or Minecraft's. "Gas pushes a body with 300 N·s" is ours; hearts, loot, guidance, blackout and radiation sickness are not. Water's flow, redstone and mobs stay Minecraft's. A replaceable table of harm ships beside the engine.

## 2. Outer contract

```java
package ua.zentix.laws.v1;                        // to be FROZEN; v2 would live beside it
public interface Laws {                           // implemented only by us
    static Laws of(Level level);                  // on a client: read, watch, knows only
    Running give(Deed deed);                      // any thread
    Optional<Running> running(UUID id);           // also after a restart
    Reading read(Place at, double metresAcross);  // any thread; never waits, never loads
    AutoCloseable watch(Key<Fact> kind, Consumer<List<Fact>> to); // main thread, after the write
    AutoCloseable guard(Guard guard);
    boolean knows(Key<?> key);
}
public interface Key<T> { ResourceLocation id(); static <T> Key<T> of(ResourceLocation id, Codec<T> codec); }
public interface Place { ResourceKey<Level> level(); Optional<UUID> craft(); double x(); double y(); double z(); }
public interface Cause { UUID event(); ResourceLocation mod(); Optional<UUID> player(); <T> Optional<T> may(Key<T> what); }
public interface Deed {
    static Builder by(Cause cause, Place at);
    interface Builder {
        Builder matter(Key<Substance> what, double kg);  // below 0: takes at most what is there
        Builder heat(double joules);                     // the same
        Builder moving(double x, double y, double z);    // m/s
        Builder push(double x, double y, double z);      // N·s
        Builder lit();                                   // its stored energy comes out
        Builder taken(List<BlockPos> blocks);            // these blocks lose their hold
        Builder within(double metres);
        Builder during(double seconds);                  // infinite: until end()
        <T> Builder with(Key<T> key, T value);           // unknown: ignored
        <T> Builder must(Key<T> key, T value);           // unknown: deed refused
        Deed build();
    }
}
public interface Running { UUID id(); Key<State> state(); Reading spent(); void change(Deed rest); void end(); }
public interface Reading {
    int NONE = 0, COARSE = 1, FULL = 2;
    int known(); double cell(); long tick();             // metres; game tick
    double get(Key<Quantity> what);                      // SI; NaN: not known
}
public interface Fact { Key<Fact> kind(); Cause cause(); Place at(); double get(Key<Quantity> what); <T> Optional<T> more(Key<T> key); }
public interface Guard { Collection<Place> allowed(Proposal what); }  // server thread, before the write
public interface Proposal { Key<Fact> kind(); Cause cause(); List<Place> places(); <T> Optional<T> more(Key<T> key); }
```

First quantities: overpressure Pa, wind m/s by axis, temperature K, each substance kg/m³. First facts: block changed, body exposed (Pa, Pa·s, J/m², smoke), blow, deed ended. Permissions (`may`): break, burn, fall, harm; one that is missing follows the world's rule. A steady engine on a craft is one deed, changed as it turns; a smoke cleaner takes matter; a damage preview would be a `must` key, no fourth verb.

**Order.** Deeds given before the end of tick N are taken in the order (event, given); between threads that order is the caller's to make. Laws run over the world as tick N left it. Writes come in N+1 *or later*, watchers after them. A guard may refuse, a watcher may not; what a watcher gives waits for the next boundary, so nothing recurses.

| Frozen for ever, once frozen | Open, and documented as open |
|---|---|
| the verbs, SI, one block = one metre | which block breaks, exact tick, looks |
| "not known" is never "empty" | solvers, cells, threads |
| without a deed **no event starts**; block changes only update what already runs | default numbers of a substance |
| mass and energy are accounted for, losses named (a crash excepted) | new keys, facts, methods |
| callbacks on the main thread, after the write | packets, save internals |

So a mined pillar counts only if some mod gives it as `taken`; vanilla building stays vanilla.

**Extension:** by a key, or a method on interfaces only we implement (not `Guard`). No public records: a new component may break compiled callers; a new interface method does not break linking ([Java specification 13](https://docs.oracle.com/javase/specs/jls/se21/html/jls-13.html), **P**). No public enums. The loader keeps the newest of several copies, so it must serve all older callers: a jar compiled against the first `v1` runs in CI for ever.

**Saved:** state in physical units, never a solver's arrays. By chunk: heat, strain, burnt share and moisture of touched blocks, flying pieces, disturbed air. By world: running deeds, causes, debts. A transfer across a chunk border has an id saved on both sides and matched at load. Unknown keys are written back, as [protobuf does](https://protobuf.dev/programming-guides/proto3/) (**P**). Shocks are finished on stop.

**Network:** deeds, block changes, tracks of pieces, coarse air near a player. A late joiner gets state, not history: Teardown replays commands and must [close joining after many changes](https://80.lv/articles/teardown-developer-breaks-down-multiplayer-and-voxel-destruction-tech) (**P**). Packets are private; both sides need the same major version.

## 3. Inside

```text
 mods ── give ──► DEEDS ──► SHOCK ── load ──► SOLIDS ── mass, speed ──► BODIES
                    │         │ what is left     ▲  ▲                     │
                    │         ▼                  │  └──── blows, rest ────┘
                    └──────► AIR ◄── gas, heat ─ BURNING ◄─ fuel, heat ── SOLIDS
                              └── pressure, wind, heat ──► solids, bodies, creatures
   all changes ─► LEDGER ─► guards ─► the one block writer ─► watchers, clients
   client: picture and sound out of what it was told; it decides nothing
```

Each part alone owns its state. Shock: running fronts. Air: gas mass by substance, momentum, energy. Solids: strain, heat, moisture, what holds what. Bodies: flying pieces. Burning: nothing, it is a rule. Ledger: pending changes, causes, debts. Parts hand over *transfers* (kg, J, N·s, cause), taken from one owner and added to another, so any solver can be replaced.

**Air lives in chambers.** A chamber is the connected air inside a cube of blocks; chambers meet by the open area counted from blocks, so a thin wall inside a cube still parts two rooms. **P** (`Rooms.java cave`, `narrow`: 19.2 kg, all its energy given to gas; passage 3×3, then 1×2):

| Cube | Chambers | 2 s take | Gas out by 0.5 s | Push in passage | Smoke out by 2 s |
|---|---|---|---|---|---|
| 1 | 13,698 | 13.6 s | 198; 51 kg | 498; 1333 Pa·s | 4.1; 2.2 kg |
| 2 | 1,728 | 1.7 s | 155; 43 | 359; 1119 | 6.2; 2.5 |
| 4 | 248 | 0.50 s | 124; 36 | 321; 1084 | 9.8; 3.7 |
| 8 | 41 | 0.23 s | 96; 29 | 287; 1000 | 13.0; 5.2 |

A closed house leaked nothing at any size. The scene comes out of the law, and coarser cubes degrade evenly: less gas, smoke mixed too soon. Cube 1 is itself first order, not truth. A small chamber that joins two others must never be merged: my first version did, and small tunnels vanished.

**Price (P, `many`):** thirty such caves on two threads take 4.1 s for 2 s of play at cube 4, 69 s at cube 2. So 4 is the rule, 8 under load, 2 only for a lone event beside players.

**Threads.** Snapshot after a tick; workers read old state and write new; parts are joined in a fixed order. Promise: same snapshot and deeds, same result of that job, on any number of threads. Not the same history: a slow machine finishes later. Each write names the block it expects; if another stands there, its part looks again.

**Claims.** The ordinary explosion event and guards are asked before a write. Air passes a wall only after the block is gone. The front must ask about its first breaches before it goes on behind them; a refused block is solid to every law.

**Unloaded ground** is never loaded for an answer. The ledger keeps a debt: the deed, its shock by formula, and one bit per chunk (38 kB for a 5 km circle). A chunk is *owed* until its neighbours are ready, then paid within the budget; until then `read` says "not known", and players may see it change. Buildings are judged when whole, or with unseen parts standing. Air at the edge of loaded ground meets open sky, the loss named. Promised: the same law, not the same rubble.

**Weak machine gives up, in order:** fineness of picture; chambers 4→8; lateness. Never accounting, claims, or harm to players. No cap on events: the queue grows and is shown.

## 4. Laws and fidelity

| Law | Others | Ours | Why no deeper |
|---|---|---|---|
| Shock | tables by the cube root of the charge: Kinney–Graham, today's `base/api/Shock` | table for strength; a front finds its way round blocks | a grid loses the peak: 0.20 of the table at 0.2 scaled cells, 0.25 at 0.13; along one radius 0.70–0.86 at 0.005 (**P**, first order: `grid`, `radial`) |
| Size | same | front's cells grow with the cube root in the open, stay blocks near buildings | same 276 steps for 19 kg, 96 t, 15 kt (**P** for empty ground only: it follows from scaling; `size`) |
| Confined gas | conserved mass, momentum, energy | chambers | conserved to 1e-13 (**P**, `sealed`) |
| Longer steps for gas | implicit pressure, [2009](https://doi.org/10.1016/j.jcp.2009.02.027) (not read) | not now | our crude try doubled the wind and saved little (**P** of our try only, `Gas.java cave`) |
| Support | forces at all interfaces: [Whiting 2009](https://people.csail.mit.edu/ewhiting/resources/pubs/WhitingOchsendorfDurand-09.pdf); none: [Teardown](https://www.pcgamer.com/teardown-review/), houses held by one voxel | load on bonds and reach from a hold, before against after | a block stands for a 4 cm board or a 25 cm wall: exact stress of a wrong shape is false precision |
| Falls | rigid bodies | today's physics library | it exists |
| Fire | two gas layers a room: [NIST CFAST](https://nvlpubs.nist.gov/nistpubs/TechnicalNotes/NIST.TN.1889v1.pdf) (**P**); Far Cry: [cells wear neighbours down](https://symmetricaldatasecurity.blogspot.com/2020/12/far-cry-how-fire-burns-and-spreads.html) | heat balance by block; burns only with air; a chamber keeps its smoke's height | flame chemistry is not seen at a metre |
| Smoke's look | [solved flow, small whirls added](https://www.graphics.stanford.edu/papers/smoke/) | fine flow on the client, fed by the server's chambers | cost where nobody sees it |
| Sound | wave by distance | shock at the ear; blows by lost energy | — |

**One energy account per deed:** front + gas + broken blocks + light = what was given. A wall gets the front's impulse, then gas pressure from the remainder. How much a front keeps after bends is **G**.

**The nuke** takes the same path: a lit substance with a huge J/kg, its light a transfer by sight line, fallout a dust. What radiation means is the mod's. An agreed presentation, such as the dust wave, stays in the client.

**Cost of solids (P,** `probe/destruction-law`**):** one nine-storey fall: physics 809 of 1099 ms. A block of 143,000: the support look 1.2 s cold, nearly all the cost. Hence "or later" in the contract.

## 5. How others broke their users

| What happened | What prevents it here |
|---|---|
| Paper stopped versioning a package name; [reading the version from it ended](https://docs.papermc.io/paper/dev/internals/) (**P**) | closed insides, checked at build; `knows()` |
| Valkyrien Skies 2.4: ["ALL VS Addons will need to update"](https://modrinth.com/mod/valkyrien-skies/version/1.20.1-forge-2.4.4) (**P**) | v1 stays as an adapter over v2 |
| Create [reworked a recipe class in 6.0.6](https://github.com/Creators-of-Create/Create/blob/mc1.21.1/dev/changelog.md) (**P**) | nobody extends our classes |
| Starlight and Phosphor both replaced the light engine: [incompatible](https://modrinth.com/mod/starlight) (search excerpt) | the engine replaces nothing; taking over vanilla explosions is the Explosions mod's act |
| Some Vulkan structures had [no slot for extensions](https://docs.vulkan.org/guide/latest/extensions/cleanup.html) (search excerpt) | keys everywhere from day one |
| [Hyrum's law](https://www.hyrumslaw.com/): all visible behaviour gets relied upon (**P**) | a development switch varies order, delay and cubes |

**Before freezing:** our three mods use only `v1`, and someone who has not read our insides writes a small mod against it. Until then it is experimental and offered to nobody.

## 6. Decisions most likely to be regretted

| Decision | Best argument against | Cheapest trial; what changes our mind |
|---|---|---|
| Gas in chambers on the server | untuned, thirty caves run at half speed | tune, repeat `many`: still behind the clock at cube 4 → whole rooms joined by an orifice law |
| Shock by table, gas by chambers | the seam may push twice | room, bend, stairs, shaft, a house beside 96 t, against a fine grid: impulse off by over 2× → finer cells for small confined charges |
| Outcomes not promised | makers of cannons and quarries want exact holes | the outside mod: needs outcomes → a preview key, never a promise |
| Judging change, not state | a badly built tower never falls | one block `taken` from ten known builds: whole houses fall, or cut ones hang → change the law |
| Debts | a player flies into a city before it is paid | 500 city chunks on a flight path: over 50 ms a tick or visible seams → pay ahead of the player |
| Freezing after our own three uses | we all think alike | the outside mod again: a fourth verb needed → freeze later |

## 7. Is one engine right?

**Yes: one contract and one ledger with replaceable parts, not one solver.** Separate mods would each own the same wall and need a shared language anyway; this is it. One solver fails by numbers: the grid that carries gas loses the shock. Ready-made: a physics library, yes. Industrial codes: wrong scale. Another mod covering air, fire and support: none known, barely searched (**G**).

Today's laws stay where they pass. Missing: air on the server, one form of deed, transfers, debts. If chambers fail, a rule for rooms replaces them and the contract stands: that is why only the language is frozen.

## Still open

Cost of chambers in a raid with waking and sleep; the front's energy after bends; asking guards mid-front without a stall; doors, pistons and craft as moving openings; far-terrain mods showing unpaid ground; whether the push on a player feels right.
