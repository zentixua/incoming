package ua.zentix.destruction.law;

import ua.zentix.destruction.law.Stuff.Form;
import ua.zentix.destruction.law.Stuff.Hold;

/**
 * The materials: the default classes a block falls into by its tags. Densities are handbook values. Thickness: 0.38-0.40 m
 * masonry wall, 0.20 m reinforced slab, boards on a frame 0.04 m, glazing 0.008 m. Bending strengths are effective (est.),
 * checked against the damage points in {@code BreakTest}: Glasstone and Dolan 1977, table 5.145 (windows 0.5-1 psi, wood siding
 * 1-2 psi, unreinforced brick panels 7-10 psi incident) and Jarrett's brick house radii.
 */
public final class Stuffs {
    private Stuffs() {}

    private static Stuff plate(String n, double rho, double t, double bend, double turn, Cut cut, boolean natural, Hold h) {
        // broken masonry lies about 1.4 times looser than it stood
        return new Stuff(n, Form.PLATE, rho, t, bend, turn, Math.min(.12, t / 2), 1, cut, natural, Math.min(1, t * 1.4), h);
    }

    private static Stuff loose(String n, double kg, double tears, double cover, double weight) {
        return new Stuff(n, Form.LOOSE, kg, 1, tears, .05, .02, cover, Cut.EARTH, false, 0, new Hold(weight, .3, .3, 4, .1, .1));
    }

    public static final Stuff BRICK = plate("brick", 1800, .38, 1.2e6, 0, Cut.ROCK, false, new Hold(1, 4, 2.5, 30, 1, 1));
    public static final Stuff MASONRY = plate("masonry", 2200, .40, 1.2e6, 0, Cut.ROCK, false, new Hold(1.3, 5, 3, 60, 1.4, 1.2));
    /** Reinforced concrete: bending steel gives long before it is lost. */
    public static final Stuff CONCRETE = plate("concrete", 2400, .20, 8.4e6, .2, Cut.REINFORCED, false, new Hold(1.2, 5, 7, 60, 1.7, 1.3));
    /** Boards on their frame; the frame's weight counts in the density. */
    public static final Stuff BOARDS = plate("boards", 750, .04, 40e6, .1, Cut.POOR, false, new Hold(.35, 2.2, 2, 12, .55, .5));
    /** Log wall or trunk: it fails at its joints, not across the grain. */
    public static final Stuff LOG = plate("log", 600, .25, 4e6, .1, Cut.POOR, false, new Hold(.5, 5, 5, 30, .9, .9));
    public static final Stuff ROOF = plate("roof", 1200, .10, 5e6, .03, Cut.POOR, false, new Hold(.7, 3, 2, 20, .8, .6));
    public static final Stuff GOODS = plate("goods", 300, .30, 1e6, .05, Cut.POOR, false, new Hold(.4, 1.5, 1, 10, .3, .2));
    public static final Stuff METAL = plate("metal", 7800, .03, 250e6, .2, Cut.REINFORCED, false, new Hold(1, 12, 14, 90, 2, 2));
    public static final Stuff GLASS = new Stuff("glass", Form.PANE, 2500, .008, 15e6, .03, .02, 1, Cut.ROCK, false, 0, new Hold(.1, .6, .4, 2, .12, .02));
    public static final Stuff DOOR = new Stuff("door", Form.PANE, 700, .04, 5e6, .1, .05, 1, Cut.POOR, false, 0, new Hold(.1, .3, .3, 4, .05, .05));
    public static final Stuff ROCK = plate("rock", 2600, 1, 2e6, 0, Cut.ROCK, true, new Hold(1.6, 8, 4, 90, 1.6, 1.4));
    public static final Stuff SOIL = plate("soil", 1700, 1, 3e4, 0, Cut.EARTH, true, new Hold(1.2, 2.2, .8, 30, .8, .5));
    public static final Stuff LEAVES = new Stuff("leaves", Form.CROWN, 6, 1, 27e3, .05, .02, .5, Cut.EARTH, false, 0, new Hold(.05, .02, .02, .1, .1, .1));
    /** Grass, flowers, crops: they bend and stay long after a wall has gone. */
    public static final Stuff PLANT = loose("plant", 1, 140e3, .1, 0);
    /** Torches, lanterns, pots, carpets. */
    public static final Stuff TRIFLE = loose("trifle", 1.5, 11e3, .1, 0);
    public static final Stuff FENCE = loose("fence", 12, 60e3, .3, .15);
    public static final Stuff FIRM = new Stuff("firm", Form.FIRM, 3000, 1, 0, 0, 0, 1, Cut.REINFORCED, false, 0, new Hold(1.6, 90, 90, 900, 2, 2));
}
