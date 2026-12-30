#version 150

#moj_import <incoming:pall.glsl>
#moj_import <incoming:nuke.glsl>
#moj_import <incoming:scene.glsl>
#moj_import <incoming:see.glsl>
#moj_import <incoming:ball_light.glsl>

// Nuclear light on the frame (client/fx/layer/NukePass), ONE, SRC_ALPHA over it: fireballs (fx_nuke_ball), flames of a burning city on its
// surfaces, the balls' light on the world and in the eye, and the frame's one exposure under the flash. Blending can only attenuate: while a ball
// lights the world the pass takes a copy of the frame and writes the whole pixel.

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
// air haze and the frame's fog: extinction, fog start and end, shape
uniform vec4 Haze;
// how much of each ball a point sees (BallShadow): half resolution over the frame, and what the eye itself sees, 8 by 8; x: there is such a picture
uniform sampler2D Sampler5;
uniform sampler2D Sampler6;
uniform vec4 BallShade;
// the light meter's draw (BallMeter): pixels of the frame between two of its places; 0: the frame itself
uniform vec2 BallMeter;
// light of the open sky on a white block, on screen, and Minecraft's shade of the faces
uniform vec3 PallOpenSky;
uniform vec4 PallFaceShade;
// Minecraft's light map of this frame: block light across, skylight up
uniform sampler2D Sampler2;
// The frame's one exposure under a nuclear flash (NukeLight): x, daylight multiplier (linear) for all the vanilla frame drew; y, share of the sky's
// daylight for the eye's veil (0: no veil); z, strength of the amber sky dome (NukeSky), whose light is the ball's and keeps its own exposure
uniform vec4 PallFlash;
// direction to the brightest detonation
uniform vec3 PallAmber;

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

// Minecraft's own light on a white block's face at p, normal n, on screen: its light map at the sky and block light of the air before the face, smoothed over the four
// nearest cells that are air, as the game smooths it. Past the window round the eye the open sky's
vec3 faceLight(vec3 p, vec3 n) {
    vec3 q = p - PallOpenAt.xyz + 0.45 * n, a = abs(n), u = vec3(1.0, 0.0, 0.0), v = vec3(0.0, 0.0, 1.0);
    if (PallOpenAt.w < 0.5 || any(lessThan(q, vec3(1.0))) || any(greaterThan(q, PALL_OPEN_SIZE - 1.0))) return PallOpenSky;
    if (a.x > max(a.y, a.z)) u = vec3(0.0, 1.0, 0.0);
    if (a.z > max(a.x, a.y)) v = vec3(0.0, 1.0, 0.0);
    vec3 low = q - 0.5 * (u + v);
    vec2 part = fract(vec2(dot(low, u), dot(low, v))), sum = vec2(0.0);
    float weight = 0.0;
    for (int i = 0; i < 4; i++) {
        vec2 o = vec2(float(i & 1), float(i >> 1)), side = abs(1.0 - o - part);
        vec4 cell = texelFetch(PallOpen, (ivec3(floor(low + o.x * u + o.y * v)) + ivec3(PallOpenWrap)) % ivec3(PALL_OPEN_SIZE), 0);
        // rubble before a wall still drawn: the wall's light was that of the air there (OpenAir.late, under 255)
        vec2 t = vec2(max(cell.r, cell.a * step(cell.a, 0.998)), cell.g);
        // a cell in a wall holds no light and says nothing of the room
        float w = side.x * side.y * step(0.03, max(t.r, t.g)) + 1e-5;
        sum += w * t;
        weight += w;
    }
    return textureLod(Sampler2, (sum.yx / weight * 15.0 + 0.5) / 16.0, 0.0).rgb;
}

// Light a white block's face at p would show in the pixel, on screen, so that world / it is the block's colour
vec3 blockLight(vec3 p, vec3 n, vec3 world) {
    // what the pixel's own light was, so that the ball lights the block's colour: planks of a dim room by the open sky's light were almost black, and the light through a
    // window lay on them as a dull stain. Without shadows it stays so: there the room's dimness itself holds the ball's light back
    vec3 under = mix(PallOpenSky, max(faceLight(p, n), vec3(0.1)), BallShade.x * BallShade.y), open = under * faceShade(PallFaceShade, n);
    // brighter than that light allows (a shader pack's room, a lamp in the hand): the colour's hue is kept, not turned white
    vec3 over = world / max(open, vec3(1e-3));
    return open * mix(1.0, max(max(max(over.r, over.g), over.b), 1.0), BallShade.x * BallShade.y);
}

// World pixel at full (p from the eye) in the fireball light added on normal n, display share kept under the pall shadow: per channel relit,
// to the screen by ballShown, or by the film curve of the shader pack that drew it (packLit)
vec3 ballLitWorld(ivec2 full, vec3 p, vec3 n, float kept, vec3 added) {
    vec3 world = texelFetch(Sampler9, full, 0).rgb;
    // a see-through surface in front of the lit world: its own light X stays, the world behind it W = (frame − X) / T is
    // relit and seen through it (see.glsl)
    vec4 glass = vec4(0.0, 0.0, 0.0, 1.0);
    if (FxSee > 0.5 && seeBehind(pallScene(texelFetch(Sampler1, full, 0).r), pallScene(texelFetch(Sampler1, full, 0).g))) {
        glass = texelFetch(FxGlass, full, 0);
        world = clamp((world - glass.rgb) / max(glass.a, 1.0 / 255.0), 0.0, 1.0);
    }
    vec3 open = blockLight(p, n, world);
    // the world's own (daylight) light at the frame's one exposure; the ball's added light already is (§4.1)
    kept = pallDisplay(pallLinear(kept) * PallFlash.x);
    added.r *= ballGold(pallLinear3(world));
    vec3 lin = pallLinear3(world), own = lin * pallLinear(kept);
    vec3 lit = ballShown(vec3(relit(world.r, kept, open.r, added.r), relit(world.g, kept, open.g, added.g), relit(world.b, kept, open.b, added.b)), own);
    if (BallFilm.x > 0.0) {
        vec3 block = min(lin / max(pallLinear3(open), vec3(1e-4)), vec3(1.0));
        lit = mix(lit, vec3(packLit(own.r, block.r, added.r), packLit(own.g, block.g, added.g), packLit(own.b, block.b, added.b)), BallFilm.x);
    }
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
    vec4 sees = mix(vec4(flashOpening(nukeOpen(vec3(0.0)))), ballEye(), BallShade.x * BallShade.y);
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


// The light meter: the balls' light that the land in this place of the frame gives back, in whites of a wall that faces them; below 0: no land here. Without the dust and
// the haze before it, which give back themselves what they take
float ballMetered(ivec2 full, vec3 p, vec3 n, vec3 added) {
    float whole = 0.0;
    for (int i = 0; i < 4; i++) {
        float r2 = PallBalls[i].w * PallBalls[i].w, d2 = dot(PallBalls[i].xyz, PallBalls[i].xyz);
        if (r2 > 0.0) whole += dot(PallBallLight[i].rgb, PALL_LUMA) * nukeBallFalloff(d2, r2) * exp(-PallBallLight[i].w * sqrt(d2));
    }
    vec3 world = texelFetch(Sampler9, full, 0).rgb, open = blockLight(p, n, world);
    added.r *= ballGold(pallLinear3(world));
    vec3 back = vec3(relit(world.r, 0.0, open.r, added.r), relit(world.g, 0.0, open.g, added.g), relit(world.b, 0.0, open.b, added.b));
    return min(dot(back, PALL_LUMA) / max(whole, 1e-6), 100.0);
}

void main() {
    ivec2 size = textureSize(Sampler1, 0), full = ivec2(gl_FragCoord.xy);
    bool meter = BallMeter.x > 0.0;
    if (meter) {
        full = ivec2(gl_FragCoord.xy * BallMeter);
        fragColor = vec4(-1.0);
    }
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
    if (!hand && (PallFire0[0].x > 0.0 || PallFire1[0].x > 0.0)) {
        vec4 next = InvViewProj * vec4((vec2(full) + vec2(0.5, 1.5)) / vec2(size) * 2.0 - 1.0, 1.0, 1.0);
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
        if (far0 > 0.0) laid.rgb += flames(Sampler3, PallFireAt0, PallFire0, dir * far0, far0, pixel * far0) * laid.a;
        if (far1 > 0.0) laid.rgb += flames(Sampler4, PallFireAt1, PallFire1, dir * far1, far1, pixel * far1) * laid.a;
    }
    // a ball brightens the world: the whole pixel is written, the ball over the lit world
    vec3 ballLit = vec3(0.0);
    bool whole = false;
    if (balls && depth < 1e8 && laid.a > 0.005) {
        vec3 p = dir * dist, n = sceneNormal(Sampler1, InvViewProj, PallForward, full, size, p);
        // the light falls on the world's own surface; the haze and Minecraft's fog before it hide it as they hide the surface
        float fd = length(p);
        if (Haze.w > 0.5) fd = max(length(p.xz), abs(p.y));
        float seen = exp(-Haze.x * length(p)) * (1.0 - smoothstep(Haze.y, Haze.z, fd));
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
            ballLit = ballLitWorld(full, hand ? vec3(0.0) : p, n, 1.0, added);
            whole = true;
        }
        // water: its shadow is its own surface's (fx_nuke_shadow), and the ball stands in it
        if (FxSee > 0.5 && !hand) {
            vec4 level = sceneLevel(Sampler1, InvViewProj, PallForward, full, size);
            if (level.w > 0.5) {
                if (!whole) ballLit = ballLitWorld(full, p, n, 1.0, vec3(0.0));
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
    if (PallFlash.y > 0.0 && balls) {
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
    fragColor = laid;
}
