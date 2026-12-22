// Nuclear pall before a point: shared code/numbers (pall.glsl: import before this file) for layer quads
// (fx.vsh: quad behind pall) and source probes (fx_probe: glare/veil behind it), supplied
// by PallPass.bindFront. Frame mushrooms (mushroom.glsl) use own field separately; probes exclude own cap.

// pall (pall.glsl, PallPass): detonation slots, bounds, mean light (w: 1 if pall in frame)
uniform mat4 PallSlot0;
uniform mat4 PallSlot1;
uniform vec3 PallMin;
uniform vec3 PallMax;
uniform vec4 PallAmbient;
// frame air (pall.glsl: pallAir)
uniform vec4 PallAir;
// slot Wilson cloud (client/nuclear/BlastWall)
uniform vec4 PallWilson0;
uniform vec4 PallWilson1;
// frame mushrooms (mushroom.glsl, MushroomField): mushroom occlusion before point
uniform sampler2D Sampler11;
// this frame's view
uniform mat4 PallViewProj;

// Slot Wilson cloud before point (up to end): transmittance of both ray crossings
float pallWilsonThrough(mat4 S, vec4 L, vec3 dir, float end) {
    vec4 w = pallWilson(S, L, dir, end);
    return exp(-w.y - w.w);
}

// Pall transmittance between eye and point dir·len (without mushrooms): the Wilson cloud over its ray crossings
float pallThrough(vec3 dir, float len) {
    if (PallAmbient.w < 0.5) return 1.0;
    vec2 span = pallBox(dir, PallMin, PallMax);
    float t1 = min(span.y, len);
    if (t1 <= span.x) return 1.0;
    return pallWilsonThrough(PallSlot0, PallWilson0, dir, t1) * pallWilsonThrough(PallSlot1, PallWilson1, dir, t1);
}
