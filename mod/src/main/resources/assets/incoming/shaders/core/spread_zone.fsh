#version 150

// The zone in the sight (client/aim/SpreadZone), laid on the land by the frame's distance picture (Sampler0, SceneDepth: g), far land of Voxy and
// Distant Horizons included. What only stands over the land is looked through: a pixel higher than what is firm in its column (Sampler1, SpreadGround)
// takes the place its ray meets the firm land at, so a crown, a pole or a wire bears the mark of the ground behind it and the zone keeps one round
// edge. Where nothing is known of the ground, the pixel's own place counts.
uniform sampler2D Sampler0;
// firm tops, a texel a column; under -32000: unknown
uniform sampler2D Sampler1;
// the highest of 8x8 of them; over 32000: one of them unknown
uniform sampler2D Sampler2;

uniform mat4 InvProj;
uniform mat4 InvView;
// xy: the middle (x, z) from the camera, blocks; z: radius; w: half the edge's width, pixels
uniform vec4 Zone;
// xz: the ground map's corner from the camera, blocks; y: the camera's height; w: the map's side, 0: none
uniform vec4 Ground;
// height of the clouds: nothing over it is land
uniform float Clouds;
// 0..1: the zone comes up
uniform float Shown;
uniform vec4 Tint;
uniform vec4 Edge;

out vec4 fragColor;

const float OUTSIDE = -1.0e6;
const float UNKNOWN = -32000.0;
// a surface this far over the firm top still is it, blocks. Little: a ray that starts just over the top meets it at once, and a step here would show in grass
const float LIES = 0.02;
// into the next column past its border, blocks along the axis
const float OVER = 1.0e-3;

vec3 unproject(vec2 ndc, float z) {
    vec4 v = InvProj * vec4(ndc, z, 1.0);
    return v.xyz / v.w;
}

float firm(vec2 cell) {
    return texelFetch(Sampler1, ivec2(cell), 0).r;
}

// a pixel's ray from o, a block along the view's axis at a time; its start is that far along the axis already
vec3 ray(ivec2 px, ivec2 size, out vec3 o, out float start) {
    vec2 ndc = (vec2(px) + 0.5) / vec2(size) * 2.0 - 1.0;
    vec3 n = unproject(ndc, -1.0);
    vec3 f = unproject(ndc, 1.0);
    o = (InvView * vec4(n, 1.0)).xyz;
    start = -n.z;
    return (InvView * vec4(n + (f - n) / (n.z - f.z), 1.0)).xyz - o;
}

// how far along the view's axis the place lies that zone() found last, blocks
float found = 0.0;

bool offMap(vec3 at) {
    return Ground.w < 1.0 || at.x < 0.0 || at.z < 0.0 || at.x >= Ground.w || at.z >= Ground.w;
}

// how far inside the edge the place seen at a pixel lies, blocks; OUTSIDE: no land there
float zone(ivec2 px, ivec2 size) {
    vec2 seen = texelFetch(Sampler0, px, 0).rg;
    vec3 o;
    float start;
    vec3 way = ray(px, size, o, start);
    // from the map's corner, blocks; heights of the world
    vec3 from = vec3(o.x - Ground.x, o.y + Ground.y, o.z - Ground.z);
    vec3 at = from + way * (seen.g - start);
    bool off = offMap(at);
    float top = UNKNOWN;
    if (!off) top = firm(at.xz);
    if (seen.r > seen.g && (off || at.y < top - 1.3)) {
        // a window, or a cloud before the land: what is behind it counts. Water is the top of its column
        seen.g = seen.r;
        at = from + way * (seen.g - start);
        off = offMap(at);
        top = UNKNOWN;
        if (!off) top = firm(at.xz);
    }
    found = seen.g;
    if (seen.g > 1.0e8) return OUTSIDE;
    vec2 middle = Zone.xy - Ground.xz;
    float own = Zone.z - length(at.xz - middle);
    if (off) return own;
    if (top <= UNKNOWN) {
        // clouds that the far land's mod draws lie over the zone too
        if (at.y > Clouds) return OUTSIDE;
        return own;
    }
    if (at.y <= top + LIES) return own;
    // the ray goes on, over whole cells of 8 where it passes above them all, else column by column
    vec2 ahead = step(vec2(0.0), way.xz);
    vec2 slow = max(abs(way.xz), vec2(1.0e-7));
    float s = 0.0;
    float wide = 8.0;
    for (int i = 0; i < 320; i++) {
        vec3 q = at + way * (s + OVER);
        if (q.x < 0.0 || q.z < 0.0 || q.x >= Ground.w || q.z >= Ground.w) return OUTSIDE;
        vec2 cell = floor(q.xz / wide);
        vec2 left = abs((cell + ahead) * wide - q.xz) / slow;
        float go = min(left.x, left.y);
        float low = min(q.y, q.y + way.y * go);
        if (wide > 4.0) {
            if (low > texelFetch(Sampler2, ivec2(cell), 0).r) {
                s += go + OVER;
            } else {
                wide = 1.0;
            }
        } else {
            float h = firm(cell);
            if (h <= UNKNOWN) {
                // land nobody has read, past what is known to stand over the ground: the ray ends there. The crown's own place would bear a second edge along a ridge
                found = seen.g + s;
                return Zone.z - length(at.xz + way.xz * s - middle);
            }
            if (low <= h) {
                // from above onto the top, or into its side
                float down = 0.0;
                if (q.y > h) down = (h - q.y) / way.y;
                found = seen.g + s + down;
                return Zone.z - length(at.xz + way.xz * (s + down) - middle);
            }
            s += go + OVER;
            vec2 next = floor((at.xz + way.xz * (s + OVER)) / 8.0);
            if (any(notEqual(next, floor(cell / 8.0)))) wide = 8.0;
        }
    }
    return OUTSIDE;
}

// change to the neighbour on the same surface: of two, the one nearer to what is here; none where both are no land
float change(float here, float a, float b) {
    float d = min(abs(a - here), abs(b - here));
    if (d > 1.0e5) d = 0.0;
    return d;
}

void main() {
    ivec2 size = textureSize(Sampler0, 0);
    ivec2 px = ivec2(gl_FragCoord.xy);
    float here = zone(px, size);
    if (here <= OUTSIDE) discard;
    float along = found;
    // light all over, stronger towards the edge: what is aimed at stays clear
    float near = 1.0 - clamp(here / max(0.4 * Zone.z, 1.0), 0.0, 1.0);
    float tint = 0.0;
    if (here >= 0.0) tint = Tint.a * mix(0.4, 1.0, near * near);
    vec4 c = vec4(Tint.rgb * tint, tint);
    // the edge keeps its width on the screen: its distance in pixels by how fast the place changes over them
    vec3 o;
    float start;
    vec3 way = ray(px, size, o, start);
    vec3 beside = ray(px + ivec2(1, 0), size, o, start);
    // the most a pixel is on the ground, with room for a wall seen along itself: farther from the edge there is nothing of it
    float foot = along * length(beside - way) / max(abs(way.y) / length(way), 0.002);
    ivec2 last = size - 1;
    if (abs(here) < 4.0 * (2.2 * Zone.w + 1.0) * foot) {
        float dx = change(here, zone(clamp(px + ivec2(1, 0), ivec2(0), last), size), zone(clamp(px - ivec2(1, 0), ivec2(0), last), size));
        float dy = change(here, zone(clamp(px + ivec2(0, 1), ivec2(0), last), size), zone(clamp(px - ivec2(0, 1), ivec2(0), last), size));
        float away = abs(here) / max(length(vec2(dx, dy)), 1.0e-5);
        float rim = 1.0 - smoothstep(2.2 * Zone.w - 0.5, 2.2 * Zone.w + 0.5, away);
        float line = 1.0 - smoothstep(Zone.w - 0.5, Zone.w + 0.5, away);
        c = mix(c, vec4(0.0, 0.0, 0.0, 1.0), 0.7 * rim);
        c = mix(c, vec4(Edge.rgb, 1.0), Edge.a * line);
    }
    c *= Shown;
    if (c.a < 0.004) discard;
    fragColor = c;
}
