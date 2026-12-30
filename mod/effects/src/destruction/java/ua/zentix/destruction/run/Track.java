package ua.zentix.destruction.run;

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntUnaryOperator;
import org.joml.Vector3f;

/**
 * Turns what a {@link Collapse} changed in a tick into bytes for the players who see it; {@link Shown} is the other end. A block is
 * told once: what it is and where it stood. A piece that breaks tells only which of its blocks went where. A piece in the air is told
 * again only when it goes elsewhere than the players' own sum ({@link Flight}) says.
 * <p>
 * Order of a tick: new blocks; breaks and rests in the order they happened; corrections.
 */
public final class Track {
    /** Error that is let be, blocks: place, and turn at the rim. */
    private static final float NEAR = .1f;
    static final int BLOCKS = 1, FREE = 2, BREAK = 3, REST = 4, MOVE = 5, BLOWS = 6, BITS = 7, LIE = 8, END = 0;

    /** Blows within a cube of this side are told as one, blocks. */
    private static final int CLOSE = 4;

    private final Collapse c;
    private final IntUnaryOperator state;
    private final Int2ObjectOpenHashMap<Flight> seen = new Int2ObjectOpenHashMap<>();
    private int told;

    /** {@code state}: number of a block of the event to the number of its look (block state). */
    public Track(Collapse c, IntUnaryOperator state) {
        this.c = c;
        this.state = state;
    }

    /** The changes since the last call; call before {@link Collapse#taken}. {@code dt}: seconds since then. */
    public byte[] tick(float dt) {
        Wire w = new Wire();
        flown = null;
        blocks(w, told, c.count);
        bits(w);
        told = c.count;
        Int2IntOpenHashMap rests = new Int2IntOpenHashMap();
        rests.defaultReturnValue(-1);
        for (int i = 0; i < c.rests.size(); i++) rests.put(c.rests.get(i).block(), i);
        for (Flight f : seen.values()) f.go(dt);
        // pieces are born in runs of one parent, and a parent is gone once its run is over
        List<Piece> born = c.born;
        Int2ObjectOpenHashMap<Piece> ended = new Int2ObjectOpenHashMap<>();
        for (Piece p : c.gone) ended.put(p.id, p);
        for (int i = 0; i < born.size(); ) {
            Piece p = born.get(i);
            if (p.parent == 0) {
                w.put(FREE);
                w.number(p.id);
                w.number(p.size());
                cells(w, p);
                start(p, w);
                i++;
                continue;
            }
            int j = i;
            while (j < born.size() && born.get(j).parent == p.parent) j++;
            broke(w, ended.remove(p.parent), born.subList(i, j));
            i = j;
        }
        for (Piece p : c.gone) if (ended.containsKey(p.id)) settled(w, p, rests);
        List<Piece> off = new ArrayList<>();
        for (Piece p : c.pieces) if (astray(p, seen.get(p.id))) off.add(p);
        if (!off.isEmpty()) {
            w.put(MOVE);
            w.number(off.size());
            int last = 0;
            for (Piece p : off) {
                Flight f = seen.get(p.id);
                w.signed(p.id - last);
                last = p.id;
                take(f, p);
                w.put(f.held ? 1 : 0);
                f.write(w);
            }
        }
        blows(w);
        w.put(END);
        return w.done();
    }

    /** Blows close together are one: the players hear and see no more of them, and a falling house hits in thousands of places. */
    private void blows(Wire w) {
        Map<List<Integer>, float[]> by = new LinkedHashMap<>();
        for (Collapse.Blow b : c.blows) {
            float[] s = by.computeIfAbsent(List.of(Math.floorDiv((int) Math.floor(b.x()), CLOSE), Math.floorDiv((int) Math.floor(b.y()), CLOSE), Math.floorDiv((int) Math.floor(b.z()), CLOSE)), k -> new float[8]);
            float strong = Math.max(b.joules(), b.broke());
            s[0] += b.x() * strong;
            s[1] += b.y() * strong;
            s[2] += b.z() * strong;
            s[7] += strong;
            s[3] += b.joules();
            s[6] += b.broke();
            if (b.broke() >= s[4]) { // the dust and its colour are of what broke, not of what bounced beside it
                s[4] = b.broke();
                s[5] = b.block();
            }
        }
        by.values().removeIf(s -> s[7] < 1000);
        if (by.isEmpty()) return;
        w.put(BLOWS);
        w.number(by.size());
        for (float[] s : by.values()) {
            w.signed(Math.round(s[0] / s[7] * 4));
            w.signed(Math.round(s[1] / s[7] * 4));
            w.signed(Math.round(s[2] / s[7] * 4));
            w.number((int) s[5]);
            w.number(Math.round(s[3] / 500));
            w.number(Math.round(s[6] / 500));
        }
    }

    /** Its last cell is not its first. */
    private boolean lies(int b) {
        return c.cellX(b) != c.fromX[b] || c.cellY(b) != c.fromY[b] || c.cellZ(b) != c.fromZ[b];
    }

    /** Everything as it is now, for a player who comes later. */
    public byte[] whole() {
        Wire w = new Wire();
        blocks(w, 0, told);
        w.put(LIE);
        int n = 0;
        for (int b = 0; b < told; b++) if (lies(b)) n++;
        w.number(n);
        for (int b = 0, last = 0; b < told; b++) if (lies(b)) {
            w.number(b - last);
            last = b;
            w.signed(c.cellX(b) - c.fromX[b]);
            w.signed(c.cellY(b) - c.fromY[b]);
            w.signed(c.cellZ(b) - c.fromZ[b]);
        }
        for (Piece p : c.pieces) {
            Flight f = seen.get(p.id);
            if (f == null) continue;
            w.put(FREE);
            w.number(p.id);
            w.number(p.size());
            cells(w, p);
            w.number(Math.round(p.drag * Shown.DRAGS));
            f.write(w);
        }
        // one that leans or lies is held where it is: on its own it would sink until the next word of it
        List<Piece> held = new ArrayList<>();
        for (Piece p : c.pieces) if (seen.containsKey(p.id) && seen.get(p.id).held) held.add(p);
        if (!held.isEmpty()) {
            w.put(MOVE);
            w.number(held.size());
            int last = 0;
            for (Piece p : held) {
                w.signed(p.id - last);
                last = p.id;
                w.put(1);
                seen.get(p.id).write(w);
            }
        }
        w.put(END);
        return w.done();
    }

    private void blocks(Wire w, int from, int to) {
        if (from == to) return;
        IntArrayList palette = new IntArrayList();
        Int2IntOpenHashMap index = new Int2IntOpenHashMap();
        index.defaultReturnValue(-1);
        int[] look = new int[to - from];
        for (int i = from; i < to; i++) {
            int s = state.applyAsInt(i), k = index.get(s);
            if (k < 0) {
                index.put(s, k = palette.size());
                palette.add(s);
            }
            look[i - from] = k;
        }
        w.put(BLOCKS);
        w.number(from);
        w.number(to - from);
        w.number(palette.size());
        for (int s : palette) w.number(s);
        int wide = 32 - Integer.numberOfLeadingZeros(palette.size() - 1);
        for (int k : look) w.bits(k, wide);
        w.flush();
        // neighbours follow each other: small steps
        int x = c.x0, y = c.y0, z = c.z0;
        for (int i = from; i < to; i++) {
            w.signed(c.fromX[i] - x);
            w.signed(c.fromY[i] - y);
            w.signed(c.fromZ[i] - z);
            x = c.fromX[i];
            y = c.fromY[i];
            z = c.fromZ[i];
        }
    }

    /** Blocks that went to bits where they stood, with the speed they were struck with. */
    private void bits(Wire w) {
        List<Collapse.Crumb> fresh = new ArrayList<>();
        for (Collapse.Crumb b : c.crumbs) if (b.block() >= told && Math.abs(b.vx()) + Math.abs(b.vy()) + Math.abs(b.vz()) > .5f && !flew(b.block())) fresh.add(b);
        if (fresh.isEmpty()) return;
        w.put(BITS);
        w.number(fresh.size());
        for (Collapse.Crumb b : fresh) {
            w.number(b.block() - told);
            w.speed(new Vector3f(b.vx(), b.vy(), b.vz()));
        }
    }

    /** The block was in a piece since the last tick: its bits are told with the break. */
    private boolean flew(int block) {
        if (flown == null) {
            flown = new it.unimi.dsi.fastutil.ints.IntOpenHashSet();
            for (Piece p : c.born) if (p.parent == 0) for (int b : p.block) flown.add(b);
        }
        return flown.contains(block);
    }

    private it.unimi.dsi.fastutil.ints.IntOpenHashSet flown;

    /** Numbers and lattice places of the blocks of a piece; blocks from the world mostly follow each other. */
    private static void cells(Wire w, Piece p) {
        int b = 0, x = 0, y = 0, z = 0;
        for (int k = 0; k < p.size(); k++) {
            w.signed(p.block[k] - b);
            w.signed(p.lx[k] - x);
            w.signed(p.ly[k] - y);
            w.signed(p.lz[k] - z);
            b = p.block[k];
            x = p.lx[k];
            y = p.ly[k];
            z = p.lz[k];
        }
        w.signed(Math.round(p.cx * 256));
        w.signed(Math.round(p.cy * 256));
        w.signed(Math.round(p.cz * 256));
    }

    private void start(Piece p, Wire w) {
        Flight f = new Flight();
        f.at.set(p.bornAt);
        f.turn.set(p.bornTurn);
        f.speed.set(p.bornSpeed);
        f.spin.set(p.bornSpin);
        f.drag = p.drag;
        w.number(Math.round(p.drag * Shown.DRAGS));
        f.write(w);
        seen.put(p.id, f);
    }

    /** Which block of the parent went to which child, 0: to bits. */
    private void broke(Wire w, Piece parent, List<Piece> parts) {
        Int2IntOpenHashMap to = new Int2IntOpenHashMap();
        for (int i = 0; i < parts.size(); i++) for (int b : parts.get(i).block) to.put(b, i + 1);
        w.put(BREAK);
        w.number(parent.id);
        w.number(parts.size());
        int wide = 32 - Integer.numberOfLeadingZeros(parts.size());
        for (int b : parent.block) w.bits(to.get(b), wide);
        w.flush();
        seen.remove(parent.id);
        for (Piece p : parts) {
            w.number(p.id - parent.id);
            w.signed(Math.round(p.cx * 256));
            w.signed(Math.round(p.cy * 256));
            w.signed(Math.round(p.cz * 256));
            start(p, w);
        }
    }

    private void settled(Wire w, Piece p, Int2IntOpenHashMap rests) {
        w.put(REST);
        w.number(p.id);
        int x = (int) Math.floor(p.at.x), y = (int) Math.floor(p.at.y), z = (int) Math.floor(p.at.z);
        w.signed(x);
        w.signed(y);
        w.signed(z);
        for (int b : p.block) {
            int i = rests.get(b);
            w.put(i < 0 ? 0 : 1);
            if (i < 0) continue;
            Collapse.Rest r = c.rests.get(i);
            w.signed(r.x() - c.x0 - x);
            w.signed(r.y() - c.y0 - y);
            w.signed(r.z() - c.z0 - z);
        }
        seen.remove(p.id);
    }

    private static boolean astray(Piece p, Flight f) {
        boolean slow = p.speed.lengthSquared() < .04f && p.spin.lengthSquared() < .04f;
        if (f.at.distanceSquared(p.at) > NEAR * NEAR) return true;
        float dot = Math.abs(f.turn.dot(p.turn)), angle = 2 * (float) Math.acos(Math.min(1, dot));
        if (angle * Math.max(.7f, p.radius) > NEAR * 1.5f) return true;
        // at rest and not yet told so: gravity would pull it through the floor on the players' side
        return slow && !f.held;
    }

    private static void take(Flight f, Piece p) {
        f.at.set(p.at);
        f.turn.set(p.turn);
        f.speed.set(p.speed);
        f.spin.set(p.spin);
        Vector3f d = new Vector3f(p.speed).sub(p.speedWas);
        f.held = d.y > -.5f * Collapse.G * Collapse.DT && Math.abs(p.speed.y) < 1;
    }
}
