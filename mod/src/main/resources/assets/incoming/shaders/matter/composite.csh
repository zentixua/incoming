#version 430 core
// The half-resolution picture against the frame's own depth, and the matter's shadow on the world. O: light to add and the share
// of the frame kept; OS: the share of its daylight each world pixel keeps.
layout(local_size_x = 8, local_size_y = 8) in;
layout(rgba16f, binding = 0) uniform writeonly image2D O;
layout(r8, binding = 1) uniform writeonly image2D OS;
layout(binding = 0) uniform sampler2D DIST;
layout(binding = 1) uniform sampler2D PIC;
layout(binding = 2) uniform sampler2D AUX;
layout(binding = 3) uniform sampler2D SHADOW;
uniform vec3 EYE, SUN, SU, SV; uniform mat4 RAYS; uniform vec4 PIX, AT; uniform float SUNSHARE;
void main() {
    ivec2 q = ivec2(gl_GlobalInvocationID.xy); if (any(greaterThanEqual(vec2(q), PIX.xy))) return;
    ivec2 n = textureSize(PIC, 0); vec2 uv = (vec2(q) + .5) / PIX.xy, f = uv * vec2(n) - .5, b = floor(f); f -= b;
    float e = min(texelFetch(DIST, q, 0).x, 12000.), s = 0.; vec4 c = vec4(0);
    for (int k = 0; k < 4; k++) {
        ivec2 o = ivec2(k & 1, k >> 1), p = clamp(ivec2(b) + o, ivec2(0), n - 1); vec2 a = texelFetch(AUX, p, 0).xy, g = mix(1. - f, f, vec2(o));
        // another surface behind matters only as far as the matter reaches it
        float far_ = abs(a.y - e) / (.04 * e + .3), w = (g.x * g.y + 1e-4) / (1. + pow(far_, 4.) * smoothstep(.35, .9, a.x / min(a.y, e)));
        c += w * texelFetch(PIC, p, 0); s += w;
    }
    imageStore(O, q, c / s);
    float kept = 1.;
    if (e < 11000. && AT.w > 0.) {
        vec4 r = RAYS * vec4(uv * 2. - 1., 1., 1.); vec3 p = EYE + normalize(r.xyz / r.w) * e - AT.xyz; vec2 h = vec2(dot(p, SU), dot(p, SV)) / AT.w;
        if (all(lessThan(abs(h), vec2(1)))) {
            vec4 m = textureLod(SHADOW, h * .5 + .5, 0.); float w = AT.w - dot(p, SUN);
            float tau = m.z * clamp((w - m.x) / (m.y - m.x), 0., 1.) * smoothstep(1., .92, max(abs(h.x), abs(h.y)));
            kept = 1. - SUNSHARE * (1. - exp(-.42 * tau));
        }
    }
    imageStore(OS, q, vec4(kept));
}
