package ua.zentix.destruction.run;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.GZIPInputStream;
import ua.zentix.destruction.law.Bearing;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Cut;
import ua.zentix.destruction.law.Frame;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.destruction.law.Town;

/**
 * Fires in the timber of old mines, in land a server has written down ({@code lab/Ablaze}, {@code LAB_KEPT}): {@code <jolt> <file>…}. One line a fire: blocks burnt and gone, looks, ms of the laws, and a digest of what fell. {@code -Dtimes=<n>}: all of them so often.
 */
final class MineBench {
    /** Ticks from one block that burns through to the next, and how many burn from one place. */
    private static final int EACH = 12, MOST = 40, EVERY = Integer.getInteger("every", 9);

    private final int x0, y0, z0, w, h, d;
    private final Stuff[] kinds;
    private final byte[] all;
    private final int[][] fires;

    private MineBench(Path file) throws IOException {
        try (DataInputStream in = new DataInputStream(new GZIPInputStream(Files.newInputStream(file)))) {
            x0 = in.readInt();
            y0 = in.readInt();
            z0 = in.readInt();
            w = in.readInt();
            h = in.readInt();
            d = in.readInt();
            kinds = new Stuff[in.readInt()];
            for (int i = 0; i < kinds.length; i++) {
                String[] s = in.readUTF().split(" ");
                double[] v = new double[13];
                for (int k = 0; k < v.length; k++) v[k] = in.readDouble();
                int n = s.length;
                Stuff of = new Stuff(s[0], Stuff.Form.valueOf(s[n - 3]), v[0], v[1], v[2], v[3], v[4], v[5], Cut.valueOf(s[n - 2]), Boolean.parseBoolean(s[n - 1]), v[6], new Stuff.Hold(v[7], v[8], v[9], v[10], v[11], v[12]));
                kinds[i] = of.equals(Stuff.AIR) ? Stuff.AIR : of.equals(Stuff.UNKNOWN) ? Stuff.UNKNOWN : of;
            }
            all = in.readNBytes(w * h * d);
            fires = new int[in.readInt()][3];
            for (int[] f : fires) for (int k = 0; k < 3; k++) f[k] = in.readInt();
        }
    }

    private Stuff land(int x, int y, int z) {
        int i = x - x0, j = y - y0, k = z - z0;
        if (i < 0 || k < 0 || i >= w || k >= d || j < 0) return Stuff.UNKNOWN;
        return j >= h ? Stuff.AIR : kinds[all[j + h * (k + d * i)]];
    }

    /** The land as it is now: what has changed since is taken down anew, for the laws keep what they were given. */
    private Cells now(Long2ObjectOpenHashMap<Stuff> changed) {
        Long2ObjectOpenHashMap<Stuff> c = changed.clone();
        return (x, y, z) -> {
            Stuff s = c.get(Town.key(x, y, z));
            return s != null ? s : land(x, y, z);
        };
    }

    private LongArrayList timber(int[] from) {
        LongArrayList q = new LongArrayList();
        LongOpenHashSet seen = new LongOpenHashSet();
        q.add(Town.key(from[0], from[1], from[2]));
        seen.add(q.getLong(0));
        for (int i = 0; i < q.size() && q.size() < MOST; i++) {
            int x = (int) (q.getLong(i) >> 40) - 4096, y = (int) (q.getLong(i) >> 20 & 0xFFFFF) - 4096, z = (int) (q.getLong(i) & 0xFFFFF) - 4096;
            for (int dx = -2; dx <= 2; dx++) for (int dy = -2; dy <= 2; dy++) for (int dz = -2; dz <= 2; dz++) {
                Stuff s = land(x + dx, y + dy, z + dz);
                long k = Town.key(x + dx, y + dy, z + dz);
                if (s.form() != Stuff.Form.VOID && s.form() != Stuff.Form.FIRM && s.name().equals(land(from[0], from[1], from[2]).name()) && seen.add(k)) q.add(k);
            }
        }
        return q;
    }

    private double[] burn(int[] from, String name, boolean tells) {
        Long2ObjectOpenHashMap<Stuff> changed = new Long2ObjectOpenHashMap<>();
        LongArrayList wood = timber(from);
        Collapse c = null;
        int next = 0, went = 0, burnt = 0, falls = 0, looks = 0, nears = 0, quiet = 0, shot = 0;
        long digest = 0;
        double sum = 0, longest = 0;
        for (int tick = 0; next < wood.size() || c != null; tick++) {
            if (next < wood.size() && tick >= next * EACH) {
                long k = wood.getLong(next++);
                int x = (int) (k >> 40) - 4096, y = (int) (k >> 20 & 0xFFFFF) - 4096, z = (int) (k & 0xFFFFF) - 4096;
                Cells now = now(changed);
                if (now.at(x, y, z).solid() || now.at(x, y, z).form() == Stuff.Form.LOOSE) {
                    boolean bears = Bearing.bears(now, x, y, z);
                    if (c == null) {
                        c = new Collapse(now, x, y, z, 48, 3000, 7);
                        falls++;
                        shot = tick;
                    } else if (tick - shot >= 20) {
                        c.refresh(now, (a, b, e, i) -> true);
                        shot = tick;
                    }
                    c.weakened(x, y, z, 0, bears);
                    burnt++;
                }
            }
            if (c == null) continue;
            long t = System.nanoTime();
            for (int s = 0; s < 3; s++) c.step();
            double ms = (System.nanoTime() - t) / 1e6;
            sum += ms;
            longest = Math.max(longest, ms);
            went += c.left.size();
            for (int i = 0; i < c.left.size(); i++) {
                long k = Town.key(c.leftX(i), c.leftY(i), c.leftZ(i));
                changed.put(k, Stuff.AIR);
                digest += k * 0x9E3779B97F4A7C15L >>> 7;
            }
            for (Collapse.Rest r : c.rests) {
                changed.put(Town.key(r.x(), r.y(), r.z()), c.stuff[r.block()]);
                digest += Town.key(r.x(), r.y(), r.z()) * 0x2545F4914F6CDD1DL >>> 7;
            }
            c.taken();
            quiet = c.active() ? 0 : quiet + 1;
            if (quiet < 40) continue;
            looks += c.looks;
            nears += c.nears;
            c.free();
            c = null;
            quiet = 0;
        }
        if (tells) System.out.printf("%s %d %d %d: %d burnt in %d falls, %d more went, %d near looks and %d looks; %.0f ms, longest %.0f; digest %x%n", name, from[0], from[1], from[2], burnt, falls, went - burnt, nears, looks, sum, longest, digest);
        return new double[]{sum, longest};
    }

    /** Of every block that is no land, or of it with those round it, whether something gives when it burns: by the look that goes along the roofs of caves and by the near one; where they differ, by a wide one too. */
    private void ask(String name) {
        int met = 0, asked = 0, give = 0, differ = 0;
        long old = 0, near = 0;
        for (int i = 20; i < w - 20; i++) for (int k = 20; k < d - 20; k++) for (int j = 1; j < 64; j++) {
            int x = x0 + i, y = y0 + j, z = z0 + k;
            Stuff s = land(x, y, z);
            if (s.natural() || s.form() == Stuff.Form.FIRM || s.hold().stiffUp() == 0 || !s.solid() && !s.name().equals("fence") || met++ % EVERY != 0) continue;
            asked++;
            int r = asked % 3, n = 0;
            int[] sx = new int[125], sy = new int[125], sz = new int[125];
            for (int a = -r; a <= r; a++) for (int b = -r; b <= r; b++) for (int c = -r; c <= r; c++) if (land(x + a, y + b, z + c).name().equals(s.name())) {
                sx[n] = x + a;
                sy[n] = y + b;
                sz[n++] = z + c;
            }
            long t = System.nanoTime();
            boolean by = gives(Frame.around(this::land, sx, sy, sz, n, 16), sx, sy, sz, n);
            old += System.nanoTime() - t;
            t = System.nanoTime();
            boolean now = gives(Frame.near(this::land, sx, sy, sz, n, 16), sx, sy, sz, n);
            near += System.nanoTime() - t;
            if (by) give++;
            if (by == now) continue;
            differ++;
            System.out.printf("%s %d %d %d and %d more: %b along the roofs, %b near, %b by a wide look%n", name, x, y, z, n - 1, by, now, gives(Frame.around(this::land, sx, sy, sz, n, 48), sx, sy, sz, n));
        }
        System.out.printf("%s: %d asked, %d give, %d differ; %.1f ms a question before, %.1f near%n", name, asked, give, differ, old / 1e6 / asked, near / 1e6 / asked);
    }

    private static boolean gives(Frame f, int[] x, int[] y, int[] z, int n) {
        for (int i = 0; i < n; i++) f.weaken(x[i], y[i], z[i], 0);
        while (!f.gave() && f.step(.05f)) {}
        return f.gave();
    }

    public static void main(String[] a) throws IOException {
        Physics.load(Path.of(a[0]));
        if (Boolean.getBoolean("ask")) for (int i = 1; i < a.length; i++) new MineBench(Path.of(a[i])).ask(Path.of(a[i]).getFileName().toString());
        int times = Integer.getInteger("times", 3);
        for (int n = 0; n < times; n++) {
            double sum = 0, longest = 0;
            for (int i = 1; i < a.length; i++) {
                MineBench m = new MineBench(Path.of(a[i]));
                for (int[] f : m.fires) {
                    double[] ms = m.burn(f, Path.of(a[i]).getFileName().toString(), n == times - 1);
                    sum += ms[0];
                    longest = Math.max(longest, ms[1]);
                }
            }
            System.out.printf("round %d: %.0f ms, longest %.0f%n", n, sum, longest);
        }
        System.exit(0);
    }
}
