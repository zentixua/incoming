#include common
#include page
// For the log (MatterSight): what the solver holds before the eye against what the picture shows of it. A few rays read the solver's own volumes through the
// pages, and nothing the picture is made with: no links between bricks, no list of what holds matter, no box round it, no light.
layout(local_size_x = 8, local_size_y = 8) in;
layout(binding = 0) uniform sampler2D DIST;
layout(binding = 1) uniform sampler2D PIC;                    // the finished half-resolution picture
layout(binding = 2) uniform sampler3D S;
layout(binding = 3) uniform sampler3D S2;
layout(std430, binding = 3) buffer Sums { uint sum[]; };      // rays | thousandths of cover: all there is, before the world, in the picture | rays with matter the picture lacks | rays before the world that end within 2 m
uniform mat4 RAYS; uniform vec3 EYE; uniform vec2 RAYED, PART;        // PART: of the texture that the picture fills
#include reach
void main() {
    vec2 uv = (vec2(gl_GlobalInvocationID.xy) + .5) / RAYED; vec4 r = RAYS * vec4(uv * 2. - 1., 1., 1.); vec3 d = normalize(r.xyz / r.w);
    ivec2 full = textureSize(DIST, 0); float end = min(reach(texelFetch(DIST, clamp(ivec2(uv * vec2(full)), ivec2(0), full - 1), 0).x, d), REACH);
    float t = .3, all_ = 0., before = 0.;
    for (int n = 0; n < 360 && before < 12.; n++) {              // out to 12 km and farther
        float s = t * .03; vec3 p = EYE + d * (t + .5 * s); int k = finest(0, p);
        if (k >= 0) { vec3 x = atlas(k, p); float e = (dot(textureLod(S, x, 0.).xyz, vec3(1)) + dot(textureLod(S2, x, 0.).xy, vec2(1))) * s; all_ += e; if (t < end) before += e * min((end - t) / s, 1.); }
        t += s;
    }
    float is = 1. - exp(-before), shown = 1. - textureLod(PIC, uv * PART, 0.).a;
    atomicAdd(sum[0], 1u); atomicAdd(sum[1], uint((1. - exp(-all_)) * 1000.)); atomicAdd(sum[2], uint(is * 1000.)); atomicAdd(sum[3], uint(clamp(shown, 0., 1.) * 1000.));
    if (is > .4 && shown < .4 * is) atomicAdd(sum[4], 1u); if (end < 2.) atomicAdd(sum[5], 1u);
}
