#version 150

#moj_import <incoming:pall.glsl>
#moj_import <incoming:scene.glsl>
#moj_import <incoming:heat.glsl>

// Conventional ball/jet direct-light visibility (client/fx/layer/HeatPass), half-resolution: sample t is frame pixel 2t.
// Shadow rays traverse the block window (heatShadows); fullscreen light pass (fx_heat) chooses a sample with
// nearest world distance. Output: r ball codes (2 bits: 0, ¼, ¾, 1), g jet codes (1 bit), b sample world distance along
// view. Shadow rays dominate light-pass cost: half-resolution gives four times fewer rays, with shadow sharpness twice
// the frame pixel size.

// world distance behind pixel (SceneDepth)
uniform sampler2D Sampler1;

uniform mat4 InvViewProj;
uniform vec3 PallForward;
uniform vec3 PallOpenSky;
uniform vec4 PallFaceShade;
// unused; pixel angle, rad; light present (z > 0); unused
uniform vec4 HeatFrame;
// eye-local occluders (Solids, own texture unit, absent from JSON): eye-relative window lower corner (xyz), window present (w);
// texture position of that corner
uniform sampler3D HeatSolids;
uniform vec4 HeatSolidsAt;
uniform vec3 HeatSolidsWrap;

// Solids window, blocks; maximum shadow-ray cells (HeatPass.SHADOW_CELLS)
const vec3 SOLIDS_SIZE = vec3(192.0, 96.0, 192.0);
const int SHADOW_CELLS = 160;
// below this light (linear screen, below sRGB step near black), skip invisible shadow
const float SHADOW_SEEN = 3e-4;
// also skip below this share of total face illumination: eye contrast threshold ~1–2 % (Blackwell, JOSA 36, 1946; higher
// at night, so conservative threshold) (HeatPass.WEBER)
const float WEBER = 0.02;

out vec4 fragColor;

// Path p to q (eye-relative) clear of occluder blocks (HeatPass.blocked): 1 yes, 0 no. Window cells along
// segment in order (Amanatides, Woo 1987), outside-window part clear; world point's own cell is its face, not an
// occluder. No integer division/branching per step: modular window via texture repeat (cell-center sampling, no
// mipmaps), stepping axis via step at nearest face (GPU remainder by 192 and branching axis selection each
// step cost more than sampling itself)
float heatBlocked(vec3 p, vec3 q) {
    if (HeatSolidsAt.w < 0.5) return 1.0;
    vec3 a = p - HeatSolidsAt.xyz, d = q - p;
    float t0 = 0.0, t1 = 1.0;
    for (int k = 0; k < 3; k++) {
        if (abs(d[k]) < 1e-6) {
            if (a[k] < 0.0 || a[k] >= SOLIDS_SIZE[k]) return 1.0;
        } else {
            float ta = -a[k] / d[k], tb = (SOLIDS_SIZE[k] - a[k]) / d[k];
            t0 = max(t0, min(ta, tb));
            t1 = min(t1, max(ta, tb));
        }
    }
    if (t1 <= t0) return 1.0;
    vec3 cell = clamp(floor(a + d * t0), vec3(0.0), SOLIDS_SIZE - 1.0);
    vec3 dir = sign(d), inv = 1.0 / max(abs(d), vec3(1e-9));
    // path to next cell face per axis; stationary axis never steps
    vec3 next = mix(vec3(1e9), (cell + max(dir, 0.0) - a) * dir * inv, abs(dir));
    vec3 base = HeatSolidsWrap + 0.5, scale = 1.0 / SOLIDS_SIZE;
    bool own = t0 <= 0.0;
    for (int i = 0; i < SHADOW_CELLS; i++) {
        if (!own && textureLod(HeatSolids, (cell + base) * scale, 0.0).r > 0.5) return 0.0;
        own = false;
        float t = min(min(next.x, next.y), next.z);
        if (t >= t1) break;
        vec3 m = step(next, vec3(t));
        cell += m * dir;
        next += m * inv;
        if (any(lessThan(cell, vec3(0.0))) || any(greaterThanEqual(cell, SOLIDS_SIZE))) break;
    }
    return 1.0;
}

// Visible disk share of ball centered b, radius r, from from (HeatPass.ballSeen): near-ground occluder edge is almost
// horizontal; disk share above edge at height y is chord-width integral 2√(1 − y²); second-kind Gauss–Chebyshev
// quadrature along vertical diameter, nodes 0 and ±r·cos(π/4), weights ½ and ¼. Edge from below: visible center implies upper
// node visible, test lower; hidden center implies lower hidden, test upper (two rays, shares 0, ¼, ¾, 1). Ray ends
// at ball edge facing point (no occluders inside ball)
float heatBallSeen(vec3 from, vec3 b, float r) {
    vec3 v = b - from;
    float d = length(v);
    v /= max(d, 1e-3);
    float end = 1.0 - r / max(d, r);
    float mid = heatBlocked(from, from + (b - from) * end);
    // disk vertical: world up minus ray-aligned part (nearly vertical ray: any perpendicular)
    vec3 up = vec3(0.0, 1.0, 0.0) - v * v.y;
    if (dot(up, up) < 1e-4) up = vec3(1.0, 0.0, 0.0) - v * v.x;
    up = normalize(up) * (0.70710678 * r);
    if (mid > 0.5) return 0.75 + 0.25 * heatBlocked(from, from + (b - up - from) * end);
    return 0.25 * heatBlocked(from, from + (b + up - from) * end);
}

// Shadow-ray start: world point two pixel widths off face (at least 2 cm), making its cell air before face
vec3 heatLift(vec3 p, vec3 n, float pixel) {
    return p + n * max(0.02, 2.0 * pixel * length(p));
}

// Source direct-light visibility at p, normal n (pixel is pixel angle): shadow rays only for sources whose
// direct light is at least WEBER of total face illumination (prior is linear skylight on face plus unshadowed
// light from all sources); others get 1 (eye cannot resolve shadow below threshold)
void heatShadows(vec3 p, vec3 n, float prior, float pixel, out vec4 ballSeen, out vec4 jetSeen) {
    ballSeen = vec4(1.0);
    jetSeen = vec4(1.0);
    vec4 ballLum = vec4(0.0), jetLum = vec4(0.0);
    float total = prior;
    for (int i = 0; i < 4; i++) {
        vec3 direct;
        total += dot(heatBall(i, p, n, direct), LUMA);
        ballLum[i] = dot(direct, LUMA);
        vec3 target;
        vec3 jet = heatJet(i, p, n, target);
        total += dot(jet, LUMA);
        jetLum[i] = dot(jet, LUMA);
    }
    float seen = max(SHADOW_SEEN, WEBER * total);
    vec3 from = heatLift(p, n, pixel);
    for (int i = 0; i < 4; i++) {
        if (ballLum[i] > seen) ballSeen[i] = heatBallSeen(from, HeatLights[i].xyz, HeatLights[i].w);
        if (jetLum[i] > seen) {
            vec3 target;
            heatJet(i, p, n, target);
            jetSeen[i] = heatBlocked(from, target);
        }
    }
}

void main() {
    ivec2 size = textureSize(Sampler1, 0);
    ivec2 px = min(ivec2(gl_FragCoord.xy) * 2, size - 1);
    float depth = pallScene(texelFetch(Sampler1, px, 0).r);
    vec4 ballSeen = vec4(1.0), jetSeen = vec4(1.0);
    if (HeatFrame.z > 0.0 && depth < 1e8) {
        vec3 p = sceneAt(Sampler1, InvViewProj, PallForward, px, size);
        vec3 n = sceneNormal(Sampler1, InvViewProj, PallForward, px, size, p);
        vec3 open = PallOpenSky * faceShade(PallFaceShade, n);
        float prior = dot(vec3(pallLinear(open.r), pallLinear(open.g), pallLinear(open.b)), LUMA);
        heatShadows(p, n, prior, HeatFrame.y, ballSeen, jetSeen);
    }
    vec4 b = step(vec4(0.125), ballSeen) + step(vec4(0.5), ballSeen) + step(vec4(0.875), ballSeen);
    float balls = dot(b, vec4(1.0, 4.0, 16.0, 64.0)), jets = dot(step(vec4(0.5), jetSeen), vec4(1.0, 2.0, 4.0, 8.0));
    fragColor = vec4(balls, jets, depth, 1.0);
}
