// A nuclear fireball on the frame: its film exposure, its baked surface and its light on the world's faces. Copies of NukeBall and
// NukeExposure (NukeGlslTest). Exposure: a ball is hundreds to thousands of white walls bright, and the frame would clip it to a flat disk;
// the camera is exposed for the fire, surface brightness L on the curve K·L^β (presentation).

const float NUKE_FILM_KEY = 1.0;
const float NUKE_FILM_FOLLOW = 0.05;
const float NUKE_FILM_WHITE = 0.35;

// Octahedral direction map (x/y/z, y up), u/v 0..1 (NukeBallSurface.octU/octV, pack.py: octa_decode):
// upper hemisphere is central diamond, lower its corners
float nukeOctU(float x, float y, float z) {
    float s = abs(x) + abs(y) + abs(z);
    if (y < 0.0) return 0.5 * ((1.0 - abs(z / s)) * sign(x) + 1.0);
    return 0.5 * (x / s + 1.0);
}

float nukeOctV(float x, float y, float z) {
    float s = abs(x) + abs(y) + abs(z);
    if (y < 0.0) return 0.5 * ((1.0 - abs(x / s)) * sign(z) + 1.0);
    return 0.5 * (z / s + 1.0);
}

// Sphere-surface pattern visibility at frame position f (NukeBall.ballSurface): absent before luminosity minimum (f = −1),
// surface is smooth front; emerges through clearing front by breakaway (f = 0) (FireballModel.unmasked)
float nukeBallContrast(float f) {
    return clamp(f + 1.0, 0.0, 1.0);
}

// Lambertian-sphere light, radius R (squared r2), distance d (squared d2) from center, as surface-light share:
// R²/max(d², R²) (MushroomModel.light)
float nukeBallFalloff(float d2, float r2) {
    return r2 / max(d2, r2);
}

// Ball light on world face as share of air-free ball light on facing white wall: direct
// beam e^(−σd), face cosine (nv between face normal and ball direction); air-scattered is total direct/diffuse
// pulse light transmitted (Glasstone 1964, fig. 7.104: e^(−(D/V)^0.544), D/V = σd/3.912)
// minus direct, from sky around ball, face share (1 + nv)/2 (est.: forward scatter comes from ball side); plus
// ball light reflected from ground of albedo albedo onto horizontal, face ground share (1 − ny)/2. Under
// pall: direct/air-scattered ball light passes through it (through, e^(−τ/μ)); pall downward-scattered horizontal light diffuse per
// overhead light unit, face sky share (1 + ny)/2. vy is sine of ball elevation above point horizon. No terrain/building
// shadows. Closer than ~0.05 V, Glasstone formula below direct gives no diffuse contribution.
float nukeBallFace(float nv, float vy, float ny, float sd, float albedo, float through, float diffuse) {
    float direct = exp(-sd);
    float scattered = max(exp(-pow(max(sd, 0.0) / 3.912, 0.544)) - direct, 0.0);
    float beam = direct * max(nv, 0.0) + scattered * 0.5 * (1.0 + nv);
    float ground = direct * max(vy, 0.0) + scattered * 0.5 * (1.0 + vy);
    float sky = (direct + scattered) * diffuse;
    return beam * through + sky * 0.5 * (1.0 + ny) + albedo * (ground * through + sky) * 0.5 * (1.0 - ny);
}

// Ball exposure reduction relative to frame when core emits key (linear, white wall = 1, eye-adapted
// to sky by adapt: day 1, night ~1200)
float nukeBallGain(float key, float adapt) {
    float r = pow(max(key, 0.0), 1.0 - NUKE_FILM_FOLLOW) * pow(max(adapt, 1e-9), NUKE_FILM_FOLLOW) / NUKE_FILM_KEY;
    return 1.0 / sqrt(1.0 + r * r);
}

// How many times over its own exposure a ball stands while its surface is l noon white walls bright: blinding while it is hundreds (NukeExposure.blinds)
float nukeBallBlinds(float l) {
    float x = l / 100.0;
    return 1.0 + 4.0 * x * x / (1.0 + x * x);
}

// Per-channel film curve (ACES, Narkowicz 2016 approximation): exposed light → linear 0..1
float nukeFilm(float x) {
    float v = max(x, 0.0);
    return min(v * (2.51 * v + 0.03) / (v * (2.43 * v + 0.59) + 0.14), 1.0);
}

// Above-white channel coupling: white share for pixel whose brightest exposed channel is top
float nukeFilmWhite(float top) {
    return NUKE_FILM_WHITE * (1.0 - exp(-max(top - 1.0, 0.0)));
}

// Light x (ball-exposed) on screen: per-channel curve/channel coupling, linear 0..1
vec3 nukeFilm3(vec3 x) {
    vec3 d = vec3(nukeFilm(x.r), nukeFilm(x.g), nukeFilm(x.b));
    return d + (1.0 - d) * nukeFilmWhite(max(max(x.r, x.g), x.b));
}

// Ball on screen (NukeExposure.cap): surface light e (linear, eye adaptation adapt), exposed for same surface,
// caps ball light on surroundings (Wilson-cloud shell)
vec3 nukeBallCap(vec3 e, float adapt) {
    return nukeFilm3(e * nukeBallGain(dot(e, vec3(0.2126, 0.7152, 0.0722)), adapt));
}

float hg(float g, float c) {
    float k = 1.0 + g * g - 2.0 * g * c;
    return (1.0 - g * g) / (k * sqrt(k));
}

// Henyey–Greenstein phase for an extended disk source with angular-radius cosine mu0: along axis, use cone-averaged
// scattering rather than point-source peak, 2F/(1 − mu0), F = (1 − g²)/(2g)·(1/(1 − g) − 1/√(1 + g² − 2g·mu0))
// (phase integral over cone); farther off-axis, phase itself. A ball beside its Wilson shell spans tens of degrees;
// point-like droplet peak (g 0.85: 82 times mean) made the shell around the ball several times brighter than it
float hgDisc(float g, float c, float mu0) {
    float p = hg(g, c);
    if (1.0 - mu0 < 1e-3) return p;
    float f = (1.0 - g * g) / (2.0 * g) * (1.0 / (1.0 - g) - 1.0 / sqrt(1.0 + g * g - 2.0 * g * mu0));
    return min(p, 2.0 * f / (1.0 - mu0));
}

// Ball light on a facing white wall at d from cap center, same as stem/particle light (MushroomModel.light): Lambertian sphere of cap radius, black body at visible temperature, L·R²/d² (surface L)
float nukeBallShare(float radius, float d) {
    return radius * radius / max(max(d * d, radius * radius), 1e-6);
}

// Smooth noise 0..1, mean a half: two octaves over whole cells of p
float nukeHash(vec3 p) {
    vec3 q = fract(p * 0.1031);
    q += dot(q, q.zyx + 31.32);
    return fract((q.x + q.y) * q.z);
}

float nukeCells(vec3 p) {
    vec3 b = floor(p), f = p - b, w = f * f * (3.0 - 2.0 * f);
    vec4 low = vec4(nukeHash(b), nukeHash(b + vec3(1.0, 0.0, 0.0)), nukeHash(b + vec3(0.0, 1.0, 0.0)), nukeHash(b + vec3(1.0, 1.0, 0.0)));
    vec4 high = vec4(nukeHash(b + vec3(0.0, 0.0, 1.0)), nukeHash(b + vec3(1.0, 0.0, 1.0)), nukeHash(b + vec3(0.0, 1.0, 1.0)), nukeHash(b + vec3(1.0)));
    vec4 k = mix(low, high, w.z);
    vec2 m = mix(k.xz, k.yw, w.x);
    return mix(m.x, m.y, w.y);
}

float nukeNoise(vec3 p) {
    return 0.65 * nukeCells(p) + 0.35 * nukeCells(p * 2.13 + 17.7);
}

// ---------------------------------------------------------------- detonations of the frame (NukePass.Frame), farthest first; column i of each:
//   at    = (centre of the ball from the eye; its radius, blocks, 0: rolled up)
//   look  = (how much of the ball is still a ball; its pattern: frame position from -1 (none yet), share; ground under it from the eye)
//   shell = (Wilson cloud: middle from the eye; radius; half-thickness; extinction in its middle, 1/block, 0: none, and then the first is how flat the ball is, height over radius, 0: round, and the second 1 for a fire of the ball before it)

// How much taller the space is made in which a flat ball is round
float nukeTall(vec4 shell) {
    if (shell.w > 0.0 || shell.x <= 0.0) return 1.0;
    return 1.0 / shell.x;
}

// A fire that follows the ball of its detonation in the columns
bool nukeFollows(vec4 shell) {
    return shell.w <= 0.0 && shell.y > 0.0;
}

// The ball on the ray: distance (0: the eye is in it), and the share of the pixel it takes, whose width at one block is pixel
vec2 nukeBall(vec4 at, vec3 dir, float pixel) {
    if (at.w <= 0.0) return vec2(1e9, 0.0);
    float along = dot(at.xyz, dir), d2 = dot(at.xyz, at.xyz), r2 = at.w * at.w;
    if (d2 < r2) return vec2(0.0, 1.0);
    if (along <= 0.0) return vec2(1e9, 0.0);
    float off = sqrt(max(d2 - along * along, 0.0)), soft = max(pixel * along, 1e-4);
    return vec2(along - sqrt(max(r2 - off * off, 0.0)), clamp((at.w - off) / soft + 0.5, 0.0, 1.0));
}

// Share of the ball still standing where a ray crosses it: left of the whole ball, across the share of its width the ray goes through, up the height of the ray's
// middle from the ball's, in radii. Its gas thins from the rim, where there is least of it, and from above, where the crust of smoke grows, while the bottom still glows, as
// on film of Grable: a round edge of one thickness would stand about the cloud inside like glass (presentation)
float nukeBallLeft(float left, float across, float up) {
    return smoothstep(0.0, 0.5, 1.5 * left - 1.0 + across * smoothstep(-0.9, 0.3, -up));
}

float nukeBallStands(vec4 at, float left, vec3 dir) {
    float along = dot(at.xyz, dir), d2 = dot(at.xyz, at.xyz), r = max(at.w, 1e-3);
    if (d2 < r * r) return nukeBallLeft(left, 1.0, -1.0);
    return nukeBallLeft(left, sqrt(max(1.0 - (d2 - along * along) / (r * r), 0.0)), (dir.y * along - at.y) / r);
}

// The shell where the ray up to end passes it, twice at most: (distance, optical depth, distance, optical depth). It is Gaussian across: the depth of
// one pass is √π·half-thickness·extinction over the cosine of the ray to it, no less than 0.35; past its rim it fades. None under the ground
vec4 nukeShell(vec4 at, vec4 look, vec4 shell, vec3 dir, float end) {
    if (shell.w <= 0.0) return vec4(0.0);
    vec3 b = vec3(at.x, shell.x, at.z);
    float along = dot(dir, b), q2 = max(dot(b, b) - along * along, 0.0), r = shell.y, w = max(shell.z, 1e-3);
    float base = 1.7724539 * w * shell.w;
    vec4 hit = vec4(0.0);
    if (q2 < r * r) {
        float h = sqrt(r * r - q2);
        float tau = base / max(h / r, 0.35);
        hit = vec4(along - h, tau, along + h, tau);
    } else {
        float x = (sqrt(q2) - r) / w;
        hit = vec4(along, 2.0 * base / 0.35 * exp(-x * x), 1.0, 0.0);
    }
    if (hit.x < 0.0 || hit.x > end || dir.y * hit.x < look.w) hit.y = 0.0;
    if (hit.z < 0.0 || hit.z > end || dir.y * hit.z < look.w) hit.w = 0.0;
    return hit;
}

// What the balls and shells before a point pass of its light; own: the ball round the point is its source and hides nothing
float nukeThrough(mat4 at, mat4 look, mat4 shell, vec3 dir, float len, bool own) {
    float through = 1.0;
    for (int i = 0; i < 4; i++) {
        vec4 s = nukeShell(at[i], look[i], shell[i], dir, len);
        through *= exp(-s.y - s.w);
        if (own && distance(at[i].xyz, dir * len) < 1.5 * at[i].w) continue;
        // of the ring's band only a rim is drawn: it hides next to nothing
        if (nukeTall(shell[i]) > 3.0) continue;
        vec3 tall = vec3(1.0, nukeTall(shell[i]), 1.0), d = dir * tall;
        float longer = length(d);
        vec4 ball = vec4(at[i].xyz * tall, at[i].w);
        d /= longer;
        vec2 b = nukeBall(ball, d, 0.0);
        if (b.x < len * longer) through *= 1.0 - b.y * nukeBallStands(ball, look[i].x, d);
    }
    return through;
}
