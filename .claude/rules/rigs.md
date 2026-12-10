---
paths:
  - "tools/**"
  - "mod/src/devtest/java/ua/zentix/incoming/rig/**"
  - "mod/src/devtest/java/ua/zentix/incoming/stress/**"
---

# Rigs, multiplayer, nested KWin, full-pack client

## Laptop jobs and memory
- Heavy laptop jobs go through `tools/laptop_job.sh` (own systemd service; `--gpu` waits for Artem's game to close and
  leases the GPU; `--soft` vanilla clients run at idle CPU priority; each job has a memory ceiling). Full-pack jobs (≈12
  GB, `--full --acceptance`) run singly; GPU-free jobs may overlap within 32 GB; fix excess use in code.
- A lost GPU (the NVIDIA driver stops answering under load: `NV_ERR_RESET_REQUIRED` in the kernel log, `nvidia-smi`
  fails) recovers only by reboot, and further clients on it end in a frozen screen (the dGPU drives the panel). New GPU
  clients and each bench client check it (`gpu_lost` in `gpu_lease.sh`, `gpu_lost()` in `stand.py`) and stop with 69 (callers keep the code): tell the lead, never
  retry; Artem reboots.
- All agent work (missions, delegate runs, `laptop_job.sh` jobs, units agents start) shares the user unit `agents.slice`
  (MemoryMax/MemorySwapMax, no MemoryHigh). Without it systemd-oomd kills the cgroup with most swap, always the Claude
  desktop app: a `java` started directly from an app session counts as the app, so heavy runs never start directly.
- `/tmp` is a RAM tmpfs (16 GB): large clones, instance copies and frames go to disk (ignored `mod/run/`), temporary
  files to `$TMPDIR` (on disk in agent units).
- The rig runs the tree's `build/classes`: never compile in that tree while it runs (a queued GPU job starts later on
  whatever is compiled then).

## Isolation
- Test servers listen on loopback only (`server-ip=127.0.0.1`, free port from `tools/free_port.py` in `stress.sh`,
  `mp_scenario.sh`): scanners find a 0.0.0.0 server with `online-mode=false`. `rig/LoopbackGuard` crashes the server
  (before world load; a LAN world on tick) on a non-loopback socket, including Sable's UDP channel and NeoForge LAN
  advertisement (`advertiseDedicatedServerToLan`, multicast 224.0.2.60:4445), which scripts disable via
  `tools/rig_config.py`. `/publish` opens a LAN socket on every interface: the guard stops the server and the client
  sits in the menu, so take wrappers stop on a guard line or a silent log.
- Gradle's file-lock UDP socket binds 0.0.0.0, so Gradle only prepares: `./gradlew rigLaunch -PrigRun=<run… task>
  -PrigOut=<name>` writes `build/rig/<name>.sh` (java, copied MDG @files, classpath, directory, environment and `-P`
  values captured at preparation); the game runs without a live Gradle.
- Each rig/multiplayer server and client has its own session (`tools/rig_procs.sh`: `rig_spawn`, `rig_trap`): the client
  JVM is a grandchild of the wrapper (xvfb-run, nested_kwin → dbus-run-session → kwin), so killing the wrapper orphans
  it. Script exit (completion, error, Ctrl+C, TERM) sends TERM, then KILL after 20 s (a second Ctrl+C does not
  interrupt), then exits with the same signal; only sessions with `INCOMING_RIG_TAG` are stopped (PID reuse).
- Stop background scripts by PID: `pkill -f <pattern>` also matches and kills your own shell.
- Test clients never open host audio: `PIPEWIRE_REMOTE`/`PULSE_SERVER` point to nonexistent sockets (`nested_kwin.sh`
  and the `xvfb-run` path); OpenAL's "wave" driver writes scenario audio to a file. New launch scripts do the same.
- Nested KWin only via `tools/nested_kwin.sh` (own `dbus-run-session` bus and `XDG_*_HOME`): on the shared bus it
  registers with the desktop's kglobalaccel and on exit disables all Artem's KWin shortcuts (Alt+Tab), and writes the
  shared kwinrc. Check `busctl --user call org.kde.kglobalaccel /component/kwin org.kde.kglobalaccel.Component isActive`
  stays `true`. Its bus starts no services (`tools/nested_kwin_bus.conf`): `XDG_RUNTIME_DIR` is shared, and an activated
  xdg-document-portal unmounts the host's `/run/user/1000/doc`, breaking Flatpak apps (Prism: "bwrap: Can't find source
  path …/doc/by-app/…"; fix `systemctl --user restart xdg-document-portal.service`). Check `findmnt /run/user/1000/doc`
  is the same before and after.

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

## Full-pack client (`tools/prod_client.py`)
- The host pack (zentixua/open-skies-friends, with Sinytra Connector) does not start in a Gradle run (Connector needs
  the launcher file layout: "Could not determine clean minecraft artifact path"). `prod_client.py` uses Prism's
  libraries and ForgeWrapper with an instance copy in `mod/run/prod`. Each take overwrites `logs/run.jfr` and `gc.log`:
  copy them out per take. LSS serves single-player only with `--prop lss.test.integratedServer=true`.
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
