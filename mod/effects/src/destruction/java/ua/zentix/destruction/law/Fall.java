package ua.zentix.destruction.law;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The end of a fall without the motion: for falls nobody sees, for a server that stops in the middle of one, for ruins planned ahead.
 * Same {@link Frame} as a fall that is shown; parts drop straight down, or lie down the way they tip, hit what is under them and
 * leave {@link Stuff#rubble} of their blocks in a pile.
 */
public final class Fall {
    /** Gravity in block weights and blocks a second squared; a blow lasts one step of the shown fall. */
    private static final double G = 11.3, BLOW = 1 / 60.0, HARDEST = 150;
    private static final double STEP = .05;

    /** Blocks that leave their places: x, y, z each. */
    public final List<int[]> fell = new ArrayList<>();
    /** Rubble: x, y, z it lies at and x, y, z of the block it was. */
    public final List<int[]> lies = new ArrayList<>();
    private final Set<Long> pile = new HashSet<>();
    private final Cells cells;
    /** The look at work, and what each look let go. */
    private Frame frame;
    private final List<Part> parts = new ArrayList<>();
    private final Set<Long> gone = new HashSet<>();

    private record Part(Frame of, Frame.Loose is) {}

    private Fall(Cells cells, Frame frame) {
        this.cells = cells;
        this.frame = frame;
    }

    /** What falls after the blocks {@code r} are gone; {@code reach}: how far sideways the building is looked at. */
    public static Fall after(Cells before, Removals r, int reach) {
        Set<Long> torn = new HashSet<>();
        for (int i = 0; i < r.torn; i++) torn.add(key(r.loosened[i * 3], r.loosened[i * 3 + 1], r.loosened[i * 3 + 2]));
        Map<Stuff, Stuff> kept = new HashMap<>();
        Cells cells = torn.isEmpty() ? before : new Cells() {
            @Override
            public Stuff at(int x, int y, int z) {
                Stuff s = before.at(x, y, z);
                return loosened(x, y, z) ? kept.computeIfAbsent(s, Stuff::kept) : s;
            }

            @Override
            public boolean loosened(int x, int y, int z) {
                return torn.contains(key(x, y, z));
            }
        };
        Frame f = Frame.around(cells, r.x, r.y, r.z, r.size, reach);
        Fall out = new Fall(before, f);
        for (int i = 0; i < r.size; i++) {
            f.remove(r.x[i], r.y[i], r.z[i]);
            out.gone.add(key(r.x[i], r.y[i], r.z[i]));
        }
        out.run();
        // what is still may have been cut off from what it was held by: asked until all stands
        for (LongOpenHashSet cut = out.hangs(cells); !cut.isEmpty(); cut = out.hangs(cells)) {
            int fell = out.fell.size();
            out.frame = again(out.now(cells), out.frame, cut, reach);
            out.run();
            if (out.fell.size() == fell) break;
        }
        out.lay();
        return out;
    }

    private LongOpenHashSet hangs(Cells was) {
        return frame.hangs(now(was), was, (x, y, z) -> true, (x, y, z) -> false, new LongLinkedOpenHashSet(), null);
    }

    /** Another look, at what {@link Frame#hangs} has found. */
    private static Frame again(Cells now, Frame old, LongOpenHashSet cut, int reach) {
        IntArrayList x = new IntArrayList(cut.size()), y = new IntArrayList(cut.size()), z = new IntArrayList(cut.size());
        Frame.each(cut, (i, j, k) -> {
            x.add(i);
            y.add(j);
            z.add(k);
        });
        Frame f = Frame.around(now, x.elements(), y.elements(), z.elements(), cut.size(), reach, cut);
        f.inherit(old);
        return f;
    }

    /** The place without what is gone. */
    private Cells now(Cells was) {
        return new Cells() {
            @Override
            public Stuff at(int x, int y, int z) {
                return gone.contains(key(x, y, z)) ? Stuff.AIR : was.at(x, y, z);
            }

            @Override
            public boolean loosened(int x, int y, int z) {
                return was.loosened(x, y, z);
            }
        };
    }

    /** Runs a frame that something already happened to until it is still. */
    public static Fall finish(Cells before, Frame frame) {
        Fall out = still(before, frame);
        out.lay();
        return out;
    }

    /** The same without the pile: {@link #lay} once whoever asks has taken out what fell, and what lay on it. */
    public static Fall still(Cells before, Frame frame) {
        Fall out = new Fall(before, frame);
        out.run();
        return out;
    }

    /** Where what fell comes to lie. */
    public void lay() {
        parts.sort((p, q) -> Integer.compare(low(p), low(q)));
        for (Part p : parts) lay(p);
        parts.clear();
    }

    private static long key(int x, int y, int z) {
        return (long) (x & 0x3FFFFFF) << 38 | (long) (z & 0x3FFFFFF) << 12 | y & 0xFFF;
    }

    private boolean full(int x, int y, int z) {
        long k = key(x, y, z);
        return pile.contains(k) || !gone.contains(k) && cells.at(x, y, z).solid();
    }

    private void run() {
        // a blow is felt for some steps, as the pieces of a part come down one after another
        Map<Integer, double[]> blows = new HashMap<>();
        for (int k = 0; k < 600 && (!frame.quiet() || !blows.isEmpty()); k++) {
            for (var it = blows.entrySet().iterator(); it.hasNext(); ) {
                var e = it.next();
                frame.press(e.getKey(), e.getValue()[0]);
                if (--e.getValue()[1] <= 0) it.remove();
            }
            frame.step(STEP);
            for (int i : frame.crushed) leave(i);
            frame.crushed.clear();
            for (Frame.Loose l : frame.loose) {
                for (int i : l.nodes()) leave(i);
                parts.add(new Part(frame, l));
                hit(l, blows);
            }
            frame.loose.clear();
        }
    }

    private static int low(Part p) {
        int y = Integer.MAX_VALUE;
        for (int i : p.is.nodes()) y = Math.min(y, p.of.y[i]);
        return y;
    }

    private void leave(int i) {
        gone.add(key(frame.x[i], frame.y[i], frame.z[i]));
        fell.add(new int[]{frame.x[i], frame.y[i], frame.z[i]});
    }

    private void hit(Frame.Loose l, Map<Integer, double[]> blows) {
        // the lowest block of each column meets the first standing one under it
        Map<Long, Integer> bottoms = new HashMap<>();
        double weight = 0;
        for (int i : l.nodes()) {
            weight += frame.stuff[i].hold().weight();
            bottoms.merge(key(frame.x[i], 0, frame.z[i]), i, (p, q) -> frame.y[p] < frame.y[q] ? p : q);
        }
        List<int[]> under = new ArrayList<>();
        for (int i : bottoms.values()) for (int down = 1; down < 48; down++) {
            int j = frame.at(frame.x[i], frame.y[i] - down, frame.z[i]);
            if (j >= 0) {
                under.add(new int[]{j, down - 1});
                break;
            }
            if (cells.at(frame.x[i], frame.y[i] - down, frame.z[i]).solid() && !gone.contains(key(frame.x[i], frame.y[i] - down, frame.z[i]))) break;
        }
        for (int[] u : under) {
            double load = Math.min(HARDEST, weight * Math.sqrt(2 * G * Math.max(.5, u[1])) / (G * BLOW) * .6 / under.size());
            blows.merge(u[0], new double[]{load, 3}, (p, q) -> p[0] > q[0] ? p : q);
        }
    }

    private void lay(Part part) {
        Frame.Loose l = part.is;
        Frame frame = part.of;
        int[] v = l.nodes().clone();
        int foot = low(part);
        long[] order = new long[v.length];
        for (int k = 0; k < v.length; k++) order[k] = (long) frame.y[v[k]] << 32 | v[k];
        Arrays.sort(order);
        for (long o : order) {
            int i = (int) o, x = frame.x[i], y = frame.y[i], z = frame.z[i];
            if (Break.hash(x + 31, y, z) >= frame.stuff[i].rubble()) continue;
            double out = (y - foot) * .85;
            int px = x + (int) Math.round(l.tipX() * out), pz = z + (int) Math.round(l.tipZ() * out), py = y;
            // what comes down further than is seen lies at the last place that is
            while (out > 0 && cells.at(px, py, pz) == Stuff.UNKNOWN) {
                out = Math.max(0, out - 1);
                px = x + (int) Math.round(l.tipX() * out);
                pz = z + (int) Math.round(l.tipZ() * out);
            }
            py = Column.up(cells, this::full, px, py, pz);
            if (py == Column.NOWHERE) continue;
            py = Column.down(this::full, px, py, pz);
            // a heap runs down where it is steeper than its own slope
            for (int s = 0; s < 8; s++) {
                int best = py - 1, bx = 0, bz = 0, turn = (int) (Break.hash(x, y + s, z) * 4);
                for (int k = 0; k < 4; k++) {
                    int q = k + turn & 3, nx = px + (q == 0 ? 1 : q == 1 ? -1 : 0), nz = pz + (q == 2 ? 1 : q == 3 ? -1 : 0);
                    if (full(nx, py, nz)) continue;
                    int ny = Column.down(this::full, nx, py, nz);
                    if (ny < best) {
                        best = ny;
                        bx = nx;
                        bz = nz;
                    }
                }
                if (best == py - 1) break;
                px = bx;
                py = best;
                pz = bz;
            }
            pile.add(key(px, py, pz));
            lies.add(new int[]{px, py, pz, x, y, z});
        }
    }
}
