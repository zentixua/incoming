package ua.zentix.incoming.client.matter.blocks;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/** Distinct {@link GasShape}s by number: blocks of a section are 16-bit numbers into it. One thread. */
final class ShapeTable {
    static final short OPEN = 0, CLOSED = 1;
    private static final int LIMIT = 1 << 16;

    private final Map<GasShape, Short> ids = new HashMap<>();
    /** Six half-block line masks per shape: −x, +x, −y, +y, −z, +z. */
    private short[] lines = new short[6 * 64];
    private int[] air = new int[64], body = new int[64];

    ShapeTable() {
        id(GasShape.OPEN);
        id(GasShape.CLOSED);
    }

    short id(GasShape s) {
        Short known = ids.get(s);
        if (known != null) return known;
        int n = ids.size();
        // more shapes than any pack has: open air, as everything unknown
        if (n == LIMIT) return OPEN;
        if (n == air.length) {
            lines = Arrays.copyOf(lines, lines.length * 2);
            air = Arrays.copyOf(air, n * 2);
            body = Arrays.copyOf(body, n * 2);
        }
        lines[n * 6] = s.minusX();
        lines[n * 6 + 1] = s.plusX();
        lines[n * 6 + 2] = s.minusY();
        lines[n * 6 + 3] = s.plusY();
        lines[n * 6 + 4] = s.minusZ();
        lines[n * 6 + 5] = s.plusZ();
        air[n] = s.air();
        body[n] = s.body();
        ids.put(s, (short) n);
        return (short) n;
    }

    short[] lines() {
        return lines;
    }

    int air(short id) {
        return air[id & 0xFFFF];
    }

    int body(short id) {
        return body[id & 0xFFFF];
    }
}
