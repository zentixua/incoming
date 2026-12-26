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
        vec3 tall = vec3(1.0, nukeTall(NukeShell[k]), 1.0), d = normalize(way * tall), c = cross(NukeAt[k].xyz * tall, d);
        float r2 = NukeAt[k].w * NukeAt[k].w, along = dot(NukeAt[k].xyz * tall, d), at = (along - sqrt(max(r2 - dot(c, c), 0.0))) / length(way * tall);
        if (r2 > 0.0 && dot(c, c) < 1.05 * r2 && along > 0.0 && at < near) {
            i = k;
            near = at;
        }
    }
    if (i < 0) return vec2(1.0);
    vec3 tall = vec3(1.0, nukeTall(NukeShell[i]), 1.0), dir = normalize(way * tall);
    vec4 at = vec4(NukeAt[i].xyz * tall, NukeAt[i].w), look = NukeLook[i];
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

vec4 ballSeen(int i, vec3 dir, float end, float pixel, vec2 boil, float mine, out float far) {
    vec3 tall = vec3(1.0, nukeTall(NukeShell[i]), 1.0), way = dir * tall;
    float longer = length(way);
    way /= longer;
    vec4 at = vec4(NukeAt[i].xyz * tall, NukeAt[i].w);
    vec2 b = nukeBall(at, way, pixel);
    float left = nukeBallStands(at, NukeLook[i].x, way);
    vec3 n = way * b.x - at.xyz;
    if (b.x <= 0.0) n = way;
    b.x /= longer;
    far = b.x;
    // of a flat one, the ring of a cap, only its rim on this side shows, between the crust over it and the smoke under it
    vec3 face = normalize(n);
    float turned = dot(face.xz, -normalize(way.xz + vec2(1e-5, 0.0))) / max(length(face.xz), 1e-3);
    left *= mix(1.0, (1.0 - smoothstep(0.35, 0.8, abs(face.y))) * smoothstep(-0.35, 0.1, turned), step(3.0, tall.y));
    // one behind another has no boiling of its own here: without its outermost seventh, or the smooth rim stood as a line
    boil = mix(vec2(1.0 - ballBoils(NukeLook[i]) * (1.0 - smoothstep(0.4, 0.55, abs(dot(face, way)))), 1.0), boil, mine);
    // what gives way cools through orange first: white fire let through stood as milky glass before the dark smoke
    float a = b.y * smoothstep(0.0, 0.35, left);
    if (a <= 0.0 || b.x > end) return vec4(0.0, 0.0, 0.0, 1.0);
    vec3 e = ballLight(NukeGlow[i], ballPattern(NukeLook[i], face) * boil.y * mix(0.6, 1.0, left));
    // as the ball gives way, gas too cold to shine beside the frame's white is smoke, and that is the cloud's to show in daylight: left here it was a navy rag about the fire
    a *= boil.x * mix(smoothstep(0.02, 0.3, dot(e, PALL_LUMA) * NukeExposure.x), 1.0, smoothstep(0.75, 1.0, min(NukeLook[i].x, left)));
    float air = pallAir(PallAir, b.x, dir.y), key = dot(NukeGlow[i].rgb, PALL_LUMA) * air;
    vec3 seen = nukeFilm3(e * (air * NukeExposure.y * nukeBallGain(key * NukeExposure.y, NukeExposure.y) * nukeBallBlinds(key)));
    return vec4(display3(seen + pallLinear3(airLight(dir)) * (1.0 - air) * (1.0 - seen)) * a, 1.0 - a);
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

vec4 over(vec4 near, vec4 far) {
    return vec4(near.rgb + near.a * far.rgb, near.a * far.a);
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
        // the torn edge of the nearest tears no hole in the balls behind it
        vec4 ball = ballSeen(i, dir, end, pixel, boil, float(i == nearest), far);
        // fires of one cloud stand in each other: what is behind goes behind
        fire = far > front ? over(fire, ball) : over(ball, fire);
        front = ball.a < 1.0 ? min(front, far) : front;
    }
    seen = over(over(mix(mist, clear, (1.0 - fire.a) * blinding), fire), seen);
    if (!pallValid(seen)) seen = vec4(0.0, 0.0, 0.0, 1.0);
    fragColor = seen;
}
