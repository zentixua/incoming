package ua.zentix.incoming.client.nuclear;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.material.DustMaterial;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The render thread's material reads while several detonations' tiles fill at once: {@code DustSources.frame} calls
 * {@code fill()} then {@code hard(eye, age)} once per source per frame. Rebuilding both tiles' box levels in Java on every
 * frame a fill changed a cell cost ~0.6 ms a source (up to 2 ms), ~10 ms a frame for a salvo; a read sums only the texels
 * it touches (at most eight, at the read's two levels) and keeps them until the cells change.
 */
class DustMaterialReadCostTest {
    /** Eight texels of 64 × 64 cells (level 6, the widest spread read) and of level 5 below it: a read's worst case. */
    private static final long READ_LIMIT = 4L * 64 * 64 + 4L * 32 * 32;

    @Test
    void salvoFillReadsOnlyTheTexelsItUses() {
        int sources = 6;
        double[] yields = {15, 1000, 15, 300, 50, 1000};
        DustMaterialTiles[] tiles = new DustMaterialTiles[sources];
        for (int s = 0; s < sources; s++) {
            Detonation d = new Detonation(s + 1, new Vec3(s * 3000, 0, 0), 0, yields[s], true, 0, 0, 0, 20000, 7, 1f, false, 0.35f);
            int seed = s;
            tiles[s] = new DustMaterialTiles(d, new SourceMaterial(d, null,
                    (x, z) -> ((x + seed * 97) / 300 + z / 300) % 2 == 0 ? DustMaterial.WATER : DustMaterial.SOIL));
        }
        // the eye's dust: young (level ~1), aged (~3) and the widest spread (level 6), as the haze ages through the fill
        double[] ages = {120, 1200, 1e6};
        int frames = 2000, changed = 0;
        long worstFrame = 0, worstRead = 0, steadyReads = 0;
        long nanos = 0, maxNanos = 0;
        for (int f = 0; f < frames; f++) {
            double age = ages[f % ages.length];
            long frameReads = 0, dt = 0;
            boolean any = false;
            for (DustMaterialTiles t : tiles) {
                boolean c = t.fill();
                any |= c;
                long before = t.cellReads, t0 = System.nanoTime();
                double h = t.hard(10 + f % 7, 10, age);
                dt += System.nanoTime() - t0;
                assertTrue(h >= 0 && h <= 1, "hard share " + h);
                long read = t.cellReads - before;
                frameReads += read;
                worstRead = Math.max(worstRead, read);
                // a still eye and unchanged cells: the second read of the same point is free
                before = t.cellReads;
                assertEquals(h, t.hard(10 + f % 7, 10, age), 1e-9);
                steadyReads += t.cellReads - before;
            }
            if (any) {
                changed++;
                nanos += dt;
                maxNanos = Math.max(maxNanos, dt);
            }
            worstFrame = Math.max(worstFrame, frameReads);
        }
        System.out.println(String.format(Locale.ROOT, "READCOST %d sources: %d of %d frames changed, hard() on them mean %.3f ms, "
                        + "max %.3f ms; cells read: worst read %d, worst frame %d", sources, changed, frames, nanos / 1e6 / Math.max(changed, 1),
                maxNanos / 1e6, worstRead, worstFrame));
        assertTrue(changed > 50, "the sources filled during the run: " + changed + " changed frames");
        assertTrue(worstRead <= READ_LIMIT, "one read sums " + worstRead + " cells, limit " + READ_LIMIT);
        assertTrue(worstFrame <= sources * READ_LIMIT, "a frame sums " + worstFrame + " cells");
        assertEquals(0, steadyReads, "a repeated read of unchanged cells sums nothing");
    }
}
