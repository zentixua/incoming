package ua.zentix.blast.law;

import java.util.Arrays;
import ua.zentix.base.api.Shock;
import ua.zentix.destruction.law.Break;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Removals;
import ua.zentix.destruction.law.Stuff;

/**
 * The wave through blocks: a front that grows cell by cell from the charge. Every cell takes from the cells between it and the charge,
 * by how the way from the charge crosses them; a block in the way answers {@link Break#ask} with what it lets on, and the wave turns
 * into the shade from the side. One pass whatever the charge, no rays: near cells are not asked twice, far ones are not missed.
 * <p>
 * Runs on a snapshot, off the server thread. {@link #peakAt} and {@link #impulseAt} stay readable for bodies afterwards. One instance is
 * reused by its thread.
 */
public final class Wave {
    /**
     * What the weakest wall, boards, still gives way to at some pressure and momentum, kPa and Pa·s: (p - 8)·(i - 95) = 800, drawn just
     * outside what {@link Break} answers for charges from 1 kg to 5 t (tested). Glass goes further and is swept by a simpler rule.
     */
    private static final double SOFT_P = 8, SOFT_I = 95, SOFT = 800;
    /** Furthest the front is followed, blocks. */
    public static final int FURTHEST = 64;
    /** What is left of the wave a metre further round a corner (est.; behind a wall as high as the way to it about a third is left, UFC 3-340-02). */
    private static final float BEND_PEAK = .85f, BEND_IMPULSE = .9f;

    /** What the front does to one block. */
    public interface Broken {
        void at(int x, int y, int z, double seconds, double vx, double vy, double vz);

        /** It held, bent this far by now ({@link Break#strain}). */
        default void held(int x, int y, int z, double strain) {}
    }

    private int r, side, ox, oy, oz;
    private double cx, cy, cz, kg;
    /** Shares of the open wave behind each cell; what reaches a solid one from outside is not kept. */
    private float[] peak = new float[0], impulse = new float[0];
    private byte[] solid = new byte[0];
    /** Where in the layer a cell stands, true only if the layer says so too. */
    private int[] slot = new int[0];
    private float[] arrival;
    private int[] layer = new int[1024];
    private float[] in = new float[1024], late = new float[1024];

    /**
     * @param kg working charge ({@link Charge#working})
     * @param contact what the charge opened by touch; each block of its hole lets {@link Removals#lets} on
     */
    public void run(Cells cells, double x, double y, double z, double kg, Removals contact, Broken out) {
        cx = x;
        cy = y;
        cz = z;
        this.kg = kg;
        r = reach(kg);
        side = 2 * r + 1;
        int all = side * side * side;
        if (peak.length < all) {
            peak = new float[all];
            impulse = new float[all];
            solid = new byte[all];
            slot = new int[all];
        } else {
            Arrays.fill(peak, 0, all, 0);
            Arrays.fill(impulse, 0, all, 0);
            Arrays.fill(solid, 0, all, (byte) 0);
        }
        arrival = Shock.arrival(2 * r, kg);
        ox = Charge.floor(x) - r;
        oy = Charge.floor(y) - r;
        oz = Charge.floor(z) - r;
        if (contact != null) for (int i = 0; i < contact.size; i++) {
            int c = cell(contact.x[i], contact.y[i], contact.z[i]);
            // 1: something stands there, 2: opened by the hole, 3: dug out or water, nothing goes through
            if (c < 0) continue;
            solid[c] = (byte) (contact.crater[i] ? 3 : 2);
            // what the hole lets on is there before the front comes round
            if (!contact.crater[i]) peak[c] = impulse[c] = contact.lets[i];
        }
        int start = cell(Charge.floor(x), Charge.floor(y), Charge.floor(z));
        peak[start] = impulse[start] = 1;
        double limit = (r + .5) * (r + .5);
        for (int n = 1; n <= 3 * r; n++) {
            int count = gather(cells, n, limit);
            if (count == 0) break;
            count = turn(cells, count, limit);
            for (int k = 0; k < count; k++) if (solid[layer[k]] == 1) hit(cells, layer[k], in[k], late[k], out);
        }
    }

    /** Blocks to follow the front of a working charge to. */
    public static int reach(double kg) {
        int m = 2;
        while (m < FURTHEST) {
            double p = Shock.peak(m, kg) / 1000 - SOFT_P, i = Shock.impulse(m, kg) - SOFT_I;
            if (p <= 0 || i <= 0 || p * i < SOFT) break;
            m++;
        }
        return m;
    }

    /** The cells n steps from the charge that anything can reach, with what comes straight to them. */
    private int gather(Cells cells, int n, double limit) {
        int count = 0, yz = side * side;
        for (int dx = -Math.min(n, r); dx <= Math.min(n, r); dx++) {
            int left = n - Math.abs(dx);
            for (int dy = -Math.min(left, r); dy <= Math.min(left, r); dy++) {
                int rest = left - Math.abs(dy);
                if (rest > r || dx * dx + dy * dy + rest * rest > limit) continue;
                for (int s = rest == 0 ? 1 : -1; s <= 1; s += 2) {
                    int dz = rest * s, i = (dx + r) * yz + (dy + r) * side + dz + r;
                    int px = i - Integer.signum(dx) * yz, py = i - Integer.signum(dy) * side, pz = i - Integer.signum(dz);
                    float wx = Math.abs(dx) / (float) n, wy = Math.abs(dy) / (float) n, wz = rest / (float) n;
                    float p = wx * peak[px] + wy * peak[py] + wz * peak[pz], q = wx * impulse[px] + wy * impulse[py] + wz * impulse[pz];
                    byte was = solid[i];
                    // a dark cell is not even read; light from the side finds it later
                    if (p <= 0 && was != 2) continue;
                    if (was == 0) {
                        Stuff c = cells.at(ox + dx + r, oy + dy + r, oz + dz + r);
                        if (c != Stuff.AIR) solid[i] = was = (byte) (Blast.water(c) ? 3 : 1);
                    }
                    if (was == 1) {
                        // a face is met by the whole wave in front of it, whatever shades the block's neighbours in the wall
                        p = Math.max(p, Math.max(wx > 0 && solid[px] != 1 ? peak[px] : 0, Math.max(wy > 0 && solid[py] != 1 ? peak[py] : 0, wz > 0 && solid[pz] != 1 ? peak[pz] : 0)));
                        q = Math.max(q, Math.max(wx > 0 && solid[px] != 1 ? impulse[px] : 0, Math.max(wy > 0 && solid[py] != 1 ? impulse[py] : 0, wz > 0 && solid[pz] != 1 ? impulse[pz] : 0)));
                    } else {
                        if (was == 2) {
                            p = Math.max(p, peak[i]);
                            q = Math.max(q, impulse[i]);
                        } else if (was == 3) p = q = 0;
                        peak[i] = p;
                        impulse[i] = q;
                    }
                    count = add(count, i, p, q);
                }
            }
        }
        return count;
    }

    private int add(int count, int i, float p, float q) {
        if (count == layer.length) {
            layer = Arrays.copyOf(layer, count * 2);
            in = Arrays.copyOf(in, count * 2);
            late = Arrays.copyOf(late, count * 2);
        }
        slot[i] = count;
        layer[count] = i;
        in[count] = p;
        late[count] = q;
        return count + 1;
    }

    /** Into the shade from the side: between cells equally far from the charge that touch by an edge, past an open corner. */
    private int turn(Cells cells, int count, double limit) {
        int yz = side * side, lit = count;
        for (int k = 0; k < lit; k++) {
            int i = layer[k], x = i / yz - r, y = i / side % side - r, z = i % side - r;
            boolean dim = in[k] < BEND_PEAK;
            // in the open there is nothing to turn into: the ways here from the charge are all lit
            if (!dim && !(x != 0 && shaded(i - Integer.signum(x) * yz) || y != 0 && shaded(i - Integer.signum(y) * side) || z != 0 && shaded(i - Integer.signum(z)))) continue;
            if (!dim && (solid[i] == 1 || peak[i] * BEND_PEAK < .01f)) continue;
            int n = Math.abs(x) + Math.abs(y) + Math.abs(z);
            for (int e = 0; e < 12; e++) {
                int a = e >> 2, u = (e & 1) * 2 - 1, v = (e & 2) - 1;
                int ax = a == 2 ? 0 : u, ay = a == 0 ? v : a == 2 ? u : 0, az = a == 0 ? 0 : v, bx = x + ax, by = y + ay, bz = z + az;
                if (Math.abs(bx) + Math.abs(by) + Math.abs(bz) != n || bx * bx + by * by + bz * bz > limit || bx < -r || by < -r || bz < -r || bx > r || by > r || bz > r) continue;
                count = trade(cells, k, i + ax * yz + ay * side + az, dim, a == 2 ? i + ay * side : i + ax * yz, a == 0 ? i + ay * side : i + az, lit, count);
            }
        }
        for (int k = 0; k < count; k++) if (solid[layer[k]] != 1) {
            peak[layer[k]] = in[k];
            impulse[layer[k]] = late[k];
        }
        return count;
    }

    /**
     * What a lit cell of the layer gives to one beside it, and a dim one takes. On its own: as one method with the loops round it the compiler
     * worked on it for a second, and the first big charge of a game waited for that.
     *
     * @param one another: the two cells between them; both shut, nothing passes
     * @return cells in the layer now
     */
    private int trade(Cells cells, int k, int j, boolean dim, int one, int another, int lit, int count) {
        int i = layer[k], m = slot[j];
        float p = solid[i] == 1 ? 0 : peak[i] * BEND_PEAK;
        boolean known = m < count && layer[m] == j, gives = p >= .01f && solid[j] != 3 && !(known && in[m] >= p);
        boolean takes = dim && known && m < lit && solid[j] != 1 && solid[i] != 3 && peak[j] * BEND_PEAK > in[k];
        if (!gives && !takes || shut(cells, one) && shut(cells, another)) return count;
        if (takes) {
            in[k] = peak[j] * BEND_PEAK;
            late[k] = Math.max(late[k], impulse[j] * BEND_IMPULSE);
        }
        if (!gives) return count;
        float q = impulse[i] * BEND_IMPULSE;
        if (known) {
            in[m] = p;
            late[m] = Math.max(late[m], q);
            return count;
        }
        shut(cells, j);
        return add(count, j, p, q);
    }

    private boolean shaded(int i) {
        return solid[i] != 0 || peak[i] < BEND_PEAK;
    }

    /** Whether something stands in a cell; remembered. */
    private boolean shut(Cells cells, int i) {
        if (solid[i] == 0 && peak[i] == 0) {
            Stuff c = cells.at(ox + i / (side * side), oy + i / side % side, oz + i % side);
            if (c != Stuff.AIR) solid[i] = (byte) (Blast.water(c) ? 3 : 1);
        }
        return solid[i] == 1 || solid[i] == 3;
    }

    private void hit(Cells cells, int i, float p, float q, Broken out) {
        if (p <= .002f) return;
        int yz = side * side, x = ox + i / yz, y = oy + i / side % side, z = oz + i % side;
        double dx = x + .5 - cx, dy = y + .5 - cy, dz = z + .5 - cz, d = Math.max(.1, Math.sqrt(dx * dx + dy * dy + dz * dz)), near = Math.max(.5, d - .5);
        long a = Break.ask(cells, x, y, z, Shock.peak(near, kg) * p, Shock.impulse(near, kg) * q, dx / d, dy / d, dz / d);
        peak[i] = (float) (p * Break.peakShare(a));
        impulse[i] = (float) (q * Break.impulseShare(a));
        if (!Break.breaks(a)) {
            out.held(x, y, z, Break.strain(a));
            return;
        }
        // half along the wave, half the way the wall gives
        double v = Break.speed(a), sx = dx / d + Break.wayX(a), sy = dy / d + Break.wayY(a), sz = dz / d + Break.wayZ(a), l = Math.sqrt(sx * sx + sy * sy + sz * sz);
        if (l < 1e-3) l = 1;
        out.at(x, y, z, seconds(near), sx / l * v, sy / l * v, sz / l * v);
    }

    void clear() {
        side = 0;
    }

    /** Forgets the wave and gives its memory back: a strong one takes tens of megabytes. */
    public void free() {
        side = 0;
        peak = impulse = new float[0];
        solid = new byte[0];
        slot = new int[0];
    }

    private int cell(int x, int y, int z) {
        x -= ox;
        y -= oy;
        z -= oz;
        return x < 0 || y < 0 || z < 0 || x >= side || y >= side || z >= side ? -1 : (x * side + y) * side + z;
    }

    /** When the front has gone {@code d} metres. */
    public double seconds(double d) {
        int m = (int) d;
        if (m >= arrival.length - 1) return arrival[arrival.length - 1] + (d - arrival.length + 1) / Shock.SOUND;
        return arrival[m] + (arrival[m + 1] - arrival[m]) * (d - m);
    }

    /** Overpressure of the wave that came to a place, Pa; 0: none or out of reach. */
    public double peakAt(double x, double y, double z) {
        int c = cell(Charge.floor(x), Charge.floor(y), Charge.floor(z));
        return c < 0 ? 0 : peak[c] * Shock.peak(away(x, y, z), kg);
    }

    /** Impulse of the wave that came to a place, Pa·s. */
    public double impulseAt(double x, double y, double z) {
        int c = cell(Charge.floor(x), Charge.floor(y), Charge.floor(z));
        return c < 0 ? 0 : impulse[c] * Shock.impulse(away(x, y, z), kg);
    }

    /** Share of the open wave that came to a place, 0..1. */
    public double shareAt(double x, double y, double z) {
        int c = cell(Charge.floor(x), Charge.floor(y), Charge.floor(z));
        return c < 0 ? 0 : peak[c];
    }

    /**
     * Kilograms in the open that would give the wave that came out to the rim: what a cellar or a closed house kept in is missing. Far away the
     * wave heals behind what it went round, so the mean over the sky decides.
     */
    public double beyond() {
        if (side == 0) return 0;
        double all = 0;
        int n = 0;
        for (int k = 0; k < 48; k++) {
            double up = Math.sin(Math.PI / 2 * (k % 3 + .5) / 3), flat = Math.sqrt(1 - up * up), turn = Math.PI / 8 * (k / 3), d = r - 1;
            all += shareAt(cx + d * flat * Math.cos(turn), cy + .5 + d * up, cz + d * flat * Math.sin(turn));
            n++;
        }
        double share = Math.min(1, all / n);
        return kg * share * share * share;
    }

    /** The same as a share of the charge. */
    public double away() {
        return kg > 0 ? beyond() / kg : 0;
    }

    private double away(double x, double y, double z) {
        return Math.max(.3, Math.sqrt((x - cx) * (x - cx) + (y - cy) * (y - cy) + (z - cz) * (z - cz)));
    }

    /** Blocks the front was followed to. */
    public int radius() {
        return r;
    }
}
