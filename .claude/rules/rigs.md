---
paths:
  - "tools/laptop_job.sh"
  - "tools/power_mode.sh"
  - "tools/gpu_lease.sh"
  - "tools/nested_kwin*"
  - "tools/soft_gl.sh"
  - "tools/stray_clients.sh"
  - "tools/rig_*"
  - "tools/test_rig_procs.sh"
  - "tools/free_port.py"
  - "tools/stress.sh"
  - "tools/mp_scenario.sh"
  - "tools/prod_client.py"
  - "tools/x11_record.py"
  - "tools/clip_check.py"
  - "tools/headless_mods.py"
  - "tools/probes/**"
  - "tools/{sandbox,client_scenario,dev_client}.sh"
  - "tools/test_{gpu_lease,sandbox,stray_clients}.sh"
  - "tools/{stand,look_gate,laptop-jobs,media,clips,replayscan}/**"
  - "tools/trailer/record.sh"
  - "mod/src/devtest/java/ua/zentix/incoming/rig/**"
  - "mod/src/devtest/java/ua/zentix/incoming/stress/**"
---

# Rigs: laptop jobs, GPU lease, isolation, multiplayer, a copy of a player's pack

Commands and catalogs: skill `client-runs`.

## Laptop jobs and memory (`tools/laptop_job.sh`)
- Heavy laptop jobs go through `laptop_job.sh`: its own temporary systemd service (not in the Claude group), the laptop
  does not sleep (no sleep inhibitor where none is allowed: a server), no queue, everything stopped on exit.
  TERM/Ctrl+C/HUP on the script, an `ssh -t` link dropping or its systemd-run killed stops the service: the client never
  outlives the command.
- Gradle in a job or unit runs `--no-daemon`: a daemon started by an agent's turn dies with that turn, and a build that
  joined it fails ("daemon disappeared unexpectedly").
- The command runs in the job's own unit: environment set on an outer systemd-run does not reach it (a script
  re-invoking itself passes its mode as an argument).
- Every job has a memory ceiling from measured unit peaks (`--ceiling <mode>`): 10 GB + 4 GB swap; `--full` (a copy of a whole pack,
  ≈12 GB) 20 GB and only with `--acceptance` (said on purpose: the mod is tested without a pack; refused with 2 without it, counted as a `take` row in the
  load log); `--soft` heap + 2 GB without swap, `CPUWeight=idle`. Past it the unit stops itself ("memory ceiling …
  reached"); `INCOMING_JOB_MEM`/`INCOMING_JOB_SWAP` for one job. Full-pack jobs run singly; GPU-free jobs may overlap
  within 32 GB; fix excess use in code.
- A `--soft` start is refused (75) when available memory, less the unused ceilings of running CPU clients, cannot hold
  its ceiling plus a 4 GB reserve; the check holds a lock until the unit exists, so simultaneous starts cannot both pass.
  Gradle preparation (`rigLaunch`, `swap`) is ordinary build work outside the ceiling.
- All agent work (missions, delegate runs, jobs, units agents start) shares the user unit `agents.slice`
  (MemoryMax/MemorySwapMax, no MemoryHigh; laptop-agents sets one ceiling): a job killed because it is full says "agent
  work memory … is full". Without it systemd-oomd kills the cgroup with most swap, always the Claude desktop app: a
  `java` started directly from an app session counts as the app, so heavy runs never start directly.
- Task load: at stop (`ExecStopPost` `laptop_job.sh --account`) the unit's CPU goes to the load log (`cpu` row, task =
  `DELEGATE_TASK`; job and task names only, never arguments); laptop-agents mission-load sums it.
- Where systemd is not init (cloud container) a non-GPU job runs as a plain child in its own group: no unit or ceiling,
  the container's limit is it.
- `/tmp` is a RAM tmpfs (16 GB): large clones, instance copies and frames go to disk (ignored `mod/run/`), temporary
  files to `$TMPDIR` (each job's own on disk, removed at stop).
- The rig runs the tree's `build/classes`: never compile in that tree while it runs (a queued GPU job starts later on
  whatever is compiled then).

## GPU lease (`tools/gpu_lease.sh`)
- One GPU, one session with a picture: a written rule does not stop concurrent GPU jobs and process semaphores (`sem`,
  `ts`) do not hold the GPU between frames while editing, hence a lease. The owner is the delegated task
  (`DELEGATE_TASK`), else found by the tree `wt-<S>…`. Running work extends it; without work it expires in 10 min.
- A client on the GPU holds the client lock (`nested_kwin.sh`). Another session: refusal 75 "GPU held by <owner>
  (<tree>), since <time>"; a client already running, even the session's own in another tree: 75 "client running on GPU
  …"; a live nested KWin without the lock (a launch bypassing the lease): busy, since a client outside the lease would
  displace the leased one. `nested_kwin.sh` refuses a second KWin on the same socket (it would crash the first).
- `--wait`: a fair FIFO queue (`$LEASE.queue`; without it a waiting `start --wait` can lose the GPU to each newer
  session in turn): a free GPU goes to the first waiter; without `--wait` a queued free GPU
  cannot be taken ("waiting: …"); the queue never evicts the holder, an interrupted waiter removes itself. A holder past
  its turn (`INCOMING_GPU_TURN`, 30 min) with a waiter queues its new takes and yields after `INCOMING_GPU_YIELD` (90 s)
  without work. At most `INCOMING_GPU_QUEUE_MAX` (2) other sessions wait; a newcomer beyond is refused (75): a driver
  retries a refused `--wait` job and watches the client job itself, never only its server.
- Every measurement on the laptop is taken in the balanced power mode (the white light, Artem's rule): the quiet mode cuts
  the card from 80 to 50 W silently, and numbers of two modes do not compare. `laptop_job.sh --gpu` sets it, says the mode and the card's
  limit at start and end (write both beside the number) and puts Artem's own mode back; "do not count" in its output
  voids the run. A runner past `laptop_job.sh` calls `tools/power_mode.sh begin|check|end` itself.
- `laptop_job.sh --gpu` waits until Artem's game is closed; his game starting during the job (polled every second)
  stops it: "Artem's game started at T: job stopped", exit 75. `artem_playing` is java in his instance's folder or in
  the Prism group, never a command-line match.
- Shared slots (`gpu_slot_take`, `INCOMING_GPU_SLOTS` 3, `$LEASE.slot<N>` locks plus a shared hold of the client lock,
  so the kernel refuses any exclusive client beside them): vanilla clients side by side, never while the lease is held
  or queued for, never waiting (busy admission falls back to the CPU). The exclusive side sees slot holders as busy and
  waits for them: a measurement never shares the GPU. A shared client stops with its whole process group when Artem's
  game starts (75, slot freed; a restart lands on the CPU); a CPU client keeps running.
- A nested KWin on a `wayland-incoming-soft-…` socket is a CPU session, not a GPU client: the socket name is how the
  lease tells them apart (kwin_wayland has file capabilities, its environment is unreadable). Units and sockets carry
  `tree_id` (tree name cut to 40 bytes and a path hash).
- On the laptop a CPU client takes Mesa's GLX (`__GLX_VENDOR_LIBRARY_NAME=mesa`): GLVND otherwise hands it the NVIDIA
  vendor Xwayland names, and NVIDIA ignores `LIBGL_ALWAYS_SOFTWARE`.
- While a client holds the lock, each renewal appends a `gpu` row (utilization) billed to its `DELEGATE_TASK` to the
  load log (`DELEGATE_LOAD_LOG`, default `~/.local/state/delegate/load.tsv`). Test: `test_gpu_lease.sh`; review
  probes kept as regression tests: `tools/probes/`.
- A lost GPU (the NVIDIA driver stops answering under load: `NV_ERR_RESET_REQUIRED` in the kernel log, `nvidia-smi`
  fails) recovers only by reboot, and further clients on it freeze the screen (the dGPU drives the panel). New GPU
  clients and each bench client check it (`gpu_lost` in `gpu_lease.sh`, `gpu_lost()` in `stand.py`) and stop with 69
  (callers keep the code): tell the lead, no retry before Artem reboots; other work goes on.
- A fault of the card (`NVRM: Xid` in the kernel log) during a `laptop_job.sh --gpu` job stops that job at once: "the card failed: …", exit 69. It is
  no reason to stop the work or ask Artem (he knows this card fails): if `nvidia-smi` answers, let it cool and run again, noting the fault beside
  the numbers; if the GPU is lost, tell him it needs a reboot and go on with what needs no card.

## Isolation
- Test servers listen on loopback only (`server-ip=127.0.0.1`, free port from `tools/free_port.py`): scanners find a
  0.0.0.0 server with `online-mode=false`. `rig/LoopbackGuard` crashes the server (before world load; a LAN world on
  tick) on a non-loopback socket, including Sable's UDP channel and NeoForge LAN advertisement
  (`advertiseDedicatedServerToLan`, multicast 224.0.2.60:4445), which scripts disable via `tools/rig_config.py`.
  `/publish` opens a LAN socket on every interface: the guard stops the server and the client sits in the menu, so take
  wrappers stop on a guard line or a silent log.
- Gradle's file-lock UDP socket binds 0.0.0.0, so Gradle only prepares: `./gradlew rigLaunch -PrigRun=<run… task>
  -PrigOut=<name>` writes `build/rig/<name>.sh` (java, copied MDG @files, classpath, directory, environment and `-P`
  values captured at preparation); the game runs without a live Gradle.
- Each rig/multiplayer server and client has its own session (`tools/rig_procs.sh`: `rig_spawn`, `rig_trap`): the client
  JVM is a grandchild of the wrapper (xvfb-run, nested_kwin → dbus-run-session → kwin), so killing the wrapper orphans
  it. Script exit (completion, error, Ctrl+C, TERM) sends TERM, then KILL after 20 s (`RIG_GRACE`; a second Ctrl+C does
  not interrupt), then exits with the same signal; only sessions with `INCOMING_RIG_TAG` are stopped (PID reuse).
- Stop background scripts by PID: `pkill -f <pattern>` also matches and kills your own shell.
- Test clients never open host audio: `PIPEWIRE_REMOTE`/`PULSE_SERVER` point to nonexistent sockets (`nested_kwin.sh`
  and the `xvfb-run` path); OpenAL's "wave" driver writes scenario audio to a file. New launch scripts do the same.
- Nor the microphone: Simple Voice Chat opens it through ALSA past both of these, even with `disabled=true`, and every
  program of the laptop's owner loses it. `tools/headless_mods.py` leaves the mod out of the copy; any other start of the
  whole pack on the laptop does the same.
- Nested KWin only via `tools/nested_kwin.sh` (own `dbus-run-session` bus and `XDG_*_HOME`): on the shared bus it
  registers with the desktop's kglobalaccel and on exit disables all Artem's KWin shortcuts (Alt+Tab), and writes the
  shared kwinrc. Check `busctl --user call org.kde.kglobalaccel /component/kwin org.kde.kglobalaccel.Component isActive`
  stays `true`. Its bus starts no services (`tools/nested_kwin_bus.conf`): `XDG_RUNTIME_DIR` is shared, and an activated
  xdg-document-portal unmounts the host's `/run/user/1000/doc`, breaking Flatpak apps (Prism: "bwrap: Can't find source
  path …/doc/by-app/…"; fix `systemctl --user restart xdg-document-portal.service`). Check `findmnt /run/user/1000/doc`
  is the same before and after.
- `tools/stray_clients.sh` only reports (job units whose caller is gone, sandboxes and dev clients idle past the limit,
  other jobs over 12 h, client JVMs whose wrapper is gone; exit 1 when any): stopping a stray is its owner's call.

## Stress rig and measurement server
- `tools/stress.sh` (`MODS=run/ci-mods` in the cloud): server and three clients on 4 cores/16 GB; JVM limits in
  `build.gradle` (else the kernel kills a client). `INCOMING_RIG_JVM=artem` uses Artem's server JVM (8 GB, generational
  ZGC; only where memory permits); the collector is in the "server started" line. For ticks > 0.5 s the director logs
  the server stack: 35 s ticks in the cloud come from Sable (`PhysicsChunkTicketManager` loads chunks synchronously)
  while generation waits in the queue.
- Server without a panel: `./gradlew runServer -PserverDir=run/<name> -PmcModsDir=run/ci-mods` (after
  `tools/fetch_runtime_mods.py`), `advertiseDedicatedServerToLan=false`, RCON for commands. `forceload add` only queues
  tickets: wait with `execute if loaded`.
- Slow-line test without sudo: one user+network namespace (`unshare -U -n --map-user=$(id -u) --map-group=$(id -g)
  --keep-caps`, inside a `laptop_job.sh` unit) holds the `rigLaunch` server and client; `tc` shapes loopback (`prio`
  qdisc, `u32 match ip sport <server port>` to a `netem delay rate` band server→client, delay only otherwise), `sysctl`
  sets `tcp_congestion_control`/`tcp_notsent_lowat`. Sample with `ss -tin` (`bytes_acked`, `notsent`, `rtt`). netem
  delay is constant: model mobile jitter in a simulation.
- Tooling-test fake processes (a pretend `java`) are `#!/bin/bash` scripts of that name; a copy of `sleep` fails on
  GitHub runners (multicall coreutils: "unknown program 'java'").

## A copy of a player's pack (`tools/prod_client.py`)
To repeat a fault reported from a pack, or to film or read a recording made with one; never to judge the mod (AGENTS.md,
"The mod is tested by itself").
- The host pack (zentixua/open-skies-friends, with Sinytra Connector) does not start in a Gradle run (Connector needs
  the launcher file layout: "Could not determine clean minecraft artifact path"). `prod_client.py` uses Prism's
  libraries and ForgeWrapper with an instance copy in `mod/run/prod`. Each take overwrites `logs/run.jfr` and `gc.log`:
  copy them out per take. LSS serves single-player only with `--prop lss.test.integratedServer=true`.
- Every game copy for frames, takes and clips leaves out `tools/headless_mods.py` mods by jar mod id (Essential: its
  update and login prompt blocks a headless start); never the player's `mods/`.
- In the copy Dynamic FPS is off (`idle.timeout 0`): a laptop with a charge limit counts as "on battery", and after
  300 s without input the scene ran at exactly 15 fps.
- `--server` without a scenario stops at the resource-pack prompt (never joins): before `--no-copy` set the entry's
  `acceptTextures` byte to 1 in the copy's `servers.dat`; the `commands` scenario accepts the pack itself.
- `--video` copies Artem's `options.txt`; with `fullscreen:true` `x11_record.py` (exact `--size` only) records nothing
  after the menu: `--copy-only --dir D`, set `fullscreen:false`, then `--no-copy --dir D --video …`. `--video` is a
  diagnostic, never a clip: x11grab samples on its own 60 Hz clock (black, torn, frozen frames) and steals CPU (26 s
  nuke: 108 black, 16 torn, 199 frozen of 1559 frames, freeze up to 1.75 s; game at 1–9 fps vs 35–52 without it).
- Clips for Artem and players are Flashback exports (`tools/media/README.md`, `tools/replayscan` filming), each passed
  by `tools/clip_check.py` (no black/torn/frozen frames, constant clock, whole file, audio as long as video, decoded
  peak under −0.5 dBFS). Flashback's float loopback opens without `ALC_OUTPUT_LIMITER_SOFT`, so a 15 kt wave reaches
  +2.3 dBFS (1 Mt +2.4) and clips: delivered sound goes through
  `alimiter=limit=0.84:level=false:attack=1:release=50:asc=true` (−1.4 dBFS after AAC, loudness −0.3 LU).
