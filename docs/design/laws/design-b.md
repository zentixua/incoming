# The engine's foundation: design b

**P** proven (measured here, or a linked source), **R** reasoned, **G** guess. Trials, in `design-b-trials/`: `java Gas.java`, `sh grow.sh`, `javac -d /tmp/x Contract.java`.

A mod *releases* matter, heat and push at a place, in the name of an *act*; the engine works out what follows and says what it changed. That is the whole contract. Behind it stand several solvers that trade only kilograms, joules and newton-seconds through one account, so each can be replaced alone. We freeze meanings, units, saved records and bands of behaviour; never exact numbers, solvers or packets.

## 1. Notions

| Noun | Without it |
|---|---|
| **Substance**: heat content, gas yield, what it burns to; data | every new gas, fuel or explosive needs code |
| **Material**: what a block is made of, in SI units; data | other mods' blocks behave by accident |
| **Release**: kg, J and N·s at a place, over a time | each weapon needs its own entry |
| **Act**: who and what is behind it, what it may do | no claims, blame or "only ours" |
| **Reading**: what is there now | windmills and gas masks copy our insides |
| **Change**: what became of blocks and bodies | nobody can answer, log or refuse |

Verbs: *release, touch* (I moved blocks myself), *end, read, foresee, refuse, hear*.

Explosion, fire and collapse are not nouns but what a release looks like. **P** (trend only): the same 209 MJ in one hall gives its wall 104 kPa at once, 51 over 0.03 s, 21 over 0.3 s.

**Not the engine's.** Can the idea be said in kilograms, joules, newton-seconds or strength at a place? Is the answer the same whoever caused it? Is it free of a wish about how it should end? Three yeses: engine. Otherwise a mod's or Minecraft's: fuses, flight, blackout, radiation sickness, "TNT is weaker here". Fallout dust is ours, its dose is not.

## 2. The outer contract

```java
public interface Laws {                                   // the engine implements all of these, nobody else
    static Laws of(ServerLevel world);
    void release(Act by, Release what);                   // any thread; joins the next intake (end of a tick)
    void touched(Act by, BoundingBox where);              // owner thread; support is judged again
    void end(UUID act);                                   // sources stop, the act closes, what followed stays
    Reading read(Vec3 at);                                // any thread; the last finished step, so never this tick's release
    CompletableFuture<Forecast> foresee(Act by, Release what); // background, changes nothing  [NOT FROZEN]
}
public interface Release {                                // immutable: every call returns a new one
    static Release at(Vec3 middle);                       // blocks = metres
    Release within(double metres);  Release over(double seconds);   // game seconds; 0: at once
    Release put(ResourceLocation substance, double kg);   // amounts are totals over the time
    Release heat(double joules);                          // carried by matter; below 0 it cools
    Release glow(double joules);                          // radiant, stopped by walls
    Release push(Vec3 newtonSeconds);
    Release as(String name);                              // replaces the act's running source of that name: a moving flame
}
public interface Act {                                    // immutable
    static Act of(ResourceLocation mod);
    Act player(UUID who);  Act kind(EntityType<?> what);  Act body(UUID carrier);  // the carrier is not hurt
    Act damage(ResourceKey<DamageType> as);  Act limit(Limit what, boolean allowed);
    Act lasting();                                        // open until end(); else closed after its first intake
    UUID id();
}
public interface Reading { <T> Optional<T> get(Quantity<T> what); long tick(); }   // empty: not known
// PRESSURE Pa over still air, WIND m/s, HEAT K, LOAD share of strength, of(substance) kg/m³
```

**What comes back:** events on the owner thread (today the server's).

- `Told(act, stage)`: `REFUSED`, or `STARTED`, `PASSED` (the front's last block has left), `SETTLED` (closed, and all on ready ground is at rest), `PAID` (no debt left, perhaps a year later). `WAITING`: its place is not in memory. Each once, also after a restart.
- `May(act, places)`, before blocks change, per chunk and tick; `keep(place)` refuses.
- `Changed(act, places, late)`, after; `late` marks a debt, the only change that may follow `SETTLED`.
- `Felt(act, body, readings)`, before a push or harm; `spare()` refuses. Push and harm go through the game's own damage.

A `Place` has a world position, the block's stored position and, on a moving craft, the craft: craft store their blocks far away, and a claim must be asked where the craft *is*. There are no callbacks: a lambda cannot be saved, an act's id can.

**Data:** density kg/m³, thickness m, tension and compression Pa, fuel J, ignition K, what it leaves. Facts, never results such as "blast resistance". A block without an entry gets a guess.

**Growth, P** (`grow.sh`): an old mod dies if a record it makes gains a field, an enum or sealed type it switches over gains a case, or an interface it implements gains a method. It lives if an interface only we implement gains one. So: no public records, enums, sealed types or listener interfaces; new things arrive as ids. Today's `Detonation`, `Heat` and `Consequences` are each of a kind that breaks. A new `Limit` names its parent and inherits the answer, so an old "breaks nothing" stays true.

**Fit, P** that it can be said (`Contract.java`, the game's types are stand-ins): boiler, mine gas and lamp, meteor, dragon breath, frost grenade, fan, bucket, miner's pillar, missile with fuel, windmill, gas mask, protected town, insurance, planning tool.

| | Frozen | Not |
|---|---|---|
| **For ever** | meanings, units, ids, order of events, saved records stay readable, bands of behaviour | numbers, ticks, which block breaks |
| **Within one Minecraft version** | Java signatures, grown by addition | all outside package `api` |
| **Never** | | packets, solvers, threads, cells, pictures |

Java names cannot be promised for ten years: Minecraft itself renamed `ResourceLocation` in [1.21.11](https://docs.neoforged.net/primer/docs/1.21.11) (**P**). A mod is rebuilt then; it must never need *rethinking*.

**Bands.** People depend on what a system does, whatever it promises ([Hyrum's law](https://www.hyrumslaw.com/)). We publish some thirty scenes with ranges ("a brick house without one wall stands"); CI holds every version to them, waiting for the solvers so that load cannot decide. Leaving a band is a major version.

**Saved:** vanilla blocks, and records `{type, v, data}`: fire, char, cracks, moving pieces with the state their fall is judged by, open acts, refusals, sources, debts. Unknown types are kept and written back; CI opens a world of every release. Air is not saved. No blocks or items of ours: without the mod NeoForge skips unknown attachments ([source](https://github.com/neoforged/NeoForge/blob/1.21.1/src/main/java/net/neoforged/neoforge/attachment/AttachmentHolder.java), **P**) and the world opens.

**Network:** private; both sides need the same major version. Recorded replays hold our packets, so a replay too is promised only within one.

## 3. Inside

```text
 mods ── release, touch ──► INTAKE (numbered) ──► one still picture of the blocks
                                                   │ background threads
        ┌──────────────────┬───────────────────────┼─────────────────┐
      WAVE                AIR                    HEAT            STRUCTURE
  milliseconds, a law   seconds, cells     minutes, per block   support, pieces
        └──────────────────┴──────────┬────────────┴─────────────────┘
                       THE ACCOUNT: kg, J, N·s by act and place
                                      │ "this block, if still X, becomes Y"
                  May ◄── ONE WRITER (owner thread) ──► Changed, Felt, Told
                                      │ causes and coarse state
                             CLIENT: smoke, light, sound; nothing returns
```

**Ownership.** The game owns blocks; *wave* fronts under way; *air* pressure, warmth and matter afloat; *heat* warmth and fuel in blocks; *structure* cracks, loads, pieces. A part reads another's last finished step and never writes its state: it posts an amount, taken from one owner and given to the next. What leaves goes to a named loss; a test fails when the sum does not close. Separately built climate models are joined this way ([CESM](https://www2.cesm.ucar.edu/models/cesm1.2/cpl7), **P** there, **R** here).

**A tick:** collect, picture, solve beside the tick, propose, ask, write, tell. Proposals commit by intake number, not by arrival; one whose block has changed is asked anew. All releases of an intake see the same world, so a salvo has no order. Nobody waits for a solver. We say "owner thread" because [Folia](https://docs.papermc.io/paper/dev/folia-support/) removed the main one, and plugins had to change (**P**).

**Claims.** `May` is ours; claim mods are asked through the game's explosion event, marked as a question, with a source, one name per act, their side effects held back, as today (`claims.md`). A refusal belongs to the act, is saved, and also binds its debts. Support then reads the world as written.

**Moving craft** are worlds of their own: the same laws run over their blocks, with what the world lets through at the edge, and return a push.

**Unloaded ground.** The act leaves a **debt**: the wave as it enters the chunk and the substance's resolved facts, not ids, so an update or a removed mod cannot change what is owed. Debts of a chunk are paid by intake number. Until then the chunk is not sent to players, as one not yet generated. A nuke is one release and thousands of debts, not a second system. Neighbours paid a day apart may differ at the seam.

**Client.** All that touches play is worked out on the server. The client makes fine smoke, light and sound, steered toward the server's air; a weak card changes the picture only.

**Given up, in order:** picture detail; time (consequences take more ticks); size of air cells; motion of pieces nobody sees; loaded far ground becomes a debt. Never: the account, a claim's answer, the bands. Bigger means coarser and later, never refused: the number of cells is fixed, their size is not.

## 4. Laws

| Law | Others | Ours | Why no deeper |
|---|---|---|---|
| **Wave** | curves of pressure by distance (Kinney and Graham 1985, in `Shock`); gas solvers in research | the curves, led along the shortest open way | open air of 100 m in 2 m cells costs some 10 to 20 core-seconds a game second (reckoned from the trial's 165 ns a cell-step) |
| **Gas in rooms, caves** | uniform rooms, Bernoulli at vents ([CFAST](https://nvlpubs.nist.gov/nistpubs/TechnicalNotes/NIST.TN.1889v1.pdf)) | one gas law on *joined cells*: what is connected in a cube of 2 blocks; a one-block wall always parts two | below |
| **Support** | [NVIDIA Blast](https://nvidia-omniverse.github.io/PhysX/blast/docs/api/extensions/ext_stress.html): forces spread over bonds; [7 Days to Die](https://7daystodie.fandom.com/wiki/Max_Load): load limit by mass | bonds with load and reach, judged only where touched, against how it stood | vanilla builds ignore statics (**R**) |
| **Pieces** | rigid-body libraries | Jolt on the server, hidden | they must land as blocks, alike for all |
| **Fire** | [Far Cry 2](https://gamedeveloper.com/game-platforms/interview-how-i-far-cry-2-i-s-fire-fuels-spreads): cells that light, burn out, follow wind | a block warms, lights, burns its fuel, takes air from its cell: a shut room smothers it | flame chemistry is far below a block |
| **Smoke seen** | sparse grids on the card | today's volume engine | exists, measured (`matter-engine.md`) |
| **Sound** | filtered recordings | loudness, length, delay from pressure at the ear | audio-rate air needs centimetre cells |

**The gas trial (P for this scene).** Four caves of some 4 000 blocks with three openings, 1.5 s; no buoyancy or cooling. A great burst (2.1 GJ):

| Cells of | One core | Push in the hall | Wall peak | Gas out: mixed in cells | carried as bits |
|---|---|---|---|---|---|
| 1 block | 3–4 s | 100 % | 100 % | 41–50 % | 26–40 % |
| 2 | 0.3 s | 80–86 % | 112 % | 53–60 % | 12–34 % |
| 4 | 0.05 s | 72–82 % | 58 % | 68–74 % | 0–23 % |
| 8 | 0.01 s | 65–78 % | 52–61 % | 83–88 % | 0–7 % |

One block is a reference, not truth: a half-block run by the reviewer (not kept here) gave half as much peak again and a quarter more push. Findings: **push forgives wide cells; peak and matter do not.** Peaks are therefore the wave's, and cells stay at 2. Mixing lets out too much gas, carrying too little. Rebuilding the flow on blocks from wide cells, our attempt at a cure, **failed**: it chose wrong openings (same trial). So how matter travels through a cave is *not solved*. The contract does not depend on it: `Reading` speaks of Pa, K and kg/m³, not of cells.

For the wish: the small burst (209 MJ) pushes mostly clean air out of the openings; its gas follows only if it outgrows the cave, or later by its warmth, which this trial lacks.

## 5. How others broke those who depended on them

| What happened (**P**) | Here |
|---|---|
| Mods carried copies of an energy API; [old copies](https://forums.minecraftforge.net/topic/94177-redstone-flux-causes-game-to-crash) stopped the game | one nested jar with id and version, the newest wins |
| Paper moved [internal packages](https://docs.papermc.io/paper/dev/internals); plugins reading them broke | only `api` is exported; today's "open to call" law packages close |
| Unity 5 changed its physics library: [springs, ragdolls to tune again](https://docs.unity3d.com/2018.4/Documentation/Manual/UpgradeGuide5-Physics.html) | bands; no foreign type in the API |
| Sodium 0.6 broke add-ons, authors [asked to report](https://modrinth.com/mod/sodium/version/mc1.21-0.6.0-beta.1-fabric) | a missing ability becomes a key before anyone reaches inside |

The strongest guard: **closed to strangers until our three mods live on it alone**, with no private door for Incoming.

## 6. Six decisions most likely to be regretted

1. **One verb.** *Against:* a buried or shaped charge has direction, depth, casing. *Trial:* move Incoming's strikes to `Release`; two or more craters outside today's range mean it needs a shape.
2. **Two airs.** *Against:* a player chokes where no smoke is drawn. *Trial:* twenty burning houses, both airs at every head; over one in ten disagree: the server sends its matter.
3. **Support only where touched.** *Against:* equal houses, different fates. *Trial:* an absolute law over three large player maps; if under 1 % of buildings fall untouched, take it, it is simpler.
4. **Debts.** *Against:* the world owes for years, seams show. *Trial:* one town, one nuke, ten random loading orders; count differing blocks and the wait for a chunk.
5. **Bands for ever.** *Against:* they freeze mistakes and miss what people use. *Trial:* hold the last hundred law changes here against drafted bands; over a tenth break one: too early.
6. **Air not saved.** *Against:* rejoin, and the mushroom is gone. *Trial:* count saves within minutes of an act on a played server; the cure is replaying a saved release at its age.

## 7. Is one engine right?

**Yes to one contract, one account, one writer. No to one solver.**

- *Separate mods* meet over the same wall in the same tick; with three writers loading order decides, and every pair needs a treaty. The unplanned scenes live in those pairs (**R**).
- *Something that exists:* Jolt for pieces, yes. Blast breaks prepared meshes, CFAST wants described rooms. We found no Minecraft library that joins these; the search was short (**G**).
- *One great solver:* a wave lives milliseconds, a fire an hour; one step for both is unpayable.

What would change this: if our three mods, moved over, use fewer than five kinds of exchange, the account is ceremony.

## Still open: what is not proven

This is a proposal with trials, **not yet the proven system asked for**. Before production code, in this order:

1. **Wave into air.** Curves know kilograms of TNT, a release knows joules and seconds, and a curve does not say what it carried. Proposed: what is given faster than sound crosses the source is the wave's, which pays joules to the air as it weakens. Pass: a room is never hit twice, the sum closes within 5 %.
2. **Matter in caves:** a method in cells of 2 within a fifth of the reference, with buoyancy and a minute of time.
3. Trials 1 and 3 above (either can overturn the contract), then 4, 5, 2.
4. `Contract.java` against real NeoForge events and one real claim mod.
5. Whether a claim made after a strike binds its debts; how long a chunk may be held back.

Items 1 to 4 must pass before the API is called frozen.
