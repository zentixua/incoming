package ua.zentix.blast.law;

import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.Arrays;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Opening;
import ua.zentix.destruction.law.Removals;

/**
 * One explosion from its kilograms and place: what it opens by touch, what its wave breaks, what its gases press out, in the order it
 * happens. Reused by its thread; {@link #wave} answers for bodies until the next run.
 */
public final class Blast {
    /** Speed pieces leave with at most, m/s. */
    private static final double FASTEST = 60;

    public final Wave wave = new Wave();
    public final Room room = new Room();
    public final Removals contact = new Removals();
    /** Charge that works into the open, kg. */
    public double working;

    public int size;
    public long[] place = new long[256];
    public float[] seconds = new float[256], vx = new float[256], vy = new float[256], vz = new float[256];
    /** Dust only. */
    public boolean[] crushed = new boolean[256];
    private final Long2DoubleOpenHashMap fast = new Long2DoubleOpenHashMap();
    private final Long2IntOpenHashMap index = new Long2IntOpenHashMap();

    /**
     * @param ax ay az unit way into the face the charge lies on; all zero: it hangs in the air
     * @param crater enlarges the crater alone, 1 = the law
     */
    public void run(Cells cells, double x, double y, double z, double kg, double ax, double ay, double az, double crater) {
        size = 0;
        fast.clear();
        index.clear();
        index.defaultReturnValue(-1);
        contact.clear();
        if (!(kg > 0)) return;
        if (ax != 0 || ay != 0 || az != 0) Opening.contact(cells, x, y, z, ax, ay, az, 0, kg, crater, contact);
        for (int i = 0; i < contact.size; i++) add(contact.x[i], contact.y[i], contact.z[i], 0, contact.vx[i], contact.vy[i], contact.vz[i], contact.crushed[i]);
        working = Charge.working(cells, x, y, z, kg);
        wave.run(cells, x, y, z, working, contact, (bx, by, bz, t, sx, sy, sz) -> add(bx, by, bz, t, sx, sy, sz, false));
        for (int i = 0; i < size; i++) fast.put(place[i], Math.sqrt(vx[i] * vx[i] + vy[i] * vy[i] + vz[i] * vz[i]));
        room.run(cells, x, y, z, kg, fast, (bx, by, bz, t, sx, sy, sz) -> add(bx, by, bz, t, sx, sy, sz, false));
        sort();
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

    private void sort() {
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
