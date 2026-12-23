package ua.zentix.fire.law;

/** One block the fire has touched. */
public final class Cell {
    public enum Stage {WHOLE, SMOULDERS, BURNS, BURNT}

    public final int x, y, z;
    public final Stuff stuff;
    /** A tree or grass that grows: it burns by the dampness of the place, a wall does not. */
    public final boolean alive;
    Stage stage = Stage.WHOLE;
    /** 1 lights it. */
    double heat;
    /** Heat its neighbours give now, a touching flame is about 1. */
    double in;
    double fuel = 1, charred, soot, wet, ember;

    Cell(int x, int y, int z, Stuff stuff, boolean alive) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.stuff = stuff;
        this.alive = alive;
    }

    /** The same fire on a block that came to lie elsewhere. */
    Cell at(int x, int y, int z) {
        Cell c = new Cell(x, y, z, stuff, false);
        c.stage = stage;
        c.heat = heat;
        c.fuel = fuel;
        c.charred = charred;
        c.soot = soot;
        c.wet = wet;
        c.ember = ember;
        return c;
    }

    public Stage stage() {
        return stage;
    }

    /** 0..1: how high its flames stand now; they grow in the first eighth of its time and sink in the last third. */
    public double flames() {
        return stage != Stage.BURNS ? 0 : (.25 + .75 * rise(0, .12, 1 - fuel) * rise(0, .3, fuel)) * (1 - wet);
    }

    /** Share of its strength left; the core of a charred log still holds something. */
    public double strength() {
        double least = stuff == Stuff.LOG ? .4 : .2;
        return stage == Stage.BURNT ? least : 1 - (1 - least) * rise(0, 1, 1 - fuel);
    }

    /** 0..1: how black its face is. */
    public double charred() {
        return charred;
    }

    /** 0..1: soot of other blocks' smoke on it. */
    public double soot() {
        return soot;
    }

    /** 0..1: how its char glows. */
    public double ember() {
        return ember;
    }

    /** Nothing happens to it any more unless new heat comes: only its look is worth keeping. */
    boolean rests() {
        return stage == Stage.BURNT ? ember <= 0 : stage != Stage.BURNS && heat < .02 && in == 0;
    }

    /** 0 below {@code a}, 1 above {@code b}, smooth between. */
    static double rise(double a, double b, double v) {
        double t = Math.clamp((v - a) / (b - a), 0, 1);
        return t * t * (3 - 2 * t);
    }
}
