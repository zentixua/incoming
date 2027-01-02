package ua.zentix.destruction.law;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import ua.zentix.base.api.Material;

/**
 * Why a raid costs more than its drones: a row of brick houses, 13 by 9 and 8 high, every `gap` blocks, one charge of 50 kg on each roof, a quarter of a second apart. One thread.
 * java -cp <classes of mod/laws with raid-counters.patch> ua.zentix.destruction.law.Row <houses> <gap> <seconds between>
 */
public final class Row {
    public static void main(String[] a) {
        int houses = Integer.parseInt(a[0]), gap = Integer.parseInt(a[1]);
        double every = Double.parseDouble(a[2]);
        run(1, gap, every);
        double[] one = run(1, gap, every), all = run(houses, gap, every);
        System.out.printf(Locale.ROOT, "houses=%d free=%d every=%.2f: %.2f s, %.0f M blocks of air worked, lost %.0f; one house %.2f s, %.0f M: %.1f times as dear each%n", houses, gap, every, all[0], all[1], all[2], one[0], one[1], all[0] / houses / one[0]);
        System.out.printf(Locale.ROOT, "  %s%n", a.length > 3 ? a[3] : "");
    }

    private static double[] run(int houses, int gap, double every) {
        Stuff brick = Stuff.of(Material.BRICK, 1).even(), wood = Stuff.of(Material.BOARDS, 1).even(), soil = Stuff.of(Material.SOIL, 1).even();
        Map<Long, Stuff> is = new HashMap<>();
        List<int[]> blocks = new ArrayList<>();
        List<Many.Charge> c = new ArrayList<>();
        for (int h = 0; h < houses; h++) {
            int x0 = h * (13 + gap);
            for (int y = 0; y < 8; y++) for (int x = 0; x < 13; x++) for (int z = 0; z < 9; z++) {
                boolean side = x == 0 || z == 0 || x == 12 || z == 8 || x == 6 && z != 4, floor = y % 4 == 3;
                if (!side && !floor) continue;
                is.put(Places.key(x0 + x, y, z), floor ? wood : brick);
                blocks.add(new int[]{x0 + x, y, z});
            }
            c.add(new Many.Charge(x0 + 4, 8, 4, 50, h * every, List.of()));
        }
        Cells world = (x, y, z) -> y < 0 ? soil : is.getOrDefault(Places.key(x, y, z), Stuff.AIR);
        long cells = QuickAir.DID.sum();
        var cpu = java.lang.management.ManagementFactory.getThreadMXBean();
        long t = cpu.getCurrentThreadCpuTime();
        int lost = Village.burst(world, blocks, c, Village.LINK, 1).size();
        return new double[]{(cpu.getCurrentThreadCpuTime() - t) / 1e9, (QuickAir.DID.sum() - cells) / 1e6, lost};
    }
}
