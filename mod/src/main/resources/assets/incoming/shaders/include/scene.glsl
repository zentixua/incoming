// World behind frame pixel for world-lighting passes (fx_nuke — nuclear ball light; fx_heat — conventional
// flash/fire light): position, neighbor-derived normal, Minecraft face shade, lit pixel channel. World distance map
// (SceneDepth), inverse view/projection, gaze and face shade passed as parameters; requires pall.glsl (pallScene,
// pallLinear) before this file.
// Way from the eye through pixel at to the plane one block ahead of it: a distance along the gaze times this is the place
vec3 sceneWay(mat4 invViewProj, vec3 forward, ivec2 at, ivec2 size) {
    vec4 farPoint = invViewProj * vec4((vec2(at) + 0.5) / vec2(size) * 2.0 - 1.0, 1.0, 1.0);
    return farPoint.xyz / dot(farPoint.xyz, forward);
}

// World position behind pixel at (eye-relative): depth is distance along view
vec3 sceneAt(sampler2D depth, mat4 invViewProj, vec3 forward, ivec2 at, ivec2 size) {
    ivec2 c = clamp(at, ivec2(0), size - 1);
    return sceneWay(invViewProj, forward, c, size) * pallScene(texelFetch(depth, c, 0).r);
}

// A step to a neighbour, a the shorter of r and l: where both lead off to something else (a lone texel of a leaf, a pane's bar) it says
// nothing of the surface, and only its part across the gaze is kept, or such texels turn to the light by chance and sparkle
vec3 sceneStep(vec3 a, vec3 r, vec3 l, vec3 p) {
    float lone = step(0.09, dot(a, a)) * step(0.25 * dot(a, a), dot(r - l, r - l));
    return a - p * (lone * dot(a, p) / max(dot(p, p), 1e-6));
}

// Along the surface at p over several pixels of one screen axis, zero when nothing even is there: farther out the depth buffer tells depths apart
// only by grain blocks, near neighbours stand on its steps, and the ball's light lay on roofs and water in white strokes. Over a flat face 1/depth
// runs straight across the screen: the longest such run counts, on the side where it is straighter, so an edge is never stepped over
vec3 sceneRun(sampler2D depth, mat4 invViewProj, vec3 forward, ivec2 at, ivec2 size, vec3 p, float z, float grain, int most, ivec2 axis) {
    for (int k = most; k > 1; k /= 2) {
        float best = 2.5 * grain;
        int side = 0;
        for (int i = -1; i < 2; i += 2) {
            ivec2 end = at + axis * (i * k);
            if (any(lessThan(end, ivec2(0))) || any(greaterThanEqual(end, size))) continue;
            float half0 = pallScene(texelFetch(depth, at + axis * (i * k / 2), 0).r), end0 = pallScene(texelFetch(depth, end, 0).r);
            float off = abs(2.0 / max(half0, 1e-3) - 1.0 / z - 1.0 / max(end0, 1e-3)) * z * z;
            if (off < best) {
                best = off;
                side = i;
            }
        }
        if (side != 0) return (sceneAt(depth, invViewProj, forward, at + axis * (side * k), size) - p) * float(side);
    }
    return vec3(0.0);
}

// Eye-facing world surface normal at p (pixel at) from neighboring pixels: per screen axis choose nearest position
// (at object edge the other is background or another object); at screen edge choose inward (no outward neighbor:
// sceneAt would return same pixel, zero difference and zero normal)
vec3 sceneNormal(sampler2D depth, mat4 invViewProj, vec3 forward, ivec2 at, ivec2 size, vec3 p) {
    vec3 r = sceneAt(depth, invViewProj, forward, at + ivec2(1, 0), size) - p, l = p - sceneAt(depth, invViewProj, forward, at - ivec2(1, 0), size);
    vec3 u = sceneAt(depth, invViewProj, forward, at + ivec2(0, 1), size) - p, d = p - sceneAt(depth, invViewProj, forward, at - ivec2(0, 1), size);
    if (at.x + 1 >= size.x) r = l;
    if (at.x <= 0) l = r;
    if (at.y + 1 >= size.y) u = d;
    if (at.y <= 0) d = u;
    vec3 across = sceneStep(mix(r, l, step(dot(l, l), dot(r, r))), r, l, p), up = sceneStep(mix(u, d, step(dot(d, d), dot(u, u))), u, d, p);
    // the depth buffer's grain here (24 bits between the planes) against a pixel's width; land past the world's own is the far terrain's, with a grain of its own
    vec4 near = invViewProj * vec4(0.0, 0.0, -1.0, 1.0), far = invViewProj * vec4(0.0, 0.0, 1.0, 1.0), top = invViewProj * vec4(0.0, 1.0, 1.0, 1.0);
    vec3 middle = far.xyz / far.w;
    float z = dot(p, forward), reach = dot(middle, forward), grain = z * z / (max(dot(near.xyz / near.w, forward), 1e-3) * 16777216.0);
    float coarse = grain / max(z * 2.0 * length(top.xyz / top.w - middle) / (reach * float(size.y)), 1e-6);
    coarse *= step(z, reach * 0.3);
    if (coarse > 0.03) {
        int most = 2;
        if (coarse > 0.125) most = 4;
        if (coarse > 0.25) most = 8;
        if (coarse > 0.5) most = 16;
        vec3 wide = sceneRun(depth, invViewProj, forward, at, size, p, z, grain, most, ivec2(1, 0)), high = sceneRun(depth, invViewProj, forward, at, size, p, z, grain, most, ivec2(0, 1));
        if (dot(wide, wide) > 0.0) across = wide;
        if (dot(high, high) > 0.0) up = high;
    }
    vec3 n = cross(across, up);
    n *= inversesqrt(max(dot(n, n), 1e-20));
    // blocks are square: what the grain leaves of a tilt goes
    n = mix(n, n * n * n, clamp((coarse - 0.02) * 10.0, 0.0, 1.0));
    n *= inversesqrt(max(dot(n, n), 1e-20));
    return mix(n, -n, step(0.0, dot(n, p)));
}

// How far off a face a place on it may be found at distance z, blocks: a third of a pixel's width, so that one pixel past an edge is off it, and the depth buffer's grain (sceneNormal)
float sceneSlack(mat4 invViewProj, vec3 forward, ivec2 size, float z) {
    vec4 near = invViewProj * vec4(0.0, 0.0, -1.0, 1.0), far = invViewProj * vec4(0.0, 0.0, 1.0, 1.0), top = invViewProj * vec4(0.0, 1.0, 1.0, 1.0);
    vec3 middle = far.xyz / far.w;
    float reach = dot(middle, forward), pixel = z * 2.0 * length(top.xyz / top.w - middle) / (reach * float(size.y));
    return 1e-4 + 0.3 * pixel + 1.5 * step(z, reach * 0.3) * z * z / (max(dot(near.xyz / near.w, forward), 1e-3) * 16777216.0);
}

// A normal in two numbers, 0 to 1, and back (octahedral: Cigolle et al. 2014, A Survey of Efficient Representations for Independent Unit Vectors)
vec2 sceneFolded(vec3 n) {
    vec2 f = n.xy / max(abs(n.x) + abs(n.y) + abs(n.z), 1e-9);
    if (n.z < 0.0) f = (1.0 - abs(f.yx)) * (step(vec2(0.0), f) * 2.0 - 1.0);
    return f * 0.5 + 0.5;
}

vec3 sceneUnfolded(vec2 kept) {
    vec2 f = kept * 2.0 - 1.0;
    vec3 n = vec3(f, 1.0 - abs(f.x) - abs(f.y));
    if (n.z < 0.0) n.xy = (1.0 - abs(f.yx)) * (step(vec2(0.0), f) * 2.0 - 1.0);
    return normalize(n);
}

// Minecraft face shade for axis nearest normal n (ClientLevel.getShade): already in world pixel, while ball face light
// follows its incidence cosine; exclude shade from block color
float faceShade(vec4 shade, vec3 n) {
    vec3 a = abs(n);
    if (a.y >= a.x && a.y >= a.z) return n.y > 0.0 ? shade.x : shade.y;
    return a.z >= a.x ? shade.z : shade.w;
}

// One world pixel channel under ball light (ballLitWorld in fx_nuke): display world, remaining display-light share kept
// (shadow), open-sky light on white block open (display, face-shaded), ball light on white wall added (linear).
// Block color is pixel / that light, capped at white. open is the open sky's where nothing else says what reaches a room (its dimness then holds the ball's light
// back too), and the face's own where shadows say it (faceLight in fx_nuke). Linear result
float relit(float world, float kept, float open, float added) {
    float lin = pallLinear(world);
    return lin * pallLinear(kept) + min(lin / max(pallLinear(open), 1e-4), 1.0) * added;
}

// How much of each ball a point sees, as it stands in the half pictures of shadows (fx_nuke_shadow, fx_nuke_soft; 8 bits): 0 is no answer, a face turned away from the whole ball, of
// which no ray was asked. Filters pass over it: as all seen it drew bright lines along the edges of a sealed room, as nothing seen it would darken the lit side of every edge
vec4 shadeKept(vec4 seen) {
    return (1.0 + 254.0 * seen) / 255.0;
}

vec4 shadeAsked(vec4 kept) {
    return step(vec4(0.002), kept);
}

vec4 shadeSeen(vec4 kept) {
    return max((kept * 255.0 - 1.0) / 254.0, 0.0);
}

// One ball's picture of shadows keeps more in its other channels (16 bits each): the world's distance behind the texel, and over how many frames its answer is the mean

float shadeNear(float far) {
    return min(log2(1.0 + far) / 16.0, 1.0);
}

float shadeFar(float near) {
    if (near > 0.9999) return 1e9;
    return max(exp2(near * 16.0) - 1.0, 1e-3);
}

// Place of the see-through surface before the world at this pixel (from the eye; green of the distance map) when it lies level and is seen from above: water, ice, a glass
// roof. w 1: there is such a surface. Light comes to what lies under it through it, not along the ground
vec4 sceneLevel(sampler2D depth, mat4 invViewProj, vec3 forward, ivec2 at, ivec2 size) {
    vec2 here = texelFetch(depth, clamp(at, ivec2(0), size - 1), 0).rg;
    float pane = pallScene(here.g);
    if (pane >= 1e8 || pane > pallScene(here.r) * 0.9999 - 0.01) return vec4(0.0);
    vec3 p[3];
    for (int i = 0; i < 3; i++) {
        ivec2 c = clamp(at + ivec2(i & 1, i >> 1) * 2, ivec2(0), size - 1);
        vec4 q = invViewProj * vec4((vec2(c) + 0.5) / vec2(size) * 2.0 - 1.0, 1.0, 1.0);
        vec3 dir = normalize(q.xyz / q.w);
        p[i] = dir * (pallScene(texelFetch(depth, c, 0).g) / max(dot(dir, forward), 1e-3));
    }
    float far = length(p[0]), slack = 0.02 + 1e-3 * far;
    if (p[0].y > -0.05 || far >= 1e8 || abs(p[1].y - p[0].y) > slack || abs(p[2].y - p[0].y) > slack) return vec4(0.0);
    // near, two pixels of an upright pane are lower than the slack too: of level water a step is all to the side
    for (int i = 1; i < 3; i++) if (abs(p[i].y - p[0].y) > 0.3 * length(p[i] - p[0])) return vec4(0.0);
    return vec4(p[0], 1.0);
}
