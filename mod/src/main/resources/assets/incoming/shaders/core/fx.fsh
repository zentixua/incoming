#version 150

#moj_import <incoming:pall.glsl>
#moj_import <incoming:bloom.glsl>
#moj_import <incoming:see.glsl>
#moj_import <incoming:matter_front.glsl>
#moj_import <incoming:tube.glsl>
#moj_import <incoming:fx_balls.glsl>
#moj_import <incoming:fx_pixel.glsl>

// The layer's squares with smoke tubes among them. A tube takes over twice the registers of all else, and a card gives a program one number of them for every pixel:
// what has no tube is drawn by fx_plain (FxQuads.draw)
// Smoke tube (FxQuads.tube, tube.glsl): its line from the eye with sigma at each end; the place in the noise at a, m, with the extinction per metre there; the
// way to the place at b, with b's; torn at a and b, age, s, and how far it has clumps of its own; what its smoke gives back; light of lamps and burning cities on it; light of the air before
// it, and how much of the tube's own that air leaves; the share of the open sky's light that reaches the place
flat in vec4 tubeA;
flat in vec4 tubeB;
flat in vec4 tubeAt;
flat in vec4 tubeOn;
flat in vec4 tubeLook;
flat in vec3 tubeAlbedo;
flat in vec3 tubeGlow;
flat in vec4 tubeVeil;
flat in float tubeSky;
uniform sampler3D TubeNoise;
// toward the sun; its beam and the light of the sky, linear, as the matter engine has them (TubePass.light); FxPixel: angle of a frame pixel
uniform vec3 TubeSun;
uniform vec3 TubeSunC;
uniform vec3 TubeSkyC;
// of the daylight on white smoke, the share the picture round it shows, and what smoke has none of it and all (march.csh, WHITE and PALE)
uniform vec3 TubeWhite;
const vec2 TUBE_PALE = vec2(0.55, 0.93);
// the light map under the open sky, linear
uniform vec3 TubeOpen;
// the most light of a great burst with the flash off (Detonated.wide), 0: no end
uniform float TubeMost;
uniform float FxPixel;
const float TUBE_MODE = 52.0 / 127.0;
const int TUBE_NODES = 4;

// What comes of a ball's light to a place c (from the axis, in sigmas) of a wide trail, `to` the unit way to the ball: through the smoke between, and round it from the lit air and ground (the engine's KEY and ROUND_, light.csh)
const float TUBE_ROUND = 0.2;
float tubeLit(vec3 c, float centre, vec3 axis, vec3 to) {
    vec3 side = to - axis * dot(to, axis);
    float f = length(side);
    return mix(TUBE_ROUND, 1.0, exp(-0.42 * tubeOut(c, centre, side / max(f, 1e-4), f)));
}

// Light of the balls at a place of the tube, p from the eye: `wide`, how far the trail is so wide (16 to 48 m) that it has a lit side and a shaded one; folds: what its hollows keep. What the eye sees of thick smoke is its near side: a ball
// behind it lights the far one. `small`, of flames and fireballs: display values (ballAt). `burst`, linear: a great burst's light, by the matter engine's law for its smoke (light.csh, great_ and `beyond`): what the ball gives a wall
// there, held back over TUBE_HELD (BALLLIT) by the light the place stands in. For the lower part of a launch's column is the engine's and the upper a tube's, and they meet: taken for a display value and raised to the power of one, that
// light lost its green and blue, and the tube burnt an even red orange beside grey smoke
// TUBE_WITHIN, and the folds twice: what the engine's picture leaves of it in a wide body (march.csh, WITHIN, pow(fold, 2))
const float TUBE_HELD = 0.12, TUBE_WITHIN = 0.7;
void tubeBalls(vec3 p, vec3 c, float centre, vec3 axis, float wide, float folds, out vec3 small, out vec3 burst) {
    small = vec3(0.0);
    burst = vec3(0.0);
    float open = 0.0;
    for (int i = 0; i < 4; i++) {
        float r = FxBalls[i].w;
        if (r <= 0.0) continue;
        vec3 to, add = ballAt(i, p, to), v = FxBalls[i].xyz - p;
        float great = smoothstep(40.0, 100.0, r), lit = 1.0, calm = 1.0;
        if (wide > 0.0) {
            float shade = tubeLit(c, centre, axis, to);
            lit = mix(1.0, folds * shade, wide);
            calm = mix(1.0, sqrt(min(folds, 1.0)) * shade, wide);
        }
        vec3 falls = FxBallLight[i].rgb * (great * min(r * r / max(dot(v, v), 1e-4), 1.0));
        small += add * (calm * (1.0 - great));
        float most = max(max(falls.r, falls.g), falls.b);
        if (TubeMost > 0.0 && most > TubeMost) {
            falls *= TubeMost / most;
            most = TubeMost;
        }
        burst += falls * lit;
        open += most;
    }
    burst *= mix(1.0, TUBE_WITHIN * folds, wide) * pow(max(open * max(max(tubeAlbedo.r, tubeAlbedo.g), tubeAlbedo.b) / TUBE_HELD, 1.0), -0.6);
}

// The tube's smoke along the ray `way` (unit) up to `world` along it: light in display values, cover; at: how far along the ray it is seen. Its
// smoke is taken at a few places that stand for an equal share of what is seen each, near to far, each with its own clump, shade and light: the law of the
// matter engine's picture (matter/march.csh), with what the engine reads from its cells worked out from the line
vec4 tubeSmoke(vec3 way, float world, float pixel, bool coverOnly, out float at) {
    vec4 ray = tubeRay(tubeA, tubeB, way, world);
    at = ray.z;
    float from = tubeStep(-ray.z / ray.w), to = tubeStep((world - ray.z) / ray.w), ext = mix(tubeAt.w, tubeOn.w, ray.y);
    float depth = ray.x * ext;
    if (depth < 0.0012) return vec4(0.0);
    vec3 line = tubeB.xyz - tubeA.xyz;
    float len = max(length(line), 1e-4);
    vec3 axis = line / len, sunSide = TubeSun - axis * dot(TubeSun, axis), upSide = vec3(0.0, 1.0, 0.0) - axis * axis.y;
    float sunF = length(sunSide), upF = length(upSide);
    sunSide /= max(sunF, 1e-4);
    upSide /= max(upF, 1e-4);
    float torn = mix(tubeLook.x, tubeLook.y, ray.y);
    // presentation: smoke comes out of the flame smooth, its lumps grow with it; a trail one sees through has fewer and softer ones than a dense one
    float wide = mix(tubeA.w, tubeB.w, ray.y), thick = 0.39894228 * ext / max(wide, 1e-4), body = smoothstep(0.2, 1.6, thick);
    float lumps = smoothstep(0.0, 1.0, tubeLook.z) * mix(0.45, 1.0, body);
    // a column of great depth is one lit body, with its lumps as a soft relief upon it: at full strength they lay on it as pebbles
    float calm = 1.0 - 0.55 * smoothstep(3.0, 9.0, thick);
    // presentation: a column with the sun straight along it leans out of its own shade sooner than a straight line would
    float beam = 1.0 - 0.7 * smoothstep(3.0, 9.0, thick) * (1.0 - smoothstep(0.1, 0.7, sunF));
    // a ray aslant goes by several lumps on its way across, and evens out what is shorter: else they show pressed together along the trail, as teeth
    float across = max(length(cross(way, axis)), 0.12), slant = sqrt(1.0 - min(across * across, 1.0)) / across, blur = pixel / across, lean = min(slant, 3.0);
    int nodes = TUBE_NODES;
    if (tubeLook.w <= 0.0 || mix(tubeA.w, tubeB.w, ray.y) < 0.6 * pixel * ray.z) nodes = 1;
    // how the smoke throws the sun's light on: forward and a little back, wider with each bounce
    float ct = dot(way, TubeSun), g = 0.62;
    vec4 phase = vec4(0.0);
    for (int o = 0; o < 4; o++) {
        phase[o] = mix((1.0 - g * g) / pow(1.0 + g * g - 2.0 * g * ct, 1.5), 0.91 / pow(1.09 + 0.6 * ct, 1.5), 0.4) * 0.25;
        g *= 0.5;
    }
    // what of each light the matter seen has, summed up over its places: the sun's beam, the open sky's, the sunlit ground's, all of it
    float gives = dot(tubeAlbedo, vec3(0.3333333)), kept = gives;
    for (int o = 0; o < 4; o++) {
        phase[o] *= kept;
        kept *= 0.78 * gives;
    }
    // a low sun leaves the half of the sky behind it bright and the other dim, and smoke in its own shade looks at the dim one
    float dim = 0.6 * clamp(1.2 - 2.0 * TubeSun.y, 0.0, 1.0) * smoothstep(0.0, 0.05, TubeSun.y) * TubeSunC.g / (TubeSunC.g + TubeSkyC.g + 1e-4);
    vec4 sum = vec4(0.0);
    // each place stands for an equal share of what is seen, not of the smoke: by shares of the smoke the first one lay deep in a dense column, in its own shade
    float through = 1.0, full = 1.0 - exp(-depth), begin = 0.0, folds = 0.0;
    for (int i = 0; i < TUBE_NODES; i++) {
        if (i >= nodes) break;
        float reached = -log(1.0 - full * (float(i) + 0.5) / float(nodes)), end = depth;
        if (i < nodes - 1) end = -log(1.0 - full * (float(i) + 1.0) / float(nodes));
        float layer = max(end - begin, 0.0);
        begin = end;
        float s = ray.z + ray.w * tubeBack(clamp(from + (to - from) * min(reached / depth, 1.0), 1e-4, 0.9999));
        vec3 x = way * s - tubeA.xyz;
        float run = dot(x, axis), q = clamp(run / len, 0.0, 1.0), sigma = mix(tubeA.w, tubeB.w, q);
        vec3 c = (x - axis * run) / sigma;
        float out2 = dot(c, c), beyond = (run - len * q) / sigma, centre = mix(tubeAt.w, tubeOn.w, q) * 0.39894228 / sigma, width = 2.355 * sigma;
        vec3 noise = vec3(0.0);
        if (nodes > 1) noise = tubeNoise(TubeNoise, tubeAt.xyz + tubeOn.xyz * q + x - axis * (len * q), width, blur * s + 0.09 * slant * width * (1.0 - 0.8 * torn * (1.0 - smoothstep(1.5, 4.0, slant))) + 0.15 * (1.0 - body) * (1.0 - torn) * width, tubeLook.z, TubeSun);
        float detail = pow(max(noise.z, 1e-4), 1.0 / (1.0 + lean)) * tubeLook.w, rough = tubeRough(out2 + beyond * beyond) * (1.0 + 0.25 * lean) * lumps * detail;
        float part = tubeEvened(layer, tubeUneven(torn, rough, detail)) * tubeClump(torn, rough, noise.x, detail), cover = through * (1.0 - exp(-part));
        if (coverOnly) {
            sum.w += cover * s;
            through -= cover;
            continue;
        }
        // the lump's own shade: more or less matter on the way to the sun, over a fifth of the trail's width; a hollow lies in its lumps' shade
        float held = min(centre * 0.0798 / sigma * width * exp(-0.5 * out2), 1.5), more = 1.3 * rough * noise.y * 0.25 * width * held, pit = 0.8 * max(-noise.x, 0.0) * detail * held;
        more *= 1.2 / (1.2 + abs(more));
        more *= calm;
        pit *= calm;
        float sun = tubeOut(c, centre, sunSide, sunF) * beam;
        sun = max(sun + more, 0.25 * sun) + 0.9 * pit;
        float open = (0.28 * exp(-0.42 * tubeOut(c, centre, upSide, upF)) + 0.72 * exp(-0.3 * centre * exp(-0.5 * out2))) * min(exp(-0.4 * more - 0.6 * pit), 1.2);
        folds += cover * min(exp(-0.4 * more - 1.6 * pit), 1.1);
        sum += cover * vec4(dot(phase, exp(-sun * vec4(1.0, 0.4, 0.16, 0.064))), open * (1.0 - dim * (1.0 - exp(-sun))),
                exp(-0.42 * tubeOut(c, centre, -upSide, upF)), s);
        through -= cover;
    }
    float cover = 1.0 - through;
    at = sum.w / max(cover, 1e-5);
    if (coverOnly) return vec4(0.0, 0.0, 0.0, cover);
    // the light of flames and fireballs, at the place the smoke is seen: one for a whole piece lit pieces by the flame alone, as clots
    vec3 place = way * at - tubeA.xyz;
    float run = dot(place, axis), q = clamp(run / len, 0.0, 1.0), sigma = mix(tubeA.w, tubeB.w, q);
    vec3 lamps = tubeGlow + tubeSky * TubeOpen, fire, burst;
    tubeBalls(way * at, (place - axis * run) / sigma, mix(tubeAt.w, tubeOn.w, q) * 0.39894228 / sigma, axis, smoothstep(16.0, 48.0, 2.355 * wide), folds / max(cover, 1e-5), fire, burst);
    vec3 glow = tubeGlow + max(pow(pow(lamps, vec3(0.4545455)) + fire / max(1.0, dot(fire, LUMA)), vec3(2.2)) - lamps, vec3(0.0)) + burst;
    vec3 soft = tubeAlbedo / (1.25 - 0.25 * tubeAlbedo), below = TubeSunC * max(TubeSun.y, 0.0) / 1.6 + TubeSkyC;
    vec3 white = mix(vec3(1.0), TubeWhite, smoothstep(TUBE_PALE.x, TUBE_PALE.y, tubeAlbedo.g));
    vec3 light = tubeSky * white * (tubeAlbedo / max(gives, 1e-3) * 1.7 * TubeSunC * sum.x + soft * 1.35 * (TubeSkyC * sum.y + below * (vec3(0.20, 0.19, 0.14) * sum.z
            + vec3(0.030, 0.024, 0.017) * cover))) + soft * glow * cover;
    return vec4(tubeShown(light * tubeVeil.a + tubeVeil.rgb * cover, cover), cover);
}

void main() {
    vec2 dx = dFdx(texCoord0), dy = dFdy(texCoord0);
    if (otherPass()) discard;
    bool isTube = abs(nearest - TUBE_MODE) < 0.004;
    vec4 tex = vec4(0.0);
    vec3 placeAt = eyeAt;
    float viewAt = viewDistance;
    if (isTube) {
        float ahead = length(eyeAt), slant = ahead / max(viewDistance, 1e-4), world = 1e7, at = 0.0;
        vec3 way = eyeAt / ahead;
        if (FxScene > 0.5) {
            world = pallScene(texture(Sampler1, gl_FragCoord.xy * FxGlowPass.y / ScreenSize).r);
            if (pallHand(world)) discard;
            world *= slant;
        }
        // the glow pass takes of smoke only what it hides
        tex = tubeSmoke(way, world, FxPixel * FxGlowPass.y, FxGlowPass.x > 0.5, at);
        if (tex.a < 0.001) discard;
        placeAt = way * at;
        viewAt = at / slant;
    }
    layerPixel(dx, dy, isTube, tex, placeAt, viewAt);
}
