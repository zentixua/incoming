package ua.zentix.incoming.client.far;

import org.junit.jupiter.api.Test;

import java.util.Locale;

/**
 * Review1: matter the soft puff cap (Draw.thin, BLOBS 2000) fades out against the former grid merge, 100/200/400 strikes, eye at the
 * raid's edge (SmokeJitterTest's fixture), one frame each after a 30-frame warm-up. Prints held puffs and the faded share of
 * contribution (opacity × solid angle) the soft cap removes; the former cap merged first (matter kept) and dropped the rest.
 */
class Review1ThinProbe {
    @Test
    void softCapMatter() {
        boolean was = SmokePuffs.probeSoftThin;
        try {
            for (int n : new int[]{100, 200, 400}) {
                SmokePuffs.probeSoftThin = true;
                SmokeJitterTest.Stats soft = SmokeJitterTest.run(n, SmokeJitterTest.Camera.STILL, false, SmokePuffs.FILL_BUDGET, 3);
                System.out.printf(Locale.ROOT, "THIN %d strikes soft cap: %s%n", n, soft.describe());
                SmokePuffs.probeSoftThin = false;
                SmokeJitterTest.Stats grid = SmokeJitterTest.run(n, SmokeJitterTest.Camera.STILL, false, SmokePuffs.FILL_BUDGET, 3);
                System.out.printf(Locale.ROOT, "THIN %d strikes grid cap: %s%n", n, grid.describe());
            }
        } finally {
            SmokePuffs.probeSoftThin = was;
        }
    }
}
