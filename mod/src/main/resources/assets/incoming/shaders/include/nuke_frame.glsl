// The frame in the nuclear light, shared by the two programs that write it: fx_nuke_even, where the balls' light is taken from its half picture, and fx_nuke, which works it out itself
// (client/fx/layer/NukePass). After pall.glsl, nuke.glsl, scene.glsl, see.glsl, ball_air.glsl, ball_shown.glsl and the program's own BallShade.

// balls before the world: light, transmittance
uniform sampler2D Sampler0;
// world distance behind the pixel, of the nearest see-through surface in green (SceneDepth); light and transmittance of that surface
uniform sampler2D Sampler1;
uniform sampler2D FxGlass;
uniform float FxSee;
// fire maps of two storms (pall.glsl); the frame
uniform sampler2D Sampler3;
uniform sampler2D Sampler4;
uniform sampler2D Sampler9;
uniform mat4 InvViewProj;
uniform vec3 PallForward;
uniform mat4 NukeAt;
uniform mat4 NukeLook;
uniform mat4 PallFire0;
uniform mat4 PallFire1;
// ground zeros of the storms from the eye
uniform vec3 PallFireAt0;
uniform vec3 PallFireAt1;
// what the eye itself sees of each ball, 8 by 8 (BallShadow)
uniform sampler2D Sampler6;
// The frame's one exposure under a nuclear flash (NukeLight): x, daylight multiplier (linear) for all the vanilla frame drew; y, share of the sky's
// daylight for the eye's veil (0: no veil); z, strength of the amber sky dome (NukeSky), whose light is the ball's and keeps its own exposure
uniform vec4 PallFlash;
// direction to the brightest detonation
uniform vec3 PallAmber;

// What the eye itself sees of the balls: for the hand and the veil in the eye. The coarsest level of a small picture, the mean of all its rays
vec4 ballEye() {
    if (BallShade.x < 0.5) return vec4(1.0);
    return texelFetch(Sampler6, ivec2(0), 3);
}

// Burning-city surface flame at eye-relative p, dist to it, pixel width there (blocks): where burning, noise patches (houses, yards) at map-cell
// strength, flickering; a subpixel one takes the mean patch share (no distant shimmer). Absent closer than FLAME_NEAR (F[2].w), fades in to 1.5 times it:
// nearer it looks like paint on blocks, where real vanilla fire burns. Also uniform fire glow on the surroundings (a burning city is orange at night).
vec3 flames(sampler2D map, vec3 at, mat4 F, vec3 p, float dist, float pixel) {
    // absent this near (near below)
    if (F[0].x <= 0.0 || dist <= F[2].w) return vec3(0.0);
    float h = p.y - at.y;
    // world distance includes clouds: they do not burn
    if (h < -80.0 || h > 200.0 || p.y > F[3].w - 6.0) return vec3(0.0);
    vec2 uv = fireUv(at, F, p.xz);
    float r = textureLod(map, uv, 0.0).r, around = textureLod(map, uv, 2.5).r;
    if (r + around <= 1e-3) return vec3(0.0);
    vec2 rel = p.xz - at.xz;
    float t = F[2].z;
    float spots = smoothstep(0.52, 0.72, nukeNoise(vec3(rel.x / 9.0, p.y / 11.0, rel.y / 9.0)));
    spots = mix(spots, 0.3, smoothstep(4.0, 16.0, pixel));
    float flicker = 0.55 + 0.9 * nukeNoise(vec3(rel.x / 3.0, t * 3.2, rel.y / 3.0));
    float near = smoothstep(F[2].w, 1.5 * F[2].w, dist);
    float e = F[2].x * min(r, 1.5) * spots * flicker;
    vec3 hot = mix(F[3].rgb, vec3(1.0, 0.72, 0.36), clamp(e - 0.6, 0.0, 0.5));
    return near * (hot * e + F[3].rgb * (0.12 * F[1].w * around));
}

// Flames of the burning cities on what stands behind the pixel: the world depth away along the gaze, dist along the ray
vec3 nukeFires(ivec2 full, ivec2 size, vec3 dir, float depth, float dist) {
    if (PallFire0[0].x <= 0.0 && PallFire1[0].x <= 0.0) return vec3(0.0);
    vec4 next = InvViewProj * vec4((vec2(full) + vec2(0.5, 1.5)) / vec2(size) * 2.0 - 1.0, 1.0, 1.0);
    vec3 fires = vec3(0.0);
    float pixel = length(normalize(next.xyz / next.w) - dir), far0 = dist, far1 = dist;
    // no world behind the pixel (past the render distance and the LODs): a burning city is seen as lights on the ground's level
    if (depth >= 1e8) {
        far0 = -1.0;
        far1 = -1.0;
        if (dir.y < -1e-4) {
            far0 = PallFireAt0.y / dir.y;
            far1 = PallFireAt1.y / dir.y;
        }
    }
    if (far0 > 0.0) fires += flames(Sampler3, PallFireAt0, PallFire0, dir * far0, far0, pixel * far0);
    if (far1 > 0.0) fires += flames(Sampler4, PallFireAt1, PallFire1, dir * far1, far1, pixel * far1);
    return fires;
}

// World pixel at full in the fireball light added, open what Minecraft lights a white block's face there with, both linear: per channel relit,
// to the screen by ballShown, or by the film curve of the shader pack that drew it (packLit)
vec3 ballLitWorld(ivec2 full, vec3 open, vec3 added) {
    vec3 world = texelFetch(Sampler9, full, 0).rgb;
    // a see-through surface in front of the lit world: its own light X stays, the world behind it W = (frame − X) / T is
    // relit and seen through it (see.glsl)
    vec4 glass = vec4(0.0, 0.0, 0.0, 1.0);
    if (FxSee > 0.5) {
        vec2 there = texelFetch(Sampler1, full, 0).rg;
        if (seeBehind(pallScene(there.r), pallScene(there.g))) {
            glass = texelFetch(FxGlass, full, 0);
            world = clamp((world - glass.rgb) / max(glass.a, 1.0 / 255.0), 0.0, 1.0);
        }
    }
    vec3 lin = pallLinear3(world);
    open = ballBase(lin, open, BallShade.x * BallShade.y);
    // the world's own (daylight) light at the frame's one exposure; the ball's added light already is (§4.1)
    added.r *= ballGold(lin);
    vec3 own = lin * PallFlash.x, block = min(lin / max(open, vec3(1e-4)), vec3(1.0));
    vec3 lit = ballShown(own + block * added, own);
    if (BallFilm.x > 0.0) lit = mix(lit, vec3(packLit(own.r, block.r, added.r), packLit(own.g, block.g, added.g), packLit(own.b, block.b, added.b)), BallFilm.x);
    vec3 shown = vec3(pallDisplay(lit.r), pallDisplay(lit.g), pallDisplay(lit.b));
    // the pane's own light at the frame's flash exposure too, as on the unlit path (where the whole destination takes it)
    return glass.rgb * pallDisplay(PallFlash.x) + glass.a * shown;
}

// The amber dome's light in this direction (NukeRenderer.drawSkyGlow, same colour and falloff toward the burst), screen
// values: alpha × colour as it was blended over the sky
vec3 flashAmber(vec3 dir) {
    float toward = max(dot(dir, PallAmber), 0.0);
    return vec3(1.0, 0.55, 0.22) * (PallFlash.z * (0.2 + 0.5 * toward * toward * toward));
}

// The eye's veiling glare from each ball (DESIGN fireball-light §4.3), linear on white: Stiles–Holladay L = 10·E/θ² (θ in
// degrees) over a white wall E/π, i.e. 31.4·F/θ² with F the ball's light at the eye at the frame's exposure; steeper beyond
// 30°. FLASH_VEIL scales it, FLASH_VEIL_PEAK keeps it under the ball's on-screen brightness (its pattern stays readable);
// presentation, tuned to the reference films (DESIGN fireball-light §8: the ring at 2 ball radii 1.3–2 times the sky beside
// it, Plumbbob Priscilla 1.4–1.75, and at most half the ball, Trinity 0.15–0.33).
const float FLASH_VEIL = 0.35;
const float FLASH_VEIL_PEAK = 0.4;
// presentation: share of the veil over what stands close before the eye; it grows to whole at the ball's own distance, as lit air would. Whole over a tree trunk ten
// blocks away it stood before the trunk as a disc of light
const float FLASH_VEIL_NEAR = 0.2;
// A ball behind a hill, a house or the roof of a shelter sends the eye nothing. dist: how far the world behind the pixel is
vec3 flashVeil(vec3 dir, float behind, float dist) {
    vec3 veil = vec3(0.0);
    float traced = BallShade.x * BallShade.y;
    vec4 sees = ballEye();
    if (traced < 1.0) sees = mix(vec4(flashOpening(nukeOpen(vec3(0.0)))), sees, traced);
    for (int i = 0; i < 4; i++) {
        vec4 b = PallBalls[i];
        if (b.w <= 0.0) continue;
        float d2 = dot(b.xyz, b.xyz), d = sqrt(d2);
        float theta = degrees(acos(clamp(dot(dir, b.xyz / d), -1.0, 1.0)));
        float th = max(theta, degrees(atan(b.w / d)));
        // in the eye, so over mist and smoke too; not over the ball (as FxBloom: no glow on the glowing body). Its
        // edge is torn (ballBoiling) on both sides of its law, so there what the picture lets through says it, and past the
        // farthest tear everything takes the veil. A third let through is enough: with less, thin mist stood as a dark ring. The
        // engine's own fire in the ball takes none: a veil on the rim round it made two flat discs of the ball
        float disc = degrees(atan(b.w / d));
        // over what stands before the ball the core has no rim either: its flat disc lay on the road below the ball
        float near = smoothstep(0.0, 0.9, dist / d);
        float k = FLASH_VEIL * 31.4 / mix(theta * theta + disc * disc, th * th, near) * min(1.0, 30.0 / th) * max(min(behind * 3.0, 1.0), smoothstep(disc * 1.15, disc * 1.3, theta));
        k *= mix(FLASH_VEIL_NEAR, 1.0, near);
        veil += PallBallLight[i].rgb * (sees[i] * b.w * b.w / max(d2, b.w * b.w)) * k;
    }
    return veil * ballHeld(max(max(veil.r, veil.g), veil.b), FLASH_VEIL_PEAK);
}

// The pixel as it is laid, ONE, SRC_ALPHA over the frame: laid is the balls and flames before the world, ballLit the world in the balls' light where whole says it is lit;
// behind: what of the world the balls let through, dist: how far it is
vec4 nukeFrame(ivec2 full, vec3 dir, float across, vec2 behindPixel, vec4 laid, bool whole, vec3 ballLit, float behind, float dist) {
    float depth = pallScene(behindPixel.r);
    // a see-through surface before the world: a ball behind it, and the flames, are seen through it (see.glsl)
    if (FxSee > 0.5) {
        float pane = pallScene(behindPixel.g);
        if (seeBehind(depth, pane)) {
            vec4 g = texelFetch(FxGlass, full, 0), front = vec4(0.0, 0.0, 0.0, 1.0);
            if (nukeThrough(NukeAt, NukeLook, dir, pane / across, false) < 0.999) front = laid;
            laid.rgb = vec3(seeMediumLight(laid.r, laid.a, front.r, front.a, g.r, g.a),
                    seeMediumLight(laid.g, laid.a, front.g, front.a, g.g, g.a), seeMediumLight(laid.b, laid.a, front.b, front.a, g.b, g.a));
        }
    }
    if (whole) laid = vec4(laid.rgb + laid.a * ballLit, 0.0);
    else {
        // the vanilla frame at the flash exposure; the amber dome over the sky is ball light, so only the sky under it dims
        float shown = pallDisplay(PallFlash.x), held = laid.a;
        laid.a *= shown;
        if (depth >= 1e8 && PallFlash.z > 0.004) laid.rgb += held * (1.0 - shown) * flashAmber(dir);
    }
    if (PallFlash.y > 0.0 && PallBalls[0].w > 0.0) {
        vec3 veil = flashVeil(dir, behind, dist) * PallFlash.y;
        if (dot(veil, PALL_LUMA) > 1e-4) {
            vec3 now = laid.rgb;
            // a lit pixel has the frame in it already
            if (laid.a > 0.0) now += laid.a * texelFetch(Sampler9, full, 0).rgb;
            laid = vec4(pallDisplay(pallLinear(now.r) + veil.r), pallDisplay(pallLinear(now.g) + veil.g), pallDisplay(pallLinear(now.b) + veil.b), 0.0);
            // half a screen step of noise: the wide veil's 8-bit steps would show as rings over a dark frame
            laid.rgb += (fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453) - 0.5) / 255.0;
        }
    }
    return laid;
}
