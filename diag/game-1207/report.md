# Game 07.12.2026: debug data and analysis

Play server 25565 on netcup (map Project Zearth v.14), friends pack 0.3.26: Incoming 3.15.0-rc.6+85f50b20d2,
Almighty c6a5e08 (jar sha256 match on both sides: incoming `6c3a55e0…`, almighty `ecab3b8e…`). Artem (ZentixUA)
alone, plus Almighty's bots. All times UTC. Server and client logs and JFR print in CET (UTC+1); converted here.
Diagnosis only: nothing on the server, world or Artem's instance was changed.

## Top findings

1. **Server killed by its watchdog at 19:15:39, not a real hang.** The server ran at 4–5 ticks a second for the last
   74 s (272 ticks in 74 s, no tick above 125 ms), so vanilla's tick schedule fell 60.4 s behind and the watchdog
   (limit 60 s) called it "a single tick took 60 s". Cause of the slowness: Almighty's ~30 creative "Chaos" bots,
   their movement taking **58 %** of server-thread samples in those 74 s (vanilla entity tracker on every bot step,
   with Vista's `ExtraChunkViewData.containsChunk` 17 % self and Sable's `trackSubLevelEntities` 26 % inclusive).
   Incoming: 1.0 %. Server thread never parked (0 ms parked ≥ threshold vs 73 % parked on the quiet server).
2. **Artem dropped by "Timed out" at 20:20:00:** he pressed Save in Flashback's replay screen at 20:19:34;
   `ReplayExporter.export` zipped the 1.36 GB replay **on the render thread for 42.4 s** (one 42,379 ms frame; all 95
   render-thread samples in `Deflater.deflate`), so keep-alives went unanswered and the server dropped him after
   its timeout. Not Incoming. He reconnected at 20:20:22.
3. **Incoming: ruin settlement of detonation #2 (3 kt) is stuck.** 12,367 of 258,946 positions scanned (4.8 %)
   and unchanged from 20:32:47 to at least 20:52:47 (still live), "memory room 0 MB, admission 0", "admission waited
   for memory 1200" per minute (every tick blocked by room), window cut for memory 60 times, while the server heap
   after GC was 3.9 GB of 10 GB. The far zone of #2 does not settle. Cause of the zero room not yet measured (guess:
   the working ruin data of the 47 later detonations holds the shared room; `NuclearWorld.settleMemoryRoom`).
4. **Server heap full twice during the 40-detonation series:** live set after GC grew from 1.4 GB (19:50) to 4.9 GB
   (20:07); evacuation failures, then **Full GC 792 ms at 20:14:22** and **463 ms at 20:15:02** (10 GB heap full),
   the second 3 s after "Clear with nukes" (`ChunkMap.scheduleUnload` 27 % of allocation in that window). Retained
   objects are not recorded (no OldObjectSample), so who holds the 4.9 GB is unknown.
5. **Server stalls (StallWatch):** 19:31:55 3.4 s vanilla autosave of ~19,000 loaded chunks (73 % chunk
   serialization); 19:34:26 8.0 s Almighty rule `chaos-npc` running `/spreadplayers` (89 % in vanilla
   `spreadPositions`; the rule was then turned off by its 160 ms budget); 20:05:06 3.3 s Artem's own `/tp`
   (synchronous chunk load at the destination). 20:13:08 one 2.1 s tick (JFR 7 samples: chunk tickets; cause
   unknown).
6. **Incoming server cost stayed inside its budget:** nuke lane 5–9 ms per tick average in every 10-minute block,
   TPS 20.5 through the 40-detonation series and the six 10 kt bursts (tick p95 ≤ 48 ms per 5 min). 28 "Nuclear tick
   > 50 ms" warnings, 24 of them mostly GC pauses inside; 4 without GC: 44 ms strike start of #2, 62 ms, 53 ms and
   81 ms in the ruin queue.
7. **Client:** 12 GB heap, ZGC, no allocation stalls, pauses ≤ 0.57 ms. FPS 100–190 when calm; 30–56 during the
   NPC crowd and the nuke series (5-min averages; render thread 53 % in Incoming during the series:
   `FxLayer.render` 27 %, `ClientNuclear.tick` 18 %, far terrain dust). Two 15 FPS blocks are Dynamic FPS's cap,
   not lag.

## Timeline (UTC)

| Time | Event |
|---|---|
| 18:02:16 | Server run 1 starts |
| 18:37:33 | Artem connects (join hitches 3.0 s and 3.0 s on the client, 1.2 s server tick: chunks for the join) |
| 18:38–18:39 | Greets the GM; asks for full trust for friends (profile creative-friends enabled) |
| 18:48:33 | Asks for "total chaos": 50–100 bots griefing the map |
| 18:49–19:02 | GM spawns creative "Chaos" bots with TNT, flint and steel, fire charges; bots.max raised 8 → 100; players 41 (18:50), 73 (18:55), 101 (19:00); GM cuts view/simulation distance to 6/4, then 5/3 |
| 18:50–19:15 | TPS 15.5 → 12.6 → 8.5 → 8.2 → 9.5 → 4.3 (5-min averages); "Can't keep up" up to 46 s behind |
| 19:04:21 | GM runs spark (https://spark.lucko.me/ESU5PqGh84), reports bot movement 68 % of the tick |
| 19:07:58–19:08:47 | GM removes Chaos31–100, 30 bots stay; NPC griefer waves start (rule `chaos-npc`) |
| 19:10:05 | **Artem's strike: rocket ×4, spread 20, at -1002 79 -441** (no room for a launcher near him: it came from afar). 4 strikes, 183 units, 198 ms total, longest tick 32 ms; 3 blocks fell |
| 19:15:38 | **Watchdog stops the server** (finding 1); Artem sees "Server closed" |
| 19:16:14 | Server run 2 starts; Artem rejoins 19:19:46; bots and NPC return (TPS 14.6, 11.4) |
| 19:21:41 | Almighty strike: drone ×5 (Shahed-136) at -313 68 -116, launch from 387 -416 |
| 19:26:02 | Almighty autopilot: cruise missile ×3 at 545 77 105 (launcher sector check hit its 20,000-cell limit: launched without a launcher) and **ICBM #1, 3 kt at 545 73 105**, "detonation in 90 s" |
| 19:28:32 | **Detonation #2: 3 kt ground burst at 545 73 105**, 150 s after launch (90 s of game time at TPS ~12). Artem ~800 blocks away at y 357. 19:30:04 Artem: "a damn nuke exploded, how many kilotons?" |
| 19:30:49 | Artem: drop the bots, NPC only |
| 19:31:55 | Stall 3.4 s: autosave (finding 5) |
| 19:32:08 | Chaos bots leave |
| 19:34:26 | Stall 8.0 s: GM rule `/spreadplayers` (finding 5); Artem: "NPC teleport to me" |
| 19:36–19:42 | 8 Anchor bots hold cities; 19:42:14 Artem: stop all chaos; 230 NPC removed |
| 19:44:58 | GM builds a 9×9 bunker 25 blocks under Artem, ladder to the surface |
| 19:48:13 | GM fakes a "nuke" with TNT and particles; Artem: "I meant Incoming" |
| 19:49:54 | **ICBM #3, 1 kt at 3140 71 -699** (GM ran it as ZentixUA from his position; he saw the flight status) |
| 19:51:24 | Detonation #4, 1 kt, 337 blocks from Artem; 19:52:01 Artem `/incoming clear` |
| 19:53:44 | Detonation #6, 1 kt at 3478 63 -642, 404 blocks from Artem ("stop exploding next to me"); clear 19:53:59 |
| 19:55:28–20:14:17 | **GM random ground bursts #7–#46: 40 detonations, 1–5 kt**, anywhere within ±5,500 blocks (ocean included); Artem clears at 20:07:37 (18 ended) and 20:14:59 (22 ended) |
| 20:05:06 | Stall 3.3 s: Artem's `/tp` |
| 20:06:28 | Client: "17 detonations' dust in view, the nearest 16 drawn" |
| 20:14:22, 20:15:02 | Server Full GC 792 ms, 463 ms (finding 4) |
| 20:15:13 | Artem: "stop strikes" |
| 20:16:50 | Artem marks test point 737 74 -29 |
| 20:17:25–20:21:59 | **Six 10 kt ground bursts at 737 -29** (#48, #49, #50, #52, #54, #56), Artem 1,590–2,444 blocks away; he clears after each. Ground zero height 74 → 58 → 58 → 58 → 10 → -1 as each burst lands in the previous crater |
| 20:19:34 | Artem saves the Flashback replay; 20:20:00 server drops him "Timed out" (finding 2); 20:20:22 reconnects |
| 20:23:55 | "Bye"; client quits 20:24:08 |
| 20:24–now | Server empty; nuke lane 5–6 ms per tick; settlement #2 stuck (finding 3) |

Strikes by weapon: rocket ×4 (Artem, 1 order), drone ×5 (Almighty), cruise missile ×3 (Almighty), ICBM ×2 (3 kt,
1 kt), plus 47 ground bursts by `/incoming nuke now` (GM). **49 nuclear detonations, 194 kt in total**: 1 kt ×5,
2 kt ×13, 3 kt ×5, 4 kt ×12, 5 kt ×8, 10 kt ×6. List: `extracts/detonations-cet.txt` (CET).

ICBM launches (recorded only; the launch trail look belongs to task icbm-trail-2): ICBM #1 19:26:02 (Almighty, 3 kt,
detonation 19:28:32), ICBM #3 19:49:54 (GM as ZentixUA, 1 kt, detonation 19:51:24). No ICBM warnings in either log.

## Anomalies with numbers

### Server run 1 overload and watchdog kill (Almighty, Sable, Vista)
- Ticks (osdiag, 5 min): TPS 20.6 until 18:45; 15.5 at 18:50 (41 players), 12.6 (73), 8.5 (101), 8.2, 9.5 with 31
  players, 4.3 in the last 35 s. Tick p50 rose from 1–11 ms to 55–71 ms.
- osdiag's tick time appears to miss work done in `ServerTickEvent.Post`, where Almighty's bots tick: ticks measured
  ~70 ms while starts came every ~250 ms and the server thread was never parked (the same trap deep-debug names for
  `getTickTimesNanos`).
- JFR server thread, Almighty bot movement inclusive: 38 % (40–70 bots), 45 % (100 bots), 34 % (31 bots), 58 %
  (last 74 s). Top self frames: `Entity.level` inside Sable's `trackSubLevelEntities` 9–14 %, vanilla
  `TrackedEntity.updatePlayer` 7–9 %, Vista `ExtraChunkViewData.containsChunk` 4–17 %. Incoming 0.7–1.6 %.
- The 60 s: 272 ticks in 74 s since the last "Can't keep up" catch-up (19:14:25, 26.5 s behind) = 60.4 s behind
  schedule; vanilla `ServerWatchdog` measures lag behind the schedule, so a slow server it never caught up with is
  stopped as if hung. The crash report's thread dump is one moment of normal bot movement
  (`Controls.move` → `ChunkMap.move` → Sable redirect).
- Incoming's StallWatch logged nothing: it reports a stall only when the server thread resumes, and there was no
  single stall. Not a gap for this case.

### Client timeout at 20:20 (Flashback)
- `hitches.csv`: 42,379 ms frame ending 20:20:16 at 2461 453 -106 (Artem flying). Client log: Flashback "Exporting"
  20:19:34, next render-thread line 20:20:16. Server: "ZentixUA lost connection: Timed out" 20:20:00.
- JFR: 95 of 95 render-thread native samples in `Deflater.deflate` under `ReplayExporter.export` ←
  `SaveReplayScreen.saveReplay` (button press). Replay `2026-12-07T21_19_31.zip`, 1,359,516,913 bytes, 38,684 ticks.
- After the drop, Sable logged 10 × NPE in `SableUDPClientboundKeepAlivePacket.handleClient` ("channel is null")
  at 20:20:16 (guess: queued UDP keep-alives handled after the channel closed). No effect seen; Sable's code.

### Ruin settlement #2 stuck (Incoming)
- Progress (`extracts/ruin-settlement-cet.txt`): 2,572 positions at 19:33; 6,944 at 20:11; 12,367 at 20:32:47; same
  12,367 at every report through 20:52:47. 4,327 saved chunks confirmed, 2,164 loads, 2,048 pending (4 held),
  admission 0, 10 reads, window 1 (cut for memory 60), memory room 0 MB, kept old blocks 38 MB of 256 MB.
- Detonation #2's zone behind the wave: 2,226 of 5,951 chunks done; far rings 145 of 5,464 ready for the wave,
  1,703 after the wave (avg 2,094 ticks late, max 2,882) at 19:34; "Ruins for detonation #2: unplaced 428 chunks"
  at 19:40.
- 3 × "Ruin settlement: chunk did not finish; releasing and retrying" at 19:59:46 (chunks [12,-11], [12,-12],
  [61,-15]).
- Settlement admission needs `settleMemoryRoom` > 0: half of `PLANS_CAP` minus retained ruin data and worker
  buffers. With room 0 every tick, admission stays 0. Next step: dump `NuclearWorld.workingRuinBytes` per detonation
  on a copy of the world (or a GameTest with 47 small detonations after one 3 kt) to name who holds the room.
- Server player-visible effect: chunks of #2's far zone keep their pre-blast blocks until settled; with no player
  near, nothing visible now.

### Server memory
- G1, 10 GB heap. Run 2: 994 pauses, 31.8 s total, 31 over 100 ms. Full GCs: 19:16:58 (startup, 329 ms), 20:14:22
  (792 ms, 10,237 → 4,386 MB), 20:15:02 (463 ms, 10,228 → 1,927 MB), both after evacuation failures with
  "GCLocker Initiated GC".
- Allocation (JFR samples): 246 MB/s calm, 462–915 MB/s in the series, 1.2 GB/s during the 10 kt bursts. Top
  allocators: Incoming `compat.CopyLight.spread/of/<init>` 23–36 % in calm and series windows, vanilla
  `Direction$Plane.iterator` 5–17 %, light-storage copies 6–8 %, `Blast$Solver` 4–10 %, `RuinWindow.<init>` 2–4 %.
  Allocation rate does not by itself explain a Full GC; the growing live set does (finding 4).

### Server stalls
| UTC | Length | Where (StallWatch stacks, JFR) |
|---|---|---|
| 19:31:52–55 | 3.4 s in a tick | vanilla autosave `saveAllChunks` → `ChunkSerializer.write`, ~19,000 chunks loaded by bots/NPC |
| 19:34:18–26 | 8.0 s in a tick | Almighty rule_50 (`chaos-npc`) → `/spreadplayers` → vanilla `spreadPositions` 89 % |
| 20:05:03–06 | 3.3 s between ticks | Artem's `/tp`: `TeleportCommand` → `ServerChunkCache.getChunk` waits for the chunk |
| 20:13:06–08 | 2.1 s tick | not reported by StallWatch; JFR 7 samples in chunk tickets; cause unknown |
| 20:14:22 | 0.9 s gap | Full GC 792 ms |

### Client FPS (osdiag frames.csv, 5-min averages)
| UTC | FPS | p95 frame ms | Note |
|---|---|---|---|
| 18:40 | 127 | 11.9 | before bots |
| 18:45, 19:20 | 102, 43 | 70 | p50 66 ms = Dynamic FPS's 15 FPS cap (window idle or unfocused) |
| 18:50–19:15 | 93–120 | 12–23 | 40–100 bots: client unaffected |
| 19:25–19:40 | 44–78 | 21–35 | NPC crowd and detonation #2 in view |
| 19:45–19:50 | 104–122 | 12–13 | calm |
| 19:55–20:10 | 30–61 | 24–54 | nuke series; 20:10 block 29.7 FPS, p99 163 ms |
| 20:15–20:20 | 46–64 | 32–35 | 10 kt bursts at 1,600–2,400 blocks |

Hitches ≥ 1 s: 18:37:39, 18:37:42, 18:37:43 (join, 3.0/3.0/1.0 s), 19:19:49 (rejoin, 2.8 s), 19:33:16 (3.0 s;
samples mostly Xaero world-map work, cause unconfirmed), 20:20:16 (42.4 s, Flashback), 20:20:30 (4.7 s, rejoin),
20:24:06 (2.8 s, quitting). Client render-thread shares in the series: Incoming 53 % (`FxLayer.render` 27 %,
`ClientNuclear.tick` 18 %, `SmokePreparation.draw` 11 %, far terrain and ground dust 7–9 % each), Sodium 38 %,
Xaero 19 %. The volume ladder stepped 10 ↔ 9 around its 15 ms budget.

### Smaller items
- Almighty's own GM rule `chaos-npc` was disabled by its 160 ms budget after the 8 s stall.
- Lootr: 100 client errors "Tried to fillUpdateTag on the client side" every 5 min (other mod, harmless).
- Voxy: "Inner node child existence is changing to 0" and "Setting geometry to EMPTY while request is inflight"
  warnings at chunk updates after blasts (other mod).
- Detonation numbers skip #1, #3, #5, #47, #51, #53, #55: ICBM #1 and #3 share the counter; the others are not
  checked (guess: ids of orders or clears, not lost strikes; every GM "10 kt" order has its detonation line).

## Gauges checked
- `jfr print` shows these recordings in the recording's zone (CET) even with `TZ=UTC`; the first pass used UTC
  windows and was redone. Worth a line in deep-debug.
- In Prism launches the client JFR render thread is named "Render thread" (not `main` as in `prod_client.py`).
- Server JFR has no `OldObjectSample`/`ObjectCount`: retained-heap owners cannot be named from this session.

## Data (laptop `~/game-1207/`, netcup `~/game-1207/`)
- `raw/client/`: latest.log, debug.log, rotated logs of 07.12, osdiag session 18:35 (frames, hitches, gc, info),
  173 screenshots of 07.12 (12:43–20:23 UTC, 630 MB, laptop only), Flashback metadata and listings of both 07.12 replays (14:25 UTC,
  225 MB; 20:19 UTC, 1.36 GB), incoming-client.toml, command history, jar hashes. No client crash report, no hs_err.
- `raw/server/`: latest.log, debug.log, rotated logs 6–7 and debug 1–2, gc logs, crash report 20.15.39 (CET),
  osdiag sessions 18:02 and 19:16, JFR repository of run 2, configs, jar hashes.
- `raw/almighty/audit-2026-12-07.jsonl` (1,367 GM calls); `raw/diag-inbox/` both uploads of the session;
  `raw/jfr/` (netcup only: server-run1, server-run2, client).
- `logscan/` (tools/logscan.py on client and both server runs), `extracts/` (CET times: strikes, detonations,
  Incoming warnings, ruin settlement, tick and frame buckets), `analysis/` (JFR breakdowns; window labels there are
  CET although the header says UTC), `scripts/` (buckets.py, jfrserver.py, jfrclient.py, jfralloc.py, run-*.sh).
- Kept off the repository (private conversation): `extracts/artem-chat-cet.txt`, `extracts/almighty-audit-session.txt`.
