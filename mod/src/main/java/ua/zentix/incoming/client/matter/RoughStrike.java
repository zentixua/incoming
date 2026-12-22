package ua.zentix.incoming.client.matter;

import org.jetbrains.annotations.Nullable;

import java.util.List;

/** A rough push at the ground that stands in for the strikes' laws while the core is proven; goes when the sources come. */
final class RoughStrike {
    private RoughStrike() {}

    /** Adds the strike's sources at age {@code t}; returns its wave front or null. */
    static float @Nullable [] at(List<MatterSource> to, float x, float y, float z, float t, float dust, float kg) {
        float k = (float) Math.cbrt(kg / 450);
        if (t < .35f) to.add(new MatterSource(x, y + 4 * k, z, 12 * k, 9, 26 * dust, 10 * dust, 230 / k, 0, 18 * (float) Math.sqrt(k), 0, 62 * (float) Math.sqrt(k), .7f, .85f, (x * .37f + z) % 97, 9));
        else if (t < 4) to.add(new MatterSource(x, y + 1, z, 11 * k, .3f * (1 - t / 4), 2.5f * dust * (1 - t / 4), dust * (1 - t / 4), 0, 0, 0, 0, 0, .3f, .6f, 3.1f, 0));
        if (t >= 1.2f * k) return null;
        float r = 8 * k + 60 * k * (float) Math.pow(t / (1.2f * k), .7), a = Math.max(0, 1 - r / (75 * k)), a15 = (float) Math.pow(a, 1.5);
        return new float[]{x, z, r, 7 * Math.min(k, 1) + 1, 9 * dust * a15, 160 * a15, 1.4f, .4f};
    }
}
