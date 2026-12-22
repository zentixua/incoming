struct Src { vec4 p, q, v, s; };  // place and radius | soot dust coarse heat per second | velocity, outward speed | flat, lumps, seed, grip
layout(std430, binding = 2) readonly buffer Srcs { ivec4 nSrc; Src src[]; };
uniform vec4 WAVE;  // front centre x z, radius, width
uniform vec4 WAVQ;  // dust per second, outward m/s2, layer m, coarse share
float h31(vec3 p) { p = fract(p * .1031); p += dot(p, p.zyx + 31.32); return fract((p.x + p.y) * p.z); }
float vn(vec3 p) {
    vec3 i = floor(p), f = p - i; f = f * f * (3. - 2. * f); float r = 0.;
    for (int n = 0; n < 8; n++) { vec3 o = vec3(oct(n)), w = mix(1. - f, f, o); r += w.x * w.y * w.z * h31(i + o); }
    return r;
}
float lumps(vec3 dir, float seed, float s) { return mix(1., 2. * pow(vn(dir * 3. + seed) * .6 + vn(dir * 7. + seed) * .4, 1.5) / .75, s); }
float aboveGround(int b, ivec3 c, float h) {
    for (int i = 0; i < 4; i++) {
        ivec3 q = c - ivec3(0, i, 0); int n = b;
        if (!find(n, q)) return 1e3;
        if (texelFetch(A, tex(n, q), 0).y <= 0.) return (float(i) + .5) * h;
    }
    return 1e3;
}
