package ua.zentix.destruction.law;

import ua.zentix.base.api.Material;

/**
 * What a block is made of, one shared object per material: the laws compare and read, never allocate. A block of a building
 * stands for a real element (a brick wall, a floor slab), so its {@link #thickness} is that element's, not one metre.
 *
 * @param form how it resists: see {@link Form}
 * @param density kg/m³ of the material itself
 * @param thickness metres of material the block stands for along the load, 0..1
 * @param bend {@link Form#PLATE}: bending strength, Pa, joints, arching and reinforcement included (effective, est.);
 *             {@link Form#LOOSE}: the pressure that tears it off, Pa
 * @param turn rotation of the element at its supports when it fails, rad: how far it gives before it is lost (0: brittle)
 * @param opens how far it moves until gas passes through it, m
 * @param cover share of the block's face it covers: the rest lets the wave through while it stands
 * @param cut group of the breaching charge table
 * @param natural ground may be made of it ({@link Frame.Ground})
 * @param rubble share of its blocks that stay as rubble: thickness times bulking
 * @param hold its numbers in the support law
 * @param uneven whether its strength differs from place to place of the world, as today's way has it; the engine's laws take it {@link #even}, or a house that is moved would fall otherwise
 */
public record Stuff(String name, Form form, double density, double thickness, double bend, double turn, double opens, double cover, Cut cut, boolean natural,
                    double rubble, Hold hold, boolean uneven) {
    public Stuff(String name, Form form, double density, double thickness, double bend, double turn, double opens, double cover, Cut cut, boolean natural, double rubble, Hold hold) {
        this(name, form, density, thickness, bend, turn, opens, cover, cut, natural, rubble, hold, true);
    }

    public enum Form {
        /** Nothing solid: air, water, fire. */
        VOID,
        /** Hangs on or stands by itself: a torch, a flower, a fence. */
        LOOSE,
        /** Crown of a tree: hangs on its own wood, holds nothing up and never ties one tree to the next. */
        CROWN,
        /** Part of a plate held by what crosses it: walls, floors, roofs. */
        PLATE,
        /** A pane in its own frame: spans one block. */
        PANE,
        /** Never breaks: bedrock, a protected place, a place the window cannot see. */
        FIRM
    }

    /**
     * Numbers of the support law. Game numbers, not physical: weight and floors of strength in weights of a brick block,
     * tuned on the reference buildings.
     *
     * @param weight what it adds to the load
     * @param shear least load its side bonds bear
     * @param pull least load it bears hanging
     * @param crush least load it bears standing, four times over
     * @param stiffUp stiffness up and down: more of the load goes the stiffer way
     * @param stiffSide stiffness sideways
     */
    public record Hold(double weight, double shear, double pull, double crush, double stiffUp, double stiffSide) {
        public static final Hold NONE = new Hold(0, 0, 0, 0, 0, 0);
    }

    public static final Stuff AIR = new Stuff("air", Form.VOID, 0, 0, 0, 0, 0, 0, Cut.EARTH, false, 0, Hold.NONE);
    /** Nothing stands on it and it stops no step, but it takes a burst ({@link Under#water(Stuff)}). */
    public static final Stuff WATER = new Stuff("water", Form.VOID, 1000, 1, 0, 0, 0, 1, Cut.EARTH, false, 0, Hold.NONE);
    public static final Stuff UNKNOWN = new Stuff("unknown", Form.FIRM, 0, 1, 0, 0, 0, 1, Cut.REINFORCED, false, 0, Hold.NONE);

    /** A block of a shared material that fills {@code share} of its cell. */
    public static Stuff of(Material m, double share) {
        Material.Hold h = m.hold();
        Hold hold = new Hold(h.weight() * share, h.shear() * share, h.pull() * share, h.crush() * share, h.stiffUp() * share, h.stiffSide() * share);
        return new Stuff(m.name(), Form.valueOf(m.form().name()), m.density() * share, m.thickness(), m.bend(), m.turn(), m.opens(), m.cover(), Cut.valueOf(m.breach().name()), m.natural(), m.rubble(), hold);
    }

    /** The same thing with something inside: it does not lie in a pile, its contents and itself fall out as items. */
    public Stuff spills() {
        return new Stuff(name, form, density, thickness, bend, turn, opens, cover, cut, false, 0, hold, uneven);
    }

    /** The same with one strength wherever it stands. */
    public Stuff even() {
        return new Stuff(name, form, density, thickness, bend, turn, opens, cover, cut, natural, rubble, hold, false);
    }

    /** The same as part of the land. */
    public Stuff ground() {
        return new Stuff(name, form, density, thickness, bend, turn, opens, cover, cut, true, rubble, hold, uneven);
    }

    /** The same, and not a bit breaks off it as it falls ({@code rubble} above 1): ground that sinks does not become less. */
    public Stuff kept() {
        return new Stuff(name, form, density, thickness, bend, turn, opens, cover, cut, natural, 2, hold, uneven);
    }

    /** Part of a building or of the ground: it holds others and stops a wave. */
    public boolean solid() {
        return form == Form.PLATE || form == Form.PANE || form == Form.FIRM;
    }

    /** Can take part in a plate. */
    boolean plate() {
        return form == Form.PLATE;
    }

    /** kg of one block. */
    public double mass() {
        return density * thickness;
    }
}
