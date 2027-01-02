package ua.zentix.matter;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL43C;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Smoke, dust and haze as matter carried by a solved flow of air (docs/design/matter-engine.md). Holds the state on the GPU and
 * steps it; knows none of the events. Everything here is called with a GL 4.3 context; state it binds is the caller's to restore.
 */
public final class MatterEngine {
    /** Atlas width of a brick with its apron. */
    static final int PAD = 18;
    static final int PAGE_X = 64, PAGE_Y = 32, PAGE_Z = 64, STAT = 20;
    /** Sources a step takes. */
    static final int MOST = 1024;

    /** Laws every source and step share. All lengths in metres, times in seconds. */
    public static final class Law {
        /** World wind at {@link #windHeight} above {@link #ground}, m/s. */
        public float windX, windZ, windHeight = 10, ground;
        /** The lowest air is mixed up to this height above {@link #ground}, m, and its wind even there ({@link ua.zentix.matter.source.WindProfile}); 0: not mixed. */
        public float stirred;
        /** How much of its own law's motion a round cloud takes on in the time it rises by its radius ({@link MatterEngine#rolls}); 0: none (est.). At 2.5 the hot ring outran the middle: a flat top with a dent; at 7 the smoke of its edge slid down
         * under it and filled its neck. */
        public float rolls = 20;
        public float confinement = 0, dustWeight = .03f, fall = .95272726f, stable = 1.5e-4f;
        /** Heat radiated by hot matter, by its buoyancy, 1/s per m/s²: none, the sources give what is left after radiation. */
        public float cooling;
        /** Fall of thrown grains, m/s: millimetre soil and drops (est.; 1 mm falls at 4–7 m/s). */
        public float drop = 5;
        /** Weight of thrown grains over that of the air, by a metre of their extinction: 0.35 kg/m² of drops and sand over
         * 1.2 kg/m³ (est.); clods and millimetre soil weigh 2–3 times more. Drops of a water column weigh more
         * yet ({@link ua.zentix.matter.source.Dust#heavy}): all grains in the air have the mean of what was thrown of late. */
        public float load = .3f;
        /** Seconds in which clean air, and air with matter, return to the world wind (est.): sooner, the air a cloud carries round itself holds it down. */
        public float calmClean = 60, calmMatter = 60;
        public int sweeps = 5;
        public float over = 1.5f;
        /** Optical depth of a cell below which matter is not worth a brick, and buoyancy likewise. */
        public float faint = 4e-4f, tepid = .05f;
        /** Largest angle of a cell seen from the eye, rad. */
        public float angle = .011f;
        /** While no more bricks than this are used the cells get finer than {@link #angle}: a small far cloud keeps its shape. 0: a fifth of them. */
        public int few;
        /** No cells finer than this level. */
        public int finest;
    }

    private record Reading(MatterStream.Answer answer, Brick[] of, double asked, double given, double dust, double left, double leftDust, int cloud, boolean looks) {}

    public final Law law = new Law();
    final Gusts gusts = new Gusts();
    final MatterGrid grid;
    final MatterBlocks blocks;
    final int ax, ay, az;
    private final MatterGl.Program wake, still, wave, hurl, push, advU, advM, srcM, curl, force, weigh, restrict, apron, pInit, parted, smooth, project, birth, filled, ends, stats, sheer, slowM, stray;
    /** Draws the moving bodies over the openness; brings what is left in them out. */
    final MatterGl.Program solid, out;
    private final MatterGl.Program[] all;
    /** The programs a body changes, by those without: they run only while one stands among the bricks. */
    private final java.util.Map<MatterGl.Program, MatterGl.Program> among = new java.util.HashMap<>();
    /** Moving solids. */
    final Bodies bodies = new Bodies(this);
    /** Velocity and two scratch volumes, matter twice, pressure, openness, pages. */
    final int u, u1, phi, p, a, page;
    int m, m1;
    /** Mist, thrown grains and the dust's colour beside {@link #m}. */
    int n, n1;
    /** How the state is seen: light, detail, march. */
    public final MatterPicture picture;
    final int bricks, lists, sources, sums, spare;
    /** By brick, side and place on it: what crossed it in the last pass of the transport, 16 bytes a face. */
    final int edges;
    private long edged;
    /** Which blocks of the bricks have anything to carry ({@code live.glsl}). */
    final int live;
    private final Touch touch;
    /** Of a new brick: every block has matter that goes any way, through air that may be torn. */
    private static final int[] ALL = {-1, -1, 3, 1, 0, 0, 0, 0};
    final MatterStream stream = new MatterStream();
    private final Waves waves = new Waves(stream);
    final int[] offset = new int[MatterGrid.LEVELS], count = new int[MatterGrid.LEVELS];
    int total;
    private final int[] record = new int[MatterGrid.WORDS];
    private final ByteBuffer open = BufferUtils.createByteBuffer(PAD * PAD * PAD * 4);
    private final List<Reading> readings = new ArrayList<>();
    /** What the last look at the matter found, on the card, and the last answer about it. */
    private final int found; private final ByteBuffer answer;
    int steps;
    float time;
    final int[] low = new int[3 * MatterGrid.LEVELS];
    float eyeX, eyeY, eyeZ;
    /** Sums of the last reading over the finest cells: soot, dust, coarse dust, heat; for checks. */
    public final double[] totals = new double[4];
    /** Soot the sources gave since the air was last clean, m² (what the walls, the wind and thinning took since is missing from {@link #totals}), and the engine time the last reading was asked at. */
    double given, read;
    /** What of it was given by {@link #read}: {@link #totals} are held against this. */
    double givenThen;
    /** Fine dust, m², that the sources were asked to give; what of it was given by {@link #read}; what the waves had lifted from the ground by then, counted where they do. */
    double dust, dustThen, raised;
    /** Of soot and fine dust each, by {@link #read}, m²: what the sources gave ({@link #given} is what they were asked to: with no air about it a source gives nothing), what lies on the ground, too thin to be seen and so part of the world's haze, and gone over a border no brick was beside, for want of slots or for being fainter than is worth one. */
    final double[] gave = new double[2], settled = new double[2], dispersed = new double[2], strayed = new double[2];
    /** Share of what was given of soot (0) and of fine dust (1) that the account does not find: in the air, settled, dispersed; below zero, matter was made. */
    double missing(int k) { double all = gave[k] + k * raised; return all <= 0 ? 0 : (all - totals[k] - settled[k] - dispersed(k)) / all; }
    /** All that passed into the world's haze: with what strayed, and what went with the coarsest bricks. */
    double dispersed(int k) { return dispersed[k] + strayed[k] + (k == 0 ? leftThen[0] : leftThen[1]); }
    private final double[] leftThen = new double[2];
    /** The world's air round the eye, 1/m, and 1/height in which it falls to a third: what is far is seen through it. */
    final float[] air = {4.9e-5f, 1 / 1200f};
    /** Groups of 64 rays from the eye for each twentieth of a second ({@code sheer.csh}), and the time, s, for which what one of them met is remembered (est.): every place is met by some within it. */
    private static final int RAYS = 16; private static final double KEEPS = 2;
    /** Bytes of {@link #lifted}. */
    private static final int TERMS = 18 * 4, ACCOUNT = TERMS + 8;
    /** Its last two words, written once: what a reading brings back must be the same, or the card's memory was spoilt. */
    private static final int[] MARK = {0x5ab07a6e, 0xa54f8591};
    /** The card lost what this engine keeps there, the smoke with it: all is to begin anew ({@link Matter#again}). */
    boolean lost;
    /** This driver does not give back what was written, not once in a freeze but always: nothing is judged by it any more, or the smoke would begin anew for ever ({@link Matter#OFTEN}). */
    static boolean unmarked;
    /** What a warning says of it; null: nothing new. */
    @org.jetbrains.annotations.Nullable String spoilt;
    /** By the last sound reading: of which air it was, the soot and fine dust in it, m², and what had been given. */
    private int soundCloud = -1; private double soundAir, soundGiven;
    /** What {@link #gave} begins with where the account was begun with matter in the air. */
    private final double[] base = new double[2];
    /** On the card, what the blocks leave of the faces on the sides of each brick ({@code ends.csh}), and its bytes a brick. */
    private final int kept; private static final int KEPT = 6 * 256;
    /** Bricks whose openness was sent since {@link #agree}, and whether some came or went. */
    private final List<Brick> sent = new ArrayList<>(); private boolean turned;
    /** On the card, the account since the air was clean, each term two words of one number in 2⁻¹³ m²: {@code account.glsl}. */
    final int lifted;
    /** How often the air was clean before the matter now in it, and before that of the last reading. */
    private int clouds, cloud;
    public double worstDivergence, topSpeed;
    /** Cells that the fastest gas of the last reading crosses in a second, by the cells it is in. */
    double crossed;
    /** The same by level, and the bricks of it that were read. */
    private final double[] crossing = new double[MatterGrid.LEVELS]; private final int[] crossers = new int[MatterGrid.LEVELS];

    /**
     * What a long step ({@link Matter#longer}) is measured by, cells a second: {@link #crossed}, which is beside the wind, or the wind itself and the fall of grains there are, of which half as many cells more
     * may be crossed: past four a sleeping block would not know of what comes ({@code wake.csh}).
     */
    double carries() {
        int l = 0; while (l < grid.deep - 1 && grid.levels.get(l).isEmpty()) l++;
        return Math.max(crossed, (ALOFT * Math.hypot(law.windX, law.windZ) + (thrown > 1 ? law.drop : 0)) / MatterGrid.ACROSS[l] / 1.5);
    }

    /** The finest level of whose cells the wind and the fastest gas of the last reading cross at most three in {@code dt} s: farther a sleeping block would not know of what comes ({@code wake.csh}), and a cell would give more than it holds. */
    int crosses(double dt) { double wind = ALOFT * Math.hypot(law.windX, law.windZ), way = Math.max(wind, Math.min(topSpeed, 10 + 3 * wind)) * dt / 3; int l = 0; while (l < grid.deep - 1 && MatterGrid.ACROSS[l] < way) l++; return l; }

    /** No cells finer than this level in the step begun last, for its length ({@link #widen}). */
    private int least;
    private int finest() { return Math.max(law.finest, least); }

    /**
     * The finest level whose cells a step of {@code dt} s, cut into {@code parts}, can carry the matter through: the gas goes at most {@link #EXACTLY} of them in a part. Far past that the ways of the matter cross and cells give more than they hold: with cells of 2 m left in steps of 3 s
     * two bricks made a twentieth of all the smoke there was ({@code run.sh slow … gaps=7.4 still=1 bursts=.3}). {@code crossing}: by level, cells a second that its fastest gas crosses; in wider cells it crosses as many fewer.
     */
    static int carried(double[] crossing, double dt, double parts, int deep) {
        for (int l = 0; l < deep - 1; l++) {
            double most = 0; for (int k = 0; k < deep; k++) most = Math.max(most, k >= l ? crossing[k] : crossing[k] * across(k) / across(l));
            if (most * dt <= EXACTLY * parts) return l;
        }
        return deep - 1;
    }
    /** So many cells the gas may cross in a part of a long step: with six, as where parts are short, a hundredth of all smoke was made in a pause of seven seconds, with three a thousandth. */
    private static final double EXACTLY = 3;
    /** Of a cell of the level, the side that gas crosses first, m, as {@link #crossed} counts it. */
    private static double across(int l) { return Math.max(Math.min(MatterGrid.ACROSS[l], MatterGrid.UP[l]), FINEST); }

    /** Whether a step is so long that its parts and its cells are {@link #EXACTLY}'s. */
    private static boolean lasts(double dt) { return dt > Matter.LONGEST_STEP + 1e-3; }

    /** Before a long step the cells too fine for it go, all at once, and their parents take what they hold. Left to go as any that are finer than asked for, they stayed for several such steps. The walls of a room keep theirs, and so does a great burst's air ({@link #shared(double[], int[], double)}): its cloud stood a tenth lower. */
    private void widen(float dt) {
        least = 0; if (shared || !lasts(dt) || bare()) return;
        least = carried(crossing, dt, most(), grid.deep); if (least == 0) return;
        for (int l = 0; l < least; l++) for (Brick b : List.copyOf(grid.levels.get(l))) if (levelFor(b) > l && grid.loose(b)) grid.drop(b);
        // the readings are of the cells there were: from here on their gas goes through the wider ones
        crossed = 0; for (int l = 0; l < grid.deep; l++) { if (l < least) { crossing[least] = Math.max(crossing[least], crossing[l] * across(l) / across(least)); if (grid.levels.get(l).isEmpty()) crossing[l] = 0; } crossed = Math.max(crossed, crossing[l]); } blows = Math.min(blows, crossed);
    }

    /** The longest step of a gap crossed in few ({@link Matter#fewer}), s: the wind crosses at most three of the widest cells there are in it ({@link #crosses}), and no longer than those of a gap of two and a half minutes: in steps of 12 s fires made a tenth more smoke than they gave ({@code run.sh slow … still=1}). */
    double longest() { return Math.min(6, 3 * MatterGrid.ACROSS[grid.deep - 1] / Math.max(ALOFT * Math.hypot(law.windX, law.windZ), 1)); }

    /** How far matter goes with the wind in {@link Matter#strides}, m, each over as many of the widest cells as a step can carry it. */
    static double follows(int deep) { return Matter.EVEN * CROSSES * MatterGrid.ACROSS[deep - 1]; }

    /** The wind some 75 m up beside that at ten. */
    static final double ALOFT = 1.35;
    /** Of the matter alone, against the wind and against the ground, whichever is less, m/s: how fast anything pulls it about. */
    public double race;
    /** Mean height of soot and fine dust over the ground, m. */
    public double height;
    /** Cells that hold no number. */
    public long broken;
    /** Fastest air of the last reading in bricks without a moving solid, m/s; the most it may be in those with one; readings in which it was held at that. */
    private double free; private float limit; public int bounded;
    /** The net that sees the flow run away, and what it says until that is logged. */
    private double driven = Double.NEGATIVE_INFINITY;
    /** Grains thrown in the last seconds, m², and the same times how heavy they are. */
    private double thrown, heavy;
    /** Seconds after which what was thrown counts a third (est.: about as long as it stays up). */
    private static final double THROWN = 10;
    /** So long after a violent source its air may still be fast, s. */
    private static final double CALMS = .15;
    /** And so long after that the widest bricks may not have heard of the blocks it took, s: they are read every twentieth frame, at 20 frames a second and more in time (est.). One that is found so then stays so until it has. */
    private static final double HEARS = 1;
    final Runaway runaway = new Runaway(); String fault;
    /** Of the last reading: where the air was fastest, where it took or gave most and where cells hold no number, for {@link #where}. */
    private Brick swiftest, leakiest, unnumbered;
    /** What was given in the last steps, the latest last, for {@link #where}. */
    private final java.util.ArrayDeque<List<Release>> lately = new java.util.ArrayDeque<>();
    /** Highest finest-level brick with matter, for checks. */
    public float top;

    public MatterEngine(int slots, MatterBlocks blocks) {
        this.blocks = blocks; MatterGl.forgetErrors();
        ax = 8; ay = 8; az = (slots + 63) / 64;
        grid = new MatterGrid(ax * ay * az, blocks); shown = new boolean[grid.slots];
        wake = MatterGl.program("wake"); still = MatterGl.program("still"); wave = MatterGl.program("wave"); push = MatterGl.program("push"); hurl = MatterGl.program("hurl"); advU = MatterGl.program("adv_u"); advM = MatterGl.program("adv_m"); srcM = MatterGl.program("src_m"); weigh = MatterGl.program("weigh"); curl = MatterGl.program("curl");
        force = MatterGl.program("force"); restrict = MatterGl.program("restrict"); apron = MatterGl.program("apron"); pInit = MatterGl.program("p_init");
        parted = MatterGl.program("parted"); smooth = MatterGl.program("smooth"); project = MatterGl.program("project"); birth = MatterGl.program("birth"); filled = MatterGl.program("filled"); ends = MatterGl.program("ends"); stats = MatterGl.program("stats"); sheer = MatterGl.program("sheer"); slowM = MatterGl.program("adv_m", SLOW); stray = MatterGl.program("stray");
        all = new MatterGl.Program[]{wake, still, wave, hurl, push, advU, advM, srcM, weigh, curl, force, restrict, apron, pInit, parted, smooth, project, birth, filled, ends, stats, sheer, slowM, stray};
        solid = MatterGl.program("solid"); out = MatterGl.program("out"); for (String o : AMONG) among.put(MatterGl.program(o), MatterGl.program(o, SOLID)); among.put(slowM, MatterGl.program("adv_m", SOLID, SLOW));
        int x = ax * PAD, y = ay * PAD, z = az * PAD;
        u = MatterGl.volume(MatterGl.RGBA16F, x, y, z, true); u1 = MatterGl.volume(MatterGl.RGBA16F, x, y, z, true); phi = MatterGl.volume(MatterGl.RGBA16F, x, y, z, true);
        m = MatterGl.volume(MatterGl.RGBA16F, x, y, z, true); m1 = MatterGl.volume(MatterGl.RGBA16F, x, y, z, true); n = MatterGl.volume(MatterGl.RGBA16F, x, y, z, true); n1 = MatterGl.volume(MatterGl.RGBA16F, x, y, z, true);
        p = MatterGl.volume(MatterGl.R32F, x, y, z, true); a = MatterGl.volume(GL11C.GL_RGBA8, x, y, z, false);
        bodies.make(); page = MatterGl.volume(GL30C.GL_R16UI, PAGE_X, PAGE_Y, PAGE_Z * MatterGrid.LEVELS, false);
        bricks = MatterGl.buffer(GL43C.GL_SHADER_STORAGE_BUFFER, (long) grid.slots * MatterGrid.WORDS * 4, GL15C.GL_DYNAMIC_DRAW);
        lists = MatterGl.buffer(GL43C.GL_SHADER_STORAGE_BUFFER, grid.slots * 4L, GL15C.GL_DYNAMIC_DRAW);
        spare = MatterGl.buffer(GL43C.GL_SHADER_STORAGE_BUFFER, grid.slots * 4L, GL15C.GL_DYNAMIC_DRAW);
        sources = MatterGl.buffer(GL43C.GL_SHADER_STORAGE_BUFFER, 16 + (long) MOST * Release.BYTES, GL15C.GL_DYNAMIC_DRAW);
        sums = MatterGl.buffer(GL43C.GL_SHADER_STORAGE_BUFFER, MOST * 4L, GL15C.GL_DYNAMIC_DRAW);
        edges = MatterGl.buffer(GL43C.GL_SHADER_STORAGE_BUFFER, edged = grid.slots * 8192L, GL15C.GL_DYNAMIC_COPY);
        live = MatterGl.buffer(GL43C.GL_SHADER_STORAGE_BUFFER, grid.slots * 32L, GL15C.GL_DYNAMIC_COPY); touch = new Touch(grid.slots); costs.open();
        found = MatterGl.buffer(GL43C.GL_SHADER_STORAGE_BUFFER, grid.slots * STAT * 4L + ACCOUNT, GL15C.GL_DYNAMIC_COPY); answer = BufferUtils.createByteBuffer(grid.slots * STAT * 4 + ACCOUNT);
        lifted = MatterGl.buffer(GL43C.GL_SHADER_STORAGE_BUFFER, ACCOUNT, GL15C.GL_DYNAMIC_COPY); kept = MatterGl.buffer(GL43C.GL_SHADER_STORAGE_BUFFER, (long) grid.slots * KEPT, GL15C.GL_DYNAMIC_COPY); clean(); mark();
        constants(); eddies = new Eddies();
        picture = new MatterPicture(this); waves.noise = picture.noise(); MatterGl.unstock(); MatterGl.check("the matter of " + grid.slots + " bricks");
    }

    /** Makes {@code most} of an engine's volumes ahead; false: there are more. */
    static boolean stock(int slots, int most) {
        int x = 8 * PAD, y = 8 * PAD, z = (slots + 63) / 64 * PAD, f = MatterGl.RGBA16F; List<int[]> all = new ArrayList<>();
        for (int i = 0; i < 7; i++) all.add(new int[]{f, x, y, z});
        all.add(new int[]{MatterGl.R32F, x, y, z}); for (int i = 0; i < 2; i++) all.add(new int[]{GL11C.GL_RGBA8, x, y, z});
        int k = MatterPicture.NODES; for (int i = 0; i < 6; i++) all.add(new int[]{i < 2 ? f : GL11C.GL_RGBA16, 8 * k, 8 * k, (slots + 63) / 64 * k});
        all.add(new int[]{f, x, y, 2 * z}); for (int i = 0; i < 6; i++) all.add(new int[]{i < 4 ? f : GL11C.GL_RGBA16, 8 * k, 8 * k, 2 * ((slots + 63) / 64) * k});
        MatterGl.forgetErrors(); boolean more = true;
        for (int i = 0; i < most && more; i++) more = MatterGl.stock(all.toArray(new int[0][]));
        MatterGl.check("the volumes of " + slots + " bricks"); return !more;
    }

    private static final String[] PROGRAMS = {"wake", "still", "grains", "gather", "wave", "hurl", "push", "adv_u", "adv_m", "src_m", "weigh", "curl", "force", "restrict", "apron", "p_init", "parted", "smooth", "project", "birth", "filled", "ends", "stats", "sheer", "stray", "solid", "out"};
    /** Of these, what the bodies change; and the word that turns it on. */
    private static final String[] AMONG = {"adv_m", "adv_u", "force", "restrict", "apron", "parted", "project", "stats"};
    private static final String SOLID = "SOLID_1";
    /** Matter's way with the laws that have turns ({@link Shifts}). */
    private static final String SLOW = "SLOW_1";
    private static final String[][] HEAVY = {{SLOW}, {SOLID, SLOW}, {}, {SOLID}};
    private static int firsts;
    final Shifts shifts = new Shifts();
    private static int prepared;

    /** The program as the step needs it. */
    private MatterGl.Program now(MatterGl.Program q) { return bodies.on() ? among.getOrDefault(q, q) : q; }

    /** Compiles the next program an engine needs; false: all are there. */
    static boolean prepare() {
        // a driver may need longer for each of these than for all the others: those fit beside them
        if (firsts < HEAVY.length) { MatterGl.program("adv_m", HEAVY[firsts++]); return true; }
        if (prepared < PROGRAMS.length) MatterGl.program(PROGRAMS[prepared]);
        else if (prepared < PROGRAMS.length + AMONG.length) MatterGl.program(AMONG[prepared - PROGRAMS.length], SOLID);
        else if (prepared == PROGRAMS.length + AMONG.length) MatterGl.program("adv_m", SLOW);
        else if (prepared == PROGRAMS.length + AMONG.length + 1) MatterGl.program("adv_m", SOLID, SLOW);
        else if (prepared == PROGRAMS.length + AMONG.length + 2) { Bodies.warm(); MatterGl.program("gather", "TOLD_1"); MatterGl.program("gather", "MEAN_1"); }
        else if (!MatterPicture.prepare(prepared - PROGRAMS.length - AMONG.length - 3)) return false;
        prepared++;
        return true;
    }

    /** The events there are, or one about to begin, make a cloud kilometres high: the next step has the coarsest levels too, until the air is clean again. */
    public boolean vast;
    /** Up to this share of the height of a cloud's middle it is but its stem, and around that lies the dust of its wave (presentation). */
    static final float FOOT = .33f;
    /** Bodies in it whose skin is still young, the youngest first: middle across, the height up to which it is but a stem, and radius, m, then how it tints the light it scatters, and how young it is: 2 while its fire shows, from 1 on its tint goes, 0 no longer; last the height of its cap's underside. For the picture alone. */
    public static final int SKIN = 9;
    public final float[] skin = new float[3 * SKIN];
    /**
     * Bodies in it of gas so hot that it shines, the hottest first: middle and radius, m; temperature where no air is mixed in yet, K, and its buoyancy there, m/s²; how far its skin has come apart into dark knobs and bright creases, 0 to 1. What is around them has the
     * temperature its own heat gives it by that. Radius 0: none, and none after it. For the picture of a cloud kilometres high ({@link #vast}) alone.
     */
    public final float[] hot = new float[4 * 7];

    /** Whether such an event has begun, and its cloud may still be there: for the picture. One that is only expected makes the levels, and must not change the light on the smoke there is. */
    private boolean began;
    boolean great() { return began && grid.deep > MatterGrid.SHALLOW; }

    /** Time a step for what the blocks under the wider levels are, ns. */
    private static final long HANDS = 4_000_000;

    private void deepen() {
        int was = grid.deep; boolean all = vast || wide >= grid.coarse(); grid.deepen(all, vast);
        // too full for that: the farthest smoke goes to the wider cells within this step
        long until = System.nanoTime() + HANDS; java.util.function.BooleanSupplier late = () -> !wait && System.nanoTime() > until;
        if (all && grid.deep == was && was == MatterGrid.SHALLOW && grid.known(at -> blocks.ready(at[0], at[1], at[2], at[3], late)))
            grid.hand(() -> { constants(); buffers(); settle(); buffers(); MatterGl.read(1, a); average(u, 1); }, b -> -away(b));       // with their air: smoke that still rises goes on rising
        if (grid.deep != was) constants();
    }

    /**
     * Bricks that hold smoke in the coarsest cells there are. It drifts for hours; with the usual levels it had nowhere to go from cells of 64 m: after an hour of play it held the whole store, every blast was born in such cells or
     * refused, and a great burst found no room for its levels and had no cap. So the wider levels come once it fills the slots that are the coarse levels' own ({@link MatterGrid#coarse}): from there on it takes those of all else.
     */
    private int wide;


    /** Levels the picture knows of: it looks for matter from the coarsest down, so it hears of new ones only as their pages come ({@link #settle}). */
    private int drawn = MatterGrid.SHALLOW;

    private float reached;
    private void drawn() { if (drawn != grid.deep || reached != reach()) { drawn = grid.deep; reached = reach(); picture.constants(); } }

    /** As far as matter is drawn, m: a cloud kilometres high is seen from farther. The wider levels alone, there for an evening's smoke, do not bring back what had gone out of sight. */
    float reach() { return began && drawn > MatterGrid.SHALLOW ? 48000 : 12000; }

    private void constants() {
        for (MatterGl.Program q : all) constants(q);
        for (MatterGl.Program q : among.values()) constants(q); constants(solid); constants(out);
    }

    /** What every program of the engine knows about the grid. */
    private void constants(MatterGl.Program q) { constants(q, grid.deep); }

    private float[] edge = new float[3];
    /** From so far into its band, where it hides two hundredths of the land, rays go on. */
    private static final float PASSES = .083f;

    /** The fog that closes the edge of the drawn land in the view to be drawn: start and end, m, 1 for an upright drum; end 0: none. */
    void edge(float[] fog) { if (!java.util.Arrays.equals(edge, fog)) { edge = fog.clone(); picture.constants(); } }

    /** The same for a program of the picture. */
    void pictured(MatterGl.Program q) { constants(q, drawn); }

    private void constants(MatterGl.Program q, int deep) {
        float[] cell = new float[3 * MatterGrid.LEVELS], ratio = new float[3 * MatterGrid.LEVELS];
        for (int l = 0; l < MatterGrid.LEVELS; l++) {
            cell[3 * l] = cell[3 * l + 2] = MatterGrid.ACROSS[l]; cell[3 * l + 1] = MatterGrid.UP[l];
            ratio[3 * l] = ratio[3 * l + 2] = 2; ratio[3 * l + 1] = MatterGrid.ratioUp(l);
        }
        q.use(); GL20C.glUniform3fv(q.at("CELL"), cell); GL20C.glUniform3fv(q.at("RAT"), ratio); q.i("TOP", deep - 1); q.f("REACH", reach()); q.f4("CLOSES", edge[1] > 0 ? edge[0] : 1e30f, edge[1] > 0 ? edge[1] : 2e30f, edge[2], edge[1] > 0 ? edge[0] + PASSES * (edge[1] - edge[0]) : 1e30f); q.f3("SZ", ax * PAD, ay * PAD, az * PAD);
    }

    /** Frees everything on the GPU, and lets go of the blocks it asked for: another engine may go on with the same provider. */
    public void close() {
        grid.release();
        MatterGl.free(eddies.volume(), u, u1, phi, p, a, page, m, m1, n, n1); MatterGl.freeBuffers(bricks, lists, sources, sums, spare, edges, live, found, lifted, kept); touch.close(); waves.close(); bodies.close(); picture.close(); costs.close();
        for (Reading r : readings) r.answer.free();
        if (asks != null) asks.answer.free(); stream.close();
    }

    public int bricksInUse() { return grid.slots - grid.freeSlots(); }
    public int[] bricksByLevel() { int[] n = new int[grid.deep]; for (int i = 0; i < n.length; i++) n[i] = grid.levels.get(i).size(); return n; }
    public float time() { return time; }

    /** Eyes of other views, a camera's or a screen's, and when each last looked, engine time: what one of them sees stays too. */
    private final List<float[]> others = new ArrayList<>(); private static final int OTHER = 7;
    void looks(float x, float y, float z) { others.removeIf(o -> time - o[3] > KEEPS || o[3] > time || (o[0] - x) * (o[0] - x) + (o[1] - y) * (o[1] - y) + (o[2] - z) * (o[2] - z) < 64); if (others.size() < OTHER) others.add(new float[]{x, y, z, time}); }

    /** The eye chooses the finest level kept at a distance; it never changes the flow otherwise. */
    public void eye(float x, float y, float z) { eyeX = x; eyeY = y; eyeZ = z; waves.frame(); }
    void eyeAt(float[] to) { to[0] = eyeX; to[1] = eyeY; to[2] = eyeZ; }

    /** How much coarser than {@link Law#angle} everything is kept, so that the bricks suffice; finer while a few clouds leave most of them unused. */
    float tight = 1;

    private void budget(double d) {
        int used = grid.slots - grid.freeSlots(), few = law.few > 0 ? law.few : grid.slots / 5;
        int more = 0, old = 0; for (Brick b : grid.at) if (b != null) { if (b.far) old++; else if (b.aside) more++; }
        asides = more; fars = old;
        // an old cloud that fades has fewer bricks, unless something else comes: what it leaves unused is not there for it, but is for what is expected
        double held = Math.max(resting(time - gaveFading, time - gaveOther > OTHERS) * grid.slots - grid.ahead(), 0), slots = grid.slots - held;
        int others = used - more - old; double may = may(others, (int) slots), soon = more - yielding;
        aside = giving(aside, soon, more, may);
        // what is old and far has what all others leave; with nothing fresh near any more it comes back to its own cells before it is as all else again
        double left = mayFar(others + more, (int) slots); far = giving(far, old - yieldingFar, old, left, WIDEST);
        if (givers.yields() && !givers.near() && far * dear < 1.02f) { givers.yielded(); far = 1; }
        // the others' cells are as if what gives way were not there, while it still can
        double gives = gives(aside, more, may) + gone(far, old, old - yieldingFar); if (gives == more + old) gives -= grid.readyAside();
        double free = (grid.freeSlots() - held + ready + gives) / slots + (givers.yields() ? TAKES : 0);
        // a place that was refused says more than any count: the cloud of a 50 kg charge kept half a metre in the lowest sixteen, had no slot above them, and showed the border as a straight cut
        if (denied > 0) free = Math.min(free, DENIED); denied = 0;
        tight = tight(tight, (float) free, (float) (leaving / slots), used, few, d / Matter.STEP);
    }

    /** When something last gave matter whose cloud fades ({@link Matter.Event#fades}), and anything else, s. */
    private double gaveFading = -1e9, gaveOther = -1e9;
    /** Matter comes into the air at the end of this step. */
    void gave(boolean fades) { if (fades) gaveFading = end; else gaveOther = end; }
    /**
     * Share of the bricks left unused by a cloud that fades, {@code age} s since it last was fed; {@code only}: nothing else is in the air. A launch's cloud covers half
     * the view for minutes, and with all the bricks it cost as much in its second minute as in its first. It is given up so slowly that no brick is seen to change.
     */
    static double resting(double age, boolean only) { return only ? LEFT * Math.clamp((age - FED) / YIELDS, 0, 1) : 0; }
    private static final double LEFT = .45, FED = 10, YIELDS = 30;
    /** So long after it was fed another's cloud is still there, s ({@link Givers}). */
    private static final double OTHERS = 600;
    /** Bricks for matter that gives way ({@link Matter.Event#aside}): what the others leave of all but the reserve new matter is made from, and never more than this share. */
    static double may(int others, int slots) { return Math.clamp((1 - RESERVE) * slots - others, LEAST * slots, ASIDE * slots); }
    /** The same for what is old and far off while something fresh stands near ({@link Givers#far}): the others go first, trails too. */
    static double mayFar(int others, int slots) { return Math.max((1 - RESERVE) * slots - others, LEAST * slots); }
    /** How much coarser than the others' its cells are kept next: {@code more} bricks it has, {@code soon} once those told to are gone. */
    static float giving(float aside, double soon, int more, double may) { return giving(aside, soon, more, may, COARSEST); }
    static float giving(float aside, double soon, int more, double may, float most) {
        return soon > may ? (float) Math.min(aside * Math.min(1 + .3 * (soon / may - 1), HASTE), most) : more < .8 * may ? Math.max(aside * .98f, 1) : aside;
    }
    /** Of its bricks, those as good as free for the others: all, while its cells can still grow. */
    static double gives(float aside, int more, double may) { return aside < COARSEST ? more : Math.max(more - may, 0) / 2; }
    /** The same where {@code soon} are left once those told to go are gone. */
    static double gone(float far, int more, double soon) { return far < WIDEST ? more : more - soon; }
    static final double ASIDE = .4, LEAST = .04;
    /** Between the shares of free bricks at which {@link #tight} tightens and lets go. */
    private static final double RESERVE = .23;
    /** Its cells grow by so much a step at most: faster than others take its place. */
    private static final double HASTE = 1.25;
    /** Coarser than this its shape is lost (est.). */
    private static final float COARSEST = 12;
    /** What is old and far off takes on itself what all the view had, however much that was. */
    static final float WIDEST = 64;
    /** It begins so: a trail laid at the finest first asked for half as many bricks again as it may have. */
    private static final float BEGINS = 2;
    /** How much coarser than all other matter's its cells are kept for that. */
    private float aside = BEGINS; private int asides;
    /** The same for what is old and far off. */
    private float far = 1, stood = 1; private int fars, yieldingFar;
    /** How much coarser than the setting's all cells are kept for the card's time ({@link MatterCost#coarser}). */
    float cells = 1;
    private boolean handed;
    /** A share of the slots that an old burst's fewest bricks leave no room to hold in reserve: with it the new cloud's cells grew without end, for the old have no more to give. What stays is what the coarse levels keep for themselves
     * ({@link MatterGrid}) and a little: by .12 a tenth of the store lay idle, and a blast kept for good the cells its first seconds had asked for. */
    static final double TAKES = .18;
    /** So few slots count as free once a place was refused: the cells grow by a thirtieth a step till none is. */
    static final double DENIED = .08;
    /** Whose cells give way and how much, for a kept state. */
    void keep(java.io.DataOutput o) throws java.io.IOException { for (float v : new float[]{aside, far, stood, cells, dear}) o.writeFloat(v); for (double v : new double[]{gaveFading, gaveOther, looked}) o.writeDouble(v); givers.write(o); o.writeBoolean(began); o.writeBoolean(givers.forgot); }
    void kept(java.io.DataInput i) throws java.io.IOException { aside = i.readFloat(); far = i.readFloat(); stood = i.readFloat(); cells = i.readFloat(); dear = i.readFloat(); gaveFading = i.readDouble(); gaveOther = i.readDouble(); looked = i.readDouble(); givers.read(i); try { vast = began = grid.great = i.readBoolean(); givers.forgot = i.readBoolean(); } catch (java.io.EOFException older) { }        // before that the levels came for a great cloud alone
    }
    /** Once, when what is old and far has taken the coarser cells on itself, and all else has the setting's again. */
    boolean handed() { boolean h = handed; handed = false; return h; }

    /**
     * Something fresh begins near the eye while old smoke hangs far off: that keeps the cells it has, and all else gets the finest at once. A burst's fires kilometres off had made the cells of the
     * whole view coarser, they come back only slowly, and a Grad beside the eye was a lump on the ground. Where the old holds few bricks it has nothing to give: in a long raid the fresh is the load itself,
     * and its cells stay as they are.
     */
    private void gaze() {
        boolean gave = givers.yields(); if (!givers.look(eyeX, eyeY, eyeZ)) return;
        if (time < looked + 1) { if (!gave) givers.yielded(); return; }
        int old = 0, all = 0; for (Brick b : grid.at) if (b != null) { float s = MatterGrid.ACROSS[b.level] * 16, t = MatterGrid.UP[b.level] * 16; all++; if (givers.far(b.x * s, b.y * t, b.z * s, s, t)) old++; }
        if (old < MUCH * all) { if (!gave) givers.yielded(); looked = time; return; }
        float had = Math.max(tight, 1) * cells; far = Math.min(gave ? far * had : had, WIDEST); if (!gave) stood = far; tight = Math.min(tight, 1); law.angle /= cells; cells = 1; handed = true; givers.handed();
    }
    /** The least share of the bricks worth it, and when it was too little, s: a second later it is counted again. */
    private static final double MUCH = .25; private double looked = -1e9;
    /** Bricks of such matter that are finer than is asked of them now: they go some steps later. */
    private int yielding;
    String giving() { return asides + "/" + Math.round(aside * 100) / 100f + "/" + fars + "/" + Math.round(far * 100) / 100f + "/" + Math.round(dear * 100) / 100f + " (" + givers + ")"; }
    /** The same for the card's time ({@link MatterCost#aside}). */
    float dear = 1;
    /** Of all bricks in use, the share of those that give way. */
    double asides() { return (double) (asides + fars) / Math.max(grid.slots - grid.freeSlots(), 1); }
    /** So many times larger they can still be made for the card's time. */
    double spare() { return Math.max(asides == 0 ? 0 : COARSEST / aside, fars == 0 ? asides == 0 ? COARSEST / aside : 0 : WIDEST / far); }
    float tight(boolean aside) { return tight(aside ? 1 : 0); }
    /** {@code way}: {@link Brick#way}. */
    private float tight(int way) { return way == 0 ? tight : Math.max(tight, 1) * (way == 1 ? Math.min(aside * dear, COARSEST) : Math.min(far * dear, WIDEST)); }

    /** Bricks that give way as soon as new matter asks for their slot ({@link MatterGrid#spare}): as good as free. */
    private int ready;
    /** Other bricks still there whose cells are finer than is asked of them now and which no source feeds: they go some steps later. */
    private int leaving;

    /**
     * How coarse the cells are kept next: {@code free}, {@code leaving}: shares of the bricks. Those that are to leave count as free, half of
     * them while they are still there (their matter needs bricks of the coarser level): what was asked a second ago and is not done yet is not asked again.
     * It grows by what is short, for all that is in sight pays: grown by a twelfth a step at once, it left a fourth of the bricks unused for good.
     * Finer than the setting's they are only while few are {@code used}, what gives way included: the dust of a launch got so under its own column, and the gas of the motor
     * in cells of half a metre took three times the card's time. That goes by time, {@code steps}: how many short steps ({@link Matter#STEP}) this one is, or smoke solved in long ones gets its shape in twice the seconds. Parts of a step count as one, and so does a step longer than two: that client is late, and finer cells would make it later.
     */
    static float tight(float tight, float free, float leaving, int used, int few, double steps) {
        float soon = free + .5f * leaving;
        if (soon < .2f) return Math.min(tight * (free < .08f ? 1.12f : 1 + .3f * (.2f - soon)), 64);
        if (tight > 1) return free > .26f ? Math.max(tight * Math.max(1 - BACK * (free - .26f), .95f), 1) : tight;
        double times = steps > 2.01 ? 1 : Math.max(steps, 1);
        if (used < few) return Math.max(tight * (float) Math.pow(.97f, times), .4f);
        return used > 1.75f * few ? Math.min(tight * (float) Math.pow(1.03f, times), 1) : tight;
    }

    /** Cells come back by this times what is free too much, a twentieth a step at most: as fast as they grow for what is short. */
    private static final float BACK = .3f;

    public float tight() { return tight; }
    /** The same of the matter that has the widest: what is old and far may carry it for all else. */
    float shortage() { return Math.max(tight, Math.max(tight, 1) * far); }
    int byBrick() { return touch.byBrick(); }

    /** Round clouds that keep their shape: middle, radius and the finest cells for them, m; five numbers each. */
    public float[] whole = {};
    /**
     * Upright columns too thin for the cells that the eye's distance asks for: x, z, foot, top, radius and the widest cells for them, m, and how long ago their event began, s; {@link #THIN} numbers each. A stem two cells wide is a
     * chain of lumps with holes between. They keep them while the rest is up to {@link #SPARED} times coarser: when bricks run short the mist and dust about it give way first.
     */
    public float[] thin = {};
    static final int THIN = 7;
    /** By the bricks of a great cloud in its mist, 448 in all: 1.3 to 2.5 (est.). */
    private static final float SPARED = 3;
    /** Their motion, m/s: how fast they widen, rise and grow in half their height, and that half height, m; four numbers each; none: the flow alone shapes them. */
    public float[] rolls = {};
    /** So many of them, the first. */
    static final int MOVED = 4;
    private final float[] roll = new float[8 * MOVED];

    /** {@link #rolls} of a body that is {@code body} at an age: what it does within half a second. */
    public static void rolls(java.util.function.DoubleFunction<ua.zentix.matter.source.Shape> body, double age, float[] to, int at) {
        ua.zentix.matter.source.Shape a = body.apply(Math.max(age - .25, 0)), b = body.apply(Math.max(age, 0) + .25); double dt = age + .25 - Math.max(age - .25, 0);
        boolean whole = a.radius() > 0 && b.radius() > 0;      // one that comes or goes in this time does not widen from nothing
        to[at] = whole ? (float) ((b.radius() - a.radius()) / dt) : 0; to[at + 1] = (float) ((b.y() - a.y()) / dt); to[at + 2] = whole ? (float) ((b.height() - a.height()) / dt) : 0; to[at + 3] = (float) Math.max(.5 * (a.height() + b.height()), .1 * (a.radius() + b.radius()));
    }

    /** How far each has come apart into lobes, 0 to 1 ({@link #lobes(java.util.function.DoubleFunction, double)}); none: they stay whole. */
    public float[] lobes = {};
    /** Which way the lobes of each stand, radians: no two clouds have the same. */
    public float[] turns = {};
    /** How far the eddies of each have come, 0 to 1 ({@code eddies.glsl}): as its fire goes out ({@link #great}). */
    public float[] swirls = {};
    /** By how many of its radii each has risen, which is the time its eddies go by. */
    public float[] risen = {};
    /** The same for how far each has drawn out the gas under it, 0 to 1 ({@link #drawn}). */
    float[] draws = {};
    /** The ground each stands over, m. */
    public float[] grounds = {};

    /**
     * {@link #lobes} of a body that is {@code body} at an age: from its first rise on, whole once it has risen by its radius and a fifth, each stretch
     * of the way over the radius it had there: a great cloud widens as fast as it rises, and by its last radius alone it never came apart. From one and a half radii to three they go:
     * a burning ball is torn into great masses, the grown cap is broken by its {@link #swirls} (est., by film of Fizeau at 4 and at 15 s).
     */
    public static float lobes(java.util.function.DoubleFunction<ua.zentix.matter.source.Shape> body, double age) {
        double radii = risen(body, age); return (float) (smooth(radii / 1.2) * (1 - smooth((radii - 1.5) / 1.5)));
    }

    /**
     * {@link #lobes} of a body whose fire is out so far: its {@link #swirls} take their place, by the fire's clock whatever the yield and the height, for they mix the last embers away: begun by the way risen, before the fire was out, they left a third
     * fewer of them at 9 s of 15 kt.
     */
    static float great(java.util.function.DoubleFunction<ua.zentix.matter.source.Shape> body, double age, float out) { return lobes(body, age) * (1 - out); }

    private static double smooth(double x) { x = Math.clamp(x, 0., 1.); return x * x * (3 - 2 * x); }

    /** By how many of its radii a body has risen by an age, each stretch of the way over the radius it had there. */
    static double risen(java.util.function.DoubleFunction<ua.zentix.matter.source.Shape> body, double age) {
        if (body.apply(Math.max(age, 0)).radius() <= 0) return 0;
        double radii = 0; ua.zentix.matter.source.Shape from = null;
        for (int i = 0; i <= 24; i++) {
            ua.zentix.matter.source.Shape to = body.apply(Math.max(age, 0) * i * i / 576); if (to.radius() <= 0) continue;
            if (from != null) radii += Math.max(to.y() - from.y(), 0) * 2 / (from.radius() + to.radius());
            from = to;
        }
        return radii;
    }

    /** Gives a program the uniforms of lobes.glsl. */
    void lobes(MatterGl.Program p) {
        p.f4("PARTS", of(lobes, 0), of(lobes, 1), of(lobes, 2), of(lobes, 3)); p.f4("TURNS", of(turns, 0), of(turns, 1), of(turns, 2), of(turns, 3)); org.lwjgl.opengl.GL20C.glUniform4fv(p.at("ROLL"), roll());
    }

    /**
     * {@code DRAWN} of drawn.glsl, 32 numbers from {@code at} on: how each of the clouds has drawn out the gas under it by now. Only some time after its fire is out ({@link #draws}): before, the stem is one column on film.
     */
    void drawn(float[] to, int at) {
        java.util.Arrays.fill(to, at, at + 8 * MOVED, 0);
        for (int i = 0; i < Math.min(rolls.length / 4, MOVED); i++) {
            float high = rolls[4 * i + 3], over = .35f * high, foot = whole[5 * i + 1] - 1.9f * high - of(grounds, i); if (of(draws, i) <= 0 || high <= 0 || foot <= over) continue;
            float[] one = {whole[5 * i], whole[5 * i + 2], foot, over, of(grounds, i), whole[5 * i + 3], DRAWN * draws[i], 0}; System.arraycopy(one, 0, to, at + 8 * i, 8);
        }
    }
    /** presentation: this share of the height: its lumps are two and a half times as long as wide; at .75 longer than on film. */
    private static final float DRAWN = .62f;

    private final Eddies eddies;

    /** Fastest air, m/s, that the law of the clouds which rise as one ring has asked for of late: as fast as that it is no fault ({@link Runaway}). */
    private double lawful;

    /**
     * What {@code roll} of force.csh asks of the air of such clouds at most, m/s, by their {@link #rolls}: on the axis two and a half times the rise, over it what is drawn in from behind, and the widening of a ball still young. The rise of 300 kt
     * is 134 m/s ten seconds after the burst, its axis so 415: faster than sound, and no fault. Its eddies go half as fast again as it rises, few faster; a tenth more for its lobes and the rounding (est.).
     */
    static double asks(float[] rolls, float[] swirls) {
        double most = 0;
        for (int i = 0; i < Math.min(rolls.length / 4, MOVED); i++) { double rise = rolls[4 * i + 1]; if (rise > 0) most = Math.max(most, rise * (2.5 + 1.5 * of(swirls, i) + Math.min(4.8, Math.max(320 / rise - 2.5, .6))) + Math.max(Math.max(rolls[4 * i], rolls[4 * i + 2]), 0)); }
        return 1.1 * most;
    }

    /** {@code ROLL} of force.csh. */
    private float[] roll() {
        java.util.Arrays.fill(roll, 0);
        for (int i = 0; i < Math.min(rolls.length / 4, MOVED); i++) { System.arraycopy(whole, 5 * i, roll, 8 * i, 4); System.arraycopy(rolls, 4 * i, roll, 8 * i + 4, 4); }
        return roll;
    }

    private static float of(float[] a, int i) { return i < a.length ? a[i] : 0; }

    /**
     * A cloud that has grown enough for cells twice as large takes them from its foot up, not all at once: its top asks for cells finer by twice this share than its foot. In one step the whole outline went out
     * by half a cell, and the cloud jerked.
     */
    private static final float SWEEP = .13f;

    /** By where a place lies in a cloud, -1 at its foot to 1 at its top, along a slant: rows of bricks are level, and a whole row went at once. */
    private static float sweep(float dx, float dy, float dz, float r) { return 1 - SWEEP * (1 + clamp((.7f * dy + .5f * dx + .5f * dz) / Math.max(r, 1e-3f), -1, 1)); }

    /** The finest cells asked for at a place that lies in such a cloud. */
    private float grain(float x, float y, float z, float slack) {
        float cell = 0;
        for (int i = 0; i < whole.length; i += 5) {
            float dx = x - whole[i], dy = y - whole[i + 1], dz = z - whole[i + 2], far = 1.3f / slack * whole[i + 3];
            if (dx * dx + dy * dy + dz * dz < far * far) cell = Math.max(cell, whole[i + 4] * sweep(dx, dy, dz, whole[i + 3]));
        }
        return cell;
    }

    /**
     * An old column keeps its cells within this share of its radius (est.): the rest is still air beside the stem, whose bricks a new cloud needs. The stem itself fills about a third of it, and the picture is the same.
     */
    private static final float STEM = .45f;

    /** The rooms that hold matter ({@link Rooms}): no cells there wider than their walls allow. */
    List<Rooms.Room> rooms = List.of();
    /** Those there are no bricks for ({@link Rooms#beyond}): what they give waits as long as the cells there are too wide. */
    List<Rooms.Room> beyond = List.of();

    /** The widest cells for a box by the walls of the rooms it meets, m. */
    private float held(float x, float y, float z, float s, float t) { float cell = Float.MAX_VALUE; for (Rooms.Room r : rooms) if (r.cell() < cell && r.meets(x, y, z, s, t)) cell = r.cell(); return cell; }

    /** The widest cells for what is born in a room: in its air or, under a roof, in a wall or ceiling of it. What lies only in the box of a room, as a street round a corner, has nothing to keep behind its walls. */
    private float born(Release s) { float cell = Float.MAX_VALUE; for (Rooms.Room r : rooms) if (r.cell() < cell && bornIn(r, s)) cell = r.cell(); return cell; }
    static boolean bornIn(Rooms.Room r, Release s) { return !Double.isNaN(within(r, s)) || s.roofed() && r.meets(s.x(), s.y(), s.z(), 0, 0); }

    /** Whether the brick's parent has cells too wide for the walls of a room there: it can't take what the brick holds. */
    private boolean walls(Brick b) { if (rooms.isEmpty() || b.level + 1 >= grid.deep) return false; float s = MatterGrid.ACROSS[b.level] * 16, t = MatterGrid.UP[b.level] * 16; return MatterGrid.ACROSS[b.level + 1] > held(b.x * s, b.y * t, b.z * s, s, t); }

    /** Whether only the walls of a room ask for cells so small there: with none to be had its smoke waits ({@link #closed}), and no other cloud's cells grow for it. */
    private boolean forced(int l, int x, int y, int z) {
        if (rooms.isEmpty()) return false; float s = MatterGrid.ACROSS[l] * 16, t = MatterGrid.UP[l] * 16; if (held(x * s, y * t, z * s, s, t) == Float.MAX_VALUE) return false;
        List<Rooms.Room> were = rooms; rooms = List.of(); try { return levelFor(l, x, y, z, 1, 0) > l; } finally { rooms = were; }
    }

    /** What waits in rooms whose cells are not there yet, a piece for each room and kind of dust. */
    private final List<Release> shut = new ArrayList<>();
    /** Soot and fine dust in it, m²: given, and not in the air yet. */
    double waiting(boolean soot) { double sum = 0; for (Release s : shut) sum += soot ? s.amounts().soot() : s.amounts().fine(); return sum; }

    /** Height at which a source stands in the room's air, NaN: it does not. It may lie in the floor it hit. */
    static double within(Rooms.Room r, Release s) { return r.holds(s.x(), s.y() + .01, s.z()) ? s.y() + .01 : r.holds(s.x(), s.y() + .5, s.z()) ? s.y() + .5 : Double.NaN; }
    boolean waits(Rooms.Room r) { for (Release s : shut) if (!Double.isNaN(within(r, s))) return true; return false; }

    /** The room it stands in, where the cells at its place are too wide for the walls: born there it would be in the street. Null: it need not wait. */
    private Rooms.@org.jetbrains.annotations.Nullable Room waits(Release s) {
        for (List<Rooms.Room> of : List.of(rooms, beyond)) for (Rooms.Room r : of) {
            double y = within(r, s); if (Double.isNaN(y)) continue;
            for (int l = 0; MatterGrid.ACROSS[l] <= r.cell(); l++) { float c = MatterGrid.ACROSS[l] * 16, t = MatterGrid.UP[l] * 16; if (grid.get(l, floor(s.x() / c), floor((float) y / t), floor(s.z() / c)) != null) return null; }
            return r;
        }
        return null;
    }

    /** Of what waited and of what is given {@code now} all that need not wait; the rest goes to {@code shut} with its throw spent, to what waits in the same room already. None is lost. {@code waits}: the room it waits in, null: none. */
    static List<Release> closed(List<Release> now, List<Release> shut, java.util.function.Function<Release, @org.jetbrains.annotations.Nullable Object> waits) {
        List<Release> out = new ArrayList<>(), all = new ArrayList<>(shut); all.addAll(now); record Place(Object room, ua.zentix.matter.source.Dust dust) {} java.util.Map<Place, Release> of = new java.util.LinkedHashMap<>();
        for (Release s : all) { Object room = waits.apply(s); if (room == null) out.add(s); else of.merge(new Place(room, s.dust()), s.spent(), Release::with); }
        shut.clear(); shut.addAll(of.values()); return out;
    }

    /** Bricks for what waits in the rooms that may have them, but not where the step asks for more than there are already. */
    private void ask(int from) { for (int i = from; i < shut.size() && !cramped(); i++) { int at = i; if (i > from && enough()) { later(() -> ask(at)); return; } Release r = shut.get(i); if (held(r.x(), r.y() + .5f, r.z(), 0, 0) == Float.MAX_VALUE) continue; room(r); if (cut) { later(() -> ask(at)); return; } } }

    /** The air is clean: no room holds anything. */
    void unroom() { rooms = beyond = List.of(); shut.clear(); }

    /** The finest brick at a place that has no finer one there, null: none. */
    private @org.jetbrains.annotations.Nullable Brick leaf(double x, double y, double z) { for (int l = 0; l < grid.deep; l++) { double s = MatterGrid.ACROSS[l] * 16, t = MatterGrid.UP[l] * 16; Brick b = grid.get(l, (int) Math.floor(x / s), (int) Math.floor(y / t), (int) Math.floor(z / s)); if (b != null) return b; } return null; }
    /** Extinction of the soot and fine dust in a brick's own cells at the last reading, 1/m, a mean. */
    private static double thick(Brick b) { double s = MatterGrid.ACROSS[b.level] * 16.; return (b.soot + b.dust) / (s * s * MatterGrid.UP[b.level] * 16 * Math.max(8 - b.kids, 1) / 8); }

    /** Whether a brick has cells of the room's: what it holds may be the room's own. */
    private static boolean own(Brick b, Rooms.Room r) { float s = MatterGrid.ACROSS[b.level] * 16, t = MatterGrid.UP[b.level] * 16; return MatterGrid.ACROSS[b.level] <= r.cell() && r.meets(b.x * s, b.y * t, b.z * s, s, t); }

    /** Optical depth of the matter from a place to the middle of a room, by the means of the bricks on the way but for the room's own. */
    private double before(double ax, double ay, double az, Rooms.Room r) {
        double dx = (r.x0() + r.x1()) / 2 - ax, dy = (r.y0() + r.y1()) / 2 - ay, dz = (r.z0() + r.z1()) / 2 - az, far = Math.sqrt(dx * dx + dy * dy + dz * dz), sum = 0; int n = (int) Math.clamp(Math.ceil(far / 8), 1, 64);
        for (int i = 0; i < n; i++) { double f = (i + .5) / n; Brick b = leaf(ax + f * dx, ay + f * dy, az + f * dz); if (b != null && !own(b, r)) sum += thick(b) * far / n; }
        return sum;
    }

    /** Extinction of the air outside a room, 1/m: that of the clearest of its four sides, at the first brick there that is not its own. */
    private double outside(Rooms.Room r) {
        double mx = (r.x0() + r.x1()) / 2, my = (r.y0() + r.y1()) / 2, mz = (r.z0() + r.z1()) / 2, least = Double.POSITIVE_INFINITY;
        for (int k = 0; k < 4; k++) for (double d = 4; ; d += 8) {
            Brick b = leaf(k == 0 ? r.x0() - d : k == 1 ? r.x1() + d : mx, my, k == 2 ? r.z0() - d : k == 3 ? r.z1() + d : mz); if (b != null && own(b, r) && d < 72) continue;
            least = Math.min(least, b == null || own(b, r) ? 0 : thick(b)); break;
        }
        return least;
    }

    /**
     * How plainly an eye tells what a room's walls hold back from a great burst's dust outside, 0 to 1 ({@link #told}). Without such dust every wall counts. {@code born}: smoke and dust given in it of late, m²; what its own cells hold over the air outside counts where that is more.
     */
    double shows(Rooms.Room r, double born) {
        double out = outside(r), held = 0, waits = 0;
        for (Brick b : grid.at) if (b != null && !b.empty && own(b, r)) held += Math.max(b.soot + b.dust - out * b.airy(), 0);        // the rock round a cave holds no dust: its smoke is thinned by the brick's air alone
        for (Release w : shut) if (!Double.isNaN(within(r, w))) waits += w.amounts().soot() + w.amounts().fine();        // what waits for its cells is in no brick
        double before = before(eyeX, eyeY, eyeZ, r); for (float[] o : others) before = Math.min(before, before(o[0], o[1], o[2], r));
        return told(Math.max(born - out * r.many(), held) + waits, out * r.many(), before);
    }

    /**
     * The contrast of a room's smoke with the air outside: {@code more}, m², is what it holds over a like room of that air, which holds {@code out}; and exp of the optical depth {@code before} the eye takes of it (Koschmieder). In clean air it is whole however little or much smoke there is;
     * a house in dust as thick as its own smoke parts nothing, nor does one that nobody sees through the dust.
     */
    static double told(double more, double out, double before) { return (out <= 0 ? 1 : more <= 0 ? 0 : more / (more + out)) * Math.exp(-before); }

    /** Whether there is matter in the cells of a room. */
    boolean holds(Rooms.Room r) {
        for (Brick b : grid.at) if (b != null && b.kids == 0 && !b.empty && MatterGrid.ACROSS[b.level] <= r.cell()) { float s = MatterGrid.ACROSS[b.level] * 16, t = MatterGrid.UP[b.level] * 16; if (r.meets(b.x * s, b.y * t, b.z * s, s, t)) return true; }
        return false;
    }

    /** The widest cells for a box, by the thin columns that meet it. The stem of an old burst keeps those it had when something fresh began ({@link #gaze}): it asked for its finest again, and took all the slots there were. */
    private float widest(float x, float y, float z, float s, float t, float slack, int way) {
        float cell = Float.MAX_VALUE;
        for (int i = 0; i < thin.length; i += THIN) {
            boolean old = way == 2 || givers.yields() && thin[i + 6] > Givers.FRESH;      // a small fresh cloud beside an old stem does not bring the whole stem back
            float dx = Math.max(Math.max(x - thin[i], thin[i] - x - s), 0), dz = Math.max(Math.max(z - thin[i + 1], thin[i + 1] - z - s), 0), r = thin[i + 4] * slack * (old ? STEM : 1);
            if (dx * dx + dz * dz < r * r && y < thin[i + 3] && y + t > thin[i + 2]) cell = Math.min(cell, column(thin[i + 5], thin[i + 4], tight, !old ? 1 : givers.near() ? far : Math.min(far, stood), givers.near()) * sweep(x + s / 2 - thin[i], y + t / 2 - (thin[i + 2] + thin[i + 3]) / 2, z + s / 2 - thin[i + 1], thin[i + 4]) / slack);
        }
        // While it gives way the bricks an old round cloud stands in stay, also once the fresh one is old: it fills the view, and a level wider its sides lost scraps in one frame and its top was a box, for a dozen bricks. No finer are made for it (slack over 1: what stands).
        // By all of the box: the middle of one kilometres wide lies outside the cloud it holds
        if (way == 2 && slack > 1) for (int i = 0; i < whole.length; i += 5) {
            float dx = clamp(whole[i], x, x + s) - whole[i], dy = clamp(whole[i + 1], y, y + t) - whole[i + 1], dz = clamp(whole[i + 2], z, z + s) - whole[i + 2], r = whole[i + 3] * slack;
            if (dx * dx + dy * dy + dz * dz < r * r) cell = Math.min(cell, whole[i + 4] / slack);
        }
        return cell;
    }

    /**
     * The widest cells of a thin column of radius {@code r} whose own are {@code cell}, m, where all is {@code tight} times coarser and the old {@code far} times ({@link #far}; 1: it is not old). While something fresh is near the old stem goes with the rest of the old,
     * until it is some five cells wide, for it fills a third of {@code r} ({@link #STEM}), or has the coarsest that keep a shape ({@link #COARSEST}): seen from five kilometres it had as fine an angle as the blast beside the eye, and sixty bricks of the store for it.
     */
    static float column(float cell, float r, float tight, float far, boolean near) {
        float wide = cell * Math.max(Math.min(tight, 1), Math.max(tight, far > 1 ? far : 0) / SPARED); return near && far > 1 ? Math.min(wide, Math.max(r / 7, cell * Math.max(tight, COARSEST) / SPARED)) : wide;
    }

    /** How wide the cells are that the eye asks for at a place, m, and no wider than the setting's own by its distance: what is near has wide cells too where bricks or the card's time are short, and is large on the screen all the same. */
    float cell(float x, float y, float z) { return Math.min(MatterGrid.ACROSS[open(x, y, z)], own(law.angle, cells, Math.sqrt((x - eyeX) * (x - eyeX) + (y - eyeY) * (y - eyeY) + (z - eyeZ) * (z - eyeZ)))); }
    /** The setting's cells {@code away} m off, m: {@code angle} has in it how much coarser all are kept for the card's time, {@code cells} times. */
    static float own(float angle, float cells, double away) { return (float) (angle / cells * away); }

    /** What the eye asks for at a place, whatever room it lies in. */
    private int open(float x, float y, float z) { return open(x, y, z, givers.far(x, y, z, 0, 0) ? 2 : 0); }
    private int open(float x, float y, float z, int way) { return levelFor(x, y, z, 1, grain(x, y, z, 1), widest(x, y, z, 0, 0, 1, way), Float.MAX_VALUE, tight(way)); }

    private int levelFor(float x, float y, float z, float slack, float grain, float widest, float held, float tight) {
        float d = (float) Math.sqrt((x - eyeX) * (x - eyeX) + (y - eyeY) * (y - eyeY) + (z - eyeZ) * (z - eyeZ));
        int l = finest();
        while (l < grid.deep - 1 && (MatterGrid.ACROSS[l + 1] < law.angle * tight / slack * d || MatterGrid.ACROSS[l + 1] <= grain)) l++;
        while (l > finest() && MatterGrid.ACROSS[l] > widest) l--;
        while (l > 0 && MatterGrid.ACROSS[l] > held) l--;       // walls hold in an unseen past too, whose cells are wider
        return l;
    }

    /** A brick that stands is too fine only where a tenth less would be asked too: what is asked wavers with the bricks there are, and it came and went with that. */
    private int levelFor(Brick b) { return levelFor(b.level, b.x, b.y, b.z, 1.1f, b.way()); }

    private int levelFor(int level, int x, int y, int z, float slack, int way) {
        float s = MatterGrid.ACROSS[level] * 16, t = MatterGrid.UP[level] * 16;
        return levelFor(clamp(eyeX, x * s, x * s + s), clamp(eyeY, y * t, y * t + t), clamp(eyeZ, z * s, z * s + s), slack, grain((x + .5f) * s, (y + .5f) * t, (z + .5f) * s, slack), widest(x * s, y * t, z * s, s, t, slack, way), held(x * s, y * t, z * s, s, t), tight(way));
    }

    /** From the eye to a brick, m. */
    private double away(Brick b) { return away(b, eyeX, eyeY, eyeZ); }
    private static double away(Brick b, float eyeX, float eyeY, float eyeZ) {
        float s = MatterGrid.ACROSS[b.level] * 16, t = MatterGrid.UP[b.level] * 16, x = clamp(eyeX, b.x * s, b.x * s + s) - eyeX, y = clamp(eyeY, b.y * t, b.y * t + t) - eyeY, z = clamp(eyeZ, b.z * s, b.z * s + s) - eyeZ; return Math.sqrt(x * x + y * y + z * z);
    }

    private static float clamp(float v, float lo, float hi) { return Math.max(lo, Math.min(hi, v)); }

    private final float[] box = new float[6];
    /** Middle, radius across, how much more a metre up counts (0: an upright drum), radius of the hole. */
    private final float[] round = new float[6];

    /** Whether the brick's box, {@code s} m across and {@code t} m high, meets the round shape. */
    static boolean meets(float x, float y, float z, float s, float t, float[] round) {
        float dx = Math.max(Math.max(x - round[0], round[0] - x - s), 0), dy = Math.max(Math.max(y - round[1], round[1] - y - t), 0) * round[4], dz = Math.max(Math.max(z - round[2], round[2] - z - s), 0);
        float fx = Math.max(Math.abs(x - round[0]), Math.abs(x + s - round[0])), fz = Math.max(Math.abs(z - round[2]), Math.abs(z + s - round[2]));
        return dx * dx + dy * dy + dz * dz <= round[3] * round[3] && (round[5] <= 0 || fx * fx + fz * fz >= round[5] * round[5]);
    }

    /** The widest cells a trail's jet is born in, in its radii (est.); as many times wider as it gives way: a limit that went at once came and went with the load. */
    private static final double JET = .7;

    /** Level a source is born in: cells of about a tenth of its size. */
    private int levelFor(Release s) {
        int l = open(s.x(), s.y(), s.z(), givers.far(s.x(), s.y(), s.z(), 0, 0) ? 2 : s.aside() ? 1 : 0); float size = (float) Math.cbrt(s.volume()) * .6f;
        while (l < grid.deep - 1 && MatterGrid.ACROSS[l + 1] <= size / 9) l++;
        // a jet wider than its cells keeps its push: born in cells as wide as its half it lost it, and where the cells grow with the distance the trail below ran away from the one above
        while (s.aside() && l > finest() && MatterGrid.ACROSS[l] > JET * Math.max(aside * dear, 1) * s.shape().radius()) l--;
        float held = born(s); while (l > 0 && MatterGrid.ACROSS[l] > held) l--;       // a wide ball in a room too
        return l;
    }

    /** Bricks of a release that were asked for before the frame's time was up, and at what level; the rest comes in the next frame: a great burst's own asks for hundreds. */
    private int placed, born; private boolean cut;

    private void room(Release s) {
        int had = grid.refused, l = placed == 0 ? born = levelFor(s) : born; counted = 0; cut = false; room(s, l); if (looks == 0 && grid.refused != had) wants.add(s); if (!cut) placed = 0; counted = -1;
    }

    /** Whose matter is where. */
    final Givers givers = new Givers();
    /** No matter is in the air. */
    private boolean bare() { return empty || grid.freeSlots() == grid.slots; }
    /** Whether nothing but what gives way is in the air. */
    boolean alone() { return bare() || givers.alone(); }
    private void whose(Brick b) { float s = MatterGrid.ACROSS[b.level] * 16, t = MatterGrid.UP[b.level] * 16, x = b.x * s, y = b.y * t, z = b.z * s; b.far = givers.far(x, y, z, s, t); b.aside = b.far || givers.aside(x, y, z, s, t); }

    /** Bricks of the release met so far; -1: none is under way. */
    private int counted = -1;

    private void room(Release s, int l) {
        float g = 2 * MatterGrid.ACROSS[l]; s.box(box);
        if (s.shape().kind() != ua.zentix.matter.source.Shape.Kind.COLUMN) {
            // round shapes fill half their box: no bricks in its corners, none in the middle of a ring
            boolean ball = s.shape().kind() == ua.zentix.matter.source.Shape.Kind.BALL; float up = (box[4] - box[1]) / 2 + g;
            round[0] = s.x(); round[1] = (box[1] + box[4]) / 2; round[2] = s.z(); round[3] = (box[3] - box[0]) / 2 + g; round[4] = ball ? round[3] / up : 0; round[5] = (float) s.shape().inner() - g;
            room(l, box[0] - g, box[1] - g, box[2] - g, box[3] + g, box[4] + g, box[5] + g, round); return;
        }
        // a column: a ball at each radius along it
        float ax = (float) s.shape().ax(), ay = (float) s.shape().ay(), az = (float) s.shape().az(), r = (float) s.shape().radius() + g; int n = 1 + (int) (Math.sqrt(ax * ax + ay * ay + az * az) / r);
        for (int i = 0; i <= n; i++) { float f = (float) i / n, x = s.x() + ax * f, y = s.y() + ay * f, z = s.z() + az * f; room(l, x - r, y - r, z - r, x + r, y + r, z + r); }
    }

    /** How high thrown dust may stand, in crests ({@code waves.glsl}). */
    static final float STANDS = 1.7f;

    /**
     * The widest cells that still show all there is in dust {@code top} m deep, m, {@code away} m from the eye. Thrown dust has nothing finer than its lobes from afar, but who stands among them
     * sees what lies between: with cells of 2 m round it the eye had clean air for ten metres in the thick of a street's dust.
     */
    static double finest(float top, double away, boolean thrown) { double deep = Math.max(top, 1); return (thrown ? .16 * Math.min(away / deep, 1) : .7) * Math.pow(deep, .8); }

    /**
     * Bricks for a patch of dust {@code top} m deep, of optical depth {@code depth} from above, on the ground at {@code y}; finer where a front throws it, whose lobes are far smaller than its crest is high.
     * A patch wider than the bricks its nearest place asks for goes by its quarters: by its middle alone the dust at the eye had cells of 2 m or of half a metre as the wave's map happened to lie.
     */
    void roomAt(float x, float y, float z, float side, float top, float depth, boolean thrown, float over) {
        // by the eye alone: a wave lifts nothing in a room, and a patch wide as a street whose middle lay in a house asked for that house's cells over all of it
        int asked = open(clamp(eyeX, x - side, x + side), clamp(eyeY, y, y + top), clamp(eyeZ, z - side, z + side)); float half = side / 2;
        if (side > 8 * MatterGrid.ACROSS[asked] && asked < open(x, y, z)) {
            for (int k = 0; k < 4; k++) roomAt(x + ((k & 1) * 2 - 1) * half, y, z + ((k >> 1) * 2 - 1) * half, half, top, depth, thrown, over);
            return;
        }
        double finest = finest(top, Math.sqrt((x - eyeX) * (x - eyeX) + (y - eyeY) * (y - eyeY) + (z - eyeZ) * (z - eyeZ)), thrown);
        int l = open(x, y, z); while (l < grid.deep - 1 && MatterGrid.ACROSS[l + 1] <= finest) l++;
        if (depth < .05f) l = Math.min(Math.max(l + 1, 2), grid.deep - 1);     // a veil has no detail worth its cells
        room(l, x - side, y + .1f, z - side, x + side, y + over + top * (thrown ? STANDS : 1), z + side);
    }

    /** How far the first front that throws the air has run by the last step, m, and how fast it goes there, m/s; null: none. */
    public double @org.jetbrains.annotations.Nullable [] running() { return waves.running(time); }

    /** What a front lifts from the ground it meets, from its age {@code age}, s; it goes on with the engine's time, or as {@link #wave(Object, double, float)} says. */
    public Object wave(ua.zentix.matter.source.Front law, float x, float z, double age, long seed) { return wave(law, x, Double.NaN, z, age, seed, null); }

    /** The same of a burst under ground or a roof at height {@code y}: it lifts only what its air reaches ({@link MatterBlocks#blown}). {@code share}: of what lies on the ground once. */
    Object wave(ua.zentix.matter.source.Front law, float x, double y, float z, double age, long seed, Swept.@org.jetbrains.annotations.Nullable Share share) { Waves.Wave w = waves.add(law, x, z, time, age, .6f, seed, y); w.share = share; return w; }

    /** The wave is {@code until} s old at the end of the step of {@code dt} begun next. */
    public void wave(Object wave, double until, float dt) { waves.steer(wave, end, dt, until); }

    /** Keeps bricks of a level over a box for the coming steps. */
    public void room(int level, float x0, float y0, float z0, float x1, float y1, float z1) { room(level, x0, y0, z0, x1, y1, z1, null); }

    private void room(int level, float x0, float y0, float z0, float x1, float y1, float z1, float @org.jetbrains.annotations.Nullable [] round) {
        float s = MatterGrid.ACROSS[level] * 16, t = MatterGrid.UP[level] * 16;
        for (int x = floor(x0 / s); x <= floor(x1 / s); x++) for (int y = floor(y0 / t); y <= floor(y1 / t); y++) for (int z = floor(z0 / s); z <= floor(z1 / s); z++) {
            if (cut || round != null && !meets(x * s, y * t, z * s, s, t, round)) continue;
            if (counted >= 0) { if (counted++ < placed) continue; if (counted - 1 > placed && (counted & 7) == 0 && enough()) { placed = counted - 1; cut = true; continue; } }
            int before = grid.births, had = grid.refused; Brick b = grid.make(level, x, y, z); aside(before); if (b == null) denied(had, level, x, y, z);
            if (looks != 0) for (int i = grid.fresh.size() - 1; i >= 0 && grid.fresh.get(i).born > before; i--) grid.fresh.get(i).ahead = true;
            for (; b != null; b = b.parent) { if (b.born > before && (b.parent == null || !b.parent.shades)) b.grain = 0; b.idle = Math.min(b.idle, -6); b.smooth = -20; b.ahead &= looks != 0; if (looks == 0) thin(b, 0); }
        }
    }

    /** The way of the place beside {@code b}: a blast's bricks do not hand their right on to the old haze round them. */
    private int way(Brick b, int l, int x, int y, int z) { if (!givers.yields()) return b.way(); float s = MatterGrid.ACROSS[l] * 16, t = MatterGrid.UP[l] * 16; return givers.far(x * s, y * t, z * s, s, t) ? 2 : b.way() == 2 ? 0 : b.way(); }
    /** Places found no slot since the last {@link #budget}, but for those of matter that gives way. */
    private int denied;
    private void denied(int before, int l, int x, int y, int z) { float s = MatterGrid.ACROSS[l] * 16, t = MatterGrid.UP[l] * 16; if (grid.refused != before && forced(l, x, y, z)) { grid.refused = before; return; } if (looks == 0 && grid.refused != before && !givers.far(x * s, y * t, z * s, s, t) && !givers.aside(x * s, y * t, z * s, s, t)) denied++; }
    /** The bricks made since {@code before} births learn whose they are. */
    private void aside(int before) { for (int i = grid.fresh.size() - 1; i >= 0 && grid.fresh.get(i).born > before; i--) { Brick b = grid.fresh.get(i); whose(b); } }

    private static int floor(float v) { return (int) Math.floor(v); }

    /** Bricks solved a step at most while violent moments are cut into parts, and the most parts. */
    private static final int WORK = 900, PARTS = 6;
    /** What a source could not give within the parts its step had: given in the next steps, so a crowded sky never costs more and loses nothing. */
    private List<Release> owed = new ArrayList<>();
    /** Parts the last step was cut into. */
    int inParts;
    /** Parts a second of the flow needed in the last step. */
    private double parts;

    /** A part of a step still to be taken: matter first, then velocity, then pressure; frames share them out. */
    private final Works works = new Works(() -> this.wall.getAsLong());
    /** {@link Matter#wall}. */
    java.util.function.LongSupplier wall = System::nanoTime;
    /** What the works take on this card. */
    final Costs costs = new Costs();

    /** What the render thread gives in a frame to the pieces that prepare a step, ns: it stops at the first piece past it and goes on in the next frame; 0: no limit. */
    long slice;

    /** A step, or a later part of one, is still to be prepared: no other step may begin, or all of it would come at once. */
    boolean preparing() { return works.preparing(); }

    /** The card has bricks to show. */
    boolean seen() { return total > 0; }

    /** Some works of the step begun last are still to come. */
    boolean busy() { return works.busy(); }

    /** End of the step begun last, engine time. */
    private double end;

    /** The moving solids from the next step on, in the engine's coordinates and time. */
    /**
     * TRIAL (level-steps): what there is to solve, near first and then far: bricks, blocks awake. Far: of 8 m cells and wider by its distance alone (the law of Matter.calm), with no finer brick in it that is near. Then the far bricks that stand beside near ones or whose
     * level ends at a near one (the border), the fastest air of the far, cells a second, and bricks whose blocks all sleep, near and far.
     */
    double[] lets() {
        double[] r = new double[8]; ByteBuffer d = BufferUtils.createByteBuffer(grid.slots * 32); GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, live); GL15C.glGetBufferSubData(GL43C.GL_SHADER_STORAGE_BUFFER, 0, d);
        Set<Brick> far = new HashSet<>();
        for (int l = 0; l < grid.deep; l++) for (Brick b : grid.levels.get(l)) { boolean f = MatterGrid.ACROSS[l] >= 8 && own(law.angle, cells, away(b)) >= 8; for (Brick c : b.child) f &= c == null || far.contains(c); if (f) far.add(b); }
        for (Brick b : grid.at) {
            if (b == null) continue; int f = far.contains(b) ? 1 : 0, on = Long.bitCount(d.getLong(b.slot * 32 + 16)); r[f]++; r[2 + f] += on; if (on == 0) r[6 + f]++;
            if (f == 1) { r[5] = Math.max(r[5], b.fast); boolean edge = false; for (int k : new int[]{12, 14, 10, 16, 4, 22}) { Brick n = b.near[k]; edge |= n == null ? b.parent == null || !far.contains(b.parent) : !far.contains(n); } if (edge) r[4]++; }
        }
        return r;
    }
    int cutIn() { return inParts; }

    void solids(List<Bodies.Held> now) { bodies.set(now); }

    /** Moves everything {@code dt} on at once, with what the causes give meanwhile. */
    public void step(float dt, List<Release> now) { begin(dt, now); work(1); }

    /** Engine time at which the step begun last ends. */
    public double end() { return end; }

    /** How far the passes of a step may be, 0..1, from the share of its time that has gone: over what was left when its preparation was done. */
    static final class Pace {
        private double readyAt;
        /** The preparation is done in the frame after the one with {@code share}: that frame has its part of the passes too. */
        void ready(double share) { readyAt = share; }
        /** The clock is set back after a long frame; a step prepared in that frame, tens of steps late, would else wait for that share for good, and all the matter with it. */
        double at(double share) { readyAt = Math.min(readyAt, share); return (share - readyAt) / Math.max(1 - readyAt, .34); }
        /** Whether a frame that may be {@code at} of the step's cost {@code planned} takes the work of {@code next} beside the {@code taken}: the first always, else one whose middle lies before that. */
        static boolean takes(double at, double taken, double next, double planned, boolean first) { return at >= 1 || first || taken + next / 2 <= at * planned; }
    }

    /** Takes the works of the step that have their time at {@code share} of it, 0..1 ({@link Works#go}). */
    public void work(double share) { works.go(share, slice, false, this::take); }

    /** All of them, or as many parts of the step as {@code on} lets. */
    void parts(java.util.function.BooleanSupplier on) { works.go(1, 0, true, this::take, on); }

    /** Goes on with a step whose passes come all at once, for the frame is longer than a step: only what prepares it, or a part of it, keeps to {@code slice} ns. */
    void through(long slice, java.util.function.BooleanSupplier on) { works.go(1, slice, true, this::take, on); }

    /** What the render thread took to prepare the last step that is done, ns. */
    long prepared() { return works.prepared(); }

    /** For checks: hears of the matter ({@link #m}, {@link #n} or the volumes it is in meanwhile) after each pass that may change it. */
    interface Watch { void after(String pass, int m, int n); }
    @org.jetbrains.annotations.Nullable Watch watch;
    private void watch(String pass, int m, int n) { if (watch != null) watch.after(pass, m, n); }

    private void take(Works.Work w) { buffers(); MatterGl.read(1, a); MatterGl.mark(null); boolean told = w.kind() >= 0 && (total > 0 || w.alone()); if (told) costs.begin(w.kind()); w.run().run(); if (told) costs.end(); }

    private void prepare(Runnable run) { works.prepare(run); }

    private void buffers() {
        int[] all = {bricks, lists, sources, sums, edges, live, touch.buffer()};
        for (int i = 0; i < all.length; i++) GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, i, all[i]);
        if (bodies.on()) bodies.bind();
    }

    /**
     * What events that have not begun give within their first half second, moment by moment. Every step makes bricks for it too, in the time its own
     * leave, and asks for them again at the next: what is there is kept for it, what is asked for no more goes by itself, as after any source. With no matter in the air no step goes, and a tick does the same.
     */
    private List<Moment> soon = List.of(); private boolean soonVast;
    /** What they give at that age, s, and what their fronts lift from then {@code until}, with the round clouds and thin columns there are then ({@link #whole}, {@link #thin}): those set the size of the cells. */
    record Moment(float from, float until, List<Release> gives, float[] whole, float[] thin) {}
    /** Time for that in a step or a tick, ns. */
    static final long LOOKS = 4_000_000;
    /** While it is done: until when; 0: it is not. */
    private long looks;
    /** What a brick made ahead takes of the render thread, ns, as the last went (est. before the first). */
    private double each = 1e6;

    /** From now on this is to come within the next steps, {@code fronts} at their places x, z and seeds beside it. Nothing: none is. */
    void soon(List<Moment> gives, java.util.function.Consumer<Waves> fronts, boolean vast) { soon = gives; soonVast = vast; waves.forget(); if (!gives.isEmpty()) fronts.accept(waves); }

    /** Seconds before an event from which its bricks are made while steps go on: twice what as many as there are would take, for the card pays for each at every step. */
    double leads() { return 2 * grid.slots * each / LOOKS * .05; }

    /** The same where no step goes: true once all of it is there. */
    boolean ahead() { began = false; empty = true; least = 0; if (soonVast) { vast = true; deepen(); } boolean all = look(LOOKS); waves.anew(); return all; }

    /** What is to come has to be told again. */
    boolean unsaid() { return waves.lost; }

    /** Goes through all that is to come, from the first of it: what is there is only kept. False: its time was up. */
    private boolean look(long time) {
        if (soon.isEmpty() || soonVast && grid.deep == MatterGrid.SHALLOW) return true;
        long began = System.nanoTime(); int before = grid.births; looks = wait ? Long.MAX_VALUE : began + time; float[] w = whole, t = thin; lacked = grid.refused; asked = before - grid.ahead();
        try {
            for (boolean again = true; again; ) {
                again = false; seen = grid.births; open(true);
                // a tenth finer than is asked for now, for that wavers with the bricks there are: the coarser ones are there too, as parents
                float now = tight; tight /= 1.1f;
                for (Moment m : soon) {
                    whole = m.whole; thin = m.thin; for (Release s : m.gives) { placed = 0; cut = true; while (cut && !up() && !cramped()) { room(s); open(true); } }
                    for (boolean anew = true; !up() && !cramped() && !waves.ahead(this, m.from, m.until, blocks, this::enough, anew); anew = false) open(true);
                }
                tight = now; open(true); if (!up() && cramped()) { coarser(); again = true; }
            }
            return !up();
        } finally {
            looks = 0; placed = 0; cut = false; counted = -1; waves.anew(); whole = w; thin = t; int made = grid.births - before; if (made > 8) each += .5 * ((double) (System.nanoTime() - began) / made - each); MatterCalls.mark("soon");
        }
    }

    private boolean up() { return System.nanoTime() > looks; }
    /** Bricks born when those of {@link #look} had their blocks read last. */
    private int seen;

    /** What was made for events to come is not wanted, and no step goes that would let it go. */
    void clear() { if (!empty) return; empty = false; least = 0; unroom(); tight = 1; aside = BEGINS; far = 1; gaveFading = gaveOther = looked = -1e9; givers.clear(); soon = List.of(); waves.forget(); works.drop(); for (int l = 0; l < grid.deep; l++) for (Brick b : List.copyOf(grid.levels.get(l))) grid.drop(b); }

    /** No matter was given to the bricks there are. */
    private boolean empty;

    /** Cells the fastest gas may cross in a part of a step: matter goes no further in one ({@code adv_m.csh}), and the air itself is found up to fourteen away ({@code adv_u.csh}). */
    private static final double CROSSES = 6;
    /** Cells finer than this, m, ask for no more parts than cells of it: gas over 80 m/s goes a little less far there than the air does, for a step near the eye in half as many parts. */
    private static final float FINEST = 2 / 3f;

    /** In a longer step, s, what the sources give is where the wind has taken it by its end ({@link Release#along}). */
    private static final float ALONG = 1;
    /** Length of the step after the next one that is begun, s, where a gap is crossed ({@link Matter#strides}); 0: as long as that one. */
    float then;

    /** Begins the step to {@code dt} later, with what the causes give meanwhile; the one before is finished first. Violent moments are cut into shorter parts. */
    public void begin(float dt, List<Release> now) {
        work(1); began = vast || began && grid.deep > MatterGrid.SHALLOW; vast |= soonVast && !soon.isEmpty(); deepen(); shared = vast && time > thrownSmall + THROWS; widen(dt); end = time + dt;
        // of its own cells: fast air far off, in cells of a hundred metres, asks for no shorter steps of the fine ones here
        double hard = shared ? shared(crossing, crossers, dt) : crossed * dt / CROSSES; if (!shared && lasts(dt)) hard = Math.max(hard, crossed * dt / EXACTLY);
        if (!owed.isEmpty()) { owed.addAll(now); now = owed; owed = new ArrayList<>(); }      // the oldest first
        if (bare() && gaveOther < time - dt) gaveOther = -1e9; if (bare()) givers.clear();       // the first matter of a new cloud: what gave the last one is gone, and the origin may have moved since
        // what is fresh is known, and has its own cells, before it is asked how it fits them: by the cells of the old smoke a blast's fire stood as a plume of sixty metres down the wind, and its cloud rose without that heat
        for (Release r : now) if (r.age() < Givers.FRESH) givers.add(r); gaze();
        MatterCalls.mark(null); boolean far = dt > ALONG; now = now.stream().map(r -> far ? r.along(blocks, dt, law.windX, law.windZ, law.stable) : r.roofed() ? r : r.fitted(blocks, MatterGrid.ACROSS[levelFor(r)], dt, law.windX, law.windZ)).toList(); MatterCalls.mark("fitted");
        for (Release r : now) givers.add(r); waves.tell(givers, end, blocks); gaze();
        picture.grains.comes(waves);
        double left = Math.exp(-dt / THROWN); thrown *= left; heavy *= left; for (Release r : now) { double g = r.amounts().grains(); thrown += g; heavy += g * r.dust().heavy(); }
        lawful = Math.max(asks(rolls, swirls), lawful * Math.exp(-dt));       // what it set going goes on for a second or so (est.)
        double[] of = new double[now.size()];
        double own = 0; for (int i = 0; i < of.length; i++) { own = Math.max(own, of[i] = parts(now.get(i), dt)); if (of[i] > 1) { driven = end + CALMS; if (MatterGrid.ACROSS[levelFor(now.get(i))] <= SMALL) thrownSmall = end; } }
        own = Math.max(own, bodies.parts(grid, time, dt)); hard = Math.max(hard, own); parts = (shared ? own : hard) / dt;
        credit = Math.min(credit + WORK, PARTS * grid.slots); int n = (int) Math.clamp(Math.ceil(hard), 1, most()); inParts = n; credit = Math.max(credit - n * (full ? grid.slots : grid.slots - grid.freeSlots()), 0);
        List<Release> given = Release.joined(share(now, of, n, owed)); float d = dt / n;
        for (int i = 0; i < n; i++) {
            // of the step after this one only its likely length is known, or it was said
            float next = i < n - 1 ? d : then > 0 ? then : dt;
            prepare(() -> { MatterCalls.mark(null); listen(d); MatterCalls.mark("listen"); grid.pass(); budget(d); lacked = grid.refused; asked = grid.births - grid.ahead(); MatterCalls.mark("budget"); });
            prepare(() -> room(given, 0, false)); if (!shut.isEmpty()) prepare(() -> ask(0)); prepare(() -> front(d)); prepare(() -> fit(d, given)); prepare(this::opening); if (i == n - 1 && !soon.isEmpty()) { prepare(() -> look(Math.clamp(works.left(), LOOKS / 4, LOOKS))); prepare(this::opening); } prepare(this::settle); works.add(new Works.Work(Costs.SOURCES, costs.of(Costs.SOURCES), () -> sources(d, given), true));
            add(Costs.MATTER, () -> matter(d));
            for (int k = 1; k < 3; k++) { int pass = k; add(pass == 1 ? Costs.SECOND : Costs.THIRD, () -> transport(pass)); }
            add(Costs.GIVE, () -> give(d));
            works.add(new Works.Work(Costs.CARRY, costs.of(Costs.CARRY), () -> { if (total > 0) { show(); picture.carry(d, dt, waves); } steps++; time += d; gusts.pass(d, law.windX, law.windZ); givers.pass(d, law.windX, law.windZ); }, false));
            if (i == n - 1 && picture.grains.on()) for (int l = 0; l < Grains.LEVELS; l++) { int level = l; add(Costs.GRAINS, () -> picture.grains.gather(level)); }
            add(Costs.VELOCITY, () -> velocity(next)); add(Costs.PRESSURE, this::pressure); add(Costs.AVERAGE, () -> { average(u, 1); aprons(u, LAST); measure(next); });
        }
        // the light of the solution comes in the last of the step's frames, after its works
        works.begun(costs.of(Costs.LIGHT));
    }

    /**
     * Whether the air of a brick with a roof in it would need more parts of a step of {@code dt} than it may have, as it went last: such air needs short steps for as long as it blows, whatever its age and whoever drives it. In a part longer than the air takes through an
     * opening the pressure drives the same air through it twice: a steady blow of 100 m/s ran at 350 to 460; so did the air some five seconds after a great charge under a roof, when its steps became twice as long.
     */
    boolean rushes(double dt) { return !shared && blows * dt / CROSSES > most(); }
    /** {@link #crossed} by the bricks with air under a roof alone ({@link Brick#roofed}). */
    private double blows;

    /** Whether a step of {@code dt} would need more parts than it may have, as the last one went: a jet still blows, and in a long step its air would cross cells unseen. */
    boolean violent(double dt) { return parts * dt > most() || shared && shared(crossing, crossers, dt) > most(); }

    /**
     * Parts of a step of {@code dt} in a great burst's air. Its wind crosses the few smallest cells round an eye or in a room several times faster than any others, and cut for them the step cost all the rest of the bricks as much again. So it is cut into no more
     * parts than would cost what levels do that each take steps of their own (Berger and Colella 1989, subcycling: the sum of each level's bricks times its steps); past them the gas in the smallest cells goes six of them a part and no farther, as it does wherever bricks
     * leave too few parts ({@link #most}).
     */
    static double shared(double[] crossing, int[] bricks, double dt) {
        double sum = 0; int n = 0; for (int l = 0; l < bricks.length; l++) { sum += bricks[l] * Math.clamp(crossing[l] * dt / CROSSES, 1, PARTS); n += bricks[l]; } return n == 0 ? 0 : Math.rint(sum / n);
    }
    private boolean shared;
    /** Cells of this width, m, and smaller ones are a blast's beside the eye, and so long after a source threw hard in them their steps are its own, s (est.). */
    private static final float SMALL = 2; private static final double THROWS = 2; private double thrownSmall = -1e9;

    /** Parts a step may be cut into: fewer the more bricks each of them works on. */
    private int most() { return (int) Math.clamp(credit / Math.max(full ? grid.slots : grid.slots - grid.freeSlots(), 1), 1, PARTS); }
    /** Bricks that may be solved now: {@link #WORK} more each step, so a lone burst beside a great cloud has all its parts, and a raid as many as before in the mean. With two parts of six it threw a sixth as hard. */
    double credit;
    /** For the lab: the parts of a step are those of a store without a free brick. */
    boolean full;

    /** Sources the next step can still take beside what is owed. */
    int places() { return MOST - owed.size(); }

    /** What each of the step's {@code n} parts gives of {@code now}, whose sources need {@code parts} of them. What a layer has no part for goes to {@code owed}, and so does whole what is over {@link #MOST}. */
    static List<Release> share(List<Release> now, double[] parts, int n, List<Release> owed) {
        List<Release> part = new ArrayList<>();
        for (int i = 0; i < parts.length; i++) {
            Release r = now.get(i); int need = (int) Math.clamp(Math.ceil(parts[i]), 1, PARTS);
            if (part.size() == MOST) owed.add(r);
            else if (need <= n) part.add(n == 1 ? r : r.times(1. / n));
            else if (r.layer()) { part.add(r.times(1. / need)); owed.add(r.times(1 - (double) n / need)); }
            // where a great cloud leaves a step few parts, a burst given bit by bit lost its throw to the air round it and lay as a heap: it comes whole, in as much more room
            else part.add(r.roomier((double) need / n).times(1. / n));
        }
        return part;
    }

    private void add(int kind, Runnable run) { works.add(new Works.Work(kind, costs.of(kind), () -> { if (total > 0) run.run(); }, false)); }

    /**
     * Share of its cells that the gas of a release fills in one part of a step: below the half at which a cell's air is parted ({@code stats.csh}). As much came in the first parts of every
     * burst; with an eighth the little that was left was cut as finely, and a raid took two parts and more for each of its steps.
     */
    private static final double GAS = .4;

    /** Parts a step needs for a release, by its gas and by its push: that carries the air at most four metres. */
    private double parts(Release r, float dt) {
        int l = levelFor(r); double volume = Math.max(r.volume(), 8 * MatterGrid.ACROSS[l] * MatterGrid.ACROSS[l] * MatterGrid.UP[l]);
        var a = r.amounts(); double push = Math.max(Math.abs(a.outward()), Math.sqrt(a.pushX() * a.pushX() + a.pushY() * a.pushY() + a.pushZ() * a.pushZ()));
        return Math.max(a.gas() / (GAS * volume), push / volume * dt / (4 * Math.max(MatterGrid.ACROSS[l], 1)));
    }

    /** The frame's time for preparing is up. */
    private boolean enough() { return looks == 0 ? works.enough() : up() || grid.births - seen >= 8; }

    /** The rest of a piece: first in the next frame. */
    private void later(Runnable rest) { works.later(rest); }

    private void room(List<Release> now, int from, boolean again) {
        if (from == 0 && !again && bare()) { empty = false; given = dust = grid.leftSoot = grid.leftDust = 0; base[0] = base[1] = 0; clouds++; lately.clear(); clean(); shifts.anew(); }
        for (int i = from; i < now.size(); i++) {
            int at = i; if (i > from && enough()) { MatterCalls.mark("room"); later(() -> room(now, at, again)); return; }
            Release s = now.get(i); if (cramped()) { cut = false; placed = 0; wants.add(s); } else room(s); if (cut) { MatterCalls.mark("room"); later(() -> room(now, at, again)); return; }
            if (again) continue; given += s.amounts().soot(); dust += s.amounts().fine();
        }
        MatterCalls.mark("room");
    }

    /** Nothing was lifted yet. */
    private void clean() {
        GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, lifted); GL43C.glClearBufferSubData(GL43C.GL_SHADER_STORAGE_BUFFER, GL30C.GL_R32UI, 0, TERMS, GL30C.GL_RED_INTEGER, GL11C.GL_UNSIGNED_INT, (ByteBuffer) null);
    }
    private void mark() { GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, lifted); for (int i = 0; i < 2; i++) GL43C.glClearBufferSubData(GL43C.GL_SHADER_STORAGE_BUFFER, GL30C.GL_R32UI, TERMS + 4L * i, 4, GL30C.GL_RED_INTEGER, GL11C.GL_UNSIGNED_INT, new int[]{MARK[i]}); }

    /** The step asks for far more bricks than there are: {@link #fit} will ask for all of them again, so no more are asked for now. */
    boolean cramped() { return grid.refused != lacked && grid.births - asked >= grid.slots / 4 && tight < 64; }

    /** Bricks for what the waves lift. */
    private void front(float dt) { if (cramped()) return; boolean all = waves.room(this, time, time + dt, blocks, this::enough); MatterCalls.mark("waves"); if (!all) later(() -> front(dt)); }

    /** Places refused, and bricks born, before this step asked for its own. */
    private int lacked, asked;

    /**
     * A great burst asks for far more bricks at once than there are, and {@link #budget} grows the cells only from step to step: those asked first had all the slots, the rest of the
     * ball had none, and stood as a square with what little it held. So where a step brings many and some find no place, they are asked for again in larger cells before anything of them is read.
     */
    private void fit(float dt, List<Release> now) {
        if (!cramped()) return;
        coarser(); MatterCalls.mark("fit"); later(() -> fit(dt, now)); later(() -> front(dt)); later(() -> room(now, 0, true));
    }

    /** What was asked for and holds nothing yet goes, to be asked for in larger cells. */
    private void coarser() {
        List<Brick> l = new ArrayList<>(); for (Brick b : grid.at) if (b != null && (b.ahead || !b.opened)) l.add(b);
        l.sort(java.util.Comparator.comparingInt(b -> b.level)); for (Brick b : l) if (grid.loose(b)) grid.drop(b);
        tight = Math.min(tight * 1.25f, 64); lacked = grid.refused;
    }

    /** Reads what the new bricks' blocks let through, those over the same ground together, until the frame's time is up; the rest in the next frames. */
    private void opening() { if (!open(false)) later(this::opening); }

    /** False: the time was up; {@code ahead}: that of {@link #look}. */
    private boolean open(boolean ahead) {
        java.util.function.BooleanSupplier enough = ahead ? this::up : this::enough; List<Brick> l = new ArrayList<>(); for (Brick b : grid.fresh) if (!b.opened) l.add(b);
        l.sort(java.util.Comparator.<Brick>comparingInt(b -> b.level).thenComparingInt(b -> b.x).thenComparingInt(b -> b.z)); boolean one = false;
        for (Brick b : l) {
            if (one && enough.getAsBoolean() || !blocks.ready(b.level, b.x, b.y, b.z, enough)) return false;
            open(b); one = true;
        }
        seen = grid.births; return true;
    }

    private void sources(float dt, List<Release> now) {
        MatterCalls.mark("settle");
        if (bodies.on()) MatterStream.after();       // the openness was drawn into: its new bricks are written after that
        blocks.reread((l, x, y, z) -> { Brick b = grid.get(l, x, y, z); if (b != null) { open(b); changed.add(b); } else grid.opened(l, x, y, z); }, this::enough); MatterCalls.mark("reread"); if (!grid.changed) roofs();
        for (int l = 1; l < grid.deep; l++) for (Brick b : grid.levels.get(l)) { boolean late = (b.unheard || time < driven + HEARS) && !blocks.heard(l, b.x, b.y, b.z); if (late != b.unheard) { b.unheard = late; flags(b); } }
        if (total == 0) { changed.clear(); return; }
        agree(); watch("bricks", m, n); fill(); watch("filled", m, n); now = placed(now); frame(dt); upload(shut.isEmpty() && rooms.isEmpty() && beyond.isEmpty() ? now : closed(now, shut, this::waits), dt); MatterCalls.mark("sources");
        lately.addLast(now); if (lately.size() > 16) lately.removeFirst();
    }

    /** Gives the faces on the sides of the bricks one openness wherever bricks came or went or blocks were read ({@code ends.csh}), the coarsest first. */
    private void agree() {
        if (!turned && sent.isEmpty()) return; turned = false; int[] now = sent.stream().filter(b -> grid.at[b.slot] == b).distinct().mapToInt(b -> b.slot).toArray(); sent.clear();
        send(spare, now, now.length); buffers(); GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 3, kept); GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 1, spare);
        ends.use(); MatterGl.write(0, a, GL11C.GL_RGBA8); MatterGl.write(1, bodies.taken, GL11C.GL_RGBA8); MatterGl.write(2, u, MatterGl.RGBA16F);
        ends.i("WHAT", 0); ends.i("OFS", 0); for (int x = 0; x < 3; x++) { ends.i("AXIS", x); MatterGl.run(now.length * 2, 1, 1); } org.lwjgl.opengl.GL42C.glMemoryBarrier(GL43C.GL_SHADER_STORAGE_BARRIER_BIT); GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 1, lists); ends.i("WHAT", 1);
        for (int l = grid.deep - 1; l >= 0; l--) if (count[l] > 0) { ends.i("OFS", offset[l]); for (int x = 0; x < 3; x++) { ends.i("AXIS", x); MatterGl.run(count[l] * 2, 1, 1); MatterGl.barrier(); } }
        MatterStream.after(); GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 3, sums); MatterGl.mark("ends");
    }

    /** Sources of the step for which some brick was refused, by themselves. */
    private final Set<Release> wants = Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    /** Those of the step's sources whose place has a brick, or in rock never will. What was refused one waits for the next step, when the cells have grown: without any about it a source gave nothing, and a ninth of an evening's smoke was lost so. */
    private List<Release> placed(List<Release> now) {
        List<Release> l = null; int top = grid.deep - 1; float s = MatterGrid.ACROSS[top] * 16, t = MatterGrid.UP[top] * 16;
        for (int i = 0; i < now.size(); i++) {
            Release r = now.get(i); int x = floor(r.x() / s), y = floor(r.y() / t), z = floor(r.z() / s);
            if (!wants.contains(r) || grid.get(top, x, y, z) != null) { if (l != null) l.add(r); continue; }
            if (l == null) l = new ArrayList<>(now.subList(0, i)); owed.add(r); given -= r.amounts().soot(); dust -= r.amounts().fine();
        }
        wants.clear(); return l == null ? now : l;
    }

    /** Places of a fault in the world, whose engine begins at ({@code x}, {@code z}): the fastest air, the worst leak, and what was given last nearest to the fastest. {@code cells}: with the fastest cell itself, for which the card is waited for: checks only. */
    String where(double x, double z, boolean cells) {
        if (swiftest == null) return "worst leak in " + place(leakiest, x, z) + ", no number in " + place(unnumbered, x, z);
        Release by = null; double least = Double.POSITIVE_INFINITY; double[] at = middle(swiftest);
        for (List<Release> step : lately) for (Release r : step) { double far = Math.sqrt((r.x() - at[0]) * (r.x() - at[0]) + (r.y() - at[1]) * (r.y() - at[1]) + (r.z() - at[2]) * (r.z() - at[2])); if (far <= least) { least = far; by = r; } }
        return "fastest in " + place(swiftest, x, z) + (cells ? " (" + now(x, z) + ")" : "") + ", worst leak in " + place(leakiest, x, z) + (unnumbered == null ? "" : ", no number in " + place(unnumbered, x, z)) + (by == null ? ", nothing given lately"
                : String.format(java.util.Locale.ROOT, ", given %.0f m from there: %s at %.0f %.0f %.0f, %s", least, by.shape(), by.x() + x, by.y(), by.z() + z, by.amounts()));
    }

    /** What a brick held when its fault was seen, on its way from the card. */
    private record Asked(MatterStream.Answer answer, Brick of) {}
    private static final int BOX = PAD * PAD * PAD * 24;
    private @org.jetbrains.annotations.Nullable Asked asks;

    /** Asks the card for the brick of the fastest air as it is now, between two steps, and waits for nothing: {@link #named(double, double)} has the words some frames later. */
    private void name() {
        Brick b = swiftest; if (asks != null || b == null || grid.at[b.slot] != b) return;
        int f = GL11C.GL_RGBA, half = GL30C.GL_HALF_FLOAT; MatterStream.Answer answer = stream.box(b.slot % ax * PAD, b.slot / ax % ay * PAD, b.slot / (ax * ay) * PAD, PAD, BOX, new int[] {u, f, half, 8}, new int[] {m, f, half, 8}, new int[] {p, GL11C.GL_RED, GL11C.GL_FLOAT, 4}, new int[] {a, f, GL11C.GL_UNSIGNED_BYTE, 4});
        if (answer != null) asks = new Asked(answer, b);
    }

    /** The next fastest cell there are words for, the world's ({@code x}, {@code z}) being where the engine begins; null: none. */
    @org.jetbrains.annotations.Nullable String named(double x, double z) {
        if (asks == null || !asks.answer.ready(wait)) return null;
        Asked was = asks; asks = null; ByteBuffer d = BufferUtils.createByteBuffer(BOX); was.answer.take(d); return fastest(was.of, d, x, z);
    }

    /** The fastest air of a brick, its way, pressure, heat and the gas that is born there, and how open the cell and those beside it are; then the hottest cell. Empty: the air is still. */
    private static String fastest(Brick b, ByteBuffer d, double x, double z) {
        int n = PAD * PAD * PAD, at = -1, hot = -1; float most = 0, heat = 0;
        for (int k = 1; k <= 16; k++) for (int j = 1; j <= 16; j++) for (int i = 1; i <= 16; i++) { int c = i + PAD * (j + PAD * k); float w = Math.max(Math.abs(half(d, 8 * c)), Math.max(Math.abs(half(d, 8 * c + 2)), Math.abs(half(d, 8 * c + 4)))), q = half(d, 8 * (n + c) + 6); if (w > most) { most = w; at = c; } if (q > heat) { heat = q; hot = c; } }
        if (at < 0) return "";
        StringBuilder s = new StringBuilder(); int[] beside = {0, -1, 1, -PAD, PAD, -PAD * PAD, PAD * PAD}; String[] names = {"", "west", "east", "under", "over", "north", "south"};
        s.append(String.format(java.util.Locale.ROOT, "cell %s of %.1f m:", cell(b, at, x, z), MatterGrid.ACROSS[b.level]));
        for (int k = 0; k < 7; k++) { int c = at + beside[k], o = 20 * n + 4 * c; s.append(String.format(java.util.Locale.ROOT, "%s air %.0f %.0f %.0f, pressure %.0f, heat %.1f m/s2, gas %.1f 1/s, open %d %d %d of %d;", k == 0 ? "" : " " + names[k], half(d, 8 * c), half(d, 8 * c + 2), half(d, 8 * c + 4), d.getFloat(16 * n + 4 * c), half(d, 8 * (n + c) + 6), half(d, 8 * c + 6), d.get(o) & 255, d.get(o + 1) & 255, d.get(o + 2) & 255, d.get(o + 3) & 255)); }
        if (hot >= 0) s.append(String.format(java.util.Locale.ROOT, " the hottest of its brick %s: %.1f m/s2", cell(b, hot, x, z), heat)); return s.toString();
    }

    private static float half(ByteBuffer d, int at) { return Float.float16ToFloat(d.getShort(at)); }

    private static String cell(Brick b, int at, double x, double z) { double h = MatterGrid.ACROSS[b.level]; return String.format(java.util.Locale.ROOT, "%.1f %.1f %.1f", (b.x * 16 + at % PAD - .5) * h + x, (b.y * 16 + at / PAD % PAD - .5) * MatterGrid.UP[b.level], (b.z * 16 + at / (PAD * PAD) - .5) * h + z); }

    /** The fastest cell at once. */
    private String now(double x, double z) { boolean waits = wait; wait = true; if (asks != null) named(x, z); name(); String s = named(x, z); wait = waits; return s == null ? "" : s; }

    private static double[] middle(Brick b) { double h = 16 * MatterGrid.ACROSS[b.level]; return new double[] {(b.x + .5) * h, (b.y + .5) * 16 * MatterGrid.UP[b.level], (b.z + .5) * h}; }

    private static String place(Brick b, double x, double z) {
        if (b == null) return "none"; double[] at = middle(b);
        return String.format(java.util.Locale.ROOT, "cells of %.1f m round %.0f %.0f %.0f", MatterGrid.ACROSS[b.level], at[0] + x, at[1], at[2] + z);
    }

    /** The bodies, where there is anything to carry, and the matter's first way with the flow that has no divergence left. */
    private void matter(float dt) {
        MatterCalls.mark(null); shifts.pass(dt); boolean drawn = bodies.before(time, dt); MatterCalls.mark("bodies");
        if (drawn) { frame(dt); buffers(); MatterGl.read(1, a); aprons(u, LAST); }          // both sides of a brick's edge must know the same speed
        rouse(dt); watch("still", m, n); transport(0);
    }

    /** Bricks whose blocks changed since the last step. */
    private final List<Brick> changed = new ArrayList<>();

    /** For the rehearsal, whose blocks never change: takes the bricks as changed. */
    void change() { for (Brick b : grid.at) if (b != null && b.opened) changed.add(b); }

    /** Blocks that came to stand in matter push it out, and air stands still where a face was shut. */
    private void fill() {
        if (changed.isEmpty()) return;
        // the changed bricks first, then those beside them, which take what comes over the edge
        changed.removeIf(b -> grid.at[b.slot] != b); int own = (int) changed.stream().distinct().count(); int[] list = grid.round(changed).stream().mapToInt(b -> b.slot).toArray(); changed.clear(); if (own == 0) return;
        send(spare, list, list.length); buffers(); GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 1, spare); filled.use(); filled.i("TICK", steps); filled.i("OFS", 0); MatterGl.read(1, a); MatterGl.read(2, phi);
        MatterGl.write(0, m, MatterGl.RGBA16F); MatterGl.write(1, n, MatterGl.RGBA16F); MatterGl.write(2, phi, MatterGl.RGBA16F); MatterGl.write(3, u, MatterGl.RGBA16F);
        GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 3, lifted);
        for (int w = 0; w < 3; w++) { filled.i("WHAT", w); MatterGl.run(w == 0 ? own * 8 : w == 1 ? list.length * 8 : own * 27, 1, 1); MatterGl.barrier(); }
        GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 3, sums);
        GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 1, lists); MatterGl.mark("filled");
    }

    /** The bricks that go give their parents all they hold, the finest first: a parent that goes too gives it on. */
    private void leave() {
        if (grid.gone.isEmpty()) return;
        int[] list = new int[grid.slots]; buffers(); GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 1, spare); filled.use(); filled.i("TICK", steps); filled.i("OFS", 0); filled.i("WHAT", 3); MatterGl.write(0, m, MatterGl.RGBA16F); MatterGl.write(1, n, MatterGl.RGBA16F); MatterGl.write(2, phi, MatterGl.RGBA16F);      // not written here, but the program declares it: no other's picture stands there
        for (int l = 0; l < grid.deep - 1; l++) {
            int k = 0; for (Brick b : grid.gone) if (b.level == l) { list[k++] = b.slot; Brick p = b.parent; if (grid.at[p.slot] == p && p.clear != Float.NEGATIVE_INFINITY) changed.add(p); }     // it may know the place as filled
            if (k == 0) continue;
            MatterStream.after(); send(spare, list, k); MatterGl.run(k * 2, 1, 1); MatterGl.barrier(); org.lwjgl.opengl.GL42C.glMemoryBarrier(GL43C.GL_SHADER_STORAGE_BARRIER_BIT);
        }
        GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 1, lists); MatterGl.mark("filled");
    }

    /**
     * One axis of the three. What is seen stays in {@link #m} and {@link #n} until the step's matter is whole: the passes go through the other copy and
     * two volumes that only the velocity needs.
     */
    private void transport(int k) {
        int[] axes = steps % 2 == 0 ? new int[]{0, 2, 1} : new int[]{2, 0, 1}, done = new int[3]; for (int i = 0; i < k; i++) done[axes[i]] = 1;
        float since = shifts.of(axes[k]); MatterGl.Program advM = now(since > 0 ? slowM : this.advM); advM.use(); advM.f4("LAW", law.fall, law.stable, law.cooling, law.drop);
        if (since > 0) {
            advM.f("LONG", since); advM.f4("FINES", (float) Leaving.FALL, (float) Leaving.FINEST, (float) Leaving.DENSE, (float) Leaving.POWER); advM.f3("LAID", (float) Leaving.DUST_LAID, (float) Leaving.SOOT_LAID, (float) Leaving.PASSES);
            float[] mix = new float[MatterGrid.LEVELS]; double spread = Gusts.spread(law.windX, law.windZ); for (int l = 0; l < mix.length; l++) mix[l] = (float) gusts.mixes(MatterGrid.ACROSS[l], spread); GL20C.glUniform1fv(advM.at("MIX"), mix);
        }
        GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 3, lifted);
        int[] matter = {m, m1, u1, m1}, more = {n, n1, phi, n1};
        MatterGl.read(0, u); MatterGl.read(2, matter[k]); MatterGl.write(0, matter[k + 1], MatterGl.RGBA16F); MatterGl.read(3, more[k]); MatterGl.write(1, more[k + 1], MatterGl.RGBA16F);
        advM.i("AX", axes[k]); advM.i("SEED", steps * 3 + k); advM.i3("DONE", done[0], done[1], done[2]); advM.i("WIPE", k == 1 ? 1 : 0);
        // the finest level first: the coarser one takes what crosses its edge
        for (int l = 0; l < grid.deep; l++) if (count[l] > 0) { advM.i("OFS", offset[l]); MatterGl.run(count[l] * 16, 1, 1); MatterGl.barrier(); org.lwjgl.opengl.GL42C.glMemoryBarrier(GL43C.GL_SHADER_STORAGE_BARRIER_BIT); }
        MatterGl.mark("adv_m");
        // only the widest bricks have an outer border
        stray.use(); stray.i("AX", axes[k]); stray.i("SEED", steps * 3 + k);
        for (int l = 0; l < grid.deep; l++) if (count[l] > 0 && grid.levels.get(l).stream().anyMatch(b -> b.parent == null)) { stray.i("OFS", offset[l]); MatterGl.run(count[l], 1, 1); }
        MatterGl.barrier(); org.lwjgl.opengl.GL42C.glMemoryBarrier(GL43C.GL_SHADER_STORAGE_BARRIER_BIT); MatterGl.mark("stray");
        watch("xyz".substring(axes[k], axes[k] + 1), matter[k + 1], more[k + 1]);
        if (k == 2 && bodies.on()) { bodies.out(m1, n1, u1); watch("out", m1, n1); }
    }

    /** Heights over the land it lies on ({@code land.glsl}) between which the dust of a front {@code crest} m high ends. */
    static float[] ceiling(float crest) {
        return new float[]{crest, 1.45f * crest};
    }

    /** The ground of the front {@link #roll} told of last. */
    int landOf() { return waves.landOf(); }
    float[] landAt(double at) { return waves.landAt(at, eyeX, eyeZ); }
    /** {@link Waves#level} now. */
    double level(float x, float z) { return waves.level(time, x, z); }
    float tops(double at) { return waves.tops(at, eyeX, eyeZ); }
    /** How far this eye is over thin dust, 0 to 1 ({@link Waves#over}). */
    float over() { return waves.over(eyeX, eyeY, eyeZ); }
    float @org.jetbrains.annotations.Nullable [] roll(double at) { return waves.roll(at, blocks, eyeX, eyeY, eyeZ); }
    /** {@link Waves#sprays} of the front that {@link #roll} told of last. */
    float[] sprays(float out) { return waves.sprays(out); }

    /** What the causes give, and the coarser levels' share of it all. */
    private void give(float dt) {
        MatterGl.write(0, m1, MatterGl.RGBA16F); MatterGl.write(1, n1, MatterGl.RGBA16F);
        if (touch.groups() > 0) {
            GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 3, sums); GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, sums);
            GL43C.glClearBufferData(GL43C.GL_SHADER_STORAGE_BUFFER, GL30C.GL_R32UI, GL30C.GL_RED_INTEGER, GL11C.GL_UNSIGNED_INT, (ByteBuffer) null);
            // the fluxes at the edges have been read: their place holds the sources' sight until the push
            if (touch.sight() > edged) { edged = touch.sight(); MatterGl.buffer(edges, GL43C.GL_SHADER_STORAGE_BUFFER, edged, GL15C.GL_DYNAMIC_COPY); GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 4, edges); }
            touched(weigh); org.lwjgl.opengl.GL42C.glMemoryBarrier(GL43C.GL_SHADER_STORAGE_BARRIER_BIT);
            GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 7, lifted); touched(srcM);
        }
        watch("sources", m1, n1);
        if (waves.running()) { wave.use(); waves.use(wave, time, time + dt); GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 3, lifted); over(wave, 8); GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 3, sums); }
        watch("waves", m1, n1); MatterGl.read(3, n1); MatterGl.write(1, n1, MatterGl.RGBA16F); average(m1, 0); aprons(m1, 0); watch("average", m1, n1);
    }

    /** From here on the step's matter is the one seen. */
    private void show() { int t = m; m = m1; m1 = t; t = n; n = n1; n1 = t; }

    /** A group for each eighth of a brick the step's sources reach. */
    private void touched(MatterGl.Program q) { q.use(); MatterGl.run(touch.groups(), 1, 1); MatterGl.barrier(); MatterGl.mark(q.name); }

    /** Finds where this step has anything to carry, and empties what fell asleep. */
    private void rouse(float dt) {
        int bar = GL43C.GL_SHADER_STORAGE_BARRIER_BIT; wake.use(); waves.use(wake, time, time + dt); wake.i("OFS", 0);
        wake.i("WHAT", 0); wake.i("TOUCHED", touch.marks()); if (touch.marks() > 0) { MatterGl.run((touch.marks() + 63) / 64, 1, 1); org.lwjgl.opengl.GL42C.glMemoryBarrier(bar); }
        for (int w = 1; w < 3; w++) { wake.i("WHAT", w); MatterGl.run(total, 1, 1); org.lwjgl.opengl.GL42C.glMemoryBarrier(bar); }
        GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 3, lifted); still.use(); MatterGl.write(0, m, MatterGl.RGBA16F); MatterGl.write(1, m1, MatterGl.RGBA16F); MatterGl.write(2, n, MatterGl.RGBA16F); MatterGl.write(3, n1, MatterGl.RGBA16F); over(still, 8);
        MatterGl.mark("wake");
    }

    private void velocity(float next) {
        MatterGl.Program advU = now(this.advU), force = now(this.force); advU.use(); MatterGl.read(0, u); advU.i("MODE", 0); MatterGl.write(0, phi, MatterGl.RGBA16F); ends(advU, total * 2); over(advU, 8);
        aprons(phi, 1);
        advU.use(); MatterGl.read(0, u); MatterGl.read(2, phi); advU.i("MODE", 1); MatterGl.write(0, u1, MatterGl.RGBA16F); ends(advU, total * 2); over(advU, 8);
        if (law.confinement > 0) { aprons(u1, 1); curl.use(); MatterGl.read(0, u1); MatterGl.write(0, phi, MatterGl.RGBA16F); over(curl, 8); aprons(phi, 0); }
        force.use(); force.f("LOAD", (float) (law.load * (thrown > 0 ? heavy / thrown : 1))); force.f4("FORCE", law.confinement, law.dustWeight, law.calmClean, law.calmMatter); force.f("MIXES", law.stirred); force.f("ROLLS", law.rolls); lobes(force); int there = eddies.give(stream, wait) ? 1 : 0; force.f4("SWIRLS", there * of(swirls, 0), there * of(swirls, 1), there * of(swirls, 2), there * of(swirls, 3)); force.f4("RISEN", of(risen, 0), of(risen, 1), of(risen, 2), of(risen, 3)); MatterGl.read(5, eddies.volume());
        MatterGl.read(0, u1); MatterGl.read(2, m); MatterGl.read(3, phi); MatterGl.read(4, n); MatterGl.write(0, u, MatterGl.RGBA16F); ends(force, total * 2); over(force, 8); if (mixed != law.stirred) { mixed = law.stirred; MatterGl.Program apron = now(this.apron); apron.use(); wind(apron); }
        if (touch.groups() > 0) { GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 3, sums); push.use(); ends(push, touch.groups()); touched(push); }
        if (waves.throwing(time)) { hurl.use(); waves.use(hurl, time, time + next); MatterGl.write(0, u, MatterGl.RGBA16F); MatterGl.read(0, u1); MatterGl.read(1, a); MatterGl.read(2, m); ends(hurl, total * 2); over(hurl, 8); }
        bodies.after(time, next); airs(next);
        average(u, 1); aprons(u, 3);      // the pressure asks the bricks beside themselves
    }

    /** Air beside slow bodies may be this fast, m/s: gas set free there is. */
    private static final double CALM = 120;

    /** Coarse to fine: each level starts from the pressure of the one above and only has to find its own detail. */
    private void pressure() {
        MatterGl.Program parted = now(this.parted), project = now(this.project), apron = now(this.apron);
        if (bodies.on()) { limit = (float) (CALM + 4 * bodies.fastest + 2 * Math.min(free, 400)); project.use(); project.f("LIMIT", limit); apron.use(); apron.f("LIMIT", limit); }
        for (int l = grid.deep - 1; l >= 0; l--) {
            if (count[l] == 0) continue;
            boolean root = l == grid.deep - 1;
            pInit.use(); pInit.i("OFS", offset[l]); pInit.i("DETAIL", 1); MatterGl.read(0, p); MatterGl.write(0, p, MatterGl.R32F);
            MatterGl.run(count[l] * 27, 1, 1); MatterGl.barrier(); MatterGl.mark("p_init");
            parted.use(); parted.i("OFS", offset[l]); MatterGl.read(0, u); MatterGl.read(2, p); MatterGl.write(0, phi, GL30C.GL_RG32F); MatterGl.run(count[l] * 8, 1, 1); MatterGl.barrier(); MatterGl.mark("parted");
            smooth.use(); smooth.i("OFS", offset[l]); MatterGl.read(0, p); MatterGl.write(0, p, MatterGl.R32F); MatterGl.write(1, phi, GL30C.GL_RG32F);
            int n = root ? 12 : law.sweeps;
            for (int k = 0; k < 2 * n; k++) {
                smooth.i("COL", k & 1); smooth.f("OM", k < 2 || k >= 2 * n - 2 ? 1 : law.over);
                MatterGl.run(count[l] * 8, 1, 1); MatterGl.barrier();
            }
            MatterGl.mark("smooth"); project.use(); project.i("OFS", offset[l]); MatterGl.read(2, p); MatterGl.write(0, u, MatterGl.RGBA16F);
            MatterGl.run(count[l] * 8, 1, 1); MatterGl.barrier();
            MatterGl.mark("project"); apron.use(); apron.i("OFS", offset[l]); apron.i("WHAT", 2); MatterGl.read(0, u); MatterGl.read(2, p); MatterGl.write(0, u, MatterGl.RGBA16F);
            MatterGl.run(count[l] * 31, 1, 1); MatterGl.barrier(); MatterGl.mark("p_apron");
        }
        pInit.use(); pInit.i("DETAIL", 0); MatterGl.read(0, p); MatterGl.write(0, p, MatterGl.R32F);
        for (int l = 0; l < grid.deep; l++) if (count[l] > 0) { pInit.i("OFS", offset[l]); MatterGl.run(count[l] * 27, 1, 1); MatterGl.barrier(); }
        MatterGl.mark("p_init");
    }

    /** The same for the faces past the high sides of the bricks where their level ends ({@code cells.glsl}); beside the cells of the pass, for neither reads what the other writes. */
    private void ends(MatterGl.Program q, int groups) { q.i("OFS", 0); q.i("ENDS", 1); MatterGl.run(groups, 1, 1); q.i("ENDS", 0); }

    void over(MatterGl.Program q, int groups) {
        q.i("OFS", 0); MatterGl.run(total * groups, 1, 1); MatterGl.barrier(); MatterGl.mark(q.name); }

    private void average(int t, int what) {
        MatterGl.Program restrict = now(this.restrict); restrict.use(); restrict.i("WHAT", what); MatterGl.read(0, t); MatterGl.write(0, t, MatterGl.RGBA16F);
        for (int l = 1; l < grid.deep; l++) {
            if (count[l] == 0) continue; restrict.i("OFS", offset[l]);
            if (what == 1) { restrict.i("ENDS", 1); MatterGl.run(count[l] * 2, 1, 1); restrict.i("ENDS", 0); }
            MatterGl.run(count[l] * 8, 1, 1); MatterGl.barrier();
        }
        MatterGl.mark("average");
    }

    /** The velocity after the pressure's last average: the finest cells are no average, so their aprons changed only where their level ends. */
    private static final int LAST = 4;

    private void aprons(int t, int what) {
        MatterGl.Program apron = now(this.apron); apron.use(); apron.i("WHAT", what == LAST ? 1 : what); MatterGl.read(0, t); MatterGl.write(0, t, MatterGl.RGBA16F);
        for (int l = grid.deep - 1; l >= 0; l--) if (count[l] > 0) { if (l == 0 && what == LAST) apron.i("WHAT", 3); apron.i("OFS", offset[l]); MatterGl.run(count[l] * 31, 1, 1); MatterGl.barrier(); }
        MatterGl.mark("apron");
    }

    private void frame(float dt) { for (MatterGl.Program q : all) air(q, dt); aired = false; airs(dt); }

    /** The programs with bodies know the air of this step. */
    private boolean aired;
    /** They must before one runs: the first body may come in the middle of a step. */
    private void airs(float dt) { if (aired || !bodies.on() && !bodies.any()) return; aired = true; for (MatterGl.Program q : among.values()) air(q, dt); }

    void air(MatterGl.Program q, float dt) { q.use(); q.f("DT", dt); wind(q); }

    /** {@link Law#stirred} that the air in the bricks has: the forces bring it to the new one, cells born before them in a step begin with the old. */
    private float mixed;

    private void wind(MatterGl.Program q) { if (steps == 0) mixed = law.stirred; q.f4("WIND", law.windX, law.ground, law.windZ, law.windHeight); q.f("STIRRED", mixed); q.i("TICK", steps); gusts.give(q, law.windX, law.windZ); }

    private void upload(List<Release> now, float dt) {
        int n = Math.min(now.size(), MOST);
        ByteBuffer b = BufferUtils.createByteBuffer(16 + n * Release.BYTES);       // read again below, so not in the card's sight yet
        b.putInt(n).putInt(0).putInt(0).putInt(0);
        float[] born = new float[n]; for (int i = 0; i < n; i++) now.get(i).write(b, born[i] = MatterGrid.ACROSS[levelFor(now.get(i))]);
        b.flip(); touch.sort(grid, now, born, n, bodies.top(time, dt), stream); for (int i = 0; i < n; i++) b.putFloat(16 + i * Release.BYTES + Release.CLEAR, touch.clear(i)); GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 6, touch.buffer());
        stream.room(b.remaining()).put(0, b, 0, b.remaining()); stream.to(sources, 0, 0, b.remaining());
    }

    /** Brings the GPU's records, pages and lists up to the grid and fills the bricks made since the last step. */
    private void settle() {
        roofs(); if (!grid.changed) { drawn(); return; }
        turned = true; leave(); MatterStream.after(); int many = 0, words = MatterGrid.WORDS * 4; for (int s = 0; s < grid.slots; s++) if (grid.dirty[s] && grid.at[s] != null) many++;
        ByteBuffer b = stream.room(Math.max(many, 1) * words); IntBuffer records = b.asIntBuffer(); int at = 0;
        for (int s = 0; s < grid.slots; s++) {
            if (!grid.dirty[s] || grid.at[s] == null) continue;
            grid.at[s].write(record, 0, s % ax * PAD, s / ax % ay * PAD, s / (ax * ay) * PAD);
            records.put(record);
        }
        // slots side by side go at once
        for (int s = 0, run = 0; s <= grid.slots; s++) {
            if (s < grid.slots && grid.dirty[s] && grid.at[s] != null) { run++; continue; }
            if (run > 0) { stream.to(bricks, (long) (s - run) * words, at, run * words); at += run * words; run = 0; }
        }
        MatterCalls.mark("records"); total = 0;
        int[] list = new int[grid.slots];
        for (int l = 0; l < grid.deep; l++) { offset[l] = total; count[l] = grid.levels.get(l).size(); for (Brick k : grid.levels.get(l)) list[total++] = k.slot; }
        send(lists, list, total);
        int seen = 0, old = pagesUsed; int[] was = pagesAt, now = new int[grid.slots]; short[] slot = new short[grid.slots];
        for (int l = 0; l < grid.deep; l++) {
            low[3 * l] = floor(eyeX / (MatterGrid.ACROSS[l] * 16)) - PAGE_X / 2; low[3 * l + 1] = floor(eyeY / (MatterGrid.UP[l] * 16)) - PAGE_Y / 2; low[3 * l + 2] = floor(eyeZ / (MatterGrid.ACROSS[l] * 16)) - PAGE_Z / 2;
            for (Brick k : grid.levels.get(l)) {
                int x = k.x - low[3 * l], y = k.y - low[3 * l + 1], z = k.z - low[3 * l + 2];
                if (x < 0 || y < 0 || z < 0 || x >= PAGE_X || y >= PAGE_Y || z >= PAGE_Z) continue;
                now[seen] = k.x & 63 | (k.y & 31) << 6 | ((k.z & 63) + 64 * l) << 11; slot[seen++] = (short) (k.slot + 1);
            }
        }
        // only what changed: pages no brick holds any more, then new holders
        for (int i = 0; i < seen; i++) pageNew[now[i]] = slot[i];
        int[] turned = new int[old + seen]; int n1 = 0;
        for (int i = 0; i < old; i++) if (pageNew[was[i]] == 0) { turned[n1++] = was[i]; pageOld[was[i]] = 0; }
        for (int i = 0; i < seen; i++) { if (pageOld[now[i]] != slot[i]) { turned[n1++] = now[i]; pageOld[now[i]] = slot[i]; } pageNew[now[i]] = 0; }
        pages(turned, n1); drawn();
        pagesAt = now; pagesUsed = seen; MatterCalls.mark("pages");
        // from here on the card shows these bricks
        for (int i = 0; i < shown.length; i++) shown[i] = grid.at[i] != null && grid.at[i].cells == null;
        for (Brick k : grid.fresh) {
            if (!k.opened) { shown[k.slot] = false; open(k); shown[k.slot] = true; }
            if (k.cells != null) { cells(k, k.cells); spares.add(k.cells); k.cells = null; shown[k.slot] = true; }
        }
        MatterCalls.mark("send");
        GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 0, bricks); GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 1, spare);
        MatterGl.mark("(cpu)");
        birth.use(); wind(birth); birth.i("OFS", 0);
        MatterGl.read(1, a);
        for (int l = grid.deep - 1; l >= 0; l--) {
            int n = 0;
            for (Brick k : grid.fresh) if (k.level == l) list[n++] = k.slot;
            if (n == 0) continue;
            send(spare, list, n);
            birth.use(); MatterGl.read(0, u); MatterGl.read(2, m); MatterGl.write(0, m, MatterGl.RGBA16F); MatterGl.write(1, u, MatterGl.RGBA16F); MatterGl.write(2, p, MatterGl.R32F); MatterGl.read(3, this.n); MatterGl.write(3, this.n, MatterGl.RGBA16F);
            birth.i("SEAM", 0); MatterGl.run(n * 27, 1, 1); MatterGl.barrier(); birth.i("SEAM", 1); MatterGl.run(n * 27, 1, 1); MatterGl.barrier(); seams(l); send(spare, list, n);
            picture.born(n); picture.halves(n);
            stream.room(32).asIntBuffer().put(ALL); MatterStream.after(); for (int i = 0; i < n; i++) stream.to(live, list[i] * 32L, 0, 32);
        }
        picture.made(grid.fresh);
        for (Brick k : grid.fresh) if (k.clear != Float.NEGATIVE_INFINITY) changed.add(k);      // matter of a parent cell whose place they know as filled goes to the open air beside
        buffers(); if (!grid.fresh.isEmpty()) picture.raised(); MatterGl.mark("birth");
        grid.settle();
    }

    /** New bricks and those beside them know the same speeds before anything moves with them. */
    private void seams(int l) {
        java.util.Set<Brick> near = new java.util.LinkedHashSet<>(); for (Brick b : grid.fresh) if (b.level == l) for (int i = 0; i < 27; i++) { Brick k = grid.get(l, b.x + i % 3 - 1, b.y + i / 3 % 3 - 1, b.z + i / 9 - 1); if (k != null) near.add(k); }
        int[] list = near.stream().mapToInt(b -> b.slot).toArray(); send(spare, list, list.length); if (bodies.on()) bodies.bind();
        MatterGl.Program apron = now(this.apron); apron.use(); wind(apron); apron.i("WHAT", 1); apron.i("OFS", 0); MatterGl.read(0, u); MatterGl.write(0, u, MatterGl.RGBA16F); MatterGl.run(list.length * 31, 1, 1); MatterGl.barrier();
    }

    /** Slots whose brick the card shows now. Into those a new brick's cells are sent only as its step takes over: {@link Brick#cells} holds them until then. */
    private final boolean[] shown;
    private final java.util.ArrayDeque<ByteBuffer> spares = new java.util.ArrayDeque<>();

    /** Reads what the blocks of a brick let through. */
    void open(Brick b) {
        boolean first = !b.opened; b.opened = true;
        open.clear(); boolean known = blocks.fill(b.level, b.x, b.y, b.z, open); open.clear(); MatterCalls.mark(known ? "known" : "estimate");
        boolean walls = walls(open), under = under(open); MatterGrid.read(b, known, open); b.clear = clear(b, open); b.shut = shut(b, open); if (b.level < MatterGrid.SHALLOW / 2) b.air(open); open.clear(); MatterCalls.mark("scan");       // no room has wider cells
        if (first && shown[b.slot]) { ByteBuffer c = spares.poll(); if (c == null) c = BufferUtils.createByteBuffer(open.capacity()); b.cells = c.put(0, open, 0, open.capacity()); }
        else cells(b, open);
        bodies.opened(b); roofs |= b.lids(open) | under != b.under; b.under = under; if (walls == b.walls) return;
        b.walls = walls; if (!first) flags(b);       // else its record is still to be sent
    }

    /** What is over the air of some brick is not known yet: blocks were read since {@link #roofs()}. */
    private boolean roofs; private int roofPass;
    /** Which bricks have air under a roof, in whatever brick that is. */
    private void roofs() {
        if (!roofs && !grid.changed) return; roofs = false; roofPass++;
        for (Brick b : grid.at) if (b != null) { boolean now = b.covered(roofPass); if (now == b.roofed) continue; b.roofed = now; if (b.known && !(grid.changed && grid.dirty[b.slot])) flags(b); }
        MatterCalls.mark("roofs");
    }

    private void cells(Brick b, ByteBuffer of) {
        sent.add(b); stream.room(of.capacity()).put(0, of, 0, of.capacity()); GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, a);
        stream.image(GL12C.GL_TEXTURE_3D, 0, b.slot % ax * PAD, b.slot / ax % ay * PAD, b.slot / (ax * ay) * PAD, PAD, PAD, PAD, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE); MatterCalls.mark("send");
    }

    private double looksAt;
    private void thin(Brick b, int to) { if (b.thin != to && (Math.abs(b.thin - to) > 1 || to == 0 || to == Leaving.STEPS)) { b.thin = to; if (b.known) word(b, Brick.THIN, to); } }

    private void flags(Brick b) { word(b, 7, b.flags()); }

    /** One word of a brick's record ({@link Brick#write}); a brick not on the card yet sends all of it soon. */
    private void word(Brick b, int at, int is) { stream.room(4).putInt(0, is); stream.to(bricks, ((long) b.slot * MatterGrid.WORDS + at) * 4, 0, 4); }

    /** A body is drawn into the brick, or none any more. */
    void flag(Brick b, boolean body) { if (body == b.body) return; b.body = body; flags(b); }

    /** {@link Brick#clear} of a brick with these cells. */
    static float clear(Brick b, ByteBuffer open) {
        for (int y = PAD - 1; y >= 0; y--) for (int z = 0; z < PAD; z++) for (int x = 0; x < PAD; x++)
            if (open.getInt(4 * (x + PAD * (y + PAD * z))) != -1) return (b.y * 16 + y) * MatterGrid.UP[b.level];
        return Float.NEGATIVE_INFINITY;
    }

    /** {@link Brick#shut} of a brick with these cells: a cell's own low face lies at its foot, those at its sides reach to its top. */
    static float shut(Brick b, ByteBuffer open) {
        for (int y = PAD - 1; y >= 0; y--) {
            boolean low = false;
            for (int z = 0; z < PAD; z++) for (int x = 0; x < PAD; x++) {
                int v = 4 * (x + PAD * (y + PAD * z)); if (open.getInt(v) == -1) continue;
                if (open.get(v) == 0 || open.get(v + 2) == 0) return (b.y * 16 + y) * MatterGrid.UP[b.level];
                low |= open.get(v + 1) == 0;
            }
            if (low) return (b.y * 16 + y - 1) * MatterGrid.UP[b.level];
        }
        return Float.NEGATIVE_INFINITY;
    }

    /**
     * Whether matter beside a shut face may not be mixed with what is behind it: a shut face with air on both sides, or air that is a room apart.
     * Bare ground and thick walls hold nothing, so the picture need not ask about them.
     */
    static boolean walls(ByteBuffer open) {
        for (int z = 0; z < PAD; z++) for (int y = 0; y < PAD; y++) for (int x = 0; x < PAD; x++) {
            int at = 4 * (x + PAD * (y + PAD * z)), v = open.getInt(at); if (v == -1) continue;
            int air = open.get(at + 3) & 255; if (air == 0) continue;
            if ((air & 1) == 0) return true;
            if (x > 0 && open.get(at) == 0 && open.get(at - 1) != 0 || y > 0 && open.get(at + 1) == 0 && open.get(at - 4 * PAD + 3) != 0 || z > 0 && open.get(at + 2) == 0 && open.get(at - 4 * PAD * PAD + 3) != 0) return true;
        }
        return false;
    }

    /** Whether a shut face lies over some air ({@link Brick#under}). */
    static boolean under(ByteBuffer open) {
        for (int z = 0; z < PAD; z++) for (int y = 0; y < PAD - 1; y++) for (int x = 0; x < PAD; x++) { int at = 4 * (x + PAD * (y + PAD * z)); if (open.get(at + 3) != 0 && open.get(at + 4 * PAD + 1) == 0) return true; }
        return false;
    }

    /** The lab's saved bricks; their content is loaded by the caller. */
    void restore(List<Brick> all) { end = time; for (Brick b : all) b.thin = -1;       // the card's record has the pace of then: it is told anew
       
        picture.anew(); grid.restore(all); vast = began = grid.deep > MatterGrid.SHALLOW; constants(); drawn(); total = 0; int[] on = new int[8 * grid.slots]; for (Brick b : all) { System.arraycopy(ALL, 0, on, 8 * b.slot, 8); on[8 * b.slot + 2] = 1; }       // their air is as it was saved, seldom torn
        send(live, on, on.length);
        for (int l = 0; l < grid.deep; l++) { offset[l] = total; count[l] = grid.levels.get(l).size(); total += count[l]; }
        pagesAt = new int[grid.slots]; pagesUsed = 0; java.util.Arrays.fill(pageOld, (short) 0);
        for (Brick b : all) {
            int l = b.level, x = b.x - low[3 * l], y = b.y - low[3 * l + 1], z = b.z - low[3 * l + 2];
            if (x < 0 || y < 0 || z < 0 || x >= PAGE_X || y >= PAGE_Y || z >= PAGE_Z) continue;
            int at = b.x & 63 | (b.y & 31) << 6 | ((b.z & 63) + 64 * l) << 11; pagesAt[pagesUsed++] = at; pageOld[at] = (short) (b.slot + 1);
        }
    }

    private int[] pagesAt = {};
    private int pagesUsed;
    private final short[] pageOld = new short[PAGE_X * PAGE_Y * PAGE_Z * MatterGrid.LEVELS], pageNew = new short[pageOld.length];

    /** The first {@code n} of these pages as {@link #pageOld} has them. */
    private void pages(int[] at, int n) {
        if (n == 0) return;
        ByteBuffer b = stream.room(2 * n); for (int i = 0; i < n; i++) b.putShort(pageOld[at[i]]);
        GL11C.glPixelStorei(GL11C.GL_UNPACK_ALIGNMENT, 1); GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, page);
        for (int i = 0; i < n; i++) stream.image(GL12C.GL_TEXTURE_3D, 2 * i, at[i] & 63, at[i] >> 6 & 31, at[i] >> 11, 1, 1, 1, GL30C.GL_RED_INTEGER, GL11C.GL_UNSIGNED_SHORT);
    }

    private void send(int buffer, int[] data, int n) { if (n == 0) return; stream.room(4 * n).asIntBuffer().put(data, 0, n); stream.to(buffer, 0, 0, 4 * n); }

    /** Answers on their way together, at most. */
    private static final int ASKED = 5;

    /** Makes one piece more of the memory its first steps will use; false: there are more to make. */
    boolean stock() { return stream.stock(answer.capacity(), ASKED, MatterStream.READY); }

    /** Asks the GPU for the facts the allocator needs; the answer is taken when it is ready, never waited for. */
    private void measure(float next) {
        // the step after needs what the pass finds even when nobody waits for its answer
        boolean ask = readings.size() < ASKED; GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, found);
        GL43C.glClearBufferData(GL43C.GL_SHADER_STORAGE_BUFFER, GL30C.GL_R32UI, GL30C.GL_RED_INTEGER, GL11C.GL_UNSIGNED_INT, (ByteBuffer) null);
        GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 3, found);
        MatterGl.Program stats = now(this.stats); stats.use(); stats.f("NEXT", next); if (bodies.on()) stats.f("LIMIT", limit); stats.f("FALL", law.drop); stats.f4("EPS", law.faint, law.tepid, 2, 0); MatterGl.read(0, u); MatterGl.read(2, m); MatterGl.read(4, n); over(stats, 8);
        // eight steps' rays at once, shared by all eyes: a card goes through them side by side, in about the time of one step's
        float since = shifts.of(Shifts.RAYS); if (since > 0 && !ask) shifts.later(Shifts.RAYS); boolean looks = since > 0 && ask; others.removeIf(o -> time - o[3] > KEEPS || o[3] > time);
        if (looks) {
            sheer.use(); sheer.f2("AIRS", air[0], air[1]); sheer.i("STAT", STAT); sheer.f("REACH", reach()); GL20C.glUniform3iv(sheer.at("PLO"), low); MatterGl.read(2, m); MatterGl.read(3, n); MatterGl.read(4, page); int rays = Math.clamp(Math.round(RAYS * since * 20), RAYS, 8 * RAYS);
            for (int who = 0; who <= others.size(); who++) { float[] eye = who == 0 ? new float[]{eyeX, eyeY, eyeZ} : others.get(who - 1); sheer.f3("EYE", eye[0], eye[1], eye[2]); MatterGl.run(Math.ceilDiv(rays, others.size() + 1), 1, 1); }
            MatterGl.mark("sheer");
        }
        org.lwjgl.opengl.GL42C.glMemoryBarrier(org.lwjgl.opengl.GL42C.GL_BUFFER_UPDATE_BARRIER_BIT | GL43C.GL_SHADER_STORAGE_BARRIER_BIT);
        if (!ask) return;
        GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, lifted); GL15C.glBindBuffer(org.lwjgl.opengl.GL21C.GL_PIXEL_UNPACK_BUFFER, found);
        org.lwjgl.opengl.GL31C.glCopyBufferSubData(GL43C.GL_SHADER_STORAGE_BUFFER, org.lwjgl.opengl.GL21C.GL_PIXEL_UNPACK_BUFFER, 0, grid.slots * STAT * 4L, ACCOUNT); GL15C.glBindBuffer(org.lwjgl.opengl.GL21C.GL_PIXEL_UNPACK_BUFFER, 0);
        readings.add(new Reading(stream.ask(found, answer.capacity()), grid.at.clone(), time, given - waiting(true), dust - waiting(false), grid.leftSoot, grid.leftDust, clouds, looks)); MatterCalls.mark("ask");
    }

    void listen(float dt) {
        while (!readings.isEmpty()) {
            Reading r = readings.getFirst();
            if (!r.answer.ready(wait)) return;
            if (r.cloud != cloud) { cloud = r.cloud; runaway.anew(); }
            readings.removeFirst(); r.answer.take(answer); read = r.asked; givenThen = r.given; dustThen = r.dust; leftThen[0] = r.left; leftThen[1] = r.leftDust; sound = account(r.of);
            act(answer.asIntBuffer(), r.of, r.looks); if (sound) { soundCloud = r.cloud; soundAir = totals[0] + totals[1]; soundGiven = r.given + r.dust; } else if (r.cloud == clouds && !lost) mend(r); grains(r.of);
        }
    }

    /** Whether the reading at hand has an account that can be. */
    private boolean sound = true;

    /** Takes the account out of the reading, unless it cannot be one: its mark is another, or a term is more than all cells there are could ever hold. */
    private boolean account(Brick[] of) {
        int w = grid.slots * STAT * 4; if (!unmarked && (answer.getInt(w + TERMS) != MARK[0] || answer.getInt(w + TERMS + 4) != MARK[1])) return false;
        double room = full(grid.deep - 1); for (Brick b : of) if (b != null) room += full(b.level); for (int i = 0; i < TERMS && !unmarked; i += 8) if (told(w + i) > room) return false;
        raised = told(w); for (int k = 0; k < 2; k++) { settled[k] = told(w + 8 + 24 * k); dispersed[k] = told(w + 16 + 24 * k); strayed[k] = told(w + 24 + 24 * k); gave[k] = base[k] + told(w + 56 + 8 * k); } return true;
    }
    /** What a brick of a level holds with every cell as full as a half float goes (65504 1/m), m². */
    static double full(int level) { return 65504. * 4096 * MatterGrid.ACROSS[level] * MatterGrid.ACROSS[level] * MatterGrid.UP[level]; }

    /**
     * The account came back as none can be: the card's memory was spoilt. A driver may drop what is in it, as NVIDIA's does at some changes of the screen's mode, and tells only a context made to be told (GL_NV_robustness_video_memory_purge), which the game's is not.
     * Where the bricks still hold what they did, a tenth more or less, the account alone begins anew, from that; else the smoke is gone, and all begins anew. Added on to for ever, it stood wrong until the air was clean, and a sky whose smoke had gone stayed empty.
     */
    private void mend(Reading r) {
        double air = totals[0] + totals[1], then = soundAir + r.given + r.dust - soundGiven; int w = grid.slots * STAT * 4; StringBuilder words = new StringBuilder(); for (int i = 0; i < ACCOUNT; i += 4) words.append(' ').append(Integer.toHexString(answer.getInt(w + i)));
        lost = soundCloud != r.cloud || broken > 0 || !(air > .9 * then - Runaway.SOME) || !(air < 1.1 * then + Runaway.SOME || waves.running());
        GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, lifted); int size = GL15C.glGetBufferParameteri(GL43C.GL_SHADER_STORAGE_BUFFER, GL15C.GL_BUFFER_SIZE);
        spoilt = String.format(java.util.Locale.ROOT, "[matter] SPOILT at t=%.2f: the card's memory is not as it was left; %.0f m2 of soot and dust in the air of %.0f, broken cells %d: %s; the account%s in %d of %d bytes", read, air, then, broken, lost ? "all begins anew" : "the account alone begins anew", words, size, ACCOUNT);
        if (lost) return;
        MatterStream.after(); clean(); mark(); clouds++; given += totals[0] - r.given; dust += totals[1] - r.dust; base[0] = given - waiting(true); base[1] = dust - waiting(false); grid.leftSoot = grid.leftDust = 0;
    }

    private double told(int at) { return ((answer.getInt(at + 4) & 0xffffffffL) * 4294967296. + (answer.getInt(at) & 0xffffffffL)) / 8192; }

    /** For checks: all soot, fine, coarse dust (m²), heat (m⁴/s²), mist and thrown grains (m²) in the finest cells there are; reads the whole volumes back. */
    double[] held() { return held(null); }

    /** The same of the cells whose middle lies in a box (low x, y, z, high x, y, z; engine coordinates); then the coarsest level among them, their
     * volume, m³, and by soot and fine dust the sums of height, east, south, distance² across and height². */
    double[] held(double @org.jetbrains.annotations.Nullable [] box) {
        java.nio.FloatBuffer all = org.lwjgl.system.MemoryUtil.memAllocFloat(ax * PAD * ay * PAD * az * PAD * 4);
        double[] sum = new double[15];
        for (int half = 0; half < 2; half++) {
            GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, half == 0 ? m : n); GL11C.glGetTexImage(GL12C.GL_TEXTURE_3D, 0, GL11C.GL_RGBA, GL11C.GL_FLOAT, all);
            for (Brick b : grid.at) {
                if (b == null) continue;
                double v = MatterGrid.ACROSS[b.level] * MatterGrid.ACROSS[b.level] * MatterGrid.UP[b.level];
                int up = b.level == 0 ? 1 : MatterGrid.ratioUp(b.level - 1);
                for (int z = 0; z < 16; z++) for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
                    if (b.child[(x >> 3) + 2 * (y * up >> 4) + 4 * (z >> 3)] != null) continue;
                    if (box != null) {
                        double cx = (b.x * 16 + x + .5) * MatterGrid.ACROSS[b.level], cy = (b.y * 16 + y + .5) * MatterGrid.UP[b.level], cz = (b.z * 16 + z + .5) * MatterGrid.ACROSS[b.level];
                        if (cx < box[0] || cy < box[1] || cz < box[2] || cx > box[3] || cy > box[4] || cz > box[5]) continue;
                    }
                    if (half == 0) { sum[8] = Math.max(sum[8], b.level); sum[9] += v; }
                    int k = 4 * (b.slot % ax * PAD + 1 + x + ax * PAD * (b.slot / ax % ay * PAD + 1 + y + ay * PAD * (b.slot / (ax * ay) * PAD + 1 + z)));
                    for (int i = 0; i < 4; i++) sum[4 * half + i] += all.get(k + i) * v;
                    if (half == 0) {
                        double w = (all.get(k) + all.get(k + 1)) * v, px = (b.x * 16 + x + .5) * MatterGrid.ACROSS[b.level], py = (b.y * 16 + y + .5) * MatterGrid.UP[b.level], pz = (b.z * 16 + z + .5) * MatterGrid.ACROSS[b.level];
                        sum[10] += w * py; sum[11] += w * px; sum[12] += w * pz; sum[13] += w * (px * px + pz * pz); sum[14] += w * py * py;
                    }
                }
            }
        }
        org.lwjgl.system.MemoryUtil.memFree(all);
        return sum;
    }

    /** Checks run without frames in between: wait for each reading. */
    public boolean wait;

    /** One of the look's sums: whole 32s, and 2⁻²⁴ parts of one. */
    static double sum(IntBuffer d, int i) { return (d.get(i) & 0xffffffffL) * 32. + (d.get(i + 1) & 0xffffffffL) / 16777216.; }

    /** Neighbours where matter comes near a side, fewer where a brick has nothing to show. */
    private void act(IntBuffer d, Brick[] of, boolean looks) {
        java.util.Arrays.fill(totals, 0); worstDivergence = 0; topSpeed = 0; crossed = blows = 0; java.util.Arrays.fill(crossing, 0); java.util.Arrays.fill(crossers, 0); swiftest = leakiest = unnumbered = null; race = 0; free = 0; broken = 0; boolean held = false; height = 0; top = -1e9f;
        List<Brick> now = new ArrayList<>();
        // the sums are of all the bricks there were when it was asked: some have given their slot to others since, and what they held went on into their parents
        for (Brick b : of) if (b != null) {
            int i = b.slot * STAT; double cell = MatterGrid.ACROSS[b.level] * MatterGrid.ACROSS[b.level] * MatterGrid.UP[b.level]; height += sum(d, i + 15) * cell;
            for (int k = 0; k < 4; k++) totals[k] += sum(d, i + 7 + 2 * k) * cell;
            b.soot = sum(d, i + 7) * cell; b.dust = sum(d, i + 9) * cell; if (grid.at[b.slot] == b) now.add(b);
        }
        double fades = Math.exp(-Math.max(read - looksAt, 0) / KEEPS); if (looks) looksAt = read;
        now.sort(java.util.Comparator.comparingInt(b -> -b.level));
        List<Brick> gone = new ArrayList<>(), empty = new ArrayList<>(), finer = new ArrayList<>(), even = new ArrayList<>(); Set<Brick> going = new HashSet<>();
        for (Brick b : now) {
            int i = b.slot * STAT;
            float tau = (d.get(i) & 0xffffffffL) / 1e5f, heat = (d.get(i + 1) & 0xffffffffL) / 1e4f, fine = (d.get(i + 3) & 0xffffffffL) / 1e5f;
            int sides = d.get(i + 2); broken += d.get(i + 6); if (d.get(i + 6) != 0) unnumbered = b;
            if (b.kids == 0) {
                double leak = (d.get(i + 4) & 0xffffffffL) / 1e4, speed = (d.get(i + 5) & 0x7fffffff) / 100.;
                if (leak > worstDivergence) { worstDivergence = leak; leakiest = b; }
                if (speed > topSpeed) { topSpeed = speed; swiftest = b; }
                double fast = (d.get(i + 18) & 0xffffffffL) / 100. / Math.max(Math.min(MatterGrid.ACROSS[b.level], MatterGrid.UP[b.level]), FINEST); b.fast = fast; crossed = Math.max(crossed, fast); if (b.roofed) blows = Math.max(blows, fast); crossing[b.level] = Math.max(crossing[b.level], fast); crossers[b.level]++;
                race = Math.max(race, (d.get(i + 17) & 0xffffffffL) / 100.);
                if (!b.body) free = Math.max(free, speed); held |= d.get(i + 5) < 0;
                if (tau > .02) top = Math.max(top, (b.y + 1) * MatterGrid.UP[b.level] * 16);
            }
            b.shades = tau > (b.shades ? 5e-4f : 1e-3f);        // 1 % of the sun through the whole brick
            boolean busy = tau > law.faint || heat > law.tepid;
            // the plainest ray through it of late, and no less than its densest cell; none has met it yet: seen; past where matter is drawn nothing is
            int ray = d.get(i + 19); b.contrast = away(b) > reach() && others.stream().allMatch(o -> away(b, o[0], o[1], o[2]) > reach()) ? 0 : ray == 0 ? b.contrast : Math.max(1 - Math.exp(-((ray & 0xffffffffL) - 1) / 65536.), b.contrast * fades); if (b.kids == 0 && b.contrast > 0) b.contrast = Math.max(b.contrast, 1 - Math.exp(-tau));
            b.empty = tau <= law.faint; if (busy) b.ahead = false;
            b.idle = busy ? Math.min(b.idle + 1, 0) : b.idle + 1;
            whose(b); int want = levelFor(b); b.fine = want > b.level;
            // no detail over the neighbours' mean: the parent says the same
            boolean plain = b.level >= 1 && fine < Math.max(.02f * tau, law.faint) || b.level == 0 && fine < Math.max(.03f * tau, law.faint);
            plain &= !walls(b);
            boolean fed = b.smooth <= -20;        // since the last reading
            // a source holds its bricks for a second after it fed them (smooth < 0); when bricks run short those finer than asked for go at once
            if (want > b.level && b.smooth < 0 && grid.freeSlots() < grid.slots / 4) b.smooth = 0;
            b.smooth = plain || want > b.level ? b.smooth + 1 : Math.min(b.smooth, 0);
            b.sides = busy && want <= b.level && b.smooth < 8 ? sides & 63 : 0;
            if (b.idle > 0) empty.add(b); else if (!fed && b.smooth > 0 && b.level < grid.deep - 1) (want > b.level ? finer : even).add(b);
            if (want > b.level && !fed) going.add(b);
        }
        for (Brick b : now) thin(b, b.idle < 0 ? 0 : Leaving.pace(b.contrast));       // not what a source fed within the last readings
        wide = 0; if (grid.deep == MatterGrid.SHALLOW) for (Brick b : now) if (b.level == grid.deep - 1 && b.kids == 0 && !b.empty) wide++;
        // what matter beside is about to enter stays. Dropped, it was made again at the next step from the coarser cells, over and over, and those that
        // began together did so together: a cloud lost its detail for a step, all at once, every sixth step. Where bricks are short the budget makes the cells coarser,
        // and a brick finer than is asked for there goes and is not asked for again (below)
        going = grid.going(going); yielding = yieldingFar = 0; for (Brick b : going) if (b.far) yieldingFar++; else if (b.aside) yielding++;
        for (Brick b : now) b.claimed = false;
        for (Brick b : now) for (int k = 0; k < 6; k++) if ((b.sides >> k & 1) != 0) { Brick q = b.near[MatterGrid.FACES[k]]; if (q != null && levelFor(q) <= q.level) q.claimed = true; }
        for (Brick b : now) b.kept();
        finer.addAll(even); finer.sort(java.util.Comparator.comparingInt(b -> -b.grain));     // those already seen as their parents first
        empty.addAll(finer); empty.removeIf(b -> b.claimed); grid.spare(empty);
        int patience = grid.freeSlots() < grid.slots / 5 ? 4 : 20;      // readings without detail of its own after which a brick goes
        for (Brick b : now) {
            if (grid.at[b.slot] != b) continue;       // gave way to one before it
            if (b.sides != 0)
                for (int k = 0; k < 6; k++) if ((b.sides >> k & 1) != 0) {
                    int e = (k & 1) * 2 - 1, n = k >> 1;
                    int x = b.x + (n == 0 ? e : 0), y = b.y + (n == 1 ? e : 0), z = b.z + (n == 2 ? e : 0);
                    // no finer than is asked for there: such a brick would go again
                    int l = b.level; for (; l < grid.deep - 1 && grid.get(l, x, y, z) == null && levelFor(l, x, y, z, 1, way(b, l, x, y, z)) > l; l++) { y = MatterGrid.ratioUp(l) == 2 ? y >> 1 : y; x >>= 1; z >>= 1; }
                    { int before = grid.births, had = grid.refused; Brick q = grid.make(l, x, y, z); aside(before); if (q == null) denied(had, l, x, y, z); if (q != null && q.idle > 0) q.idle = 0; }
                }
            if (b.leaves(patience)) gone.add(b);
        }
        if (held && bodies.on()) bounded++;
        String line = !sound ? null : runaway.of(read, read < driven || vast && topSpeed < Math.max(Runaway.SOUND, lawful), totals[0] + settled[0] + dispersed(0), givenThen, topSpeed, worstDivergence, broken); if (line != null) { fault = line; name(); }
        height /= Math.max(totals[0] + totals[1], 1e-9);
        Collections.reverse(gone);  // finest first
        for (Brick b : gone) if (grid.at[b.slot] == b && grid.loose(b) && b.leaves(patience)) grid.drop(b);      // asked again: one it takes from may have gone just now
        going.removeIf(b -> grid.at[b.slot] != b);
        ready = grid.ready(); leaving = 0; for (Brick b : going) if (!b.aside && (b.idle <= 0 && b.smooth <= 0 || !grid.loose(b))) leaving++;
    }

    /**
     * Whether the eye is in the brick or within half its width of it. There it is seen as itself from its first reading on: beside one that is, a brick still seen as its parent ends in an upright edge
     * across the view, for the wider cells carry haze from under the eye up to it. Those too fine for what is asked turn to their parents all the same, all at once: held as themselves they never went.
     */
    private boolean close(Brick b) {
        float s = MatterGrid.ACROSS[b.level] * 16, t = MatterGrid.UP[b.level] * 16, x = b.x * s, y = b.y * t, z = b.z * s;
        float dx = clamp(eyeX, x, x + s) - eyeX, dy = clamp(eyeY, y, y + t) - eyeY, dz = clamp(eyeZ, z, z + s) - eyeZ; return dx * dx + dy * dy + dz * dz < s * s / 4;
    }

    /** A brick over its parent's detail goes to its own lumps, one that says no more than its parent to the parent's, little by little ({@link Brick#grain}). */
    private void grains(Brick[] of) {
        for (Brick b : of) {
            if (b == null || grid.at[b.slot] != b) continue;
            int grain = close(b) && !b.fine ? 0 : b.turned(grid.freeSlots() < grid.slots / 12); if (grain != b.grain) { b.grain = grain; word(b, 11, grain); }
        }
    }
}
