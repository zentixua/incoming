#version 150
// diagnostics (DustWallDiag.rays, a client scenario's cost split of the ray): a sum of 1 no mushroom steps, 2 no storm frame,
// 4 no smoke steps, 8 no pall steps; 0 the picture
#define PALL_RAY_DIAG
uniform float PallRayDiag;
// 1: Sampler0 is the dust wave's ray end (DustWallPass.limit), its g the depth behind which the dust lets DUST_SEEN_T through
#define PALL_DUST_SEEN
uniform float PallDustSeen;

// closed-form smooth haze of conventional strikes (HazeFrame, HazePass): only the general ray takes it
#define PALL_HAZE
// x: clumps in the haze table (0 — none), y: tiles across, z: tile size in full-frame pixels, w: first row of the tile lists
uniform vec4 HazeInfo;

#moj_import <incoming:fx_pall.glsl>
