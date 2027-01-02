package ua.zentix.laws.run;

import ua.zentix.destruction.law.Stuff;
import ua.zentix.laws.core.*;
import ua.zentix.laws.seam.Front;

import java.util.*;

/**
 * The land one front runs over, counted from its charge. A charge of ten tonnes asks for forty million blocks and as many tops of columns, so what it has asked once lies in plain arrays: chunks by where they are, tops by column, stuffs by code. One thread.
 */
final class Over implements Front.Land {
    private static final int UNKNOWN = Integer.MIN_VALUE;
    private final Step s;
    private final Run by;
    private final Set<Long> firm;
    private final int ox, oy, oz, low, high, cx, cz, wide;
    private final View[] chunks;
    private final int[][] tops;
    /** Somebody has said that somewhere something is not what it usually is. */
    private final boolean ruled;
    private Stuff[] stuffs = new Stuff[256];

    /** @param reach blocks from the charge within which it asks most; farther is answered too */
    Over(Step s, Run by, long at, Set<Long> firm, int reach, int low, int high) {
        this.s = s; this.by = by; this.firm = firm; this.low = low; this.high = high;
        ruled = !s.rules().isEmpty();
        ox = At.x(at); oy = At.y(at); oz = At.z(at);
        cx = ox - reach >> 4; cz = oz - reach >> 4;
        wide = Math.max((ox + reach >> 4) - cx, (oz + reach >> 4) - cz) + 1;
        chunks = new View[wide * wide];
        tops = new int[wide * wide][];
    }

    private View chunk(int x, int z) {
        int a = (x >> 4) - cx, b = (z >> 4) - cz;
        if (a < 0 || b < 0 || a >= wide || b >= wide) return s.land(At.chunk(x >> 4, z >> 4));
        View v = chunks[a * wide + b];
        return v != null ? v : (chunks[a * wide + b] = s.land(At.chunk(x >> 4, z >> 4)));
    }

    private Stuff stuff(int c) {
        if (c >= stuffs.length) stuffs = Arrays.copyOf(stuffs, Math.max(c + 1, 2 * stuffs.length));
        Stuff m = stuffs[c];
        return m != null ? m : (stuffs[c] = by.stuff(c));
    }

    @Override public Stuff at(int x, int y, int z) {
        int px = x + ox, py = y + oy, pz = z + oz;
        if (py < by.bottom || !firm.isEmpty() && firm.contains(At.of(px, py, pz))) return Run.FIRM;
        int c = chunk(px, pz).at(px, py, pz);
        return ruled ? by.ruled(s, At.of(px, py, pz), c, stuff(c)) : stuff(c);
    }

    @Override public int top(int x, int z) {
        int px = x + ox, pz = z + oz, a = (px >> 4) - cx, b = (pz >> 4) - cz;
        if (a < 0 || b < 0 || a >= wide || b >= wide) return look(chunk(px, pz), px, pz);
        int[] t = tops[a * wide + b];
        if (t == null) Arrays.fill(t = tops[a * wide + b] = new int[256], UNKNOWN);
        int i = (px & 15) << 4 | pz & 15;
        return t[i] != UNKNOWN ? t[i] : (t[i] = look(chunk(px, pz), px, pz));
    }

    private int look(View v, int x, int z) {
        int y = Math.min(high - 1, (v.high << 4) - 1);
        while (y >= low && v.at(x, y, z) == 0) y--;
        // nothing there at all: as far down as is asked
        return Math.max(y, low - 1) - oy;
    }

    @Override public int low() { return low - oy; }
    @Override public int high() { return high - oy; }
}
