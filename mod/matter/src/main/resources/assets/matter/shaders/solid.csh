#include common
// Draws the moving solids over the openness the blocks leave, and gives the air at the faces they take their speed. As for blocks, a face is shut where a line
// between the middle planes of its two cells is: so one thinner than a cell shuts it too. A box stands at every moment of its way through the step.
layout(local_size_x = 6, local_size_y = 6, local_size_z = 6) in;    // 27 groups: the brick with its apron
layout(rgba16f, binding = 0) uniform image3D O;
layout(rgba8, binding = 1) uniform image3D OPEN;
layout(rgba8, binding = 2) uniform image3D TAKEN;                   // w: 1 where the cell's middle is in a body at the end of the step
layout(std430, binding = 7) readonly buffer Solids { int d[]; };    // entries: brick, 1: OPEN is the blocks' own, a list's place and length for each group; boxes of 24 numbers; lists
const int LINES = 4;
vec4 row(int i) { return intBitsToFloat(ivec4(d[i], d[i + 1], d[i + 2], d[i + 3])); }
void main() {
    int g = int(gl_WorkGroupID.x), e = 56 * (g / 27), bi = d[e]; g %= 27; int from = d[e + 2 + 2 * g], n = d[e + 3 + 2 * g];
    ivec3 c = ivec3(gl_LocalInvocationID) + 6 * ivec3(g % 3, g / 3 % 3, g / 9) - 1, t = tex(bi, c); vec3 h = CELL[br[bi].org.w], mid = pos(bi, vec3(c) + .5);
    vec4 a = imageLoad(OPEN, t), was = d[e + 1] == 1 ? vec4(0) : imageLoad(TAKEN, t); vec3 free = min(a.xyz + was.xyz, 1.); vec4 took = vec4(0), u = imageLoad(O, t);
    vec3 speed[3], shut = vec3(0); vec3 weight = vec3(0); speed[0] = speed[1] = speed[2] = vec3(0); float line[3 * LINES * LINES]; bool near = false;
    for (int k = 0; k < n; k++) {
        int b = d[from + k]; vec4 r0 = row(b), r1 = row(b + 4), r2 = row(b + 8), half_ = row(b + 12);
        mat3 R = transpose(mat3(r0.xyz, r1.xyz, r2.xyz)); vec3 o = R * mid + vec3(r0.w, r1.w, r2.w);     // the cell's middle in the box's frame
        if (any(greaterThan(abs(o), half_.xyz + abs(R[0]) * h.x + abs(R[1]) * h.y + abs(R[2]) * h.z))) continue;
        if (!near) { near = true; for (int i = 0; i < 3 * LINES * LINES; i++) line[i] = 0.; }
        if (half_.w > 0. && all(lessThan(abs(o), half_.xyz))) took.w = 1.;
        vec3 v0 = row(b + 16).xyz, w = row(b + 20).xyz;
        for (int x = 0; x < 3; x++) {
            if (free[x] <= 0.) continue;
            int y = (x + 1) % 3, z = (x + 2) % 3; vec3 face = o - R[x] * .5 * h[x], way = R[x]; way += vec3(lessThan(abs(way), vec3(1e-7))) * 1e-7; vec3 inv = 1. / way; float sum = 0.;
            for (int i = 0; i < LINES * LINES; i++) {
                vec3 p = face + R[y] * h[y] * ((float(i % LINES) + .5) / float(LINES) - .5) + R[z] * h[z] * ((float(i / LINES) + .5) / float(LINES) - .5);
                vec3 p0 = (-half_.xyz - p) * inv, p1 = (half_.xyz - p) * inv, lo = min(p0, p1), hi = max(p0, p1); float in_ = max(lo.x, max(lo.y, lo.z)), out_ = min(hi.x, min(hi.y, hi.z));
                if (out_ <= in_) continue;
                // half of a thin one, or half a cell of a thick one, on a line shuts it: of two faces one after the other one is always shut
                float s = clamp((min(out_, .5 * h[x]) - max(in_, -.5 * h[x])) / (.5 * min(h[x], out_ - in_)), 0., 1.); sum += s; line[16 * x + i] = max(line[16 * x + i], s);
            }
            if (sum > 0.) { vec3 q = mid; q[x] -= .5 * h[x]; speed[x] += sum * (v0 + cross(w, q)); weight[x] += sum; }
        }
    }
    if (near) for (int x = 0; x < 3; x++) if (weight[x] > 0.) { float s = 0.; for (int i = 0; i < LINES * LINES; i++) s += line[16 * x + i]; shut[x] = s / float(LINES * LINES); }
    // in whole bytes: what is left and what is taken are the blocks' share again to the last bit
    vec3 whole = floor(free * 255. + .5), rest = floor(whole * (1. - shut) + .5); took.xyz = (whole - rest) / 255.;
    imageStore(OPEN, t, vec4(rest / 255., a.w)); imageStore(TAKEN, t, took);
    if (any(greaterThan(took.xyz, vec3(0)))) { for (int x = 0; x < 3; x++) if (took[x] > 0.) u[x] = mix(u[x], speed[x][x] / weight[x], took[x] / free[x]); imageStore(O, t, u); }
}
