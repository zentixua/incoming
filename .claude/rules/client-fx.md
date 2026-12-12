---
paths:
  - "mod/src/main/java/ua/zentix/incoming/client/fx/**"
  - "mod/src/main/java/ua/zentix/incoming/client/far/**"
  - "mod/src/main/resources/assets/incoming/shaders/**"
  - "tools/gen_particles.py"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/**"
---

# Own particles, effects layer, trails

Neighbouring rules: `client-pall.md` (nuclear pall volume), `client-plume.md` (flame, boosters, trail),
`client-blast-fx.md` (conventional blast effects), `client-smoke.md` (cloud volumes).

## Pitfalls
- Camera feeds are render invocations, not player frames. `FxViews` remembers the true primary camera/target outside
  nested rendering: camera mods can replace both Minecraft getters. A secondary scope starts before nuclear fog/light
  preparation, saves all optical/history/plume state and restores its parent after `AFTER_LEVEL`. Use that invocation's
  `AFTER_ENTITIES` matrices: Vista restores the outer global matrix before dispatching `AFTER_LEVEL`.
  Never assume the window or current main-target getter identifies the output. Validate the bound depth texture and
  viewport; unsupported default, renderbuffer or multisample targets skip Incoming FX with one INFO message, without
  copy/resolve fallbacks. Override `ScreenSize` after default uniforms at each FX shader bind. Secondary views use
  world depth only, their own LOW pall history and smoke plan, and never end the primary LOD frame or clear its plumes.
  Four lazy secondary histories live for five seconds after last use; pin suspended scopes, retire replaced attachments,
  and skip a fifth live feed instead of repeatedly allocating histories. The primary path retains its storage/order.
  `NukeLight.prepared`, exposure and fog belong to the view; body flash, hearing, concussion and camera shake belong to
  the player. A delayed smoke worker must capture its own Draw, never the currently bound view's static job.
  Secondary visibility rays have per-view tick budgets (16 terrain traces, 8 glowing-ball checks; no catch-up burst).
  Views of one frame time reuse the first one's trail point laws (`FarFlightView.LAW_T`; `TrailViewsTest`).
  Preserve initializer sentinels too: bloom texture/FBO arrays start at -1, never zero/default framebuffer.
  Regression fixture: `tools/client_scenario.sh viewfx vista`, `INCOMING_VIEWFX_FEEDS=4` for four TVs, `INCOMING_VIEWFX_STRIKES=100` for raid cost; omit `vista` for
  the ordinary renderer. Vista/Moonlight are scenario-only runtime mods; no production dependency or camera-mod mixin.
- See-through blocks (`fx/layer/SeeThrough`, `include/see.glsl`): by `AFTER_LEVEL` translucent terrain (stained/tinted
  glass and panes, ice, slime, honey, water, portal) has written depth; tested against it, the layer loses everything
  behind a window. Cutout blocks (glass, glass panes, leaves, bars) write no depth in their holes. Fast/Fancy and Sodium
  (`BLEND`): at `AFTER_BLOCK_ENTITIES` copy the opaque depth and the colour and clear the frame's alpha; translucent
  blending leaves coverage 1 − T in alpha; at `AFTER_TRANSLUCENT_BLOCKS` one pass (`fx_see`) writes X = after − T·before
  and T into `SeeThrough.glass` (RGBA8) only where coverage is partial; fully covered pixels (opaque particles, the mod's
  block fragments, drawn there in Fast/Fancy) and uncovered ones (depth only: a boat's water mask) stay (0, 0, 0, 0) and
  hide the layer as on main. Fabulous copies the main depth at `AFTER_TRANSLUCENT_BLOCKS` (still opaque) and runs `fx_see`
  on vanilla's translucent target (X, 1 − T); by `AFTER_LEVEL` the transparency chain's final blit has replaced the main
  depth, so a Fabulous frame without the copy loses the layer's occlusion (sandbox `graphics fabulous`, `std_near`). A
  shader pack and secondary views stay `NONE`: the main path, hidden behind translucent blocks. The copies cost GPU
  bandwidth (+0.6–0.7 ms at 2560×1600 with 100 strikes, scene bench): they run only while the layer drew the previous
  frame, something was drawn between the stages (`Drawn` query) and `fx_see` found a partly covered pixel in a recent
  frame (`SURFACES` query; without one, every fourth frame captures to look). Queries are read only when available, never
  waited for: a window coming into view is looked through within four frames. `fx_depth` writes the distance texture as
  RG32F (r: what hides the layer; g: the nearest surface, see-through or not; equal without see-through) and the layer's
  hardware depth (`hard`); the layer draws through `SceneDepth.bindLayer` (frame colour + `hard`); `FxGlass` (own unit 16)
  is `SeeThrough.glass`. One surface per pixel (vanilla Fabulous keeps one): a fragment behind it is laid as
  T·light + opacity·X; the pall composite splits its medium at the surface (`mediumTo`: near volume to the surface, the
  rays cut there by the noiseless field and the smoke's mean field); heat shimmer bends only air in front of it; flash and
  fireball light relight the world behind, W = (frame − X)/T, taking T×its change (`seeRelit`); probes take T;
  the water decal and the half-resolution upsampler key on g (its reduction keeps one frame pixel's pair). Exact compositing:
  `SeeThroughGlslTest`. Readers of the surface's distance use g of the distance texture they already sample: the pall
  composite is at 16 samplers, GL's minimum (Apple: exactly 16; CI `tools/shader_samplers_gl.py`): the lightmap
  is the mushroom table's row (`MushroomField.LIGHTMAP_ROW`), the dust's ray-frame read one array (`DwHalfRead`). Limits: smoke between two separate panes takes
  both tints, mushroom extinction at the pane uses its mean field, two coplanar panes mix over half a
  half-resolution pixel, an opaque vanilla particle behind a pane hides the layer at the pane, a vanilla particle drawn
  after translucent terrain in front of a pane is looked through with the pane's tint, beyond the near volume (256 m) the
  pall split shares the rays' light by extinction (dark smoke in front of a far pane with lit smoke behind it: 0.25
  against 0.20), the relight of a world behind a surface infers it from the composited frame (exact for the surface
  alone; with pall or rain in front of the pane 0.30 against 0.22, the error main has for any pixel under pall), a pane
  under dense pall in front of it keeps its unattenuated X behind opaque smoke, piston-moved glass is not a surface, and
  the first frame of an effect is tested against the world's depth. Checks: `tools/see_through_check.sh` (sandbox
  `pane`), `tools/see_through_gl.py` (the shaders on llvmpipe).
- Under Iris the first-person hand is in world depth at `AFTER_LEVEL` (Iris draws it inside the world pass with the depth
  range × 0.125, `HandRenderer.DEPTH`), so the layer reads it as world 0.09–0.115 m away; vanilla draws it after the layer.
  The pall skips those pixels (`pallHand`, `PALL_HAND` 0.12 m in `pall.glsl`, `PallHandTest`): resolve writes them invalid
  (no history: reprojected as a world point 0.1 m off, the hand would take dust from elsewhere). Composite adds only fireball light admitted
  by `flashOpening` of raw skylight at the eye (no dust or shadow); torches cannot admit it through a sealed roof.
- Never cache a GL attachment by texture name (`SceneDepthLayerTest`): a GUI-scale change recreates the main target
  under the freed name; IDE runs hide it (random names).
- `FxLayer.describeTiming` must remain a lightweight telemetry query. `SceneDepth.describe` reports the LOD source
  without reading textures (a readback syncs the GPU and scans millions of floats); full-resolution depth
  coverage/readback is opt-in through `incoming.nukeDiag`. `SceneDepthTelemetryTest` exercises a valid-sized LOD frame without a GL context.
- Resource loading exercises one nuclear volume program per primary loading frame. A disabled mushroom row with
  foot lighting enabled and an empty wall use the production targets, texture formats and blend states. The primary
  view also stages in-place program replacements detected by shader instance and GL ID. Secondary views reuse
  the shared programs with their own targets and histories. The completion log follows the primary GPU drain.
  Dust OFF prepares only the mushroom and pall programs. With dust enabled, the lattice and wall targets are ready
  at first use. The single-burst pall ray warms on a separate loading frame. It reads one mushroom body from draw
  uniforms. Water, multiple bodies,
  a second slot or fire whirls use the general ray. The wall march writes three RGBA16F attachments. The pack and both history targets are three times the march width.
  The shared composite warms the unblended layer target and blended display in separate loading frames. Terrain and fire maps upload when a real frame supplies them.
  Verify first use in a fresh process with the driver cache disabled. A second detonation uses compiled programs;
  a one-pixel dummy pass with placeholder textures misses first-use specialization on the real targets.
  See `NuclearVolumeBudgetTest` and `tools/nuclear_volume_warmup_gl.py`.
- Drivers differ where GL leaves behaviour undefined (a nuke froze an RX 6600 XT while sound went on where a global started undefined, #656; the RTX 4060
  laptop shows 0 GL errors and ≤ 13.8 ms of pall GPU per frame in the same scene). Module globals start with a value
  (`ShaderSourceTest.everyGlobalStartsWithAValue`: NVIDIA zeroes registers, others do not; Mesa found 20 in `fx_pall.glsl`).
  An absent 3D map binds `Empty3D`, never object 0 (an active sampler on an incomplete texture: 229 070 NVIDIA debug
  messages per nuke scenario). `GpuWatch` acts on one pall frame far past any budget: ≥ 250 ms GPU holds the detail at
  its floor, ≥ 1 s turns the volume off for the session with one chat line (`incoming.pall.gpu_off`). It takes GPU time
  minus the render thread's time between the pair's stamps (`PallPass.SUBMIT`): a cold-cache driver compile idles the
  GPU between stamps for seconds. Software renderers (llvmpipe) are not watched. The interval includes the dust wave through its composite.
  The wall divisor and step cap follow the effective pall rung. The watch belongs to the session, not to a view: it lives outside `PallPass.ViewState` (a view's own timer init would replace it and re-enable OFF), OFF also
  stops the cold warm-up (`cold`, `draw`), and FLOOR is a latch each view's detail takes at its next sample or draw
  (`PallPass.latch`; a per-view floor on the transition alone leaves the other views at HIGH), `PallWatchViewsTest`.
  Second-compiler check without a GPU:
  Mesa llvmpipe through EGL surfaceless prints "used uninitialized" and link errors for every core program.
- The vanilla shader `position_tex_color` discards fragments with alpha below 0.1: faint things (distant smoke, glow,
  dots smaller than a pixel) vanish entirely, so the effects layer draws with its own `fx` shader. The vertex color
  (`BufferBuilder.setColor(float…)`) is a byte without clamping: above 1 it overflows. Vanilla fog turns blue in rain
  (`FogRenderer`: red and green × 0.5, blue × 0.6), so do not mix distant haze with its color.
- The layer's GPU cost is measured by the probe `fx/layer/LayerTimes` (the `FxLayer.describeTiming` line, F3 on the
  right; it runs while the line is read: F3, the line over the last 5 s, the scene bench, `always()` for scenarios and
  the sandbox). Without it: no marks, no `GpuTimer`. Marks sit at pass boundaries (`LayerTimes.Pass`:
  atlas, depth, water, pall with smoke, heat, probes, quads, glow): every frame, read 2–3 frames later. A mark between
  adjacent passes “leaks” (the previous pass's tail lands in the next), so only with `-Dincoming.fx.drain=true`
  (never F3: a drain frame stalls the screen up to 150 ms; `LayerTimesTest.f3NeverDrains`) every 2 s a drain frame
  runs: `glFinish` before each mark, and the quads split by part (`FxQuads.Part`), each in one `glMultiDrawElements`
  with time and pixels (GL_SAMPLES_PASSED); the frame is copied before the parts and restored after. A quad's part is
  set by its writer (`FxQuads.part`, `LayerPartsTest`); new drawings get their own part, not “other”. With half-resolution smoke (`HalfPass`) each part draws as the frame drew
  it: its quads behind their tiles' cuts in the frame, the rest into the target and laid; target samples count four
  frame pixels in the part's screens.
- AMD's Windows driver compiles each program (glc) in the game, unseen by `GpuWatch`; the nuclear volume programs
  are its largest. CI “Компилятор AMD” (`tools/amd_shader_check.py`) fails past `tools/fixtures/amd_shader_budget.json`;
  growth needs a reason in the PR and `--record`.
- Soft quads at half resolution — `fx/layer/HalfPass` (off-screen particles, GPU Gems 3 ch. 23): smoke ribbons, veil
  cells and glare in the eye (pure light, alpha 0, a smooth halo; sorted by its source's distance, night glare would cut
  most tiles) at least `HalfPass.WIDE` (24 px) across both edges (a ribbon by its width) draw
  into an RGBA16F half target (light premultiplied, alpha transmittance: blend ONE, 1−a / ZERO, 1−a), laid once onto the
  frame (`fx_half_composite`, ONE, SRC_ALPHA) with depth-aware upsampling: a checkerboard min/max half-resolution world
  distance (`fx_half_depth`) gives every 2×2 sample neighbourhood both sides of a silhouette, a pixel takes bilinear
  where the four samples lie at its depth (10 %) and the nearest-depth sample where they straddle an edge, so smoke
  stays sharp in front of and behind a roof edge. Thinner quads (a few pixels thin) stay at full resolution: at half they
  broke into steps and holes. The target has no hardware depth: smoke behind the world is
  hidden by the world distance (`FxHalf`: soft edge, or a hard test at softness 0), and outputs clamp to 0..1 as in the
  8-bit frame (a NaN in the float target drew black blocks). Order: per tile (64 px) the cut is the sorted place of its
  last full-resolution quad (fire, glare, particles, a thin ribbon); on that tile a soft quad behind the cut draws in the
  frame in order, one in front of it into the target, which keeps the layer's order exactly (fire inside smoke: smoke
  behind it full, in front of it half). The target is laid right after the last soft quad; nearer quads (glare and veil
  of bright sources in the eye, particles at the camera) draw over it in order and set no cuts: night glare covers most
  of the frame (`Plan.late`). A quad over tiles on both sides draws in both passes, each fragment by its tile
  (`HalfCut`, `quadPlace` = gl_VertexID / 4) and the quad clipped (`gl_ClipDistance`) to the bounding rectangle of its
  tiles on that side (`HalfRect`, per quad and pass); upsampling mixes only samples of tiles with the same cut. Two draw
  calls per frame plus one lay: laying the target before each fire in smoke (35–56 lays in the raid) cost ~30–40 µs each
  (the lay waits for the target), deciding whole quads chained nearly every soft quad behind some fire to full resolution,
  and a draw call per run (hundreds, each a full `apply`) starved the GPU. `HalfPassTest` composes random tile scenes
  against the layer's order. Cut and rectangle textures load each frame via an unpack buffer with new storage:
  from client memory the load held the render thread 14–18 ms a frame (1 Mt front, city at 3 km) (`HalfPassUploadTest`;
  layer line `uploads`).
- Own particles (`client/fx/particle`) are not the vanilla engine but their own pool (`FxPool`) and their own layer after the
  world (`fx/layer/FxLayer`). Vanilla's layer has one queue without sorting (whoever was born later is on top: a launch smoke
  10 blocks away lies behind the impact columns hundreds of blocks off), an overfull queue silently evicts old clouds, and a
  distant picture drawn after the world lies over near smoke. The layer sorts all quads of the frame from far to near, and
  blending is one mode, with premultiplied alpha: sparks and flashes only glow (alpha 0), flame covers and glows (adding red
  to the blue sky gives pink). The hardware depth does not see Distant Horizons LODs, so the layer reads the distance to the
  world behind a pixel (`SceneDepth`, with DH depth). The glare and veil of a bright source (fireball, fire, torch) sit at
  the eye and are not cut by their own pixels: they are seen as much as the source itself is visible in the frame. A probe
  per source (`SourceProbes`, shader `fx_probe`) measures the distance to the world at the middle and along the upper half
  of the source's circle on screen, against its front half; a quad takes its probe by number (`FxQuads.seenBy`, minus the
  number in the softness field). A ray over the terrain (`Sightline`, steps from 16 blocks) passes over hills, and the DH
  LODs do not see it: a fire outside the city would shine through houses in the distance (under the shaders, when zoomed).
  The layer's own texture sheet (`FxAtlas`) is one texture for the whole sorted pass, not the Minecraft atlas: its
  downscaled copies (`MipmapGenerator`) zero the transparency below 96 of 255 (for foliage), and smoke behind a wall a
  hundred blocks away would vanish entirely (scenario `occlusion`). A particle up close is drawn as from the Minecraft
  atlas: the nearest pixel of the picture and copies half as small, and anything fainter than 0.1 alpha is not drawn (as in
  the vanilla particle shader; without this the particles come out soft, and faint halos add up into a murky haze). A
  particle under 32 px: smooth. Smoke, dust ring, flames, fireball (`FxParticle.soft`, `FxQuads.softTexels`)
  are smooth if a texel is larger than a
  screen pixel, read only inside their 64-pixel atlas cell (`SOFT_CELL`), and fade over the 0.1 cut instead of cutting
  (`SoftTexelsGlslTest`); pixel-art pieces keep the nearest texel. A glow (arc flash, halo) that is blocks in size up close uses
  `Spec.smooth()`: with the nearest pixel, a 64-pixel flash picture covering half the screen falls apart into rotated
  squares of its own pixels with a hard cut edge at 0.1 (frames of a substation arc knocked out by a nuclear strike,
  scenario `flash`). The halo `far/glow` (glare, veil, fire glow, trail ribbons, `FxQuads.glowShape`) larger than a quarter
  of its picture on screen is computed by the formula in `fx.fsh` (`glowAlpha`, the same as in `tools/gen_particles.py`;
  `PallGlslTest` checks it against the picture). From a 64×64 picture a screen-wide fireball veil
  steps in 25-pixel squares (a bilinear kink at every picture pixel, 8 bits in the pale tail);
  smaller ones come from the picture and its copies. The head of the warhead's trail and the afterimage of the nuclear flash
  (`NukeRenderer`, `NukeFlash`) use only the formula, with the own `nuke_flare` shader (no picture). The glare and veil of
  the nuclear fireball are handled as for any bright source (`FarSprites.eyeLight`, the visibility probe); the body is the
  mushroom's volume. The probe also takes the transmission of the pall, the dust walls and mushrooms of the frame, for all
  sources: the world depth does not see their volume. The pall counts up to the front edge of the source, mushrooms up to
  its middle, except their own cap. The pall uses the same code and numbers as the layer's quads (`pall_front.glsl`:
  `pallThrough`, maps and numbers in `PallPass.bindFront`); strike smoke: probes by the grid's sums (`heroFrontThrough`,
  `HERO_FRONT_UNIT`; `tools/hero_front_gl.py`), quads by its slices, then box length (`fx.fsh`
  `heroFront`); none in nuclear frames. Mushrooms use `fx_probe`: `probeMush` (a fireball behind
  someone else's cap or stem; a mushroom whose cap middle is the source itself does not block itself with its cap, which
  blocks only up to the front edge with the span of the puffs, while the stem, skirt and water column in front of the cap
  do block). So the glare and veil quad with its probe is not cut at its corners by the pall and mushrooms (`fx.vsh`): the
  light in the eye comes from the source, not from the quad's corners, and a corner inside its own cap would dim the glare
  above it, and the dust would be counted twice. The probe runs after the pall pass, which lays the frame's maps and
  mushroom table. Under Iris the layer runs after the shaderpack passes: the pack does not light the smoke and it is not in
  the pack's fog (light is the Minecraft light map, except for particles with an already-lit color, `Fx.Spec.prelit`; where the client has no chunk, it is open sky, as for a trail
  ribbon: vanilla is dark there, and the smoke of a salvo's trail the viewer has left would land on the bright ribbon as
  black beads). On top of that comes the light of the frame's fireballs (`fx/layer/FxLights`: up to 4 most visible, in the
  layer's shader, as (r/d)² against the light around the eye, not brighter than day; without it, at night the dust near a
  fireball is lit only by the moon, blue, and over a yellow fireball the dust comes out lilac). The fireball's light around
  it, on smoke, glare, veil and glow, is not brighter than the fire of its frame on screen (`FxAtlas.fireLightAt`, table
  `fireball.json` from `tools/bake_fx/pack.py`): otherwise
  at night ×1200 light keeps the dust under the fireball, already black with soot, in an orange ring. Minecraft fog dims a
  particle rather than tinting it its own color: opaque patches of the fog color at the draw-distance edge would lie on the
  ribbons as bright beads and cover the distant picture of the explosion, which there replaces the particles. But it
  replaces them itself: beyond 0.8 of the draw distance a particle fades by `FxFrame.near` (1 − `FarView.farShare`). With
  Distant Horizons there is no vanilla fog, and without this the particles of an explosion at 400 blocks would be drawn
  together with its distant picture (the particles' smoke covers the fireball).
- Water decal (`fx/layer/WaterDecal`, shader `fx_water`; the dark ring of a nuclear wave): a full-frame pass
  before the layer's quads, without hardware depth. The place behind a pixel comes from `SceneDepth` and the frame's inverse
  matrices (a point on the ray between the near and far planes, with the distance along the view axis: vanilla's view sway
  is in the projection). The water is the surface at the top of still water, 8/9 of a block (water writes depth in vanilla,
  Sodium and under Iris; in “Fabulous” its depth is not in the main frame, so lakes in the draw have no ring). The surface is
  a horizontal plane from neighboring pixels: one height per block would catch every row of blocks in a stripe on walls,
  trunks, grass, mobs and slopes, giving dark stripes on the walls and trunks the front passes, white at the epicenter, and
  stripes at a detonation on land (the decal applies to every detonation).
  Neighbors are their own `SceneDepth` samples on both sides on each screen axis; of the two, the one nearer in height is
  used, not `dFdx`/`dFdy` of the pixel quad. At an object's edge one derivative jumps to the background, and a sideways step
  with a jump along a nearly horizontal ray gave a “horizontal” (dots on treetops, grass, roof ridges and wall tops in
  front of the sky, at each ring). Near the shore, a boat or a post, the quad's slope came out steep, and at the edge the
  water stayed light for 1–2 pixels. The height drop to the chosen neighbor is depth noise plus a tenth of a pixel step
  across the ray (`len·Pixel`): at a wall the drop is the whole step, at a jump to the background along a nearly horizontal
  ray it is larger the farther the jump is from the pixel step over the surface, and far away the pixel of a side face
  under the edge of a block's top stands 1/9 of a block below its neighbor on the top (with a tolerance of a third of a
  pixel step, a forest canopy's rows at 200 blocks read as “water” at their lower edge). The step is no
  more than three pixel steps over the surface. Through holes in foliage the neighbors are different faces, and without a
  tolerance on the drop the canopy would be speckled with “water”.
  The height tolerance is 0.01 block up close (block tops at 14/16, a chest, an ender chest, 7 layers of snow, lie within
  0.014 of 8/9; mud and soul sand are drawn as whole blocks, at 14/16 they have only collision) and up to 0.037 at the draw
  edge (the depth error grows as d²). Under a shaderpack (`IrisApi.isShaderPackInUse`, via reflection) waves move the
  top: Complementary lowers it (`WAVING_WATER_VERTEX`: −0.05 ± 0.025 block), Photon 1.4 moves it ±0.025, constant along z.
  The band is wider downward by 0.08 (`WaterDecal.PACK_DROP`, also a chest top) and upward by 0.03 (`PACK_RISE`; crests
  outside it are undarkened straight lines, `WaterDecalGlslTest`), the drop to the neighbor is further widened by the
  difference of their surfaces between vertices (`PACK_STEP`), and both ways by the frame jitter for TAA (`PACK_JITTER`:
  depth is written by a ray shifted by a fraction of a pixel: height off by shift × distance; Complementary up to 0.055
  pixel, 0.014 block at 150 blocks). Swaying foliage leaves rare “water” dots in canopies. Beyond 0.8 of the draw distance the surface is at sea level (LOD DH
  draws water in whole blocks), or a place below sea level uses the intersection of the ray with the surface (LOD without
  water depth shows the bottom). That is why at a distance beaches exactly at sea level darken, and so do the bottoms of
  gullies below it, while lakes above sea level do not.
  The noise of the ripples and foam is its own for each ring, measured from its center, not from the world: far coordinates
  in a float have no fractional part, and coordinates taken modulo would tear the noise at the module's boundaries. A shared
  noise jumps where two rings are equally visible. The foam streaks along
  the wind in polar coordinates of the ring (along it the radius, across it the arc): a place from the center, turned along
  the wind from that same center, is the radius and a zero, and the foam would run in thin circles around the detonation.
  The angle is measured from the world axes, in 24 sectors: the arc is measured from the axis of its own sector, and the
  neighboring ones meet smoothly, with the same noise strength. An angle from the direction to the camera dragged the pattern
  sideways when the camera circles the detonation (a boat, a wave throw, a replay), and an arc from one axis for the whole
  circle skews the streaks far from it (the arc grows along the radius too).
  The ring profiles are their own 64×4 RGBA8 texture (written once, then `glTexSubImage2D`). Under a shaderpack the pack
  draws the water, and the decal lies over it after that and only darkens and whitens what the pack drew (the sky
  reflections it shows under the decal darken together with the water).
- Particle places are counted by `FxBudget` groups (fire, shock rings, litter scraps, splashes, flashes, sparks, ash). A full
  group does not birth new particles (`FxPool.refused` counts how many were not born; the `SCENARIO particles` line): fire
  and flashes never share slots with long-lived details. Thinning births by how full the group is is not allowed: a group
  held by the first impacts' long-lived particles would drop every later one. A new kind goes into its own group via
  `Spec.budget`. Culling by the frame uses the sphere of the whole quad (`FxParticle.reach`), otherwise a particle disappears
  at the screen edge. Check with `tools/client_scenario.sh occlusion [shaders] [dh]`: salvos behind a wall, and the
  particles by group in the log. Smoke and dust are never particles: volume matter (client-smoke.md).
- Eye adaptation is one per frame for all the light of conventional weapons (`Sight.exposure`, `FarView.exposure`:
  sky light plus fire light at the eye: balls, puddles, fires and debris of this frame — `HeatPass` collects them before
  the squares are collected; torches of projectiles — of the previous frame, their places are counted by the collection;
  the previous frame's fire alone over-lit a flash's first frame): the fire body, glare and veil, light on smoke,
  particles and the world, the jet at an entity (one night ×1200 let a booster torch at 8 m flood the frame).
  `Sight.adapted` applies only to nukes, to `Sight`, and to the flash on screen (`ExposureSourceTest`).
  Sky light on the veil and the ribbons matches in brightness the light on blocks and particles in the open (`FarView.sky`:
  light map, sky 15, block 0; at night ~0.3), not `FarView.ambient` (0.17: white smoke darker than moonlit stone). The tint
  is Minecraft's clouds' (`ClientLevel.getCloudColor`), not the light map's (as blue at sunset 13000 as at night: a dark blue
  trail beside a shader pack's grey clouds); clouds turn blue only when the light has gone.
  Particles and ribbons take the map's light in `fx.vsh`, the sky share × `FxSkyFix` (smoke light / map, `FarViewSkyTest`);
  fire light on particles is a share of white (the night is in eye adaptation). The substance's veil at the eye also takes the frame's fire (`FxLights`).
- Blast fragment hits — `fx/FragmentHits` (not to be confused with the nuke's `fx/Fragments`): the first `SHOWN` ×
  `Fx.density` rays of the same seed and axis as the server (`warhead/FragmentModel`, `FragmentTrace`), no farther than
  `RANGE` blocks — a puff of block particles, sparks off solid faster than `SPARK_SPEED`, glass shards; on the tick of
  arrival (queue `BlastEffects.FragmentQueue`). The fragment itself (~500–700 K, below the Draper point) is not drawn.
  Burning fuel drops (`Explosions.solids`) only if the tank held fuel; each sheds a smoke trail (`Fx.Spec.smoke` →
  `Puffs.trail`, soot by `FUEL_DROP_BURN`·`FUEL_SOOT`, est.).
- Block chunks (`fx/Fragments`: nuke debris, surface chunks at a dust wall) are vanilla engine particles on the block
  sheet (`TERRAIN_SHEET`), not the effects layer: an opaque cube with the block's texture takes the world's light, fog
  and shader pack like the block itself, and writes depth; the effects layer is for translucent squares facing the
  camera. The engine queue silently evicts old particles and is cleared on a world change without `remove`, so
  `Fragments` counts live pieces itself (its own list of live ones: a piece the engine has not ticked for over 2 ticks
  is gone). The limit is 1200 at `Particles: All`. When there is no room, a new piece nearer the camera evicts the
  farthest one (the wave travels toward the camera: else distant chunks' leaves took every slot, `wall` frames), found
  through a heap
  (`fx/FarthestPool`: built once per tick when the slots ran out, that tick's new pieces joining it; `FarthestPoolTest` against the scan): a salvo of 8 Shaheds makes thousands of scraps a tick. A new source
  asks for slots through `Fragments.share`: free ones, but no fewer than a quarter of the limit (`FrontLitter`: 8 × 900
  scraps for 1200 slots). In open air a piece steps without vanilla's sweep (`util/OpenBox.clear`: no collision shape
  within a block of the swept box); near blocks or a Sable craft (`SubLevels.mayHaveCraftNear`, per 16-block cell)
  `Particle.move` decides (the sweep was 36 % of their time at a nuclear front; `FxParticle` too; `OpenBoxGameTests`).
  On touching the ground a piece stays (vanilla no longer moves a particle after a collision, `stoppedByCollision`), its
  tumbling stops, and after a second it crumbles. On the first tick of flight its box (by the largest body dimension) is
  pulled out of the blocks, or a long plank from a breach at floor level would sink into the floor. A piece is a body of
  its own material (`Fragments.Kind`: debris cube, plank, glass shard, leaf — size and drag are one set), torn off at
  rest: wind carries it (`Fragments.Wind`; for the nuke, `BlastGust`) through quadratic drag on its fall speed. The step
  is exact per tick, with gravity around it (`Fragments.step`: a leaf's settling time is 3 ticks, an Euler step would
  diverge, and gravity in one step shifted the fall speed by 15 %). Upward wind is a share of the wind along the ground:
  for a piece torn off the ground — 0.02–0.12 (dust layer, Kuhl); for a piece from a building or a crown — up to tan 25°
  (flow separation at the edge of a blunt body, `Fragments.LIFT_EDGE`: without it pieces from a house did not rise,
  while at an edge the flow tosses them). Gravity is real, 0.0245 blocks per tick² (vanilla particles: 0.04). A crown
  piece is a tuft of foliage with a 0.2–0.35 m branch, not a leaf: a sample is drawn (several per block), because a 10
  cm leaf seen from 60 blocks is smaller than a pixel, and a sample of leaves had vanished. A glass piece takes its
  texture from a corner of the block sheet: the window is transparent except for the frame and glare, and particles do
  not draw transparent pixels.
- Glow (bloom) of fire, fireballs, flashes and torches — `fx/layer/FxBloom` (presentation; `glow`, at `AUTO`
  `FxBloom.mode` of `effects_quality`: OFF none, LOW and MEDIUM FAST, HIGH FULL). The layer's pass is the same as without it. After the squares, the same `fx` shader
  (`FxGlowPass`) draws the squares again from the farthest glowing one (`FxQuads.drawGlow`, from the same vertex buffer)
  at the level of the pyramid `FxBloom.glowLevel` (FULL — one octave finer than the halo's first level: at 1080, half
  the frame; at 1600, a quarter; FAST — the first level itself), over the whole frame (a scissor box let dust cut the halo
  in a rectangle; the full frame costs 0.12–0.19 ms against 0.04–0.08, a rocket at night, 2560×1600). It starts from the depth of the farthest glowing one plus its
  half-size (`FxQuads.glowStart`: the fireball's frame stands at the front half of the ball, and from the start the
  farthest glowing sleeve to the side, at mid-ball depth, was not sent to the pass and did not cut the halo). Emission
  (R11F_G11F_B10F) and the share of the pixel covered in front of the halo (R8, `bloomCovers`: for glowing squares, by
  opacity or light; for the rest, by opacity) are written with the same blending: smoke in front of fire cuts its
  emission by the same share, without light on smoke. What lies behind the world is judged by distance to the world (`SceneDepth`; the pass has no hardware
  depth); the soft edge, veil and fog are the same (`FxBloomTest.glowIsCutLikeTheColour`). A second target inside the
  layer (MRT, first variant) cost +0.6–0.85 ms for a rocket at night at 2560×1600: every smoke fragment across the full
  frame blended two more targets. What glows is the vertex's `Emit` byte (its own format element under
  `VertexFormatElement.findNextId()`, as in Iris; `FxQuads.emission`; layout — `FxBloom.SKIP`, `EMITTER`, `SPOT`): shown
  light × clipped overexposure. For nukes, flashes and torches it is the brightness against white up to
  `Sight.onScreen`; for the fire frame it is the model ball's brightness against the frame (`FarBlasts`:
  b·exposure / fireLightAt^2.2; the frame is shown at its own exposure, and by the shown value the glow was 10 times
  weaker), not brighter than the white point of the film curve, 7.24. Halos in the eye, smoke and models — 0. A square
  only three pixels across the pass (a spark, a distant torch, a distant core) hit or missed pixel centres, so the glow
  vanished and flickered. Such a square goes into the pass as spots (`FxBloom.spots`: halo `far/glow` by
  the formula, half-size 3 pixels, along its length no more than half-size apart, up to 8; energy the same within 1 % at
  any shift, `FxBloomTest.spotKeepsItsEnergyWhereverItFalls`), with its energy — the average light of the place on the
  sheet (`FxAtlas.means`: sums over 4×4 cells accumulated along the row, by the same law as `bloomLight`) × colour ×
  overexposure × solid angle. The square itself does not go into the pass (`SKIP`); the spot is only in the pass (its
  vertices leave the frame in another pass). The spot's light and covered share are stored in the 16 bits of `UV2` on a
  logarithmic scale (`FxBloom.magnitude`, step 0.07 %; a spot needs no light map), and its tint is in the colour: in the
  colour byte a source 0.09 pixels across the pass was zeroed, and at 0.10 it got 187 % (`FxQuadsGlowTest`:
  the real vertex writing of `FxQuads`, fails without spots).
  The halo is fire light scattered by the air around it (glare and veil in the eye have their own squares,
  `FarSprites.glare`), and in a pixel it passes through the share not covered by the layer in front of it
  (`bloomThrough`). On the glowing one itself there is none: with the model's overexposure it lit the folds and soot of
  the fire into “soap”. Smoke nearer than the farthest glowing one cuts the halo with its opacity: with one share of the
  glowing one, the halo of the open parts of the ball laid a milky veil over the sleeves of smoke in front of it
  (`FxBloomTest.smokeInFrontAbsorbsTheHalo`, `FxQuadsGlowTest.glowPassTakesWhatStandsWithinTheFire`).
  ⚠ There is no depth of the halo in a pixel: smoke between fires (behind the near one, in front of the far one) also
  cuts the near one's halo.
  The pyramid is the Jimenez 2014 downsample (13 samples), with the levels gathered in one pass by a B-spline (4 samples
  per level, `fx_bloom_gather`) instead of raising additive tents (5 passes fewer). Levels 2–8 at a height of 1080,
  higher — one octave deeper (`FxBloom.first`). Equal weights, a 1/r² falloff (the eye's scattering function, CIE), and
  share 0.12 (Complementary) — one normalization: the gather divides by the number of levels, the output multiplies by
  the share (a second division gave 0.017, `FxBloomTest.chainGivesTheShareOfTheEnergy`). A tent filter up to half the
  frame (a level stretched fourfold linearly is non-round at the source by ~10 %), the curve 1 − e^(−x), and a “screen”
  per frame with noise at a half step (otherwise the tail in 8 bits would form rings). 2×2 downscaled copies
  (`glGenerateMipmap`) instead of the downsample do not work: they tie the deep levels to their own grid, so for a
  moving source the far halo jumps several-fold (measured on the reference). Level samples are taken by
  `gl_FragCoord`: pixel k of a level is point 2^k of the frame; taking the midpoint by texture size with an odd side
  would stretch wide levels by ~20 %. The pyramid's passes use one `apply` per series and their own full-frame triangle
  (their own vertex array; after it — `BufferUploader.invalidate()`, or it would not rebind its own). The cost is a chain
  of small dependent passes and a full-frame output, not pixels. Timestamps (`GpuTimer`) between passes bleed into each
  other: trust the parts only by `glFinish` (the drain frame of `LayerTimes`), and the whole only by A/B of the whole
  layer. The pyramid on the CPU (`FxBloom.halo`) uses the same samples: the test holds energy, roundness, 1/r² and
  stability to shift in both settings. The nuclear ball (the pall's volume) does not glow here. Time — the layer's line
  (`bloom`).
- The light of a flash and of a conventional weapon's fire on the world, and the shimmer of the air — `fx/layer/HeatPass`
  (shader `fx_heat`) after the pall and before the squares: a copy of the frame (its own, linear), the pixel is written
  whole. The light of an ordinary ball — its own direct law L·R²/max(d²,R²)·exp(−σd)·max(n·v,0) (`heatBallGain` ↔
  `HeatPass.ballGain`, `HeatLightGlslTest`), without scattered and reflected light onto the world: Glasstone's thermal
  transmission does not give an angular distribution of visible light and gave a rise of light on the horizon after a
  kilometre. The nuclear `mushBallFace` does not change; the common `relit` — in `include/scene.glsl`. Nuke balls — in
  `fx_pall_composite`, conventional weapons' — here (`FarBlasts.heat`, a pool, substation oil, burning debris; Minecraft
  fire on blocks belongs to the game: there is no light or shimmer over it here). An engine's torch — not a ball but a
  jet (`HeatPass.Frame.jet` from `FarFlightView.lit`): core [0, core], flame [0, flame] (enclosing the core), tail
  [flame, Draper point] — even segments; light per metre — the part's brightness × its side area / length / π; direct
  light — the exact integral over the part above the face (`HeatPass.segment` = `heatSegment`, without subtracting close
  numbers — in the shader, float); attenuation by air — from the part's middle; far away it converges to the earlier
  ball of the same area (`HeatPassTest`). Direct-light shadows — for all the pass's sources, by blocks, not by the
  frame's depth: a window of occluders around the eye (`fx/layer/Solids`: full opaque blocks `isSolidRender` — with
  `canOcclude` a snow layer, a path, farmland, a carpet, slabs gave the ground nearby a full-cell shadow; 192×96×192,
  sections by modulus, as `OpenAir`; new ones — first zeros (and the place forgets the previous section), block reads —
  no longer than 1 ms per frame: sections in the radius of the frame's sources (nearest to fire first, up to 32, in turn)
  — no more than half, the rest — to new ones and 8 sections in a circle from the eye outward, at least one per frame
  (otherwise sections at fires used up the whole budget and the window never filled); a section of only air or only
  full blocks — by palette (`maybeHas`), without a walk; unpacking — dense until the first load; texture block 15) and a
  ray through its cells (Amanatides–Woo, `HeatPass.blocked` = `heatBlocked`, up to 160 cells; per step — neither whole
  divisions nor branches: the window by modulus — by texture repeat (`textureLod` at the cell's middle), the step axis —
  `step` by the near face; the remainder of division by 192 and the axis choice via `if` at each step cost more than a
  sample; a two-level pass of 4³ cubes costs more (cubes near the ground are full, nested loops diverge) — measure
  first; a shadow is not searched at a
  source whose direct light is less than 2 % of the whole illumination of the face (sky and fire: `WEBER`, Blackwell 1946
  contrast threshold); the point's own cell — its face). The depth of the frame does not decide shadows: behind the
  visible face — a house's thickness or the void behind a pole. Beyond the window there are no shadows. For a ball — the visible share of the disc
  (`HeatPass.ballSeen` = `heatBallSeen`: Gauss–Chebyshev quadrature of the 2nd kind along the vertical diameter, nodes 0
  and ±0.707r, weights ½ and ¼; the lower edge — two rays: the middle and the lower node if the middle is visible,
  otherwise the upper — shares 0, ¼, ¾, 1; a single ray to the middle at a hill's edge blacked out the whole ball although
  its top was visible — the ground near the camera darkened entirely in the substation frames). For a torch the ray goes
  to the middle of its direct light by the parts above the face; the jet ends where the axis goes into the ground
  (`FarFlightView.lit`: the first block under the cut by the `MOTION_BLOCKING` predicate, downward from the nozzle — the
  height map under a crown or a roof above the nozzle; without this the wall at the launch pad took three times as much
  light from the part that went into the ground as from the part above ground; ⚠ there is no glow of the wall jet).
  Shadow rays — in their own pass at half resolution (`fx_heat_shadow`: sample t — pixel 2t, output RGBA16F — visibility
  codes of balls at 2 bits each, of torches at 1, the distance to the world at the sample); the light pass (`fx_heat`)
  takes for the pixel, from the four nearest samples, the one whose distance to the world is nearer (an object's edge
  does not take the background's visibility); common functions — `include/heat.glsl`. Occluder-window sections load in
  one batch per frame through a pixel-unpack buffer (PBO, a new one per batch): directly from memory into the texture
  that the previous frame reads, a load waits for the GPU (+6.7 ms of the layer at a night blast), and sections whose blocks did not change (the fingerprint of the palette and storage, fmix64)
  are not re-read at all. Full-frame rays at a night Grad salvo: 2.7–3.3 ms GPU, 0.27 without shadows. Light weaker than the sRGB step at black (3e-4) does not search for shadow.
  The shimmer — along hot-gas columns on their own axis (`HeatPass.Frame.hot/plume` — upward; `exhaust` — along a
  nozzle's jet from `FarFlightView.lit`: the excess temperature behind the flame and the speed behind the core ∝ 1/x, the
  radius — `Flame.widthAt`): the arrival angle per Kolmogorov σ = δn·√(5.82·L/ℓ)·(ℓ/D)^(1/6) (`hazeAngle`; D — the
  spot the eye resolves in gas: the pupil or an arc-minute × distance); the eye averages fast eddies (`hazeSeen`); the
  shift — in fractions of an arc-minute, not a pixel (`resolve`: presentation; a pixel at a 70° field — 4 minutes; through
  binoculars — a pixel; δn·√(L/ℓ) in pixels gives 0.01–0.1 px, unseen). The
  pattern — noise octaves from ℓ; the gas carries it by flow across the map (two layers offset by half a cycle in
  `HeatClock` on level time: float time with a pattern shifted by place tears jets to grain). Copies — `haze*` in
  `fx_heat.fsh` (`HazeGlslTest`), visibility — `HazeTest`. The pass runs only where it can change a pixel
  (`HeatArea`): a ball or a jet reaches a sphere where its light (L·r²/d², a jet q·length/D² from its axis) still moves a
  display channel by half an 8-bit step at the most sensitive pixel — the one equal to the face's open-sky light, the
  darkest face shade and channel (`relit` adds light × albedo; brighter pixels move less) — hot gas and a conventional
  front their own volume; the pass, its frame copy and its shadow rays run in the screen rectangles of those spheres
  (merged when the union costs no more), shifts clamp to `SHIFT_REACH` (32 px; shimmer is sub-pixel, conventional fronts
  at most 3 px) and the copy covers that margin; a nuclear front takes the whole screen. No rectangle on screen — no
  pass (the full-screen pass costs 0.94 ms at 2560×1600).
  `HeatAreaTest`: no pixel below the threshold changes (relit replica on every 8-bit value), every visibly lit pixel of
  random balls and jets lies inside, off-screen and faint sources draw nothing. The nuke's heat is there too
  (`client/nuclear/NukeHeat`): the shock-wave front — up to two spheres (`HeatPass.Frame.front`), the jump in the
  refractive index by the model's pressure at four heights of the sphere (Rankine–Hugoniot, Gladstone–Dale), the path
  through a thin shell — a Dawson function, the deflection — the average across the pixel's width where the ray crossed
  the front (at a tangent the path derivative is infinite: without the average over the pixel the ring would run as
  sparks of single pixels), no more than √(2δn) per crossing (laws — `nuclear/model/ShockOptics`, a copy in
  `fx_heat.fsh` — `front*`, checked by `ShockOpticsGlslTest`); the gas above the ball and the cap — `hot` of the ordinary
  blast ball's law; above the storm — `HeatPass.Frame.storm`, hot air only over burning cells:
  own RG16F map copy (f, f²), two fields nearest the eye; `stormShift` steps along the ray in the hot layer (×2.5
  from 1 m, ≤ 8 cells), 4 taps per step (a wide read skips fireless steps; llvmpipe anisotropy is a point sample), takes the Heskestad plume (`storm*` =
  `FirePlume`, `HazeGlslTest`) at share mean(f²)/mean(f) over path × mean(f)²/mean(f²) × cover (a mean-share plume
  cools far fire away); ⚠ height over ground zero's ground. `tools/heat_shimmer_gl.py` (CI). A front shift below
  `SHIFT_MIN` is not taken, and a pixel without shift is written as it was (`texelFetch`): with a nuke in progress the
  pass runs every frame, and without this, frames where nothing refracts would shift by fractions of a sample. The
  pressure on the front's sphere at an air burst — the falling wave (`HobBlast.freeAirPsi`); at the ground in the Mach
  region — the Mach stem: `Detonation.overpressureKpa` above the ground is an upper estimate (as for the ground burst);
  with it the ring came out a third stronger.
  The pass's GPU time — in the layer's line (`FxLayer.describeTiming`: heat pass) together with its sources.
  The front of an ordinary blast — the same `front` (`FarBlasts.front`): the sphere `nuclear/model/ChemicalFront`
  (arrival — ∫dr/U per Kinney–Graham and Rankine–Hugoniot, a table per charge, `ChemicalFront.cached`) while it is beyond
  the fireball; the thickness — `DECAY_SHARE` × t₊·U at the front; one pressure over the whole sphere (on the ground —
  the reflected hemisphere, in the air — the free one); there is no threshold other than the pass's `SHIFT_MIN`. From
  the same table come the sound and the impact on the body (`BlastEffects.Timeline.arrivalTicks`): up close the front is
  faster than sound, and at a constant speed of sound the ring would pass the eye a tick before the shove.
