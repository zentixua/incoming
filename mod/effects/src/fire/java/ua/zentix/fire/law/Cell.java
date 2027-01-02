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
    /** Who is behind its fire: whatever number the caller gave to what lit it, handed on from block to block. */
    int by;

    // for the law's own work, never saved
    /** Among those that are looked at each step. */
    boolean active;
    /** Taken out: whoever still holds it must let go. */
    boolean dead;
    /** What its flames reach, the first so many, and at the end what is over it and takes its soot; which entries of the reach they are; seconds until that is looked up again. */
    Cell[] near;
    byte[] way;
    int reached;
    double look;
    /** The step that was read in; {@code lost}: it has to be read again whatever has changed. */
    long read;
    boolean lost;
    /** Whoever carries the outcome has heard of it. */
    boolean heard;
    /** What the glow of fires and the hottest gas at its sides give it, as of the law's last look at both. */
    double warmth, gas;
    int turn;
    /** Under a roof on all its open sides: no wind lays its flames over. */
    boolean still;
    /** No flame stands beside its own. */
    boolean alone;
    /** Dampness of the place, for what grows. */
    double damp;
    /** {@link #looks} as last told. */
    int shown;

    Cell(int x, int y, int z, Stuff stuff, boolean alive) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.stuff = stuff;
        this.alive = alive;
    }

    /** It goes out, and is warm no more: nothing of it can light again by itself. What has charred stays so. */
    public void out() {
        if (stage != Stage.BURNT) stage = Stage.WHOLE;
        heat = in = 0;
        ember = Math.min(ember, .25);
        near = null;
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
        c.by = by;
        return c;
    }

    /** All that has to be kept of a cell. */
    public record Saved(int x, int y, int z, Stuff stuff, boolean alive, Stage stage, float heat, float fuel, float charred, float soot, float wet, float ember, int by) {}

    public Saved saved() {
        return new Saved(x, y, z, stuff, alive, stage, (float) heat, (float) fuel, (float) charred, (float) soot, (float) wet, (float) ember, by);
    }

    static Cell of(Saved s) {
        Cell c = new Cell(s.x, s.y, s.z, s.stuff, s.alive);
        c.stage = s.stage;
        c.heat = s.heat;
        c.fuel = s.fuel;
        c.charred = s.charred;
        c.soot = s.soot;
        c.wet = s.wet;
        c.ember = s.ember;
        c.by = s.by;
        return c;
    }

    /** Taken out of the fire: burnt through, or another block stands there. */
    public boolean gone() {
        return dead;
    }

    /** {@link #looks} as whoever shows it was last told; 0: nothing of it is seen. */
    public int shown() {
        return shown;
    }

    public int by() {
        return by;
    }

    public Stage stage() {
        return stage;
    }

    /** 0..1: how high its flames stand now; they grow in the first eighth of its time and sink in the last third. */
    public double flames() {
        if (stage == Stage.BURNS && stuff == Stuff.POOL) return rise(0, .012, fuel);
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

    /** All that is seen of it, in few steps so that it is told seldom: charred 0..4, soot 0..3, ember 0..2, flames 0..3, soaked ({@link Looks}). 0: nothing. */
    public int looks() {
        double glow = ember * charred;
        int flames = stage != Stage.BURNS ? 0 : flames() < .45 ? 1 : flames() < .8 ? 2 : 3;
        return Looks.of((int) Math.round(charred * 4), (int) Math.round(soot * 3), glow > .75 ? 2 : glow > .3 ? 1 : 0, flames, stage == Stage.WHOLE && ember > .2 && wet > .5);
    }

    /** Nothing happens to it by itself any more: only its look is worth keeping until new heat or water comes. */
    public boolean rests() {
        return ember <= 0 && wet <= 0 && stage != Stage.BURNS && (stage == Stage.BURNT || heat < .02 && in == 0);
    }

    /** 0 below {@code a}, 1 above {@code b}, smooth between. */
    static double rise(double a, double b, double v) {
        double t = Math.clamp((v - a) / (b - a), 0, 1);
        return t * t * (3 - 2 * t);
    }
}
