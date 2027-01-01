package ua.zentix.destruction.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import ua.zentix.destruction.run.Shown;

/** A piece that breaks is drawn on in the same frame by the faces it has, each by the part its block went to. */
class PieceMeshTest {
    /** A row of blocks with a face each, which tells its block by its first corner. */
    private static PieceMesh row(Shown.Part p) {
        int n = p.block.length;
        float[] corners = new float[n * PieceMesh.Layer.FACE];
        int[] block = new int[n];
        for (int k = 0; k < n; k++) {
            block[k] = k;
            corners[k * PieceMesh.Layer.FACE] = p.lx[k] - p.cx;
        }
        PieceMesh m = new PieceMesh(p, List.of(new PieceMesh.Layer(null, corners, new float[n * 3], block, new boolean[n], new boolean[n], null)));
        for (int k = 0; k < n; k++) m.light[k] = 100 + p.block[k];
        m.lit = 7;
        return m;
    }

    private static Shown.Part part(int id, float centre, int... blocks) {
        int[] x = new int[blocks.length];
        for (int k = 0; k < x.length; k++) x[k] = blocks[k] - 40;
        return Shown.part(id, blocks, x, new int[x.length], new int[x.length], centre, 0, 0);
    }

    /** By place in the lattice: the light its face is drawn with. */
    private static Map<Float, Integer> drawn(PieceMesh m) {
        Map<Float, Integer> out = new TreeMap<>();
        for (PieceMesh.Layer l : m.layers) for (int i = 0; i < l.faces(); i++) {
            int f = l.face(i);
            out.put(l.corners()[f * PieceMesh.Layer.FACE] + m.ox + m.part.cx, m.light[m.own == null ? l.block()[f] : m.own[l.block()[f]]]);
        }
        return out;
    }

    private static Map<Float, Integer> of(int... blocks) {
        Map<Float, Integer> out = new TreeMap<>();
        for (int b : blocks) out.put((float) b - 40, 100 + b);
        return out;
    }

    @Test
    void eachPartKeepsItsFacesAndTheirLight() {
        PieceMesh whole = row(part(1, 3, 40, 41, 42, 43, 44, 45, 46));
        // 43 went to bits
        PieceMesh[] two = PieceMesh.broken(whole, List.of(part(2, 1, 42, 40, 41), part(3, 5, 44, 46, 45)));
        assertEquals(of(40, 41, 42), drawn(two[0]));
        assertEquals(of(44, 45, 46), drawn(two[1]));
        assertEquals(7, two[0].lit);
        assertTrue(two[0].rough);
        // and before its own are made it breaks again
        List<Shown.Part> again = new ArrayList<>(List.of(part(4, 4, 44), part(5, 5.5f, 46, 45)));
        PieceMesh[] more = PieceMesh.broken(two[1], again);
        assertEquals(of(44), drawn(more[0]));
        assertEquals(of(45, 46), drawn(more[1]));
        assertSame(whole.layers.getFirst().corners(), more[1].layers.getFirst().corners(), "no face is copied");
    }
}
