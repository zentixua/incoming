# Fireball source and reproduction

`fireball_00.png` through `fireball_47.png` (and their motion vectors `fireballv_00.png` through `fireballv_47.png`)
are rendered from JangaFX's **Gasoline Explosion** OpenVDB sequence
(131 frames), generated with EmberGen. The source is CC0, as stated both on the
[JangaFX download page](https://jangafx.com/software/embergen/download/free-vdb-animations/)
and in the archive's `LICENSE.txt` and `README.txt`. No EmberGen installation or runtime mod is required.

Download and extract Gasoline Explosion from that page. Keep the VDB sequence and render output outside tracked files.
Run Blender through `tools/laptop_job.sh --gpu --wait` on the laptop, while the owner's game is closed:

```sh
blender --background --factory-startup --python tools/bake_fx/bake.py -- \
  /path/to/bake fireball-vdb --vdb /path/to/Gasoline_Explosion_01 --tile 512 --samples 256 \
  --frames 17,18,…,96
uv run tools/bake_fx/pack.py /path/to/bake
```

The supplied simulation provides billows and soot, not weapon dimensions or timing. `CloudModel` still gives each
weapon's fireball radius, rise, burn time and cooling temperature. The bake maps EmberGen's unitless temperature
field to 1800 K at its burning 90th percentile (an approximation); surface emissive power in the selected burn
frames is about 314 kW/m², within the CCPS fireball range of 200–350 kW/m². `pack.py` reports that check.

The display uses the [Narkowicz ACES film curve approximation](https://knarkowicz.wordpress.com/2016/01/06/aces-filmic-tone-mapping-curve/)
under CC0 (the author offers CC0 or MIT), with one exposure shared by all frames.
The 95th burning percentile maps to 0.60, with highlight desaturation only when an exposed channel exceeds white.
Renders are 512×512 at 256 samples without adaptive sampling (Cycles' denoiser does not clean transparent soot, so
32 samples left speckled cooling frames); tiles are 256×256: burning frames are taken without enlargement, and the wider cooling frames average several
render pixels per texel. There are 32
burning frames, evenly spaced in simulation time, and 16 cooling frames, evenly spaced up to the last glowing frame.
Each tile holds all of its visible matter: the edge comes from density, not from a circle, and the frame never shrinks;
`fireball.json` gives each frame's half-size in fireball radii. Optical flow (Farneback) gives
motion vectors to the next frame, and the layer shader blends neighbouring frames along them.
Display opacity is at least the displayed luminance; thin edges darken and redden.
Adjacent premultiplied frames blend in the layer shader along their motion vectors; the upward simulation is only mirrored horizontally, never rotated. This is presentation: it preserves bright folds and dark soot without
altering the source temperature or the model's light power. Surrounding glare, pall and light on smoke/dust remain bounded by the displayed fire (`fireball.json`),
about 0.35 at peak instead of the old clipped sheet’s 0.87. World light is therefore also lower; the night capture is
the visual check of that presentation. A small additive source bloom is drawn behind the opaque fire (presentation),
with scene-depth and smoke occlusion; this is not a new world light or an Iris HDR integration.
The soot texture is self-emissive; the separate smoke six-way maps are unchanged.

## Source and playback

Ball frames - render of the free simulation JangaFX “Gasoline Explosion” (EmberGen, 131 frame). License CC0 verified by
 on the author's page and in the `LICENSE.txt`/`README.txt` archive. The commands above repeat the baking; the original VDB is not included in git.
Clubs and soot are from the simulation, dimensions and time are from `CloudModel`. Conversion of temperature EmberGen to kelvins is approximate;
 surface radiation during combustion is about 314 kW/m² (CCPS: 200–350). The film curve is a presentation, not a change in physics.

Render 512×512, 256 samples without adaptive sampling (noise reduction Cycles does not clean transparent soot: with 32 samples the frames
 cooled down were speckled), frames 256×256: burning - without enlargement, for wider frames the cooling pixel is
, the average of several render pixels. Burning - 32 frame is equal in simulation time, cooling - 16 until the last
 frame with a luminous flame. The frame contains all the matter: the edge - in density, not in a circle; the half-size of the frame in the radii
 of the ball is in `fireball.json`. Motion vectors to the next frame are optical flow (Farneback); the
 shader blends adjacent frames along them.

presentation: the top is fixed, adjacent frames are mixed in the shader along the motion vectors. The thin edge turns red and darkens;
alpha is not lower than screen brightness, cores above white lose saturation. The ambient light is limited by the fire table on the screen,
 not the same overexposed sheet. Soft halo - presentation after Iris, no change in physical power.

# Flame source and reproduction

`flame_00.png` through `flame_31.png` (and their motion vectors `flamev_00.png` through `flamev_31.png`) are rendered from
JangaFX's **Small Campfire** OpenVDB sequence (200 frames of a steady, looping fire with `density` and `flames` fields),
generated with EmberGen, CC0 (same download page; `LICENSE.txt` in the archive). Frames 100–131 are taken consecutively; the
fire particles play them as a loop at the simulation's own rate (its preview video runs the 200 frames at 29.97 fps).

```sh
VDB_PYTHON=/usr/bin/python3 blender --background --factory-startup --python tools/bake_fx/bake.py -- \
  /path/to/bake flame-vdb --vdb /path/to/smallCampfire/smallCampfireVDB --first 100 --tile 256 --samples 64 [--cpu]
uv run tools/bake_fx/pack.py /path/to/bake
```

The simulation has no temperature field: the flame field stands in for it (linear in kelvins, its 90th burning percentile
at 1800 K, an approximation), with the fireball's emission law; flame optical depth across the fire's width is 1 (est.).
Blender's own builds without the `openvdb` Python module read the frame statistics through `tools/bake_fx/vdb_stats.py` in
a separate Python (`VDB_PYTHON`, with OpenVDB's `openvdb` or a distribution's `pyopenvdb`). A flame is optically thin, so
the atlas keeps its emitted light rather than that light over its opacity, with one exposure for all frames (its 90th
brightness where flame is seen at 0.60 white, presentation). Rendered on the CPU: 32 frames at 256² and 64 samples took
9 minutes on four cores.
