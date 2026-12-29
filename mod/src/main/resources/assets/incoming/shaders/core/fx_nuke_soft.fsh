#version 150

#moj_import <incoming:pall.glsl>
#moj_import <incoming:scene.glsl>

// The four by four texels of fx_nuke_shadow that hold all the places of the disc, laid together where they lie on one surface, and the shadows of mobs and
// players (client/fx/layer/BallShadow): boxes, whose cover of the disc is counted and not sampled. Texel t is frame pixel 2t.
// Most of a view is wholly lit or wholly dark: where the texels round one all say the same there is nothing to lay together. Of one ball the alpha says so: 1, one answer all round here, and
// where there are bodies one face: their shadows are not in what is laid together, and a lit edge before one would give its light to the ground behind.

uniform sampler2D Sampler1;
uniform sampler2D Sampler2;
// a column a body: middle from the eye and radius round it; then three parts of two texels, middle and half width, half height and share it holds back
uniform sampler2D Sampler5;
uniform mat4 InvViewProj;
uniform vec3 PallForward;
uniform mat4 PallBalls;
// bodies in it; 1: one ball, its answer in red and the world's distance in green
uniform vec4 BallBodies;

out vec4 fragColor;

// a body stands near this point's way to the ball
bool crossed = false;

float inverse(ivec2 cell, ivec2 size) {
    if (BallBodies.y > 0.5) return 1.0 / shadeFar(texelFetch(Sampler2, clamp(cell, ivec2(0), textureSize(Sampler2, 0) - 1), 0).g);
    return 1.0 / pallScene(texelFetch(Sampler1, clamp(cell * 2, ivec2(0), size - 1), 0).r);
}

// The less of two steps to a neighbour: the other goes over an edge
float along(float a, float b) {
    if (abs(a) < abs(b)) return a;
    return b;
}

// Share of the width from -r to r that a body from x - half to x + half covers
float covered(float x, float wide, float r) {
    return clamp((min(x + wide, r) - max(x - wide, -r)) / (2.0 * r), 0.0, 1.0);
}

float body(vec3 p, vec4 b, float pixel) {
    vec3 v = b.xyz - p;
    float d = length(v), hidden = 0.0;
    v /= max(d, 1e-3);
    // the disc as a square of its area
    float slope = 0.886 * b.w / max(d, b.w);
    vec3 side = vec3(-v.z, 0.0, v.x);
    if (dot(side, side) < 1e-6) side = vec3(1.0, 0.0, 0.0);
    side = normalize(side);
    vec3 up = cross(side, v);
    float flat0 = length(v.xz);
    for (int i = 0; i < int(BallBodies.x); i++) {
        vec4 whole = texelFetch(Sampler5, ivec2(i, 0), 0);
        vec3 e = whole.xyz - p;
        float t = dot(e, v), off = whole.w + slope * max(t, 0.0) + pixel;
        // behind the point, off its way, or the point is on the body itself
        if (t < 0.0 || dot(e, e) - t * t > off * off) continue;
        crossed = true;
        vec4 own = texelFetch(Sampler5, ivec2(i, 7), 0);
        if (abs(e.x) < own.x && abs(e.z) < own.x && abs(e.y) < own.y) continue;
        for (int k = 0; k < 3; k++) {
            vec4 at = texelFetch(Sampler5, ivec2(i, 1 + 2 * k), 0), part = texelFetch(Sampler5, ivec2(i, 2 + 2 * k), 0);
            if (part.y <= 0.0) continue;
            vec3 o = at.xyz - p;
            float s = dot(o, v), r = max(slope * s, pixel);
            if (s <= 0.0) continue;
            hidden += part.y * covered(dot(o, side), at.w, r) * covered(dot(o, up), part.x * flat0 + at.w * abs(v.y), r);
        }
    }
    return 1.0 - min(hidden, 1.0);
}

void main() {
    ivec2 size = textureSize(Sampler1, 0), last = textureSize(Sampler2, 0) - 1, cell = ivec2(gl_FragCoord.xy);
    float here = inverse(cell, size), z = 1.0 / here;
    if (z >= 0.9e9) {
        fragColor = vec4(1.0, 1.0, 1.0, 1.0 - BallBodies.y);
        return;
    }
    vec4 own = texelFetch(Sampler2, cell, 0);
    bool even = BallBodies.y > 0.5;
    // one over the distance at the texels right, up and between, which the composite mixes with this one, and at those across from them
    vec3 ahead = vec3(here), behind = vec3(here);
    if (even) {
        own = own.rrrr;
        // one of each of the sixteen places, or the only one that sees past an edge would be missed at some texels and counted at others, and dots stood along the edge; of the ring
        // round the nearest now one side and now the other, as an edge comes in over a side
        for (int i = 0; i < 16; i++) {
            ivec2 o = ivec2(i & 3, i >> 2) - 1;
            if (o.x == 2 && (o.y & 1) == 0) o.x = -2;
            if (o.y == 2 && (i & 1) == 1) o.y = -2;
            vec2 kept = texelFetch(Sampler2, clamp(cell + o, ivec2(0), last), 0).rg;
            if (max(abs(o.x), abs(o.y)) == 1 && o.x * o.y >= 0) {
                int k = abs(o.x) + 2 * abs(o.y) - 1;
                if (o.x + o.y > 0) ahead[k] = 1.0 / shadeFar(kept.g);
                else behind[k] = 1.0 / shadeFar(kept.g);
            }
            if (abs(kept.r - own.r) > 0.001) {
                even = false;
                break;
            }
        }
    }
    vec4 top = InvViewProj * vec4(0.0, 1.0, 1.0, 1.0), mid = InvViewProj * vec4(0.0, 0.0, 1.0, 1.0);
    float pixel = 2.0 * z * length(top.xyz / top.w - mid.xyz / mid.w) / (dot(mid.xyz / mid.w, PallForward) * 0.5 * float(size.y));
    // on the face as it runs, or anywhere this near (grass, leaves)
    float near = 0.05 + pixel + 1e-3 * z;
    vec4 asked = shadeAsked(own), seen = shadeSeen(own);
    if (!even) {
        // over a flat face one over the distance runs straight across the screen
        vec2 run = vec2(along(inverse(cell + ivec2(1, 0), size) - here, here - inverse(cell - ivec2(1, 0), size)),
                along(inverse(cell + ivec2(0, 1), size) - here, here - inverse(cell - ivec2(0, 1), size)));
        vec4 sum = vec4(0.0), weight = vec4(0.0);
        for (int y = -2; y < 3; y++) {
            for (int x = -2; x < 3; x++) {
                ivec2 at = clamp(cell + ivec2(x, y), ivec2(0), last);
                vec4 kept = texelFetch(Sampler2, at, 0);
                float there;
                if (BallBodies.y > 0.5) {
                    there = 1.0 / shadeFar(kept.g);
                    kept = kept.rrrr;
                } else there = inverse(at, size);
                float off = abs(1.0 / there - 1.0 / max(here + dot(run, vec2(at - cell)), 1e-9)), w = clamp(2.0 - min(off / near, abs(1.0 / there - z) / (0.2 + 2.0 * pixel)), 0.0, 1.0);
                // the outer ring by a half (a corner by a quarter): each of the sixteen places counts once, and no side more than the other
                if (abs(x) == 2) w *= 0.5;
                if (abs(y) == 2) w *= 0.5;
                vec4 of = w * shadeAsked(kept);
                sum += of * kept;
                weight += of;
            }
        }
        seen = shadeSeen(mix(own, sum / max(weight, vec4(1e-6)), step(vec4(1e-6), weight)));
    }
    if (BallBodies.x > 0.5) {
        vec3 p = sceneAt(Sampler1, InvViewProj, PallForward, cell * 2, size);
        for (int i = 0; i < 4; i++) if (PallBalls[i].w > 0.0 && seen[i] > 0.0) seen[i] *= body(p, PallBalls[i], pixel);
    }
    fragColor = shadeKept(seen) * asked;
    if (BallBodies.y > 0.5) {
        fragColor.a = 0.0;
        vec3 off = abs(1.0 / ahead - 1.0 / max(2.0 * here - behind, vec3(1e-9)));
        if (even && !crossed && (BallBodies.x < 0.5 || max(max(off.x, off.y), off.z) < near)) fragColor.a = 1.0;
    }
}
