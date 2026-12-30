---
paths:
  - "mod/src/main/java/ua/zentix/incoming/client/fx/layer/Ball*.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/layer/Solid*.java"
  - "mod/src/main/resources/assets/incoming/shaders/**/*ball_*"
  - "mod/src/main/resources/assets/incoming/shaders/core/fx_nuke_shadow*"
  - "mod/src/main/resources/assets/incoming/shaders/core/fx_nuke_soft*"
  - "mod/src/main/resources/assets/incoming/shaders/core/fx_nuke_hand*"
---

# Shadows of a nuclear ball, and its light on the world

- Light on the world, bodies, the hand and into the eye is one function, `FlashLight.world` (held with the seen fire); `FlashLight.source` is
  the skin itself. The two differ only below 3000 K. By day the frame's exposure holds the lit side near white (`NukeLight.BLINDING`), else no shade shows;
  how far, says the meter of what the land on the picture gives back (`BallMeter`): no number of its own for a place. Under a shader pack the light goes through the pack's film curve (`packLit`).
- Shadows (`fx/layer/BallShadow`; how: `docs/design/fireball-light.md` 4.5) are rays through maps that stand in the world: heights `BallGround`, blocks `Solids`. Never
  from the frame's depth: they came and went with the turn of the head. After a change of `ball_shadow.glsl`: `uv run tools/ball_shadow_gl.py`.
  - Only the beam is held back; what is scattered and bounced stays. Outside the block window a column is solid to its top; seams are spread over the rays (`u`).
  - The start of a ray stands off its face by the depth buffer's grain, or far ground shades itself in strokes.
  - A ray that begins inside solid blocks goes on until it has come out: as the wave breaks a wall the blocks are the rubble's a frame or two before the picture is.
  - `Solids` codes stay under a half for all but whole blocks: ordinary fire takes over a half for solid.
  - A frozen sandbox reads the land over several frames: `wait` before `snap` after a far jump of the camera.
- The light itself is worked out at half resolution (`fx_nuke_half`), each pixel takes it from the texels on its own face (`fx_nuke_sort`, `fx_nuke_even`), and what lies on none (edges, corners, water, panes, the
  hand) goes through `fx_nuke` pixel by pixel. A change of the light goes into the includes both read (`ball_light.glsl`, `ball_face.glsl`), then `uv run tools/ball_price_gl.py`. Same moment in game: ways `every_pixel` and `shipped`.
- The light meter (`BallMeter`) is read without a change of number format, by the card's own copy into memory mapped for good, and has a timer of its own (`meter`): a reading the driver has to wait for shows up in whatever pass is timed round it.
- One ray a texel a frame, the mean of the last frames by the texel's place in the world (`BallShadow.frames`); fast frames let every second square rest (`rests`). Flicker is judged at the ways `each`
  and `rested` of `dev_client.sh way`, held, picture against picture: on a slow machine `shipped` drops its memory between frames. What it costs: `tools/dev_client.sh variants` (held, and `--live`), by pass `probe`.
- A card runs neighbouring pixels in step: which ray a texel asks is chosen before the loop. A loop over all four that skips three costs near all four, as each neighbour asks another one.
- How open a place is comes from the light engine (`nukeOpen`), which is a moment before or after the picture as a wave breaks a wall: `OpenAir.late`, the fourth channel, stands in for it.
- Textures the card still reads are written through a buffer, never from the game's memory: the driver waits a frame. Each piece sent costs the card as much as thousands of texels: `BallGround`
  keeps the maps here too and sends only what differs, in rectangles, twenty times a second at most.
- A light held under a ceiling is held as a whole (`ballHeld`), never each channel by itself: that turns orange into white and green rings.
- Vanilla draws the hand after `AFTER_LEVEL` into a cleared depth buffer: `ItemInHandMixin` → `NukePass.hand`.
