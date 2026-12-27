---
paths:
  - "mod/src/main/java/ua/zentix/incoming/client/**"
  - "mod/src/test/java/ua/zentix/incoming/client/**"
---

# Client (`client/`)

Effects layer and particles: `client-fx.md`; models: `client-models.md`; sound: `client-sound.md`; map tiles and DH:
`dh.md`; replay: `replay.md`; client nuke: `nuclear-client.md`.

## Pitfalls
- Moving conventional effects (`Effects` timelines and `BlastTime` stamps, `SmokeClock`, `FireSmoke`, `FxPool`,
  `Fragments`, `CameraShake` jolt and lean, heat shimmer) run on the client level's tick, `ClientTicks.runs()` (decided
  in pre-tick as vanilla's `TickRateManager.tick` will): pause, `/tick freeze` and a Flashback pause stop them, `/tick
  step` moves them, `/tick rate` paces them (`ClientTicksTest`). Their frame readers use
  `getGameTimeDeltaPartialTick(false)`, never the camera event's partial (it cycles with the player's own motion and
  rocks a held clock). What follows the eye or body (flash fade, concussion, hearing, foot support) keeps ticking and
  takes the camera partial (`CameraShake.offsets` `bodyPartial`; else foot support steps at 20 Hz).
- A blocked client thread loses ticks (`Minecraft.runTick`: at most ten a frame). `ClientStall` counts them and, when
  the server's game time arrives ahead, moves effects by the lesser through `CountedJump` (`ClientStallTest`). With
  NeoForge's channel the time comes as `ClientboundCustomSetTimePayload`, not vanilla's packet: watch both. Paused,
  frozen, replay seek or video export move nothing. Wall time to client ticks: `ClientTicks.nanos()`
  (`Minecraft.getTickTargetMillis`, set by Flashback from replay speed), never 50 ms.
- An effect's age is source ticks from server elapsed time (`BlastTime`), never `Effects` invocation count (it calls an
  effect twice on its birth tick); a packet arriving after the whole ground jolt does not replay it (`GroundShake`).
- HUD countdowns (ETA, nuclear detonation) go through `Countdown` in whole seconds from `TickTime.at`: a bare
  `long + float` is float and steps by 128 ticks on a 2·10⁹-tick world (`TickTimeTest` rejects bare sums); rises under
  half a second are held so late packets never run it backward.
- `ClientLevel` computes sky darkness only in its constructor: `getMaxLocalRawBrightness(pos)` stays daytime all
  evening. Use `getMaxLocalRawBrightness(pos, FlashEyes.skyDarken(level))`.
- The client gets only `MOTION_BLOCKING`/`WORLD_SURFACE` heightmaps; client and shared code use `MOTION_BLOCKING`.
- Under Iris everything drawn before the world's end goes through the shader pack and its fog eats distant visuals:
  our visuals draw in `AFTER_LEVEL` (check `tools/client_scenario.sh nuke shaders`). There Iris leaves depth writes off
  (`FinalPassRenderer`) and clears respect write masks: enable masks before clearing own buffers, then restore
  (`FarModels`; else atlas depth accumulates and tears distant models).
- A pack's blending of one buffer (`blend.<program>.<buffer>`) passes the game's cache by: after any particle under Photon OpenGL blends "one, one minus alpha" while the cache says "alpha", and
  every later call for the usual way is skipped. `FrameBlend.agree` puts both right before all else at `AFTER_LEVEL`. A veil that suddenly adds its whole colour is this fault: compare
  `glGetInteger(GL_BLEND_SRC_RGB)` with what was asked.
- `Camera.getLookVector/getLeftVector/getUpVector` are live fields: JOML `rotate`/`mul`/`cross` without `dest`
  corrupt them for later readers (effects-layer quads then face away: flat flame pancakes, dots in salvo trails).
- Camera rotation about a world axis (`CameraShake.leaned`) composes a matrix and decomposes it back to heading,
  pitch, roll (`rotationYXZ(π − heading, −pitch, −roll)`); adding angles works only at horizon gaze. Float JOML errs up
  to 0.03° near heading zero: check in double. Near vertical gaze heading/roll may flip 180° (rotation stays
  continuous); readers without roll (`DisplayRenderer` billboards, F3 axes) flip briefly.
- Conventional camera: tremor (`CameraShake.tremor`, presentation, 8.5–12.5 Hz, starts and ends at zero), lean
  (`BodySway`), head on neck (`BodySway.motion`). The nuke has no neck (`sway(…, false)`).
- After the world, render from the frame eye (`FarDraw.eye`, from stage matrices), not camera position: view bob moves
  the eye up to 0.1 block (vanilla in projection, Iris in view matrix, `MixinModelViewBobbing`); a quad pulled toward
  the camera (glare at 0.25 block) swings a third of the screen. Own view `FarDraw.begin(e, eye)`, frustum
  `FarDraw.viewProjection`.
- GUI layers below the crosshair (flash, concussion) hide with F1 like pumpkin blur; sandbox frames of them need
  `hud on`. GUI post-processing: `GuiGraphics.flush()` first (else camera overlays cover the blurred frame), then
  `getMainRenderTarget().bindWrite(false)` (the pass leaves its own target bound), size by
  per-frame `resize`. `PostChain` misses `RadiusMultiplier` nested in `BlurDir` (vanilla `post/blur.json`): per-pass
  values need their own `uniforms` entry; `PostChain.setUniform` sets every pass.
- Distant visuals (`FarSprites`) are premultiplied alpha, haze via opacity, real angular size without a minimum (a
  subpixel object is a 1.5 px spot with the same energy). The fireball frame stands at the sphere's front half
  (`FarSprites.BALL_FRONT`): a plane through the centre sinks into the ground seen from above. Glare occlusion: 7 rays
  over the visible disk (two rays at a tower corner both hit it), terrain beyond render distance, blocks within, plus
  the screen probe (`client-fx.md`). An occluded ball's air halo (`FarBlasts.behind`) sits where lit air begins, never brighter than the open ball's veil: a quad
  at the source cuts houses at its distance into strips.
- A diving round's track ends at the blast point on the explosion tick (`FlightTrack.impact`): the 2-tick playout lag
  leaves it 20–30 blocks short. Engine sound lasts until the blast front reaches the ear (`ClientSounds.FADE`): the last
  far-flight packet can precede the explosion by ticks.
- Zoom mods (Ok Zoomer) change FOV at the `GameRenderer.getFov` return: the target frame takes angular size from the
  frame matrix (`ScreenProjection.rect`); `ComputeFov`/`options.fov` miss zoom.
- Concussion and camera litter run only with `blast_effects`; `BlastHit.feel`: an air-defense burst reaches the body
  even with it off. Litter fragments are drawn
  larger but fly as the law's body (fall speed passed apart from size).
- The projectile camera's viewpoint outside the projectile is a client `Marker`, never added to the world. Binocular
  aim past block range marches over `FarTerrain` (`Designator.far`) and is sent as `C2S.AimHint.GROUND`: the server
  checks it as a map site. Map launch-site picks are operator/host only (`MapScreen.mayPickLaunchSite`);
  `RemoteScreen.launchFrom` alone decides whether a strike uses it. Map players are filtered by the server
  (`ServerActions.mapPlayers`; GameTest `mapPlayersShowsOnlyWhomItShould`).
- Map tiles (`TerrainTiles`): a coarse tile is built from four fresh fine tiles (`kids`: a building or stale fine tile
  means wait, never reread DH); prebuild runs while the remote is in the inventory (`map_prefetch`), client-chunk tiles
  in partial ticks capped at 2 ms (`Partial`), a tile with holes rereads when its chunk arrives (`arrived`).
- Screen flash (`FlashFalloff`): by day the screen barely brightens and the sphere lights the surroundings by a few
  percent of sunlight (`daylight`); caves, houses and night get the flash (eye adapted to its surroundings,
  `FarView.adaptation`). Only explosions in view dazzle.
- The nuclear renderer reads the live presentation clock at the frame fraction; replay reads Flashback's fractional
  position each frame (limits: `nuclear.md`, `replay.md`).
- `mixin/client/ChunkMarksMixin` + `client/SectionMarks`: a held chunk sent again whole is drawn anew only where blocks or
  light changed (and the neighbours a changed side touches); new biomes only where something has a biome colour. Vanilla
  marks all of it with all neighbours four times over (a city at .6: 7 FPS in seconds 1-3). A chunk new to the client
  goes the vanilla way. Block entities are new objects after a resend: their sections are always built. `LightSourcesMixin` looks for
  the sky's reach in such a chunk from each column's highest block (by the blocks: a packet's heightmap is the server's live one in single player).
- **Ruins built ahead** (`client/RuinsAhead`, with Sodium `client/sodium/SectionsAhead` and `mixin/sodium`; the server's side in
  `nuclear-world.md`). A chunk as the wave will leave it is a `Twin`; Sodium's own task builds its sections from copies of the twin, the results
  are held, and `submitSectionTask` hands one over when the real section came with the same blocks. One way for a flight and a sudden burst,
  only the time differs. Off: `-Dincoming.ahead.off=true`. One log line a strike: built, shown, came as foreseen, different. Pitfalls:
  - A twin or a neighbour that comes later puts out of date what was built with the older one (`Twin.version`, `Source.current`).
  - A mark is put off only when what changed is the ruins as foreseen, and Sodium's copy of that section is dropped all the same (`incoming$stale`), or a
    neighbour is built from it. `SETTLE` later a shown section is compared with the world (`differs`: blocks at its sides, light, biomes) and drawn
    again where it is not the same: the twin's light is that of one chunk alone (`CopyLight`).
  - A held section goes when a block beside it changes after its chunk came (`outdated`; single blocks by `BlockChangedMixin`), else its picture has a hole there.
  - The server's memory of what was sent is of one `BuildsAhead`: a new renderer, world or dimension says it again.
  - See-through sections and those with model data of block entities are not held: they are built when they come.
  - The server's lag stretches the wave's way: twins are dropped by the last chunk that came, not by the wave's time alone.
