package ua.zentix.incoming.client.nuclear;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** {@link DustNoise}'s lattice is the fixed-seed one the shader's swell field reads ({@code dustwall.glsl}: {@code dwSwellField}). */
class DustNoiseTest {
    /** The shader reads the lattice at the side the pass uploads. */
    @Test
    void latticeSideIsTheShaders() throws Exception {
        String s = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/resources/assets/incoming/shaders/include/dustwall.glsl"));
        org.junit.jupiter.api.Assertions.assertTrue(s.contains("const float DW_LATTICE = " + DustNoise.SIDE + ".0;"), "DW_LATTICE");
    }

    /** The lattice is the fixed-seed one, x fastest: its first values (seed 0xD057). */
    @Test
    void latticeIsFixed() {
        byte[] v = DustNoise.values();
        assertEquals(DustNoise.SIDE * DustNoise.SIDE * DustNoise.SIDE, v.length);
        byte[] again = new byte[16];
        new java.util.Random(0xD057L).nextBytes(again);
        for (int i = 0; i < 16; i++) assertEquals(again[i], v[i]);
    }
}
