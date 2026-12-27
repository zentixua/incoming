---
name: client-runs
description: "Run a game client for checks: the dev client on a real map (tools/dev_client.sh), headless client scenarios (tools/client_scenario.sh), a copy of a player's pack to repeat a reported fault (tools/prod_client.py), laptop and GPU jobs. Commands, the scenario catalog, environments (laptop, cloud, netcup), measured timings."
---

# Client runs

Pitfalls of every client run: `.claude/rules/client-scenario.md`; laptop jobs, GPU lease, nested KWin, a copy of a
player's pack: `.claude/rules/rigs.md`. The live sandbox: skill `sandbox`. Reference file here:
`scenarios.md` (client scenarios, `commands` steps, log lines).

## Which client
- Look work on a real map: the dev client below (look skill, docs/dev-pipeline.md section 2).
- Any effect or part, frames, clips and sound at exact seconds: skill `sandbox`.
- A scripted scene on a real generated world, `SCENARIO` log lines: `tools/client_scenario.sh <scenario> [shaders]
  [dh] [voxy] [lss] [vista] [gpu]` (`scenarios.md`). Run it bare: Gradle writes the launch script, then the client goes
  into its own `laptop_job.sh --soft` unit. Start a second Gradle run in the same tree (GameTest) only after the
  client's launch script exists (both use `downloadAssets`).
- Which mods stand beside ours: AGENTS.md, "The mod is tested by itself".
- Speed: the dev client below, "Speed: a probe".
- The look on Sodium: `tools/sandbox.sh start sodium`; under a shader pack: `start shaders` with
  `INCOMING_SHADERPACK=<the Photon file>` (without it, and in a scenario, the pack chosen in the instance).
- A copy of a player's pack: `tools/prod_client.py` (below), to repeat a fault reported from a pack,
  or to film or read a recording made with one.
- Tool-improvement options: docs/dev-pipeline.md section 7.

## Dev client: the look loop
ModDevGradle's `runClient` (the mod with Create, Sable and Aeronautics, no pack) kept up in a saved world;
`tools/dev_client.sh` is the agent's hands.
- `start <save> --from <world dir>`: the world is copied once into `mod/run/client/saves/<save>` (`cp --reflink`: a
  4.7 GB copy in 4 s, no extra disk) and reused by later starts. `-PquickPlay` opens it; `-PhotSwap` runs JetBrains
  Runtime (Gradle toolchain, foojay) with `-XX:+AllowEnhancedClassRedefinition` and JDWP on a free loopback port. The
  display is `vanilla_display` (below) in a `laptop_job.sh --soft` unit with a ceiling of heap + 6 GB. `start` confirms
  vanilla's experimental-datapack question of a pack-made map (`press`).
- Inbox commands (`cmd`, `reload`, `shot`, `hud`, `press <button>`, `diag <key>=<value>`, `age`, `skip <s>`, `watch
  on|off`): one-line files in `mod/run/client/dev/inbox` read by devtest `DevHands` (`incoming.dev.inbox`, set by
  `-PhotSwap`). `reload` answers when the reload has finished; `diag` sets the volume's diagnostics like the scenario's `diag:`
  steps (`rung=N` pins the pall's rung); `age` gives the newest detonation's shown age, front radius and eye distance;
  `skip <s>` moves the server's game time to the newest detonation that old (the client rebuilds as on a seek); `watch
  on` logs one-frame dropouts as `DEV pop` (it stalls the GPU every frame). Every opened screen logs `DEV screen`.
- `swap` compiles, redefines changed classes (jdb) and presses F3+T for changed resources.
- The scene: `cmd 'tp @s …'`, `time set`, the burst once, `tick freeze` at the moment, `tick step <ticks>` to move it.
  `age` holds at a front distance (`/tick step` paces with the frame rate). Config files in `mod/run/client/config/`
  are reread when changed; `max_yield` is a config value there, not an `/incoming rule`.
- Timings (laptop, shared GPU slot, a real map, a held 100 kt front): start 44.6 s to the player in the world; a shader
  edit to its frame 37.2 s cold, 16.6 s warm (F3+T 27.8/13.8 s of it); a Java method edit hot-swapped and running in
  3.0 s; two held frames 3 s apart differ by 0.19 of 255 on average.

## Speed: a probe
```sh
tools/dev_client.sh start city --sodium      # or --photon; 2560x1600, the card alone, balanced power; the first time --from <world>
tools/dev_client.sh cmd 'gamemode spectator' 'tp @s -515 200 102 -131 12' 'time set noon' …   # the scene, once
tools/dev_client.sh keep                     # the scene as it stands: the kept copy, for every worktree
tools/dev_client.sh probe 'incoming nuke now at -39 67 -440 15 ground' --profile
tools/dev_client.sh swap; tools/dev_client.sh again; tools/dev_client.sh probe …     # the cure, an untouched world, once more
tools/dev_client.sh film falls 'incoming nuke now at …' 12                            # a clip at exact seconds of the effect
```
- `probe` answers with FPS, longest frame and longest tick by second from the flash (or the command: `--from now`), frames over 50
  and 100 ms, tick p95; raw frame times lie in `mod/run/client/fps`. `--profile` adds what the render thread did in long frames, in the
  others, and the server thread. From the first `--profile` on, `swap` takes only changed method bodies: a recording switches the
  JetBrains Runtime's wider redefinition off for good.
- The first strike after a start is cold (classes, shaders): play one, `again`, then measure.
- `nuke now` bursts at once: what is made during a missile's flight (ruins ahead of the wave, the smoke's memory) is not there. When
  that is what is measured, launch it (`nuke at`, 90 s of flight): the zero is the flash all the same.
- Old against new in one session: `git switch` the tree and `swap`; where the swap is refused or many classes differ, `stop` and `start` (about half a minute).
- Between commands the game rests at 30 FPS, and after 30 min without one it ends and gives back the card and the power mode. `stop`
  when done.

## Vanilla rendering: shared GPU slot or CPU (`tools/soft_gl.sh`)
`sandbox.sh start`, `dev_client.sh` and `client_scenario.sh` default to `vanilla_display`: at client launch a shared
GPU slot (`gpu_lease.sh gpu_slot_take`, up to 3 vanilla clients, nested KWin on `wayland-incoming-shared-<name>`), else
at once Mesa llvmpipe on the CPU: slots full, the exclusive lease held or queued for, an exclusive or unlocked client
running, admission busy, Artem's game, under 1 GB free VRAM, no NVIDIA GPU or no KWin (netcup, cloud).
`INCOMING_CPU_ONLY=1` forces the CPU; `gpu` takes the GPU alone under the lease. The client logs `renderer: GPU, shared
slot N of 3` or `renderer: CPU (llvmpipe): <reason>`; `sandbox.sh start` repeats it, the sandbox writes `fx/renderer`.
- The CPU client runs in a `laptop_job.sh --soft` unit (idle CPU class, ceiling heap + 2 GB, no swap);
  `client_scenario.sh` puts it there itself after Gradle writes the launch script (`rigLaunch`, outside the ceiling).
  Nuclear takes: `export INCOMING_SOFT_HEAP=4g` (or `5g`) before `start`, kept for every `restart`, restarting between
  nuclear takes.
- Laptop CPU display: nested KWin composing with QPainter (`KWIN_COMPOSE=Q`), Xwayland without glamor
  (`XWAYLAND_NO_GLAMOR=1`), Mesa's GLX (`__GLX_VENDOR_LIBRARY_NAME=mesa`), socket `wayland-incoming-soft-<name>`.
  Elsewhere `xvfb-run`.
- Measured (laptop, warm, 1280×720): `blast drone 7`, 4 frames: 3.7 s and 6 s CPU on a shared slot against 17.4 s and
  107 s on llvmpipe; `nuke 15 near`, 3 frames: 9.8–13.7 s against 52.5 s; VRAM 0.35 GB per client, unit peak 4.25 GB on
  the GPU (3.0 on the CPU). Cold llvmpipe (flat sandbox, `blast drone`): laptop (16 threads, `LP_NUM_THREADS` 8) start 240 s, shot 18 s for frames, 36 s
  with the sound take, peak 3.0 GB at `-Xmx3g`; netcup start 138 s, shot 40–45 s, peak 3.0 GB at 1536m.

## Environments without the laptop
- Cloud container without a systemd user manager or player instance: `tools/fetch_runtime_mods.py`, then
  `tools/client_scenario.sh <name>` with `INCOMING_SOFT_UNIT=1` (the client runs directly, no unit or admission:
  serialize clients with a shared `flock`), `INCOMING_SOFT_HEAP=1536m`, `ORG_GRADLE_PROJECT_mcModsDir=run/ci-mods`.
  Without the script: `INCOMING_SCENARIO=launch LIBGL_ALWAYS_SOFTWARE=1 xvfb-run -a -s "-screen 0 1280x720x24"
  ./gradlew runClientScenario -PmcModsDir=run/ci-mods` (3–6 fps; ~10 fps in `fx`) with a hand-written `options.txt` like the script's.
  The sandbox and dev client keep a plain child's leader in `fx/job.pid`, `dev/job.pid`.
- netcup (no Prism instance): `MC_DIR=<dir>` whose `mods` links to a checkout's `run/ci-mods`; llvmpipe under
  `xvfb-run`. Little free memory: Gradle with `-PnoRecompile` (Vineflower's decompile needs ~4 GB), no daemon,
  `INCOMING_SOFT_HEAP=1536m` (ceiling 3.5 GB), one client at a time. Stop a client with `tools/sandbox.sh stop` or
  `tools/dev_client.sh stop` when done; a dropped plain `ssh vps cmd` sends nothing and the job ends at its own deadline.
  `tools/stray_clients.sh --host vps` lists clients that outlived their job.

## A copy of a player's pack (`tools/prod_client.py <scenario>`)
To repeat a reported fault, or to film or read a recording made with the pack; never to judge the mod.
A copy of the instance in `mod/run/prod` (`--copy-only`, `--no-copy`, `--dir D`; `headless_mods.py` prunes Essential),
Prism's libraries and ForgeWrapper; scenarios from `./gradlew scenarioJar` (`build/scenario-libs`). Constraints:
`rigs.md`. Scenarios: `leak` (who holds the world after leaving to the menu: entries with
`incoming.leak.*` commands, a class histogram and a JFR sample with paths to roots, needing
`-XX:VMThreadStackSize=8192`; log lines `SCENARIO leak … holder`), `replay` (a Flashback replay in a game
directory made by open-skies-friends' `tools/pack_dir.py`, with the recording mods and quicksave: saved, opened, played
back, rewound through strikes and the nuke without live explosions or flashes).

## Laptop jobs
- `tools/laptop_job.sh [--gpu [--wait]|--light|--soft] [--full --acceptance] <name> -- <command>`; `--status` shows what
  runs and who holds the GPU; at the end it prints `laptop_job <name>: exit N`. Constraints: `rigs.md`.
- A caller waiting in the GPU queue dies with the agent's session cgroup at turn end (even setsid/nohup): start the
  wait in its own unit and name that unit in a mission's WAITING:
  `systemd-run --user --unit=incoming-wait-<name> --collect -p WorkingDirectory=$PWD --setenv=PATH="$PATH"
  --setenv=HOME="$HOME" --setenv=XDG_RUNTIME_DIR="$XDG_RUNTIME_DIR" --setenv=DELEGATE_TASK="${DELEGATE_TASK:-}"
  -p ExecStopPost="\"$PWD/tools/laptop_job.sh\" --account" bash -c '…'` (its own CPU, such as Gradle preparation
  in the wrapper, then counts to the task).
- After a GPU job the lease stays with the launching tree for 10 min: run `tools/gpu_lease.sh release` from that tree.
