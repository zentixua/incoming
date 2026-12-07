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

## Player observations (Artem, 07.12)

Detailed analyses: `analysis/obs-1-2-4.md` (with crops in `analysis/obs-1-2-4/`), `analysis/obs-3-5.md`,
`analysis/obs-6-7.md`. **All times in this section are CET (UTC+1)**, like the screenshot names, unlike the rest
of the report. Important for every look point: **Iris shaders were off
all day** (`enableShaders=false` in both sessions, F3 "Shaders are disabled" at 15:24 and 21:23), so everything he
saw is the no-shader path; the "with shaders" half of the 3.15.0 done criteria is still unchecked. The volume
renderer sat at its lowest quality rung most of the time (72.9 % of the 10 kt series) and was still over its
15 ms budget there (17.67 ms at 21:23:01). Point 3 was played on rc.5 (65f8c633); the rc.5 → rc.6 diff touches
neither conventional smoke nor mushrooms.

| # | Observation | Reproduced | Cause | Verdict |
|---|---|---|---|---|
| 1 | Haze uncovers land in "chasms" | Yes: 21:20:37/38 (2461 449 -107), 21:19:21, 20:35:56–20:36:03 (detonation #2, 7.4 min old) | Dust whose air came from water uses the spray law, exp(−age/30 s): 0.23 at 44 s, 0.018 at 120 s, 0 at ~195 s, while land dust lasts much longer. The water/land split comes from the server's 64-block material cells; their edges show as 30–47 × 10–12 px stair-shaped blocks at 1.5 km. Nothing mixes land dust sideways over water. Not the ground-height tiles, the reconnect or chunk loading. Lesser: the "nearest 16 dust fields" cap drops the 17th with no fade (21:06:28) | Law intended; hard block-shaped edges are a **defect** (fails "no noticeable artefacts") |
| 2 | Haze shimmers, far haze over water pixelated and ragged | Yes: still camera 21:20:37→38: 1.4 % of pixels change > 8 levels, 3.9–4.8 % in the far band, in 64-block-cell blocks, up to ±30 levels | After all dust is past 60 s the haze resolution is halved again per axis: one sample per 12×12 px (14×14 at the floor rung) with a per-frame sample shift, so point 1's sharp edges crawl 12–14 px. Guess, unmeasured: far ground data rebuilt after the reconnect adds flicker | **Defect** (edge part shares point 1's cause) |
| 3 | Inside B-2 dust: grey noise, opaque, gone below ~60, hole not filled | Yes: 6 bunker-busters at ~817 -111 15:22:09–15:23:37, last three bursts at y 51, 42, 45. 15.23.53 (eye y 62) clear lower hole under a black ceiling with a dithered edge; 15.23.54–56 mean brightness 9.5 → 157 → 55 within 5 blocks of height; 15.23.57 hard blotches with a 4-px grid (spectral peak 2.5–3×); 15.24.30 haze present at y 59–60 | Floor: the cloud's low dust has a hard floor at the ground read when the blast arrives, before the crater exists, from a ring outside the pit (`GroundDust.floorOf`, `HeroShape.Low.floor`); nothing reads it again, so the crater stays clear. Noise: lowest rung (half resolution, 12 steps, each pixel every 4th frame) with the camera inside the cloud; the straight-edged blotches match a known seam case (guess). Brightness jumps not measured | **Defect** (fails "no noticeable artefacts" without shaders); opacity itself plausible this close to 6 large blasts |
| 4 | Strike smoke passes through houses and hills | Not seen in the data: the one indoor screenshot (15:25:28) is the hangar 30 bunker-busters hit, where smoke inside is right | Code: conventional smoke knows blocks only through depth hiding and a flat base, with no indoor test (nuclear dust has one), so an outdoor strike's smoke can show inside a closed room and cut through hills. Most shooters accept this; Counter-Strike 2 and Teardown fill a voxel grid outward from the source | Known limit of the current model; not a 3.15.0 regression |
| 5 | Many nukes: mushrooms stop drawing, zoom (C) brings one back | Yes: 21.14.24–21.14.31, five frames at 2090 451 -2139: normal view empty, zoomed shows 2 kt #44 at 4,068 blocks, 0.2° off centre. The quality rung stayed at its floor, so it isn't frame-time quality scaling | `MushroomField.frame` draws at most 4 mushrooms (`MUSHROOMS = 4`), with no fallback for the rest, ranked by apparent size among those whose coarse box passes a side-and-near view test. Mushrooms beside or behind the camera take slots from one in the middle; zoom narrows the view and frees a slot. Which three outranked #44 is estimated, not computed. ~50 ms frames only coincide (15–21 live mushrooms) | **Defect**; the cap of 4 is not documented as a deviation |
| 6 | Missile arrived at his house, not heard at all | Not reproduced. Best match 15:04:40–15:05:50: he stood at 3649 102 601 inside a large building, roof 10–11 blocks above (from his replay's chunks); 47 blasts within 70 m in 50 s: 20 Grad rockets in 8 s at 13–50 m, missile and drone hits at 13–24 m, 4 B-2 bombs went off inside his building 10–23 m from him | Hearing damage off; no device switch, focus loss, Sound Physics interference or sound errors. Measured: (a) a B-2 bomb going off inside the player's own room is classed as buried and plays 0.35 % of its charge (8.5 of 2,423 kg), with no wave and no jolt, while the server applies the full charge; (b) the barrage keeps the total at the speaker ceiling, so a new arrival adds no loudness and 13 m sounds like 50 m. Possible, unmeasured: past the 96 blast voices a new hit plays only inside the rumble | (a) **defect**; (b) designed mix that reads as wrong |
| 7 | Ringing tone unbearable, so he switched hearing damage off | Yes by code and config: `nuke_tinnitus = false` all day | A pure 4,870 Hz tone in a 10 s loop, in the master category at up to 0.75 volume, 15 dB above the damaged threshold. It skips the loudness mapping all other game sound gets (11–35 dB quieter with it). Versus game sound and duration: Shahed at 30 m −23 dB, ~3 min; cruise missile at 30 m −6 dB, ~18 min; cruise missile at 13 m or a barrage, at the cap, ~2 hours. One switch drives both muffling and tone. The guide promises "faint, heard only when it is quiet" | **Defect** (breaks the guide's promise in both languages) |

### Fix proposals, ranked

**Hold 3.15.0 for these:**
1. **Ringing (7).** A soft, short ring right after a close blast, fading within tens of seconds and never louder than
   quiet background. Muffling, shake and light loss stay as they are; no new setting. The player keeps hearing damage
   on and feels the blast without reaching for the switch. Guide line updated in both languages.
2. **Mushrooms (5).** Rank mushrooms only by what is actually on screen, using a tight bound. Every mushroom in the
   middle of the view is drawn, with no zoom needed. Small CPU change with a unit test.
3. **Haze edges (1, and the edge part of 2).** The border of a cleared area becomes a soft gradient that widens with
   age (about 70–110 blocks at 2 minutes), mixing land dust over the water as wind would. No chunk-shaped stairs,
   and no crawling edges.
4. **B-2 dust floor (3).** The dust floor follows the crater, so the dust fills the bomb hole down to its bottom.
5. **Shader check.** One look at the same scenes with Iris on, which today's play didn't cover.

**Next update** (or 3.15.0 only if the stated run shows it in ordinary play):
6. **Inside a cloud (3).** Smooth, noise-free dust when the camera is inside a cloud. It holds 3.15.0 only if a test
   with 5 bunker-busters at one spot, quality pinned low and high, vanilla and Iris, shows the noise in normal play.
   The brightness jumps get measured first.
7. **Bomb in your room (6a).** A bomb that bursts in the room you stand in sounds like the full blast it is. It holds
   3.15.0 only if a recorded sandbox barrage under a roof shows a near arrival losing its bang.
8. **Far haze shimmer (2).** Stable far haze over water: no per-frame crawl at the reduced resolution, after a
   still-camera test of the extra halving on and off.
9. **Distant mushrooms beyond the slots (5).** A cheap far form, or a higher cap measured on the scene bench, so
   dozens of mushrooms across the map stay visible. The same item lifts the "nearest 16" dust cap.
10. **Smoke and blocks (4).** Outdoor smoke stays out of closed rooms and banks against walls and slopes. First
    step: an indoor test for clouds from outdoor sources. Full step: a per-cloud flood-fill grid (needs a design
    document and review).
11. **Barrage mix (6b).** Closer hits stay distinguishable from farther ones inside a dense barrage.
