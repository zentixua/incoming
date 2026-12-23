package ua.zentix.destruction.law;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Strikes on whole buildings: prints what is lost, writes before and after for picture.py. args: out_dir file.txt... */
final class Gallery {
    record One(String name, Town town, List<int[]> blocks) {}

    public static void main(String[] a) throws IOException {
        List<One> all = new ArrayList<>();
        all.add(one("flats", Buildings.flats()));
        all.add(one("tower", Buildings.tower()));
        all.add(one("cottage", Buildings.cottage()));
        all.add(one("brick house 8x8", new Town().house(0, 0, 8, 8, 5, Stuffs.BRICK, Stuffs.CONCRETE)));
        for (int i = 1; i < a.length; i++) {
            Town t = new Town();
            int low = Integer.MAX_VALUE;
            List<String> lines = Files.readAllLines(Path.of(a[i]));
            for (String l : lines) low = Math.min(low, Integer.parseInt(l.split(" ")[1]));
            // a file holds the building without the land it stands in: a few blocks under its floor (a path, a well) are in the ground
            int[] wide = new int[4];
            for (String l : lines) {
                int y = Integer.parseInt(l.split(" ")[1]) - low;
                if (y < 4) wide[y]++;
            }
            for (int y = 0; y < 3 && wide[y] * 3 < wide[y + 1]; y++) low++;
            for (String l : lines) {
                String[] p = l.split(" ");
                Stuff s = Names.of(p[3]);
                if (s.form() != Stuff.Form.VOID) t.set(Integer.parseInt(p[0]), Integer.parseInt(p[1]) - low, Integer.parseInt(p[2]), s);
            }
            all.add(one(Path.of(a[i]).getFileName().toString().replace(".txt", ""), t));
        }
        Path out = Files.createDirectories(Path.of(a[0]));
        System.out.printf("%-44s %6s | %s%n", "", "blocks", "charge: knocked out + fell, share gone, lies again, ms");
        for (One o : all) {
            StringBuilder row = new StringBuilder("%-44s %6d |".formatted(o.name, o.blocks.size()));
            // a hit on the long wall, a third along, half way up
            int x0 = 999, x1 = -999, y1 = 0;
            for (int[] b : o.blocks) {
                x0 = Math.min(x0, b[0]);
                x1 = Math.max(x1, b[0]);
                y1 = Math.max(y1, b[1]);
            }
            for (double kg : new double[]{20, 50, 150, 450}) {
                double x = x0 + (x1 - x0) * .33 + .5, y = Math.max(1, y1 * .4) + .5;
                int z = -50;
                while (z < 90 && !o.town.at((int) Math.floor(x), (int) y, z).solid()) z++;
                long at = System.nanoTime();
                Removals r = Strike.at(o.town, x, y, z, 0, 0, 1, kg);
                long mid = System.nanoTime();
                Fall f = Fall.after(o.town, r, 48);
                long end = System.nanoTime();
                row.append(" %3.0f kg: %4d + %4d, %3.0f %%, %4d, %3.0f + %3.0f |".formatted(kg, r.size, f.fell.size(), 100.0 * (r.size + f.fell.size()) / o.blocks.size(), f.lies.size(), (mid - at) / 1e6, (end - mid) / 1e6));
                int hangs = hanging(o, r, f);
                if (hangs > 0) row.append(" HANGS %d |".formatted(hangs));
                try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(out.resolve(o.name.replace(' ', '_') + "@" + (int) kg + ".txt")))) {
                    java.util.Set<Long> gone = new java.util.HashSet<>();
                    for (int i = 0; i < r.size; i++) gone.add(Town.key(r.x[i], r.y[i], r.z[i]));
                    for (int[] b : f.fell) gone.add(Town.key(b[0], b[1], b[2]));
                    for (int[] b : o.blocks) w.printf("%d %d %d %s %d%n", b[0], b[1], b[2], o.town.at(b[0], b[1], b[2]).name(), gone.contains(Town.key(b[0], b[1], b[2])) ? 1 : 0);
                    for (int[] b : f.lies) w.printf("%d %d %d %s 2%n", b[0], b[1], b[2], o.town.at(b[3], b[4], b[5]).name());
                }
            }
            row.append(mined(o));
            System.out.println(row);
        }
    }

    /** One block taken out, twenty times over, low in the building: the most that falls of it, and what stood round that block. A player who mines must not lose a house. */
    private static String mined(One o) {
        List<int[]> low = new ArrayList<>();
        for (int[] b : o.blocks) if (b[1] < 5 && o.town.at(b[0], b[1], b[2]).solid()) low.add(b);
        int most = 0;
        String at = "";
        for (int k = 0; k < 20 && !low.isEmpty(); k++) {
            int[] b = low.get((int) (Break.hash(k, 7, 3) * low.size()));
            Removals r = new Removals();
            r.add(b[0], b[1], b[2], 0, 0, 0, false, false);
            int fell = Fall.after(o.town, r, 48).fell.size();
            if (fell > most) {
                most = fell;
                at = " (" + o.town.at(b[0], b[1], b[2]).name() + " " + b[0] + " " + b[1] + " " + b[2] + ")";
            }
        }
        return " one mined: %d fall%s".formatted(most, at);
    }

    /** Blocks left without any way to the ground that had one before. */
    static int hanging(One o, Removals r, Fall f) {
        java.util.Set<Long> in = new java.util.HashSet<>(), was = new java.util.HashSet<>();
        for (int[] b : o.blocks) if (!o.town.at(b[0], b[1], b[2]).equals(Stuffs.PLANT)) was.add(Town.key(b[0], b[1], b[2]));
        in.addAll(was);
        for (int i = 0; i < r.size; i++) in.remove(Town.key(r.x[i], r.y[i], r.z[i]));
        for (int[] b : f.fell) in.remove(Town.key(b[0], b[1], b[2]));
        for (int[] b : f.lies) if (b[1] >= 0) in.add(Town.key(b[0], b[1], b[2]));
        java.util.Set<Long> dug = new java.util.HashSet<>();
        for (int i = 0; i < r.size; i++) if (r.y[i] < 0) dug.add(Town.key(r.x[i], r.y[i], r.z[i]));
        return apart(o, in, dug) - apart(o, was, java.util.Set.of());
    }

    private static int apart(One o, java.util.Set<Long> in, java.util.Set<Long> dug) {
        java.util.ArrayDeque<Long> q = new java.util.ArrayDeque<>();
        java.util.Set<Long> left = new java.util.HashSet<>(in);
        for (long k : in) if ((k >> 20 & 0xFFFFF) == 4096 && !dug.contains(k - (1L << 20))) {
            q.add(k);
            left.remove(k);
        }
        while (!q.isEmpty()) {
            long k = q.poll();
            for (int[][] set : new int[][][]{Frame.SIDE, Frame.EDGE}) for (int[] d : set) {
                long j = k + ((long) d[0] << 40) + ((long) d[1] << 20) + d[2];
                if (left.remove(j)) q.add(j);
            }
        }
        return left.size();
    }

    static One one(String name, Town t) {
        List<int[]> l = new ArrayList<>();
        for (int x = -60; x < 90; x++) for (int y = 0; y < 90; y++) for (int z = -60; z < 90; z++) if (t.at(x, y, z).form() != Stuff.Form.VOID) l.add(new int[]{x, y, z});
        return new One(name, t, l);
    }
}
