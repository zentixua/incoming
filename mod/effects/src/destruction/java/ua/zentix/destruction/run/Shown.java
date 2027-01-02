package ua.zentix.destruction.run;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3i;

/** An event on the player's side: what {@link Track} told, carried on between its words. */
public final class Shown {
    private static final int MOST = 1 << 20;

    /** A piece by itself, at the origin, for who tries what is done with it. */
    public static Part part(int id, int[] block, int[] lx, int[] ly, int[] lz, float cx, float cy, float cz) {
        return new Part(id, -1, block, lx, ly, lz, cx, cy, cz);
    }

    /** A piece as it is drawn. */
    public static final class Part {
        public final int id;
        /** Numbers of its blocks and their places in the lattice. */
        public final int[] block, lx, ly, lz;
        public final float cx, cy, cz;
        /** How far its furthest block is from the centre. */
        public final float radius;
        /** The piece it broke off, of those there were before the last packet; -1: it let go of what stands. */
        public final int from;
        final Flight flight = new Flight();
        /** What is left of the last correction: fades within a tenth of a second or so, so nothing jumps. */
        final Vector3f off = new Vector3f();
        final Quaternionf turned = new Quaternionf();

        Part(int id, int from, int[] block, int[] lx, int[] ly, int[] lz, float cx, float cy, float cz) {
            this.id = id;
            this.from = from;
            this.block = block;
            this.lx = lx;
            this.ly = ly;
            this.lz = lz;
            this.cx = cx;
            this.cy = cy;
            this.cz = cz;
            float far = 0;
            for (int k = 0; k < block.length; k++) far = Math.max(far, Vector3f.distanceSquared(lx[k], ly[k], lz[k], cx, cy, cz));
            radius = (float) Math.sqrt(far);
        }

        /** Centre of mass, from the event's origin. */
        public Vector3f at(Vector3f out) {
            return out.set(flight.at).add(off);
        }

        public Quaternionf turn(Quaternionf out) {
            return out.set(turned).mul(flight.turn);
        }

        public Vector3f speed(Vector3f out) {
            return out.set(flight.speed);
        }

        public Vector3f spin(Vector3f out) {
            return out.set(flight.spin);
        }

        /** Centre of block {@code k} now. */
        public Vector3f centre(int k, Vector3f out) {
            return turn(new Quaternionf()).transform(out.set(lx[k] - cx, ly[k] - cy, lz[k] - cz)).add(flight.at).add(off);
        }
    }

    /** A block on its last quarter of a second into the grid. */
    public record Lies(int block, int x, int y, int z, Vector3f from, Quaternionf turn) {}
    /** A block that went to bits. */
    public record Bit(int block, Vector3f at, Vector3f speed) {}

    public final int x0, y0, z0;
    /** By number: look and first place of every block of the event. */
    public int[] state = new int[256], fromX = new int[256], fromY = new int[256], fromZ = new int[256];
    /** The cell a block stands or lies in, by number; for {@link #left} the one it left. */
    public int[] liesX = new int[256], liesY = new int[256], liesZ = new int[256];
    public int count;
    public final Int2ObjectOpenHashMap<Part> parts = new Int2ObjectOpenHashMap<>();
    /** Since the caller last cleared them: numbers of blocks out of the world, blocks at rest, bits, blows. */
    public final it.unimi.dsi.fastutil.ints.IntArrayList left = new it.unimi.dsi.fastutil.ints.IntArrayList();
    public final List<Lies> lies = new ArrayList<>();
    public final List<Bit> bits = new ArrayList<>();
    public final List<Collapse.Blow> blows = new ArrayList<>();

    /** Cells left in the {@link #past} with nothing in them since, and the block that left: the server may take it out of the world some ticks later. The caller clears it. */
    public final Map<Vector3i, Integer> holes = new HashMap<>();

    private int fresh;
    /** Pieces there were before this packet. */
    private final it.unimi.dsi.fastutil.ints.IntOpenHashSet old = new it.unimi.dsi.fastutil.ints.IntOpenHashSet();

    public Shown(int x0, int y0, int z0) {
        this.x0 = x0;
        this.y0 = y0;
        this.z0 = z0;
    }

    /** Between packets: {@code dt} seconds on. */
    public void go(float dt) {
        float stays = (float) Math.exp(-dt * 18);
        for (Part p : parts.values()) {
            p.flight.go(dt);
            p.off.mul(stays);
            p.turned.slerp(new Quaternionf(), 1 - stays);
        }
    }

    /**
     * What was read since the lists were last cleared is past, and the world is further than that: the pieces are where they are, but none of their blocks is seen to come to rest, no blow is
     * heard, and no cell is cleared by now, for another block may lie there already. What was left and not lain in since is in {@link #holes}.
     */
    public void past() {
        for (int i = 0; i < left.size(); i++) {
            int b = left.getInt(i);
            holes.put(new Vector3i(liesX[b], liesY[b], liesZ[b]), b);
        }
        for (Lies l : lies) holes.remove(new Vector3i(l.x(), l.y(), l.z()));
        left.clear();
        lies.clear();
        bits.clear();
        blows.clear();
    }

    /** Steps of {@link Piece#drag} on the way. */
    static final float DRAGS = 1000;

    /** New blocks of a packet and the pieces they let go in, which need nothing of what was told before: read by the thread that takes the packet, for a tower's are long. */
    public static final class Ahead {
        /** Number of the first. */
        public final int from;
        public final int[] state, x, y, z;
        /** Their numbers. */
        private final int[] numbers;
        private final int end;
        private final List<Freed> freed = new ArrayList<>();

        private Ahead(Wire w, int x0, int y0, int z0) {
            from = w.count(MOST);
            int n = w.count(MOST);
            state = new int[n];
            x = new int[n];
            y = new int[n];
            z = new int[n];
            numbers = new int[n];
            for (int i = 0; i < n; i++) numbers[i] = from + i;
            int[] palette = new int[w.count(n)];
            for (int i = 0; i < palette.length; i++) palette[i] = w.number();
            int wide = 32 - Integer.numberOfLeadingZeros(palette.length - 1);
            for (int i = 0; i < n; i++) {
                int k = w.bits(wide);
                if (k >= palette.length) throw new IllegalStateException("look " + k);
                state[i] = palette[k];
            }
            w.align();
            for (int i = 0; i < n; i++) {
                x[i] = x0 += w.signed();
                y[i] = y0 += w.signed();
                z[i] = z0 += w.signed();
            }
            end = w.at;
        }

        /** Null: no new blocks in it. The places are from the fall's origin, as {@link Shown}'s. */
        @org.jetbrains.annotations.Nullable
        public static Ahead of(byte[] data, int x0, int y0, int z0) {
            Wire w = new Wire(data);
            if (w.get() != Track.BLOCKS) return null;
            Ahead a = new Ahead(w, x0, y0, z0);
            while (true) {
                int at = w.at, kind = w.get();
                if (kind == Track.BITS) for (int n = w.count(MOST); n > 0; n--) {
                    w.number();
                    w.speed(new Vector3f(), true);
                }
                else if (kind == Track.FREE) a.freed.add(new Freed(w, at, a.from, a.from + a.state.length));
                else return a;
            }
        }

        /** Pieces of nothing but these blocks. */
        public Iterable<Part> whole() {
            return () -> freed.stream().filter(f -> f.fell.isEmpty()).map(f -> f.part).iterator();
        }
    }

    /** A piece that let go, {@code at} to {@code end} of its packet; {@code fell}: blocks of it that lay as rubble. */
    private static final class Freed {
        final int at, end;
        final Part part;
        final it.unimi.dsi.fastutil.ints.IntArrayList fell = new it.unimi.dsi.fastutil.ints.IntArrayList();

        Freed(Wire w, int at, int fresh, int count) {
            this.at = at;
            int id = w.number(), n = w.count(MOST), b = 0, x = 0, y = 0, z = 0;
            int[] block = new int[n], lx = new int[n], ly = new int[n], lz = new int[n];
            for (int k = 0; k < n; k++) {
                block[k] = b += w.signed();
                if (b < 0 || b >= count) throw new IllegalStateException("block " + b);
                // rubble that falls on
                if (b < fresh) fell.add(b);
                lx[k] = x += w.signed();
                ly[k] = y += w.signed();
                lz[k] = z += w.signed();
            }
            part = new Part(id, -1, block, lx, ly, lz, w.signed() / 256f, w.signed() / 256f, w.signed() / 256f);
            part.flight.drag = w.number() / DRAGS;
            part.flight.read(w);
            end = w.at;
        }
    }

    /** One packet of {@link Track}; a broken one throws {@link IllegalStateException}. */
    public void read(byte[] data) {
        read(data, null);
    }

    /** @param ahead what of this very packet is read already */
    public void read(byte[] data, @org.jetbrains.annotations.Nullable Ahead ahead) {
        Wire w = new Wire(data);
        int freed = 0;
        fresh = count;
        old.clear();
        old.addAll(parts.keySet());
        while (true) {
            int kind = w.get();
            switch (kind) {
                case Track.END -> {
                    return;
                }
                case Track.BLOCKS -> {
                    Ahead a = ahead != null ? ahead : new Ahead(w, x0, y0, z0);
                    blocks(a);
                    w.at = a.end;
                }
                case Track.LIE -> {
                    int b = 0;
                    for (int n = w.count(MOST); n > 0; n--) {
                        b += w.number();
                        if (b < 0 || b >= count) throw new IllegalStateException("block " + b);
                        liesX[b] += w.signed();
                        liesY[b] += w.signed();
                        liesZ[b] += w.signed();
                    }
                }
                case Track.FREE -> {
                    Freed f = ahead != null && freed < ahead.freed.size() && ahead.freed.get(freed).at == w.at - 1 ? ahead.freed.get(freed++) : new Freed(w, 0, fresh, count);
                    left.addAll(f.fell);
                    parts.put(f.part.id, f.part);
                    w.at = f.end;
                }
                case Track.BREAK -> breaks(w);
                case Track.REST -> rest(w);
                case Track.MOVE -> {
                    int id = 0;
                    for (int n = w.count(MOST); n > 0; n--) {
                        Part p = part(id += w.signed());
                        Vector3f was = p.at(new Vector3f());
                        Quaternionf turn = p.turn(new Quaternionf());
                        p.flight.held = w.get() == 1;
                        p.flight.read(w);
                        p.off.set(was).sub(p.flight.at);
                        p.turned.set(turn).mul(new Quaternionf(p.flight.turn).conjugate());
                    }
                }
                case Track.BLOWS -> {
                    for (int n = w.count(MOST); n > 0; n--) {
                        var b = new Collapse.Blow(w.signed() / 4f, w.signed() / 4f, w.signed() / 4f, w.number(), w.number() * 500f, w.number() * 500f);
                        if (b.block() < 0 || b.block() >= count) throw new IllegalStateException("block " + b.block());
                        blows.add(b);
                    }
                }
                case Track.BITS -> {
                    for (int n = w.count(MOST); n > 0; n--) {
                        int b = fresh + w.number();
                        if (b < 0 || b >= count) throw new IllegalStateException("block " + b);
                        Vector3f v = new Vector3f();
                        w.speed(v, true);
                        bits.add(new Bit(b, new Vector3f(fromX[b] - x0 + .5f, fromY[b] - y0 + .5f, fromZ[b] - z0 + .5f), v));
                    }
                }
                default -> throw new IllegalStateException("kind " + kind);
            }
        }
    }

    private Part part(int id) {
        Part p = parts.get(id);
        if (p == null) throw new IllegalStateException("no piece " + id);
        return p;
    }

    private void blocks(Ahead a) {
        int from = a.from, n = a.state.length, to = from + n;
        if (to > state.length) {
            int size = Math.max(to, state.length * 2);
            state = Arrays.copyOf(state, size);
            fromX = Arrays.copyOf(fromX, size);
            fromY = Arrays.copyOf(fromY, size);
            fromZ = Arrays.copyOf(fromZ, size);
            liesX = Arrays.copyOf(liesX, size);
            liesY = Arrays.copyOf(liesY, size);
            liesZ = Arrays.copyOf(liesZ, size);
        }
        System.arraycopy(a.state, 0, state, from, n);
        for (int[] into : new int[][]{fromX, liesX}) System.arraycopy(a.x, 0, into, from, n);
        for (int[] into : new int[][]{fromY, liesY}) System.arraycopy(a.y, 0, into, from, n);
        for (int[] into : new int[][]{fromZ, liesZ}) System.arraycopy(a.z, 0, into, from, n);
        left.addElements(left.size(), a.numbers);
        fresh = from;
        count = Math.max(count, to);
    }

    private void breaks(Wire w) {
        Part p = part(w.number());
        int n = w.count(p.block.length), wide = 32 - Integer.numberOfLeadingZeros(n);
        int[] to = new int[p.block.length], many = new int[n + 1];
        for (int k = 0; k < to.length; k++) {
            to[k] = w.bits(wide);
            if (to[k] > n) throw new IllegalStateException("part " + to[k]);
            many[to[k]]++;
        }
        w.align();
        for (int k = 0; k < to.length; k++) if (to[k] == 0) bits.add(new Bit(p.block[k], p.centre(k, new Vector3f()), p.speed(new Vector3f()).mul(.5f)));
        int[][] all = new int[4 * n + 4][];
        for (int i = 4; i < all.length; i++) all[i] = new int[many[i / 4]];
        int[] c = new int[n + 1];
        for (int k = 0; k < to.length; k++) {
            int i = to[k];
            if (i == 0) continue;
            all[4 * i][c[i]] = p.block[k];
            all[4 * i + 1][c[i]] = p.lx[k];
            all[4 * i + 2][c[i]] = p.ly[k];
            all[4 * i + 3][c[i]++] = p.lz[k];
        }
        for (int i = 1; i <= n; i++) {
            int id = p.id + w.number();
            int[] block = all[4 * i], lx = all[4 * i + 1], ly = all[4 * i + 2], lz = all[4 * i + 3];
            Part q = new Part(id, old.contains(p.id) ? p.id : p.from, block, lx, ly, lz, w.signed() / 256f, w.signed() / 256f, w.signed() / 256f);
            q.flight.drag = w.number() / DRAGS;
            q.flight.read(w);
            parts.put(id, q);
        }
        parts.remove(p.id);
    }

    private void rest(Wire w) {
        Part p = part(w.number());
        int n = p.block.length, x = w.signed() + x0, y = w.signed() + y0, z = w.signed() + z0;
        int[] at = new int[n * 3];
        boolean[] stays = new boolean[n];
        for (int k = 0; k < n; k++) {
            stays[k] = w.get() == 1;
            if (!stays[k]) continue;
            at[k * 3] = w.signed();
            at[k * 3 + 1] = w.signed();
            at[k * 3 + 2] = w.signed();
        }
        for (int k = 0; k < n; k++) {
            Vector3f c = p.centre(k, new Vector3f());
            if (stays[k]) {
                int b = p.block[k];
                liesX[b] = at[k * 3] + x;
                liesY[b] = at[k * 3 + 1] + y;
                liesZ[b] = at[k * 3 + 2] + z;
                lies.add(new Lies(p.block[k], at[k * 3] + x, at[k * 3 + 1] + y, at[k * 3 + 2] + z, c, p.turn(new Quaternionf())));
            } else bits.add(new Bit(p.block[k], c, new Vector3f()));
        }
        parts.remove(p.id);
    }
}
