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
  - "tools/mp_scenario.sh"
  - "tools/prod_client.py"
  - "tools/x11_record.py"
  - "tools/clip_check.py"
  - "tools/headless_mods.py"
  - "tools/probes/**"
  - "tools/{sandbox,client_scenario,dev_client}.sh"
  - "tools/test_{gpu_lease,sandbox,stray_clients}.sh"
  - "tools/{media,clips,replayscan}/**"
  - "tools/trailer/record.sh"
  - "mod/src/devtest/java/ua/zentix/incoming/rig/**"
---

# Rigs: Artem's laptop, isolation, multiplayer, a copy of a player's pack

Everyday starts of the game: skill `client-runs`; they call these scripts themselves.
A long job started by an agent, a waiter in the card's queue too, needs a unit of its own (`systemd-run --user`): the agent's turn takes its children with it.

## Artem's laptop: jobs (`tools/laptop_job.sh`)
This section and the next hold only there; `dev_client.sh` and `sandbox.sh` do it by themselves.
- Heavy work on the laptop runs through it: a systemd unit of its own with a memory ceiling, no sleep meanwhile, everything stopped on exit. A `java`
  started straight from an app's session counts as the app, and running out of memory then kills the Claude app.
- Ceilings come from measured peaks (the script's header); `--soft` is a CPU client, refused (75) when memory is short. A copy of a whole pack needs
  `--full --acceptance` and runs alone. Past a ceiling fix the excess in code. All agent work shares `agents.slice`: "agent work memory … is full" means its sum.
- Gradle in a job runs `--no-daemon`: a daemon started by an agent's turn dies with it. The environment of an outer `systemd-run` does not reach the job.
- `/tmp` is memory there: clones, copies and frames go to `mod/run/`, temporary files to `$TMPDIR`.
- The game runs the tree's `build/classes`: while it is open, compile there only through `swap`.
- In a container without systemd a job is a plain child: no unit, no ceiling.

## Artem's laptop: the card (`tools/gpu_lease.sh`)
- After card work: `stop`, `release`. One owner at a time for work that needs the card alone; the owner is the task (`DELEGATE_TASK`) or the tree. Held by another: exit 75; `--wait` joins a fair
  queue (at most two waiters). Without work the lease ends in 10 min.
- Vanilla clients share the card in three slots while nobody holds or awaits the lease, else they draw on the CPU; they never queue.
- Artem's game wins: a card job waits until it is closed and stops when it starts. It is recognised by java in his instance's folder or the Prism group, never by
  a command line.
- **Every number is taken in the balanced power mode** (Artem's rule): the quiet mode cuts the card from 80 to 50 W silently. `laptop_job.sh --gpu` sets it, prints
  mode and limit at start and end (write both beside the number) and puts his mode back; "do not count" voids the run.
- The laptop's CPU client takes Mesa's GLX (`__GLX_VENDOR_LIBRARY_NAME=mesa`): NVIDIA's ignores `LIBGL_ALWAYS_SOFTWARE`.
- **A fault of the card** (`NVRM: Xid`) stops the job with 69. If `nvidia-smi` answers, let it cool and run again, the fault noted beside the numbers. A lost card
  (`NV_ERR_RESET_REQUIRED`, `nvidia-smi` fails) comes back only by a reboot, and further clients freeze the screen: tell Artem, go on with what needs no card.
- `test_gpu_lease.sh` runs the probes in `tools/probes/`.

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

## Measurement server
- `./gradlew runServer -PserverDir=run/<name>` with `advertiseDedicatedServerToLan=false`, RCON for commands. `forceload add` loads
  each new chunk on the server's thread (`ServerLevel.setChunkForced`: `getChunk`): it answers when they are there, and the server stands meanwhile
  (12 s seen). While something is measured, load by a background ticket (`rig/SoakProbe`) and wait with `execute if loaded`.
- Slow lines: `tools/line.py` (`slow_line.py`: rate and round trip by player, kept through a rejoin). Without sudo: one user+network namespace (`unshare -U -n --map-user=$(id -u) --map-group=$(id -g)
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
