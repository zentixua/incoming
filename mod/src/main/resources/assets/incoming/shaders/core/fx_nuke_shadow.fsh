#version 150

#moj_import <incoming:pall.glsl>
#moj_import <incoming:scene.glsl>
#moj_import <incoming:ball_shadow.glsl>

// How much of each ball's disc a point of the world sees (client/fx/layer/BallShadow), half resolution: texel t is frame pixel 2t. Four rays a texel, each
// texel of a four by four its own four of the disc's places; fx_nuke_soft lays those together, so a shadow's edge is made of 64. Drawn twice: first one ray a texel, then the
// other three where the texels round it do not all say the same.

// world distance behind the pixel (SceneDepth)
uniform sampler2D Sampler1;
// the first ray's answers
uniform sampler2D Sampler0;
uniform mat4 InvViewProj;
uniform vec3 PallForward;
uniform mat4 PallBalls;
// height of the ground under each ball from the eye
uniform vec4 BallUnder;
// balls that cast shadows; 1: what the eye itself sees of them, all rays at once; 1: the first ray's answers are there, 2: all rays at once for a trial
uniform vec4 BallCount;

out vec4 fragColor;

void main() {
    ivec2 size = textureSize(Sampler1, 0), cell = ivec2(gl_FragCoord.xy), px = min(cell * 2, size - 1);
    vec4 seen = vec4(1.0);
    vec3 p = vec3(0.0), n = vec3(0.0);
    bool eye = BallCount.y > 0.5, rest = BallCount.z > 0.5 && BallCount.z < 1.5, one = BallCount.y + BallCount.z < 0.5;
    vec4 asked = vec4(0.0);
    if (rest) {
        asked = texelFetch(Sampler0, cell, 0);
        if (BallCount.x > 2.5 || shadeSame(Sampler0, cell)) {
            fragColor = asked;
            return;
        }
    }
    if (!eye) {
        float depth = pallScene(texelFetch(Sampler1, px, 0).r);
        if (depth >= 1e8 || pallHand(depth)) {
            fragColor = seen;
            return;
        }
        p = sceneAt(Sampler1, InvViewProj, PallForward, px, size);
        n = sceneNormal(Sampler1, InvViewProj, PallForward, px, size, p);
        vec4 level = sceneLevel(Sampler1, InvViewProj, PallForward, px, size);
        if (level.w > 0.5) {
            p = level.xyz;
            n = vec3(0.0, 1.0, 0.0);
        }
        // off the face by the pixel's width and by the depth buffer's grain, which far away is more than a pixel is wide (sceneNormal)
        vec4 near = InvViewProj * vec4(0.0, 0.0, -1.0, 1.0), top = InvViewProj * vec4(0.0, 1.0, 1.0, 1.0), mid = InvViewProj * vec4(0.0, 0.0, 1.0, 1.0);
        float z = dot(p, PallForward), wide = length(top.xyz / top.w - mid.xyz / mid.w) / (dot(mid.xyz / mid.w, PallForward) * 0.5 * float(size.y));
        p += n * (0.02 + z * wide + 2.0 * z * z / (max(dot(near.xyz / near.w, PallForward), 1e-3) * 16777216.0));
    }
    int balls = int(BallCount.x), rays = 4;
    if (balls == 2) rays = 2;
    if (balls > 2) rays = 1;
    // the first of a texel's rays: over the sixteen each ring of the disc has as many
    int turn = ballTurn(cell), first = turn % rays;
    for (int i = 0; i < 4; i++) {
        vec4 b = PallBalls[i];
        if (b.w <= 0.0) continue;
        float d = length(b.xyz - p);
        // in the ball: nothing stands between
        if (d < 1.2 * b.w) continue;
        // turned away: no beam to hold back, no answer
        if (!eye && dot(n, b.xyz - p) < -b.w) {
            seen[i] = 0.0;
            continue;
        }
        float sum = 0.0;
        for (int k = 0; k < rays; k++) {
            if (one && k != first) continue;
            if (rest && k == first) {
                sum += shadeSeen(asked)[i];
                continue;
            }
            vec3 q = ballPlace(turn, k, float(rays), b, BallUnder[i], p) - p;
            float far = length(q);
            sum += ballRay(p, q / far, far - b.w, fract(0.618034 * float(turn + 16 * k) + 0.5));
        }
        if (one) seen[i] = sum;
        else seen[i] = sum / float(rays);
        // what the eye sees is read as it is
        if (!eye) seen[i] = shadeKept(vec4(seen[i])).x;
    }
    fragColor = seen;
}
