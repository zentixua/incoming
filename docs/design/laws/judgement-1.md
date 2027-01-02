# Judgement of the foundation

**does not stand**

Judged by the exam's section 5 and the owner's words: [foundation.md](foundation.md), [proof.md](proof.md), [owner.ru.md](owner.ru.md). Everything is in-game.

## Grounds
1. **Fatal by X11: trials due before acceptance were not run, and one that was run fails.** proof.md itself names T1, T4, T5, T6, T7, T9, T11, T12 and T15 as not run. The texts admit it. One fatal mark sends a design back, and the owner's key word is "proven".
2. **T2 fails more widely than the texts say, at the centre of the solid law.** The number of fallen blocks is set by the solver's time step. The texts give 0 to 2.6 % for half the step in four buildings and 6.3 % in the flats. That holds at 0.30 of the strength; none near it was tried. For the five storeys at 0.32 it is 22 %, at 0.34 it is 26 %, and at 0.36 nothing falls at 1/60 s where 244 blocks fall at 1/120 s and 378 at 1/480 s. Finer steps do not settle it.
   - This is the fault for which the design threw out the fall at rest ("one setting decided whether 112 or 621 fell").
   - The program shows a likely cause: `Solid.give()` weakens an overloaded joint once *per step*, not per second or per joule. The strength of a material then depends on the solver's settings (the exam's H1).
   - trial-force.md had written down what would overturn the law: no steady count "when its settings move by a few per cent". That mark is met, and section 10 does not mention it.
3. **The pass count has no room.** The design claims exactly 30 threes and seven twos, the least allowed. Its own note on S27 reads "3; no layer under the roof", but S27 asks for gas that gathers under the ceiling. I mark it 2. That makes 29 threes and eight twos, below the pass.

What I could not break: the outer language, the principle that a change is judged and not the world as found, waiting by cause, the one record with its log, and the hold in the air. None of the mends below needs a frozen name changed, so I see no reason to begin again, and none to call it proven.

## Measurements
Run on copies outside the repository, 4 threads. "Own" means a small program of mine over the same classes.

| What | Claimed | Got |
|---|---|---|
| `Clock`, `Joined` | 40 of 40, 20 of 20, 40 of 40 | the same |
| `Inputs` | one end in each of two scenes; small event 4 and 47 behind | one end each; 3 and 49 behind |
| `Cone`, `Far`, `Slow` | one end; controls 10, 9, 2 ends | one end; controls 9, 9, 2 |
| `Kill` and its three variants | 0 faults; controls 11382, 19875, 963, 3607, 10082 | the same |
| `Scenes` | 22 of 22 | 22 of 22 |
| `Hover` | 46 taken and 0 fall; 202; 7; 0 | the same |
| `Sift`, strength 1.0 | 30 cleared, 0 wrong | the same |
| `Seam` with a door, 5 and 20 kg; `Caves` 3 to 8 | tables | the same |
| Own: tower turned 7 ways and shuffled; flats turned once and shuffled | not run by the design | the same blocks every time (987; 7845) |
| Own: `Sift` with 288 new cases at 1/240 s | – | 175 cleared by rest and swing, 0 wrong |
| Own: `Kill` with a player's pocket saved apart, 20,000 kills | "a player's pockets" are still lost | 15,796 faulty; the same play without the engine 19,948; with the pocket in the log 0 |

**Own: five storeys lose a corner's posts, blocks fallen, by strength and step**

| Strength | 1/60 s | 1/120 | 1/240 | 1/480 |
|---|---|---|---|---|
| 0.30 | 626 | 610 | 620 | 609 |
| 0.32 | 626 | 494 | 610 | 494 |
| 0.34 | 365 | 493 | 272 | 496 |
| 0.35 | 4 | 244 | 268 | 449 |
| 0.36 | 0 | 244 | 263 | 378 |

The cottage without its front half, at 0.37 to 0.39: 0 fall at 1/60 s, 121 at every finer step. The bridge (6.1 % at 0.25) and the tower (3.6 % at 0.20) also pass the 3 % mark once each. Exactness of 1e-4 or 1e-5 made no difference, so [fall] tested the setting that does not matter.

**Own: the earthquake.** The claimed "1112 of 1120 fall after 3.6 s" is at *full* strength. The table of buildings works only at 0.3. There, 0.1 g twice a second takes 209 blocks, the first at 0.8 s. The cottage stands at both strengths, at 1, 2 and 4 shakes a second. The claim is right in kind; its numbers are not.

**Own: the top speed.** Section 4 lets no front go faster than 20 blocks a tick (400 m/s). The design's own curve is faster than that out to 830 m from 15 kt and 3.4 km from 1 Mt. For 1 Mt at 4 km it arrives after 7.0 s by the curve and 10.0 s at the cap. Pieces are capped at 100 m/s, but a plank block 2.5 km from 1 Mt gets about 200 m/s from the push. (TNT curve, 0.55 of the yield.)

**Do the programs test what is claimed?** Mostly, with these gaps:
- `Inputs` is the only program with late guards and a game that changes blocks. It uses *reaches*, the waiting rule that round 5 threw out. The rule that now stands has never run with guards, inputs and islands together.
- `Kill` rebuilds all land from the record and never reads the saved chunk in the designed way. The rule for a chunk changed by strangers was not run at all.
- The scene "An island in the air; a torch beside it; then it is cut in two" places no torch and cuts nothing. `Hover` covers the cut; nothing covers the torch.
- The account is checked in kilograms only. No program adds up joules or newton-seconds.
- No program lets the real front or air break a building held by the real solid. A charge in a house, the most common event, has run only with "hangs together" in place of strength.

## New scenarios
Marks 0 to 3 by the exam's rule.

| # | Scenario | Trace | Mark |
|---|---|---|---|
| 1 | The same five storeys with a material 7 to 20 % stronger than the one tried | Bear: the step decides whether none or hundreds fall | 0: the solver's setting is the result |
| 2 | A charge beside a wall: some blocks go, the rest get a blow | section 3 asks at rest first, section 6 says a blow goes in time at once | 2: two rules for one case |
| 3 | A drum of fuel leaks over a floor and under a door, then is lit | `put` "falls and lies"; nothing lets a liquid spread | 2: a law is missing |
| 4 | A lead roof melts and drips into the room below | `melts` is data; where the melt runs is not said | 2: the same gap |
| 5 | A mod's wind buries a house in sand for an hour | Move lifts it, it lies as kg; when kg become a block is only in the rough core | 2: a sentence is missing |
| 6 | A player fills a gas room with blocks, or water runs in | the space is gone; no text says where its gas goes | 2: principle 3 needs a rule here |
| 7 | 1 Mt seen from 4 km | Front with a top speed | 2: three seconds late by its own curve |
| 8 | A street of 300 joined houses loses one | one building is one island, answered as a whole | 2: right in form; size and cost never tried |
| 9 | A sealed iron boiler over lava | Warm, steam, Flow, Press, Bear | 3 |
| 10 | A gas that smothers a fire is let into a cellar | Flow thins the oxygen, Turn stops | 3 |
| 11 | A fireplace with a tall flue | Flow with the air's weight; the hearth is a source | 3 |
| 12 | A mob carries a block out of a bridge that is falling | awake, so it is a loss like any other | 3 |
| 13 | A builder restores a house with an editing tool while the blast is late | an input with its tick; the log knows it is not that very block | 3 |
| 14 | A house stands across a claim's border, one half guarded | refused blocks are solid for that deed; the rest hangs on them or falls | 3 |
| 15 | A hopper empties a chest that is about to fly | contents are taken as at the write | 3 |
| 16 | A boat rams a stilt house | the mod gives a push; Bear | 3 |
| 17 | A notch at the foot of a tall chimney | Bear, Move; at the tower's foot the step hardly matters | 3 |

One 0, seven 2, nine 3.

## New questions, answered from the documents only

| # | Question | Answer the texts give | Judged |
|---|---|---|---|
| 1 | My friend's house is 5 % weaker. His fell, mine stands. Why? | "one law, different strength" | fails: near the limit it is the step, and no text says so |
| 2 | Will spilled petrol run downhill? | none; only water is given to the game | fails, and the limits do not list it |
| 3 | How much ash makes a block? | none | fails |
| 4 | I wall up a room full of gas until no space is left. Where is the gas? | none | fails |
| 5 | Why does the big wave come later than in films? | none; the cap stands as a guess for waiting only | fails |
| 6 | How long until all has fallen after 5000 TNT? | later, never less; the cost is open | honest, but no number |
| 7 | Can I switch it off in my world? | yes, for each of our mods and each world | good |
| 8 | My blast and yours hit one wall. Who did it? | the greater share is named, `why` lists all | good |
| 9 | Does a stranger's far nuke slow my small blast? | until the land is read, up to 50 ticks measured on a stand-in; then no | good |
| 10 | Is wet wood harder to light? | yes, the water must boil first | good |
| 11 | How do I mend a cracked wall? | replace the cracked blocks; `read` shows them | good |
| 12 | Do thicker walls help? | yes, by the joints; "load" can be read | good |
| 13 | Will villagers be hurt twice by two of our mods? | no, once, by one table | good |
| 14 | Can two players see different ruins? | no, the server decides | good |
| 15 | Must my friend have the same version? | the same major version | good |
| 16 | Has anyone seen it work in the game? | no, nothing is built | honest |

Five of sixteen have no usable answer.

## Disagreements between the texts
1. **At rest or in time.** Section 3 of the foundation: after a blast "first at rest, and only if in doubt followed in time". Section 6: only where nothing but matter is gone; blows go "in time at once". The price of a late burst ("0.2 to 0.5 s a dense chunk, reckoned from [sift]") rests on that early exit, which by section 6 is closed to walls that took a blow.
2. **"T2 passes for four of five buildings"** (proof.md). `Same` turned three buildings; four stay within 3 % at half the step, at one strength only. It did not try ten orders of building or a move of 10⁷ blocks.
3. **The fallback contradicts its own table.** Section 10 offers steps of 1/20 s for great buildings. `timed.txt` shows such a step moving five storeys from 626 to 498 blocks.
4. **"196 of 196"** (owner.ru.md) counts 48 runs under the rejected waiting rule. The foundation says so only about a lateness number.
5. **Stale rows in proof.md:** S13 still says "exchange numbers" and S15 "reaches". Both ideas were thrown out.
6. **The earthquake** is told to the owner without saying that it used a building over three times as strong as the one in the falls.
7. **Limits.** The owner's list leaves out that gas does not gather under a ceiling, that masts do not buckle, and that the network bounds how many falls can be shown.
8. **The count of 25** things to say leaves out what reads an answer. The contract has 50 methods, and the exam's limit is "public calls".

**Marked P but not shown:** Bear "in time" as a settled course of a fall; the waiting rule with guards and the game's changes; an account of joules and newton-seconds. The other P marks I checked hold within the limits proof.md writes beside them.

## Against the owner's words
- *"One proven system."* One system, yes. Proven, no: its laws have never run together, and its solid law has the fault above.
- *"So that nothing breaks later."* The border serves this well: the solid can be replaced without touching a mod.
- *"Unshakeable, so that I do not break it with one question."* Not yet: questions 1 to 5.
- *"1 TNT, 5000 and a nuke by one system."* One in form. Costs miss the marks of section 10 by about 2 to 11 times, as the design says.
- *"No made-up limits."* The two top speeds are such limits. What a piece loses at its cap has no name in the account.

## Open points, worst first
1. **The fall depends on the step.** Make a joint lose strength by energy or by time, not by step. Then show five buildings at ten strengths and three steps: within 3 %, with the strength at which a building begins to fall moving by no more than a few per cent. Put this into section 10 and into "what would make us begin again". Step 0a must not tune strengths before this: it would tune the step.
2. **Front, air and solid have never met.** Run one charge in one house with the real three before step 0a is called passed.
3. **The trials before acceptance are missing** (X11). Steps 0 and 1 may go on as trials only.
4. **Rest or time after a blow:** choose one rule, and reckon the cost of a burst again without the early exit if it is closed.
5. **The waiting rule that stands** must run once with islands, late guards, the game's changes and slow reads together.
6. **Top speeds:** let the front keep its own arrival time, or name the delay as a limit. Say where the lost push of a capped piece goes.
7. **Missing sentences:** liquids that are not the game's; when lying kg become a block; gas whose space is filled.
8. **S27** needs a layer under the ceiling or an honest 2, which costs the pass.
9. **Account:** test joules and newton-seconds, not only kilograms.
10. **Texts:** the eight disagreements above; the torch scene should do what its title says.
11. **Cheap gain:** a player's pocket in the log takes the kill test from 15,796 faults to none.
