#version 150

#moj_import <incoming:pall.glsl>
#moj_import <incoming:scene.glsl>
#moj_import <incoming:ball_shadow.glsl>

// How much of each ball's disc a point of the world sees (client/fx/layer/BallShadow), half resolution: texel t is frame pixel 2t. Four rays a texel, each
// texel of a four by four its own four of the disc's places; fx_nuke_soft lays those together, so a shadow's edge is made of 64. While one ball shines a texel asks one of its four a
// frame in turn and keeps the mean of the last frames, found again by its place in the world: the land stands still, and so do its shadows, whichever way the eye looks. While frames
// come fast every second square of eight texels rests: a mean that holds all four is carried over as it is.

// world distance behind the pixel (SceneDepth)
uniform sampler2D Sampler1;
// one ball: this picture as it was a frame ago (shadePast), and the way from a place from the eye now to that frame's screen
uniform sampler2D Sampler0;
uniform mat4 BallBefore;
uniform mat4 InvViewProj;
uniform vec3 PallForward;
uniform mat4 PallBalls;
// height of the ground under each ball from the eye
uniform vec4 BallUnder;
// balls that cast shadows; 1: what the eye itself sees of them; 1 and more: one ray a frame, and the mean of so many frames less one; the frame's number, 0 to 3
uniform vec4 BallCount;
// 1: squares rest in turn (2, to measure: all, always); which of them this frame, 0 or 1
uniform vec2 BallRest;

out vec4 fragColor;

// The mean kept for the place at from the eye, where the frame before saw it; y: of how many frames, 0: it did not; z 1: it was there, and turned away from the ball; w: the share of it asked in that frame, not carried
vec4 past(vec3 at, ivec2 size) {
    vec4 clip = BallBefore * vec4(at, 1.0);
    if (BallCount.z < 2.0 || clip.w <= 0.0) return vec4(0.0);
    vec2 cell = ((clip.xy / clip.w * 0.5 + 0.5) * vec2(size) - 0.5) * 0.5, part = fract(cell), sum = vec2(0.0);
    ivec2 low = ivec2(floor(cell)), last = textureSize(Sampler0, 0) - 1;
    float weight = 0.0, away = 0.0, fresh = 0.0;
    for (int i = 0; i < 4; i++) {
        ivec2 o = ivec2(i & 1, i >> 1), t = low + o;
        if (any(lessThan(t, ivec2(0))) || any(greaterThan(t, last))) continue;
        vec4 kept = texelFetch(Sampler0, t, 0);
        vec2 side = abs(1.0 - vec2(o) - part);
        float w = side.x * side.y * step(abs(shadeFar(kept.g) - clip.w), 0.05 + 0.03 * clip.w), asked = step(0.002, kept.r);
        away += w * (1.0 - asked);
        fresh += w * kept.a;
        w *= asked;
        sum += w * kept.rb;
        weight += w;
    }
    if (weight < 0.05) return vec4(0.0, 0.0, step(0.5, away), fresh / max(away + weight, 1e-6));
    return vec4(shadeSeen(vec4(sum.x / weight)).x, sum.y / weight * 255.0, 0.0, fresh / (away + weight));
}

void main() {
    ivec2 size = textureSize(Sampler1, 0), cell = ivec2(gl_FragCoord.xy), px = min(cell * 2, size - 1);
    vec4 seen = vec4(1.0);
    vec3 p = vec3(0.0), n = vec3(0.0);
    bool eye = BallCount.y > 0.5, one = BallCount.z > 0.5;
    float far0 = 0.0;
    vec4 was = vec4(0.0);
    if (!eye) {
        float depth = pallScene(texelFetch(Sampler1, px, 0).r);
        if (depth >= 1e8 || pallHand(depth)) {
            fragColor = seen;
            return;
        }
        far0 = depth;
        p = sceneAt(Sampler1, InvViewProj, PallForward, px, size);
        if (one) was = past(p, size);
        ivec2 square = cell >> 3;
        // carried before the face is asked for: far off that alone reads the distance dozens of times. Never twice running (alpha 0: carried): in a turn a place goes from square to square,
        // and at eight texels a frame it came to each as that one rested, without a new ray as long as the turn went on
        if ((BallRest.x > 1.5 || BallRest.x > 0.5 && ((square.x + square.y + int(BallRest.y)) & 1) == 0 && was.w > 0.5) && (was.y > 3.5 || was.z > 0.5)) {
            fragColor = vec4(shadeKept(vec4(was.x)).x * (1.0 - was.z), shadeNear(far0), floor(was.y + 0.5) / 255.0, 0.0);
            return;
        }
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
    if (balls == 2 && !eye) rays = 2;
    if (balls > 2 && !eye) rays = 1;
    int turn = ballTurn(cell), now = ballFirst(turn) + int(BallCount.w);
    // what is left of the pulse goes round among neighbouring groups of sixteen, so that no larger patch has it; not before a mean is long enough to hold it, or the groups show as dots
    if (was.y > 5.5) now += (cell.x >> 2) + 2 * (cell.y >> 2);
    now &= 3;
    // The one ray asked, chosen before the loop: a card runs neighbours in step, and each has a number of its own here. A loop over all four that skipped three had them wait for each other through
    // four rays in turn, near the price of asking all
    int first = 0, end = rays;
    if (one) first = now;
    // the eye's picture has a texel for each of the 64
    if (eye) first = (cell.x >> 2) + 2 * (cell.y >> 2);
    if (one || eye) end = first + 1;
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
        for (int k = first; k < end; k++) {
            vec3 q = ballPlace(turn, k, float(rays), b, BallUnder[i], p) - p;
            float far = length(q);
            sum += ballRay(p, q / far, far - b.w, fract(0.618034 * float(turn + 16 * k) + 0.5));
        }
        if (one || eye) seen[i] = sum;
        else seen[i] = sum / float(rays);
        // what the eye sees is read as it is
        if (!eye) seen[i] = shadeKept(vec4(seen[i])).x;
    }
    if (one) {
        float frames = 1.0;
        if (seen.r > 0.0) {
            frames = min(floor(was.y + 0.5) + 1.0, max(BallCount.z - 1.0, 1.0));
            seen.r = shadeKept(vec4(mix(was.x, shadeSeen(vec4(seen.r)).x, 1.0 / frames))).x;
        }
        seen = vec4(seen.r, shadeNear(far0), frames / 255.0, 1.0);
    }
    fragColor = seen;
}
