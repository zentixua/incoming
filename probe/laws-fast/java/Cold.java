package ua.zentix.destruction.law;

import swift.Sweep;

/** The first field of a machine that has just started, by so many threads: its mark. Run many at once, each a start of its own. kg, threads. */
final class Cold {
    public static void main(String[] a) {
        Ward w = new Ward(200, 24, 14, 1, 319);
        Sweep f = new Sweep(w, 0, 1, 0, 1.8 * Double.parseDouble(a[0]), 284);
        long[] sum = new long[1];
        try (Crew c = new Crew(Integer.parseInt(a[1]))) { if (!a[1].equals("1")) f.threads = c; f.field((x, y, z, r) -> sum[0] = sum[0] * 31 + Town.key(x, y, z) + Float.floatToIntBits(r)); }
        for (int x = -200; x < 200; x++) for (int z = -200; z < 200; z++) for (int y = 0; y < 30; y += 3) sum[0] = sum[0] * 31 + Float.floatToIntBits(f.share(x, y, z, false)) * 7 + Float.floatToIntBits(f.share(x, y, z, true));
        System.out.printf("%016x%n", sum[0]);
    }
}
