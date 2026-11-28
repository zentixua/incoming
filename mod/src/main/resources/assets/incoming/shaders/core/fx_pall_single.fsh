#version 150
// diagnostics (DustWallDiag.rays, a client scenario's cost split of the ray): a sum of 1 no mushroom steps, 2 no storm frame,
// 4 no smoke steps, 8 no pall steps; 0 the picture
#define PALL_RAY_DIAG
uniform float PallRayDiag;
#define PALL_SINGLE

uniform vec4 PallMushBody[20];
#moj_import <incoming:fx_pall.glsl>
