package ua.zentix.incoming.client.nuclear;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.material.DustMaterial;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The dust over a shore: land dust spreads sideways over the water by the air's turbulence as it ages
 * ({@link DustMaterialTiles#spread}, {@code dustwall.glsl} {@code dwSpread}), read from the material tiles' box levels. A
 * diagonal coast in 64-block cells drew the haze's edge as chunk-grid stairs that never softened (the clear water stayed
 * razor-edged for the haze's whole life); the spread makes the edge a straight soft gradient whose width grows with age.
 */
class DustShoreSpreadTest {
    /** A coast along x + z = 1000 (ground zero's frame): water beyond it. */
    private static DustMaterialTiles coast(Detonation d) {
        SourceMaterial source = new SourceMaterial(d, null,
                (x, z) -> x - d.burst().x + z - d.burst().z > 1000 ? DustMaterial.WATER : DustMaterial.SOIL);
        DustMaterialTiles tiles = new DustMaterialTiles(d, source);
        for (int i = 0; i < 200; i++) tiles.fill();
        return tiles;
    }

    private static Detonation burst() {
        return new Detonation(1, Vec3.ZERO, 0, 15, true, 0, 0, 0, 20000, 7, 1f, false, 0.35f);
    }

    /**
     * Where the water share crosses level along the coast's normal at position u along it (blocks from the coast line, signed
     * toward the water), by bisection.
     */
    private static double crossing(DustMaterialTiles t, double u, double level, double age) {
        double ax = Math.sqrt(0.5), lo = -600, hi = 600;
        for (int i = 0; i < 50; i++) {
            double m = 0.5 * (lo + hi);
            double x = 500 + u * ax + m * ax, z = 500 - u * ax + m * ax;
            if (t.share(x, z, 0, age) < level) lo = m;
            else hi = m;
        }
        return 0.5 * (lo + hi);
    }

    /** The visible edge (the haze is thick: it clears where the land share falls under ~0.2) runs along the coast. */
    @Test
    void agedDustHasNoStairsAtTheShore() {
        DustMaterialTiles t = coast(burst());
        double y0 = crossing(t, 0, 0.8, 1), young = 0;
        for (double u = -400; u <= 400; u += 4) young = Math.max(young, Math.abs(crossing(t, u, 0.8, 1) - y0));
        // a young column keeps the cells (the stairs are the cells' half-diagonal, 64/√2/2 ≈ 23 blocks either way)
        assertTrue(young > 10, "young dust keeps the ground's cells: edge wanders " + young);
        for (double age : new double[]{120, 300, 1200, 3600}) {
            double c0 = crossing(t, 0, 0.8, age), wander = 0, sigma = DustMaterialTiles.spread(age);
            for (double u = -600; u <= 600; u += 4) wander = Math.max(wander, Math.abs(crossing(t, u, 0.8, age) - c0));
            // aged, the edge runs along the coast: what is left of the cells (the box levels read bilinear) is a ripple under
            // 0.15 σ of the border's own softness (the cells' stairs: a whole half-diagonal, sharp)
            assertTrue(wander < 0.15 * sigma, age + " s: edge wanders " + wander + " blocks off the coast line, σ " + sigma);
        }
    }

    /** The soft border's width (land share 0.9 to 0.1) grows with age by Taylor's law: ~70–110 blocks at two minutes. */
    @Test
    void theBorderWidensWithAge() {
        DustMaterialTiles t = coast(burst());
        double prev = 0;
        for (double age : new double[]{60, 120, 600, 1200}) {
            double w = crossing(t, 37, 0.9, age) - crossing(t, 37, 0.1, age);
            double sigma = DustMaterialTiles.spread(age);
            // a Gaussian's 10–90 % width is 2.56 σ; the box levels read bilinear stay within a third of it
            assertEquals(2.56 * sigma, w, 0.35 * 2.56 * sigma, age + " s: border " + w + " blocks, σ " + sigma);
            assertTrue(w > prev, "the border never narrows: " + w + " at " + age + " s");
            prev = w;
            if (age == 120) assertTrue(w >= 2.56 * 70 * 0.8 && sigma >= 70 && sigma <= 110, "σ at 2 min " + sigma);
        }
    }

    /** Far from any shore the shares are the ground's: open water stays water, land stays land, at any age. */
    @Test
    void openWaterAndInlandStayWhatTheyAre() {
        DustMaterialTiles t = coast(burst());
        for (double age : new double[]{1, 120, 1200}) {
            assertEquals(1, t.share(2000, 2000, 0, age), 1e-6, "open water at " + age + " s");
            assertEquals(0, t.share(-1000, -1000, 0, age), 1e-6, "inland at " + age + " s");
        }
    }

    /** The shader's spread and level choice are the Java's (constants and formulas side by side). */
    @Test
    void shaderSpreadIsTheJavas() throws IOException {
        String glsl = Files.readString(Path.of("src/main/resources/assets/incoming/shaders/include/dustwall.glsl"));
        assertTrue(glsl.contains("const float DW_SPREAD_V = " + fmt(DustMaterialTiles.SPREAD_V) + ", DW_SPREAD_TL = "
                + fmt(DustMaterialTiles.SPREAD_TL) + ";"), "spread constants");
        assertTrue(glsl.contains("return DW_SPREAD_V * sqrt(2.0 * DW_SPREAD_TL * max(a - DW_SPREAD_TL * (1.0 - exp(-a / DW_SPREAD_TL)), 0.0));"),
                "spread law");
        assertTrue(glsl.contains("return clamp(log2(max(2.0 * s / cell, 1.0)), 0.0, " + fmt(DustMaterialTiles.MAX_LOD) + ");"), "level choice");
        assertTrue(glsl.contains("vec3 mat = dwMaterial(q.xz, a0);"), "density reads the material at the dust's age");
        assertEquals(86, DustMaterialTiles.spread(120), 2, "σ at 2 min");
    }

    private static String fmt(double v) {
        return v == Math.rint(v) ? (long) v + ".0" : Double.toString(v);
    }
}
