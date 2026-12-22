package ua.zentix.incoming.client.matter;

/**
 * What a cause puts into the air during one step, in engine space: rates per second in the middle of a soft ball.
 *
 * @param soot,dust,coarse extinction added per second, 1/m
 * @param heat     buoyancy added per second, m/s³
 * @param vx,vy,vz velocity the gas is pushed toward, m/s
 * @param outward  velocity away from the middle, m/s
 * @param flat     height over width
 * @param lumps    0 even, 1 broken into lobes
 * @param seed     same for every player
 * @param grip     how hard the push holds the gas, 1/s; 0 leaves the air alone
 */
public record MatterSource(float x, float y, float z, float radius, float soot, float dust, float coarse, float heat, float vx, float vy, float vz,
                           float outward, float flat, float lumps, float seed, float grip) {
    static final int FLOATS = 16;

    void write(float[] a, int i) {
        a[i] = x; a[i + 1] = y; a[i + 2] = z; a[i + 3] = radius; a[i + 4] = soot; a[i + 5] = dust; a[i + 6] = coarse; a[i + 7] = heat;
        a[i + 8] = vx; a[i + 9] = vy; a[i + 10] = vz; a[i + 11] = outward; a[i + 12] = flat; a[i + 13] = lumps; a[i + 14] = seed; a[i + 15] = grip;
    }
}
