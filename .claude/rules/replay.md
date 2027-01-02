---
paths:
  - "mod/src/main/java/ua/zentix/incoming/client/replay/**"
  - "mod/src/main/java/ua/zentix/incoming/compat/FlashbackReplay.java"
  - "mod/src/test/java/ua/zentix/incoming/client/replay/**"
  - "mod/src/main/java/ua/zentix/incoming/net/**"
  - "mod/src/test/java/ua/zentix/incoming/net/**"
---

# Flashback replay

Flashback (0.39.10 is the last for 1.21.1; ARR, never redistribute) with Flashback NeoForge Fixed ("the fix mod").

## Pitfalls
- Seeking: the replay server applies a snapshot and reads packets up to the destination in one tick, delivering mod
  packets at once; the fix mod also puts the last packet of each mod type into every snapshot. One-shot event packets
  (explosion, sound, flash, shake) must pass `Replay.event` in `IncomingClient.Hooks`, else they repeat on every seek.
- Liveness: a replay-server end-of-tick marker (`compat/FlashbackReplay`, `ServerTickEvent.Post`) decides liveness; one
  connection's packets arrive in order. After a snapshot the fix mod holds the recording's packets in a line of its own and
  hands them out by 128 a tick (1.0.27), so the marker takes its place in that line
  (`flashbackNeoForgeFixed$deferUntilSnapshotDelivered`, public in the replay server): sent past it, it called past blasts and
  the flash live. Live only after three consecutive advancing markers (`Replay.Markers.SETTLE`): older versions delivered
  at tick end, after the markers. Client ticks cannot detect a seek (the client ticks during it); in export the server
  stops between steps without clearing the snapshot marker.
- The libraries know no replay. Their running events (`base/api/Running`: falls and their ticks, the explosions mod's blasts)
  come through `Running.through`, which Incoming gives to `Replay.event`: what is not news moves the pieces and never touches the
  world, which is at the new place already (`Shown.past`; cutting it took landed rubble away). Where the world is put up anew from a snapshot
  (`S2C.ReplayTick.world`, or the place went back) `Running.anew` ends what ran, or a fall hangs before its house. A jump out of another empties the line: `CUT` goes past it and drops what the first
  began. Known gaps: cracks of walls struck before the recording began, or before the snapshot a jump starts from, are not shown; a snapshot has the last `Began` and the last `Ended` only, so of several falls begun before it one shows, and of two that overlapped a finished one may; a past blast of the explosions mod counts its age from the jump; after a jump over a change of dimension a fall
  of the first one may start in the second.
- Position: the nuclear show uses the editor's fractional position (`getPartialReplayTick`), or in export the frame's
  exact start tick plus fraction; a paused editor gives its held tick; render and tick consumers read it on demand. The
  integer marker only identifies live births and seek membership. A detonation packet judged live is the burst only
  within `Markers.STEP` of its original packet's recording tick once the archive is indexed (`Replay.born`): an export's
  pre-roll reads it thousands of ticks later and judges it live. `RecordedBursts` indexes the archive in the background;
  cold seeks show an estimate until the original packet gives the birth. Checks: `replay` scenario (`SCENARIO replay
  seek` lines), `ReplayTest`.
- Conventional effects follow the replay through the client tick (`ClientTicks`, `client.md`): Flashback paces the
  client timer by replay speed and pauses by freezing the tick rate, so clouds, smoke, shake and shimmer hold and keep
  pace; a seek clears them (`IncomingClient.rewound`). Accepted limit: a freeze-with-delay keyframe between the timer
  call and our pre-tick starts the slowdown a tick early.
- Nuclear detonations: a snapshot keeps the last packet of a type per UUID record component, so `S2C.NukeDetonation`
  carries a random `id` per detonation; without it a seek would keep only the last one. A recording's snapshot can hold
  the packet of a detonation that had faded or been cleared by the replay position; the client drops a faded one itself.
- Chunk-state packets (`S2C.NukeFlashMarks`): a snapshot holds only a type's last packet, so replay clients keep marks
  on chunk unload and show the layer by their own clock (`FlashMarksClient.index`: layer time ≤ clock + 20 ticks). Known
  gap: a far seek to where the chunk arrived before the snapshot may miss them.
- What a mod packet writes into chunks is unknown to the replay's server (its world has only the game's packets) and gone after a jump. So a client that records writes the same as game packets into the recording
  (`FlashbackReplay.also`, `S2C.FlashBurnt`), and in a replay `FlashBurn` takes the marks alone.
- `S2C.SubstationFire` is such a packet too: of several burning substations a snapshot keeps one's age, the others' oil starts anew where the
  camera comes near (`GridEffects.substation`).
- Conventional strike state (`S2C.StrikeClouds`, `strike/StrikeClouds`, `client/far/ClientStrikeClouds`): live cloud
  events (`Blast`, `BunkerImpact`, `Vent`, `Collapse`, `Intercept`) drop in a seek, so clouds and crater fires also go
  as one full-state list per player, on join and at most once a second after new events. The client keeps the last list
  across the seek reset (`ClientStrikeClouds.rewound`), so reset/read order does not matter, and builds each cloud at
  the replay position's age, skipping later-born and live-seen ones. A strike in the last second before the seek point
  is missing until the next list. Clouds and packet are framed (`StreamCodecs.framed`): trailing fields survive, unknown
  kinds are skipped.
- Far land (`client/replay/Far*`, only beside Voxy): a recording holds only the path of Voxy's live database (`voxy_storage_path`), and the replay opens that one. So while Flashback records,
  `FarRecorder` keeps each section Voxy overwrites, whoever does it (`WorldUpdater.insertUpdate`), as it was and as it became, in an action of ours beside the packets (`incoming:far_land_optional`:
  Flashback skips an unknown action whose name ends in `optional`, and no packet of it reaches the client). `RecordedBursts` reads them with the clock, `FarReplay` gives Voxy the state of the replay's tick both ways;
  an export waits for it each tick, and Voxy for its meshes (`FinishedFrames`: Flashback's own word for that does not pass Roxy); after a jump it throws three frames away. **A replay never writes into the player's database:** `FarCopy` lies over it in memory (`VoxyClientInstance.createStorage`), and `FarReplay` writes into nothing else. It extends a class of Voxy's, so the hook, which runs in every world, asks `FarLand.opened` and never it (`OptionalHookTest`).
  Ruins given to Voxy ahead of the wave count from when `VoxyHold` lets them go (`hides`); a recording begun during the flight has no other land than those.
  Not covered: what changes after the recording was stopped, or past 256 MB of far land in it, shows from its beginning, as in a recording made before this. Check: `far-land` scenario (`FarLandCheck`) in a launcher's folder with Connector.
- An export clears what is in the air 40 ticks before its first frame, puts the camera to its place only at the end of them, and gives no more time: what falls or drifts for longer must be made at its age where
  the eye arrives, in the frame (`NukeAsh.frame`: until one is drawn a tick knows the old eye), as after a jump. Check: `export` scenario (`ExportCheck`), run as `far-land`.
- Video export draws frames without `RenderFrameEvent`: state reset only there keeps its pre-export value
  (`NukeLight.fresh` samples by game time). Export (`FlashbackReplay.exporting`, `Flashback.EXPORT_JOB` non-null) is not
  real-time, so frame-budget controls must not lower quality. The frame has the video's size
  (`ExportJob` resizes it): `NukePass` targets, `SceneDepth`, shader `ScreenSize` use it. Diagnostics: `incoming.dev.inbox` (`DevHands`) works in export.
- A recording (Flashback or Replay Mod) holds only the recording client's server→client packets: nothing beyond its
  view, no server-only facts, FOV, screens or aim-down-sights. A camera past recorded chunks shows holes, so film paths
  stay over recorded ground; players'-eyes film moves the viewer on Flashback's server (`tools/replayscan`
  `Film.spectate`), else nearby sounds vanish.
- Recording cost: every received payload is copied into one heap buffer (grows in 4 MiB copies), zipped on the render
  thread at save. No public way keeps a payload out (Flashback's "Ignored Custom Payloads" acts at playback; the fix
  mod's transient list is hardcoded), so an unused bulk stream costs heap and save time: Voxy LOD chunks go trimmed and
  deflated (`voxy.md`). Measure per payload with `tools/replay_payloads.py`.

## Server → client packet format
- Flashback stores mod packets as bytes and reads them with the current codec; one frame is one packet extending to
  frame end, and vanilla rejects leftover bytes. So a shipped format only grows at the end: append with
  `StreamCodecs.trailing(codec, default)`. Never at the end of a nested record followed by other fields (detonations in
  `NukeSync`): records have no length, so append at the packet end (`NukeSync` wall speed and time of day are trailing
  lists). Removing, retyping or reordering needs a new packet ID, the old one kept on the client decoding into the new
  record. Live connections need the same mod version anyway (`IncomingNetwork.version`).
- A packet nothing sends any more, but that shipped, stays registered with an empty handler and its samples
  (`NukeMaterialSources`, `NukeMaterial`; `SeaLevel` still hands its value to the library, which has its own packet); a shipped field nothing reads stays in the codec (`NukeSync.materials`,
  `NukeDetonation.ground`).
- Guard `S2CGoldenTest`: byte samples per format in `src/test/resources/s2c-golden/<id>.<n>.hex` (last = current; if
  absent the test writes it and fails: verify and commit). The codec must decode each and write exactly the latest.
  Never edit or delete a shipped sample: a changed or deleted `.hex` in the diff is a format break. Only shipped
  releases are covered; formats of unreleased builds are unsupported.
