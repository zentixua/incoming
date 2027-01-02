package ua.zentix.fire.law;

/** One block the fire has touched. */
public final class Cell {
    /** Of a block's faces what its flame has when it has just caught. */
    public static final double CAUGHT = .05;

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
    /** 0..1: what glows in its cracks and lights it again when it was smothered and air comes. */
    double coals;
    /** A front tore its flames off: the fire's second from which its coals may light it again; 0: none did. */
    double blown;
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
    /** What the glow of fires gives it, W/m², as of the law's last look at it. */
    double warmth;
    int turn;
    /** Under a roof on all its open sides: no wind lays its flames over. */
    boolean still;
    /** How much of its faces to a room its flame has come over; the same of those to the yard; how much air that has, 0..1; K over the world behind its skin. */
    double cover, outer, air = 1, deep;
    /** W/m² on it of what is not its own flame; W/m² net of its room's air and light, as of the clock {@link #faced}. */
    double on, got, faced = -1;
    /** W/m² that come to its warmest face in its room, whatever it sends back; W/m² its gas gave in the last step; K of its face while it burns there. */
    double meets, ate, skin;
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
    /** It is passed over in this step; s it has been passed over for, and the heat that came by then. */
    boolean waits;
    double waited, came;
    /** s for which its soot has not gone up yet. */
    double sooty;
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
        heat = in = deep = coals = blown = 0;
        cover = outer = 0;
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
        c.coals = coals;
        return c;
    }

    @Override
    public String toString() {
        return String.format(java.util.Locale.ROOT, "%s %s: heat %.2f, fuel %.3f, over %.2f of its room's and %.2f of its yard's faces, air %.2f, %d free, %d of them in a room, wet %.2f, %.0f W/m2 on it, the day %.1f", stuff, stage, heat, fuel, cover, outer, air, free, within, wet, on, pace);
    }

    /** All that has to be kept of a cell. */
    public record Saved(int x, int y, int z, Stuff stuff, boolean alive, Stage stage, float heat, float fuel, float charred, float soot, float wet, float ember, int by, float cover, float outer, float deep, float coals) {
        /** From a save that knew no warmth: what burns burns all over. */
        public Saved(int x, int y, int z, Stuff stuff, boolean alive, Stage stage, float heat, float fuel, float charred, float soot, float wet, float ember, int by) {
            this(x, y, z, stuff, alive, stage, heat, fuel, charred, soot, wet, ember, by, stage == Stage.BURNS ? 1 : 0, stage == Stage.BURNS ? 1 : 0, 0, 0);
        }
    }

    public Saved saved() {
        return new Saved(x, y, z, stuff, alive, stage, (float) heat, (float) fuel, (float) charred, (float) soot, (float) wet, (float) ember, by, (float) cover, (float) outer, (float) deep, (float) (blown > 0 ? -coals : coals));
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
        // below 0: a front tore its flames off, and its coals are about to light it again
        c.coals = Math.abs(s.coals);
        if (s.coals < 0) c.blown = 1e-9;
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

    /** 0..1: how high its flames stand now: as wide as they have come over it, as its air lets them, and lower in the last third of its fuel. */
    public double flames() {
        if (stage != Stage.BURNS) return 0;
        if (stuff == Stuff.POOL) return rise(0, .012, fuel);
        return Math.max(cover, outer) * rise(0, .3, fuel) * Math.min(1, 2 * air) * (1 - wet);
    }

    /** Share of its strength left; the core of a charred log still holds something. */
    public double strength() {
        double least = stuff == Stuff.LOG ? .4 : .2;
        // a log may stop burning with most of it whole under its char, and bears by that
        return 1 - (1 - least) * rise(0, 1, 1 - fuel);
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
    public boolean rests() {
        return ember <= 0 && wet <= 0 && stage != Stage.BURNS && (stage == Stage.BURNT || heat < .02 && in == 0 && coals <= 0);
    }

    /** 0 below {@code a}, 1 above {@code b}, smooth between. */
    static double rise(double a, double b, double v) {
        double t = Math.clamp((v - a) / (b - a), 0, 1);
        return t * t * (3 - 2 * t);
    }
}
