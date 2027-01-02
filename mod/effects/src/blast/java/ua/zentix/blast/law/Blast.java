package ua.zentix.blast.law;

import it.unimi.dsi.fastutil.HashCommon;
import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2FloatOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.Arrays;
import java.util.function.LongPredicate;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.Material;
import ua.zentix.destruction.law.Break;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Cut;
import ua.zentix.destruction.law.Opening;
import ua.zentix.destruction.law.Removals;
import ua.zentix.destruction.law.Stuff;

/**
 * One explosion from its kilograms and place: what it opens by touch, what its wave breaks, what its gases press out, in the order it
 * happens. Reused by its thread; {@link #wave} answers for bodies until the next run.
 */
public final class Blast {
    /** Speed pieces leave with at most, m/s. */
    private static final double FASTEST = 60;

    /**
     * Not physical: crater of a charge on the ground against the law's (1). The law digs one block for a TNT where the game digs a pit;
     * at 2 it is about three wide and one deep, the law comes back with 1.
     */
    public static final double CRATER = 2;
    /** Not physical: how high over bare ground a charge still digs, metres for the cube root of its kilograms; in life a crater is gone at a third of it. */
    private static final double OVER = 1;
    /** Share of the soil of a crater that is strewn as bits instead of lying about as whole blocks, half of them back in the pit (est.). */
    private static final double SCATTERED = .6;
    /**
     * Game rule, not physical: water takes the whole blast, as the game has it. Cannons, farms and moats are built on it. What a window
     * on the world gives for water and other liquids.
     */
    public static final Stuff WATER = new Stuff("water", Stuff.Form.VOID, 1000, 1, 0, 0, 0, 1, Cut.EARTH, false, 0, Stuff.Hold.NONE);

    static boolean water(Stuff s) {
        return s.form() == Stuff.Form.VOID && s.density() > 0;
    }

    public final Wave wave = new Wave();
    public final Room room = new Room();
    public final Removals contact = new Removals();
    /** Of the charge, what came out of the face it lies under, kg; in the air all of it. */
    public double out;
    /** Charge that works into the open, kg. */
    public double working;

    /** What went from under the ground into a hollow it broke through to: a blast of its own there, its blocks are among these; null: nothing did. */
    public @Nullable Blast inside;
    /** Where it began. */
    public double x, y, z;
    /** Ways looked along for such a hollow, and the step, m. */
    private static final int LOOKS = 400;
    private static final double STEP = .2;

    public int size;
    public long[] place = new long[256];
    public float[] seconds = new float[256], vx = new float[256], vy = new float[256], vz = new float[256];
    /** Dust only. */
    public boolean[] crushed = new boolean[256];
    /** Blocks that held but bent, by {@link Room#key}, and how far ({@link Break#strain}): what cracks. */
    public final Long2FloatOpenHashMap bent = new Long2FloatOpenHashMap();
    /** Bent less, a block shows nothing. */
    private static final double SHOWS = .2;
    /** Another law has said what goes and when ({@link #told}): nothing is added to it. */
    public boolean told;
    /** Of {@link #told} blocks those nothing pushes, by {@link Room#key}: they lose their hold and come down whole. */
    public final LongOpenHashSet drops = new LongOpenHashSet();
    /** The world of this run, for {@link #front}. */
    private Cells asked = Worn.NONE;
    private final Wave.Broken front = new Wave.Broken() {
        @Override
        public void at(int x, int y, int z, double t, double sx, double sy, double sz) {
            add(x, y, z, t, sx, sy, sz, false);
        }

        @Override
        public void held(int x, int y, int z, double strain) {
            if (strain < SHOWS || strain < asked.strain(x, y, z) + .01) return;
            Stuff.Form form = asked.at(x, y, z).form();
            if (form != Stuff.Form.PLATE && form != Stuff.Form.PANE) return;
            long k = Room.key(x, y, z);
            if (strain > bent.get(k)) bent.put(k, (float) strain);
        }
    };
    private final Long2DoubleOpenHashMap fast = new Long2DoubleOpenHashMap();
    private final Long2IntOpenHashMap index = new Long2IntOpenHashMap();

    {
        index.defaultReturnValue(-1);
    }

    /**
     * @param ax ay az unit way into the face the charge lies on; all zero: it hangs in the air
     * @param crater enlarges the crater alone, 1 = the law
     */
    public void run(Cells cells, double x, double y, double z, double kg, double ax, double ay, double az, double crater) {
        run(cells, x, y, z, kg, ax, ay, az, 0, crater);
    }

    /**
     * @param deep m under the face; the point stays before it, in the open, and gets what comes out
     */
    public void run(Cells cells, double x, double y, double z, double kg, double ax, double ay, double az, double deep, double crater) {
        size = 0;
        told = false;
        drops.clear();
        fast.clear();
        index.clear();
        bent.clear();
        contact.clear();
        working = 0;
        out = kg;
        room.clear();
        wave.clear();
        inside = null;
        asked = cells;
        this.x = x;
        this.y = y;
        this.z = z;
        if (!(kg > 0)) return;
        // a point on a face may round into the block: the charge lies before it
        for (int i = 0; i < 4 && (ax != 0 || ay != 0 || az != 0) && cells.at(Charge.floor(x), Charge.floor(y), Charge.floor(z)).solid(); i++) {
            x -= ax * .05;
            y -= ay * .05;
            z -= az * .05;
        }
        if (Water.in(cells, x, y, z)) {
            // nothing breaks; bodies in the water are Water's, those above it get what comes out
            double under = Water.depth(cells, x, y, z), out = kg * Water.vents(kg, under);
            if (out > .1) wave.run(cells, x, y + under + .05, z, out, null, (bx, by, bz, t, sx, sy, sz) -> {});
            asked = Worn.NONE;
            return;
        }
        if (ax != 0 || ay != 0 || az != 0) Opening.contact(cells, x, y, z, ax, ay, az, deep, kg, crater, contact);
        else if (crater > 0) dig(cells, x, y, z, kg, crater);
        for (int i = 0; i < contact.size; i++) add(contact.x[i], contact.y[i], contact.z[i], 0, contact.vx[i], contact.vy[i], contact.vz[i], contact.crushed[i] || contact.crater[i] && scattered(contact.x[i], contact.y[i], contact.z[i]));
        out = kg * Charge.vents(kg, deep);
        if (out > .1) {
            working = Charge.working(cells, x, y, z, out);
            wave.run(cells, x, y, z, working, contact, front);
            for (int i = 0; i < size; i++) fast.put(place[i], Math.sqrt(vx[i] * vx[i] + vy[i] * vy[i] + vz[i] * vz[i]));
            room.run(cells, x, y, z, out, contact, fast, front);
        }
        if (deep > 0) into(cells, x, y, z, kg, ax, ay, az, deep);
        for (int i = 0; i < size; i++) bent.remove(place[i]);
        // the world is not held until the next blast
        asked = Worn.NONE;
        sort();
    }

    /**
     * What does not come out of the ground stays in it, unless the charge has cut its way to a cave or a bunker: then it goes there, by the
     * thinnest way, less what cutting it took ({@link Removals#through} has the same measure for a wall).
     */
    private void into(Cells cells, double x, double y, double z, double kg, double ax, double ay, double az, double deep) {
        if (contact.size == 0) return;
        LongOpenHashSet cut = new LongOpenHashSet();
        for (int i = 0; i < contact.size; i++) cut.add(Room.key(contact.x[i], contact.y[i], contact.z[i]));
        double[] cuts = new double[Cut.values().length];
        for (Cut c : Cut.values()) cuts[c.ordinal()] = c.depth(kg, Cut.INSIDE);
        double cx = x + ax * deep, cy = y + ay * deep, cz = z + az * deep, far = cuts[Cut.EARTH.ordinal()] + 1, least = 1, ex = 0, ey = 0, ez = 0;
        // the hole itself goes as far as its material lets it
        for (int i = 0; i < contact.size; i++) if (!contact.crater[i]) {
            double dx = contact.x[i] + .5 - cx, dy = contact.y[i] + .5 - cy, dz = contact.z[i] + .5 - cz;
            far = Math.max(far, Math.sqrt(dx * dx + dy * dy + dz * dz) + 1.5);
        }
        for (int i = 0; i < LOOKS; i++) {
            double up = 1 - 2 * (i + .5) / LOOKS, flat = Math.sqrt(1 - up * up), turn = i * Math.PI * (3 - Math.sqrt(5)), wx = flat * Math.cos(turn), wz = flat * Math.sin(turn), used = 0;
            for (double d = 0; d < far && used < least; d += STEP) {
                double px = cx + wx * d, py = cy + up * d, pz = cz + wz * d;
                // back out by the face it went in at
                if ((px - x) * ax + (py - y) * ay + (pz - z) * az < .5) break;
                int bx = Charge.floor(px), by = Charge.floor(py), bz = Charge.floor(pz);
                Stuff s = cells.at(bx, by, bz);
                if (s.solid()) {
                    if (!cut.contains(Room.key(bx, by, bz))) break;
                    used += STEP * s.thickness() / cuts[s.cut().ordinal()];
                } else if (used > 0) {
                    // a slope beside it is no hollow
                    if (!Room.roofed(cells, bx, by, bz)) break;
                    least = used;
                    ex = bx + .5;
                    ey = by + .5;
                    ez = bz + .5;
                    break;
                }
            }
        }
        double in = (kg - out) * (1 - least * least * least);
        if (least >= 1 || in < .1) return;
        inside = new Blast();
        // the charge itself is not there: it digs nothing
        inside.run(Worn.of((bx, by, bz) -> cut.contains(Room.key(bx, by, bz)) ? Stuff.AIR : cells.at(bx, by, bz), cells), ex, ey, ez, in, 0, 0, 0, 0);
        for (var b : inside.bent.long2FloatEntrySet()) if (b.getFloatValue() > bent.get(b.getLongKey())) bent.put(b.getLongKey(), b.getFloatValue());
        for (int i = 0; i < inside.size; i++) {
            long k = inside.place[i];
            add(Room.x(k), Room.y(k), Room.z(k), inside.seconds[i], inside.vx[i], inside.vy[i], inside.vz[i], inside.crushed[i]);
        }
    }

    /** The memory of its waves goes to the next one, that of its rooms goes; bodies are not asked about it after this. */
    public void free() {
        wave.free();
        room.free();
        if (inside != null) inside.free();
    }

    /**
     * Runs the laws on a made-up house for some seconds, away from the server thread at its start: the first explosion of a world would
     * otherwise wait for the compiler, 50 ms in one tick, and a house stand under the first big charge for a second. Charges of every size
     * and worlds of several kinds: what the compiler has not met here it would compile again at the first blast.
     */
    public static void warm() {
        // its table of colours takes a tenth of a second, which the first blast would take from the tick
        Fireball.burns(1);
        Stuff soil = Stuff.of(Material.SOIL, 1), glass = Stuff.of(Material.GLASS, 1), boards = Stuff.of(Material.BOARDS, 1), brick = Stuff.of(Material.BRICK, 1);
        Blast b = new Blast();
        long until = System.nanoTime() + 4_000_000_000L;
        for (int k = 0; k < 600 && System.nanoTime() < until; k++) {
            int gap = k % 7;
            Cells yard = (x, y, z) -> {
                if (y < 0) return soil;
                boolean wall = Math.max(Math.abs(x), Math.abs(z)) == 5 && y < 4, roof = y == 4 && Math.max(Math.abs(x), Math.abs(z)) <= 5;
                return !wall && !roof || x == 5 && z == gap - 3 ? Stuff.AIR : x == 2 && y == 1 ? glass : roof ? boards : brick;
            };
            Cells other = k % 4 == 1 ? (x, y, z) -> yard.at(x, y, z) : k % 4 == 2 ? (x, y, z) -> yard.at(z, y, x) : k % 4 == 3 ? new Worn(yard, Worn.NONE) : yard;
            boolean big = k % 30 < 4;
            b.run(other, k % 3 == 0 ? 8.5 : .5, .06, .5, big ? 450 : 8 + 4 * gap, 0, -1, 0, k % 60 == 33 ? 3 : 0, CRATER);
        }
    }

    /** By place, so the same crater is the same on every machine. */
    private static boolean scattered(int x, int y, int z) {
        return (HashCommon.mix(Room.key(x, y, z)) >>> 40) / (double) (1 << 24) < SCATTERED;
    }

    /** How near the ground a charge lies on it, m. */
    public static final double LIES = .3;

    /** Size of the crater of a charge {@code high} m over the ground in that of one that lies on it. */
    public static double digs(double kg, double high) {
        return high <= LIES ? 1 : Math.max(0, 1 - high / (OVER * Math.cbrt(kg)));
    }

    /** The same of what it throws out. */
    public static double dug(double kg, double high) {
        double size = digs(kg, high);
        return size * size * size;
    }

    /** A charge that hangs over bare ground digs too, the less the higher. Walls and floors take only what the wave gives them. */
    private void dig(Cells cells, double x, double y, double z, double kg, double crater) {
        double high = OVER * Math.cbrt(kg);
        for (int by = Charge.floor(y); y - by - 1 < high; by--) {
            Stuff s = cells.at(Charge.floor(x), by, Charge.floor(z));
            if (!s.solid() && !water(s)) continue;
            if (s.natural()) Opening.contact(cells, x, by + 1.05, z, 0, -1, 0, 0, kg, crater * digs(kg, y - by - 1), contact);
            return;
        }
    }

    /** Hit twice, a block leaves with both pushes at the first time. */
    private void add(int x, int y, int z, double t, double sx, double sy, double sz, boolean dust) {
        long k = Room.key(x, y, z);
        int i = index.get(k);
        if (i < 0) {
            if (size == place.length) grow();
            i = size++;
            index.put(k, i);
            place[i] = k;
            seconds[i] = (float) t;
            crushed[i] = dust;
            vx[i] = vy[i] = vz[i] = 0;
        }
        double ux = vx[i] + sx, uy = vy[i] + sy, uz = vz[i] + sz, l = Math.sqrt(ux * ux + uy * uy + uz * uz), f = l > FASTEST ? FASTEST / l : 1;
        vx[i] = (float) (ux * f);
        vy[i] = (float) (uy * f);
        vz[i] = (float) (uz * f);
    }

    private void grow() {
        int n = size * 2;
        place = Arrays.copyOf(place, n);
        seconds = Arrays.copyOf(seconds, n);
        vx = Arrays.copyOf(vx, n);
        vy = Arrays.copyOf(vy, n);
        vz = Arrays.copyOf(vz, n);
        crushed = Arrays.copyOf(crushed, n);
    }

    /** A block the body has knocked out on its way in: dust that goes first. Then {@link #sort}. */
    public void pierced(int x, int y, int z, double sx, double sy, double sz) {
        add(x, y, z, 0, sx, sy, sz, true);
    }

    /** Of the blocks it takes and bends only these are left to it; what it does to the ground round its hole stays. */
    public void keep(LongPredicate which) {
        int n = 0;
        for (int i = 0; i < size; i++) {
            if (!which.test(place[i])) continue;
            place[n] = place[i];
            seconds[n] = seconds[i];
            vx[n] = vx[i];
            vy[n] = vy[i];
            vz[n] = vz[i];
            crushed[n++] = crushed[i];
        }
        size = n;
        index.clear();
        for (int i = 0; i < size; i++) index.put(place[i], i);
        bent.keySet().removeIf(k -> !which.test(k));
    }

    /** For the trial of another law in place of this one (lab/Burst): no block goes or cracks but those it then {@link #goes names}; wave, harm and picture stay. */
    public void told() {
        told = true;
        size = 0;
        index.clear();
        bent.clear();
    }

    /** One of them that only lets go. */
    public void drops(int x, int y, int z, double t) {
        drops.add(Room.key(x, y, z));
        add(x, y, z, t, 0, 0, 0, false);
    }

    /** One of them. Then {@link #sort}. */
    public void goes(int x, int y, int z, double t, double sx, double sy, double sz, boolean dust) {
        add(x, y, z, t, sx, sy, sz, dust);
    }

    /** In the order they go. */
    public void sort() {
        it.unimi.dsi.fastutil.Arrays.quickSort(0, size, (a, b) -> seconds[a] != seconds[b] ? Float.compare(seconds[a], seconds[b]) : Long.compare(place[a], place[b]), (a, b) -> {
            long p = place[a];
            place[a] = place[b];
            place[b] = p;
            boolean c = crushed[a];
            crushed[a] = crushed[b];
            crushed[b] = c;
            swap(seconds, a, b);
            swap(vx, a, b);
            swap(vy, a, b);
            swap(vz, a, b);
        });
    }

    private static void swap(float[] v, int a, int b) {
        float t = v[a];
        v[a] = v[b];
        v[b] = t;
    }
}
