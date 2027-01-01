#version 150

#moj_import <incoming:pall.glsl>
#moj_import <incoming:nuke.glsl>
#moj_import <incoming:see.glsl>
#moj_import <incoming:matter_front.glsl>
#moj_import <incoming:rings.glsl>

// Condensation rings and domes of the frame's nuclear bursts (client/fx/layer/RingPass), ONE, SRC_ALPHA over the frame after the matter engine. A sheet is
// met by the ray twice, before and behind the axis of its burst, and each meeting is laid into the engine's picture at its own distance: the frame there is
// F = M + V·B, light and transmittance of the matter before the ring and what stands behind it, so with the ring's L and T it becomes M + V·(L + T·B) = F·T + M·(1 − T) + V·L.

// table of the frame and its mist (rings.glsl); world distance behind the pixel, of the nearest see-through surface in green; noise: tears and sway
uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform sampler2D Sampler2;
// the frame's balls, light and transmittance (NukePass)
uniform sampler2D Sampler3;
uniform sampler2D FxGlass;
uniform sampler3D MatterFront;
uniform sampler2D MatterSeen;
uniform sampler2D MatterOthers;

out vec4 fragColor;

vec4 ringFrame(int i) {
    return texelFetch(Sampler0, ivec2(i, 0), 0);
}

uniform vec4 MatterEdge;    // matterPast
// share of the engine's picture that is shown, 0: the frame has no matter
float ringMatter() {
    return ringFrame(RINGS_MATTER).x;
}

vec2 ringNode(int row, float share) {
    ivec2 size = textureSize(Sampler0, 0);
    float x = float(RINGS_HEAD) + 0.5 + share * float(size.x - RINGS_HEAD - 1);
    return textureLod(Sampler0, vec2(x / float(size.x), (float(row) + 0.5) / float(size.y)), 0.0).rg;
}

// Light of the mist at distance t from the sun and from the ball or the glowing cap it stands round
vec3 ringLight(int column, vec3 dir, float t, vec3 skyLight) {
    vec3 sunLight = ringFrame(RINGS_SUN_LIGHT).rgb;
    // presentation: the sun as in a mist of many scatterings with bright land under it (.9 for the quarter of one): with one alone the rings, white by day in life, are hardly seen at noon
    vec3 l = sunLight * (0.9 * hg(PALL_MIST_G, dot(dir, ringFrame(RINGS_SUN).xyz)));
    // toward the sun too no brighter than a white wall in it
    float day = dot(sunLight + skyLight, PALL_LUMA), most = max(max(l.r, l.g), max(l.b, 1e-6));
    l *= ringUnder(most, RINGS_UNDER * day) / most;
    vec4 body = ringFrame(RINGS_BALL + column), fires = ringFrame(RINGS_LIGHT + column);
    float radius = body.w;
    if (radius > 0.0) {
        vec3 to = body.xyz - dir * t, light = fires.rgb;
        float d = max(length(to), 1e-3), s = min(radius / d, 1.0);
        // The light falls as it does with distance, and what the picture shows of it is held under the fire as the picture shows that at this second (NukeRings.shown):
        // mist has no light of its own, so it dims and reddens with the fire. It is drawn toward white-gold the more the whiter the fire is, as rims beside a hot ball are in life
        vec3 ball = light * (3.0 * ringFrame(RINGS_EXPOSURE).x * nukeBallShare(radius, d) * 0.25 * hgDisc(PALL_MIST_G, dot(dir, to / d), sqrt(1.0 - s * s)));
        float key = max(max(max(ball.r, ball.g), ball.b), 1e-6), fire = fires.w;
        vec3 hue = ball / key;
        l += mix(hue, 0.65 * sqrt(hue) + 0.35, smoothstep(0.15, 0.7, fire)) * ringUnder(nukeFilm(key), RINGS_UNDER * fire);
    }
    return l;
}

// How much of the way behind distance t is through the glowing body of a burst, its ball or cap and the hot column under it: 0 to 1, less as it goes dark
float ringBefore(int column, vec3 dir, float t) {
    vec4 body = ringFrame(RINGS_BALL + column);
    float level = max(length(dir.xz), 1e-4), along = dot(body.xz, dir.xz) / level, aside = abs(body.x * dir.z - body.z * dir.x) / level;
    if (body.w <= 0.0 || t * level > along) return 0.0;
    return ringGlows(ringFrame(RINGS_LIGHT + column).w) * (1.0 - smoothstep(1.35, 1.6, aside / body.w));
}

// The frame with mist of depth tau at distance t laid over it: seen, its light and transmittance so far; glow, linear, what it adds to the open sky; nuke, the frame's balls on this pixel
vec4 ringLaid(vec4 seen, inout vec3 glow, vec4 nuke, int ball, vec3 dir, float t, float tau, vec3 behind, vec2 uv, float end, float pixel, float pane) {
    // what the balls before the mist let through: their light is before it too, and mist behind a ball takes none of it. Left out, half a ball had a dark band where the far side of its ring lay
    float through = 1.0;
    if (nuke.a < 0.999) {
        for (int i = 0; i < 4; i++) {
            vec4 look = ringFrame(RINGS_NUKE_LOOK + i);
            if (look.x <= 0.0) continue;
            vec2 b = nukeBall(ringFrame(RINGS_NUKE_AT + i), dir, pixel);
            // a ball hides what is behind it; one thousands of whites bright blinds through the mist before it too
            if (t < b.x) tau *= 1.0 - b.y * look.x * look.y;
            else through *= 1.0 - b.y * look.x;
        }
    }
    through = max(through, nuke.a);
    if (tau * through < 2e-4) return seen;
    float tr = exp(-tau), cover = 1.0 - tr, air = pallAir(ringFrame(RINGS_AIR), t, dir.y), open = float(end > 1e8);
    vec4 matter = vec4(0.0, 0.0, 0.0, 1.0), balls = vec4(nuke.rgb, (1.0 - through) / max(1.0 - nuke.a, 1e-3));
    vec3 skyLight = ringFrame(RINGS_SKY_LIGHT).rgb;
    open *= nuke.a / max(through, 1e-3);
    float shown = ringMatter();
    if (shown > 0.0) {
        // what of the engine's picture stands behind the mist: the glowing body, if it is there
        float past = texelFetch(MatterSeen, ivec2(uv * vec2(textureSize(MatterSeen, 0))), 0).a;
        vec4 front = matterFrontSeen(MatterFront, MatterSeen, MatterOthers, balls, uv, t, min(end, 15600.0), matterPast(MatterEdge, dir, end));
        open *= mix(1.0, clamp(past / max(front.a, 1e-3), 0.0, 1.0), shown);
        // toward a glowing body mist takes away only what it throws aside and back
        tau *= 1.0 - RINGS_FORWARD_SHARE * ringBefore(ball, dir, t) * shown * clamp(1.0 - past / max(front.a, 1e-3), 0.0, 1.0);
        tr = exp(-tau);
        cover = 1.0 - tr;
        matter = vec4(front.rgb * shown, mix(1.0, front.a, shown));
    }
    matter = vec4(matter.rgb + matter.a * balls.rgb * balls.a, matter.a * through);
    // Mist scatters all it takes: of a sky as bright on every side as behind it it gives back what it took. So before the open sky it takes nothing away, whoever painted that
    // sky (the flash, a shader pack), and the sun and the ball come on top; what it hides of a cloud or the land it covers with the sky's own light
    vec3 own = PALL_MIST_W * ringLight(ball, dir, t, skyLight), far = pallAirLightOf(dir, ringFrame(RINGS_AIR_SKY).rgb, ringFrame(RINGS_AIR_FOG));
    vec3 hides = pallShown((own + PALL_MIST_W * max(0.5 * skyLight, behind)) * (cover * air), cover * air) + far * (cover * (1.0 - air));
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
    mat4 back = mat4(ringFrame(RINGS_VIEW), ringFrame(RINGS_VIEW + 1), ringFrame(RINGS_VIEW + 2), ringFrame(RINGS_VIEW + 3));
    vec4 point = back * vec4(ndc, 1.0, 1.0), next = back * vec4(ndc + vec2(0.0, 2.0 / float(size.y)), 1.0, 1.0);
    vec3 dir = normalize(point.xyz / point.w);
    float pixel = length(normalize(next.xyz / next.w) - dir), across = max(dot(dir, ringFrame(RINGS_FORWARD).xyz), 1e-3);
    vec2 depth = texelFetch(Sampler1, full, 0).rg;
    float world = pallScene(depth.r), end = world / across, pane = 0.0;
    vec4 seen = vec4(0.0, 0.0, 0.0, 1.0);
    if (pallHand(world)) {
        fragColor = seen;
        return;
    }
    if (ringFrame(RINGS_MATTER).y > 0.5 && seeBehind(world, pallScene(depth.g))) pane = pallScene(depth.g) / across;
    // the sky there, with the flash's amber dome (fx_nuke: flashAmber)
    float toward = max(dot(dir, ringFrame(RINGS_AMBER).xyz), 0.0);
    vec3 behind = pallLinear3(pallAirLightOf(dir, ringFrame(RINGS_AIR_SKY).rgb, ringFrame(RINGS_AIR_FOG)) + vec3(1.0, 0.55, 0.22) * (ringFrame(RINGS_FLASH).z * (0.2 + 0.5 * toward * toward * toward)));
    vec3 glow = vec3(0.0);
    // the frame's balls on this pixel: only there they hide mist
    vec4 nuke = vec4(0.0, 0.0, 0.0, 1.0);
    if (ringFrame(RINGS_EXPOSURE).z > 0.5) nuke = texelFetch(Sampler3, full, 0);
    if (!pallValid(nuke)) nuke = vec4(0.0, 0.0, 0.0, 1.0);
    float level = max(length(dir.xz), 1e-4), rise = dir.y;
    if (abs(rise) < 1e-5) rise = 1e-5;
    // as many as the table says: by a bound the compiler knows it wrote them all out
    int rows = int(ringFrame(RINGS_EXPOSURE).w + 0.5);
    for (int row = 1; row <= rows; row++) {
        vec4 at = texelFetch(Sampler0, ivec2(0, row), 0);
        vec4 body = texelFetch(Sampler0, ivec2(1, row), 0), own = texelFetch(Sampler0, ivec2(2, row), 0);
        // how uneven it is, how far from its middle there is mist now, and from where on, and its outer rim by the wave
        vec4 now = texelFetch(Sampler0, ivec2(3, row), 0);
        float uneven = now.x;
        // depth and place of the mist beyond the axis of the burst and on this side of it
        vec2 tau = vec2(0.0), place = vec2(1.0);
        // past the drawn land the ground still hides what is under it
        float to = end;
        if (dir.y < 0.0) to = min(to, own.w / dir.y);
        if (at.w > 1.5) {
            float along = dot(at.xyz, dir), off = length(at.xyz - dir * along) / body.z;
            if (off * body.z >= now.y) continue;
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
            float axis = dot(at.xz, dir.xz) / (level * level), near2 = dot(at.xz, at.xz) - axis * axis * level * level, r2 = now.y * now.y;
            if (near2 >= r2) continue;
            float chord = sqrt(r2 - near2) / level;
            float from = max(max(min(a, b), axis - chord), 0.0), till = min(min(max(a, b), axis + chord), to);
            if (till <= from) continue;
            // the open middle: half the way across it, 0 where the ray goes round it
            float hollow = sqrt(max(now.z * now.z - near2, 0.0)) / level;
            float smoothed = 0.0;
            vec2 halves = vec2(0.0);
            for (int side = 0; side < 2; side++) {
                float s0 = from, s1 = till;
                if (side == 0) s0 = max(s0, axis + hollow);
                else s1 = min(s1, axis - hollow);
                if (s1 <= s0) continue;
                float stride = (s1 - s0) / float(RINGS_STEPS), sum = 0.0, mean = 0.0, even = 0.0;
                // the noise is no finer than the steps on a ray that runs along the sheet
                float lod = log2(max(stride * level * own.z * float(textureSize(Sampler2, 0).x) * 0.5, 1.0));
                for (int k = 0; k < RINGS_STEPS; k++) {
                    float t = s0 + (float(k) + 0.5) * stride;
                    vec2 p = dir.xz * t - at.xz;
                    float away = length(p);
                    vec2 spot = ringNoise(p, own);
                    vec2 n = textureLod(Sampler2, spot, lod).rg;
                    float finer = textureLod(Sampler2, vec2(2.0 * spot.x + 0.37, 0.7 * spot.y + own.x), lod).r, patchy = ringPatch(n.r, finer);
                    // the sheet's moisture is uneven, so its rim and its hollow are no circles
                    vec2 node = ringNode(row, away * ringBent(n.g, finer, away / max(now.w, 1.0)) / body.z);
                    if (node.r <= 0.0) continue;
                    float y = (dir.y * t - at.y - (n.g * 2.0 - 1.0) * body.y) / body.x;
                    float whole = node.r * exp(-y * y) * stride, mist = whole * ringMelt(patchy, node.g, uneven) * ringDense(patchy, uneven) * (0.85 + 0.3 * n.g);
                    even += whole;
                    sum += mist;
                    mean += mist * t;
                }
                tau[side] = sum;
                halves[side] = even;
                smoothed += even;
                place[side] = mean / max(sum, 1e-6);
            }
            // of both sides together: each by itself left a bright seam where they meet. By the depth of an even sheet, so that its patches are seen from its edge too: by its own
            // depth all of it came to one tone
            float whole = ringAcross(smoothed);
            for (int side = 0; side < 2; side++) if (halves[side] > 1e-6) tau[side] = whole * halves[side] / smoothed * ringBands(smoothed, tau[side] / halves[side]);
        }
        int ball = int(body.w + 0.5);
        for (int side = 0; side < 2; side++) if (tau[side] > 2e-4) seen = ringLaid(seen, glow, nuke, ball, dir, max(place[side], 0.0), tau[side], behind, uv, end, pixel, pane);
    }
    // light adds up as light, not as what the screen shows of it: over a bright sky a little is little, and two rings one before another are no twice as white
    float bright = dot(behind, PALL_LUMA), added = dot(glow, PALL_LUMA);
    vec3 more = behind + glow * (ringHeld(bright, added) / max(added, 1e-6));
    seen.rgb += vec3(pallDisplay(more.r), pallDisplay(more.g), pallDisplay(more.b)) - vec3(pallDisplay(behind.r), pallDisplay(behind.g), pallDisplay(behind.b));
    if (!pallValid(seen)) seen = vec4(0.0, 0.0, 0.0, 1.0);
    fragColor = seen;
}
