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
    float p = textureLod(PallBall, vec3(uv, (max(look.y, 0.0) + 0.5) / frames), 0.0).r * BALL_P_MAX;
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

vec4 ballSeen(int i, vec3 dir, float end, float pixel) {
    vec2 b = nukeBall(NukeAt[i], dir, pixel);
    float a = b.y * nukeBallStands(NukeAt[i], NukeLook[i].x, dir);
    if (a <= 0.0 || b.x > end) return vec4(0.0, 0.0, 0.0, 1.0);
    vec3 n = dir * b.x - NukeAt[i].xyz;
    if (b.x <= 0.0) n = dir;
    n = normalize(n);
    float boils = ballBoils(NukeLook[i]), knobs = 1.0, rim = 0.0;
    if (boils > 0.0 && b.x > 0.0) {
        knobs = ballKnobs(NukeLook[i], n);
        // the creases bite into the edge by a seventh of the radius, and the gas there is thin
        vec3 to = dir * dot(NukeAt[i].xyz, dir) - NukeAt[i].xyz;
        float off = length(to) / NukeAt[i].w, edge = 1.0 - 0.15 * boils * (1.0 - ballKnobs(NukeLook[i], to / max(length(to), 1e-3)));
        a *= 1.0 - smoothstep(edge - 0.05 * boils - 1e-4, edge, off);
        rim = smoothstep(0.55, 1.0, off / edge);
        if (a <= 0.002) return vec4(0.0, 0.0, 0.0, 1.0);
    }
    // creases and the rim have mixed with cold air
    vec3 e = ballLight(NukeGlow[i], ballPattern(NukeLook[i], n) * (1.0 - boils * (0.16 * (1.0 - knobs) + 0.10 * rim)));
    float air = pallAir(PallAir, b.x, dir.y), key = dot(NukeGlow[i].rgb, PALL_LUMA) * air;
    vec3 film = nukeFilm3(e * (air * NukeExposure.y * nukeBallGain(key * NukeExposure.y, NukeExposure.y)));
    vec3 frame = pallLinear3(pallShown(e * (air * NukeExposure.x), 1.0));
    vec3 seen = mix(frame, film, nukeFilmShareLit(1.0 - NukeLook[i].x, key));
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
    // the farthest detonation first; the ball stands inside its shell
    for (int i = 0; i < 4; i++) {
        vec4 hit = nukeShell(NukeAt[i], NukeLook[i], NukeShell[i], dir, end);
        seen = over(shellSeen(i, dir, hit.z, hit.w), seen);
        seen = over(ballSeen(i, dir, end, pixel), seen);
        seen = over(shellSeen(i, dir, hit.x, hit.y), seen);
    }
    if (!pallValid(seen)) seen = vec4(0.0, 0.0, 0.0, 1.0);
    fragColor = seen;
}
