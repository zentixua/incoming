#version 150

#moj_import <incoming:pall.glsl>
#moj_import <incoming:nuke.glsl>

// Fireballs and Wilson clouds of the frame (client/fx/layer/NukePass): light in display values and transmittance of all of them before the world, for the
// frame, the matter engine and the layer's quads. A ball is an opaque black body with its baked surface (NukeBallSurface); as it rolls up it gives way to the
// matter engine's cloud. A shell is mist behind the front: sky, sun and ball light it.

uniform sampler2D Sampler0;
uniform sampler3D PallBall;
uniform mat4 InvViewProj;
uniform vec3 PallForward;
uniform mat4 NukeAt;
uniform mat4 NukeLook;
uniform mat4 NukeShell;
// light of the ball's mean surface, a noon white wall 1, and its temperature, K
uniform mat4 NukeGlow;
// exposure of the frame and of a glowing body in it (NukeLight)
uniform vec2 NukeExposure;
uniform vec4 PallAir;
uniform vec3 PallAirSky;
uniform vec4 PallAirFog;
uniform vec3 PallSun;
uniform vec3 PallSunLight;
uniform vec3 PallSkyLight;

out vec4 fragColor;

// texture pattern is p / BALL_P_MAX (NukeBallSurface.P_MAX); air before the ball's own heat, K (MushroomModel.AMBIENT_K)
const float BALL_P_MAX = 2.0;
const float BALL_AMBIENT = 288.0;
// burnt soil and brown gas of a young cloud (Mushroom.BURNT)
const vec3 BALL_RUST = vec3(0.5, 0.33, 0.24);
// second radiation constant over the wavelengths of the channels, K (BlackBody: 610, 550, 465 nm)
const vec3 BALL_C2 = vec3(23587.0, 26160.0, 30942.0);

// Light of the surface that is p times as much hotter than the air as the mean one (Planck)
vec3 ballLight(vec4 glow, float p) {
    float t = BALL_AMBIENT + (glow.w - BALL_AMBIENT) * p;
    return glow.rgb * (exp(min(BALL_C2 / glow.w, 80.0)) - 1.0) / max(exp(min(BALL_C2 / max(t, 300.0), 80.0)) - 1.0, vec3(1e-6));
}

// The pattern at direction n from the ball's middle (mean of p⁴ over it 1)
float ballPattern(vec4 look, vec3 n) {
    float frames = float(textureSize(PallBall, 0).z);
    vec2 uv = vec2(nukeOctU(n.x, n.y, n.z), nukeOctV(n.x, n.y, n.z));
    float at = (max(look.y, 0.0) + 0.5) / frames, p = textureLod(PallBall, vec3(uv, at), 0.0).r * BALL_P_MAX;
    // the lower half meets itself at the map's edge, turned over: without its other side there the glowing bottom had a cut down the middle
    vec2 rim = max(0.5 - (0.5 - abs(uv - 0.5)) * float(textureSize(PallBall, 0).x), vec2(0.0));
    float other = max(rim.x, rim.y);
    if (other > 0.0) {
        uv = mix(vec2(1.0 - uv.x, uv.y), vec2(uv.x, 1.0 - uv.y), step(rim.y, rim.x));
        p = mix(p, textureLod(PallBall, vec3(uv, at), 0.0).r * BALL_P_MAX, other);
    }
    // presentation: from a rise of a radius on the crust grows down from the top, while the bottom, which the cold air drawn in would darken, still glows, as on film of Grable
    p += 0.68 * smoothstep(12.0, 24.0, look.y) * smoothstep(0.1, 1.0, -n.y) - 0.35 * smoothstep(12.0, 18.0, look.y) * smoothstep(-0.5, 0.5, n.y - mix(1.2, -0.3, smoothstep(12.0, 34.0, look.y)));
    return mix(1.0, p, nukeBallContrast(look.y) * look.z);
}

vec3 display3(vec3 v) {
    return vec3(pallDisplay(v.r), pallDisplay(v.g), pallDisplay(v.b));
}

vec4 over(vec4 near, vec4 far) {
    return vec4(near.rgb + near.a * far.rgb, near.a * far.a);
}

vec3 airLight(vec3 dir) {
    return pallAirLightOf(dir, PallAirSky, PallAirFog);
}

// How far the ball boils, 0..1: smooth at the breakaway of its front, whole after a rise of its own radius (the pattern's frames go by that rise)
float ballBoils(vec4 look) {
    return smoothstep(0.0, 0.2, max(look.y, 0.0) / float(textureSize(PallBall, 0).z)) * look.z;
}

// Knobs of the boiling gas at direction n, 0 in the creases to 1: they roll down over the ball as it rises (presentation; in test films knobs of a
// fifth of the radius stand on it within a second)
float ballKnobs(vec4 look, vec3 n) {
    vec3 p = n * 3.2 + vec3(0.0, max(look.y, 0.0) * 0.05, 0.0);
    return clamp((0.7 * nukeNoise(p) + 0.3 * nukeCells(p * 4.3 + 31.0) - 0.22) / 0.56, 0.0, 1.0);
}

// The boiling of the nearest ball on the ray: the share of it left at its torn edge, and how much colder its creases and its rim are, mixed with cold air. The creases bite
// into the edge by a seventh of the radius. Only of the nearest, i, and so once a pixel: in the loop over the balls AMD's compiler lays it out four times
vec2 ballBoiling(vec3 way, out int i) {
    i = -1;
    float near = 1e9;
    for (int k = 0; k < 4; k++) {
        // a little wider than the ball: pixels its edge covers in part lie outside it, and stood as a dotted ring
        vec3 c = cross(NukeAt[k].xyz, way);
        float r2 = NukeAt[k].w * NukeAt[k].w, along = dot(NukeAt[k].xyz, way), at = along - sqrt(max(r2 - dot(c, c), 0.0));
        if (r2 > 0.0 && !nukeFollows(NukeShell[k]) && dot(c, c) < 1.05 * r2 && along > 0.0 && at < near) {
            i = k;
            near = at;
        }
    }
    if (i < 0) return vec2(1.0);
    vec3 dir = way;
    vec4 at = NukeAt[i], look = NukeLook[i];
    float boils = ballBoils(look), along = dot(at.xyz, dir), gone = along - sqrt(max(at.w * at.w - dot(at.xyz, at.xyz) + along * along, 0.0));
    if (boils <= 0.0 || gone <= 0.0) return vec2(1.0);
    vec3 to = dir * along - at.xyz;
    float off = length(to) / at.w, edge = 1.0, knobs = 1.0;
    vec3 n = to / max(length(to), 1e-3);
    for (int k = 0; k < 2; k++) {
        knobs = ballKnobs(look, n);
        if (k == 0) edge = 1.0 - 0.15 * boils * (1.0 - knobs);
        n = normalize(dir * gone - at.xyz);
    }
    return vec2(1.0 - smoothstep(edge - 0.05 * boils - 1e-4, edge, off), 1.0 - boils * (0.16 * (1.0 - knobs) + 0.10 * smoothstep(0.55, 1.0, off / edge)));
}

// Light e of a body of fire at t, a of the pixel, whole of it: as it gives way, gas too cold to shine beside the frame's white is smoke, and that is the cloud's to show in daylight:
// left here it was a navy rag about the fire
vec4 glowing(int i, vec3 e, vec3 dir, float t, float a, float whole, vec2 cold) {
    a *= mix(smoothstep(cold.x, cold.y, dot(e, PALL_LUMA) * NukeExposure.x), 1.0, smoothstep(0.75, 1.0, whole));
    float air = pallAir(PallAir, t, dir.y), key = dot(NukeGlow[i].rgb, PALL_LUMA) * air;
    vec3 seen = nukeFilm3(e * (air * NukeExposure.y * nukeBallGain(key * NukeExposure.y, NukeExposure.y) * nukeBallBlinds(key)));
    return vec4(display3(seen + pallLinear3(airLight(dir)) * (1.0 - air) * (1.0 - seen)) * a, 1.0 - a);
}

// The fire that goes on from a ball as it rolls up, one body: the crown and the ring of the cap, and the skirt that hangs from it round the stem. Places are from the cap's middle, in its
// radii, y up. Distance to it, less than 0 inside, and how hot its parts are (x: crown, y: ring, z: skirt), 1 where only that part is
float ringAt(float roll) { return mix(0.50, 0.98, smoothstep(0.08, 0.6, roll)); }
float ringThick(float roll) { return mix(0.40, 0.15, smoothstep(0.1, 0.75, roll)); }

float skirtWide(float roll) { float up = 1.0 - roll; return 0.95 + 0.27 * up * up * up; }

float merged(float a, float b, float k) {
    float h = max(k - abs(a - b), 0.0) / k;
    return min(a, b) - h * h * k * 0.25;
}

float egg(vec3 p, vec3 r) {
    float k = length(p / r);
    return k * (k - 1.0) / max(length(p / (r * r)), 1e-3);
}

vec3 fireParts(vec3 q, vec4 form) {
    float roll = form.z, grown = smoothstep(0.0, 0.22, roll), hangs = grown * (form.y - 1.0), across = length(q.xz);
    float crown = egg(q - vec3(0.0, 0.15, 0.0), vec3(mix(1.0, 0.72, grown), mix(0.95, 0.62, grown), mix(1.0, 0.72, grown)));
    float ring = length(vec2(across - ringAt(roll), q.y + 0.08)) - ringThick(roll);
    // the skirt: a tall half over a shallow one, whose rim hangs in rounded bumps, uneven
    float wide = mix(0.7, skirtWide(roll), hangs), low = q.y + form.x;
    vec2 turn = q.xz / max(across, 1e-3);
    float deep = mix(mix(0.9, 0.6, grown), 0.14 + 0.22 * roll, hangs) * mix(1.0, 0.55 + 0.9 * nukeCells(vec3(2.3 * turn, 3.7)), smoothstep(0.1, 0.5, across));
    float skirt = merged(egg(vec3(q.x, low, q.z), vec3(wide, low > 0.0 ? 0.8 : deep, wide)), max(across - 0.55, abs(low - 0.5 * form.x) - 0.5 * form.x), 0.35);
    return vec3(crown, ring, skirt);
}

float fireAt(vec3 q, vec4 form) {
    vec3 d = fireParts(q, form);
    float all = merged(merged(d.x, d.y, 0.25), d.z, 0.3);
    // it comes out through the ball from inside, before that draws in
    all += 0.3 * (1.0 - smoothstep(0.01, 0.06, form.z));
    // it billows
    if (all < 0.2) all += 0.16 * (0.5 - nukeNoise(q * 3.6 + vec3(0.0, 2.0 * form.x, 0.0)));
    return all;
}

vec4 fireSeen(int i, vec3 dir, float end, float pixel, out float far) {
    vec4 form = NukeShell[i];
    vec3 from = -NukeAt[i].xyz / max(NukeAt[i].w, 1e-3), mid = vec3(0.0, -0.45 * form.x, 0.0);
    far = 1e9;
    // the ball round all of it
    float round = 1.28 + 0.6 * form.x, along = dot(mid - from, dir), off = length(from + dir * along - mid);
    if (NukeAt[i].w <= 0.0 || off > round || along + round < 0.0) return vec4(0.0, 0.0, 0.0, 1.0);
    float half_ = sqrt(round * round - off * off), t = max(along - half_, 0.0), stop = min(along + half_, end / NukeAt[i].w), d = 1.0, near = 1e9, best = t;
    for (int k = 0; k < 48 && t < stop; k++) {
        d = fireAt(from + dir * t, form);
        if (d - 0.5 * pixel * t < near) { near = d - 0.5 * pixel * t; best = t; }
        if (d < 0.004) { near = 0.0; best = t; break; }
        t += max(0.65 * d, 0.01);
    }
    float cover = 1.0 - clamp(near / max(pixel * best, 1e-4), 0.0, 1.0);
    far = best * NukeAt[i].w;
    if (cover <= 0.0 || far > end) return vec4(0.0, 0.0, 0.0, 1.0);
    vec3 q = from + dir * best, parts = fireParts(q, form), share = exp(-9.0 * max(parts - min(min(parts.x, parts.y), parts.z), 0.0));
    share /= share.x + share.y + share.z;
    float roll = form.z, torn = -form.w - 1.0, gone = torn, across = length(q.xz), knobs = nukeNoise(q * 3.6 + vec3(0.0, 2.0 * form.x, 0.0)), fine = nukeNoise(q * 9.0 + 5.0);
    float tongue = 0.65 * nukeNoise(vec3(6.5 * q.x, 1.7 * (q.y + form.x), 6.5 * q.z) + vec3(11.37, 11.0, 11.61)) + 0.35 * fine, up = clamp((q.y + form.x) / 1.1, 0.0, 1.0);
    // the crown goes dark from its folds, the ring stays longest, thin and dim where it is before the middle; the skirt goes out upward, and later in upright tongues
    float crown = 1.25 - 1.6 * smoothstep(0.2, 0.65, roll) + 0.7 * (knobs - 0.5);
    float middle = dot(q.xz, -normalize(dir.xz + vec2(1e-5, 0.0))) / max(across, 1e-3);
    float ring = 1.15 - (0.5 + roll) * max(middle, 0.0) * smoothstep(0.1, 0.8, abs(q.y + 0.08) / ringThick(roll)) - 0.5 * smoothstep(0.5, 1.0, roll) * (1.0 - knobs);
    float skirt = 1.15 - (0.75 + 0.5 * roll) * smoothstep(0.12, 0.62, up + 0.3 * (tongue - 0.5));
    // without a skirt that is the cap's own foot, dark with its folds
    skirt = mix(crown + 0.25, skirt, clamp(form.y - 1.0, 0.0, 1.0));
    // the fire goes from the rim and the foot first: seen along the wall, what is left of it there would hang in the air as scraps
    float side = abs(dot(q.xz, normalize(vec2(-dir.z, dir.x) + 1e-5))) / skirtWide(roll);
    gone += (1.1 * smoothstep(0.6, 0.95, side) + 0.5 * (1.0 - smoothstep(-0.12, 0.05, q.y + form.x))) * smoothstep(-0.2, 0.3, gone);
    skirt *= smoothstep(gone - 0.5, gone + 0.9, 0.2 + 2.6 * (tongue - 0.5) + 0.5 - 0.3 * up);
    float heat = clamp(dot(share, vec3(crown, ring, skirt)), 0.0, 1.0);
    // the last of it cools through orange, and is gone before its column is
    float left = NukeLook[i].x;
    heat *= smoothstep(0.0, 0.7, left);
    float p = mix(0.76, 1.0, heat) * (1.0 - 0.22 * (1.0 - knobs) - 0.12 * (1.0 - fine)) * 1.12;
    vec4 lit = glowing(i, ballLight(NukeGlow[i], p), dir, far, cover * smoothstep(0.0, 0.75, heat), 0.0, vec2(0.3, 1.6));
    // what is not hot of it any more is rust brown smoke lit by the fire beside it, rosy over the skirt and between its tongues, in one body with it until the cloud has its own
    float beside = share.y * 0.5 + share.z * mix(1.0, 0.45, up) * (0.7 + 0.6 * tongue) + 0.3 * heat;
    vec3 l = BALL_RUST * (0.5 * PallSkyLight * (1.0 + 0.4 * q.y) + PallSunLight * 0.3) * (0.6 + 0.8 * knobs) + vec3(0.52, 0.19, 0.11) * (beside * (1.0 - 0.45 * roll) * (1.0 - 0.75 * smoothstep(0.0, 0.9, torn)) * (0.35 + 0.8 * knobs + 0.5 * fine));
    float air = pallAir(PallAir, far, dir.y), rust = cover * mix(1.0 - smoothstep(0.4, 0.8, roll), 1.0, share.z * clamp(form.y - 1.0, 0.0, 1.0) * (1.0 - smoothstep(0.0, 0.5, torn - 0.75 + 0.8 * (0.5 - tongue)))) * left;
    return over(lit, vec4(pallShown(l * (rust * air), rust * air) + airLight(dir) * (rust * (1.0 - air)), 1.0 - rust));
}

vec4 ballSeen(int i, vec3 dir, float end, float pixel, vec2 boil, float mine, out float far) {
    vec4 at = NukeAt[i];
    vec2 b = nukeBall(at, dir, pixel);
    float left = nukeBallStands(at, NukeLook[i].x, dir);
    vec3 n = b.x > 0.0 ? dir * b.x - at.xyz : dir, face = normalize(n);
    far = b.x;
    // one behind another has no boiling of its own here: without its outermost seventh, or the smooth rim stood as a line
    boil = mix(vec2(1.0 - ballBoils(NukeLook[i]) * (1.0 - smoothstep(0.4, 0.55, abs(dot(face, dir)))), 1.0), boil, mine);
    // what gives way cools through orange first: white fire let through stood as milky glass before the dark smoke
    float a = b.y * smoothstep(0.0, 0.35, left);
    if (a <= 0.0 || b.x > end) return vec4(0.0, 0.0, 0.0, 1.0);
    vec3 e = ballLight(NukeGlow[i], ballPattern(NukeLook[i], face) * boil.y * mix(0.6, 1.0, left));
    a *= boil.x;
    return glowing(i, e, dir, b.x, a, min(NukeLook[i].x, left), vec2(0.02, 0.3));
}

vec4 shellSeen(int i, vec3 dir, float t, float tau) {
    if (tau <= 1e-4) return vec4(0.0, 0.0, 0.0, 1.0);
    vec3 q = dir * t, to = vec3(NukeAt[i].x, NukeShell[i].x, NukeAt[i].z) - q;
    to /= max(length(to), 1e-3);
    // the shell breaks into bands and patches
    tau *= 0.5 + nukeNoise(to * 9.0 + 5.0);
    float radius = NukeAt[i].w;
    vec3 l = 0.5 * PallSkyLight + PallSunLight * (0.25 * hg(PALL_MIST_G, dot(dir, PallSun)));
    if (radius > 0.0) {
        vec3 ball = NukeAt[i].xyz - q;
        float d = max(length(ball), 1e-3), s = min(radius / d, 1.0);
        // no brighter than the ball itself on the frame: at its hundreds of whites the shell and the ball would be one white disk
        vec3 cap = min(NukeGlow[i].rgb * NukeExposure.x, nukeBallCap(NukeGlow[i].rgb * NukeExposure.y, NukeExposure.y)) * nukeBallShare(radius, d);
        l += cap * (0.25 * hgDisc(PALL_MIST_G, dot(dir, ball / d), sqrt(1.0 - s * s)));
    }
    float tr = exp(-tau), air = pallAir(PallAir, t, dir.y), cover = 1.0 - tr;
    return vec4(pallShown(PALL_MIST_W * l * (cover * air), cover * air) + airLight(dir) * (cover * (1.0 - air)), tr);
}

void main() {
    ivec2 size = textureSize(Sampler0, 0), full = ivec2(gl_FragCoord.xy);
    vec2 ndc = (vec2(full) + 0.5) / vec2(size) * 2.0 - 1.0;
    vec4 point = InvViewProj * vec4(ndc, 1.0, 1.0), next = InvViewProj * vec4(ndc + vec2(0.0, 2.0 / float(size.y)), 1.0, 1.0);
    vec3 dir = normalize(point.xyz / point.w);
    float pixel = length(normalize(next.xyz / next.w) - dir);
    float end = pallScene(texelFetch(Sampler0, full, 0).r) / max(dot(dir, PallForward), 1e-3);
    vec4 seen = vec4(0.0, 0.0, 0.0, 1.0);
    float front = 1e9, far;
    int nearest;
    vec2 boil = ballBoiling(dir, nearest);
    // the farthest detonation first; the ball stands inside its shell, and so do the fires that follow it in the columns
    vec4 clear = vec4(0.0, 0.0, 0.0, 1.0), fire = clear, mist = clear;
    float blinding = 0.0;
    for (int i = 0; i < 4; i++) {
        if (!nukeFollows(NukeShell[i])) {
            // a ball thousands of whites bright blinds through the mist before it too: laid over the finished picture the shell greyed it
            seen = over(over(mix(mist, clear, (1.0 - fire.a) * blinding), fire), seen);
            vec4 hit = nukeShell(NukeAt[i], NukeLook[i], NukeShell[i], dir, end);
            seen = over(shellSeen(i, dir, hit.z, hit.w), seen);
            mist = shellSeen(i, dir, hit.x, hit.y);
            blinding = 1.0 - 1.0 / nukeBallBlinds(dot(NukeGlow[i].rgb, PALL_LUMA));
            fire = clear;
            front = 1e9;
        }
        // a fire is never the first column; the torn edge of the nearest tears no hole in the balls behind it
        vec4 ball = i > 0 && nukeFollows(NukeShell[i]) ? fireSeen(i, dir, end, pixel, far) : ballSeen(i, dir, end, pixel, boil, float(i == nearest), far);
        // fires of one cloud stand in each other: what is behind goes behind
        fire = far > front ? over(fire, ball) : over(ball, fire);
        front = ball.a < 1.0 ? min(front, far) : front;
    }
    seen = over(over(mix(mist, clear, (1.0 - fire.a) * blinding), fire), seen);
    if (!pallValid(seen)) seen = vec4(0.0, 0.0, 0.0, 1.0);
    fragColor = seen;
}
