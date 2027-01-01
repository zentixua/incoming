package ua.zentix.destruction.law;

import java.util.*;
import java.util.stream.*;

/** The same building turned, mirrored, moved far off and with its blocks in another order: the same blocks are lost, every time, for takes, charges, winds and shakes. */
final class Same {
    /** Of 8 ways to lay it on the ground. */
    record Lay(int way, int ox, int oy, int oz) {
        int[] to(int x, int y, int z) {
            int a = (way & 1) == 0 ? x : -x, b = (way & 2) == 0 ? z : -z;
            return (way & 4) == 0 ? new int[]{a + ox, y + oy, b + oz} : new int[]{b + ox, y + oy, a + oz};
        }
        int turn(int w) {
            if (w == 2 || w == 3) return w;
            boolean alongX = w < 2, back = (w & 1) == 1;
            back ^= alongX ? (way & 1) != 0 : (way & 2) != 0;
            boolean out = (way & 4) == 0 ? alongX : !alongX;
            return (out ? 0 : 4) + (back ? 1 : 0);
        }
    }

    static Set<Long> lost(Town t, int[][] at, Cases.Event e, Lay l, long seed) {
        Map<Long, Stuff> put = new HashMap<>();
        List<int[]> moved = new ArrayList<>();
        Map<Long, Long> back = new HashMap<>();
        for (int i = 0; i < at[0].length; i++) {
            int[] p = l.to(at[0][i], at[1][i], at[2][i]);
            moved.add(p);
            put.put(Town.key(p[0], p[1], p[2]), t.at(at[0][i], at[1][i], at[2][i]));
            back.put(Town.key(p[0], p[1], p[2]), Town.key(at[0][i], at[1][i], at[2][i]));
        }
        Collections.shuffle(moved, new Random(seed));
        Cells c = (x, y, z) -> put.getOrDefault(Town.key(x, y, z), y < l.oy ? Stuffs.SOIL : Stuff.AIR);
        Cases.Event f = switch (e) {
            case Cases.Take k -> new Cases.Take(Arrays.stream(k.boxes()).map(b -> box(l, b)).toArray(int[][]::new));
            case Cases.Charge k -> { int[] p = l.to(k.x(), k.y(), k.z()); yield new Cases.Charge(k.kg(), p[0], p[1], p[2]); }
            case Cases.Wind k -> new Cases.Wind(k.pa(), l.turn(k.way()));
            case Cases.Shake k -> new Cases.Shake(k.g(), l.turn(k.way()));
            case Cases.Push k -> new Cases.Push(box(l, k.box()), l.turn(k.way()), k.pa(), k.seconds());
        };
        return Run.of(c, Run.columns(moved), f).lost().stream().map(back::get).collect(Collectors.toSet());
    }

    private static int[] box(Lay l, int[] b) {
        int[] p = l.to(b[0], b[1], b[2]), q = l.to(b[3], b[4], b[5]);
        int[] o = new int[6];
        for (int k = 0; k < 3; k++) { o[k] = Math.min(p[k], q[k]); o[k + 3] = Math.max(p[k], q[k]); }
        return o;
    }

    public static void main(String[] a) {
        List<Object[]> all = new ArrayList<>();
        for (Cases.Case c : Cases.LIST) all.add(new Object[]{c.name(), c.town(), c.event()});
        // charges nobody chose
        Random r = new Random(5);
        for (Town t : new Town[]{Cases.wood(), Cases.brick(), Cases.stone(), Cases.barn(), Cases.posts(), Buildings.tower(), Cases.cabin(Stuffs.BOARDS, Stuffs.BOARDS, 9, 7), Cases.village(0), Cases.village(1), Cases.panels()}) for (int k = 0; k < 20; k++) {
            int[][] at = Run.blocks(t);
            int i = r.nextInt(at[0].length), x = at[0][i] + r.nextInt(5) - 2, y = Math.max(0, at[1][i] + r.nextInt(3) - 1), z = at[2][i] + r.nextInt(5) - 2;
            if (t.at(x, y, z).solid()) { k--; continue; }
            double kg = Math.round(Math.pow(19, r.nextDouble()) * 100) / 100.;
            all.add(new Object[]{"charge " + kg + " at " + x + " " + y + " " + z, t, new Cases.Charge(kg, x, y, z)});
        }
        long[] sum = new long[3];
        all.parallelStream().forEach(o -> {
            Town t = (Town) o[1];
            int[][] at = Run.blocks(t);
            Set<Long> was = lost(t, at, (Cases.Event) o[2], new Lay(0, 0, 0, 0), 0);
            for (int k = 1; k < 24; k++) {
                // y stays within the world's height
                Lay l = new Lay(k & 7, k > 7 ? 1900 * (k % 3 - 1) : 0, k > 15 ? 150 : 0, k > 7 ? 1700 * (k % 5 - 2) / 2 : 0);
                Set<Long> is = lost(t, at, (Cases.Event) o[2], l, k);
                synchronized (sum) {
                    sum[0]++;
                    sum[2] += was.size();
                    if (!is.equals(was)) {
                        if (sum[1]++ < 20) System.out.println(o[0] + " laid " + l + ": " + was.size() + " and " + is.size());
                    }
                }
            }
        });
        System.out.printf("%d buildings and events, each laid in 23 other ways and shuffled: %d runs, %d differ; %d blocks lost in all%n", all.size(), sum[0], sum[1], sum[2]);
    }
}
