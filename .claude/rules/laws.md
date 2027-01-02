---
paths:
  - "mod/laws/**"
---

# The engine of consequences (`mod/laws`)

The design: `docs/design/laws/foundation.md` on `claude/laws-lead`. Here: what the code is and how to put a part into it.

- **Nothing but the JDK is on its class path,** and its build fails when something is. Its classes lie in the effects library's jar and every part of that library sees them. What the laws share with today's code (`Material`, `Shock`, `Stuff`, `Cut`, `Cells`, `Break`) lives here under its old package: one home.
- `v1` the language. A name there changes only before it is frozen and by who holds `mod/laws`. `Values` is the engine's own.
- `core` the account: knows no law. `Engine` hears lines (`Line`), hands out steps (`work`, any thread) and says what is due; `Journal` is the log and the record, one for a dimension; `Writer` does what is due to the game's blocks. Time, waiting, islands, guards and land come from here alone. Nobody else keeps state.
- `seam` one interface for each solver (`Front`, `Air`, `Heat`, `Solid`, `Motion`) and `Struck`, in which front, gas and solid meet at one building; `Facts` is the game's data. **To put a solver in:** implement it, pass `SeamTest` with it, say it in `Solvers`. An interface that does not fit is changed here, in agreement with who holds `mod/laws`.
- `src/law` the laws themselves, as `laws-lead` proves them: **never edited here**. `tools/laws_take.sh <commit>` takes a new state (the one in use: `src/law/commit.txt`) and shows what moved in the twenty buildings; a fault goes to `laws-lead` with its smallest case. `Doors` (package `ua.zentix.destruction.law`) puts them behind the seam.
- Stuffs given to the laws are `even()`: today's way varies strength by place, and a house that is moved would fall otherwise. What a guard keeps is form `FIRM`, never `UNKNOWN`, which the front goes through as through air.
- `plain` stand-ins: no look, balance or speed is judged on them. Each leaves with its real one.
- `run` joins the two: what comes to some land in a tick goes to its solver, what he answers is given and taken on the account. A step is a pure function: it reads through `Step`, which throws when something is missing and is then begun anew, so never catch `RuntimeException` there and keep nothing of a step.
- **A building is answered once, whole, and goes by its plan** (`Mails.Awake`): the answer reaches seconds ahead, `Goes` wakes it in each tick in which something leaves, and only the step that `Goes` came to carries it out. A step owns all that hangs together *now* with what it touches: rubble or a player may have joined two buildings since.
- **Rubble** is what a step laid (`Step.loose`, by ticks): it is none of the building it lies on, is asked alone by the solid without gas, and looks for its hold again (`Rest`) when the block under it goes.
- **What is said ahead is worked ahead** (`core/Ahead`): a worker with nothing due plays coming gifts through on copies. Nothing of it is kept but `run/Answers`, which takes an answer again only if the building, what comes to it and every block the law looked at are the same. So give a burst as soon as it is known; `Line.Off` with its deed calls it off, and given again it has moved. The hole of a charge that touches is `Run.bored`, for the tick before the burst.
- **Falls are flown outside** when `Run` is made with `outside`: what comes loose is a `Loose` with its contents in the writer's hand. Whoever flies them asks `Engine.aloft()` each tick, and after a start again, and gives `Run.landed`, `dropped` or `shattered` for each once, `Run.knock` for what it strikes: inputs of the log like a guard's answer, so the blocks hang on the flight, but nothing is lost or twice. No law of support runs outside: what falls is the engine's to say. Without `outside` a stand-in drops every block straight down.
- Every question to a guard is a way to the world's thread and back, a tick: a step asks for all it will need in one call (`Step.kept` by deed).
- The outer layer (the one place that names Minecraft) implements `Writer.Game`, `Journal.Disk` and `Ground`, and tells lines. Codes are its own table of names, stable for the life of a save; 0 is nothing. **Before a chunk's file is written the disk's thread calls `Journal.sure()`**, after `saving` was told.
- Anything a law decides: `StrictMath` or plain sums in a fixed order, sorted by what it says and never by where in the world it is; no clock, no `HashMap` order, no chance but from the cause.
- **Checks:** `./gradlew :laws:test` (half a minute); after a change of `core` or `run` also `laws/trials.sh`: any order, 1 to 8 threads, stops, a cut before every write, and controls that have to notice. `Trials ahead`: what is foreseen changes nothing; `Warned`: what a warning is worth.
