package ua.zentix.incoming.client.far;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A ray the cells hold opaque is carved like any other ({@code hero.glsl heroCarve}, mirrored by {@link CarveMirror}). The cells
 * spread each cloud's matter over its cell, so along a raid's line they fill the gaps between its billows and columns: left to them,
 * a young raid seen from 350 m drew its base and flanks as one smooth dark mass with a flat bottom (CPU frames against the all-ray
 * reference: mean difference 1.78, 99th percentile 32 at 25 s; carved 1.08 and 21).
 */
class ScreenGridOpaqueGapTest {
    /**
     * Twelve clouds along the ray, each blurred by the cells to 0.3 (together 3.6: the cells let 0.027 through), the ray passing a
     * gap between their billows (own 0.05 each: 0.55 in truth).
     */
    @Test
    void aGapThroughCellsHeldOpaqueStaysOpen() throws IOException {
        CarveMirror m = new CarveMirror();
        List<CarveMirror.Vol> vols = new ArrayList<>();
        for (int i = 0; i < 12; i++) vols.add(new CarveMirror.Vol(300 + 20 * i, 318 + 20 * i, 0.3, 0.05, 0.3));
        double[] drawn = m.whole(vols, 3000);
        System.out.printf(Locale.ROOT, "gap through cells held opaque: cells %.3f, drawn %.3f, true %.3f (carved %b)%n", m.cells(3000 * CarveMirror.AXIS),
                drawn[0], drawn[1], m.on);
        assertTrue(m.on, "carved");
        assertTrue(Math.abs(drawn[0] - drawn[1]) <= 0.05, String.format(Locale.ROOT, "the gap drawn %.3f against %.3f", drawn[0], drawn[1]));
    }
}
