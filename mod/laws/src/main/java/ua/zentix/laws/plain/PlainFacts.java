package ua.zentix.laws.plain;

import ua.zentix.base.api.Material;
import ua.zentix.base.api.Shock;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.laws.seam.Facts;
import ua.zentix.laws.seam.Front;

import java.util.List;
import java.util.Map;

/** Ten blocks of a made-up world out of today's own materials. */
public final class PlainFacts implements Facts {
    public static final int AIR = 0, BOARDS = 1, LOG = 2, BRICK = 3, STONE = 4, GLASS = 5, CONCRETE = 6, SOIL = 7, CHEST = 8, STORE = 9;
    private static final List<String> NAMES = List.of("air", "boards", "log", "brick", "stone", "glass", "concrete", "soil", "chest", "store");
    private static final List<Stuff> STUFF = List.of(Stuff.AIR, of(Material.BOARDS), of(Material.LOG), of(Material.BRICK), of(Material.MASONRY), of(Material.GLASS), of(Material.CONCRETE), of(Material.SOIL), of(Material.GOODS), of(Material.GOODS));
    /** J/kg of TNT at the burst, and of wood. */
    public static final double TNT = 4.6e6, WOOD = 15e6;
    private static Stuff of(Material m) { return Stuff.of(m, 1); }

    @Override public Stuff stuff(int code) { return STUFF.get(code); }
    @Override public Map<String, Double> holds(int code) { return code == AIR ? Map.of() : Map.of(code == BOARDS || code == LOG ? "wood" : code == STORE ? "tnt" : NAMES.get(code), stuff(code).mass()); }
    @Override public int turned(int code, String how) { return how.equals("burnt") && (code == BOARDS || code == LOG) ? AIR : code; }
    @Override public Store store(int code) { return code == STORE ? new Store("tnt", 5, 100, 570) : null; }
    @Override public String name(int code) { return NAMES.get(code); }
    @Override public int code(String name) { return Math.max(0, NAMES.indexOf(name)); }

    @Override public Substance substance(String name) {
        Map<String, Double> has = switch (name) {
            case "tnt" -> Map.of("bursts", TNT, "burns", 10.4e6, "density", 1650., "lights", 570.);
            case "wood" -> Map.of("burns", WOOD, "density", 500., "lights", 570., "air", 1.4);
            default -> null;
        };
        return has == null ? null : new Substance() {
            @Override public String name() { return name; }
            @Override public double get(String what) { return has.getOrDefault(what, Double.NaN); }
            @Override public Front.Curve curve(double kg) { return has.containsKey("bursts") ? tnt(kg * has.get("bursts") / TNT) : null; }
        };
    }

    public static Front.Curve tnt(double kg) {
        return new Front.Curve() {
            @Override public double peak(double r) { return Shock.peak(Math.max(r, .05 * Math.cbrt(kg)), kg); }
            @Override public double push(double r) { return Shock.impulse(Math.max(r, .05 * Math.cbrt(kg)), kg); }
        };
    }
}
