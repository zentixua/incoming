# The engine's foundation: design b

Marks: **P** proven (measured here, or a source with its link), **R** reasoned, **G** guess. Trials are in `design-b-trials/`: `java Gas.java`, `sh grow.sh`, `javac -d /tmp/x Contract.java`.

**In one paragraph.** A mod *releases* matter, heat and push at a place, in the name of an *act*. The engine works out what follows and says what it changed. That sentence is the contract, and it is small enough to keep. Behind it stand several solvers that trade only kilograms, joules and newton-seconds through one account, so each can be replaced alone. We freeze meanings, units, saved records and measured bands of behaviour, never numbers, solvers or packets.

## 1. Notions

| Noun | Without it |
|---|---|
| **Substance**: data with an id; heat content, gas yield, what it burns to | every new gas, fuel or explosive needs code |
| **Material**: what a block is made of, in SI units, as data | other mods' blocks behave by accident |
| **Release**: kg, J and N·s at a place, over a time | each weapon needs its own entry |
| **Act**: who and what is behind it, and what it may do | no claims, blame, undo log or "only ours" |
| **Reading**: what is there now | windmills and gas masks copy our insides |
| **Change**: what became of blocks and bodies | nobody can answer, log or refuse |

Verbs: *release, touch* (I moved blocks by my own means), *end, read, foresee, refuse, hear*.

"Explosion", "fire" and "collapse" are not nouns; they are what a release looks like. **P:** the same 209 MJ in the same hall gives 102 kPa on the wall when released at once, 51 over 0.03 s, 21 over 0.3 s (`Gas.java`). Time alone turns a blast into a puff.

**Not the engine's.** Ask three questions of any idea. Can it be said in kilograms, joules, newton-seconds or strength at a place? Would the answer be the same whoever caused it? Is it free of any wish about how it should end? Three yeses: engine. Otherwise it belongs to a mod or to Minecraft. So fuses, flight, radiation sickness, blackout, sirens, rewards, "TNT is weaker in the Nether" and scripted ruins stay out; fallout dust as matter is in, its dose is not.

## 2. The outer contract

```java
public interface Laws {                                   // the engine implements it, nobody else
    static Laws of(ServerLevel world);
    void release(Act by, Release what);                   // any thread; starts at the end of this tick
    void touched(Act by, BoundingBox where);              // owner thread; support is judged again there
    void end(UUID act);                                   // its sources stop, what followed stays
    Reading read(Vec3 at);                                // any thread; the last finished step
    CompletableFuture<Forecast> foresee(Act by, Release what); // background, changes nothing  [OPEN]
}
public interface Release {                                // built by calls, never by a constructor
    static Release at(Vec3 middle);                       // blocks = metres
    Release within(double metres);  Release over(double seconds);   // game seconds; 0: at once
    Release put(ResourceLocation substance, double kg);
    Release heat(double joules);                          // carried by matter; below 0 it cools
    Release glow(double joules);                          // light and radiant heat, stopped by walls
    Release push(Vec3 newtonSeconds);                     // all amounts are totals over the time
}
public interface Act {
    static Act of(ResourceLocation mod);
    Act player(UUID who);  Act kind(EntityType<?> what);  Act limit(Limit what, boolean allowed);
    UUID id();
}
public interface Reading { <T> Optional<T> get(Quantity<T> what); long tick(); }
// Quantity: PRESSURE Pa over still air, WIND m/s, HEAT K, LOAD share of strength, of(substance) kg/m³; empty = not known
```

**What comes back**, as events on the world's owner thread (today the server thread), for each act in this order:

1. `May`: these blocks are about to change; `keep(pos)` refuses. Posted per chunk and tick, beside the game's own `ExplosionEvent.Detonate`, which claim mods already hear.
2. `Changed`: they have changed, old and new state.
3. `Felt`: before a body is pushed or hurt; readings of what reaches it; `spare()` refuses.
4. `Settled`: nothing of the act moves or burns any more. Once per act, also after a restart. An act released into again after it settles is an error, logged.

`May` and `Changed` alternate as the front passes; `Felt` may come at any point between. All releases of a tick are worked out over the same world, so a salvo has no order. There are no callbacks: a lambda cannot be saved, an act's id can.

An unready chunk is no error either: the act waits there as a debt (section 3).

**Data** (`laws:material`, `laws:substance`, data maps by id or tag): density kg/m³, thickness m, tension and compression Pa, fuel J, ignition K, what it leaves. These are facts of a material, never results such as "blast resistance". A block without an entry gets a guess from its traits.

**Growth.** **P** (`grow.sh`): a mod built against the old API dies if a record it makes gains a field, an enum or sealed type it switches over gains a case, or an interface it implements gains a method; it lives if an interface only we implement gains one. Hence the shapes above: no public records, enums, sealed types or listener interfaces; new things arrive as ids and keys. Today's `Detonation`, `Heat` and `Consequences` are each of a kind that breaks.

**Fit.** **P** (`Contract.java` compiles): a steam boiler, mine gas and a lamp, a meteor, dragon breath, a frost grenade, a fan, a water bucket, a miner taking a pillar, a windmill, a gas mask, a protected town, an insurance bill and a planning tool all speak through this and nothing more. Compiling shows it can be said, not that the outcome is good.

| | Frozen | Not frozen |
|---|---|---|
| **For ever** | meaning and units of the notions; ids; order of events; every saved record stays readable; the bands of behaviour | exact numbers, timing in ticks, which block breaks |
| **Within one Minecraft version** | the Java signatures, grown only by addition | everything outside package `api` |
| **Never** | | packets, solvers, threads, cells, pictures |

Java names cannot be promised for ten years: Minecraft renamed `ResourceLocation` itself in 1.21.11 (**P**, [primer](https://docs.neoforged.net/primer/docs/1.21.11)). A mod is rebuilt for each game version anyway; it must never have to be *rethought*.

**Bands of behaviour** are the unusual part. People depend on what a system does, whatever it promises ([Hyrum's law](https://www.hyrumslaw.com/)). So we publish some thirty scenes with a range each ("one TNT on grass: a hole 2 to 4 blocks wide"; "a brick house without one wall stands"), and CI holds every version to them. Inside a band we tune freely; leaving one is a major version.

**Saved.** Vanilla blocks, plus records `{type, v, data}` on chunks (fire, char, cracks) and on the world (acts, unfinished sources, debts). Unknown types are kept and written back. CI opens a world of every released version. Air and pieces in flight are not saved: on stopping, falls finish at once and gas is let go. **P:** without the mod NeoForge skips unknown attachments with a log line ([source](https://github.com/neoforged/NeoForge/blob/1.21.1/src/main/java/net/neoforged/neoforge/attachment/AttachmentHolder.java)), so the world opens. Hence no blocks or items of ours, ever.

**Network.** Private; both sides need the same major version and are refused politely otherwise. One consequence must be said aloud: recorded replays hold our packets, so a replay is promised only within a major version.

## 3. Inside

```text
 mods ── release, touch ──► INTAKE ──► one still picture of the blocks (shared, read-only)
                                                │
            ┌──────────── background threads ───┼──────────────────────┐
            ▼               ▼                   ▼                      ▼
          WAVE            AIR                 HEAT                 STRUCTURE
      ms, by a law   s, cells of air     min, per block      support; moving pieces
            └───────┬───────┴─────────┬─────────┴──────────┬───────────┘
                    ▼   THE ACCOUNT: kg, J, N·s, by act and place
                                      │ proposals: "this block, if it still is X, becomes Y"
                       May ◄── ONE WRITER (owner thread) ──► Changed, Felt, Settled
                                      │ causes and coarse state, never pictures
                                   CLIENT: smoke, light, sound; nothing returns
```

**Ownership.** Blocks belong to the game. *Wave* owns fronts on their way; *air* owns pressure, warmth and matter afloat; *heat* owns warmth and fuel in blocks; *structure* owns cracks, loads and moving pieces. A part reads another's last finished step and never writes its state: it posts an amount to the account, taken from one owner and given to the next. What leaves (into the ground, the sky, the game's floating blocks) goes to a named loss. A test fails when the sum does not close. Climate models exchange fluxes between separately built parts the same way, with a coupler that conserves them ([CESM](https://www2.cesm.ucar.edu/models/cesm1.2/cpl7), **P** that it is done; **R** that it suits us).

**One tick:** collect, take the picture, solve beside the tick, propose, ask, write, tell. A proposal whose block has changed is dropped and that place is asked again. Nobody waits for a solver; a late answer comes in a later tick. The contract says "owner thread", not "main thread": [Folia](https://docs.papermc.io/paper/dev/folia-support/) removed the main thread and every plugin that assumed one had to change (**P**).

**Claims.** A refused block is unbreakable for that act. The support law reads the world after writing, so a house half inside a claim falls or stands by what is left.

**Unloaded ground.** An act that reaches ground not in memory leaves a **debt**: its release and its law, a few hundred bytes. When the chunk is loaded or prepared from disk, the same laws run on it with that wave at its border, before players see it. A nuke is then one release and thousands of debts, not a second system. Two neighbours loaded a day apart may disagree by some blocks at the seam; we accept that.

**Server and client.** Everything that touches play is computed on the server. The client gets causes and coarse air, and makes fine smoke, light and sound of them. It is steered toward the server's air and never answers back, so a weak card changes the picture, never the outcome.

**What is given up, in this order:** 1. picture detail; 2. time: consequences spread over more ticks; 3. air cells grow; 4. pieces nobody sees fall without motion, straight into their heap; 5. far ground becomes a debt although it is loaded. Never: the account, a claim's answer, an act's outcome. No cap on size: larger means coarser and later. Memory is the real ceiling, so the count of cells is fixed and their size is not.

## 4. Laws

| Law | How others do it | Ours | Why no deeper |
|---|---|---|---|
| **Wave** | published curves of pressure by distance (Kinney and Graham 1985, now in `base/api/Shock`); full gas solvers for research | the curves, led along the shortest open way through blocks | a solver on the open air of a 100 m cube in 2 m cells costs about 36 s of one core per game second (**P**, from 135 ns a cell-step) |
| **Gas in rooms and caves** | room models: uniform rooms joined by vents, Bernoulli at the vent ([CFAST](https://nvlpubs.nist.gov/nistpubs/TechnicalNotes/NIST.TN.1889v1.pdf)); Space Station 13 has had both zones and tiles | one gas law on *joined cells*: what is connected inside a cube of 2 to 8 blocks. A one-block wall always parts two cells | see below |
| **Support** | [NVIDIA Blast](https://nvidia-omniverse.github.io/PhysX/blast/docs/api/extensions/ext_stress.html): force spread over a graph of bonds, by iteration; [7 Days to Die](https://7daystodie.fandom.com/wiki/Max_Load): load limit divided by mass | bonds with a load and a reach, judged only where an act touched, against how the building stood before | vanilla builds ignore statics; an absolute law would drop them (**R**) |
| **Moving pieces** | rigid-body libraries | Jolt on the server, hidden behind *structure* | pieces must land as blocks everywhere alike |
| **Fire** | [Far Cry 2](https://gamedeveloper.com/game-platforms/interview-how-i-far-cry-2-i-s-fire-fuels-spreads) as described by its players and makers: cells that heat, light and burn out, with wind; research codes solve the flame | a block warms, lights at its temperature, burns its fuel, and takes air from its cell: a shut room smothers its fire | flame chemistry is far below a block |
| **Smoke, near** | sparse grid gas solvers on the card | the present volume engine, on the client | it exists and is measured (`matter-engine.md`) |
| **Sound** | recordings, filtered | loudness, length and delay from the wave's pressure at the ear, played with recordings | solving air at audio rate needs centimetre cells |

**What the trial taught (P).** Four random caves of 4 000 to 4 600 m³ with three openings; blocks as they are against joined cells. The reference is only our finest solver, first order, itself somewhat smeared.

| Cells of | Cost | Push in the hall | Gas out after a great burst, mixed in cells | the same, carried apart |
|---|---|---|---|---|
| 1 block | 4 to 7 s | 100 % | 41–50 % | 26–41 % |
| 2 | 0.3 to 0.7 s | 78–88 % | 53–60 % | 13–35 % |
| 4 | 0.1 s | 70–88 % | 68–74 % | 0–23 % |
| 8 | 0.02 s | 65–86 % | 83–88 % | 0–8 % |

So **pressure forgives large cells, matter does not.** Cells that mix let smoke run out up to fifteen times too early after a small burst. Therefore air pressure and matter have separate resolutions: pressure in cells of 4, matter carried apart on the open blocks, in cells of 2 or finer. A single coarse "gas" grid would have been the first thing we rebuilt.

It also corrects a wish. A burst of 50 kg in such a cave pushes *clean air* out of the openings; its own gas stays inside (0 % out in 1.5 s at every size). Smoke bursts out only when the hot gas outgrows the cave. That is the law, and it reads well.

## 5. How others broke those who depended on them

| What happened | What prevents it here |
|---|---|
| Mods carried copies of an energy API; the owner's mod then stopped the game on finding [old copies](https://forums.minecraftforge.net/topic/94177-redstone-flux-causes-game-to-crash) (**P**) | one nested jar with an id and a version; the loader takes the newest; copying forbidden in the README |
| Paper stopped renaming [internal packages](https://docs.papermc.io/paper/dev/internals); plugins that read them broke (**P**) | only `api` is exported; insides move freely from day one, so nobody settles there |
| Unity 5 took a new physics library: [springs and ragdolls needed tuning again](https://docs.unity3d.com/2018.4/Documentation/Manual/UpgradeGuide5-Physics.html) (**P**) | bands of behaviour; no foreign type in the API |
| Sodium 0.6 changed under its add-ons; authors were [asked to report](https://modrinth.com/mod/sodium/version/mc1.21-0.6.0-beta.1-fabric) what broke (**P**) | a missing ability is asked for and added as a key before anybody reaches inside |
| Minecraft's redstone quirks became features | quirks are inside bands or are called bugs, in writing |

The strongest guard is a date: **the API stays closed to strangers until our three mods live on it alone**, with no private door for Incoming. An API its own authors bypass is unproven.

## 6. Six decisions most likely to be regretted

1. **One verb for everything.** *Against:* a shaped or buried charge has a direction, a depth, a casing; one release loses it. *Trial:* move Incoming's nine strikes to `Release`, compare craters with today's. Two or more outside their bands: `Release` needs a shape.
2. **Two airs, server coarse and client fine.** *Against:* a player chokes where no smoke is drawn. *Trial:* twenty burning houses, compare the two at every head. More than one in ten disagreeing on "smoke here": the server sends its matter, and the client only adds detail.
3. **Support judged only where touched.** *Against:* two equal houses, different fates, because the outcome depends on history. *Trial:* run an absolute law over three large player maps. If under 1 % of buildings fall untouched, take the absolute law; it is simpler.
4. **Debts.** *Against:* the world remembers unpaid acts for years, and seams show. *Trial:* one town, one nuke, chunks loaded in ten random orders; count blocks that differ, and the milliseconds a loaded chunk waits.
5. **Bands frozen for ever.** *Against:* they freeze mistakes, and thirty scenes will miss what people really use. *Trial:* hold the last hundred law changes in this repository against drafted bands. If over a tenth break one, the bands are too tight, or it is too early.
6. **Air and flight not saved.** *Against:* leave during a mushroom cloud and it is gone; servers restart daily. *Trial:* count saves that fall within a minute of an act on a played server. If it matters, a saved release replayed at its age restores the picture without saving air.

## 7. Is one engine right?

**Yes to one contract, one account and one writer. No to one solver.**

- *Separate mods* that hear each other's events: fire, falling and gas meet in the same tick over the same wall. With three writers the order of loading decides the outcome, and every pair needs an agreement. The unplanned scenes the owner wants live exactly in those pairs (**R**).
- *Something that exists:* Jolt for bodies, yes. Blast breaks authored meshes, not an editable block world. CFAST wants described rooms. We found no Minecraft library joining these; the search was short (**G**).
- *One great solver* for all: a wave lives milliseconds, a fire an hour. One step for both is either wrong or unpayable (**P** for open air above).

What would change this: if, after our three mods are moved over, fewer than about five kinds of exchange between parts are really used, the account is ceremony, and separate libraries are better.

**Order of proof before any production code:** trials 1 and 3 (days, can overturn the contract), 5, 4, then 2. Nothing is published before 1, 3 and 4 have passed.

## Still open
