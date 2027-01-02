package ua.zentix.destruction.law;

import ua.zentix.laws.front.OneFront;

import java.util.*;
import java.util.concurrent.*;

/** {@code Rooms.Bare} of #1701: the gas of one charge on bare ground by {@link QuickAir}, a quarter worked and an eighth kept. */
    final class QuickBare {
    /** The last few asked for: some 10 MB each. */
    private static final Map<String, FutureTask<QuickBare>> KEPT = new LinkedHashMap<>(16, .75f, true) { protected boolean removeEldestEntry(Map.Entry<String, FutureTask<QuickBare>> e) { return size() > 8; } };
    static void forget() { synchronized (KEPT) { KEPT.clear(); } }
    private final int wide, high;
    private final List<float[]> at = new ArrayList<>();
    private final float[] rest;
    static QuickBare of(double kg, int y, double fine) {
        String k = kg + " " + y + " " + fine;
        FutureTask<QuickBare> mine = new FutureTask<>(() -> new QuickBare(kg, y, fine, false)), b;
        synchronized (KEPT) { b = KEPT.get(k); if (b == null) KEPT.put(k, mine); }
        // who asks first works it, the others wait for it: twenty houses with one weight of charge need it once
        if (b == null) { mine.run(); b = mine; }
        try { return b.get(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException(e); }
        catch (ExecutionException e) { synchronized (KEPT) { KEPT.remove(k); } throw new IllegalStateException(e.getCause()); }
    }
    QuickBare(double kg, int y, double fine, boolean full) {
        double cube = Math.cbrt(kg);
        wide = (int) Math.ceil(5 * cube) + 1; high = y + wide;
        rest = new float[(wide + 1) * (wide + 2) / 2 * (high + 1)];
        OneFront.Wave w = OneFront.Wave.tnt(kg);
        double till = Many.arrives(w, wide) + Math.E * w.impulse(wide) / w.peak(wide), burns = Many.BURNS, now = 0;
        int from = full ? -wide : -3;
        QuickAir r = new QuickAir((a, b, c) -> b < 0, from, -1, from, wide + 1, high + 1, wide + 1);
        if (!full) r.mirrored();
        r.fine = fine;
        if (Blown.RIM) r.from(new double[][]{{.5, y + .5, .5, kg}});
        Object gas = r.fuel();
        r.give(r.at(0, y, 0), kg * Many.HEAT, kg, gas);
        double most = 1e9;
        while (now < till || most > Many.CALM && now < 1) {
            most = 0;
            float[] f = new float[(wide + 1) * (wide + 2) / 2 * (high + 1)];
            for (int b = 0; b <= high; b++) for (int a = 0; a <= wide; a++) for (int c = 0; c <= a; c++) { float q = (float) r.over(r.at(a, b, c)); f[b * (wide + 1) * (wide + 2) / 2 + a * (a + 1) / 2 + c] = q; most = Math.max(most, Math.abs(q)); }
            at.add(f);
            double h = Blown.step(now, fine);
            if (now < burns) r.burn(gas, kg * Many.AFTER * Math.min(h, burns - now) / burns);
            r.tau = .05 * Blown.step(now, 1); r.on(h);
            now += h;
            if (now >= burns) r.burnt(gas);
        }
    }
    private String apart(QuickBare o) { float m = 0; for (int i = 0; i < at.size(); i++) for (int j = 0; j < at.get(i).length; j++) m = Math.max(m, Math.abs(at.get(i)[j] - o.at.get(i)[j])); return at.size() + " and " + o.at.size() + " steps, " + m + " Pa apart"; }
    int at(int x, int y, int z) { int a = Math.max(Math.abs(x), Math.abs(z)), c = Math.min(Math.abs(x), Math.abs(z)); return y < 0 || y > high || a > wide ? -1 : y * (wide + 1) * (wide + 2) / 2 + a * (a + 1) / 2 + c; }
    /** Pressure at that step by place; none once it has rested. */
    double over(int step, int node) { return node < 0 || step >= at.size() ? 0 : at.get(step)[node]; }
    float[] at(int step) { return step < at.size() ? at.get(step) : rest; }
}
