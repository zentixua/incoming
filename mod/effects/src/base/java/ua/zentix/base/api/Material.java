package ua.zentix.base.api;

import java.util.LinkedHashMap;
import java.util.Map;
import org.jetbrains.annotations.Nullable;

/**
 * What a block is made of, one shared object per material: laws compare and read, never allocate. A block of a building stands for
 * a real element (a brick wall, a floor slab), so its {@link #thickness} is that element's, not one metre.
 * <p>
 * Densities are handbook values. Thickness: 0.25-0.30 m masonry wall, 0.20 m reinforced slab, boards on a frame 0.04 m, glazing
 * 0.008 m. Bending strengths are effective (est.); what they are checked against is in the destruction part.
 *
 * @param name     its name in data ({@link #named})
 * @param form     how it resists
 * @param density  kg/m³ of the material itself
 * @param thickness metres of material the block stands for along the load, 0..1
 * @param bend     {@link Form#PLATE}, {@link Form#PANE}: bending strength, Pa, joints, arching and reinforcement included;
 *                 {@link Form#LOOSE}, {@link Form#CROWN}: the pressure that tears it off, Pa
 * @param turn     rotation of the element at its supports when it fails, rad (0: brittle)
 * @param opens    how far it moves until gas passes through it, m
 * @param cover    share of the block's face it covers: the rest lets the wave through while it stands
 * @param breach   group of the breaching charge table
 * @param natural  ground may be made of it
 * @param rubble   share of its blocks that stay as rubble: thickness times bulking
 * @param hold     its numbers in the support law
 */
public record Material(String name, Form form, double density, double thickness, double bend, double turn, double opens, double cover, Breach breach,
                       boolean natural, double rubble, Hold hold) {
    public enum Form {
        /** Nothing solid: air, water, fire. */
        VOID,
        /** Hangs on or stands by itself: a torch, a flower. */
        LOOSE,
        /** A crown: hangs on its own tree, holds nothing and ties no tree to another; gives way as {@link #LOOSE} does. */
        CROWN,
        /** Part of a plate held by what crosses it: walls, floors, roofs. */
        PLATE,
        /** A pane in its own frame: spans one block. */
        PANE,
        /** Never breaks: bedrock, a place the window cannot see. */
        FIRM
    }

    /** Groups of the breaching charge rule, FM 5-250 (1992), app. B; the numbers belong to whoever cuts. */
    public enum Breach { EARTH, POOR, ROCK, DENSE, REINFORCED }

    /**
     * Numbers of the support law. Game numbers, not physical: weight and floors of strength in weights of a brick block.
     *
     * @param weight    what it adds to the load
     * @param shear     least load its side bonds bear
     * @param pull      least load it bears hanging
     * @param crush     least load it bears standing, four times over
     * @param stiffUp   stiffness up and down: more of the load goes the stiffer way
     * @param stiffSide stiffness sideways
     */
    public record Hold(double weight, double shear, double pull, double crush, double stiffUp, double stiffSide) {
        public static final Hold NONE = new Hold(0, 0, 0, 0, 0, 0);
    }

    private static final Map<String, Material> ALL = new LinkedHashMap<>();

    public static final Material AIR = known(new Material("air", Form.VOID, 0, 0, 0, 0, 0, 0, Breach.EARTH, false, 0, Hold.NONE));
    /** Where a window cannot see: it stands, and nothing is decided about it. */
    public static final Material UNKNOWN = known(new Material("unknown", Form.FIRM, 0, 1, 0, 0, 0, 1, Breach.REINFORCED, false, 0, Hold.NONE));
    public static final Material FIRM = known(new Material("firm", Form.FIRM, 3000, 1, 0, 0, 0, 1, Breach.REINFORCED, false, 0, new Hold(1.6, 90, 90, 900, 2, 2)));

    /** A house wall one brick thick, as the houses of the damage tables have; the strength with the arch it makes between floors (est., by those tables). */
    public static final Material BRICK = heap(plate("brick", 1800, .25, 1.7e6, 0, Breach.ROCK, false, new Hold(1, 4, 2.5, 30, 1, 1)), .53);
    public static final Material MASONRY = heap(plate("masonry", 2200, .30, 1.6e6, 0, Breach.ROCK, false, new Hold(1.3, 5, 3, 60, 1.4, 1.2)), .56);
    /** Reinforced: bending steel gives long before it is lost. */
    public static final Material CONCRETE = plate("concrete", 2400, .20, 8.4e6, .2, Breach.REINFORCED, false, new Hold(1.2, 5, 7, 60, 1.7, 1.3));
    /** Boards on their frame; the frame's weight counts in the density. */
    public static final Material BOARDS = plate("boards", 750, .04, 40e6, .1, Breach.POOR, false, new Hold(.35, 2.2, 2, 12, .55, .5));
    /** Log wall or trunk: it fails at its joints, not across the grain. */
    public static final Material LOG = plate("log", 600, .25, 4e6, .1, Breach.POOR, false, new Hold(.5, 5, 5, 30, .9, .9));
    public static final Material ROOF = plate("roof", 1200, .10, 5e6, .03, Breach.POOR, false, new Hold(.7, 3, 2, 20, .8, .6));
    /** Wool, hay, shelves, crates. */
    public static final Material GOODS = plate("goods", 300, .30, 1e6, .05, Breach.POOR, false, new Hold(.4, 1.5, 1, 10, .3, .2));
    public static final Material METAL = plate("metal", 7800, .03, 250e6, .2, Breach.REINFORCED, false, new Hold(1, 12, 14, 90, 2, 2));
    public static final Material GLASS = known(new Material("glass", Form.PANE, 2500, .008, 15e6, .03, .02, 1, Breach.ROCK, false, 0, new Hold(.1, .6, .4, 2, .12, .02)));
    public static final Material DOOR = known(new Material("door", Form.PANE, 700, .04, 5e6, .1, .05, 1, Breach.POOR, false, 0, new Hold(.1, .3, .3, 4, .05, .05)));
    public static final Material ROCK = plate("rock", 2600, 1, 2e6, 0, Breach.ROCK, true, new Hold(1.6, 8, 4, 90, 1.6, 1.4));
    /** Ground that is laid in walls as often as it is found: a wall of it is a masonry wall, a hill of it is ground. */
    public static final Material TERRACOTTA = plate("terracotta", 1800, .38, 1.2e6, 0, Breach.ROCK, true, new Hold(1, 4, 2.5, 30, 1, 1));
    public static final Material SOIL = plate("soil", 1700, 1, 3e4, 0, Breach.EARTH, true, new Hold(1.2, 2.2, .8, 30, .8, .5));
    public static final Material LEAVES = known(new Material("leaves", Form.CROWN, 6, 1, 27e3, .05, .02, .5, Breach.EARTH, false, 0, new Hold(.05, .02, .02, .1, .1, .1)));
    /** Grass, flowers, crops: they bend and stay long after a wall has gone. */
    public static final Material PLANT = loose("plant", 1, 140e3, .1, 0);
    /** Torches, lanterns, pots, carpets. */
    public static final Material TRIFLE = loose("trifle", 1.5, 11e3, .1, 0);
    public static final Material FENCE = loose("fence", 12, 60e3, .3, .15);

    /** presentation: more of it stays than the thin wall had, so a heap lies where a house stood. */
    private static Material heap(Material m, double rubble) {
        return known(new Material(m.name, m.form, m.density, m.thickness, m.bend, m.turn, m.opens, m.cover, m.breach, m.natural, rubble, m.hold));
    }

    private static Material plate(String name, double density, double thickness, double bend, double turn, Breach breach, boolean natural, Hold hold) {
        // broken masonry lies about 1.4 times looser than it stood
        return known(new Material(name, Form.PLATE, density, thickness, bend, turn, Math.min(.12, thickness / 2), 1, breach, natural, Math.min(1, thickness * 1.4), hold));
    }

    private static Material loose(String name, double kg, double tears, double cover, double weight) {
        return known(new Material(name, Form.LOOSE, kg, 1, tears, .05, .02, cover, Breach.EARTH, false, 0, new Hold(weight, .3, .3, 4, .1, .1)));
    }

    private static Material known(Material m) {
        ALL.put(m.name, m);
        return m;
    }

    /** The material data calls so; null: there is none. */
    public static @Nullable Material named(String name) {
        return ALL.get(name);
    }

    /** Part of a building or of the ground: it holds others and stops a wave. */
    public boolean solid() {
        return form == Form.PLATE || form == Form.PANE || form == Form.FIRM;
    }

    /** kg of one whole block. */
    public double mass() {
        return density * thickness;
    }
}
