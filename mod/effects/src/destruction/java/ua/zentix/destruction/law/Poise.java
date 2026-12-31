package ua.zentix.destruction.law;

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.jetbrains.annotations.Nullable;

/**
 * What stands over each height of a {@link Frame}, for its law of balance: of all blocks from a level up those that hang together, with their weight, its middle and the foot they stand on. A part of
 * a level bears the parts of the next one, so a cut changes the part it is in and what those under that one carry; only where a part falls into two are those under it put together anew.
 */
final class Poise {
    /** What stands on a foot narrower than its height over this falls over. */
    private static final double SLENDER = 6.5;
    /** What stood askew or slender before the event topples only once it stands this many times worse. */
    static final double WORSE = 1.15;
    /** Blocks above a cut that are too low to topple. */
    private static final int LOW = 5;
    private static final int WAYS = 8;
    private static final double[] DX = new double[WAYS], DZ = new double[WAYS];

    static {
        for (int k = 0; k < WAYS; k++) {
            DX[k] = Math.cos(k * Math.PI / WAYS);
            DZ[k] = Math.sin(k * Math.PI / WAYS);
        }
    }

    /** One part from its level up. */
    static final class Part {
        int level;
        /** Its blocks of this level; what else is in it is in {@code on}. */
        int[] nodes;
        List<Part> on = List.of();
        @Nullable Part under;
        // of its own blocks, and with all over them
        double ownW, ownX, ownZ, w, x, z;
        boolean ownHit, ownHeld, hit;
        /** Held by something else than its foot: the ground on a slope, the edge of the look, the middle it hangs by. */
        boolean held;
        int top;
        /** Bonds down, null if there is none; how wide they are each way; how badly the worst of it stood. */
        int @Nullable [] foot;
        final double[] min = new double[WAYS], max = new double[WAYS];
        double stood;
        /** To be put together anew, and to be asked. */
        boolean torn, due;
        /** For {@link #put}: a block of the level under it. */
        int first = -1;
    }

    /** What must fall over, and which way. */
    record Tip(Part part, double x, double z) {}

    private final Frame f;
    private final int least;
    final Part[] of;
    private final List<List<Part>> due = new ArrayList<>();
    private final IntArrayList feet = new IntArrayList();

    Poise(Frame f) {
        this.f = f;
        of = new Part[f.n];
        int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
        for (int i = 0; i < f.n; i++) {
            low = Math.min(low, f.y[i]);
            high = Math.max(high, f.y[i]);
        }
        least = low;
        int[] many = new int[f.n == 0 ? 0 : high - low + 1];
        for (int i = 0; i < f.n; i++) if (f.here[i]) many[f.y[i] - low]++;
        Part[] levels = new Part[many.length];
        for (int l = 0; l < many.length; l++) {
            due.add(new ArrayList<>());
            if (many[l] == 0) continue;
            levels[l] = new Part();
            levels[l].level = l;
            levels[l].nodes = new int[many[l]];
            levels[l].torn = true;
            ask(levels[l]);
        }
        Arrays.fill(many, 0);
        for (int i = 0; i < f.n; i++) if (f.here[i]) {
            Part p = of[i] = levels[f.y[i] - low];
            p.nodes[many[p.level]++] = i;
        }
    }

    /** These have lost a bond or strength, or are gone. */
    void lost(IntArrayList changed) {
        for (int c = 0; c < changed.size(); c++) {
            Part p = of[changed.getInt(c)];
            if (p == null) continue;
            p.torn = true;
            ask(p);
        }
    }

    private void ask(@Nullable Part p) {
        if (p == null || p.due) return;
        p.due = true;
        due.get(p.level).add(p);
    }

    /** The highest part that must fall over, null if none; {@code before}: nothing happened yet, only takes down how everything stands. */
    @Nullable Tip next(boolean before) {
        for (int l = due.size() - 1; l >= 0; l--) {
            List<Part> here = due.get(l);
            while (!here.isEmpty()) {
                Part p = here.removeLast();
                p.due = false;
                if (p.torn) {
                    p.torn = false;
                    List<Part> parts = put(p);
                    if (parts.size() == 1 && parts.getFirst() == p) ask(p.under);
                    else {
                        // the one under it hung together by this one, maybe
                        if (p.under != null) {
                            p.under.torn = true;
                            ask(p.under);
                        }
                        for (Part q : parts) ask(q);
                        continue;
                    }
                } else ask(p.under);
                sum(p);
                Tip tip = judge(p, before);
                if (tip != null) return tip;
            }
        }
        return null;
    }

    private static int find(int[] root, int i) {
        while (root[i] != i) i = root[i] = root[root[i]];
        return i;
    }

    /** The parts a part is now; itself if it is still one. */
    private List<Part> put(Part p) {
        int[] root = Scratch.own().used(6, f.n);
        for (Part q : p.on) if (q.under == p) q.under = null;
        int c = 0;
        for (int i : p.nodes) {
            if (f.here[i]) p.nodes[c++] = i;
            else of[i] = null;
        }
        if (c < p.nodes.length) p.nodes = Arrays.copyOf(p.nodes, c);
        for (int i : p.nodes) root[i] = i;
        int parts = c;
        List<Part> over = new ArrayList<>();
        for (int i : p.nodes) for (int k = f.first[i]; k < f.first[i + 1]; k++) {
            int e = f.bonds[k];
            if (!f.on[e]) continue;
            int j = f.a[e] == i ? f.b[e] : f.a[e];
            if (f.y[j] < f.y[i]) continue;
            if (f.y[j] > f.y[i]) {
                Part q = of[j];
                if (q.first < 0) {
                    q.first = i;
                    over.add(q);
                }
                j = q.first;
            }
            int g = find(root, i), h = find(root, j);
            if (g == h) continue;
            root[h] = g;
            parts--;
        }
        List<Part> all = new ArrayList<>();
        if (parts == 1) {
            p.on = over;
            for (Part q : over) {
                q.under = p;
                q.first = -1;
            }
            own(p);
            all.add(p);
            return all;
        }
        int[] many = new int[parts];
        int[] number = new int[c];
        Int2IntOpenHashMap known = new Int2IntOpenHashMap();
        known.defaultReturnValue(-1);
        for (int k = 0; k < c; k++) {
            int g = find(root, p.nodes[k]), n = known.get(g);
            if (n < 0) known.put(g, n = known.size());
            many[number[k] = n]++;
        }
        for (int n = 0; n < parts; n++) {
            Part q = new Part();
            q.level = p.level;
            q.nodes = new int[many[n]];
            q.on = new ArrayList<>();
            many[n] = 0;
            all.add(q);
        }
        for (int k = 0; k < c; k++) {
            Part q = all.get(number[k]);
            q.nodes[many[number[k]]++] = p.nodes[k];
            of[p.nodes[k]] = q;
        }
        for (Part q : over) {
            q.under = all.get(known.get(find(root, q.first)));
            q.under.on.add(q);
            q.first = -1;
        }
        for (Part q : all) own(q);
        return all;
    }

    /** What its own blocks weigh, and its foot. */
    private void own(Part p) {
        p.ownW = p.ownX = p.ownZ = p.stood = 0;
        p.ownHit = p.ownHeld = false;
        IntArrayList foot = feet;
        foot.clear();
        boolean firm = false;
        for (int i : p.nodes) {
            p.ownW += f.weighs[i];
            p.ownX += f.weighs[i] * f.x[i];
            p.ownZ += f.weighs[i] * f.z[i];
            p.ownHit |= f.touched[i];
            p.ownHeld |= f.fixed[i];
            for (int k = f.first[i]; k < f.first[i + 1]; k++) {
                int e = f.bonds[k];
                if (!f.on[e] || f.y[f.a[e]] + f.y[f.b[e]] != 2 * f.y[i] - 1) continue;
                foot.add(e);
                firm |= !f.slight(f.a[e]) && !f.slight(f.b[e]);
            }
        }
        p.foot = foot.isEmpty() ? null : foot.toIntArray();
        if (p.foot == null) return;
        Arrays.fill(p.min, 1e9);
        Arrays.fill(p.max, -1e9);
        int last = -1;
        for (int e : p.foot) {
            // glass or a carpet is no foot beside a wall; it is cut with it all the same, or the part would hang on it and not topple
            if (firm && (f.slight(f.a[e]) || f.slight(f.b[e]))) continue;
            int i = upper(e);
            if (i == last) continue;
            last = i;
            p.stood = Math.max(p.stood, f.askew[i]);
            for (int k = 0; k < WAYS; k++) {
                double q = f.x[i] * DX[k] + f.z[i] * DZ[k];
                p.min[k] = Math.min(p.min[k], q);
                p.max[k] = Math.max(p.max[k], q);
            }
        }
    }

    private static void sum(Part p) {
        p.w = p.ownW;
        p.x = p.ownX;
        p.z = p.ownZ;
        p.hit = p.ownHit;
        p.held = p.ownHeld;
        p.top = p.level;
        for (Part q : p.on) {
            p.w += q.w;
            p.x += q.x;
            p.z += q.z;
            p.hit |= q.hit;
            p.held |= q.held;
            p.top = Math.max(p.top, q.top);
        }
    }

    int upper(int e) {
        return f.y[f.a[e]] > f.y[f.b[e]] ? f.a[e] : f.b[e];
    }

    private @Nullable Tip judge(Part p, boolean before) {
        double tall = p.top - p.level + 1;
        if (p.foot == null || p.held || !before && !p.hit || tall < LOW) return null;
        double mx = p.x / p.w, mz = p.z / p.w, worst = 0, tx = 0, tz = 0, most = 0;
        for (int k = 0; k < WAYS; k++) {
            double min = p.min[k] - .5, max = p.max[k] + .5, c = mx * DX[k] + mz * DZ[k], wide = max - min;
            double off = (c - (min + max) / 2) / wide, bad = Math.abs(off) * 4 + tall / wide / SLENDER;
            most = Math.max(most, bad);
            if (c >= min + wide * .08 && c <= max - wide * .08 && tall / wide <= SLENDER) continue;
            if (bad > worst && bad > p.stood * WORSE) {
                worst = bad;
                tx = off >= 0 ? DX[k] : -DX[k];
                tz = off >= 0 ? DZ[k] : -DZ[k];
            }
        }
        if (before) {
            for (int e : p.foot) f.askew[upper(e)] = p.stood = most;
            return null;
        }
        return worst == 0 ? null : new Tip(p, tx, tz);
    }
}
