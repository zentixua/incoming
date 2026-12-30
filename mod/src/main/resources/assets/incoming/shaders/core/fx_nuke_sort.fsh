#version 150

#moj_import <incoming:pall.glsl>
#moj_import <incoming:scene.glsl>
#moj_import <incoming:see.glsl>

// Which of the half picture's texels a pixel takes the balls' light from (client/fx/layer/BallHalf), a texel here for four pixels of the frame, a channel each: bits 1, 2, 4, 8 are the texels at the
// pixel's own cell, right of it, over it and across. A texel gives its light to a pixel that lies on its surface. 0 in all four: a pixel here lies on none, or where two meet, or behind a
// pane, or is the hand's: fx_nuke works these four out itself. Most of a view lies on one face all round and is known from the half picture alone.

uniform sampler2D Sampler1;
// the surfaces of the half picture (fx_nuke_half)
uniform sampler2D Sampler2;
uniform mat4 InvViewProj;
uniform vec3 PallForward;
uniform float FxSee;

out vec4 fragColor;

void main() {
    ivec2 size = textureSize(Sampler1, 0), cell = ivec2(gl_FragCoord.xy), last = textureSize(Sampler2, 0) - 1;
    vec4 own = texelFetch(Sampler2, cell, 0);
    fragColor = vec4(15.0 / 255.0);
    if (own.a > 0.5) return;
    // the four texels: a place on each surface and its normal
    vec3 at[4], n[4];
    vec4 there = vec4(0.0);
    for (int i = 0; i < 4; i++) {
        ivec2 t = min(cell + ivec2(i & 1, i >> 1), last);
        vec4 s = own;
        if (i > 0) s = texelFetch(Sampler2, t, 0);
        there[i] = step(s.r, 0.9999);
        at[i] = sceneWay(InvViewProj, PallForward, min(t * 2, size - 1), size) * shadeFar(s.r);
        n[i] = sceneUnfolded(s.gb);
    }
    vec4 bits = vec4(0.0);
    for (int j = 0; j < 4; j++) {
        ivec2 px = min(cell * 2 + ivec2(j & 1, j >> 1), size - 1);
        vec2 behind = texelFetch(Sampler1, px, 0).rg;
        float z = pallScene(behind.r);
        // sky: no light to take
        if (z >= 1e8) {
            bits[j] = 15.0;
            continue;
        }
        if (pallHand(z) || FxSee > 0.5 && seeBehind(z, pallScene(behind.g))) {
            fragColor = vec4(0.0);
            return;
        }
        // the texel is this very pixel
        if (j == 0) {
            bits[j] = 1.0;
            continue;
        }
        vec3 p = sceneWay(InvViewProj, PallForward, px, size) * z;
        float slack = 1.7 * sceneSlack(InvViewProj, PallForward, size, z), take = 0.0;
        vec3 face = vec3(0.0);
        for (int i = 0; i < 4; i++) {
            if (there[i] < 0.5 || abs(dot(p - at[i], n[i])) > slack) continue;
            // in the corner where two faces meet the pixel may be either's
            if (take > 0.5 && dot(face, n[i]) < 0.97) {
                fragColor = vec4(0.0);
                return;
            }
            face = n[i];
            take += float(1 << i);
        }
        if (take < 0.5) {
            fragColor = vec4(0.0);
            return;
        }
        bits[j] = take;
    }
    fragColor = bits / 255.0;
}
