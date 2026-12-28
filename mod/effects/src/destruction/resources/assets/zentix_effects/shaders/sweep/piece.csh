#version 430 core
// Where every piece is now, from the time since the front passed it alone: nothing is kept from frame to frame, so a burst of any age can be shown at once.
layout(local_size_x = 64) in;

struct Slab { vec4 at; vec4 blow; vec4 own; vec4 wild; };   // middle, half diagonal | distance, m2/kg, openness, ground | hash, kind, half height, hash | smooth field, 1: of a tower
struct Piece { vec4 at; vec4 own; };                         // middle, least half | slab and how much farther than its half diagonal it reaches, hash, half height, half diagonal
struct Pose { vec4 at; vec4 turn; vec4 look; };              // middle now, stage (3: not to be drawn) | quaternion | openness to the sky, size, why it is hidden (1: behind things, 2: in smoke), farthest thing before it

layout(std430, binding = 8) readonly buffer Slabs { Slab slabs[]; };
layout(std430, binding = 9) readonly buffer Pieces { Piece pieces[]; };
layout(std430, binding = 10) writeonly buffer Poses { Pose poses[]; };
layout(std430, binding = 11) readonly buffer Laws { vec4 law[]; };
layout(binding = 0) uniform sampler2D ground;

// what is seen this frame, in groups of 64: a box and which group of its own; boxes: first piece, pieces, first slab, first face | faces, middle of the event to its corner
layout(std430, binding = 14) readonly buffer Groups { uvec2 groups[]; };
layout(std430, binding = 15) readonly buffer Boxes { uvec4 boxes[]; };
uniform int from;
uniform float now, range;
uniform vec3 burst;        // from the middle of the event
uniform ivec2 groundAt;    // of the middle of the event in its far cell, blocks
uniform float groundY;
uniform float force;       // presentation: how much more a wall takes of the blow than its weight says

const float G = 9.81;
// presentation: from afar the true fall of a tower looks like hanging in the air: by so much faster
const float HEAVY = 1.8;
// close to the burst the wind is far faster than the game's front: what flies must not be there before it, m/s
const float FASTEST = 60;

float hash(float a, float b) { return fract(sin(a * 127.1 + b * 311.7) * 43758.5453); }
vec3 turn(vec4 q, vec3 v) { return v + 2 * cross(q.xyz, cross(q.xyz, v) + q.w * v); }
vec4 mul(vec4 a, vec4 b) { return vec4(a.w * b.xyz + b.w * a.xyz + cross(a.xyz, b.xyz), a.w * b.w - dot(a.xyz, b.xyz)); }
vec4 quat(vec3 axis, float angle) { return vec4(axis * sin(angle * .5), cos(angle * .5)); }

float floorAt(vec3 p, float other) {
    // a cell a block near the middle, below it in the same picture a cell eight blocks
    int side = textureSize(ground, 0).x;
    ivec2 t = ivec2(floor(p.xz)) + side / 2;
    if (any(lessThan(t, ivec2(0))) || any(greaterThanEqual(t, ivec2(side)))) {
        t = ivec2(floor((p.xz + vec2(groundAt)) / 8.)) + side / 2;
        if (any(lessThan(t, ivec2(0))) || any(greaterThanEqual(t, ivec2(side)))) return other;
        t.y += side;
    }
    float h = texelFetch(ground, t, 0).r;
    h -= groundY;
    // the top of a wall still standing is no floor for what lies beside it lower down
    return h < -9000 || h > p.y + 1.5 ? other : h;
}

vec4 lawAt(float d) {
    // all floats: NVIDIA takes no int between two of them
    float last = float(law.length() - 1), a = clamp(d / range * last, 0., last - .001);
    return mix(law[int(a)], law[int(a) + 1], fract(a));
}

// the last picture: what it showed is as good as what this one will, but for a frame's movement
uniform bool hides;
layout(binding = 1) uniform sampler2D farthest;   // hide.csh
layout(binding = 2) uniform sampler3D smoke;      // light and share seen before a distance: matter's front.glsl
uniform mat4 was;          // from a place off its eye to its square
uniform vec3 wasEye;       // from the middle of the event
uniform vec2 wasSize;      // pixels
uniform float wasPixels;   // of a block a block away
uniform float smokes;      // share of the smoke shown, 0: none
const float MARGIN = 4;

// a level that differs from piece to piece: not every driver takes it as an argument (llvmpipe reads the first one's for all)
float farAt(ivec2 q, int l) {
    return l == 0 ? texelFetch(farthest, q, 0).r : l == 1 ? texelFetch(farthest, q, 1).r : l == 2 ? texelFetch(farthest, q, 2).r : texelFetch(farthest, q, 3).r;
}

vec2 why = vec2(0);        // for the lab

bool hidden(vec3 at, float r) {
    vec3 d = at - wasEye;
    vec4 c = was * vec4(d, 1);
    float w = max(c.w, r + 4), wide = r * wasPixels / w + MARGIN;
    vec2 uv = c.xy / w * .5 + .5, pixel = uv * wasSize;
    if (c.w < r + 4 || any(lessThan(pixel, vec2(wide))) || any(greaterThan(pixel, wasSize - wide))) return false;
    int l = clamp(int(ceil(log2(wide / 8.))), 0, 3);
    ivec2 q = ivec2(pixel) >> l + 3, last = (textureSize(farthest, 0) >> l) - 1;
    vec3 to = vec3(uv, (log2(max(0., length(d) - r) + 1.) * 31. / 12. + .5) / 37.);
    vec2 side = (vec2(16.) + wide) / wasSize;
    float far = 0., seen = 0.;
    for (int i = 0; i < 9; i++) {
        ivec2 o = ivec2(i % 3, i / 3) - 1;
        far = max(far, farAt(clamp(q + o, ivec2(0), last), l));
        seen = max(seen, textureLod(smoke, to + vec3(vec2(o) * side, 0.), 0.).a);
    }
    bool behind = wide <= 64. && c.w - r > far * 1.005 + .5, smoked = smokes >= 1. && seen < .004;
    why = vec2(behind ? 1. : smoked ? 2. : 0., far);
    return behind || smoked;
}

struct Flight { vec3 move; vec3 speed; vec3 axis; float spin; };

// the slab as one body, t after the front reached it
Flight flight(Slab s, float t, vec4 w, vec3 away, float up, float g) {
    float k = s.blow.y * s.blow.z * force, U = w.y, tp = w.z;
    float hit = 2 * w.w * .035 * k, a = .5 * 1.2 * 1.3 * k * U * U;
    float x = min(t / tp, 1.), e = exp(-2 * x);
    float V = a * tp * (e * (-.5 * x * x + .5 * x - .25) + .25), D = a * tp * tp * (e * (.25 * x * x + .125) - .125 + .25 * x);
    D += V * max(0., t - tp);
    float v = hit + V, c = 1 / (1 + v / (.8 * min(U, FASTEST) + .1));
    vec3 side = vec3(s.wild.x, 0, s.wild.z);
    Flight f;
    f.move = away * (hit * t + D) * c + side * (hit * t + D) * c * .22 + vec3(0, up * t - .5 * g * t * t, 0);
    f.speed = (away + side * .22) * v * c + vec3(0, up - g * t, 0);
    f.axis = normalize(cross(vec3(0, 1, 0), away) + s.wild.xyz * .7 + vec3(1e-3));
    f.spin = (.12 + .16 * v * c / max(1., s.at.w * .5)) * (s.own.x > .25 ? 1 : -.6);
    return f;
}

void put(int i, Pose o, float r) {
    if (hides && hidden(o.at.xyz, r)) o.at.w = 3;
    o.look.zw = why;
    poses[i] = o;
}

void main() {
    uvec2 g64 = groups[from + int(gl_WorkGroupID.x)];
    uvec4 box = boxes[g64.x * 2u];
    uint own = g64.y * 64u + gl_LocalInvocationID.x;
    if (own >= box.y) return;
    int i = int(box.x + own);
    vec3 origin = uintBitsToFloat(boxes[g64.x * 2u + 1u].yzw);       // of the box, from the middle of the event
    Piece p = pieces[i];
    Slab s = slabs[int(box.z) + int(p.own.x)];
    float reach = p.own.w * (1. + fract(p.own.x));
    vec4 w = lawAt(s.blow.x);
    bool glass = s.own.y > .5;
    float seed = p.own.y;
    // behind other walls the blow comes a moment later, and nothing lets go at quite the same time
    float t = now - w.x - (glass ? s.own.x * .05 : s.own.x * .10 + (1 - s.blow.z) * .16);
    Pose o;
    o.look = vec4(0, 1, 0, 0);
    o.turn = vec4(0, 0, 0, 1);
    o.at = vec4(origin + p.at.xyz, 0);
    if (t <= 0) { put(i, o, reach); return; }

    vec3 middle = origin + s.at.xyz, away = middle - burst;
    away.y = 0;
    away = normalize(away + vec3(1e-3, 0, 0));
    float fallback = origin.y + s.blow.w;
    // how violent: from a house that sinks where it stands to one that is blown off its place
    Flight f0 = flight(s, .3, w, away, 0, 0);
    float v = length(f0.speed);
    float tower = s.wild.w, heavy = G * mix(1., HEAVY, tower);
    float g = heavy * mix(mix(.62, 1., tower), 1., smoothstep(2., 9., v)), up = v * (.05 + .22 * max(0., s.wild.y + (s.own.w - .5) * .6)) * s.blow.z * (1 - tower);
    // when the slab comes down on what lies below, or cracks before
    vec3 drift = away * v * .5;
    float down = 0;
    for (int n = 0; n < 3; n++) {
        float h = middle.y - s.own.z * .8 - floorAt(middle + drift, fallback);
        down = (up + sqrt(max(0., up * up + 2 * g * max(0., h)))) / g;
        drift = flight(s, down, w, away, 0, 0).move;
    }
    // a tower's sections shed piece after piece as they come down
    float cracks = glass ? 0 : .22 + s.own.w * 1.3 / (1 + v * .12), first = cracks + (glass ? 0. : tower * .5);
    cracks = first + tower * (glass ? 0. : 4. * hash(seed, 8));
    float whole = min(down, cracks);
    Flight f = flight(s, min(t, whole), w, away, up, g);
    float ts = min(t, whole);
    vec4 q = quat(f.axis, f.spin * ts * ts / (ts + .25));
    vec3 arm = turn(q, p.at.xyz - s.at.xyz);
    o.look.x = clamp(t * 2.5, 0., 1.);
    if (t < whole) {
        o.at = vec4(middle + f.move + arm, t < first ? 1 : 2);
        o.turn = q;
        put(i, o, reach);
        return;
    }
    // apart: every piece for itself
    float u = t - whole;
    vec3 from = middle + f.move + arm;
    vec3 r = vec3(hash(seed, 1), hash(seed, 2), hash(seed, 3)) * 2 - 1;
    vec3 go = f.speed + cross(f.axis * f.spin, arm);
    bool landed = down <= cracks;
    float energy = landed ? abs(f.speed.y) : 0;
    if (landed) go.y *= -.12 * hash(seed, 4);
    go += r * (glass ? 2.5 + .10 * v : .5 + .13 * v + .24 * energy) * vec3(1, .6, 1);
    vec3 axis = normalize(r.yzx + vec3(1e-3));
    float spin = (1.2 + .25 * v + .2 * energy) * (.4 + hash(seed, 5)) / max(.6, p.own.w * .7);
    float rest = mix(p.at.w, p.own.w, .25);
    float lands = 0;
    for (int n = 0; n < 3; n++) {
        float drop = max(0., from.y - rest - floorAt(from + go * lands, fallback));
        lands = (go.y + sqrt(max(0., go.y * go.y + 2 * heavy * drop))) / heavy;
    }
    lands = max(lands, .01);
    float a = min(u, lands);
    vec3 at = from + go * a - vec3(0, .5 * heavy * a * a, 0);
    float angle = spin * a;
    float stays = glass ? .3 : 1.4 + 2.6 * hash(seed, 6);
    if (u > lands) {
        // one low bounce, then it slides to a stop
        float hits = max(0., heavy * lands - go.y), hop = .2 * hits * hash(seed, 7), air = 2 * hop / heavy, b = min(u - lands, air);
        vec3 lies = at + vec3(go.x, 0, go.z) * (.4 * air + .0625);
        at += vec3(go.x, 0, go.z) * .4 * b + vec3(0, hop * b - .5 * heavy * b * b, 0);
        float slide = max(0., u - lands - air);
        at += vec3(go.x, 0, go.z) * .25 * (1 - exp(-4 * slide)) / 4;
        angle += spin * .6 * (b + (1 - exp(-6 * slide)) / 6);
        // slid over an edge: down to what is below, never left in the air
        float below = max(0., at.y - rest - floorAt(lies, fallback));
        at.y -= min(below, .5 * heavy * slide * slide);
        // the ruin under it is the true one: what lies on it goes down into it under the dust
        float over = slide - stays;
        if (over > 0) at.y -= over * (rest * 2 + .4) / 1.6;
        if (over > 1.6) { o.at.w = 3; poses[i] = o; return; }
    }
    o.at = vec4(at, 2);
    o.turn = mul(quat(axis, angle), q);
    if (glass) o.look.y = max(.45, 1 - .55 * min(1., u * 4));
    put(i, o, reach);
}
