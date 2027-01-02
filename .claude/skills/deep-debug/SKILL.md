---
name: deep-debug
description: "Lag, freezes, FPS drops, a picture that looks wrong for an unknown reason, memory that does not come back, bugs from Artem's game or odd mod behavior. RenderDoc (why this pixel), Nsight (what holds the card), spark and JFR (what the threads do), Eclipse Memory Analyzer (who holds the memory), logs and replays: plan a run that answers the question at once, name the cause with a number, then fix that cause."
---

# Deep debug

Measure before fixing. Plan each run to answer its question in one go: think "if my hypothesis fails, what will I
need?" and record that too, because a "measured, not enough, rerun" loop costs hours. Use it for lag, freezes,
stutter, FPS drops, graphical artifacts, crashes and behavior that does not match expectations; an approved change
without a problem needs none of it.

- **Name the cause with a number** (ms, share of samples, tick, chunk, stack, class); without one it is a hypothesis
  and is called that.
- **Check the gauge measures what you think** (traps below); make sure every probe actually recorded.
- **Separate layers:** our code, vanilla, other mods, GC, host; server or client; CPU or GPU; inside a tick or between.
- **Truth from outside:** check world state directly (`getChunkNow`, NBT of a world copy, packets), not only our
  counters, and measure each term separately: the first "cause" is often a different term.
- **Fix the root,** add a test that catches a recurrence, and compare before/after on the same rig.

Start in the running game (skill `client-runs`): reproduce, profile there, swap the cure in, try again.

## Server: ticks, freezes, stutter
- A JFR recording of a client or a server holds our mods' own events too (orders, flights, blasts, falls, fires, ticks over the budget): `jfr print --categories Zentix <file>.jfr`.
- **spark** first: `spark tickmonitor`, `spark profiler start --only-ticks-over 60`. tickmonitor measures from tick start to tick start, not a tick's length.
- A dedicated server: `./gradlew runServer`; on netcup for heavy worlds (skill `game-servers`), never the play servers. JFR's
  `ExecutionSample` barely works in the cloud VM; async-profiler's `ctimer` does.
- Gradle runs without hot swap keep a JFR ring of the last 30 minutes (`<run dir>/run.jfr` on exit, `jcmd <pid> JFR.dump name=incoming filename=…` at
  once) and `gc.log`; `INCOMING_JFR=profile` for more detail. An OutOfMemoryError crashes the run; the recording is then `hs_err_pid*.jfr`.
- The mod's log (`logs/debug.log`): "Mod work over 30 s", "Server thread stalled" with stacks, "Can't keep up", ruin and autosave lines; `-Dincoming.nukeDiag=true` for the nuke.
- Stacks at the moment itself: plain `jstack`, never `-l` (it walks the heap at a safepoint, 115-250 ms).
- **Memory that does not come back:** first whether all work has settled (what a strike still owes is no leak), then two dumps of the live objects, before and after,
  and who holds the difference: `tools/heap.sh dump <pid> a.hprof`, `tools/heap.sh grew a.hprof b.hprof` (Eclipse Memory Analyzer; `ask` for one dump). The game stands
  still while it is dumped: never during a film or a measurement. A dump and its report hold logins: never shared, deleted after the answer.
- Split Server thread samples by whose code it is (ours by class, chunk loading and saving, light, network, other mods by package), long ticks apart from
  normal ones, and by how many coincide with GC.

## Client: FPS, graphics, shaders
- `tools/dev_client.sh probe '<strike>' --profile` on a card: FPS and longest frame by second, what the threads did in long frames.
- GPU time per pass: `LayerTimes` (F3); exact with `-Dincoming.fx.drain=true`.
- An OpenGL error in the log names no caller: `JAVA_TOOL_OPTIONS=-Dincoming.gl.errors=true` before the start of any development client tells each with its Java calls (`GL ERROR n`, devtest `GlErrors`).
- **A wrong pixel** (spot, hole, band, too dark, too thick): capture the frame with RenderDoc and ask it, a good neighbour beside; name the term that
  differs, then fix. Turning knobs and judging frames again is guessing.
  ```sh
  export INCOMING_JAVA_WRAP="$(tools/renderdoc.sh wrap)"   # before the start of sandbox.sh or dev_client.sh; the first time it downloads RenderDoc
  tools/renderdoc.sh take a.rdc                            # the running game's next frame
  tools/renderdoc.sh ask a.rdc layers 322 195              # which draws changed this pixel, from what to what
  tools/renderdoc.sh ask a.rdc at <event> 322 195          # that draw's shader, uniforms, and what its textures hold there
  tools/renderdoc.sh ask a.rdc save <event> <texture> x.npy   # a whole texture or volume (the smoke's cells) as numbers
  ```
  It knows passes and textures, not strikes: whose smoke and how much was given is in the `[matter]` log lines. For a flicker or a jump take
  the frames in a row (`take a.rdc 2`) and compare the same place in both.
  Such a client sees no network, so a changed class needs a restart; shaders and textures alone still go in by `swap`.
  Works on a card and without one, Photon and Voxy included; not on a rented card (VirtualGL presents no frame). On a card take first, stop the game, then ask (both do not fit its memory);
  a city at 1920x1080: up to 0.8 GB a frame, 30-50 s an answer. On the CPU an answer takes minutes: a small window (`--size 640x360`).
  More (steps of a compute shader): RenderDoc's Python API, `run`.
- **A costly pass, before it is made faster:** ask the card what holds it (Nsight's GPU Trace; the passes of the matter engine and of a nuclear ball's light have names).
  ```sh
  export INCOMING_JAVA_WRAP="$(tools/nsight.sh wrap)" INCOMING_CLIENT_JVM=-Dmatter.names=true   # before the start of dev_client.sh
  tools/dev_client.sh cmd 'tick freeze'      # at the second in question: take twice, traces of a frozen frame differ by up to 10 %
  tools/nsight.sh take <new folder>          # 5 s; `show <folder>` prints the table again
  ```
  A frozen world draws but does not step: the passes of a step need a take of the running one.
  In % of the most the card can do: `shader` (`alu` its arithmetic) high: too much to compute; `vram` or `L2` high: memory, smaller textures or fewer reads;
  `threads` high and `shader` low: threads wait, `tex`, `L2` and `vram` say for what; `regs` near 100: too many values kept, no more threads fit; `empty` high with
  `regs` low: too little work at once, short runs with waits between them or a few long rays at the end. Fix that one, then compare the pass's time by
  `-Dmatter.passes=true` (there the second `march` is `front`). Its ms compare only with each other, and only uncapped: under a frame cap the card slows down.
  All 153 measures: `BASE_UNLOCKED/*.xls` (tab-separated text). No network either, as under RenderDoc. A rented container keeps the card's counters closed: no trace there.
- More work or slower work on a thread: `perf stat --per-thread -e instructions:u,cycles:u` joined with the frame log.
- A cloud that pops or vanishes: `tools/dev_client.sh smoke on`, against the source's law. AMD's compiler: `tools/amd_shader_check.py`; registers of the smoke's drawing: skill `smoke-lab`.
- Traps: Dynamic FPS caps at 15 after 300 s idle; `nukeDiag` costs 170-190 ms/s as the wave arrives; in single player the server shares the client's CPU.

## A bug from Artem's game
His whole log of the session with rotated ones and `crash-reports` (`tools/logscan.py --since HH:MM`, `tools/logtime.py`), a copy of the world (never the
original), his position and mode over time, the jar's sha256 and the pack version. A Flashback replay gives mode, positions and time too. The log is in Warsaw
time, file times in UTC. Repeat it in the dev client in a copy of his map.

## Behaviour
Log each object's tick, state and the reason of its decision; compare the world itself with what the mod believes; write the GameTest that fails before the
fix.

Tell Artem in Russian the cause in one sentence with a number and what we fix; tables go to the PR.

## Gauges that lie
- Lag a bulk sender adds to game packets on one connection is the socket's unsent bytes at line rate plus `rtt` minus
  the base round trip, never `rtt` or `notsent` alone: with `tcp_notsent_lowat` the same queue leaves `notsent` (0 KB)
  and appears in `rtt` (300 ms+ on an LTE rig while LSS streamed). Compare runs only with the other senders' wire rate
  beside it: LSS's traffic in the same phase differed 3× between runs. Mod payload sizes are not wire bytes: Voxy
  chunk sections compress 5.7× on the connection.
- JFR names the client's render thread `main` (its OS name, in its log, `/proc` schedstat and `top`, is `Render
  thread`); filtering JFR samples by `Render thread` finds none. Render-thread stall stacks carry Mojang's line numbers:
  map them with `javap -l -c` on the runtime class (work.md), never on the decompiled sources. JFR samples only a few
  threads per period, so with the client's dozens of busy threads its render-thread sample count is a small, uneven
  fraction of wall time: use it for shares inside the thread, never for milliseconds. Per-frame cost comes from
  `probe`.
- A frame log with `-Dincoming.fx.drain=true` includes `LayerTimes`' drain frame, `glFinish` at every pass mark once
  every 2 s: at a 300 kt burst it cost ~150 ms against 42 ms frames. Measure frame time without the drain; take pass
  shares from a separate drained run. F3 never drains.
- The probe's per-frame GPU ms (GL timestamps) counts the GPU's idle gaps while the render thread waits for a core:
  at a 1 Mt city front frames showed 57–61 ms "GPU" at 8–46 % `nvidia-smi` utilisation, CPU-bound. Read GPU utilisation
  and the thread's run-queue wait (schedstat) before calling frames GPU-bound.
- A JIT burst at an event is mostly recompiles, not warm-up: split C2 compile time in the window by each method's
  history in the compile recording (first compile; recompile after a recorded `jdk.Deoptimization`; recompile without
  one: cold code flushed after `CodeCache GC Threshold` collections, or a dependency invalidation, `-Xlog:codecache*,
  dependencies`). At a 1 Mt city front 70–78 % of 20–27 CPU-s of C2 in 4 s were recompiles. Our own long methods compile
  to units 50× their bytecode (`javap -c` sizes): a 2,550-byte one recompiled at 100–135 kB each time.
- **The whole machine crawls** (a laptop held back by its power supply or heat), and every pass and thread looks guilty in turn: long frames with stacks all over the tick, the card at 0 % in them, then a second or two at 100 % with a third of its usual watts
  and a lower clock. A strong sign is thread time, not wall time: a young collection of the usual size in `gc.log` with `User=` tens of times its neighbours' (11.8 s against 0.2). `[matter] … ms of the graphics card in a frame: FLOOR` then names a
  slow card, not dear smoke: compare the `gpu=` of the `[matter]` lines outside such seconds. On the machine: `nvidia-smi --query-gpu=power.draw,clocks.sm,clocks_event_reasons.active --format=csv -lms 200` beside `/proc/cpuinfo`'s MHz: only that proves it.
- `MinecraftServer.getTickTimesNanos` misses work done in `ServerTickEvent.Post`: take tick cost from spark
  tickmonitor or tick-start intervals. GC-log "Reaching safepoint" lines inside ZGC concurrent phases are not game
  stops: game threads keep running.
- When the data looks clean but the player still sees the defect, probe the exact drawn output first (the per-frame
  value of the string or pixel he sees).
- A bug from Artem's game: his Flashback replay (instance `flashback/replays`, copy first) is a data source: the login
  packet gives the game mode, snapshots `set_time`, `move_entities` positions; read where he stood and when.
- Shader probes: in the dev client the cloud ages once, then `/tick freeze`
  holds it; each edited shader goes in by `tools/dev_client.sh swap` (F3+T); after toggling a mode wait ~80 ticks (temporal history); a
  probe channel writes one term's value as the pass's output with alpha 0.
