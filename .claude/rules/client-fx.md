---
paths:
  - "mod/src/main/java/ua/zentix/incoming/client/fx/*.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/layer/**"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/particle/**"
  - "mod/src/main/java/ua/zentix/incoming/client/far/**"
  - "mod/src/main/resources/assets/incoming/shaders/**"
  - "tools/gen_particles.py"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/*.java"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/layer/**"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/particle/**"
---

# Own particles and the effects layer

Narrow rules: `client-views.md` (camera feeds), `client-fx-passes.md` (see-through blocks, half resolution, water
decal), `client-bloom.md`, `client-heat.md` (fire light, shimmer), `nuclear-client.md` (fireball),
`client-plume.md` (flame, trail), `client-blast-fx.md`, `client-smoke.md` (thin smoke, past strikes), `matter.md` (all other smoke and dust).

## The layer
- Own particles (`fx/particle`, pool `FxPool`) draw in their own layer after the world (`fx/layer/FxLayer`,
  `AFTER_LEVEL`), never vanilla's particle engine: its queue is unsorted (later-born on top: near launch smoke behind
  distant columns), silently evicts old particles, and a distant picture drawn after the world lies over near smoke.
  The layer sorts all quads far to near, one premultiplied blend (sparks and flashes alpha 0, flame covers and glows).
- Two programs draw its quads: `fx` with smoke tubes, `fx_plain` without (`LayerPrograms`; both are `include/fx_corner.glsl` and `fx_pixel.glsl`). A card keeps the registers
  of a program's dearest branch for every pixel: 117 with the tubes, 48 without. So a stretch of the sorted quads where no tube draws in this pass goes by
  `fx_plain` when it covers as many pixels as a quarter of the frame (`HalfPass.runs`); a new dear branch goes beside the tubes, never into `fx_pixel.glsl` (`tools/amd_shader_check.py --only '^fx'`).
- Hardware depth misses DH/Voxy LODs: the layer reads world distance behind a pixel (`SceneDepth`, LOD depth included).
  Never cache a GL attachment by texture name (`SceneDepthLayerTest`): a GUI-scale change recreates the main target
  under the freed name (IDE runs hide it with random names).
- Vanilla `position_tex_color` discards alpha under 0.1 (faint smoke, glow, subpixel dots vanish): the layer uses its own
  `fx` shader. `BufferBuilder.setColor(float…)` writes a byte without clamping: above 1 it overflows. Vanilla fog turns
  blue in rain (`FogRenderer`): never mix distant haze with its colour.
- Own sheet `FxAtlas`, not the Minecraft atlas: `MipmapGenerator` zeroes alpha under 96/255, so smoke behind a wall 100
  blocks off vanished. Close particles draw as from the Minecraft atlas (nearest texel, cut under
  0.1: soft particles add up to murky haze); smoke, dust ring, flame, fireball (`FxParticle.soft`, `FxQuads.softTexels`)
  are bilinear inside their 64 px cell (`SOFT_CELL`) and fade over the cut (`SoftTexelsGlslTest`). A blocks-large glow
  uses `Spec.smooth()` (nearest texel broke a half-screen arc flash into squares).
- The halo `far/glow` larger than a quarter of its picture is computed by formula (`fx_pixel.glsl` `glowAlpha` = 
  `tools/gen_particles.py`, checked by `PallGlslTest`): a 64² picture stepped a screen-wide veil in 25 px squares. Warhead
  trail head and nuclear flash afterimage use only the formula (`nuke_flare` shader).
- Glare and veil of a bright source sit at the eye and are not cut by their own pixels: a probe per source
  (`SourceProbes`, `fx_probe`) measures world distance over the source's upper half disk; a quad takes its probe by
  number (`FxQuads.seenBy`). A terrain ray (`Sightline`) alone misses DH LODs: fire outside the city shone through
  distant houses. The probe also takes engine matter (`matter_front.glsl`, `tools/matter_front_gl.py`) to the source's front
  edge, balls (`nuke.glsl` `nukeThrough`, same numbers as quads, a source's own ball excepted). The nuclear
  ball's glare and veil use the same probe (`FarSprites.eyeLight`). Glare quads are not cut at corners by matter
  (`fx.vsh`: light comes from the source). The probe runs after `NukePass` and the engine.
- Under Iris the layer runs after the pack's passes: the pack neither lights nor fogs it. Light is the Minecraft light
  map; where the client has no chunk, open sky (vanilla is dark there: salvo smoke turned to
  black beads). Plus the frame's fireballs (`FxLights`: up to 4, (r/d)² against eye light, never brighter than day; else
  night dust by a yellow ball came out lilac), capped by the fire's own frame brightness (`FxAtlas.fireLightAt`,
  `fireball.json` from `tools/bake_fx/pack.py`; else soot under a night ball rings orange).
- Minecraft fog dims particles rather than tinting (fog-coloured patches at the draw edge lie as beads on trails);
  beyond 0.8 of draw distance particles fade by `FxFrame.near` (1 − `FarView.farShare`) while the distant picture takes
  over, also with DH (no vanilla fog there).
- Under Iris the first-person hand is in world depth at `AFTER_LEVEL` (`HandRenderer.DEPTH` × 0.125: 0.09–0.115 m);
  vanilla draws it after the layer. The pall skips those pixels (`PALL_HAND` 0.12 m in `pall.glsl`, `PallHandTest`) and
  resolve writes them invalid. The composite adds fireball light only through `flashOpening` of raw skylight at the eye.

## Eye and light
- One eye adaptation per frame for all conventional light (`Sight.exposure`, `FarView.exposure`: sky plus this frame's
  balls, pools, fires, debris collected by `HeatPass` before the quads; projectile torches from the previous frame; the
  previous frame's fire alone over-lit a flash's first frame). `Sight.adapted` only for nukes, `Sight` and the screen
  flash (`ExposureSourceTest`).
- Sky light on thin smoke equals light on blocks in the open (`WorldLight.open`: light map sky 15, block 0, ~0.3 at
  night), not `FarView.ambient` (0.17: smoke darker than moonlit stone); the tint is Minecraft's cloud colour
  (`ClientLevel.getCloudColor`), not the light map's (blue at sunset). Particles take the map in `fx.vsh`,
  sky share × `FxSkyFix` (`FarViewSkyTest`). Fire light on particles is a share of white (night lives in eye
  adaptation); the veil at the eye also takes the frame's fire (`FxLights`).

## Particles and pieces
- Particle slots by `FxBudget` group (fire, shock rings, litter, splashes, flashes, sparks, ash): a full group refuses
  births. Never thin births by fill (the first impacts' long-lived particles
  would starve later ones). A new kind gets its own group (`Spec.budget`). Frame culling by the whole quad's sphere
  (`FxParticle.reach`). From some hundreds of particles on helpers of the background pool take part in a tick (`Shares`): `FxParticle.ahead` may only
  read the world and change its own particle; smoke trails and the vanilla sweep stay on the game's thread. Smoke and dust are never particles (`matter.md`); the one exception is a pinch of it off a crack (`Fx.veil`, `ground-tremor.md`), too small for the engine's cells.
- Fragment hits (`fx/FragmentHits`, not the nuke's `fx/Fragments`): the first `SHOWN` × `Fx.density` rays with the
  server's seed and axis (`warhead/FragmentModel`), within `RANGE`, on the arrival tick (`BlastEffects.FragmentQueue`);
  the fragment itself (below the Draper point) is not drawn. Burning fuel drops only from a fuelled tank, each with a
  smoke trail (`Puffs`, est. soot).
- Block chunks (`fx/Fragments`) are vanilla engine particles on the block sheet: an opaque cube takes world light, fog
  and pack like a block and writes depth. The engine evicts silently and clears on world change without `remove`, so
  `Fragments` counts live pieces itself (unticked over 2 ticks = gone); limit 1200 at `Particles: All`; when full a
  nearer piece evicts the farthest (the wave travels toward the camera) (`fx/FarthestPool` heap, `FarthestPoolTest`); sources share slots (`Fragments.share`,
  at least a quarter each). Open air skips vanilla's sweep (`util/OpenBox.clear`; a step that may touch a block, or a piece near a Sable craft:
  `Particle.move` decides; `OpenBoxGameTests`). Crater clods (`BlastEffects.Clod`) do the same. In a frame a piece lays only the faces turned to the eye, by the light read once a tick. A grounded piece stops tumbling and crumbles after a second; first tick
  pulls its box out of blocks. Pieces are bodies of their material (`Fragments.Kind`) under wind (`Fragments.Wind`, nuke `BlastGust`) with quadratic drag,
  exact per-tick step (`Fragments.step`: a leaf's 3-tick settling diverges under Euler); lift 0.02–0.12 off ground,
  up to tan 25° off an edge (`LIFT_EDGE`); real gravity 0.0245. A crown piece is a foliage tuft (a single leaf is
  subpixel at 60 blocks); glass texture from a block-sheet corner (particles skip transparent pixels).

## GPU, drivers, telemetry
- Module GLSL globals start with a value (`ShaderSourceTest.everyGlobalStartsWithAValue`: NVIDIA zeroes registers,
  others do not; an undefined global froze an RX 6600 XT). An absent 3D map binds `Empty3D`, never object 0. Check a
  second compiler without a GPU: Mesa llvmpipe via EGL surfaceless reports "used uninitialized" and link errors.
- `GpuWatch` (the matter engine's class; per session, not per view): a stalled frame turns the engine off with a chat line
  (`OurSurroundings.off`), at most twice until the game is calm again (`MatterDraw.Rest`), then for the session; GPU time minus render-thread time between stamps (a driver compile idles the
  GPU); llvmpipe not watched. GPU time uses `GL_TIMESTAMP` pairs, never `GL_TIME_ELAPSED` (one query in GL; Minecraft
  holds it under F3's GPU meter).
- AMD's Windows driver compiles each program in game, unseen by `GpuWatch`: `tools/amd_shader_check.py`,
  run after a shader change, fails past `tools/fixtures/amd_shader_budget.json`; growth needs a PR reason and
  `--record`.
- What a first strike asks for is asked at world entry, unseen and unheard: `FxLayer.rehearse` runs the layer's passes one a frame
  (a new pass joins them: log `Effects layer: warm-up n of 8`; `… again`: another mod replaced a program; a program that comes too late is named, `Program … draws for the first time after the warm-up`), `client/StrikeWarm` loads a strike's classes and runs its pure
  laws in the background, `fx/StrikeRehearsal` runs what asks the world (fragments, litter, echoes, trails) 1 ms a frame and
  lets pieces without size or light fly in the game's own particle list, where other mods take part. Vary what it plays (ages, ways, materials): Java
  throws away code compiled for the one case it has seen, and `jfr print --events jdk.Deoptimization` of a first hit names what is missing. New
  landing code on the client thread joins one of them, and is measured there cold.
- `FxLayer.describeTiming` stays a light query; `SceneDepth.describe` never reads textures (a readback syncs the GPU, `SceneDepthTelemetryTest`): RenderDoc tells what they hold.
- Layer GPU time: `fx/layer/LayerTimes` runs only while its line is read (F3, the sandbox's log).
  Marks at pass boundaries leak into the next pass; `-Dincoming.fx.drain=true` (a run from the sources; never under F3:
  `LayerTimesTest.f3NeverDrains`) adds a drain frame every 2 s with per-part quads (`FxQuads.Part`, set by the writer,
  `LayerPartsTest`; new drawings get their own part); with half-resolution smoke each part draws as the frame drew it
  and target samples count four frame pixels.
