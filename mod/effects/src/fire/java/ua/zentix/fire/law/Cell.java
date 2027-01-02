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
    // ---- of the law of warmth alone
    /** How much of its faces to a room its flame has come over, below 0: no law of warmth has it; the same of those to the yard; how much air that has, 0..1; K over the world behind its skin. */
    double cover = -1, outer, air = 1, deep;
    /** W/m² on it of what is not its own flame; W/m² net of its room's air and light, as of the clock {@link #faced}. */
    double on, got, faced = -1;
    /** Faces to air, those of them to a room; the best oxygen there; J its faces in rooms gave in this step, and how well they breathe. */
    int free = -1, within;
    /** How many of {@link #near} can still catch, they come first; what those that burn give it; the looks these and its sides were asked in; the day's pace for it. */
    int catches, sorted = -1, asked = -1;
    double beside, pace = 1, luck;
    /** Which sides the flames that touch it stand on. */
    int via, side;
    double glows, fresh, spent, breathes, chokes;
    /** Whose fire fills its room; rooms beside it have to be looked for. */
    int byRoom = -1;
    /** The step it was lit in. */
    long lit = -1;
    boolean seek;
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
        heat = in = deep = 0;
        if (cover > 0) cover = 0;
        outer = 0;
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
        c.cover = cover;
        c.outer = outer;
        c.deep = deep;
        return c;
    }

    /** All that has to be kept of a cell. */
    public record Saved(int x, int y, int z, Stuff stuff, boolean alive, Stage stage, float heat, float fuel, float charred, float soot, float wet, float ember, int by, float cover, float outer, float deep) {
        /** As the older law has it, and a save of before. */
        public Saved(int x, int y, int z, Stuff stuff, boolean alive, Stage stage, float heat, float fuel, float charred, float soot, float wet, float ember, int by) {
            this(x, y, z, stuff, alive, stage, heat, fuel, charred, soot, wet, ember, by, -1, 0, 0);
        }
    }

    public Saved saved() {
        return new Saved(x, y, z, stuff, alive, stage, (float) heat, (float) fuel, (float) charred, (float) soot, (float) wet, (float) ember, by, (float) cover, (float) outer, (float) deep);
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
        c.cover = s.cover;
        c.outer = s.outer;
        c.deep = s.deep;
        return c;
    }

    /** Taken out of the fire: burnt through, or another block stands there. */
    public boolean gone() {
        return dead;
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
        if (stage == Stage.BURNS && cover >= 0) return Math.max(cover, outer) * rise(0, .3, fuel) * Math.min(1, 2 * air) * (1 - wet);
        return stage != Stage.BURNS ? 0 : (.25 + .75 * rise(0, .12, 1 - fuel) * rise(0, .3, fuel)) * (1 - wet);
    }

    /** Share of its strength left; the core of a charred log still holds something. */
    public double strength() {
        double least = stuff == Stuff.LOG ? .4 : .2;
        // under the law of warmth a log may stop burning with most of it whole under its char, and bears by that
        return stage == Stage.BURNT && cover < 0 ? least : 1 - (1 - least) * rise(0, 1, 1 - fuel);
    }

    /** 0..1: how black its face is. */
    public double charred() {
        return charred;
    }

    /** All that is seen of it, in few steps so that it is told seldom: charred 0..4, soot 0..3, ember 0..2, flames 0..3, soaked ({@link Looks}). 0: nothing. */
    public int looks() {
        double glow = ember * charred;
        double high = stage != Stage.BURNS ? 0 : flames();
        int flames = stage != Stage.BURNS ? 0 : high < .45 ? 1 : high < .8 ? 2 : 3;
        return Looks.of((int) (charred * 4 + .5), (int) (soot * 3 + .5), glow > .75 ? 2 : glow > .3 ? 1 : 0, flames, stage == Stage.WHOLE && ember > .2 && wet > .5);
    }

    /** Nothing happens to it by itself any more: only its look is worth keeping until new heat or water comes. */
    boolean rests() {
        return ember <= 0 && wet <= 0 && stage != Stage.BURNS && (stage == Stage.BURNT || heat < .02 && in == 0);
    }

    /** 0 below {@code a}, 1 above {@code b}, smooth between. */
    static double rise(double a, double b, double v) {
        double t = Math.clamp((v - a) / (b - a), 0, 1);
        return t * t * (3 - 2 * t);
    }
}
