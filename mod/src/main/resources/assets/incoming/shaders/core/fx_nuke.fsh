#version 150

#moj_import <incoming:pall.glsl>
#moj_import <incoming:nuke.glsl>
#moj_import <incoming:scene.glsl>
#moj_import <incoming:see.glsl>
#moj_import <incoming:ball_air.glsl>
#moj_import <incoming:ball_light.glsl>
#moj_import <incoming:ball_shown.glsl>

// Nuclear light on the frame (client/fx/layer/NukePass), ONE, SRC_ALPHA over it: fireballs (fx_nuke_ball), flames of a burning city on its
// surfaces, the balls' light on the world and in the eye, and the frame's one exposure under the flash. Blending can only attenuate: while a ball
// lights the world the pass reads the frame and writes the whole pixel. Here every pixel's light is worked out for itself: while a ball shines only where its half picture has no answer
// (fx_nuke_sort: edges, water, panes, the hand), and in the light meter's few places. The rest of the frame: fx_nuke_even.

// how much of each ball a point sees (BallShadow): half resolution over the frame; x: there is such a picture, y: how much the shadows are there, z: one ball
uniform vec4 BallShade;
#moj_import <incoming:ball_face.glsl>
#moj_import <incoming:nuke_frame.glsl>

uniform sampler2D Sampler5;
// the light meter's draw (BallMeter): pixels of the frame between two of its places; 0: the frame itself
uniform vec2 BallMeter;
// which half texels a pixel takes its light from (fx_nuke_sort), and 1: there is such a picture
uniform sampler2D Sampler7;
uniform float BallEven;

out vec4 fragColor;

// Shadows at full from the four nearest texels of the half picture that lie on this face: texel t is frame pixel 2t
vec4 ballShades(ivec2 full, ivec2 size, vec3 p, vec3 n) {
    if (BallShade.x < 0.5) return vec4(1.0);
    vec2 at = vec2(full) * 0.5, part = fract(at);
    ivec2 low = ivec2(floor(at)), last = textureSize(Sampler5, 0) - 1;
    // one ball: where all round here has one answer (fx_nuke_soft) the four would say the same
    vec4 one = texelFetch(Sampler5, min(low, last), 0);
    if (BallShade.z > 0.5 && one.a > 0.5) return shadeSeen(one.rrrr);
    vec4 sum = vec4(0.0), weight = vec4(0.0);
    float fine = 0.05 + 2e-3 * length(p);
    for (int i = 0; i < 4; i++) {
        ivec2 o = ivec2(i & 1, i >> 1), t = min(low + o, last);
        vec2 side = abs(1.0 - vec2(o) - part);
        vec3 q = sceneAt(Sampler1, InvViewProj, PallForward, t * 2, size) - p;
        float w = (side.x * side.y + 1e-3) * (1e-4 + clamp(2.0 - min(abs(dot(q, n)), 0.3 * length(q)) / fine, 0.0, 1.0));
        vec4 kept = texelFetch(Sampler5, t, 0), asked = w * shadeAsked(kept);
        sum += asked * kept;
        weight += asked;
    }
    return shadeSeen(sum / max(weight, vec4(1e-9)));
}

// The light meter: the balls' light that the land in this place of the frame gives back, in whites of a wall that faces them; below 0: no land here. Without the dust and
// the haze before it, which give back themselves what they take
float ballMetered(ivec2 full, vec3 p, vec3 n, vec3 added) {
    float whole = 0.0;
    for (int i = 0; i < 4; i++) {
        float r2 = PallBalls[i].w * PallBalls[i].w, d2 = dot(PallBalls[i].xyz, PallBalls[i].xyz);
        if (r2 > 0.0) whole += dot(PallBallLight[i].rgb, PALL_LUMA) * nukeBallFalloff(d2, r2) * exp(-PallBallLight[i].w * sqrt(d2));
    }
    vec3 lin = pallLinear3(texelFetch(Sampler9, full, 0).rgb);
    added.r *= ballGold(lin);
    vec3 back = min(lin / max(ballBase(lin, faceOpen(p, n), BallShade.x * BallShade.y), vec3(1e-4)), vec3(1.0)) * added;
    return min(dot(back, PALL_LUMA) / max(whole, 1e-6), 100.0);
}

void main() {
    ivec2 size = textureSize(Sampler1, 0), full = ivec2(gl_FragCoord.xy);
    bool meter = BallMeter.x > 0.0;
    if (meter) {
        full = ivec2(gl_FragCoord.xy * BallMeter);
        fragColor = vec4(-1.0);
    }
    if (!meter && BallEven > 0.5 && texelFetch(Sampler7, full >> 1, 0).r > 0.0) discard;
    vec4 point = InvViewProj * vec4((vec2(full) + 0.5) / vec2(size) * 2.0 - 1.0, 1.0, 1.0);
    vec3 dir = normalize(point.xyz / point.w);
    vec2 behindPixel = texelFetch(Sampler1, clamp(full, ivec2(0), size - 1), 0).rg;
    float depth = pallScene(behindPixel.r), across = max(dot(dir, PallForward), 1e-3);
    // The first-person hand under Iris (pallHand) is left as vanilla draws it, after the layer; a ball still lights it as it lights the world
    // around: a dark hand in a world the flash made bright looked cut out of another scene.
    bool hand = pallHand(depth), balls = PallBalls[0].w > 0.0;
    vec4 laid = texelFetch(Sampler0, full, 0);
    if (hand) laid = vec4(0.0, 0.0, 0.0, 1.0);
    float behind = laid.a, dist = depth / across;
    if (!hand) laid.rgb += laid.a * nukeFires(full, size, dir, depth, dist);
    // a ball brightens the world: the whole pixel is written, the ball over the lit world
    vec3 ballLit = vec3(0.0);
    bool whole = false;
    if (balls && depth < 1e8 && laid.a > 0.005) {
        vec3 p = dir * dist, n = sceneNormal(Sampler1, InvViewProj, PallForward, full, size, p);
        float seen = faceSeen(p);
        // Iris compresses hand depth: sample skylight at the eye, independently of torch/held-item light.
        vec3 air = p - 0.5 * dir;
        if (hand) {
            seen = 1.0;
            air = vec3(0.0);
        }
        // far land in the haze: the haze shows itself instead of what it takes
        if (meter) seen = 1.0;
        // OpenAir carries raw skylight separately from lamps; torches cannot admit ball light through rock
        vec4 shades = vec4(1.0);
        if (hand) shades = ballEye();
        else shades = ballShades(full, size, p, n);
        vec3 added = ballLight(p, n, shades, flashOpening(nukeOpen(air)), BallShade.x * BallShade.y) * seen;
        if (meter) {
            if (!hand) fragColor = vec4(ballMetered(full, p, n, added));
            return;
        }
        if (dot(added, PALL_LUMA) > 1e-6) {
            ballLit = ballLitWorld(full, faceOpen(hand ? vec3(0.0) : p, n), added);
            whole = true;
        }
        // water: its shadow is its own surface's (fx_nuke_shadow), and the ball stands in it
        if (FxSee > 0.5 && !hand) {
            vec4 level = sceneLevel(Sampler1, InvViewProj, PallForward, full, size);
            if (level.w > 0.5) {
                if (!whole) ballLit = ballLitWorld(full, faceOpen(p, n), vec3(0.0));
                whole = true;
                vec3 lit = pallWashWhite(pallLinear3(ballLit) + ballGlitter(level.xyz, shades, flashOpening(nukeOpen(level.xyz + vec3(0.0, 0.1, 0.0))), BallShade.x * BallShade.y) * seen);
                ballLit = min(vec3(pallDisplay(lit.r), pallDisplay(lit.g), pallDisplay(lit.b)), vec3(1.0));
            }
        }
    }
    if (meter) return;
    if (hand) {
        fragColor = vec4(0.0, 0.0, 0.0, 1.0);
        if (whole) fragColor = vec4(ballLit, 0.0);
        return;
    }
    fragColor = nukeFrame(full, dir, across, behindPixel, laid, whole, ballLit, behind, dist);
}
