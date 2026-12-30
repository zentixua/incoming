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

    /** A piece as it is drawn. */
    public static final class Part {
        public final int id;
        /** Numbers of its blocks and their places in the lattice. */
        public final int[] block, lx, ly, lz;
        public final float cx, cy, cz;
        /** How far its furthest block is from the centre. */
        public final float radius;
        final Flight flight = new Flight();
        /** What is left of the last correction: fades within a tenth of a second or so, so nothing jumps. */
        final Vector3f off = new Vector3f();
        final Quaternionf turned = new Quaternionf();

        Part(int id, int[] block, int[] lx, int[] ly, int[] lz, float cx, float cy, float cz) {
            this.id = id;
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

    /** One packet of {@link Track}; a broken one throws {@link IllegalStateException}. */
    public void read(byte[] data) {
        Wire w = new Wire(data);
        fresh = count;
        while (true) {
            int kind = w.get();
            switch (kind) {
                case Track.END -> {
                    return;
                }
                case Track.BLOCKS -> blocks(w);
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
                case Track.FREE -> free(w);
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

    private void blocks(Wire w) {
        int from = w.count(MOST), n = w.count(MOST), to = from + n;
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
        int[] palette = new int[w.count(n)];
        for (int i = 0; i < palette.length; i++) palette[i] = w.number();
        int wide = 32 - Integer.numberOfLeadingZeros(palette.length - 1);
        for (int i = from; i < to; i++) {
            int k = w.bits(wide);
            if (k >= palette.length) throw new IllegalStateException("look " + k);
            state[i] = palette[k];
        }
        w.align();
        int x = x0, y = y0, z = z0;
        for (int i = from; i < to; i++) {
            liesX[i] = fromX[i] = x += w.signed();
            liesY[i] = fromY[i] = y += w.signed();
            liesZ[i] = fromZ[i] = z += w.signed();
            left.add(i);
        }
        fresh = from;
        count = Math.max(count, to);
    }

    private void free(Wire w) {
        int id = w.number(), n = w.count(MOST), b = 0, x = 0, y = 0, z = 0;
        int[] block = new int[n], lx = new int[n], ly = new int[n], lz = new int[n];
        for (int k = 0; k < n; k++) {
            block[k] = b += w.signed();
            if (b < 0 || b >= count) throw new IllegalStateException("block " + b);
            // rubble that falls on
            if (b < fresh) left.add(b);
            lx[k] = x += w.signed();
            ly[k] = y += w.signed();
            lz[k] = z += w.signed();
        }
        Part p = new Part(id, block, lx, ly, lz, w.signed() / 256f, w.signed() / 256f, w.signed() / 256f);
        p.flight.drag = w.number() / DRAGS;
        p.flight.read(w);
        parts.put(id, p);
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
        for (int i = 1; i <= n; i++) {
            int id = p.id + w.number(), m = many[i], c = 0;
            int[] block = new int[m], lx = new int[m], ly = new int[m], lz = new int[m];
            for (int k = 0; k < to.length; k++) if (to[k] == i) {
                block[c] = p.block[k];
                lx[c] = p.lx[k];
                ly[c] = p.ly[k];
                lz[c++] = p.lz[k];
            }
            Part q = new Part(id, block, lx, ly, lz, w.signed() / 256f, w.signed() / 256f, w.signed() / 256f);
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
