#version 150

#moj_import <incoming:pall.glsl>
#moj_import <incoming:nuke.glsl>
#moj_import <incoming:see.glsl>
#moj_import <incoming:matter_front.glsl>
#moj_import <incoming:rings.glsl>

// Condensation rings and domes of the frame's nuclear bursts (client/fx/layer/RingPass), ONE, SRC_ALPHA over the frame after the matter engine. A sheet is
// met by the ray twice, before and behind the axis of its burst, and each meeting is laid into the engine's picture at its own distance: the frame there is
// F = M + V·B, light and transmittance of the matter before the ring and what stands behind it, so with the ring's L and T it becomes M + V·(L + T·B) = F·T + M·(1 − T) + V·L.

// table of the mist (rings.glsl); world distance behind the pixel, of the nearest see-through surface in green; noise: tears and sway
uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform sampler2D Sampler2;
// the frame's balls and their picture's transmittance (NukePass)
uniform sampler2D Sampler3;
uniform sampler2D FxGlass;
uniform float FxSee;
uniform sampler3D MatterFront;
uniform sampler2D MatterSeen;
uniform sampler2D MatterOthers;
uniform float MatterFrontOn;
uniform float RingRows;
uniform mat4 InvViewProj;
uniform vec3 PallForward;
uniform float NukeOn;
uniform mat4 NukeAt;
uniform mat4 NukeLook;
uniform mat4 NukeGlow;
// exposure of the frame and of a glowing body in it
uniform vec2 NukeExposure;
// ball or cap of each detonation from the eye, and its radius; its light on a white wall at its surface, exposure not in it, and how bright the picture shows its fire
uniform mat4 RingBall;
uniform mat4 RingLight;
uniform vec4 PallAir;
uniform vec3 PallAirSky;
uniform vec4 PallAirFog;
uniform vec4 PallFlash;
uniform vec3 PallAmber;
uniform vec3 PallSun;
uniform vec3 PallSunLight;
uniform vec3 PallSkyLight;

out vec4 fragColor;

vec2 ringNode(int row, float share) {
    ivec2 size = textureSize(Sampler0, 0);
    float x = float(RINGS_HEAD) + 0.5 + share * float(size.x - RINGS_HEAD - 1);
    return textureLod(Sampler0, vec2(x / float(size.x), (float(row) + 0.5) / float(size.y)), 0.0).rg;
}

// Light of the mist at distance t from the sun and from the ball or the glowing cap it stands round
vec3 ringLight(int column, vec3 dir, float t) {
    // presentation: the sun as in a mist of many scatterings with bright land under it (.9 for the quarter of one): with one alone the rings, white by day in life, are hardly seen at noon
    vec3 l = PallSunLight * (0.9 * hg(PALL_MIST_G, dot(dir, PallSun)));
    // toward the sun too no brighter than a white wall in it
    float day = dot(PallSunLight + PallSkyLight, PALL_LUMA), most = max(max(l.r, l.g), max(l.b, 1e-6));
    l *= ringUnder(most, RINGS_UNDER * day) / most;
    float radius = RingBall[column].w;
    if (radius > 0.0) {
        vec3 to = RingBall[column].xyz - dir * t, light = RingLight[column].rgb;
        float d = max(length(to), 1e-3), s = min(radius / d, 1.0);
        // The light falls as it does with distance, and what the picture shows of it is held under the fire as the picture shows that at this second (RingLight.w, NukeRings.shown):
        // mist has no light of its own, so it dims and reddens with the fire. It is drawn toward white-gold the more the whiter the fire is, as rims beside a hot ball are in life
        vec3 ball = light * (3.0 * NukeExposure.x * nukeBallShare(radius, d) * 0.25 * hgDisc(PALL_MIST_G, dot(dir, to / d), sqrt(1.0 - s * s)));
        float key = max(max(max(ball.r, ball.g), ball.b), 1e-6), fire = RingLight[column].w;
        vec3 hue = ball / key;
        l += mix(hue, 0.65 * sqrt(hue) + 0.35, smoothstep(0.15, 0.7, fire)) * ringUnder(nukeFilm(key), RINGS_UNDER * fire);
    }
    return l;
}

// The frame with mist of depth tau at distance t laid over it: seen, its light and transmittance so far; glow, linear, what it adds to the open sky
vec4 ringLaid(vec4 seen, inout vec3 glow, int ball, vec3 dir, float t, float tau, vec3 behind, vec2 uv, float end, float pixel, float pane) {
    if (NukeOn > 0.5) {
        for (int i = 0; i < 4; i++) {
            vec2 b = nukeBall(NukeAt[i], dir, pixel);
            float stands = b.y * NukeLook[i].x;
            // a ball hides what is behind it; one thousands of whites bright blinds through the mist before it too
            if (stands > 0.0) {
                float hides = 1.0;
                if (t < b.x) hides = 1.0 - 1.0 / nukeBallBlinds(dot(NukeGlow[i].rgb, PALL_LUMA));
                tau *= 1.0 - stands * hides;
            }
        }
    }
    if (tau < 2e-4) return seen;
    float tr = exp(-tau), cover = 1.0 - tr, air = pallAir(PallAir, t, dir.y), open = float(end > 1e8);
    vec4 matter = vec4(0.0, 0.0, 0.0, 1.0);
    if (NukeOn > 0.5) {
        vec4 frame = texelFetch(Sampler3, ivec2(gl_FragCoord.xy), 0);
        if (pallValid(frame)) matter = frame;
    }
    open *= matter.a;
    if (MatterFrontOn > 0.0) {
        vec4 front = matterFrontSeen(MatterFront, MatterSeen, MatterOthers, vec4(matter.rgb, 0.0), uv, t, min(end, 15600.0));
        open *= mix(1.0, clamp(texelFetch(MatterSeen, ivec2(uv * vec2(textureSize(MatterSeen, 0))), 0).a / max(front.a, 1e-3), 0.0, 1.0), MatterFrontOn);
        matter = vec4(front.rgb * MatterFrontOn, mix(1.0, front.a, MatterFrontOn));
    } else {
        matter = vec4(0.0, 0.0, 0.0, 1.0);
    }
    // Mist scatters all it takes: of a sky as bright on every side as behind it it gives back what it took. So before the open sky it takes nothing away, whoever painted that
    // sky (the flash, a shader pack), and the sun and the ball come on top; what it hides of a cloud or the land it covers with the sky's own light
    vec3 own = PALL_MIST_W * ringLight(ball, dir, t), far = pallAirLightOf(dir, PallAirSky, PallAirFog);
    vec3 hides = pallShown((own + PALL_MIST_W * max(0.5 * PallSkyLight, behind)) * (cover * air), cover * air) + far * (cover * (1.0 - air));
    vec3 light = hides * ((1.0 - open) * matter.a) + matter.rgb * (cover * (1.0 - open));
    tr = 1.0 - cover * (1.0 - open);
    float clear = 1.0;
    if (pane > 0.0 && t > pane) {
        vec4 glass = texelFetch(FxGlass, ivec2(gl_FragCoord.xy), 0);
        light = seeThrough(light, 1.0 - tr, glass);
        clear = pallLinear(glass.a);
    }
    glow = glow * tr + own * (cover * air * open * matter.a * clear);
    return vec4(light + tr * seen.rgb, tr * seen.a);
}

void main() {
    ivec2 size = textureSize(Sampler1, 0), full = ivec2(gl_FragCoord.xy);
    vec2 uv = (vec2(full) + 0.5) / vec2(size), ndc = uv * 2.0 - 1.0;
    vec4 point = InvViewProj * vec4(ndc, 1.0, 1.0), next = InvViewProj * vec4(ndc + vec2(0.0, 2.0 / float(size.y)), 1.0, 1.0);
    vec3 dir = normalize(point.xyz / point.w);
    float pixel = length(normalize(next.xyz / next.w) - dir), across = max(dot(dir, PallForward), 1e-3);
    vec2 depth = texelFetch(Sampler1, full, 0).rg;
    float world = pallScene(depth.r), end = world / across, pane = 0.0;
    vec4 seen = vec4(0.0, 0.0, 0.0, 1.0);
    if (pallHand(world)) {
        fragColor = seen;
        return;
    }
    if (FxSee > 0.5 && seeBehind(world, pallScene(depth.g))) pane = pallScene(depth.g) / across;
    // the sky there, with the flash's amber dome (fx_nuke: flashAmber)
    float toward = max(dot(dir, PallAmber), 0.0);
    vec3 behind = pallLinear3(pallAirLightOf(dir, PallAirSky, PallAirFog) + vec3(1.0, 0.55, 0.22) * (PallFlash.z * (0.2 + 0.5 * toward * toward * toward)));
    vec3 glow = vec3(0.0);
    int rows = int(RingRows + 0.5);
    float level = max(length(dir.xz), 1e-4), rise = dir.y;
    if (abs(rise) < 1e-5) rise = 1e-5;
    for (int row = 0; row < rows; row++) {
        vec4 at = texelFetch(Sampler0, ivec2(0, row), 0);
        if (at.w < 0.5) continue;
        vec4 body = texelFetch(Sampler0, ivec2(1, row), 0), own = texelFetch(Sampler0, ivec2(2, row), 0);
        float uneven = texelFetch(Sampler0, ivec2(3, row), 0).r;
        // depth and place of the mist beyond the axis of the burst and on this side of it
        vec2 tau = vec2(0.0), place = vec2(1.0);
        // past the drawn land the ground still hides what is under it
        float to = end;
        if (dir.y < 0.0) to = min(to, own.w / dir.y);
        if (at.w > 1.5) {
            float along = dot(at.xyz, dir), off = length(at.xyz - dir * along) / body.z;
            if (off >= 1.0) continue;
            vec2 m = ringNode(row, off);
            place = vec2(along) + vec2(1.0, -1.0) * m.g * body.z;
            for (int side = 0; side < 2; side++) {
                if (m.r < 2e-4) continue;
                // mist the eye has just left behind is still partly round it: it goes out by nukeBetween, not at once
                vec3 n = normalize(dir * place[side] - at.xyz);
                tau[side] = m.r * nukeBetween(place[side], to, 0.06 * body.z) * (0.4 + 1.2 * nukeNoise(n * vec3(4.0, 10.0, 4.0) + own.x * 40.0));
            }
        } else {
            // the part of the ray in the sheet and in its circle
            float wide = RINGS_WIDE * body.x + body.y, a = (at.y - wide) / rise, b = (at.y + wide) / rise;
            float axis = dot(at.xz, dir.xz) / (level * level), near2 = dot(at.xz, at.xz) - axis * axis * level * level, r2 = body.z * body.z;
            if (near2 >= r2) continue;
            float chord = sqrt(r2 - near2) / level;
            float from = max(max(min(a, b), axis - chord), 0.0), till = min(min(max(a, b), axis + chord), to);
            if (till <= from) continue;
            for (int side = 0; side < 2; side++) {
                float s0 = from, s1 = till;
                if (side == 0) s0 = max(s0, axis);
                else s1 = min(s1, axis);
                if (s1 <= s0) continue;
                float stride = (s1 - s0) / float(RINGS_STEPS), sum = 0.0, mean = 0.0;
                // the noise is no finer than the steps on a ray that runs along the sheet
                float lod = log2(max(stride * level * own.z * float(textureSize(Sampler2, 0).x) * 0.5, 1.0));
                for (int k = 0; k < RINGS_STEPS; k++) {
                    float t = s0 + (float(k) + 0.5) * stride;
                    vec2 p = dir.xz * t - at.xz;
                    vec2 spot = ringNoise(p, own);
                    vec2 n = textureLod(Sampler2, spot, lod).rg;
                    // the ring's long stretches: how dense, how far out its rim wavers, how soft it is there
                    float a = (spot.x - own.x) * 6.2831853, dense = ringStretch(a, own.x), waver = ringStretch(a, own.y), soft = uneven * smoothstep(0.35, 0.75, ringStretch(a, own.x + own.y));
                    // the sheet's moisture is uneven, so its rim and its hollow are no circles
                    float way = length(p) * (ringBent(n.g) + 0.12 * uneven * waver) / body.z;
                    vec2 node = ringNode(row, way);
                    node = mix(node, (node + ringNode(row, way * 1.1) + ringNode(row, way * 1.2)) / 3.0, soft);
                    if (node.r <= 0.0) continue;
                    float y = (dir.y * t - at.y - (n.g * 2.0 - 1.0) * body.y) / body.x;
                    float mist = node.r * exp(-y * y) * ringTorn(mix(n.r, dense, 0.75 * uneven), node.g) * ringDense(dense, uneven) * (0.5 + n.g) * stride;
                    sum += mist;
                    mean += mist * t;
                }
                tau[side] = sum;
                place[side] = mean / max(sum, 1e-6);
            }
            // of both sides together: each by itself left a bright seam where they meet
            float all = tau.x + tau.y;
            tau *= ringAcross(all) / max(all, 1e-6);
        }
        int ball = int(body.w + 0.5);
        for (int side = 0; side < 2; side++) if (tau[side] > 2e-4) seen = ringLaid(seen, glow, ball, dir, max(place[side], 0.0), tau[side], behind, uv, end, pixel, pane);
    }
    // light adds up as light, not as what the screen shows of it: over a bright sky a little is little, and two rings one before another are no twice as white
    vec3 more = behind + glow;
    seen.rgb += vec3(pallDisplay(more.r), pallDisplay(more.g), pallDisplay(more.b)) - vec3(pallDisplay(behind.r), pallDisplay(behind.g), pallDisplay(behind.b));
    if (!pallValid(seen)) seen = vec4(0.0, 0.0, 0.0, 1.0);
    fragColor = seen;
}
