#version 150
// nearShare for the stats line: over every 8th pixel with matter (tau > 0.01), the sum of the clipmap's share of the
// pixel's optical depth, the pixel count, and the sums of both depths.
uniform sampler2D Stats;
out vec4 fragColor;

void main() {
    ivec2 size = textureSize(Stats, 0);
    vec4 sum = vec4(0.0);
    for (int y = 4; y < size.y; y += 8)
        for (int x = 4; x < size.x; x += 8) {
            vec4 s = texelFetch(Stats, ivec2(x, y), 0);
            if (s.y > 0.01) sum += vec4(s.x / s.y, 1.0, s.x, s.y);
        }
    fragColor = sum;
}
