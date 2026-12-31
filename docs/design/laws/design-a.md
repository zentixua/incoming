# The engine's foundation: independent design A

Marks: **P** proven (measured here, or a source opened and linked), **R** reasoned, **G** guess. Unmarked design sentences are R. Trials: `trial-a/`, plain Java, not mod code; `java Gas.java <part>`, `java Rooms.java <part>`; 4 cores at 2.8 GHz.

**Answer in one line:** freeze a very small language of kilograms, joules and newton-seconds; freeze no algorithm and no outcome.

## 1. Notions

| Scene nobody scripted | What it needs |
|---|---|
| TNT in a cave: gas and smoke leave by the mouth, a player there is thrown out | air with mass, pressure and motion; walls with openings |
| A closed room's fire dies; opening the door revives it | air as matter that fire uses up |
| A burning beam gives way, the floor falls through the one below | heat weakens; support; falling mass strikes by the same law |
| 1 TNT, 5000 TNT, a nuke | one law measured by the charge's own scale |
| A nuke over land nobody has loaded | an answer given later, when the land is there |
| A floating island stands for years, falls once cut | the engine judges a **change**, never what it finds |

Five nouns, three verbs.

| Notion | Without it |
|---|---|
| **Substance**: data: density, strength, stored J/kg, what it turns into | every mod's block needs code |
| **Deed**: matter, heat and push put at a place over a time | each weapon gets its own entry, then its own law |
| **Place**: world or moving craft, position | craft become a special case everywhere |
| **Cause**: event, mod, who answers for it | no claims, blame, or "only our strikes" after a restart |
| **Reading**: a value, its fineness, or "not known" | unloaded ground looks like air |
| **give** a deed / **read** a place / **watch** what happened | no cause / no use by gameplay / mods poll or hook our insides |

Pressure, fire, collapse, smoke and sound are not notions of the contract. They are results.

**The border test.** Say the idea in kilograms, metres, seconds, joules and a place, leaving out who, why and whether it is fair. If it is still whole and true for everyone, it is ours. If it needs a name, purpose, health, reward or taste, it belongs to the mod or Minecraft. So "gas pushes a body with 300 N·s" is ours; hearts, loot, guidance, blackout, radiation sickness are not. Water's flow, redstone and mob behaviour stay Minecraft's. A default harm table ships beside the engine and is replaceable.

## 2. Outer contract

```java
package ua.zentix.laws.v1;               // FROZEN; v2 would live beside it
public interface Laws {                  // implemented only by us
    static Laws of(ServerLevel level);
    Receipt give(Deed deed);             // any thread
    Reading read(Place at, double across);      // any thread; never waits, never loads; metres
    Watch watch(Key<Fact> kind, Consumer<List<Fact>> to); // server thread, after the write
    boolean knows(Key<?> key);
}
public interface Deed {
    static Builder by(Cause cause, Place at);
    interface Builder {
        Builder matter(Key<Substance> what, double kg);
        Builder moving(double x, double y, double z);     // m/s
        Builder heat(double joules);
        Builder push(double x, double y, double z);       // N·s
        Builder lit();                                    // its stored energy starts to come out
        Builder within(double metres);
        Builder during(double seconds);
        <T> Builder with(Key<T> key, T value);            // unknown: ignored
        <T> Builder must(Key<T> key, T value);            // unknown: deed refused
        Deed build();
    }
}
public interface Receipt { UUID id(); Key<State> state(); Reading spent(); void end(); }
public interface Reading {
    int NONE = 0, COARSE = 1, FULL = 2;
    int known(); double cell(); long tick();              // metres; game tick
    double get(Key<Quantity> what);                       // SI; NaN if not known
}
public interface Fact { Key<Fact> kind(); Cause cause(); Place at(); double get(Key<Quantity> what); <T> Optional<T> more(Key<T> key); }
public interface Guard { boolean may(Cause cause, ServerLevel level, List<BlockPos> blocks); } // server thread, before the write
```

First quantities: overpressure Pa, wind m/s by axis, temperature K, each substance kg/m³. First facts: block changed, body exposed (peak Pa, Pa·s, J/m², smoke), blow, deed ended.

**Order.** Deeds given before the end of tick N are sorted by event and sequence, never by thread; laws run over the world as tick N left it; writes come in N+1 *or later*; watchers hear after the write. A guard may refuse; a watcher may not. A watcher's own deed waits for the next boundary, so there is no recursion.

| Frozen for ever | Open, and said so in the documentation |
|---|---|
| the three verbs, SI, one block = one metre | which block breaks, exact tick, looks |
| "not known" is never "empty" | solvers, cell sizes, number of threads |
| nothing happens until a deed is given | new keys, facts, optional methods |
| a deed's mass and energy are accounted for, losses named | default numbers of a substance |
| callbacks on the server thread, after the write | packets, save internals |

**Extension.** Only by a new key, or a default method on interfaces we alone implement. No public records: adding a component may break compiled callers, whereas adding an interface method does not break linking ([Java specification, 13.4.27 and 13.5](https://docs.oracle.com/javase/specs/jls/se21/html/jls-13.html), **P**). No public enums. `with`/`must` separate decoration from meaning. Two installed copies: the loader keeps the newest, so it must serve every older caller; a jar compiled against the first `v1` runs in CI for ever.

**Saved.** State in physical units, never a solver's arrays: by chunk, heat, strain, burnt share and water of touched blocks, pieces in flight, air still unlike its surroundings; by world, unfinished deeds, causes, and *debts* (below). Solver caches carry a version and may be thrown away. Unknown keys are written back untouched, as [protobuf does](https://protobuf.dev/programming-guides/proto3/) (**P**). Shocks last seconds and are finished on stop.

**Network.** Deeds, block changes, piece tracks, and coarse air near a player; never cells or voxels. A late joiner gets state, not history: Teardown replays queued destruction commands and has to [disable joining after many changes](https://80.lv/articles/teardown-developer-breaks-down-multiplayer-and-voxel-destruction-tech) (**P**). Packets are private; both sides need the same library major version.

## 3. Inside

```text
 mods ── give ──► DEEDS ──► SHOCK ── load ──► SOLIDS ── mass, speed ──► BODIES
                    │         │ what is left     ▲  ▲                     │
                    │         ▼                  │  └──── blows, rest ────┘
                    └──────► AIR ◄── gas, heat ─ BURNING ◄─ fuel, heat ── SOLIDS
                              │ pressure, wind, heat ──► solids, bodies, creatures
   all changes ─► LEDGER ─► guards ─► the one block writer ─► watchers, clients
   client: picture and sound, made from what was told; it decides nothing
```

| Part | Owns alone |
|---|---|
| Shock | running fronts; gone in seconds |
| Air | gas by substance, momentum, energy, by chamber |
| Solids | strain, heat, moisture beside Minecraft's blocks; what holds what |
| Bodies | pieces in flight |
| Burning | nothing: a rule from (fuel, air, heat) to (gas, heat) |
| Ledger | pending changes, causes, debts |

**Passing on.** Parts never write each other's state. They hand over *transfers* (kg, J, N·s, cause), taken from one owner and added to another. That is what allows any solver to be replaced later. Partitioned solvers work so: [preCICE](https://arxiv.org/abs/2109.14470) maps extensive quantities so that sums stay equal (**P**, by its documentation as quoted in search; paper not read in full).

**Chambers.** A chamber is the connected air inside a cube of blocks; chambers meet by the open area counted from the blocks. A thin wall inside a cube still separates two rooms. Result (**P**, `Rooms.java`; 19.2 kg in a 12×6×12 cave with a 3×3 passage, two seconds):

| Cube | Chambers | Computing | Gas out at 0.5 s | Passage wind | Smoke out at 2 s |
|---|---|---|---|---|---|
| 1 | 13,698 | 12.9 s | 198 kg | 59 m/s | 4.1 kg |
| 2 | 1,728 | 1.8 s | 155 kg | 45 m/s | 6.2 kg |
| 4 | 244 | 0.40 s | 124 kg | 40 m/s | 9.8 kg |
| 8 | 30 | 0.09 s | 28 kg | 3 m/s | 17.2 kg |

A closed house let nothing through at any size. So: 2 by people and openings, 4 elsewhere, never 8 for rooms. The scene does come from the law; the error is large (a third of the gas at 4, smoke mixes too soon), and cube 1 is itself a first-order result, not truth.

**Threads.** Snapshots after a tick, laws on workers reading old state and writing new, results joined in a fixed order: the thread count cannot change the result. Each write names the block it expects; if another stands there the write is dropped and its part looks again. Air passes a wall only after the world has let the block go.

**Claims.** Asked before a write, through the ordinary explosion event and `Guard`. A refused block is an unbreakable wall to every law, so protection never leaks gas.

**Unloaded ground.** Never loaded for an answer. The ledger keeps a debt: the deed, its shock by formula, and which chunks have answered (about 38 kB for a 5 km circle: 307,000 chunks, one bit each). A chunk pays when it is loaded anyway, before players see it. A building across the edge treats unseen parts as standing and is looked at again. Promised: the same law, not the same rubble.

**Weak machine, in order given up:** picture fineness on the client; chambers 2→4 away from players; lateness (a fall ends later). Never: accounting, claims, harm to players, order of deeds. No cap on size or count of events: a queue grows, and its length is shown.

## 4. Laws and fidelity

| Law | How others do it | Ours | Why no deeper |
|---|---|---|---|
| Shock | tables scaled by the cube root of the charge: Kinney–Graham, already `base/api/Shock` | the table for strength; the front finds its way over cells sized by charge | a grid loses the peak: at 0.2 scaled cells it gives 0.20 of the table, at 0.13, 0.25; along one radius 0.005 gives 0.70–0.86 (**P**, `Gas.java grid`, `radial`) |
| Size | same scaling | cells grow with the cube root, chambers and blocks do not | 19 kg, 96 t and 15 kt took the same 276 steps with the same ratios (**P**, `size`) |
| Confined gas | conserved mass, momentum, energy | chambers | above; conservation to 1e-13 in a sealed room (**P**, `sealed`) |
| Long steps for gas | implicit pressure, [Kwatra et al. 2009](https://doi.org/10.1016/j.jcp.2009.02.027) (abstract not opened) | not now | our crude version doubled the wind (144 against 66 m/s) and saved nothing worth having (**P**, `cave`; says little about the authors') |
| Support | masonry: forces at all block interfaces, compression only, [Whiting 2009](https://people.csail.mit.edu/ewhiting/resources/pubs/WhitingOchsendorfDurand-09.pdf); [Teardown's review](https://www.pcgamer.com/teardown-review/): buildings held by one voxel | load along bonds plus how far a block may reach from its hold, comparing before and after | a block stands for a 4 cm board or a 25 cm wall: exact stress of a wrong shape is false precision |
| Falls | rigid bodies | the existing physics library | physics, not support, is the cost: 809 of 1099 ms in a nine-storey fall (**P**, `probe/destruction-law`, `Bench … 1`) |
| Fire | rooms of two gas layers, [NIST CFAST](https://nvlpubs.nist.gov/nistpubs/TechnicalNotes/NIST.TN.1889v1.pdf) (**P**); games: [cells that wear neighbours down](https://symmetricaldatasecurity.blogspot.com/2020/12/far-cry-how-fire-burns-and-spreads.html) | heat balance by block; fuel burns only with air; each chamber keeps the height of its smoke | flame chemistry is not seen at a metre |
| Smoke's look | [solved flow, small whirls added](https://www.graphics.stanford.edu/papers/smoke/) | client's fine flow, fed by the server's chambers | server cells would cost most and show least |
| Sound | wave by distance | the shock's pressure at the ear; blows by lost energy | — |

**No double counting:** a wall gets the shock's impulse, then the gas pressure; energy the front carried away is subtracted before the rest goes to air.

**The nuke** is the same path: a lit substance with a large J/kg. Its light and heat pulse is a transfer by sight line. Fallout is dust with its own substance; radiation's meaning is the mod's. Presentation such as the agreed dust wave lives in the client and is marked.

## 5. How others broke their users

| What happened | What prevents it here |
|---|---|
| Paper stopped renaming the server's package: [reading the version from it ended](https://docs.papermc.io/paper/dev/internals/) (**P**) | insides in a closed package, checked at build; `knows()` instead of version parsing |
| Valkyrien Skies 2.4: ["ALL VS Addons will need to update"](https://modrinth.com/mod/valkyrien-skies/version/1.20.1-forge-2.4.4) (**P**) | v1 stays; v2 beside it, v1 becomes an adapter |
| Create [reworked its recipe class in a patch, 6.0.6](https://github.com/Creators-of-Create/Create/blob/mc1.21.1/dev/changelog.md) (**P**) | nobody extends our classes; data and three verbs only |
| Starlight and Phosphor both replaced the light engine and [cannot be combined](https://modrinth.com/mod/starlight) (**P**) | the engine replaces nothing; taking over vanilla explosions is a separate mod's act |
| Vulkan structures without an extension slot [had to be replaced](https://docs.vulkan.org/guide/latest/extensions/cleanup.html) (**P**) | keys on every deed, reading and fact from day one |
| [Hyrum's law](https://www.hyrumslaw.com/): every visible behaviour gets relied upon | a development switch varies order, delay and cell size, so dependence on them fails early |

**Before freezing:** Incoming, Explosions and Fires must use only `v1`, and one small mod by someone who has not read our insides must be written against it. Until then `v1` is marked experimental and offered to nobody.

## 6. Decisions most likely to be regretted

| Decision | Best argument against | Cheapest trial; what would change our mind |
|---|---|---|
| 1. Gas in chambers on the server | 0.40 s of four threads for one cave at 4 blocks: thirty at once are far behind | tuned chambers, 30 caves on 2 threads. Behind the clock by over 1 s: chambers whole rooms wide, joined by an orifice law |
| 2. Shock by table, gas by chambers | the seam: two models may push twice, or a bent tunnel may satisfy neither | five shapes (room, bend, stairs, two rooms, shaft) against a fine grid. Impulse on walls off by over 2×: finer cells for small confined charges |
| 3. Outcomes not promised | authors of cannons and quarries want exact holes | the outside author's trial mod, above. If it needs outcomes: a separate "dry run" query, never a promise |
| 4. Judging change, not state | a badly built tower that nothing touched never falls; some will call it a bug | ten known builds, one block mined from each. Whole houses falling, or cut ones hanging: change the law, not the principle |
| 5. Debts for unloaded ground | a player arrives and waits while a ruined city is worked out; neighbours paid at different times may not match | 500 chunks of city paid while flying in. Over 50 ms a tick or visible seams: work ahead along the player's way |

A sixth, about ourselves: **freezing after three uses of our own.** Against: all three think alike. The outside mod is the trial; if it needs a fourth verb, we freeze later.

A large look at support is also slow today: 143,000 blocks took 1.2 s in one call (**P**, `LookBench QUARTER -tnt`), so "or later" in the contract is a need, not caution.

## 7. Is one engine right?

**Yes: one contract and one ledger, with replaceable parts; not one solver.** Separate mods fail in the scenes of section 1: each crosses three parts, and two mods would each own the same wall. They would need a shared language anyway, and that language is this contract. One solver for everything fails by numbers: the grid that carries gas loses the shock.

Something ready? A physics library for bodies: yes, already used. Industrial flow or structure codes: wrong scale of time and shape. Another mod's engine: none found covering air, fire and support together, though the search was short (**G**).

Keep today's jars and laws where they pass; what is missing is air on the server, one form of deed, transfers and debts. The strongest reason to stop would be trial 1 failing in both forms: then confined gas becomes a rule for rooms, and the contract does not change. That is the point of freezing the language alone.

## Still open

- Real cost of chambers in a raid, and of waking and sleeping them. Smoke mixes too fast at 4 blocks.
- How many joules a front keeps after three bends.
- Push on players feels right only when played.
- Doors, pistons and moving craft as changing openings: designed for, not tried.
