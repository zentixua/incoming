#version 150

#moj_import <incoming:pall.glsl>
#moj_import <incoming:nuke.glsl>
#moj_import <incoming:scene.glsl>
#moj_import <incoming:see.glsl>
#moj_import <incoming:ball_air.glsl>
#moj_import <incoming:ball_shown.glsl>

// Nuclear light on the frame, as fx_nuke, for all pixels that take the balls' light from its half picture (fx_nuke_half, fx_nuke_sort): most of a view, for a few reads each. A program of its own, not a branch of the
// other: a card keeps for every pixel the registers of a program's dearest way through.

uniform vec4 BallShade;
#moj_import <incoming:nuke_frame.glsl>

// light, light of the game on a white face, both linear; which texels a pixel takes
uniform sampler2D Sampler5;
uniform sampler2D Sampler2;
uniform sampler2D Sampler7;

out vec4 fragColor;

void main() {
    ivec2 size = textureSize(Sampler1, 0), full = ivec2(gl_FragCoord.xy);
    int take = int(texelFetch(Sampler7, full >> 1, 0)[(full.x & 1) + 2 * (full.y & 1)] * 255.0 + 0.5);
    if (take == 0) discard;
    vec4 point = InvViewProj * vec4((vec2(full) + 0.5) / vec2(size) * 2.0 - 1.0, 1.0, 1.0);
    vec3 dir = normalize(point.xyz / point.w);
    vec2 behindPixel = texelFetch(Sampler1, full, 0).rg;
    float depth = pallScene(behindPixel.r), across = max(dot(dir, PallForward), 1e-3), dist = depth / across;
    vec4 laid = texelFetch(Sampler0, full, 0);
    float behind = laid.a;
    laid.rgb += laid.a * nukeFires(full, size, dir, depth, dist);
    vec3 ballLit = vec3(0.0);
    bool whole = false;
    if (depth < 1e8 && laid.a > 0.005) {
        vec3 added, open;
        if (take == 15) {
            // one face: the card mixes the four itself
            vec2 uv = (vec2(full) * 0.5 + 0.5) / vec2(textureSize(Sampler5, 0));
            added = textureLod(Sampler5, uv, 0.0).rgb;
            open = textureLod(Sampler2, uv, 0.0).rgb;
        } else {
            ivec2 low = full >> 1, last = textureSize(Sampler5, 0) - 1;
            vec2 part = 0.5 * vec2(full & 1);
            float weight = 0.0;
            added = vec3(0.0);
            open = vec3(0.0);
            for (int i = 0; i < 4; i++) {
                if ((take >> i & 1) == 0) continue;
                ivec2 o = ivec2(i & 1, i >> 1);
                vec2 side = abs(1.0 - vec2(o) - part);
                float w = side.x * side.y + 1e-3;
                added += w * texelFetch(Sampler5, min(low + o, last), 0).rgb;
                open += w * texelFetch(Sampler2, min(low + o, last), 0).rgb;
                weight += w;
            }
            added /= weight;
            open /= weight;
        }
        if (dot(added, PALL_LUMA) > 1e-6) {
            ballLit = ballLitWorld(full, open, added);
            whole = true;
        }
    }
    fragColor = nukeFrame(full, dir, across, behindPixel, laid, whole, ballLit, behind, dist);
}
