package ua.zentix.laws.plain;

import ua.zentix.base.api.Material;
import ua.zentix.base.api.Shock;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.laws.seam.Facts;

import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;

/** Some blocks of a made-up world out of today's own materials. */
public final class PlainFacts implements Facts {
    public static final int AIR = 0, BOARDS = 1, LOG = 2, BRICK = 3, STONE = 4, GLASS = 5, CONCRETE = 6, SOIL = 7, CHEST = 8, STORE = 9, FENCE = 10, GRASS = 11, LEAVES = 12, SAND = 13, WATER = 14;
    private static final List<String> NAMES = List.of("air", "boards", "log", "brick", "stone", "glass", "concrete", "soil", "chest", "store", "fence", "grass", "leaves", "sand", "water");
    private static final List<Stuff> STUFF = List.of(Stuff.AIR, of(Material.BOARDS), of(Material.LOG), of(Material.BRICK), of(Material.MASONRY), of(Material.GLASS), of(Material.CONCRETE), of(Material.SOIL), of(Material.GOODS), of(Material.GOODS), of(Material.FENCE), of(Material.PLANT), of(Material.LEAVES), of(Material.SOIL),
        new Stuff("water", Stuff.Form.VOID, 1000, 1, 0, 0, 0, 1, ua.zentix.destruction.law.Cut.EARTH, false, 0, Stuff.Hold.NONE));
    /** J/kg of TNT at the burst, and of wood. */
    public static final double TNT = ua.zentix.destruction.law.Doors.TNT, WOOD = 15e6;
    private static Stuff of(Material m) { return Stuff.of(m, 1).even(); }

    @Override public Stuff stuff(int code) { return STUFF.get(code); }
    @Override public SortedMap<String, Double> holds(int code) { return code == AIR ? new TreeMap<>() : new TreeMap<>(Map.of(code == BOARDS || code == LOG ? "wood" : code == STORE ? "tnt" : NAMES.get(code), stuff(code).mass())); }
    @Override public int turned(int code, String how) { return how.equals("burnt") && (code == BOARDS || code == LOG) ? AIR : code; }
    @Override public Store store(int code) { return code == STORE ? new Store("tnt", 5, 100, 570) : null; }
    @Override public double slope(int code) { return code == SAND ? .7 : Double.NaN; }
    @Override public String name(int code) { return NAMES.get(code); }
    @Override public int code(String name) { return Math.max(0, NAMES.indexOf(name)); }

    @Override public Substance substance(String name) {
        Map<String, Double> has = switch (name) {
            case "tnt" -> Map.of("bursts", TNT, "burns", 10.4e6, "density", 1650., "lights", 570.);
            // what bursts when heat is given at once: pressure and nothing that weighs or burns
            case "heat" -> Map.of("bursts", TNT);
            case "wood" -> Map.of("burns", WOOD, "density", 500., "lights", 570., "air", 1.4);
            default -> null;
        };
        return has == null ? null : ua.zentix.destruction.law.Doors.substance(name, has);
    }
}
