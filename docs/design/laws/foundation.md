# The engine: what it is and how it is built

For those who write the code. The engine of consequences (working name Stihiya, in Russian «Стихия») makes matter in Minecraft real: it has weight, strength, pressure and heat, it moves, breaks and turns into other matter.

**A mod names a cause, out come consequences.** A mod says what it puts into the world, how much, where and whose doing it is, in kilograms, joules and newton-seconds. The engine works out by a few laws what follows, alike for everyone, and says what it changed.

This page says what is there. What was tried, proven and judged, with every number and miss, lies outside the merged code ([section 10](#10-what-is-not-right-yet-and-where-the-proofs-are)). How a part is put in: `.claude/rules/laws.md`, in the game `laws-world.md`.

## What counts, in this order
The engine makes destruction a player finds plausible; it is no simulator of destruction. Nobody can say by eye whether a house loses 300 blocks or 340, but everybody sees a house that answers seconds after the flash, falls to a kilogram, stands through a missile, or hangs in the air. So, when two of these pull apart, the upper one wins:
1. **In time.** The house answers with the flash, and its fall is over no later than one expects. Judged from the screen at the game's real pace, never in films made frame by frame: there the game waits for the law.
2. **The scale is right and nothing is absurd.** Small causes do little, great ones much; more never does less; a lamp post in the yard does not decide over the house; nothing hangs.
3. **Everything has a cause one can see,** and like causes do not give like pictures.
4. **Exactness comes last.** Coarser and sooner is better wherever the eye cannot tell and 1 to 3 hold. How near an answer is to itself at a finer step or to a published wall is told and watched, for it finds absurdities early, but it stops nothing by itself.

What does not give way to speed: one law for everybody, nothing lost or doubled, the same end on every machine.

## 1. Three levels
| Level | Its work |
|---|---|
| **Mods**: Incoming, the explosions mod, the fires mod, one day others | invent causes: weapons, fuses, aiming, what a strike is for |
| **The engine**, one for all | works out the consequences, shows them and makes them heard |
| **The game** | keeps the blocks, creatures, water, crops, rules and claims |

A new idea is the engine's if all three answers are yes: Can it be said in kg, J, N·s, a substance and a place, without a name or a wish? Is it the same whoever caused it? Does Minecraft leave it undone? Else it is a mod's (a dose, a fuse) or the game's (where water stands).

The engine has four parts. Names in code are older than these words and stay as they are.

| Part | What it does | Where |
|---|---|---|
| **Laws** | decide, on the server: *wave, flow, heat, strength, motion* (section 6) | `mod/laws`; what is not behind its seam yet: `blast/law`, `destruction/law` and `run`, `fire/law` in `mod/effects` |
| **Scene** | shows and sounds, at each player: smoke with dust, haze and fog; flame; light; debris; sound; shake | `scene` and the `client` halves in `mod/effects`; smoke's own air `mod/matter` |
| **Base** | knows: the account of matter, blocks' facts, wind, clocks, the work budget | `mod/laws` package `core`, `base` in `mod/effects` |
| **Bridge** | reads and writes the game, asks claims, keeps saves | `world` in `mod/effects`, with the base's `BlockWindow`, `BlockWriter`, `ClaimAsk` |

Smoke is no engine of its own: it is how the scene shows matter that the laws let go. Borders, imports and shared types of the Gradle parts: [modules.md](../modules.md).

## 2. Principles
1. **Amounts in, consequences out.** Nobody asks for "an explosion of power 4" or "a collapse". No law knows a weapon, a mod, an effect or a size class.
2. **A change is judged, never the world as found.** What stood before stands, however impossible. What the game or a player changed without asking counts as found, but in a building that is awake (shaken, burning through, falling).
3. **One owner for every amount.** Matter and heat are handed over, never copied; what enters or leaves has a name; the sum is a test that always runs.
4. **Later, never less, and by the inputs alone.** The end follows from what came in and at which tick, not from load, threads, distance to a player or who looks.
5. **Three answers about the world:** matter, nothing, *not known*. Not known is never quietly taken for either.
6. **One question, one law.** It may be as coarse as nobody sees. A cheaper way is the same law on coarser pieces or an early exit, never a second rule beside it.
7. **A refusal leaves matter where it was,** for that deed for good. What cannot be written is a change of the game's at that tick. Matter in flight rests at the nearest place that is allowed, else it becomes items: never lost, never doubled.
8. **The server decides, the client shows.**
9. **The language is to be frozen; the solvers are not.** Any of them can be exchanged without a change outside it.

Not goals: the same block breaking in every version, engineering numbers, chemistry beyond "burns with, gives, becomes", electricity, where water stands.

## 3. How a charge goes through it
The whole way, as it is with every switch on and as tests give it; what players have of it: section 11.
```text
 Incoming   Explosions   Fires   (one day: others)           Minecraft: blocks, creatures, claims
     | give, hold, touched        ^ told, read, why              | copies, changes    ^ writes
     v                            |                              v                    |
 +-- LANGUAGE (no Minecraft type) ------------------------ BRIDGE (the only one that names Minecraft) --+
 |   ACCOUNT   who owns each kg, J, N·s; whose doing; the tick of all that came in; what is owed        |
 |     WAVE ----> FLOW <---- HEAT ----> STRENGTH ----> MOTION                                           |
 +------------------------------------------------------------------------------------------------------+
     | gas by openings, pieces, changed blocks, what was given
     v
 SCENE at each player; answers nothing back
```
A charge is given for a tick. The front runs once from it, through doors and past corners: every block in its reach gets a peak and a push. Each building is then asked once, whole (`Struck`): front and gas press, a wall that has had more than it takes goes and lets the gas out, and when nothing presses any more, what cannot carry itself falls.
The answer reaches seconds ahead, and each block goes in its own tick. What comes loose flies as a rigid body, strikes, and lies down as blocks. Each change is written, told, and can be asked "why". When nothing changes any more, nothing is worked and little is stored.

*Matter* is what lies somewhere and weighs, *state* is how it is just now (hot, pressed, cracked, flying), a *law* says how a state changes. There are several solvers and not one, because the same matter does things at very different speeds: a front crosses a room in 20 ms, a fire takes minutes.

## 4. Time: why the end does not depend on the machine
1. **All that comes from outside carries its tick:** a gift, a rule, a changed block, a refusal, land that came into memory, a piece that landed. The tick is the engine's own count, saved with the world; it stands still while nothing is under way.
2. **An answer belongs to an island:** all that one step answers at once, a building with all that comes to it. Islands form, join and part by themselves.
3. **Waiting follows from cause alone** (`Wait`). Land goes on when nothing undone can still come there by that tick: at most 20 blocks a tick over open ground, at once through a building or land not read. A burst whose step has said how far it reaches holds up nobody beyond.
4. **Guards are asked before, not after:** what may not be harmed is solid from the start, so nothing passes through it first.
5. **What is said ahead is worked ahead** on copies (`Ahead`), and only answers are kept, each named by all it hangs on (`Answers`): so a warning saves time and never changes the end.

Everything that decides uses `StrictMath`, sums in a fixed order, and no chance but from the cause. Who is near a player is answered first; that changes only when.

**Not promised:** water, machines, mobs and players answer by the world's clock, so an event that is late may end otherwise near them. Falls fly as rigid bodies (Jolt): where a piece lands differs from run to run, what broke before that does not.

**4.1 A tick.** The world's thread tells what has happened and closes the intake. Workers bring islands forward. The world's thread writes what is due, in the event's order and within its budget, and tells. It never waits for a worker.

**4.2 Land that is not in memory** is never loaded for a consequence. It is read from its save in the background; what should be written becomes a debt, paid when the chunk and the eight round it are there. Of such land claims are asked when the debt is paid.

**4.3 Slow things.** A fire spreads in real time; what has nothing new to light burns away at the pace of the world's day ([time.md](../time.md)). A building sleeps ten seconds after its last question; what it is then counts as found.

**4.4 Craft** are land of their own, asked in their own axes together with the building beside them, with one air between them (`Together`, `Airs`). What hangs together in a craft is its mod's business. They are asked beside the core so far, by the explosions' own queue (`Aboard`).

## 5. The language
`ua.zentix.laws.v1`, nothing but the JDK on its class path. Each word is explained in its source; how they go together, with examples and what is refused today: [engine-language.md](../../dev/engine-language.md).

Experimental until our own mods have lived on it for a release. From then on:

| Frozen for ever | Open, and said to be open |
|---|---|
| the names, the units, the sentence beside each | every solver, cell, step and thread |
| sums and factors; the order of gifts and rules means nothing | how much later an answer comes |
| never within the call, never before the next tick | new words, substances and facts |
| not known is told as not known | the numbers of substances, packets, the client's picture |
| one refusal keeps the block | which block breaks, from version to version |

It grows by a new word or a new method on an interface only we implement. A true break is a `v2` beside it over the same core.

## 6. The laws
| Law | What it says | In code | State |
|---|---|---|---|
| **Wave** | the first instant of a burst: a measured curve of peak and push by distance (Kinney and Graham), led round and through what stands there | `OneFront` behind `seam/Front` | real |
| **Flow** | gas goes from high to low pressure through openings with its weight, and takes heat and soot along; it presses each wall by the difference of its two sides | `Air` in `Blown` and `Many`, behind `seam/Struck`; for bodies `Stream`; slow air of fires `Draft` | real for bursts and, apart from them, for fires |
| **Heat** | what is hot warms what is beside it; warm enough and with air it burns, gives heat and soot, and becomes something else | `fire/law/Fire` | real in the fires library; the core itself burns by the plain `run/Fires` |
| **Strength** | a plate breaks by peak and push (`Bends`; today's way and the nuke ask the older `Break`); what stands is what can carry its weight to the ground | `Stand` behind `seam/Solid` | real |
| **Motion** | what nothing holds flies, strikes what is in its way with its energy and lies down as blocks | `destruction/run` (Jolt) by `Flyer` | real outside the core; where nobody flies its pieces they drop by the plain `run/Pieces` |

Wave, the gas of bursts and strength live in `mod/laws/src/law` as they are proven and are never edited there; `src/law/commit.txt` names the state in use. Heat, the slow air of fires and motion are ordinary code of `mod/effects`. The core does not ask `seam/Air`, `seam/Heat` and `seam/Motion` yet: a solver put there is not heard.

**What stands, falls by five questions,** put again and again until nothing more goes, with no step of time and in whole numbers, so order, turn and place decide nothing:
1. *Reach:* how far is it from what goes straight down?
2. *Rubble:* does a floor bear what fell on it?
3. *Joints:* does every weight find its way to the ground through joints that bear it?
4. *Foot:* does what stands above a height tip, or break off where it leans out?
5. *Posts:* does a lone post bear what has come to it?

What stood before is proven to bear what it bore. What hangs in the air as found is held by its place, and each part that keeps a tenth of that hold hangs on. Soil and rock bear what is set on them and do not pull it back.

**Game numbers:** a block of TNT weighs 19 kg, a creeper 8, a crater is twice life's. The owner decided them; no law knows them.

## 7. Where two laws meet
| Seam | Who decides |
|---|---|
| wave and flow at one wall | the front has no energy of its own, it is the gas's first instant: it says *when* a wall gets its push, the gas how much in the end. Gas counts by what the walls add to bare ground |
| several charges of one moment | on buildings near each other they press together (`Many`); some ticks apart, each finds what the one before has left |
| push and hold | a wall passes on to its building what it bore until it broke; then what is left is asked |
| strength and motion | what falls is the engine's to say, how it falls the bodies'; what they strike comes back as an input |
| blocks and bodies | harm is dealt once, by one table (`Harm`) |
| server and scene | the server says how much leaves each opening (`Vents`), the card how it looks |

## 8. Limits
A block is the smallest solid: it has no thinner side and does not lean. Liquids, loose matter that slides, gas that leaks without a burst, weight, wind and shakes of a place are not in the engine yet. The language refuses them in the call.

Given up first when there is too little time: detail of the picture, then promptness of what is far, then of what is near. Never amounts, claims, authorship or the end.

## 9. Saves and network
The end follows from the inputs, so one true moment and what came in since are enough: **one record** of all that runs and **one log** after it, for each dimension (`Journal`). After a cut of the power the record is read and the log heard again; a chunk whose save is older is brought forward. A chunk that somebody changed without the engine counts as found, and what was on its way to it is dropped.
Nothing is had twice: a block is taken into the writer's hand and laid down only out of it. There are no blocks or items of ours, so without the mod an ordinary world opens.

Players are told changed blocks the game's own way, and events by the base's `Running` ([modules.md](../modules.md)).

## 10. What is not right yet, and where the proofs are
- **Price.** A hundred bursts in a village at once, a raid and large concrete houses come seconds late. This is what keeps the engine's bursts behind a switch.
- **A wave in a tunnel or a street between walls** is too weak, under the edge of a cliff too.
- **More can do less:** in a few shapes a greater charge takes fewer blocks than a smaller one.
- **A charge over 1000 kg,** over 500 for craft, goes the old way: the air among the houses round it would be hundreds of thousands of blocks (`Ruin.MOST`, `Aboard.MOST`).
- **A charge near a wall with windows** can spare bricks that should go.

| | |
|---|---|
| The design in full, its reasons and what was rejected | [foundation.md of the laws](https://github.com/zentixua/incoming/blob/603f3c49c8c8de87685d5288c040171bb55f307f/docs/design/laws/foundation.md), in Russian [owner.ru.md](https://github.com/zentixua/incoming/blob/603f3c49c8c8de87685d5288c040171bb55f307f/docs/design/laws/owner.ru.md) |
| Every trial with its number | [proof.md](https://github.com/zentixua/incoming/blob/603f3c49c8c8de87685d5288c040171bb55f307f/docs/design/laws/proof.md); the mark for steps and turns [mark-t2.md](https://github.com/zentixua/incoming/blob/603f3c49c8c8de87685d5288c040171bb55f307f/docs/design/laws/mark-t2.md) |
| What six judges said | [the last](https://github.com/zentixua/incoming/blob/603f3c49c8c8de87685d5288c040171bb55f307f/docs/design/laws/judgement-6.md), which names those before it |
| Fires against published ones | [fire.md](fire.md) |
| A whole city under one great burst | [RESULT.md](../../../probe/build-city/RESULT.md) of its trial |
| One wave for TNT's push and a great burst's | [RESULT.md](../../../probe/build-push/RESULT.md) of its trial |
| Who works on what, and the order into `main` | issue [#1722](https://github.com/zentixua/incoming/issues/1722) |

## 11. Old beside new
The old way stays for what the new one has not passed, chosen in one place by a developer's switch, and leaves in the pull request in which its replacement has passed. Never a third way, never one law in two places.

| | For players now | Behind a switch |
|---|---|---|
| Blocks a burst takes | `blast/law/Blast` with `Wave` and `Room` | `-Dzentix.law=new` (every run: `-Plaw=new`): `Bursts` for what is built, `Aboard` for craft; soil, rock and plants stay with `Blast` |
| What falls | `destruction/law/Frame`, flown by Jolt | with a burst of the above, `Stand` |
| The core, its saves and the language in a world | off | `-Dzentix.laws=true` (`runGameTestServer -Pengine`; `runPartsTest` always has it) |
| Harm to bodies, glass far off | the engine's front and gas (`Reach`, `Gases`, `Far`) | - |
| Fires | warmth and air (`fire/law`) | - |
| The nuke's ruins | `RuinPlanner` and its `Collapse` | - |

The two switches know nothing of each other. `zentix.law` asks the laws directly, past the core (`Ruin`). `zentix.laws` opens the core to mods that speak the language; none of ours gives it anything yet, so strikes and TNT are the same with it. #1774 joins the two.

## 12. The nuke
No law knows that it is one: it will give amounts and bring a curve of its own as a fact of its substance. The wave's push on houses, their fall and what burns are the engine's. The flash, the cloud's look and motion, fallout, sickness and the blackout stay its own ([DESIGN-nuke.md](../../DESIGN-nuke.md)). Of this only the fires it lights are the engine's today (`NukeFires`).
