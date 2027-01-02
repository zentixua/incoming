---
paths:
  - "mod/effects/src/scene/java/ua/zentix/scene/view/*.java"
  - "mod/effects/src/scene/java/ua/zentix/scene/PlainScene.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/layer/HalfPass.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/layer/WaterDecal.java"
  - "mod/effects/src/scene/resources/assets/zentix_effects/shaders/core/scene_*"
  - "mod/src/main/resources/assets/incoming/shaders/core/fx_half*"
  - "mod/src/main/resources/assets/incoming/shaders/core/fx_water*"
  - "mod/src/main/resources/assets/incoming/shaders/include/see.glsl"
  - "mod/src/main/java/ua/zentix/incoming/client/aim/S*.java"
  - "mod/src/main/resources/assets/incoming/shaders/core/spread_zone*"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/layer/SeeThrough*"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/layer/HalfPass*"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/layer/WaterDecal*"
  - "tools/see_through*"
  - "tools/spread_zone_gl.py"
---

# Effects-layer passes: see-through blocks, half resolution, water decal

The layer itself: `client-fx.md`. The distance and the see-through surfaces (`scene.view`, shaders `scene_*`) are the scene library's, so smoke behind glass or before far terrain is right without Incoming too: the plain scene (`PlainScene`) and our
layer call the same three stages; only the player's own view captures.

## See-through blocks (`SeeThrough`, `include/see.glsl`)
- By `AFTER_LEVEL` translucent terrain (stained glass, ice, slime, honey, water, portal) has written depth: tested
  against it the layer loses everything behind a window. Cutout blocks (glass, panes, leaves, bars) write no depth in
  their holes.
- Fast/Fancy and Sodium: at `AFTER_BLOCK_ENTITIES` copy opaque depth and colour and clear frame alpha; at
  `AFTER_TRANSLUCENT_BLOCKS` `scene_see` writes X = after − T·before and T into `SeeThrough.glass` (RGBA8) only where
  coverage is partial; fully covered and uncovered pixels stay (0,0,0,0) and hide the layer as on main. Fabulous copies
  main depth at `AFTER_TRANSLUCENT_BLOCKS` and runs `scene_see` on vanilla's translucent target: by `AFTER_LEVEL` the
  transparency chain has replaced main depth, so without the copy Fabulous loses the layer's occlusion. Shader packs and
  secondary views stay `NONE` (the layer is then hidden behind translucent blocks).
- The copies cost +0.6–0.7 ms at 2560×1600 (100 strikes): run only while the layer drew last frame, something was drawn
  between stages (`Drawn` query) and `scene_see` found a partial pixel recently (`SURFACES` query; else every fourth frame
  looks). Queries are read when available, never waited for: a window coming into view is seen
  through within four frames.
- `scene_depth` writes RG32F (r: what hides the layer; g: nearest surface, see-through or not) and hardware depth `hard`;
  `FxGlass` is unit 16. One surface per pixel: behind it a fragment is T·light + opacity·X; shimmer bends only air in front; flash light relights behind as W = (frame − X)/T
  (`seeRelit`); probes take T; the water decal and half upsampler key on g. Exactness: `SeeThroughGlslTest`.
- A program takes at most 16 samplers, GL's minimum (Apple: exactly 16; `tools/shader_samplers_gl.py`): readers use g of
  a distance texture they already sample.
- `OpenAir` (light of sky and lamps in blocks round the eye, 160×64×160): at most `OpenAir.FILL` section reads a frame,
  unread is open (a fresh window cost 349 ms in one frame, `OpenAirTest`). A held section whose light layer the engine
  replaced (`OpenAir.changed`) is reread nearest first; an engine handing a new layer each read (`OpenAir.engineCopies`)
  latches to rotation, one INFO line. While a wall breaks the engine's light is not of the picture's moment: the fourth channel (`OpenAir.late`, for a second) stands in for it, read by the nuclear ball's light. Passes of one picture share it (`OpenAir.picture`: the world's stage, not the frame's
  event, which a replay's export lacks; per view).
- Another mod (Almighty's web pages) turns the main target's stencil on in mid-game: the depth comes anew in another format at the same size and under the same name, and a driver copies depth only between equal formats, in
  silence. So depth is copied by `FrameCopy.depth` alone: the format is asked at every copy (`FrameCopy.format`), the copy is emptied first, never an older frame's. Check: sandbox `target again`, smoke, `target stencil`, another view.
- Known limits: smoke between two panes takes both tints; a vanilla
  particle drawn in front of a pane takes its tint; relight behind a pane is inferred from the composited frame (exact
  alone, 0.30 vs 0.22 under dust or rain); two coplanar panes mix over half a half-res pixel; an opaque
  vanilla particle behind a pane hides the layer at the pane; a pane under dense dust
  keeps its unattenuated X; piston-moved glass is no surface; an effect's first frame tests world
  depth. Checks: `tools/see_through_check.sh` (sandbox `pane`), `tools/see_through_gl.py`.

## Rain and snow (`LateWeather`)
- The game draws them within ten blocks of the eye and before the layer, which then hid them: a cloud stood in the rain like a picture pasted over it. While the layer draws
  (`SeeThrough.wanted`), the game's own call is held at its head (`LevelRendererMixin`) and made after the layer. Not under a shader pack, in Fabulous graphics (its last pass leaves
  no depth of the world) or in a camera mod's view: there smoke still covers the drops. Smoke nearer than the drops does not hide them.

## Half resolution (`HalfPass`, GPU Gems 3 ch. 23)
- Soft quads at least `HalfPass.WIDE` (24 px) across (smoke tubes, eye glare) draw into an
  RGBA16F half target (premultiplied light, alpha transmittance), laid once (`fx_half_composite`) with depth-aware
  upsampling over a checkerboard min/max depth (`fx_half_depth`): bilinear where four samples share the pixel's depth
  (10 %), else the nearest-depth sample. Thinner quads stay full resolution (steps and holes at half). No hardware
  depth: world occlusion by distance (`FxHalf`); outputs clamp to 0..1 (a NaN drew black blocks).
- Order per 64 px tile: the cut is the sorted place of its last full-resolution quad; soft quads behind it draw in the
  frame, in front into the target, so layer order holds exactly. Nearer late quads (eye glare, particles at the camera)
  draw over the lay and set no cuts (`Plan.late`). A quad spanning both sides draws in both passes clipped
  (`gl_ClipDistance`) to its tiles' rectangle (`HalfCut`, `HalfRect`). Two draws plus one lay a frame: per-fire lays
  (~30–40 µs each), whole-quad decisions and per-run draw calls all cost more. `HalfPassTest` composes random tiles.
- Cut and rectangle textures upload through an unpack buffer with new storage (from client memory: 14–18 ms a frame,
  `HalfPassUploadTest`, layer line `uploads`).
- The game's clouds write their depth but are see-through: `SeeThrough.clouds`, round their draw, makes them such a surface, or a cloud shows the land behind it clean of
  dust. Past the fog they have the sky's colour, and `SceneDepth.clouds`, called before `update`, makes such pixels sky. Neither under a shader pack; the first not with
  Fabulous graphics either, which draw them into a target of their own. The dev client films with clouds off: check them by hand (`options.txt`, `renderClouds`).

## Water decal (`WaterDecal`, `fx_water`: a nuclear wave's dark ring)
- Full-frame pass before the quads, no hardware depth: place from `SceneDepth` and inverse matrices (distance along
  the view axis: vanilla view sway is in the projection). Still-water top at 8/9 block; Fabulous lacks water depth (no
  ring on lakes).
- The surface is a horizontal plane from neighbour samples on both sides of each axis (nearer in height wins), never
  `dFdx`/`dFdy` (an edge jumps to the background: dots on treetops and ridges). Tolerated drop: depth noise plus a tenth
  of the step across the ray, ≤ three pixel steps; height tolerance 0.01 block near (chest, snow layers within 0.014 of
  8/9) to 0.037 at the draw edge.
- Under a shader pack (`IrisApi.isShaderPackInUse` by reflection) waves move the top: band widened `PACK_DROP` down,
  `PACK_RISE` up, `PACK_STEP` between vertices, `PACK_JITTER` for TAA jitter (`WaterDecalGlslTest`); swaying foliage still leaves rare dots; the decal darkens
  what the pack drew. Beyond 0.8 draw distance the surface is sea level (DH draws whole-block water): lakes above it take no ring.
- A pack's TAA jitter moves a height at 900 m by ±0.2 block, more than parts water from land: a plain at sea level blinked at
  15 Hz. Past the draw distance, and wherever the shift exceeds `SURE`, a ring lies by known water: loaded chunks block by block
  (`NearWater`), else, near sea level, its owner's coarse map (`WaterDecal.Waters`: `PallGround`); never by height alone.
- Ripple and foam noise is per ring from its centre (world coordinates in float lose fractions, modulo tears); foam
  streaks along the wind in the ring's polar frame with the angle in 24 world-axis sectors (camera-relative angles drag
  the pattern as the camera circles). Ring profiles: own 64×4 RGBA8 texture.

## The zone in the sight (`client/aim/SpreadZone`, `spread_zone`)
- Where a salvo's rounds may land: a circle laid on the land by `SceneDepth` (g), so far land of Voxy and Distant Horizons has it as the near land does and there is one
  picture for both. It runs in the layer after the water decal (under smoke); the layer works while the sight has a zone, player's own view only.
- What stands over the land is looked through, or crowns, poles and wires cut the circle into lumps and sheets: a pixel higher than the firm top of its column goes on along
  its ray to the firm land (`SpreadGround`: `DustTop` without crowns, then an opening by three blocks against anything thinner; loaded chunks, else `TerrainTiles.sightGround`: far land read block by block, never a coarse summary, off by half its cell).
  Unknown ground: the pixel's own place. Roofs, walls and cliffs are firm and bear it.
- The place aimed at on far land is the pixel under the crosshair (`SightPass`, read back without waiting): the map's heights (`FarTerrain`) are known round the player only,
  and a ray over them passed through a wood 1 km off and struck 800 m behind it. Without a mod that draws far land they are still what the sight has. `TerrainTiles.sight` has the
  ground where the sight rests read at once, as many tiles as the source reads side by side.
- The ground is read 1 ms a frame, nearest first, and kept while the sight is up; the zone is drawn only on ground that is read (under the circle and, to come up, before it), or it lies on the crowns and jumps off them
  a moment later. A far tile still on order is not read (`TerrainTiles.sightRead`), however often it was asked for; ground that a resting sight has lacked for three seconds (`SightRest`) is waited for no longer and, with `map_prefetch` off, nothing is: the zone then lies on what is known. The edge has one width on the screen: distance to the circle over its change to the neighbour
  on the same surface, never `dFdx`. Where something firm hides the land the tint ends without an edge: the line is only where the zone ends.
- After a change: `tools/spread_zone_gl.py` (crowns and wires leave the circle to the pixel), `SpreadGroundTest`; the sight led over a wood, film or price, and on Voxy's far land (`far`):
  the sandbox's `sight` (its options: `commands.md`).
