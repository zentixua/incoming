// A nuclear fireball on the frame: its film exposure, its baked surface and its light on the world's faces. Copies of MushroomField and
// NukeExposure (NukeGlslTest). Exposure: a ball is hundreds to thousands of white walls bright, and the frame would clip it to a flat disk;
// the camera is exposed for the fire while it is a ball or still bright, core brightness L on the curve K·L^β, then hands over to the
// frame's own exposure (presentation).

const float NUKE_FILM_KEY = 0.233;
const float NUKE_FILM_FOLLOW = 0.15;
const float NUKE_FILM_WHITE = 0.35;
const float NUKE_FILM_ROLL_FROM = 0.15;
const float NUKE_FILM_ROLL_TO = 0.45;
const float NUKE_FILM_LIT_FROM = 1.0;
const float NUKE_FILM_LIT_TO = 25.0;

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

// Sphere-surface pattern visibility at frame position f (MushroomField.ballSurface): absent before luminosity minimum (f = −1),
// surface is smooth front; emerges through clearing front by breakaway (f = 0) (FireballModel.unmasked)
float nukeBallContrast(float f) {
    return clamp(f + 1.0, 0.0, 1.0);
}

// Lambertian-sphere light, radius R (squared r2), distance d (squared d2) from center, as surface-light share:
// R²/max(d², R²) (MushroomModel.light)
float nukeBallFalloff(float d2, float r2) {
    return r2 / max(d2, r2);
}

// Ball light on world face as share of air-free ball light on facing white wall (MushroomField.ballFace): direct
// beam e^(−σd), face cosine (nv between face normal and ball direction); air-scattered is total direct/diffuse
// pulse light transmitted (Glasstone 1964, fig. 7.104: e^(−(D/V)^0.544), D/V = σd/3.912)
// minus direct, from sky around ball, face share (1 + nv)/2 (est.: forward scatter comes from ball side); plus
// ball light reflected from ground of albedo albedo onto horizontal, face ground share (1 − ny)/2. Under
// pall: direct/air-scattered ball light passes through it (through, e^(−τ/μ)); pall downward-scattered horizontal light diffuse per
// overhead light unit, face sky share (1 + ny)/2. vy is sine of ball elevation above point horizon. No terrain/building
// shadows. Closer than ~0.05 V, Glasstone formula below direct gives no diffuse contribution (MushroomField.ballFace).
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

// Mushroom emission share using film curve at ring share roll (NukeExposure.filmShare): whole sphere, none for rolled cap;
// cap uses old path, hot interior glows orange through haze in billow gaps
float nukeFilmShare(float roll) {
    return 1.0 - smoothstep(NUKE_FILM_ROLL_FROM, NUKE_FILM_ROLL_TO, roll);
}

// Film-curve share with the cap still bright (NukeExposure.filmShare(roll, lit)): fire exposure stays while the surface
// is brighter than 1–25 whites; rollup of a big yield comes before the cap dims, and sky exposure would re-blow the frame
float nukeFilmShareLit(float roll, float lit) {
    float bright = smoothstep(log2(NUKE_FILM_LIT_FROM), log2(NUKE_FILM_LIT_TO), log2(max(lit, 1e-9)));
    return max(nukeFilmShare(roll), bright);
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
// caps ball light on surroundings (Wilson-cloud shell in fx_pall)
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

// Ball light on a facing white wall at d from cap center, same as stem/particle light (MushroomModel.light,
// CloudPuffs.ball): Lambertian sphere of cap radius, black body at visible temperature, L·R²/d² (surface L)
float pallBallShare(float radius, float d) {
    return radius * radius / max(max(d * d, radius * radius), 1e-6);
}
