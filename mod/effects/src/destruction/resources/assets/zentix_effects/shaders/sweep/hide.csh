#version 430 core
// The farthest thing each square of the last picture shows: first of 8 by 8 pixels of it, then of the four squares of the level before.
layout(local_size_x = 8, local_size_y = 8) in;

layout(r32f, binding = 0) uniform writeonly image2D O;
layout(binding = 0) uniform sampler2D from;
uniform int level;      // of from, or -1: the picture itself
uniform ivec2 size;     // of the picture

void main() {
    ivec2 q = ivec2(gl_GlobalInvocationID.xy);
    if (any(greaterThanEqual(q, imageSize(O)))) return;
    float far = 0.;
    if (level < 0) {
        for (int i = 0; i < 64; i++) {
            ivec2 t = q * 8 + ivec2(i & 7, i >> 3);
            if (all(lessThan(t, size))) far = max(far, texelFetch(from, t, 0).r);
        }
    } else {
        for (int i = 0; i < 4; i++) far = max(far, texelFetch(from, q * 2 + ivec2(i & 1, i >> 1), level).r);
    }
    imageStore(O, q, vec4(far));
}
