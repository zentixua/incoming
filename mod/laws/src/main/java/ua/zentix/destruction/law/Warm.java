package ua.zentix.destruction.law;

import ua.zentix.base.api.Material;
import ua.zentix.laws.seam.Building;
import ua.zentix.laws.seam.Front;
import ua.zentix.laws.seam.Struck;

import java.util.ArrayList;
import java.util.List;

/** Asks the laws about made-up houses at a start: the first burst of a world would else wait for the compiler as long as for the law. */
public final class Warm {
    private Warm() {}

    /** Another house for each number, of several stuffs, with a charge inside or outside: what the compiler has not met here it would compile again. Half a second at first. Off the server's thread. */
    public static void up(int k) {
        Stuff[] stuff = {Stuff.of(Material.BOARDS, 1).even(), Stuff.of(Material.BRICK, 1).even(), Stuff.of(Material.CONCRETE, 1).even()};
        Stuff pane = Stuff.of(Material.GLASS, 1).even(), soil = Stuff.of(Material.SOIL, 1).even();
        Stuff wall = stuff[k % 3], floor = stuff[(k + 1) % 3];
        Cells land = (x, y, z) -> {
            if (y < 0) return soil;
            if (x < 0 || z < 0 || x > 12 || z > 8 || y > 7) return Stuff.AIR;
            if (y % 4 == 3) return floor;
            return x != 0 && z != 0 && x != 12 && z != 8 && x != 6 ? Stuff.AIR : y % 4 == 1 && x % 3 == 2 ? pane : x == 6 && z == 4 ? Stuff.AIR : wall;
        };
        List<int[]> l = new ArrayList<>();
        for (int y = 0; y < 8; y++) for (int x = 0; x <= 12; x++) for (int z = 0; z <= 8; z++) if (land.at(x, y, z).solid()) l.add(new int[]{x, y, z});
        Building b = new Building(land, l.stream().mapToInt(p -> p[0]).toArray(), l.stream().mapToInt(p -> p[1]).toArray(), l.stream().mapToInt(p -> p[2]).toArray());
        double kg = new double[]{1, 4, 8, 19.2}[k % 4];
        int z = k % 2 == 0 ? 4 : -3;
        Front.Curve curve = Doors.tnt(kg);
        Front.Field field = new Doors.TheFront().run(new Front.Land() {
            @Override public Stuff at(int x, int y, int q) { return land.at(x, y, q); }
            @Override public int top(int x, int q) { return x < 0 || q < 0 || x > 12 || q > 8 ? -1 : 7; }
            @Override public int low() { return -4; }
            @Override public int high() { return 9; }
        }, 3, 0, z, curve);
        new Doors.TheStruck().begin(b, new boolean[b.size()], List.of(new Struck.Burst(0, 3, 0, z, kg * Blown.HEAT, 0, kg, curve, field))).on(1e9);
    }
}
