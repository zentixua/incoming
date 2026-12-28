#version 150

#moj_import <incoming:pall.glsl>
#moj_import <incoming:nuke.glsl>
#moj_import <incoming:scene.glsl>
#moj_import <incoming:ball_light.glsl>

// The balls' light on the first-person hand and what it holds, which vanilla draws after the layer and into a cleared depth buffer (client/fx/layer/NukePass:
// hand): by its own depth, with the same laws as the world. Under a shader pack the hand is in the world's depth and fx_nuke lights it.

// hardware depth, only the hand in it; what the eye sees of the balls, 4 by 4; the frame
uniform sampler2D Sampler1;
uniform sampler2D Sampler6;
uniform sampler2D Sampler9;
uniform mat4 InvViewProj;
uniform vec3 PallOpenSky;
uniform vec4 PallFaceShade;
uniform vec4 PallFlash;
uniform vec4 BallShade;

out vec4 fragColor;

vec4 handAt(ivec2 at, ivec2 size) {
    ivec2 c = clamp(at, ivec2(0), size - 1);
    float z = texelFetch(Sampler1, c, 0).r;
    vec4 p = InvViewProj * vec4(vec3((vec2(c) + 0.5) / vec2(size), z) * 2.0 - 1.0, 1.0);
    return vec4(p.xyz / p.w, z);
}

// The shorter way along the hand to a neighbour of p
vec3 handStep(vec3 p, vec4 a, vec4 b) {
    vec3 r = a.xyz - p, l = p - b.xyz;
    if (a.w >= 1.0) return l;
    if (b.w >= 1.0) return r;
    return mix(r, l, step(dot(l, l), dot(r, r)));
}

void main() {
    ivec2 size = textureSize(Sampler1, 0), full = ivec2(gl_FragCoord.xy);
    vec4 at = handAt(full, size);
    if (at.w >= 1.0) discard;
    vec3 p = at.xyz, across = handStep(p, handAt(full + ivec2(1, 0), size), handAt(full - ivec2(1, 0), size));
    vec3 up = handStep(p, handAt(full + ivec2(0, 1), size), handAt(full - ivec2(0, 1), size)), n = cross(across, up);
    n *= inversesqrt(max(dot(n, n), 1e-20));
    n = mix(n, -n, step(0.0, dot(n, p)));
    vec4 seen = vec4(1.0);
    if (BallShade.x > 0.5) seen = texelFetch(Sampler6, ivec2(0), 2);
    vec3 added = ballLight(p, n, seen, flashOpening(nukeOpen(vec3(0.0))), BallShade.x * BallShade.y);
    vec3 world = texelFetch(Sampler9, full, 0).rgb, open = PallOpenSky * faceShade(PallFaceShade, n);
    vec3 over = world / max(open, vec3(1e-3));
    open *= max(max(max(over.r, over.g), over.b), 1.0);
    float kept = pallDisplay(PallFlash.x);
    added.r *= ballGold(pallLinear3(world));
    vec3 lit = vec3(relit(world.r, kept, open.r, added.r), relit(world.g, kept, open.g, added.g), relit(world.b, kept, open.b, added.b));
    lit += vec3(PALL_CROSS * max(dot(lit, PALL_LUMA) - 1.0, 0.0));
    lit = pallWashWhite(lit);
    vec3 shown = vec3(pallDisplay(lit.r), pallDisplay(lit.g), pallDisplay(lit.b));
    fragColor = vec4(shown / max(max(max(shown.r, shown.g), shown.b), 1.0), 1.0);
}
