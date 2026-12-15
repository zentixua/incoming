#version 150
// The march's counters for the stats line: over every 4th pixel whose ray entered the matter's box, the sum of samples,
// the pixel count, the sum of reads and the largest sample count.
uniform sampler2D Stats;
out vec4 fragColor;

void main() {
    ivec2 size = textureSize(Stats, 0);
    vec4 sum = vec4(0.0);
    for (int y = 2; y < size.y; y += 4)
        for (int x = 2; x < size.x; x += 4) {
            vec4 s = texelFetch(Stats, ivec2(x, y), 0);
            if (s.x > 0.5) sum += vec4(s.x, 1.0, s.w, 0.0);
            sum.w = max(sum.w, s.x);
        }
    fragColor = sum;
}
