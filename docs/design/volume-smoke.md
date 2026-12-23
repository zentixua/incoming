# Volume smoke: architecture

Strike smoke and dust are participating media: blast clouds (cap, stem, crushed skirt, wave-lifted ground dust), the
matter rows of every other source (ejecta curtain, condensation, water mist, launch clouds, debris smoke) and the crater
and oil fire plumes. This document maps each piece of their drawing path to the method the games industry published for
it, says where ours is home-made, and gives the target. The nuclear pall, mushroom and dust wave keep their own field
(`DESIGN-nuke.md`); the target composites with them without switching models.

What the player must see (3.15.0 criteria): clouds billow, darken, stretch and drift with the wind; a raid from afar reads
as one living smoke mass; no squares, straight cuts, flat slabs, holes, flicker or popping in normal play; whatever is
behind smoke is hidden in proportion to its density, with and without shader packs; a big raid plays smoothly.

Platform limits that shape every choice: OpenGL 3.3 core (Minecraft's context): fragment shaders, 2D/3D textures, render
to texture layers; no compute shaders, image load/store or atomics; at most 16 samplers a program (the pall composite is
there already, `tools/shader_samplers_gl.py`), no dynamic indexing of sampler arrays. The effects layer draws in
`AFTER_LEVEL`, under Iris after the pack's world passes and fog, over the world's depth (`LodDepth`: vanilla, Voxy, DH).
Views: the player's (binocular zoom changes the pixel footprint, `SmokeVisibility`), secondary cameras (projectile
camera, Flashback replay) with their own projection.

## 1. References (checked against the primary slides and docs)

- [W14] Wronski, "Volumetric Fog: Unified compute shader based solution to atmospheric scattering", SIGGRAPH 2014
  Advances. Frustum grid 160×90×64 (exponential slices), per cell light × density and scattering, integrated per column,
  applied by one trilinear lookup to opaque and transparent layers; its stated limit: "very soft and missing high
  frequency geometric details"; jitter + reprojection proposed.
  https://advances.realtimerendering.com/s2014/wronski/bwronski_volumetric_fog_siggraph2014.pdf
- [H15] Hillaire, "Physically Based and Unified Volumetric Rendering in Frostbite", SIGGRAPH 2015 Advances (course
  notes 2016 §5.6.3). V-buffer of scattering, extinction, emission, phase g, summed from depth fog, height fog and local
  fog volumes; one light evaluation per froxel; energy-conserving step S_int = (S − S·e^(−σt·d))/σt; Halton jitter, 5 %
  current frame (0.95 history); volumetric shadows from per-light 3D transmittance ray-marched through an extinction
  clip-map (3 levels around the camera) into which particles are voxelized; applied per pixel to opaque, per vertex to
  transparents. https://advances.realtimerendering.com/s2015/Frostbite%20PB%20and%20unified%20volumetrics.pptx
- [UEF] Unreal Engine Volumetric Fog (docs): froxel grid (16 px, 64 slices), heavy temporal reprojection, Volume-domain
  particles add density spheres; translucency applies the fog per vertex or per pixel. Local Fog Volumes: analytic
  spheres culled per screen tile, voxelized into the fog when near.
  https://dev.epicgames.com/documentation/en-us/unreal-engine/volumetric-fog-in-unreal-engine
- [UEHV] Unreal Engine Heterogeneous Volumes (Experimental): near detailed volumes (VDB, Niagara fluids) ray-marched per
  pixel within each volume's bounds over sparse voxel data, Beer shadow map, lighting cache; the fog is applied inside the
  march per step (`ApplyFogInscattering`); a "composite with translucency" option.
  https://dev.epicgames.com/documentation/en-us/unreal-engine/heterogeneous-volumes-in-unreal-engine
- [N15, N17, N22, N23] Schneider, Horizon Zero Dawn / Nubis, SIGGRAPH Advances 2015, 2017, 2022, 2023: a coarse envelope
  (weather map; in Nubis³ baked voxel fields "NVDF", 512×512×64 at 8 m, with a profile of the whole cloud body) eroded
  by detail noise at the march (`remap`, `ValueErosion`, density lowered near the camera against undersampling); light
  by cone samples (2015, 2017) and by voxel summed density (2023); reduced resolution with temporal reprojection
  including the medium's own motion (2015: 1 of 16 pixels a frame; 2022: wind scroll and rotation); Nubis³ marches its
  NVDF field at 2.2-4 ms (PS5, 960×540) with SDF skipping.
  https://advances.realtimerendering.com/s2023/Nubis%20Cubed%20(Advances%202023).pdf
- [B19] Bauer, "Creating the Atmospheric World of Red Dead Redemption 2", SIGGRAPH 2019 Advances: near froxels
  160×88×64 over ≤160 m fed by fog volumes (spheres, boxes; attached to particles, used for explosions), clustered with
  Z-bins, up to 32 a cluster; temporal on the material volume with wind as motion, scattered light not blended in time;
  past the last slice a half-resolution raymarch (1 ray of 4 a frame, depth-aware reprojection with a 3×3 clamp) that
  ignores fog volumes and local lights. https://advances.realtimerendering.com/s2019/slides_public_release.pptx
- [S26] Mueller, "Smolder: Real-Time Volumetric Effect Rendering in Glacier and 007 First Light", SIGGRAPH 2026
  Advances: their froxel fog "not good enough" for smoke, density-sphere particles dotty or blurry; shipped per-pixel ray
  marching of baked sparse voxel bricks within each volume's bounds (≤4 overlapping per tile), occupancy masks,
  per-light moment shadow maps, full resolution with blue noise and TAA (half resolution ghosted near the camera), no
  temporal filter of its own; fog seam by a single integration depth (its weakest point).
  https://advances.realtimerendering.com/s2026/content/AlexanderMueller_Smolder_Siggraph26.pdf
- [O12] Olsson, Billeter, Assarsson, "Clustered Deferred and Forward Shading", HPG 2012: screen tiles × exponential
  view-depth slices, lights listed per cluster. [D17] Drobot, "Improved Culling for Tiled and Clustered Rendering",
  SIGGRAPH 2017 Advances: tile bitmasks and view-depth Z-bins.
- [D25] Drobot, "Adaptive Voxel-Based Order Independent Transparency", SIGGRAPH 2025 Advances (Call of Duty): particle
  extinction splatted into a low-resolution froxel buffer, summed into a transmittance table every particle samples.

What they agree on: media properties, then light, then integration along the view; extinction is what is summed;
sources are culled to screen tiles or view clusters; froxel media is soft by construction and crisp smoke needs a
per-pixel march with noise erosion where its detail is seen [W14, B19, S26, N23]; every shipped system is a hybrid
(froxels for soft media and for applying it to what is drawn after, a march for detail or distance) [UEHV, S26, B19].

## 2. The current path, piece by piece

| Piece | Current | Published? | Defects |
|---|---|---|---|
| Physics sources (`CloudModel`, `GroundDust`, `FireSmoke`/`FirePlume`, the preparation's clumps) | where, when, how much, colour, wind, lifetimes | ours by necessity (game laws) | none: kept |
| Part shapes (`HeroShape`: cap ring+dome, stem tube, skirt and ground superellipsoids; `MatterRows` capsules; `PlumeShape` plume frame) | each part drawn as its own analytic shape moment-matched to the model's Gaussians | home-made; nearest published: local fog volume spheres [UEF, B19] | each kind has its own support, bounds and edge: floors, iso-surface cuts, a dome over a ditch |
| Shape tracking (`ShapeTrack`) | shape floats moved between budgeted rebuilds | home-made | box corners and an ending part moved apart from the drawn parts (fixed on the fix branch: bounds from parts, parts fade in place) |
| Culling (`HeroTiles`: ray tile lists 32×18, grid clusters 16×9×16, per-kind closed-form chord bounds) | which volumes a pixel or cell walks | clusters are published [O12, D17]; per-part bounds home-made | a part past its bound is cut; list caps |
| Near per-pixel ray (`heroSetup`, `heroMarch`) for the N largest on screen | crisp billows near | per-pixel near march is published [UEHV, S26]; marching analytic parts with a sample budget is home-made | budget switch (two smooth samples past it), crowd mode, per-kind edges: hard planes, dark mass |
| Screen grid (`fx_hero_froxel`, `heroGridCell`) for the rest, only in frames without nuclear matter | froxel medium, clustered, jittered, reprojected | published [W14, H15, UEF] | frames with nuclear matter put every volume back in the ray |
| Ray/grid handover by screen size | crossfade at a size threshold | home-made | one cloud drawn by two models |
| Carve walk (`heroCarve`) | per-pixel silhouettes of grid volumes by walking their lists | home-made, no counterpart | walk bounds, a smooth/billowed switch at `GRID_VISIBLE`, seams where it stops |
| Light (`fx_hero_light`: N³ nodes per volume, billow shadow samples) | envelope depths toward lights | home-made; published: extinction clip-map / Beer shadow map [H15, UEHV], cone or summed-density samples [N17, N23] | per volume, box-bound |
| Billows (each part's profile eroded by noise ÷ mean keep) | detail that keeps the matter | erosion published [N15, N17, N23] | applied per part: each part has its own edge |
| Temporal (pall history 0.9, interleaved rays; grid reprojection) | stability | published [H15, UEF] | interleaved half-resolution near the eye drew a lattice, rims around blocks and trails (`PallPass`): near detail needs full rate |
| Pall near volume + far rays (`PallPass`, 64 slices to `VOLUME_FAR` 256 blocks) | the nuclear field's near froxels and far rays | the [B19] split | — |
| Application to what is drawn after (particles, trails, models, fire sprites) | only pall and mushroom transmittance | published: froxel transmittance sampled by translucents [H15, UEF, D25] | strike smoke in front does not hide them |
| Shader packs, Voxy, DH | composition in `AFTER_LEVEL` over `LodDepth` | ours by necessity | Iris fog is applied before our layer: distant smoke has no pack aerial perspective (check) |

The raid's defects (tile blocks, floating disc, floor slab, dark mass with a hole, hard planes, straight cut) all sit in
home-made rows: per-kind shapes and bounds, their tracking, the handover and budget switches, the carve walk. Measured on
the fix branch: every volume in the screen grid draws the raid clean in 7 of 7 renders where the split shows one of them
in about a third, and the scene bench costs 1.2-1.5 ms less GPU (100 strikes, 2560×1600, floor rung: 12.5 / 18.7 /
20.8 ms against 13.8 / 20.2 / 22.0 outside / edge / inside).

## 3. Target architecture

Each range gets the technique published for it, and every technique reads the same sources:
- **Near and mid froxel media** in two cascades. This soft medium is also what hides what is drawn after the smoke
  [W14, H15, UEF, B19].
- **A per-pixel detail march** of those sources where billows resolve. It is the only renderer of strike smoke, in every
  frame [S26, UEHV, N23].
- **A reduced-rate march** for km-scale smoke [N15, B19].

This departs from "froxel fog alone for near and mid", on purpose. Froxels alone draw a young cap 80 m away as a smooth
ball (this project's frames). Every reference that draws crisp smoke adds a per-pixel march, and none takes its depth
detail from froxel slices [S26, UEHV, N23, W14].

### 3.1 Sources (emitters)
Every source is a list of primitives, never a renderer. A primitive is an ellipsoid or capsule Gaussian with:
- centre, axes or segment, σ;
- peak extinction, soot share or albedo, emission;
- billow size and erosion;
- drift velocity and noise phase.

Where the primitives come from:
- Blast clouds emit their model's own Gaussians (`CloudModel.blobs`: cap layers, stem pieces, skirt and ground dust
  clumps), grouped to a bounded count per cloud by the existing moment matching. The cap's ring and dome are the
  placement of its primitives.
- Matter rows are capsules already.
- A fire plume emits its knots as capsules along its path.

Primitives are tracked as whole objects: one a target lacks fades in place, and bounds come from primitives, never
stored. Published counterpart: local fog volumes and particle density spheres [UEF, B19, H15]. The Gaussian capsule is
ours: it has a closed-form support and integral, and our sources are laws, not baked simulations.

### 3.2 Listing
Primitives are listed per cluster: screen tile × view-depth bin, with tile bitmasks and Z-bins [O12, D17]. This is the
existing `HeroTiles` grid list, and both the froxel build and the march walk these lists. Per tile, an occupancy range
of depth bins drives empty-space skipping.

### 3.3 Shape rule: one density function for every primitive
The density at a point is ρ = Σ ρᵢ (the Gaussians).

The erosion profile is built from the summed density over a smooth local reference peak:
P = 1 − exp(−Σ ρᵢ / ρ̄), where ρ̄ = Σ ρᵢ·peakᵢ / Σ ρᵢ.
- P is local and smooth at every point, and needs no reduction pass.
- At a join between two primitives of one cap the summed density stays high, so P stays high and the join is not
  eroded as an edge.
- Beside a dense cap, thin old dust is weighted by its own peak, so it keeps its own P and does not vanish.

Billow size, erosion and drift are blended with the same weights. Detail: ρ·ValueErosion(P, noise) ÷ mean keep [N23].
The noise is in world space, riding the blended drift, and crossfaded between two phases as flow maps do (as
`carpetFlow` does today). This one rule serves the froxel build and the march.

### 3.4 Froxel field: two cascades
Each cascade is a camera froxel V-buffer [H15]. Its cells follow the screen, so binocular zoom and secondary cameras get
their own resolution.

| Cascade | Grid at 2560×1600 | Depth range | Slices |
|---|---|---|---|
| Near | 16 px tiles, 160×100 | 1 m to 256 m (the range of today's pall near volume) | 64 exponential, a slice a tenth of its distance: about 7 m deep at 80 m, 13 m at 140 m |
| Far | 32 px tiles, 80×50 | 256 m to 16 km | 64 exponential |

The far cascade is built at half rate and reprojected.

Each cell gathers its cluster's primitives: the first `GRID_WALK` whole, and the rest sampled at the cell's jitter.
This sampling is unbiased, and the history averages it. Each cell stores:
- extinction ρ and emission;
- soot share and dust tint, scattering phase g;
- profile P, billow size and erosion;
- drift (3) and noise phase.

That is 12 channels in three RGBA16F targets, written by MRT into texture layers. Temporal filtering uses Halton
jitter and a history reprojected with the medium's motion (each cell's drift as its motion vector [B19, N22]), with a
neighbourhood clamp [B19].

The field's depth resolution is soft on purpose. It serves only the soft uses: mid-scale self-shadow, the application
to translucents past the march, and smoke under two pixels of billow. Crisp depth detail comes from the march's
analytic evaluation (3.5).

The field is integrated front to back with the energy-conserving step [H15] into one RGBA16F volume: in-scattering
and transmittance.

Memory per cell is 24 B of field, 24 B of history and 8 B integrated, 56 B in total:
- 2560×1600: 1.02 M near cells + 0.26 M far cells = 72 MB;
- 1080p: 0.65 M cells = 37 MB;
- a LOW preset halves the near slices.

### 3.5 Detail march (near and mid): the strike smoke image
Where the billow size is larger than about two pixels of footprint (zoom included), the march draws the pixel:
- It steps by billow size, not by slice, with sub-step jitter.
- At each step it evaluates the shape rule from the cluster's primitives: the analytic sum, at full detail. It reads
  the field trilinearly only for lighting inputs.
- The cost is bounded:
  - Each step sums the first primitives of the cluster in full (as `GRID_WALK`) and samples the rest by blue noise per
    step, unbiased, averaged by the history.
  - The steps per pixel are capped, placed stratified across the tile's occupied depth range.
  - Both caps are preset values.
- It skips empty bins by tile occupancy.
- It runs at full resolution with blue-noise jitter and a motion-vector history. Half resolution near the eye draws a
  lattice and trails (`PallPass`; [S26]).

Where billows fall under two pixels, the pixel takes the field's integration instead, crossfaded by footprint along the
ray, so there is no seam. The froxels draw smoke only there; they never draw a second copy over the march.

Output: the smoke image (in-scattering, transmittance), plus a depth-binned layer:
- view depth and in-scattering luminance at the 4 depths where the march's transmittance crosses 0.8, 0.6, 0.4 and 0.2
  (bins placed by transmittance, not by depth range, so a near cap and far smoke in one tile both resolve);
- two RGBA16F targets at half resolution with a depth-aware upsample, 16 MB at 2560×1600.

This follows the "composite with translucency" in [UEHV] and the per-pixel transmittance table in [D25].

### 3.6 Application to what is drawn after
Order: the smoke image (to the opaque depth) is composited first, then translucents (particles, trails, fire sprites,
flying models, flashes). Each translucent is drawn as c·T(d) + S(d), blended by its alpha.
- Where the march drew the pixel, T(d) and S(d) are interpolated from the depth-binned layer. S takes its colour from
  the smoke image.
- Elsewhere they come from the integrated froxel volume.

An opaque particle shows exactly the smoke in front of it, and a thin one blends with the smoke image behind it
[UEF translucency]. A fireball inside a young cap sees the same billows in front of it as the pixels around it.

### 3.7 Km-scale smoke
Past the near cascade, the march continues at half resolution with 1 ray of 4 a frame and depth-aware reprojection with
a clamp [N15, B19]. The far cascade supplies its lighting and the soft integration. The rate change is a crossfade by
footprint along the ray.

### 3.8 Lighting
- Sun and sky: a sun-space Beer shadow map of the primitives (front depth and optical depth per texel [UEHV]), read once
  per sample.
- Mid-scale self-shadow: density summed along the sun in the froxel field [N23].
- Billow-scale shade: one short sample toward the sun in the eroded density [N17].
- Sky ambient: as open-sky blocks (kept).
- Fire light (fireballs, crater fires): local lights culled per cluster [O12], each with its own short shadow sample
  (an unshadowed fireball lit a cap flat orange, recorded).

This replaces the per-volume light cache.

### 3.9 Nuclear frames: one rule in every frame
The march (3.5) draws strike smoke in every frame, with or without nuclear matter, and the general ray never draws it.
The pall pass keeps its own near volume and far rays, and also writes its transmittance-weighted mean depth.

A separate merge pass combines the pall image and the strike image per pixel:
- Each layer is attenuated by the other's transmittance at its mean depth: the strike's from its depth-binned layer,
  the pall's from its near volume or, past 256 m, as a single layer at its mean depth.
- The merge crossfades over the two depth spreads; it never orders the layers by a hard test.

This is Smolder's single-integration-depth composite [S26], refined with the strike's depth bins.

With no nuclear matter, the pall transmittance is 1, and the same pass passes the strike image through unchanged. The
pall program gains no sampler (it is at 16).

Limit, recorded: where strike smoke and the pall interleave at the same pixel and depth, their order is approximate.

### 3.10 Shader packs, Voxy, DH
Composition is unchanged: `AFTER_LEVEL` over `LodDepth`, and the march ends at the world's depth. Pack aerial
perspective on distant smoke is checked under Complementary and Photon. If it is missing, our own air (`pallAir`) stays
applied.

### 3.11 Done numbers
Scene bench, 2560×1600, 100 and 300 strikes, outside / edge / inside:
- HIGH no slower than main's current path (split ray and grid: 13.8 / 20.2 / 22.0 ms at 100).
- LOW within 60 % of it.
- VRAM for the field, the depth bins and the histories under 160 MB at HIGH, 2560×1600. Estimate: 72 MB field + 16 MB
  bins + 66 MB march history (two full-resolution RGBA16F buffers, ping-pong) = 154 MB.
- Field build under 5 ms at 300 strikes. Today's grid costs 2-4 ms at 64 slices with one target (`client-smoke.md`).
  The near cascade has the same cell count, the far cascade a quarter at half rate, so the added cost is the extra
  targets' bandwidth.

Frames:
- the raid clean (no squares, cuts, slabs, holes, popping) in 10 of 10 renders;
- the young Shahed-136 cap at 80 m and 140 m, and the Grad salvo, beside today's all-ray reference with no visible
  loss;
- a fireball inside a cap with no outline showing through the cloud;
- a nuke over a raid with no seam between strike smoke and the pall.

## 4. Kept, replaced, removed

**Kept:**
- every physics source and law;
- the preparation and its budgets;
- matter rows' moment matching;
- the open-sky light laws;
- the screen grid's froxel layout, clustering, jitter and reprojection (`fx_hero_froxel`, `HeroTiles` grid lists) as
  the near cascade;
- the pall's own near volume and far rays;
- the history and resolve;
- composition with Iris, Voxy and DH.

**Replaced:**
- per-kind part shapes → primitives under one shape rule;
- `ShapeTrack` floats → primitive tracking;
- per-part chord bounds → cluster lists only;
- the near ray, the handover and the carve walk → the detail march;
- the per-volume light cache → Beer shadow map and field samples;
- strike volumes in the general ray → the merge pass;
- application to translucents → froxel integration and the depth-binned layer.

**Removed:**
- per-part bounds and floors;
- the ray/grid handover;
- the sample budget switch;
- crowd mode;
- carve walk bounds;
- the near-volume selection;
- strike volumes inside the pall program.

**Home-made still, with reason:**
- the Gaussian capsule primitive: our sources are laws, not baked voxels;
- the weighted profile P: Nubis bakes the profile per cloud, while ours is built live from overlapping sources;
- the depth-bin placement by transmittance per pixel.

## 5. Size and risk

| Step | Work-days | Risk |
|---|---|---|
| Prototype gate: the capped detail march over a 300-strike raid and the young cap at 80 m, benched against main before anything else | 2 | decides (a): a failed gate returns the design to review |
| Primitives from every source, tracking, cluster lists, shape rule, tests | 5 | medium: the cap's ring and dome as primitives must keep its look |
| Field: two cascades, channels, motion-vector reprojection, integration, presets | 6 | medium |
| Detail march: shape rule, billow stepping, occupancy skip, footprint fade, full-rate history | 8 | high: young-cap look parity at 80-140 m |
| Depth-binned layer and application to particles, trails, models | 4 | medium |
| Lighting: Beer shadow map, summed density, fire lights | 5 | medium-high |
| Pall merge pass, pall mean depth | 3 | medium-high: interleaved order |
| Removal of the old path, test rewrites (`ScreenGrid*`, `RaidTiles`, `HeroShape`), rules, guide EN/RU | 4 | low |
| Look iteration against the all-ray reference, bench, review rounds | 9 | medium |
| Total | 46 (36-54) | high |

## 6. Options for Artem

**(a) Replace now:** 3.15.0 ships this architecture. About 46 work-days at high risk before release, the first two a prototype gate on cost and look.

**(b) Ship 3.15.0 on today's smoke with its visible defects fixed, and build this design for the next update.** About 5
work-days at low-medium risk:
- Every strike volume goes in the screen grid; the near ray and the handover are turned off. Measured: raid clean 7 of 7,
  Shahed-136 and Grad shots matching, 1.2-1.5 ms cheaper. To check first: a young cap at 80 m, which the grid drew as a
  smooth ball before the carve walk existed.
- Shapes take their bounds from their parts (done on the fix branch).
- Smoke hides particles, trails and models through the existing grid's integrated froxels (the soft half of step 3.6).
- Known limits: frames with nuclear matter still draw strike volumes in the general ray, and particles inside a crisp
  cap see the soft field.
