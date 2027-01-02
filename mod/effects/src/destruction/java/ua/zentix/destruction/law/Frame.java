package ua.zentix.destruction.law;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import org.jetbrains.annotations.Nullable;

/**
 * What holds up a building once a part of it is gone. Blocks are nodes, faces they share are bonds, every block's weight flows through
 * the bonds to the ground, more of it the stiffer way. A bond bears its material's floor plus a margin over what it carried
 * <em>before</em> the event, so everything that stood stands, and only what an event touched can go. An overloaded bond gives, then breaks,
 * and its load goes on to the neighbours. What has no way to the ground left is handed out as {@link #loose}.
 * <p>
 * Numbers are game numbers, "not physical": no force has a direction, only an amount. Balance is a separate rule ({@link Poise}).
 * Not thread-safe; belongs to one event at a time.
 */
public final class Frame {
    /**
     * Margin over the load carried before: standing or sideways, and hanging. Whatever the height: a floor that passes much load on has a share of it to spare as a
     * light one has, or a hole of three blocks in a floor at the foot of a tower runs through the whole of it.
     */
    static final double STANDING = 2.4, HANGING = 1.7;
    /**
     * A post or a wall hardly shortens under a load that bends the floors on it: stiffness up and down over that sideways. With both alike the lowest floor over a hole takes
     * nearly all that stood there, breaks, and the next one after it; so the storeys over the hole share it. Not physical in number: real ones differ by hundreds.
     * Whole buildings do share so: six storeys of concrete without two outer columns side by side sank by 6 mm (Sasani and Sagiroglu 2008, Hotel San Diego), twenty without
     * an inner one by 10 mm (the same, Baptist Memorial Hospital), five of brick without a length of a bearing wall stood (Sinha and Hendry 1971).
     */
    private static final double UPRIGHT = 20;
    /** Blocks pressed together by what they carry hold each other sideways by friction, share of that load. */
    private static final double RUBS = .15;
    /**
     * An overloaded bond does not snap: it gives, bears what it can and leaves the rest to its neighbours, so the wall over a door-wide hole
     * stands. Stretched this many times past its limit it is lost: sideways, hanging, standing; the last two in the small way a post gives ({@link #UPRIGHT}). {@link #EASE}: overload that is let be.
     */
    private static final double SHEARS = 2.5, TEARS = 10, CRUSHES = 10, EASE = 1.02;
    /** The same load worked out twice differs by less than this. */
    private static final double HAIR = 1.05;
    /**
     * How far one course of blocks reaches from what holds it, blocks: this times the root of the {@code pull} its material bears over its own weight and {@link #BORNE}.
     * A run of blocks joined one over another reaches further by the root of its height, as a beam does. Not physical, set by eye between a roof of 7 blocks
     * on the corners of its walls, which stays, and a rim of boards 12 blocks long on two posts, which comes down.
     */
    private static final double REACH = 3.45;
    /** What a floor or a roof is made to bear besides itself, weights of a brick block: by their own weight alone light boards would reach as far as reinforced concrete. Glass bears itself alone. */
    private static final double BORNE = 1;
    /** What stood breaks off for its reach only once it, or what carries it, is this much further from what holds it, in shares of its reach: one block mined out of a wall does not do it. */
    private static final double FARTHER = .5;
    /** Two holds bear a span together if the ways to them part by more than some 70 degrees, the cosine: a corner of two walls does, the two edges of one pier do not (est.). */
    private static final double PARTS = .3;
    /** The other half of a span is no more than so many times as wide where the two meet as where it is held (est.): a deck on narrow piers is, a platform at the end of a plank is not. */
    private static final int FANS = 7;
    /** And the two meet over no less than this share of how wide this half is on the whole (est.): a deck does over all of it, a platform at the end of a gangway does not. */
    private static final double JOINS = .75;
    /** What reaches out from its hold more than some 120 degrees away from the end of a part, the cosine, lies behind it (est.): the next span does, a neighbour at the side does not. */
    private static final double BACK = -.5;
    /** Columns of a pier's top looked at: a wall holds more than any deck asks for. */
    private static final int WIDEST = 256;
    /**
     * What is left of a long span at one of its holds stands out so far, shares of a reach (est.): it was made to bear from hold to hold, in concrete with its steel at the underside, and as a beam that sticks
     * out it is pulled at the top. What was built to stick out has its whole reach. {@link #STUMP}: so many blocks beside the hold stand in any case.
     */
    private static final double STUB = .5;
    private static final int STUMP = 3;
    /** Two parts of one span meet where both have come this share of their reach. */
    private static final double MEETS = .75;
    /** A block that glass was nearer to than what bears breaks off once its way is this much longer, reaches: a front of glass is gone then, not some windows. */
    private static final double BARED = 1.5;
    /** A span leaves no stub at its hold if this share of what reaches out from there, by weight times way, is lost: what stood on the other side of a post still stands. */
    private static final double CLEAR = .75;
    /** How far a crown is followed from its wood, blocks: past its own rim, to see where the next tree begins. */
    private static final int CROWN = 6;
    /**
     * How far a cave's roof is followed, blocks: every block of it hangs under its own rock, so what is taken from one is no matter to those far off, and the roofs of a mountain's caves go on for miles. So far
     * because a tree over a cave is found along it, whose crown may touch what fell. That counts from {@link #NEAR} blocks round what went, and as many more as that is wide, no more than this again: its rubble falls
     * there and knocks more off, however the roof winds (est., by what falls in 180 holes with a look that goes on and with this one).
     */
    private static final int ROOF = 12, NEAR = 4;
    /**
     * Glass, doors, carpets ({@link #slight}) bear what nothing else does: a roof on glass walls stands on them, a floor between piers does not, so a house that loses its
     * windows is the house it was, a tower on a glazed ground floor too. Stiffness of their bonds against their material's; as a hold for what reaches out they count for as far as a step can be, {@link Reach#STEP}, and where there is no other or most of it goes ({@link #BARED}).
     */
    private static final double IDLE = .001;
    /** What hung in the air before is held once in so many blocks. */
    private static final int HELD = 16;
    /** Most standing blocks looked at; a building larger than this is held where the look stopped, if something holds it there. {@link #WHOLE}: with those already gone, and as far as a way to the land is looked for. */
    public static final int MOST = 120_000, WHOLE = 400_000;
    /** How far under the event and over it a look goes, blocks: under a tower to its top. */
    private static final int UNDER = 64, OVER = 512;
    /** Rounds after which a load is given up: a building takes tens. One that is not known breaks nothing: what is still missing would be taken for load. */
    private static final int LAST = 4000;
    /** A load is known when no more than this share of it is missing. */
    private static final double KNOWN = 1e-4;

    /** A part without support; {@code tipX, tipZ}: way it topples, 0 if it only drops; {@code why}: by what it was cut off, null unless {@link #tells}. */
    public record Loose(int[] nodes, double tipX, double tipZ, @Nullable String why) {}

    /** What cut a bond, for whoever asks why a house fell. */
    private enum By { GONE, LOAD, BLOW, REACH, BALANCE }

    public final int n;
    /** Where the arrays come from and go to: they may be longer than what is in them. */
    final Store store;
    // what is as long as the building or its bonds is not final only for {@link #leave}
    public int[] x, y, z;
    public Stuff[] stuff;
    private static final byte PANE = 1, SLIGHT = 2, SOLID = 4;
    private byte[] traits;
    /** Parts let go since the caller last cleared the list. */
    public final List<Loose> loose = new ArrayList<>();
    /** Blocks ground to dust between two others since the caller last cleared the list. */
    public final List<Integer> crushed = new ArrayList<>();

    /** By what each block lost a bond last, by number of {@link By} and one; null: nobody asks. */
    private byte @Nullable [] by;
    private final int x0, y0, z0, w, h, d;
    /** A bit for every cell of the box, column by column from below as the blocks are numbered, and of each word how many there are before it: the number of a block for a twentieth of the room. */
    private long[] cells;
    private int[] before;
    private final int tall;
    boolean[] here, fixed, touched;
    private boolean[] torn;
    /** What {@link #hangs} found to have lost its hold. */
    private boolean[] lost;
    /** Why a block is {@link #fixed}. */
    private byte[] why;
    private static final byte GROUND = 1, ENDS = 2, HUNG = 3;
    /** Parts that had no way to the ground when looked at. */
    private final List<int[]> hung = new ArrayList<>();
    private double[] left, push, rests;
    /** How badly what is above the block's level stood on its foot before the event. */
    double[] askew;
    /** How far the block stood from what holds it before the event, in shares of its reach. */
    private float[] far;
    /** The same with glass as a hold like others, {@link Reach#STEP} away. */
    private float[] glazed;
    /** How far it stood out alone, in shares of its reach: 0 for the half of a span. */
    private float[] lone;
    /** How far every block was from its hold when all stood, and which that was. */
    private int[] wayWas, rootWas;
    /** Least and greatest x and z a look could go to. */
    private int[] rim = new int[4];
    /** The building goes on past the look; null: not asked yet. */
    private @Nullable Boolean goesOn;
    /** Blocks held by the end of the look where its reach ends, that stood on a foot within it as well. */
    private int @Nullable [] halves;
    private final int m;
    int[] a, b, first, bonds;
    private int[] up;
    byte[] kind;
    private double[] stiff, hangs;
    double[] bears;
    boolean[] on;
    double[] u;
    private boolean changed, cut;
    /** Bonds, blocks or what an event touched are not as {@link Poise} last found nothing to fall over, or as {@link #release} left them: pushes and rubble change neither. */
    private boolean swayed = true, parted = true;
    double[] weighs;
    /**
     * What stands, for one load, close together in memory: after a fall most blocks and bonds of the look are gone. {@code who}: the block's number; {@code seat}: its
     * place among those that stand; {@code v}: {@link #u} of it. The other vectors of the load are in this order too, as long as there is something to work out: half of what a look
     * holds. They follow from the bonds to the last bit ({@link #fill}), so a building at rest does without them ({@link #idle}).
     */
    private int live, dead;
    private int[] who;
    private int[] seat;
    private double @Nullable [] v;
    private double[] r, p, ap, dg, s, lo, piv;
    /** What each block gives to the ground under it, 0 for one that is not held. */
    private double[] base;
    /** Steps nothing was to be worked out, and after how many the room for it goes: a second. */
    private int still;
    private static final int STILL = 20;
    /**
     * The same bonds by the lower of their two blocks, {@code live} for none: to the block over it, in the next place, and to its neighbours along x and z. So a round goes once over the
     * blocks from the first to the last and finds each sum ready. {@code edges}: bonds over an edge, few in most buildings, for themselves.
     */
    private double[] ky, kx, kz;
    private int[] jx, jz;
    /** The other way: whose neighbour a block is along x and z. */
    private int[] ix, iz;
    private int edges;
    private int[] edge = new int[0], ea = edge, eb = edge;
    private double[] ek = new double[0];
    /** Which part of {@link #coarse} each belongs to; what it carries, and that squared over {@link #dg}. */
    private int[] part;
    private double[] carries, weight;
    /** Bonds that are not as the last load had them, and whether that has to be laid out anew: what a load asks costs as much as has changed. */
    private final IntArrayList altered = new IntArrayList();
    private boolean stale = true;
    /** Blocks taken since then. */
    private final IntArrayList gone = new IntArrayList();
    /** The load is being worked out: rounds made, the seconds it took so far, how far off it is and the whole load; pushes that came meanwhile wait for the next one. */
    private boolean solving, anew;
    /** For the log: spent on loads in the steps so far, ns. */
    public long nsLoad;
    private int round;
    /**
     * Steps until the next load is begun: as many as the last one took of {@code work}, none for a house. A great building in a hail of rubble changes in every step, and with its load worked out
     * without a pause what is in the air would fall at half its speed.
     */
    private int rest;
    private double waited, off, all;
    /** The blows that the load being worked out is to answer. */
    private double[] felt;
    /**
     * Blows not answered yet, those of one step together: they come at once, those of two steps do not. The load of a large building takes many steps to work out, and all that struck it
     * meanwhile, laid on it together, is several times what it ever bore. So a load answers one moment, in each square of {@link #APART} the hardest, and the others wait for the next loads.
     */
    private final List<Moment> waits = new ArrayList<>();
    /** Blocks pressed since the last step. */
    private final IntArrayList pressed = new IntArrayList();
    /** Blows in squares of so many blocks load different things: about a house (est.). */
    private static final int APART = 32;
    /**
     * Steps a blow waits at most, a second. Harder ones that keep coming would let it go by unfelt: so one that is more than the bonds of its own block bear is then answered beside the
     * hardest. Any other is past: all of them together would again be a load that never was.
     */
    private static final int PAST = 20;
    /** Steps so far. */
    private int now;

    /** Blows of one step; {@code load} 0: answered. */
    private record Moment(int at, int[] nodes, double[] load) {}

    /** What {@link #balance} and {@link #sag} know, null: to be begun anew; and the blocks that lost a bond or strength since either was asked. */
    private @Nullable Poise poise;
    @Nullable Reach ways, glassy;
    final IntArrayList moved = new IntArrayList(), frayed = new IntArrayList(), untied = new IntArrayList();
    /** What hangs together with the ground, and by what; null: to be found anew. */
    @Nullable Footing footing;
    /** Which part of its reach a step over each block takes. */
    double[] share;
    private @Nullable Coarse coarse;
    /** Seats {@link #altered} touches, and which are on the list. */
    private final IntArrayList redo = new IntArrayList();
    private boolean[] again;

    /**
     * What is ground, for one look: natural material that goes down into the land, or on through more of it to where it does, as the roof of a cave. However thick it is, a mass
     * of stone on top of a tower is a part of the tower: something that is no land carries it. A mass that nothing carries hung in the air before, an island, and is its own ground.
     */
    static final class Ground {
        /** Natural all the way down this far, blocks, is the land itself: nobody builds so (est.). */
        private static final int DEEP = 32;
        /** Land larger than this many blocks is no roof. */
        private static final int LARGE = 2000;
        /** An island is at least so thick somewhere, blocks: thinner land in the air is looked at as what is built, and {@link #island} finds its ground. */
        private static final int THICK = 4;
        /** Land that goes down only beside itself, a cave's roof or an overhang, is so broad at its own height, blocks, where built things touch it: stone in a wall beside a pillar of stone is not (est.). */
        private static final int BROAD = 256;
        /** Of {@link #own}: it goes on over that breadth; so does whatever is joined to it at its height or from below. */
        private static final byte AMPLE = 2;
        /** For tests: blocks gone over for that. */
        long walked;
        /** Built things touch it if there is one from below or a side for so many blocks of its breadth: the trees of a hill are fewer (est.). */
        private static final int TOUCHED = 4;
        /** What stands is held by more than the least its bonds bear, up to so many times (est.): a stone roof on the corners of its house bears down with once that, an island on a ledge with ten times and more. */
        private static final double SURE = 4;
        /** So many blocks one look goes over for the ways from masses down to the land; what is asked after that has none, and is an island. */
        private int ways = 1 << 16;
        private static final byte NONE = 0, LAND = 1, FLOATS = 2, VAST = 3;
        private final Cells c;
        /** What the caller knows to have lost its hold, {@link #hangs}: no ground, whatever it is made of. */
        private final LongOpenHashSet cut;
        private final int deep, large;
        private boolean weighs = true;
        /** Of every cell asked for: whether it is {@link #land}, two bits, what {@link #joined} and {@link #own} have found of it, three and two, whether it is {@link #roof} and {@link #thin}, two each; 0: not asked. */
        private final Notes notes = new Notes();
        private static final int LANDS = 3, KNOWN = 2, KNOWNS = 7 << KNOWN, WIDE = 5, WIDES = 3 << WIDE, ROOFS = 7, THINS = 9;
        /** Columns, at height 0: those {@link #own} has come by, and their {@link #run}. */
        private final Notes flat = new Notes();

        Ground(Cells cells) {
            this(cells, NOTHING);
        }

        Ground(Cells cells, LongOpenHashSet cut) {
            this(cells, cut, DEEP, LARGE);
        }

        /** {@code deep, large}: from which on natural blocks need no further proof to be land. */
        Ground(Cells cells, LongOpenHashSet cut, int deep, int large) {
            this.deep = deep;
            this.large = large;
            c = cells;
            this.cut = cut;
        }

        /** The same for as long as one look takes: its notes are written into {@code room}, until {@link #done}. */
        Ground in(Scratch room) {
            notes.from(room.pages);
            flat.from(room.pages);
            return this;
        }

        /** For who asks nothing but {@link #lies}: whether a mass that is no land floats is then not gone into, the longest way of all. */
        Ground landAlone() {
            weighs = false;
            return this;
        }

        void done() {
            notes.done();
            flat.done();
        }

        private boolean land(int x, int y, int z) {
            return land(notes.page(x, y, z), Notes.cell(x, y, z), x, y, z);
        }

        private boolean land(Notes.Page p, int i, int x, int y, int z) {
            int is = p.is[i] & LANDS;
            if (is == 0) {
                is = Frame.land(c, x, y, z) ? 1 : 2;
                p.is[i] |= (short) is;
            }
            return is == 1;
        }

        boolean is(int x, int y, int z) {
            return what(x, y, z) != NONE;
        }

        /** Land, or so much of it that nobody asks what it lies on. */
        boolean lies(int x, int y, int z) {
            byte is = what(x, y, z);
            return is == LAND || is == VAST;
        }

        byte what(int x, int y, int z) {
            // most of a building, of which no notes are taken
            if (!earth(c.at(x, y, z))) return NONE;
            if (c.loosened(x, y, z) || !land(x, y, z) || !cut.isEmpty() && cut.contains(key(x, y, z))) return NONE;
            if (deep(x, y, z)) return LAND;
            byte is = joined(x, y, z);
            return is == LAND && !own(x, y, z) ? NONE : is;
        }

        /** Whether the land goes on from here, sideways or up, over so many blocks, or stands among nothing built. What is narrower is held by the land beside it as a part of it, and may lose it. */
        private boolean own(int x, int y, int z) {
            int was = (notes.page(x, y, z).is[Notes.cell(x, y, z)] & WIDES) >> WIDE;
            if (was > 0) return was != 1;
            LongArrayList q = new LongArrayList();
            int from = notes.next++, over = flat.next++;
            q.add(key(x, y, z));
            notes.page(x, y, z).way[Notes.cell(x, y, z)] = from;
            // by its columns: a wall is not the broader for its height
            int columns = 1;
            flat.page(x, 0, z).way[Notes.cell(x, 0, z)] = over;
            int built = 0;
            boolean broad = false;
            for (int k = 0; k < q.size() && !broad && q.size() < LARGE; k++) {
                int cx = x(q.getLong(k)), cy = y(q.getLong(k)), cz = z(q.getLong(k));
                // its lowest layers are natural and no land by themselves
                if (cy == y && !deep(cx, cy, cz) && built(cx, run(cx, cz)[1] - 1, cz)) built++;
                for (int[] o : SIDE) {
                    int nx = cx + o[0], ny = cy + o[1], nz = cz + o[2];
                    if (o[1] == 0 && cy == y && built(nx, ny, nz)) built++;
                    if (ny < y) continue;
                    Notes.Page p = notes.page(nx, ny, nz);
                    int i = Notes.cell(nx, ny, nz);
                    // all that goes on from there does from here
                    broad |= (p.is[i] & WIDES) >> WIDE == AMPLE + 1;
                    if (broad || p.way[i] == from || !land(p, i, nx, ny, nz)) continue;
                    p.way[i] = from;
                    q.add(key(nx, ny, nz));
                    Notes.Page f = flat.page(nx, 0, nz);
                    int j = Notes.cell(nx, 0, nz);
                    if (f.way[j] == over) continue;
                    f.way[j] = over;
                    broad = ++columns >= BROAD;
                }
            }
            walked += q.size();
            byte is = broad ? AMPLE : (byte) (built * TOUCHED >= columns ? 0 : 1);
            // those higher up may have less round them
            for (int k = 0; k < q.size(); k++) if (y(q.getLong(k)) == y) {
                int cx = x(q.getLong(k)), cz = z(q.getLong(k)), i = Notes.cell(cx, y, cz);
                Notes.Page p = notes.page(cx, y, cz);
                p.is[i] = (short) (p.is[i] & ~WIDES | is + 1 << WIDE);
            }
            return is != 0;
        }

        /** Of the few lowest layers under a land's hollow side, which are no land by themselves: what hangs there under its own rock, with nothing under it. */
        boolean roof(int x, int y, int z) {
            if (!c.at(x, y, z).natural()) return false;
            Notes.Page p = notes.page(x, y, z);
            int i = Notes.cell(x, y, z), is = p.is[i] >> ROOFS & 3;
            if (is == 0) {
                // which takes notes of this cell too
                is = hollow(x, y, z) ? 1 : 2;
                p.is[i] |= (short) (is << ROOFS);
            }
            return is == 1;
        }

        private boolean hollow(int x, int y, int z) {
            if (c.loosened(x, y, z)) return false;
            int up = 1, down = 1;
            while (c.at(x, y - down, z).natural()) if (++down > THICK) return false;
            if (c.at(x, y - down, z).form() != Stuff.Form.VOID) return false;
            while (!lies(x, y + up, z)) if (++up > THICK || !c.at(x, y + up - 1, z).natural()) return false;
            return true;
        }

        private boolean built(int x, int y, int z) {
            Stuff s = c.at(x, y, z);
            return s.form() == Stuff.Form.PLATE && !s.natural();
        }

        private byte joined(int x, int y, int z) {
            int was = (notes.page(x, y, z).is[Notes.cell(x, y, z)] & KNOWNS) >> KNOWN;
            if (was > 0) return (byte) (was - 1);
            // from here through land, sides and up and down, until it is deep somewhere
            LongArrayList q = new LongArrayList();
            int from = notes.next++;
            q.add(key(x, y, z));
            notes.page(x, y, z).way[Notes.cell(x, y, z)] = from;
            boolean ground = false, vast = false;
            for (int k = 0; k < q.size() && !ground && !vast; k++) for (int[] o : SIDE) {
                int nx = x(q.getLong(k)) + o[0], ny = y(q.getLong(k)) + o[1], nz = z(q.getLong(k)) + o[2];
                Notes.Page p = notes.page(nx, ny, nz);
                int i = Notes.cell(nx, ny, nz);
                if (p.way[i] == from || !land(p, i, nx, ny, nz)) continue;
                p.way[i] = from;
                q.add(key(nx, ny, nz));
                int known = (p.is[i] & KNOWNS) >> KNOWN;
                ground = known == LAND + 1 || deep(nx, ny, nz);
                vast = known == VAST + 1 || q.size() > large;
                if (ground || vast) break;
            }
            byte is = ground ? LAND : vast ? VAST : weighs && floats(q) ? FLOATS : NONE;
            for (int k = 0; k < q.size(); k++) {
                int cx = x(q.getLong(k)), cy = y(q.getLong(k)), cz = z(q.getLong(k)), i = Notes.cell(cx, cy, cz);
                Notes.Page p = notes.page(cx, cy, cz);
                p.is[i] = (short) (p.is[i] & ~KNOWNS | is + 1 << KNOWN);
            }
            return is;
        }

        /** Natural material, or what never breaks, all the way down. */
        private boolean deep(int x, int y, int z) {
            Notes.Page column = flat.page(x, 0, z);
            int at = Notes.cell(x, 0, z);
            if (column.run == null) column.run = new int[256][];
            int[] run = column.run[at];
            if (run != null && y <= run[0] && y >= run[1]) return run[2] != 0;
            int low = y;
            while (y - low < deep && c.at(x, low, z) != Stuff.UNKNOWN && earth(c.at(x, low - 1, z))) low--;
            boolean land = y - low >= deep || c.at(x, low, z) == Stuff.UNKNOWN;
            column.run[at] = new int[]{y, low, land ? 1 : 0};
            return land;
        }

        /** The run of a column asked for last: top and bottom of what is natural there, and whether it goes down to the land. */
        private int[] run(int x, int z) {
            return flat.page(x, 0, z).run[Notes.cell(x, 0, z)];
        }

        /**
         * Nothing carries the mass: no part of a building is under it, and what is beside it, or thin natural blocks that lead down to the land ({@link #carried}), could not bear its weight.
         */
        private boolean floats(LongArrayList mass) {
            double weight = 0, borne = 0;
            boolean thick = false;
            for (int k = 0; k < mass.size(); k++) {
                int x = x(mass.getLong(k)), y = y(mass.getLong(k)), z = z(mass.getLong(k));
                Stuff s = c.at(x, y, z);
                weight += s.hold().weight();
                // its lowest layers are natural and no land by themselves
                int d = 1;
                while (c.at(x, y - d, z).natural()) d++;
                thick |= s.natural() && d > THICK;
                if (c.at(x, y - d, z).form() == Stuff.Form.PLATE) return false;
                for (int i = 0; i < 6; i++) {
                    if (SIDE[i][1] != 0) continue;
                    Stuff by = c.at(x + SIDE[i][0], y, z + SIDE[i][2]);
                    if (by.form() == Stuff.Form.PLATE && !by.natural()) borne += Math.min(s.hold().shear(), by.hold().shear());
                }
            }
            return thick && borne < weight && borne + SURE * carried(mass) < weight;
        }

        /**
         * What natural blocks that are no land themselves carry of the mass down to the land or to a part of a building: the walls of a house of plain stone under its roof, of which over
         * a band of windows only the corners go down, or the rest of a stone roof on walls of another kind. Infinite where it stands on such: a column that goes straight down is land
         * whatever is on it. Else never more than the weakest place of the way bears. How far a block is from the land is counted in steps sideways alone, so each number parts the
         * mass from the land by blocks that only hold it from beside: the thin bridge or ledge of an island carries next to nothing, however much of its own underside hangs together with it.
         */
        private double carried(LongArrayList mass) {
            int own = notes.next++, met = notes.next;
            for (long m : mass) notes.page(x(m), y(m), z(m)).way[Notes.cell(x(m), y(m), z(m))] = own;
            LongArrayList q = new LongArrayList();
            // of the way, by their places on it
            IntArrayList land = new IntArrayList();
            for (long m : mass) for (int[] o : SIDE) if (o[1] <= 0) meets(m, o, own, met, q);
            // of those that touch the mass, the first ones: whether it stands on them
            boolean[] under = new boolean[q.size()], beside = under.clone();
            for (long m : mass) for (int[] o : SIDE) if (o[1] <= 0) {
                int i = met(m, o, met);
                if (i >= 0) (o[1] < 0 ? under : beside)[i] = true;
            }
            for (int k = 0; k < q.size() && ways > 0; k++, ways--) {
                long p = q.getLong(k);
                if (deep(x(p), y(p), z(p)) || built(x(p), y(p) - 1, z(p))) {
                    land.add(k);
                    continue;
                }
                for (int[] o : SIDE) meets(p, o, own, met, q);
            }
            notes.next = met + q.size();
            int[] far = new int[q.size()];
            Arrays.fill(far, Integer.MAX_VALUE);
            for (int p : land) far[p] = 0;
            // from the land back to the mass and no farther: first all that stands on what is so far, then one step on
            IntArrayList now = land, all = new IntArrayList();
            int from = Integer.MAX_VALUE;
            for (int d = 0; !now.isEmpty() && d <= from; d++) {
                IntArrayList next = new IntArrayList();
                for (int i = 0; i < now.size(); i++) {
                    int p = now.getInt(i);
                    if (far[p] < d) continue;
                    int up = met(q.getLong(p), UP, met);
                    if (up >= 0 && far[up] > d) {
                        far[up] = d;
                        now.add(up);
                    }
                }
                for (int p : now) if (far[p] == d) {
                    all.add(p);
                    if (p < under.length) from = Math.min(from, under[p] ? d : beside[p] ? d + 1 : from);
                    for (int[] o : SIDE) {
                        int i = o[1] <= 0 ? met(q.getLong(p), o, met) : -1;
                        if (i >= 0 && far[i] > d + 1) {
                            far[i] = d + 1;
                            next.add(i);
                        }
                    }
                }
                now = next;
            }
            if (from == Integer.MAX_VALUE) return 0;
            if (from == 0) return Double.POSITIVE_INFINITY;
            double[] holds = new double[from + 1];
            for (int i : all) {
                int at = far[i];
                long p = q.getLong(i);
                if (at <= from) for (int[] o : SIDE) if (far(p, o, met, far) == at - 1) holds[at] += bears(p, o);
            }
            for (long m : mass) for (int[] o : SIDE) if (o[1] == 0 && far(m, o, met, far) == from - 1) holds[from] += bears(m, o);
            double least = Double.POSITIVE_INFINITY;
            for (int d = 1; d <= from; d++) least = Math.min(least, holds[d]);
            return least;
        }

        /** The way goes on to the block beside this one, if that is natural, no part of the mass and new to it. */
        private void meets(long p, int[] o, int own, int met, LongArrayList q) {
            int nx = x(p) + o[0], ny = y(p) + o[1], nz = z(p) + o[2], i = Notes.cell(nx, ny, nz);
            Notes.Page page = notes.page(nx, ny, nz);
            if (page.way[i] >= own || !thin(page, i, nx, ny, nz)) return;
            page.way[i] = met + q.size();
            q.add(key(nx, ny, nz));
        }

        /** Natural and held by what it touches. */
        private boolean thin(Notes.Page p, int i, int x, int y, int z) {
            int is = p.is[i] >> THINS & 3;
            if (is == 0) {
                is = c.at(x, y, z).natural() && !c.loosened(x, y, z) && (cut.isEmpty() || !cut.contains(key(x, y, z))) ? 1 : 2;
                p.is[i] |= (short) (is << THINS);
            }
            return is == 1;
        }

        /** Where on the way the block beside this one was met, below 0 for nowhere. */
        private int met(long p, int[] o, int met) {
            int nx = x(p) + o[0], ny = y(p) + o[1], nz = z(p) + o[2];
            return notes.page(nx, ny, nz).way[Notes.cell(nx, ny, nz)] - met;
        }

        private int far(long p, int[] o, int met, int[] far) {
            int i = met(p, o, met);
            return i < 0 ? Integer.MAX_VALUE : far[i];
        }

        /** What a block gives to the one beside or over it that holds it. */
        private double bears(long p, int[] to) {
            long n = beside(p, to);
            Stuff.Hold a = c.at(x(p), y(p), z(p)).hold(), b = c.at(x(n), y(n), z(n)).hold();
            return to[1] > 0 ? Math.min(a.pull(), b.pull()) : Math.min(a.shear(), b.shear());
        }

        private static long beside(long p, int[] o) {
            return key(x(p) + o[0], y(p) + o[1], z(p) + o[2]);
        }

        static long key(int x, int y, int z) {
            return (long) (x & 0x3FFFFFF) << 38 | (long) (z & 0x3FFFFFF) << 12 | y & 0xFFF;
        }

        private static int x(long k) {
            return (int) (k >> 38);
        }

        private static int y(long k) {
            return (int) (k << 52 >> 52);
        }

        private static int z(long k) {
            return (int) (k << 26 >> 38);
        }
    }

    /** Natural material with natural material all under it, so a wall of plain stone is a wall and a field is not. */
    static boolean land(Cells c, int x, int y, int z) {
        Stuff s = c.at(x, y, z);
        if (s.form() == Stuff.Form.FIRM) return true;
        if (!s.natural()) return false;
        if (count(c, x, y - 1, z, 1) >= 7) return true;
        // the edge of a slope or a cliff: deep under it, and broad; a wall of the same stone is narrow
        for (int d = 1; d <= 4; d++) if (!earth(c.at(x, y - d, z))) return false;
        return count(c, x, y - 1, z, 2) >= 11;
    }

    private static boolean earth(Stuff s) {
        return s.natural() || s.form() == Stuff.Form.FIRM;
    }

    private static int count(Cells c, int x, int y, int z, int r) {
        int n = 0;
        for (int i = -r; i <= r; i++) for (int j = -r; j <= r; j++) if (earth(c.at(x + i, y, z + j))) n++;
        return n;
    }

    private static boolean holds(Stuff s) {
        return part(s) && s.form() != Stuff.Form.CROWN;
    }

    private static boolean part(Stuff s) {
        return s.form() != Stuff.Form.VOID && s.hold().stiffUp() > 0;
    }

    /**
     * What is joined to the given places as they stand before the event, up to {@code reach} blocks away sideways, and farther only what nothing beyond holds.
     * The way goes over whole columns first: if there is too much, the streets round a tower are left out and not its top.
     */
    public static Frame around(Cells cells, int[] sx, int[] sy, int[] sz, int seeds, int reach) {
        return around(cells, sx, sy, sz, seeds, reach, false);
    }

    /**
     * The same; {@code spans}: also what reaches over that to the next thing that stands on its own foot, no more than as far again. For a span of which one half has gone: the other is to be looked at to its
     * pier. Not before: over a deck on posts far apart it is a look of four times the size, at what nothing has happened to.
     */
    public static Frame around(Cells cells, int[] sx, int[] sy, int[] sz, int seeds, int reach, boolean spans) {
        return around(cells, sx, sy, sz, seeds, reach, spans, NOTHING, Store.NONE);
    }

    /** The same with arrays of looks that are over; whoever asks for it says when it is over too ({@link #leave}). */
    public static Frame around(Cells cells, int[] sx, int[] sy, int[] sz, int seeds, int reach, boolean spans, Store store) {
        return around(cells, sx, sy, sz, seeds, reach, spans, NOTHING, store);
    }

    /** The same after {@link #hangs} has found these to have lost their hold: neither ground nor hung there before, whatever they look like now. */
    public static Frame around(Cells cells, int[] sx, int[] sy, int[] sz, int seeds, int reach, LongOpenHashSet cut) {
        return around(cells, sx, sy, sz, seeds, reach, false, cut, Store.NONE);
    }

    /**
     * The same for who asks whether anything gives at all for what burnt there, before something has: what hangs under its own rock holds then, and is not gone along. Timber of a mine touches the roofs of
     * its caves all over, and they were nine tenths of such a look.
     */
    public static Frame near(Cells cells, int[] sx, int[] sy, int[] sz, int seeds, int reach) {
        return around(cells, sx, sy, sz, seeds, reach, false, true, NOTHING, Store.NONE);
    }

    private static Frame around(Cells world, int[] sx, int[] sy, int[] sz, int seeds, int reach, boolean spans, LongOpenHashSet cut, Store store) {
        return around(world, sx, sy, sz, seeds, reach, spans, false, cut, store);
    }

    private static Frame around(Cells world, int[] sx, int[] sy, int[] sz, int seeds, int reach, boolean spans, boolean roofed, LongOpenHashSet cut, Store store) {
        // one who keeps what he was asked for need not be written down again
        if (world instanceof Shot) return look(world, sx, sy, sz, seeds, reach, spans, roofed, cut, store, Scratch.own());
        Scratch room = Scratch.own();
        Shot cells = new Shot(world, room);
        Frame f = look(cells, sx, sy, sz, seeds, reach, spans, roofed, cut, store, room);
        cells.done();
        return f;
    }

    private static Frame look(Cells cells, int[] sx, int[] sy, int[] sz, int seeds, int reach, boolean spans, boolean roofed, LongOpenHashSet cut, Store store, Scratch room) {
        int x0 = Integer.MAX_VALUE, y0 = x0, z0 = x0, x1 = Integer.MIN_VALUE, y1 = x1, z1 = x1;
        for (int i = 0; i < seeds; i++) {
            x0 = Math.min(x0, sx[i]);
            y0 = Math.min(y0, sy[i]);
            z0 = Math.min(z0, sz[i]);
            x1 = Math.max(x1, sx[i]);
            y1 = Math.max(y1, sy[i]);
            z1 = Math.max(z1, sz[i]);
        }
        Ground ground = new Ground(cells, cut).in(room);
        if (seeds == 0) return new Frame(cells, ground, 0, new int[0], new int[0], new int[0], 0, 0, 0, 1, 1, 1, NOTHING, store);
        int far = spans ? 2 * reach : reach, about = Math.min(ROOF, NEAR + (x1 - x0 + z1 - z0) / 2);
        // the notes for roofs are kept apart: what is ground hangs on the order it is asked in
        int nearX = far - about, nearZ = far - about, farX = x1 - x0 + far + about, farZ = z1 - z0 + far + about;
        Ground rock = new Ground(cells, cut).in(room).landAlone();
        x0 -= far;
        z0 -= far;
        x1 += far;
        z1 += far;
        y0 -= UNDER;
        y1 += OVER;
        int w = x1 - x0 + 1, h = y1 - y0 + 1, d = z1 - z0 + 1;
        long[] seen = room.bits((w * h * d >> 6) + 1);
        Way way = new Way(room, 0), next = new Way(room, 4);
        IntArrayList all = room.list(8), left = new IntArrayList();
        int standing = 0;
        LongOpenHashSet ends = new LongOpenHashSet();
        for (int i = 0; i < seeds; i++) for (int k = -1; k < 6; k++) {
            int cx = sx[i] + (k < 0 ? 0 : SIDE[k][0]) - x0, cy = sy[i] + (k < 0 ? 0 : SIDE[k][1]) - y0, cz = sz[i] + (k < 0 ? 0 : SIDE[k][2]) - z0;
            if (cx < 0 || cy < 0 || cz < 0 || cx >= w || cy >= h || cz >= d) continue;
            int id = cy + h * (cz + d * cx);
            if ((seen[id >> 6] >> id & 1) != 0 || !part(cells.at(cx + x0, cy + y0, cz + z0))) continue;
            seen[id >> 6] |= 1L << id;
            all.add(id);
            way.add(id, 0, false, 0);
            if (!cells.gone(cx + x0, cy + y0, cz + z0)) standing++;
        }
        // the floor of a cave under the hole: its rubble lands there, and along the roofs it may be a long way
        for (int i = 0; i < seeds; i++) {
            int cx = sx[i] - x0, cy = sy[i] - y0 - 1, cz = sz[i] - z0;
            if (part(cells.at(sx[i], sy[i] - 1, sz[i]))) continue;
            // past grass and torches on it
            while (cy > 0 && (!part(cells.at(sx[i], cy + y0, sz[i])) || cells.at(sx[i], cy + y0, sz[i]).form() == Stuff.Form.LOOSE)) cy--;
            int id = cy + h * (cz + d * cx);
            if (cy < 0 || !cells.at(sx[i], cy + y0, sz[i]).natural() || (seen[id >> 6] >> id & 1) != 0) continue;
            seen[id >> 6] |= 1L << id;
            all.add(id);
            way.add(id, 0, false, 0);
            if (!cells.gone(sx[i], cy + y0, sz[i])) standing++;
        }
        while (!way.at.isEmpty() && standing < MOST && all.size() < WHOLE) {
            while (!way.at.isEmpty() && standing < MOST && all.size() < WHOLE) {
                int id = way.at.popInt(), leafy = way.leafy.popInt(), under = way.under.popInt(), cy = id % h, cz = id / h % d, cx = id / h / d;
                boolean paved = way.paved.popInt() != 0;
                // the ground is not looked into: it holds
                if (ground.is(cx + x0, cy + y0, cz + z0)) continue;
                boolean over = spans && (cx < reach || cz < reach || cx >= w - reach || cz >= d - reach);
                if (over && stands(cells, ground, cx + x0, cy + y0, cz + z0)) continue;
                // the span goes on where nobody sees; nearer to the event a place that is not known, a claim, bears nothing beside it
                for (int k = 0; over && k < 6; k++) if (SIDE[k][1] == 0 && cells.at(cx + SIDE[k][0] + x0, cy + y0, cz + SIDE[k][2] + z0) == Stuff.UNKNOWN) ends.add(Ground.key(cx + x0, cy + y0, cz + z0));
                boolean crown = cells.at(cx + x0, cy + y0, cz + z0).form() == Stuff.Form.CROWN;
                if (crown && leafy >= CROWN) continue;
                boolean rests = ground.is(cx + x0, cy + y0 - 1, cz + z0), roof = (roofed || cx < nearX || cz < nearZ || cx > farX || cz > farZ) && rock.roof(cx + x0, cy + y0, cz + z0);
                for (int k = 0; k < 18; k++) {
                    int[] o = k < 6 ? SIDE[k] : EDGE[k - 6];
                    int nx = cx + o[0], ny = cy + o[1], nz = cz + o[2];
                    if (nx < 0 || ny < 0 || nz < 0 || nx >= w || ny >= h || nz >= d) continue;
                    int j = ny + h * (nz + d * nx);
                    if ((seen[j >> 6] >> j & 1) != 0 || !part(cells.at(nx + x0, ny + y0, nz + z0))) continue;
                    if (crown && cells.at(nx + x0, ny + y0, nz + z0).form() != Stuff.Form.CROWN) continue;
                    // a street lies on its ground, block by block: along it no house leans on another
                    boolean along = rests && o[1] == 0 && ground.is(nx + x0, ny + y0 - 1, nz + z0);
                    if (along && paved) continue;
                    // and what hangs under its own rock hangs there block by block: a cave's roof goes on for miles
                    boolean hangs = roof && rock.roof(nx + x0, ny + y0, nz + z0);
                    if (hangs && (roofed || under >= ROOF)) {
                        left.add(id);
                        left.add(j);
                        continue;
                    }
                    seen[j >> 6] |= 1L << j;
                    all.add(j);
                    if (!cells.gone(nx + x0, ny + y0, nz + z0)) standing++;
                    (o[0] == 0 && o[2] == 0 ? way : next).add(j, crown ? leafy + 1 : 0, along, hangs ? under + 1 : cells.at(nx + x0, ny + y0, nz + z0).natural() ? under : 0);
                }
            }
            Way empty = way;
            way = next;
            next = empty;
        }
        // what the roof goes on to holds it there, over an edge too
        for (int i = 0; i < left.size(); i += 2) {
            int id = left.getInt(i), j = left.getInt(i + 1);
            if ((seen[j >> 6] >> j & 1) == 0) ends.add(Ground.key(id / h / d + x0, id % h + y0, id / h % d + z0));
        }
        int t = all.size();
        LongArrayList at = room.places();
        for (int i = 0; i < t; i++) {
            int id = all.getInt(i);
            at.add(Ground.key(id / h / d + x0, id % h + y0, id / h % d + z0));
        }
        int bx = x0, by = y0, bz = z0;
        beyond(cells, ground, at, (x, y, z) -> {
            int cx = x - bx, cy = y - by, cz = z - bz;
            if (cx < 0 || cy < 0 || cz < 0 || cx >= w || cy >= h || cz >= d) return false;
            int id = cy + h * (cz + d * cx);
            return (seen[id >> 6] >> id & 1) != 0;
        });
        Frame f = of(cells, ground, at, ends, store);
        f.rim = new int[]{x0, z0, x1, z1};
        ground.done();
        rock.done();
        return f;
    }

    /** Built down to the ground without a gap. */
    private static boolean stands(Cells cells, Ground ground, int x, int y, int z) {
        for (int down = 1; down <= UNDER + OVER; down++) {
            if (ground.is(x, y - down, z)) return true;
            if (!holds(cells.at(x, y - down, z))) return false;
        }
        return false;
    }

    /** Blocks on a look's way, with the steps through a crown since the last wood, and whether the last step went along the ground. */
    private static final class Way {
        final IntArrayList at, leafy, paved, under;

        Way(Scratch room, int place) {
            at = room.list(place);
            leafy = room.list(place + 1);
            paved = room.list(place + 2);
            under = room.list(place + 3);
        }

        void add(int id, int steps, boolean along, int hangs) {
            at.add(id);
            leafy.add(steps);
            paved.add(along ? 1 : 0);
            under.add(hangs);
        }
    }

    private static final LongOpenHashSet NOTHING = new LongOpenHashSet(0);
    /** For {@link #hangs}, which asks of few places: land goes down this far, and more than so many blocks are never asked what they lie on. */
    private static final int BOTTOM = 128, WIDE = 20_000;
    /** Less than one in so many of a body that hung in the air is a crumb of it (est.). */
    private static final int CRUMB = 4;

    private interface Looked {
        boolean at(int x, int y, int z);
    }

    private static final Looked NOWHERE = (x, y, z) -> false;

    /**
     * Where a look stops the rest of the building holds what was looked at, but only if it stands itself: the half of a bridge that has lost its other end hangs on what
     * is looked at, and is added to it. Unknown places hold.
     */
    private static void beyond(Cells cells, Ground ground, LongArrayList at, Looked looked) {
        Hold hold = new Hold(cells, (x, y, z) -> ground.is(x, y, z) || cells.at(x, y, z) == Stuff.UNKNOWN, looked, NOWHERE);
        for (int i = 0, n = at.size(); i < n; i++) {
            int x = Ground.x(at.getLong(i)), y = Ground.y(at.getLong(i)), z = Ground.z(at.getLong(i));
            if (!holds(cells.at(x, y, z)) || ground.is(x, y, z)) continue;
            // over an edge too: a corner of a storey may be joined to the rest by nothing else
            for (int k = 0; k < 18; k++) {
                int[] s = k < 6 ? SIDE[k] : EDGE[k - 6];
                LongOpenHashSet more = hold.lost(x + s[0], y + s[1], z + s[2]);
                if (more != null) at.addAll(more);
            }
        }
    }

    /** Finds of one place after another whether it has a way to what holds. */
    private static final class Hold {
        private final Cells cells;
        private final Looked firm, not, loose;
        private final LongOpenHashSet held = new LongOpenHashSet(), hangs = new LongOpenHashSet();
        /** Where what was asked last leans on or lies on something found to hang before: that is not gone through once more, or every piece of rubble on a floating town would search all of it. */
        final LongArrayList onto = new LongArrayList();
        /** For each place without a hold, of how many it is joined to. */
        private final Long2IntOpenHashMap sizes = new Long2IntOpenHashMap();
        private LongOpenHashSet way = new LongOpenHashSet();
        private final LongArrayList open = new LongArrayList();

        /** How each place on the way was come to. */
        private Long2LongOpenHashMap from = new Long2LongOpenHashMap();

        /** {@code firm}: what holds; {@code not}: where no way goes; {@code loose}: rubble, which bears what lies on it and holds nothing beside it or under it. */
        Hold(Cells cells, Looked firm, Looked not, Looked loose) {
            this.loose = loose;
            this.cells = cells;
            this.firm = firm;
            this.not = not;
        }

        /** Whether what is in the place has a way to what holds. */
        boolean stands(int x, int y, int z) {
            lost(x, y, z);
            return held.contains(Ground.key(x, y, z));
        }

        /** All that is joined to the place, if nothing there holds; null if something does, nothing is there, or it was asked before. */
        @Nullable LongOpenHashSet lost(int x, int y, int z) {
            long from = Ground.key(x, y, z);
            if (not.at(x, y, z) || !holds(cells.at(x, y, z)) || held.contains(from) || hangs.contains(from)) return null;
            // emptying a table once large takes as long as filling it
            if (way.size() > 4096) way = new LongOpenHashSet();
            else way.clear();
            open.clear();
            onto.clear();
            if (this.from.size() > 4096) this.from = new Long2LongOpenHashMap();
            else this.from.clear();
            way.add(from);
            open.add(from);
            boolean stands = false, rubble = false;
            long last = from;
            while (!open.isEmpty() && !stands) {
                long p = open.popLong();
                int px = Ground.x(p), py = Ground.y(p), pz = Ground.z(p);
                stands = way.size() > WHOLE || firm.at(px, py, pz);
                last = p;
                boolean lies = loose.at(px, py, pz);
                rubble |= lies;
                // down is the last of the sides, so the first to be gone on by
                for (int k = 17; k >= 0 && !stands; k--) {
                    int[] o = k < 6 ? SIDE[k == 0 ? 5 : k - 1] : EDGE[k - 6];
                    int nx = px + o[0], ny = py + o[1], nz = pz + o[2];
                    long q = Ground.key(nx, ny, nz);
                    Stuff c = cells.at(nx, ny, nz);
                    if (c != Stuff.UNKNOWN && !(o[0] == 0 && o[1] < 0 && o[2] == 0) && (lies || loose.at(nx, ny, nz))) continue;
                    if (hangs.contains(q)) {
                        onto.add(q);
                        continue;
                    }
                    stands = c == Stuff.UNKNOWN || held.contains(q);
                    if (!stands && holds(c) && !not.at(nx, ny, nz) && way.add(q)) {
                        open.add(q);
                        this.from.put(q, p);
                    }
                }
            }
            if (!stands) hangs.addAll(way);
            else if (!rubble) held.addAll(way);
            // what bears a heap is not borne by it: only the way itself is known to hold
            else for (long p = last; ; p = this.from.get(p)) {
                held.add(p);
                if (p == from) break;
            }
            if (!stands) for (long p : way) sizes.put(p, way.size());
            return stands ? null : way;
        }
    }

    /** Of a place as it is now: whether it is as it was before the event, neither rubble nor built since. */
    public interface Kept {
        boolean at(int x, int y, int z);
    }

    /**
     * What this fall left without a hold: asked once all is still, of all that stands beside what has gone, whoever was to hold it, the ground, the building beyond the look.
     * The way to the land is looked for in the world as it is now, and for what has none in the world as it was before the event ({@code was}): what had none then either
     * hung there, and holds itself and what lies on it. Empty: everything stands. {@code rubble}: what lies loose now; {@code more}: places emptied beside those of the look, by {@link #gone};
     * walked as they lie, so nothing asked here may change them or this frame.
     */
    public LongOpenHashSet hangs(Cells now, Cells was, Kept kept, Kept rubble, LongLinkedOpenHashSet more, @Nullable Consumer<String> tells) {
        // in place: a long fall asks this again and again, of a hundred thousand places by then
        Beside ask = new Beside(now, was, kept, rubble, tells);
        for (var i = more.iterator(); i.hasNext(); ) {
            long p = i.nextLong();
            ask.at(Ground.x(p), Ground.y(p), Ground.z(p));
        }
        gone(ask);
        return ask.done();
    }

    /**
     * Adds the places this look has emptied. Leaves held nothing: what stands beside those that went has lost no hold. Each place once, where it was first added: a look has in it what went before it as well,
     * and to ask beside a place again answers nothing new.
     */
    public void gone(LongLinkedOpenHashSet to) {
        gone((px, py, pz) -> to.add(Ground.key(px, py, pz)));
    }

    private void gone(Place to) {
        for (int i = 0; i < n; i++) if (!here[i] && holds(stuff[i])) to.at(x[i], y[i], z[i]);
    }

    /**
     * The half of a span that has lost its foot and hangs on the end of the look alone, where the reach ended: places beyond, x, y, z of each, that stand on no foot of their own. The other half is to be
     * looked at as well, or this one would hang on it whatever it bears. Empty: there is none.
     */
    public IntArrayList halves(Cells now) {
        IntArrayList to = new IntArrayList();
        if (halves == null) {
            // asked first when something went already: how it stood is told by all bonds there were
            boolean[] own = footed(true);
            IntArrayList all = new IntArrayList();
            for (int i = 0; i < n; i++) if (fixed[i] && why[i] == ENDS && own[i] && (x[i] == rim[0] || z[i] == rim[1] || x[i] == rim[2] || z[i] == rim[3])) all.add(i);
            halves = all.toIntArray();
        }
        if (halves.length == 0) return to;
        boolean[] own = footed(false);
        Ground land = new Ground(now, NOTHING).in(Scratch.own());
        for (int i : halves) if (here[i] && !own[i]) for (int[] o : SIDE) {
            int px = x[i] + o[0], py = y[i] + o[1], pz = z[i] + o[2];
            if (o[1] != 0 || px >= rim[0] && pz >= rim[1] && px <= rim[2] && pz <= rim[3] || !holds(now.at(px, py, pz)) || stands(now, land, px, py, pz)) continue;
            to.add(px);
            to.add(py);
            to.add(pz);
        }
        land.done();
        return to;
    }

    /** What has a way to the ground within the look; {@code before}: had one. */
    private boolean[] footed(boolean before) {
        Scratch room = Scratch.own();
        boolean[] seen = room.marks(0, n);
        int[] q = room.used(0, n);
        int t = 0;
        for (int i = 0; i < n; i++) if ((before || here[i]) && fixed[i] && why[i] != ENDS) {
            seen[i] = true;
            q[t++] = i;
        }
        for (int k = 0; k < t; k++) for (int c = first[q[k]]; c < first[q[k] + 1]; c++) {
            int e = bonds[c], j = a[e] == q[k] ? b[e] : a[e];
            if (seen[j] || !before && !on[e] || fixed[j] && !before && !here[j]) continue;
            seen[j] = true;
            q[t++] = j;
        }
        return seen;
    }

    /** The same beside any places a fall has emptied, {@code x, y, z} each. */
    public static LongOpenHashSet beside(Cells now, Cells was, Kept kept, Kept rubble, int[] at, @Nullable Consumer<String> tells) {
        Beside ask = new Beside(now, was, kept, rubble, tells);
        for (int i = 0; i < at.length; i += 3) ask.at(at[i], at[i + 1], at[i + 2]);
        return ask.done();
    }

    /** Takes emptied places one by one, in an order that is part of the answer, and gathers in {@link #all} what has no hold beside them. */
    private static final class Beside implements Place {
        final LongOpenHashSet all = new LongOpenHashSet();
        private final LongOpenHashSet left = new LongOpenHashSet();
        /** Each cell is asked for many times, and a running fall answers slower than notes of it. */
        private final Shot now, was;
        private final Ground land, old;
        private final Hold hold, held;
        private final Kept kept;
        @Nullable private final Consumer<String> tells;

        Beside(Cells now, Cells was, Kept kept, Kept rubble, @Nullable Consumer<String> tells) {
            Scratch room = Scratch.own();
            this.now = new Shot(now, room);
            this.was = new Shot(was, room);
            land = new Ground(this.now, NOTHING, BOTTOM, WIDE).in(room).landAlone();
            old = new Ground(this.was, NOTHING, BOTTOM, WIDE).in(room);
            hold = new Hold(this.now, land::lies, NOWHERE, rubble::at);
            held = new Hold(this.was, (px, py, pz) -> old.what(px, py, pz) == Ground.LAND, NOWHERE, NOWHERE);
            this.kept = kept;
            this.tells = tells;
        }

        LongOpenHashSet done() {
            land.done();
            old.done();
            now.done();
            was.done();
            return all;
        }

        @Override
        public void at(int x, int y, int z) {
            for (int k = 0; k < 18; k++) {
                int[] o = k < 6 ? SIDE[k] : EDGE[k - 6];
                LongOpenHashSet more = hold.lost(x + o[0], y + o[1], z + o[2]);
                if (more == null) continue;
                // what lies on something that hangs on is left with it
                boolean on = false;
                for (int q = 0; q < hold.onto.size() && !on; q++) on = left.contains(hold.onto.getLong(q));
                if (!on && !hung(more, old, held, kept)) {
                    all.addAll(more);
                    continue;
                }
                left.addAll(more);
                if (tells != null) tells.accept(more.size() + " blocks have no way to the land and hung before, one beside " + x + " " + y + " " + z + ": left");
            }
        }
    }

    /**
     * An island hung there though a bridge joined it to the land. Of anything else that hung, what is left of it hangs on, but not a crumb: a chain broken off a floating town was
     * held by the town.
     */
    private static boolean hung(LongOpenHashSet part, Ground old, Hold was, Kept kept) {
        for (long p : part) {
            int x = Ground.x(p), y = Ground.y(p), z = Ground.z(p);
            if (kept.at(x, y, z) && (old.what(x, y, z) == Ground.FLOATS || !was.stands(x, y, z) && part.size() * CRUMB >= was.sizes.get(p))) return true;
        }
        return false;
    }

    /** Places of {@link #hangs}, for {@link #around}: {@code to} takes x, y, z of each. */
    public static void each(LongOpenHashSet places, Place to) {
        for (long p : places) to.at(Ground.x(p), Ground.y(p), Ground.z(p));
    }

    public interface Place {
        void at(int x, int y, int z);
    }

    /** Column by column from below: a column lies together in memory, which is the way the load goes. */
    private static Frame of(Cells cells, Ground ground, LongArrayList at, LongOpenHashSet ends, Store store) {
        int x0 = Integer.MAX_VALUE, y0 = x0, z0 = x0, x1 = Integer.MIN_VALUE, y1 = x1, z1 = x1, t = at.size();
        if (t == 0) return new Frame(cells, ground, 0, new int[0], new int[0], new int[0], 0, 0, 0, 1, 1, 1, NOTHING, store);
        for (long p : at) {
            x0 = Math.min(x0, Ground.x(p));
            y0 = Math.min(y0, Ground.y(p));
            z0 = Math.min(z0, Ground.z(p));
            x1 = Math.max(x1, Ground.x(p));
            y1 = Math.max(y1, Ground.y(p));
            z1 = Math.max(z1, Ground.z(p));
        }
        int w = x1 - x0 + 1, h = y1 - y0 + 1, d = z1 - z0 + 1;
        int[] q = Scratch.own().used(0, t), px = store.ints(t), py = store.ints(t), pz = store.ints(t);
        for (int i = 0; i < t; i++) q[i] = Ground.y(at.getLong(i)) - y0 + h * (Ground.z(at.getLong(i)) - z0 + d * (Ground.x(at.getLong(i)) - x0));
        Arrays.sort(q, 0, t);
        for (int i = 0; i < t; i++) {
            py[i] = q[i] % h + y0;
            pz[i] = q[i] / h % d + z0;
            px[i] = q[i] / h / d + x0;
        }
        return new Frame(cells, ground, t, px, py, pz, x0, y0, z0, w, h, d, ends, store);
    }

    static final int[][] SIDE = {{1, 0, 0}, {0, 0, 1}, {0, 1, 0}, {-1, 0, 0}, {0, 0, -1}, {0, -1, 0}};
    private static final int[] UP = SIDE[2];
    /** Blocks that touch along an edge alone hold each other too: roofs in the game are such stairs. */
    static final int[][] EDGE = {{0, 1, 1}, {0, 1, -1}, {1, 1, 0}, {-1, 1, 0}, {1, 0, 1}, {1, 0, -1}, {0, -1, -1}, {0, -1, 1}, {-1, -1, 0}, {1, -1, 0}, {-1, 0, -1}, {-1, 0, 1}};

    private Frame(Cells cells, Ground ground, int n, int[] x, int[] y, int[] z, int x0, int y0, int z0, int w, int h, int d, LongOpenHashSet ends, Store store) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.x0 = x0;
        this.y0 = y0;
        this.z0 = z0;
        this.w = w;
        this.h = h;
        this.d = d;
        this.n = n;
        this.store = store;
        stuff = new Stuff[n];
        traits = store.bytes(n);
        here = store.marks(n);
        fixed = store.marks(n);
        why = store.bytes(n);
        touched = store.marks(n);
        torn = store.marks(n);
        lost = store.marks(n);
        left = store.doubles(n);
        push = store.doubles(n);
        felt = store.doubles(n);
        rests = store.doubles(n);
        askew = store.doubles(n);
        far = store.floats(n);
        glazed = store.floats(n);
        lone = store.floats(n);
        up = store.ints(n);
        tall = (h + 63) / 64;
        int words = w * d * tall;
        this.cells = store.longs(words);
        before = store.ints(words);
        Scratch room = Scratch.own();
        double[] even = room.sums(n);
        for (int i = 0; i < n; i++) {
            stuff[i] = cells.at(x[i], y[i], z[i]);
            traits[i] = traits(stuff[i]);
            here[i] = true;
            left[i] = 1;
            up[i] = -1;
            even[i] = Break.uneven(x[i], y[i], z[i]);
            this.cells[tall * (z[i] - z0 + d * (x[i] - x0)) + (y[i] - y0 >> 6)] |= 1L << y[i] - y0;
            torn[i] = cells.loosened(x[i], y[i], z[i]);
            byte is = ground.what(x[i], y[i], z[i]);
            lost[i] = !ground.cut.isEmpty() && ground.cut.contains(Ground.key(x[i], y[i], z[i]));
            if (is != Ground.NONE) fix(i, is == Ground.FLOATS ? HUNG : GROUND);
        }
        for (int k = 1; k < words; k++) before[k] = before[k - 1] + Long.bitCount(this.cells[k - 1]);
        // where the look stopped, the rest of the building goes on: held there; a leaf is held by the wood of the next tree, not by its leaves
        for (int i = 0; i < n; i++) if (!fixed[i]) for (int[] o : SIDE) {
            if (at(x[i] + o[0], y[i] + o[1], z[i] + o[2]) < 0 && !torn[i] && (holds(cells.at(x[i] + o[0], y[i] + o[1], z[i] + o[2])) || ends.contains(Ground.key(x[i], y[i], z[i])))) {
                fix(i, ENDS);
                break;
            }
        }
        int[] tree = trees(room);
        for (int i = 0; i < n; i++) if (tree[i] == OUTSIDE && !fixed[i]) fix(i, ENDS);
        // a wall or a floor has some two bonds a block; the nine there may be would be megabytes for each look
        int size = 2 * n + 64;
        int[] ta = room.used(2, size), tb = room.used(3, size);
        byte[] tk = room.kinds(size);
        int c = 0;
        for (int i = 0; i < n; i++) {
            if (c + 9 > size) {
                size += size / 2;
                ta = room.longer(2, size);
                tb = room.longer(3, size);
                tk = room.kinds(size);
            }
            for (int k = 0; k < 3; k++) {
                int j = at(x[i] + SIDE[k][0], y[i] + SIDE[k][1], z[i] + SIDE[k][2]);
                if (j < 0 || fixed[i] && fixed[j] || k < 2 && torn[i] != torn[j] || tree[i] != tree[j] && (tree[i] != 0 && tree[j] != 0)) continue;
                ta[c] = i;
                tb[c] = j;
                if (k == 2) up[i] = c;
                tk[c++] = (byte) (k == 2 ? 2 : 0);
            }
            for (int k = 0; k < 6; k++) {
                int[] o = EDGE[k];
                int j = at(x[i] + o[0], y[i] + o[1], z[i] + o[2]);
                if (j < 0 || fixed[i] && fixed[j] || torn[i] != torn[j] || tree[i] != tree[j] && (tree[i] != 0 && tree[j] != 0)) continue;
                boolean corner = o[0] != 0 && at(x[i] + o[0], y[i], z[i]) >= 0 || o[1] != 0 && at(x[i], y[i] + o[1], z[i]) >= 0 || o[2] != 0 && at(x[i], y[i], z[i] + o[2]) >= 0;
                if (corner) continue;
                ta[c] = i;
                tb[c] = j;
                tk[c++] = 1;
            }
        }
        m = c;
        a = store.ints(m);
        b = store.ints(m);
        kind = store.bytes(m);
        System.arraycopy(ta, 0, a, 0, m);
        System.arraycopy(tb, 0, b, 0, m);
        System.arraycopy(tk, 0, kind, 0, m);
        on = store.marks(m);
        Arrays.fill(on, 0, m, true);
        stiff = store.doubles(m);
        bears = store.doubles(m);
        hangs = store.doubles(m);
        first = store.ints(n + 1);
        for (int e = 0; e < m; e++) {
            first[a[e] + 1]++;
            first[b[e] + 1]++;
        }
        for (int i = 0; i < n; i++) first[i + 1] += first[i];
        bonds = store.ints(2 * m);
        int[] fill = room.used(0, n);
        System.arraycopy(first, 0, fill, 0, n);
        for (int e = 0; e < m; e++) {
            bonds[fill[a[e]]++] = e;
            bonds[fill[b[e]]++] = e;
            stiff[e] = whole(e);
        }
        seat = store.ints(n);
        weighs = store.doubles(n);
        for (int i = 0; i < n; i++) weighs[i] = stuff[i].hold().weight();
        u = store.doubles(n);
        hang(cells, ground.cut, room);
        // what each of these finds the others do not ask for
        apart(n, () -> limits(even), () -> (poise = new Poise(this)).next(true), this::reaches);
        // nobody has to take a block for these to go
        changed |= !ground.cut.isEmpty();
    }

    /** What every bond bears, by the load before the event. */
    private void limits(double[] even) {
        solve(LAST, 1e-7);
        for (int e = 0; e < m; e++) {
            double f = stiff[e] * (u[b[e]] - u[a[e]]), k = Math.min(even[a[e]], even[b[e]]);
            Stuff.Hold i = stuff[a[e]].hold(), j = stuff[b[e]].hold();
            if (kind[e] == 2) {
                bears[e] = (Math.min(i.crush(), j.crush()) / 4 + STANDING * Math.max(0, f)) * k;
                hangs[e] = (Math.min(i.pull(), j.pull()) + HANGING * Math.max(0, -f)) * k;
            } else if (stuff[a[e]].form() == Stuff.Form.CROWN || stuff[b[e]].form() == Stuff.Form.CROWN) bears[e] = Math.min(i.shear(), j.shear()) + 1.2 * Math.abs(f);
            else bears[e] = (Math.min(i.shear(), j.shear()) + STANDING * Math.abs(f) + RUBS * Math.min(above(a[e]), above(b[e]))) * k;
        }
        // uneven strength never makes a bond give under what it bore
        for (int e = 0; e < m; e++) {
            double bore = Math.abs(stiff[e] * (u[b[e]] - u[a[e]])) * EASE * 1.03;
            bears[e] = Math.max(bears[e], bore);
            if (kind[e] == 2) hangs[e] = Math.max(hangs[e], bore);
        }
    }

    /** How far everything stands from what holds it before the event. */
    private void reaches() {
        ways();
        wayWas = store.ints(n);
        System.arraycopy(ways.way, 0, wayWas, 0, n);
        rootWas = store.ints(n);
        Arrays.fill(rootWas, 0, n, -1);
        for (int i = 0; i < n; i++) root(i, rootWas);
        boolean[] spanned = spanned();
        for (int i = 0; i < n; i++) {
            far[i] = Math.max(far[i], way(i) / (float) WAY);
            glazed[i] = Math.max(glazed[i], glassy.way[i] / (float) WAY);
            // what hung in the air hangs on
            lone[i] = spanned[i] && !Float.isInfinite(far[i]) ? 0 : far[i];
        }
    }

    /** Stiffness of a bond that has not given. */
    private double whole(int e) {
        Stuff.Hold i = stuff[a[e]].hold(), j = stuff[b[e]].hold();
        boolean slight = slight(a[e]) || slight(b[e]);
        double k = kind[e] == 2 ? (slight ? 2 : 2 * UPRIGHT) * i.stiffUp() * j.stiffUp() / (i.stiffUp() + j.stiffUp()) : 2 * i.stiffSide() * j.stiffSide() / (i.stiffSide() + j.stiffSide());
        return slight ? k * IDLE : k;
    }

    private static final int OUTSIDE = -1;

    /**
     * To which wood each block of a crown belongs, the nearest through leaves, so a felled tree does not hang on its neighbours: numbers
     * from 1 for the wood of the look with its leaves, {@link #OUTSIDE} for leaves of a tree beyond it, 0 for all else.
     */
    private int[] trees(Scratch room) {
        int[] tree = room.ints(0, n), q = room.used(1, n);
        int t = 0, trees = 0;
        boolean[] crown = room.marks(0, n);
        for (int i = 0; i < n; i++) crown[i] = stuff[i].form() == Stuff.Form.CROWN;
        for (int i = 0; i < n; i++) if (crown[i]) for (int s = 0; s < 18; s++) {
            int[] o = s < 6 ? SIDE[s] : EDGE[s - 6];
            int j = at(x[i] + o[0], y[i] + o[1], z[i] + o[2]);
            if (j < 0 || crown[j] || tree[j] != 0 || fixed[j]) continue;
            // all that is joined to this wood
            trees++;
            int[] w = new int[]{j};
            int c = 1;
            tree[j] = trees;
            for (int k = 0; k < c; k++) for (int e = 0; e < 18; e++) {
                int[] d = e < 6 ? SIDE[e] : EDGE[e - 6];
                int v = at(x[w[k]] + d[0], y[w[k]] + d[1], z[w[k]] + d[2]);
                if (v < 0 || crown[v] || fixed[v] || tree[v] != 0) continue;
                tree[v] = trees;
                if (c == w.length) w = Arrays.copyOf(w, c * 2);
                w[c++] = v;
            }
        }
        for (int i = 0; i < n; i++) if (crown[i]) {
            for (int k = 0; k < 18; k++) {
                int[] o = k < 6 ? SIDE[k] : EDGE[k - 6];
                int j = at(x[i] + o[0], y[i] + o[1], z[i] + o[2]);
                if (j >= 0 && !crown[j] && tree[j] != 0) {
                    tree[i] = tree[j];
                    break;
                }
            }
            if (tree[i] == 0 && fixed[i]) tree[i] = OUTSIDE;
            if (tree[i] != 0) q[t++] = i;
        }
        for (int k = 0; k < t; k++) for (int c = 0; c < 18; c++) {
            int[] o = c < 6 ? SIDE[c] : EDGE[c - 6];
            int j = at(x[q[k]] + o[0], y[q[k]] + o[1], z[q[k]] + o[2]);
            if (j < 0 || !crown[j] || tree[j] != 0) continue;
            tree[j] = tree[q[k]];
            q[t++] = j;
        }
        return tree;
    }

    /** What had no way to the ground before the event: an island is its own ground, all else hangs where it hung ({@link #hold}). */
    private void hang(Cells cells, LongOpenHashSet cut, Scratch room) {
        boolean[] seen = room.marks(0, n);
        int[] q = room.used(0, n);
        int t = 0;
        for (int i = 0; i < n; i++) if (fixed[i]) {
            seen[i] = true;
            q[t++] = i;
        }
        flood(q, t, seen);
        for (int i = 0; i < n; i++) if (!seen[i]) {
            seen[i] = true;
            q[0] = i;
            t = flood(q, 1, seen);
            // it hung in the air before, however far that is
            for (int k = 0; k < t; k++) far[q[k]] = glazed[q[k]] = Float.POSITIVE_INFINITY;
            int[] part = Arrays.copyOf(q, t);
            if (!cut.isEmpty() && cut.contains(Ground.key(x[i], y[i], z[i]))) continue;
            hung.add(part);
            if (island(cells, part)) continue;
            hold(part);
        }
    }

    /** One block near the middle of every {@link #HELD} blocks each way: all the load of a large deck through one block would be more than any hole beside it leaves room for. */
    private void hold(int[] part) {
        int ax = Integer.MAX_VALUE, az = ax, bx = Integer.MIN_VALUE, bz = bx;
        for (int i : part) {
            ax = Math.min(ax, x[i]);
            az = Math.min(az, z[i]);
            bx = Math.max(bx, x[i]);
            bz = Math.max(bz, z[i]);
        }
        int wide = (bx - ax) / HELD + 1, deep = (bz - az) / HELD + 1;
        double[] mx = new double[wide * deep], my = mx.clone(), mz = mx.clone(), near = mx.clone();
        int[] many = new int[wide * deep], best = many.clone();
        for (int i : part) {
            int c = (x[i] - ax) * wide / (bx - ax + 1) * deep + (z[i] - az) * deep / (bz - az + 1);
            mx[c] += x[i];
            my[c] += y[i];
            mz[c] += z[i];
            many[c]++;
        }
        Arrays.fill(near, Double.MAX_VALUE);
        for (int i : part) {
            int c = (x[i] - ax) * wide / (bx - ax + 1) * deep + (z[i] - az) * deep / (bz - az + 1);
            double away = sq(x[i] - mx[c] / many[c]) + sq(y[i] - my[c] / many[c]) + sq(z[i] - mz[c] / many[c]);
            if (away >= near[c]) continue;
            near[c] = away;
            best[c] = i;
        }
        for (int c = 0; c < many.length; c++) if (many[c] > 0) fix(best[c], HUNG);
    }

    private void fix(int i, byte by) {
        fixed[i] = true;
        why[i] = by;
    }

    /** Holds the land of a part that floats, the lowest thing in its column: what a house on it has of plain stone is not land. */
    private boolean island(Cells cells, int[] part) {
        Arrays.sort(part);
        boolean any = false, low = false;
        for (int k = 0; k < part.length; k++) {
            int i = part[k], under = k > 0 ? part[k - 1] : -1;
            boolean column = under >= 0 && x[under] == x[i] && z[under] == z[i];
            low = stuff[i].natural() && (!column || low && y[under] == y[i] - 1);
            if (!low || !land(cells, x[i], y[i], z[i])) continue;
            fix(i, HUNG);
            any = true;
        }
        return any;
    }

    /** From now on every part let go says why. */
    public void tells() {
        by = new byte[n];
    }

    private void cut(int e, By how) {
        on[e] = false;
        altered.add(e);
        changed = cut = swayed = parted = true;
        touched[a[e]] = touched[b[e]] = true;
        frayed(a[e]);
        frayed(b[e]);
        if (by != null) by[a[e]] = by[b[e]] = (byte) (how.ordinal() + 1);
    }

    private void frayed(int i) {
        // who begins from the beginning asks for none of them
        if (poise != null) moved.add(i);
        if (ways != null) frayed.add(i);
        if (footing != null) untied.add(i);
    }

    /** How many blocks of the part lost a bond by what, and the first of them. */
    private @Nullable String why(int[] part) {
        if (by == null) return null;
        int[] many = new int[By.values().length];
        int one = -1;
        for (int i : part) if (by[i] > 0) {
            many[by[i] - 1]++;
            if (one < 0) one = i;
        }
        StringBuilder s = new StringBuilder();
        for (By how : By.values()) if (many[how.ordinal()] > 0) s.append(how.name().toLowerCase(Locale.ROOT)).append(' ').append(many[how.ordinal()]).append(", ");
        return one < 0 ? "nothing seen" : s + "first at " + x[one] + " " + y[one] + " " + z[one];
    }

    boolean pane(int i) {
        return (traits[i] & PANE) != 0;
    }

    /** A pane, a door, a carpet, a torch; a fence is a post of its own. */
    boolean slight(int i) {
        return (traits[i] & SLIGHT) != 0;
    }

    boolean solid(int i) {
        return (traits[i] & SOLID) != 0;
    }

    /** What the ways ask of every block at every step, beside each other in memory. */
    private static byte traits(Stuff s) {
        boolean pane = s.form() == Stuff.Form.PANE;
        return (byte) ((pane ? PANE : 0) | (pane || s.form() == Stuff.Form.LOOSE && s.hold().weight() == 0 ? SLIGHT : 0) | (s.solid() ? SOLID : 0));
    }

    /** Load on the block from the one over it. */
    private double above(int i) {
        return up[i] < 0 ? 0 : Math.max(0, stiff[up[i]] * (u[b[up[i]]] - u[i]));
    }

    private static double sq(double v) {
        return v * v;
    }

    /** Node standing at the place, -1 if none. */
    public int at(int px, int py, int pz) {
        int i = px - x0, j = py - y0, k = pz - z0;
        if (i < 0 || j < 0 || k < 0 || i >= w || j >= h || k >= d) return -1;
        int at = tall * (k + d * i) + (j >> 6);
        long word = cells[at], bit = 1L << j;
        if ((word & bit) == 0) return -1;
        int node = before[at] + Long.bitCount(word & bit - 1);
        return here[node] ? node : -1;
    }

    // ---- what happens to it ----

    /** The block is gone. False if it was not a part. */
    public boolean remove(int px, int py, int pz) {
        int i = at(px, py, pz);
        if (i < 0) return false;
        take(i);
        return true;
    }

    private void take(int i) {
        here[i] = false;
        frayed(i);
        dead++;
        gone.add(i);
        swayed = parted = true;
        // a load half worked out is of another building now
        changed |= solving;
        anew |= solving;
        solving = false;
        push[i] = felt[i] = 0;
        for (int k = first[i]; k < first[i + 1]; k++) {
            int e = bonds[k];
            if (on[e]) cut(e, By.GONE);
        }
    }

    /** Heat, water: share of the strength of the whole block that is left; more than was left changes nothing, 0 takes it away. */
    public void weaken(int px, int py, int pz, double share) {
        int i = at(px, py, pz);
        if (i < 0 || share >= left[i]) return;
        if (share <= 0) {
            take(i);
            return;
        }
        double k = share / left[i];
        left[i] = share;
        touched[i] = changed = cut = swayed = true;
        frayed(i);
        for (int q = first[i]; q < first[i + 1]; q++) {
            bears[bonds[q]] *= k;
            hangs[bonds[q]] *= k;
        }
    }

    /** A blow or a weight from above for the next step, in block weights; the largest of one step counts. */
    public void press(int node, double load) {
        if (here[node] && load > push[node]) {
            if (push[node] == 0) pressed.add(node);
            push[node] = load;
            changed = true;
        }
    }

    /** A step is over: what was pressed since the last one was pressed at once. */
    public void moment() {
        now++;
        if (pressed.isEmpty()) return;
        int[] nodes = pressed.toIntArray();
        double[] load = new double[nodes.length];
        for (int k = 0; k < nodes.length; k++) {
            load[k] = push[nodes[k]];
            push[nodes[k]] = 0;
        }
        pressed.clear();
        waits.add(new Moment(now, nodes, load));
    }

    /** Rubble came to rest on the block, or left it again (negative): its weight stays until then. */
    public void rest(int node, double weight) {
        if (!here[node]) return;
        rests[node] = Math.max(0, rests[node] + weight);
        changed = true;
    }

    /**
     * Takes over what the bonds of a former look at the same building bear and have suffered: what {@link #hangs} has found is looked at again, and must not
     * find the damage of the first one to be how the building always stood. Not the rubble on it: some of that is a part now and weighs by itself.
     */
    public void inherit(Frame old) {
        stale = true;
        for (int e = 0; e < m; e++) {
            int i = old.at(x[a[e]], y[a[e]], z[a[e]]), j = old.at(x[b[e]], y[b[e]], z[b[e]]);
            if (i < 0 || j < 0 || old.fixed[i] && old.fixed[j]) continue;
            for (int k = old.first[i]; k < old.first[i + 1]; k++) {
                int f = old.bonds[k];
                if (old.a[f] != i || old.b[f] != j) continue;
                stiff[e] = old.stiff[f];
                bears[e] = old.bears[f];
                hangs[e] = old.hangs[f];
                on[e] = old.on[f];
            }
        }
        for (int i = 0; i < n; i++) {
            int j = old.at(x[i], y[i], z[i]);
            if (j < 0) continue;
            left[i] = old.left[j];
            // answered by no load yet
            push[i] = old.felt[j];
            if (push[i] > 0) pressed.add(i);
            askew[i] = old.askew[j];
            // what was ground had no way to go: how far it is now is how far it always was
            far[i] = old.fixed[j] ? Math.max(far[i], old.far[j]) : old.far[j];
            lone[i] = old.fixed[j] ? Math.max(lone[i], old.lone[j]) : old.lone[j];
            glazed[i] = old.fixed[j] ? Math.max(glazed[i], old.glazed[j]) : old.glazed[j];
            touched[i] |= old.touched[j];
            if (by != null && old.by != null) by[i] = old.by[j];
            // where the former look ended nothing need stand any more; how this one ends is known from what stands beyond
            // and what was ground is so only while it is joined to the land; an island is one for good
            fixed[i] = !torn[i] && !lost[i] && (why[i] == ENDS || old.fixed[j] && (old.why[j] == HUNG || why[i] == GROUND || old.why[j] == GROUND && why[i] == HUNG));
            if (fixed[i] && why[i] != ENDS) why[i] = old.why[j] == ENDS ? GROUND : old.why[j];
        }
        // a part cut off since the former look did not hang when that began
        for (int[] part : hung) {
            boolean known = false, hangs = false;
            for (int i : part) {
                int j = old.at(x[i], y[i], z[i]);
                known |= j >= 0;
                // or was too large an island to be told from land
                hangs |= j >= 0 && old.fixed[j] && old.why[j] != ENDS;
            }
            if (known && !hangs) for (int i : part) if (why[i] == HUNG) fixed[i] = false;
        }
        waits(old);
        forget();
        waited = old.waited;
        changed = cut = swayed = parted = true;
    }

    /** Somebody has put this there since the fall began: it never bore what stood over the place, and stands as it is. */
    public void built(int px, int py, int pz) {
        int i = at(px, py, pz);
        if (i >= 0) askew[i] = Double.POSITIVE_INFINITY;
    }

    /** Blows no load has answered yet go on waiting. */
    private void waits(Frame old) {
        moment();
        old.moment();
        for (Moment o : old.waits) {
            int[] nodes = new int[o.nodes.length];
            double[] load = new double[nodes.length];
            int c = 0;
            for (int k = 0; k < nodes.length; k++) {
                int j = o.nodes[k], i = at(old.x[j], old.y[j], old.z[j]);
                if (i < 0) continue;
                nodes[c] = i;
                load[c++] = o.load[k];
            }
            waits.add(new Moment(now + o.at - old.now, Arrays.copyOf(nodes, c), Arrays.copyOf(load, c)));
        }
    }

    /**
     * Takes over what a former look at the same building has done to it, for one that was built from how it stood when the fall began: so its bonds are measured by the load they bore then, and nothing
     * is by where the former look happened to end. Bonds that gave have given, those that broke between two blocks are broken, what is weak is weak.
     */
    public void suffered(Frame old) {
        stale = true;
        for (int e = 0; e < m; e++) {
            int i = old.at(x[a[e]], y[a[e]], z[a[e]]), j = old.at(x[b[e]], y[b[e]], z[b[e]]);
            if (i < 0 || j < 0) continue;
            for (int k = old.first[i]; k < old.first[i + 1]; k++) {
                int f = old.bonds[k];
                if (old.a[f] != i || old.b[f] != j) continue;
                stiff[e] = old.stiff[f];
                on[e] = old.on[f];
            }
        }
        for (int i = 0; i < n; i++) {
            int j = old.at(x[i], y[i], z[i]);
            if (j < 0) continue;
            if (old.left[j] < left[i]) weaken(x[i], y[i], z[i], old.left[j]);
            // answered by no load yet
            push[i] = old.felt[j];
            if (push[i] > 0) pressed.add(i);
            touched[i] |= old.touched[j];
            if (by != null && old.by != null) by[i] = old.by[j];
        }
        waits(old);
        waited = old.waited;
        forget();
        changed = cut = swayed = parted = true;
    }

    /**
     * What the former look left at rest stands, whatever is found by working out its load again: bonds that gave are right at their limit, and a hair more would start a fall
     * nothing has caused. Asked after {@link #suffered} and {@link #rest}, if the former look was {@link #quiet}, before anything new is taken. What hangs on nothing is held
     * for this one sum, it is let go all the same. An overload past {@link #HAIR} is no matter of counting: something else took a support meanwhile, and that is judged.
     */
    public void stood() {
        Scratch room = Scratch.own();
        boolean[] held = room.marks(0, n), seen = room.marks(1, n);
        System.arraycopy(fixed, 0, held, 0, n);
        System.arraycopy(fixed, 0, seen, 0, n);
        int[] q = room.used(0, n);
        int t = 0;
        for (int i = 0; i < n; i++) if (fixed[i]) q[t++] = i;
        flood(q, t, seen);
        for (int i = 0; i < n; i++) fixed[i] |= !seen[i];
        stale = true;
        solve(LAST, 1e-7);
        System.arraycopy(held, 0, fixed, 0, n);
        stale = true;
        for (int e = 0; e < m; e++) if (on[e]) {
            double f = stiff[e] * (u[b[e]] - u[a[e]]), over = Math.abs(f);
            double[] limit = kind[e] == 2 && f < 0 ? hangs : bears;
            if (over > limit[e] && over <= limit[e] * HAIR) limit[e] = over;
        }
    }

    /** Nothing will change until something new happens. */
    public boolean quiet() {
        return !changed && !solving;
    }

    /**
     * Whether anything gave for what was taken: a block let go or crushed; of a building that goes on past the look a bond that yielded or broke too. Most of those only hand their load on and nothing comes of
     * it, but there it may go to the end of the look, which bears what the rest of the building would not.
     */
    public boolean gave() {
        if (!loose.isEmpty() || !crushed.isEmpty()) return true;
        if (goesOn == null) {
            // one that was cut short ends inside its reach
            goesOn = n >= MOST;
            for (int i = 0; i < n && !goesOn; i++) goesOn = atEnd(i);
        }
        for (int e = 0; goesOn && e < m; e++) if (on[e] ? stiff[e] != whole(e) : here[a[e]] && here[b[e]]) return true;
        return false;
    }

    /**
     * Whether the rest of the building beside this look still has a way to the land of its own, so that what it holds here is held: as {@link #beyond} asks it of a new one. A place beside it that is empty
     * now is for the caller to know. {@code rubble}: what lies loose, and holds nothing.
     */
    public boolean held(Cells world, Kept rubble) {
        Cells now = new Shot(world);
        Ground land = new Ground(now, NOTHING);
        Hold hold = new Hold(now, (px, py, pz) -> land.is(px, py, pz) || now.at(px, py, pz) == Stuff.UNKNOWN, (px, py, pz) -> at(px, py, pz) >= 0, rubble::at);
        for (int i = 0; i < n; i++) if (here[i] && fixed[i] && why[i] != HUNG) for (int k = 0; k < 18; k++) {
            int[] o = k < 6 ? SIDE[k] : EDGE[k - 6];
            int px = x[i] + o[0], py = y[i] + o[1], pz = z[i] + o[2];
            if (at(px, py, pz) >= 0 || rubble.at(px, py, pz)) continue;
            hold.lost(px, py, pz);
            if (hold.hangs.contains(Ground.key(px, py, pz))) return false;
        }
        return true;
    }

    /** Held by nothing but the end of the look where its reach ends. */
    private boolean atEnd(int i) {
        return fixed[i] && why[i] == ENDS && (x[i] == rim[0] || z[i] == rim[1] || x[i] == rim[2] || z[i] == rim[3]);
    }

    /** All is at rest, and something that lost its hold is now held from the end of the look alone: how far the real hold is, a pier far beyond it, this look cannot tell. Half of what breaks it off is enough to ask: the real way is longer. */
    public boolean leans() {
        if (!Boolean.TRUE.equals(goesOn)) return false;
        ways();
        int[] root = Scratch.own().used(0, n);
        Arrays.fill(root, 0, n, -1);
        for (int i = 0; i < n; i++) {
            if (!here[i] || way(i) == Integer.MAX_VALUE || way(i) <= (far[i] + FARTHER / 2) * WAY) continue;
            root(i, root);
            if (atEnd(root[i])) return true;
        }
        return false;
    }

    /** Something happened to the block or beside it. */
    public boolean touched(int node) {
        return touched[node];
    }

    /** Held by the ground or by what lies outside the look. */
    public boolean held(int node) {
        return fixed[node];
    }

    public boolean stands(int node) {
        return here[node];
    }

    /** {@code dt} seconds: bonds give and break, balance is checked, what lost its way to the ground is let go. False: nothing to do. */
    public boolean step(double dt) {
        moment();
        if (quiet()) return false;
        // one half worked out is done anew, and whole
        solving = anew = false;
        waited = 0;
        begin();
        solve(LAST, KNOWN);
        give(dt);
        return true;
    }

    /**
     * The same in portions, for who must not wait: a large building's load takes several calls of at most {@code work} blocks times rounds, and its bonds give when
     * it is known. What happens meanwhile is seen by the next load; if it changed the building, this one starts again from where it came to.
     */
    public boolean step(double dt, long work) {
        moment();
        long since = System.nanoTime();
        if (!solving) {
            if (!changed) {
                if (rest > 0) rest--;
                if (v != null && ++still > STILL) idle();
                return false;
            }
            still = 0;
            if (rest > 0) {
                rest--;
                // what hangs on nothing does not wait for an answer
                release(null);
                return true;
            }
            begin();
            since = System.nanoTime();
            load();
            solving = true;
        }
        waited += dt;
        // a building that changes all the time would never get its answer: begun anew, it is worked out to the end after a while
        int rounds = anew && waited > .2 ? LAST : (int) Math.max(8, work / Math.max(1, n));
        boolean known = rounds(rounds, LAST, KNOWN);
        nsLoad += System.nanoTime() - since;
        if (!known) return true;
        solving = false;
        // not all it took to know it: a bond overloaded just now must not give at once, and how much falls would depend on how long the counting took
        double took = Math.min(waited, .1);
        waited = 0;
        anew = false;
        rest = (int) Math.min(PAST / 2, (long) n * round / work);
        give(took);
        return true;
    }

    /** All is still: its next load begins at once. */
    public void rested() {
        rest = 0;
    }

    private void begin() {
        changed = false;
        double[] tip = null;
        if (swayed) {
            swayed = false;
            tip = balance();
        }
        release(tip);
        if (cut) {
            cut = false;
            if (sag()) release(null);
        }
        feel();
    }

    /** Takes from the blows that wait what the next load is to answer: in each square those of its hardest moment, and what has waited too long and is more than its own block bears ({@link #PAST}). */
    private void feel() {
        // of a load begun anew the blows are still to be answered
        for (int i = 0; i < n; i++) if (felt[i] > 0) return;
        int[] hardest = new int[(w / APART + 1) * (d / APART + 1)];
        double[] most = new double[hardest.length], sum = new double[hardest.length];
        for (int k = 0; k < waits.size(); k++) {
            Moment o = waits.get(k);
            Arrays.fill(sum, 0);
            for (int c = 0; c < o.nodes.length; c++) if (here[o.nodes[c]]) sum[square(o.nodes[c])] += o.load[c];
            for (int q = 0; q < sum.length; q++) if (sum[q] > most[q]) {
                most[q] = sum[q];
                hardest[q] = k;
            }
        }
        for (int k = 0; k < waits.size(); k++) {
            Moment o = waits.get(k);
            boolean late = now - o.at > PAST;
            for (int c = 0; c < o.nodes.length; c++) {
                int i = o.nodes[c];
                if (here[i] && (late && o.load[c] > borne(i) || hardest[square(i)] == k)) felt[i] = Math.max(felt[i], o.load[c]);
            }
        }
        // what a block bears now it need not bear once more: a piece that lies on it presses in every step
        waits.removeIf(o -> {
            if (now - o.at > PAST) return true;
            boolean any = false;
            for (int c = 0; c < o.nodes.length; c++) {
                if (!here[o.nodes[c]] || o.load[c] <= felt[o.nodes[c]] * HAIR) o.load[c] = 0;
                any |= o.load[c] > 0;
            }
            return !any;
        });
    }

    /** What the bonds of a block bear together of a weight on it. */
    private double borne(int i) {
        double all = 0;
        for (int k = first[i]; k < first[i + 1]; k++) if (on[bonds[k]]) all += bonds[k] == up[i] ? hangs[bonds[k]] : bears[bonds[k]];
        return all;
    }

    private int square(int i) {
        return (z[i] - z0) / APART * (w / APART + 1) + (x[i] - x0) / APART;
    }

    /** The load is known: what it is too much for gives, breaks, is let go. */
    private void give(double dt) {
        boolean over = false, pushed = false, known = off >= 0 && off <= KNOWN * all;
        int from = crushed.size();
        for (IntArrayList some : known ? strained() : new IntArrayList[0]) for (int c = 0; c < some.size(); c++) {
            int e = some.getInt(c);
            double f = stiff[e] * (u[b[e]] - u[a[e]]), bearable = kind[e] == 2 && f < 0 ? hangs[e] : bears[e], q = Math.abs(f) / bearable;
            if (q <= EASE) continue;
            over = true;
            double most = kind[e] != 2 ? SHEARS : f > 0 ? CRUSHES : TEARS;
            if (Math.abs(f) / stiff[e] * whole(e) / bearable <= most) {
                // gives no faster than it can be seen to: ten a second halve it
                stiff[e] /= Math.min(q, 1 + 10 * dt);
                altered.add(e);
                continue;
            }
            cut(e, felt[a[e]] + felt[b[e]] + rests[a[e]] + rests[b[e]] > 0 ? By.BLOW : By.LOAD);
            if (kind[e] == 2 && f > 0) {
                int i = Break.hash(x[a[e]], y[a[e]], z[a[e]] + e) < .5 ? a[e] : b[e];
                if (!fixed[i]) crushed.add(i);
            }
        }
        for (int k = crushed.size() - 1; k >= from; k--) {
            if (here[crushed.get(k)]) take(crushed.get(k));
            else crushed.remove(k);
        }
        for (int i = 0; i < n; i++) if (felt[i] > 0) {
            felt[i] = 0;
            pushed = true;
        }
        release(null);
        // a load taken off again must be solved once more, and a blow that waits has its turn
        changed |= over | pushed | !waits.isEmpty();
    }

    /** Bonds that bear all they can or more, hardly any, in their order: what one of them does now changes no other's load before the next. */
    private IntArrayList[] strained() {
        IntArrayList[] all = new IntArrayList[Split.parts(m, MANY)];
        Split.each(m, MANY, (from, to, part) -> {
            IntArrayList some = all[part] = new IntArrayList();
            for (int e = from; e < to; e++) if (on[e]) {
                double f = stiff[e] * (u[b[e]] - u[a[e]]);
                if (!(Math.abs(f) < (kind[e] == 2 && f < 0 ? hangs[e] : bears[e]))) some.add(e);
            }
        });
        return all;
    }

    private int flood(int[] q, int t, boolean[] seen) {
        for (int k = 0; k < t; k++) for (int c = first[q[k]]; c < first[q[k] + 1]; c++) {
            int e = bonds[c];
            if (!on[e]) continue;
            int j = a[e] == q[k] ? b[e] : a[e];
            if (!seen[j]) {
                seen[j] = true;
                q[t++] = j;
            }
        }
        return t;
    }

    private void release(double[] tip) {
        if (!parted) return;
        int[] none = adrift();
        if (none.length == 0) {
            parted = false;
            return;
        }
        Scratch room = Scratch.own();
        int[] q = room.used(0, n);
        boolean[] seen = room.marks(0, n);
        for (int i : none) if (!seen[i]) {
            seen[i] = true;
            q[0] = i;
            int[] part = Arrays.copyOf(q, flood(q, 1, seen));
            boolean tips = false;
            String why = why(part);
            for (int v : part) {
                take(v);
                tips |= tip != null && v == (int) tip[0];
            }
            loose.add(new Loose(part, tips ? tip[1] : 0, tips ? tip[2] : 0, why));
        }
        parted = false;
    }

    /** All that has no way to the ground, in the order of its numbers. */
    int[] adrift() {
        int[] none;
        if (footing == null) none = (footing = new Footing(this)).all();
        else none = footing.lost(untied);
        untied.clear();
        return none;
    }

    // ---- load: conjugate gradients; the preconditioner solves columns exactly and what goes from column to column in large ({@link Coarse}) ----

    private void solve(int most, double fine) {
        load();
        rounds(most, most, fine);
    }

    /** What stands and what it carries now. */
    private void load() {
        round = 0;
        if (stale || dead * 8 > live || altered.size() * 8 > n) lay();
        else if (v == null) fill();
        else alter();
        altered.clear();
        gone.clear();
        blocks();
        try (Split.Crew crew = new Split.Crew(blocks)) {
            times(crew, v, ap);
            double[] sums = this.sums;
            crew.each(blocks, (k, to, part) -> {
                double sum = 0;
                for (int i = block[k]; i < block[k + 1]; i++) {
                    if (dg[i] <= 0) {
                        v[i] = r[i] = 0;
                        continue;
                    }
                    int b = who[i];
                    double f = weighs[b] + felt[b] + rests[b];
                    if (f != carries[i]) {
                        carries[i] = f;
                        weight[i] = f * f / dg[i];
                    }
                    sum += weight[i];
                    r[i] = f - ap[i];
                }
                sums[k] = sum;
            });
            all = sum(blocks);
            if (crew.alone && coarse != null) coarse.clear();
            double[] rest = crew.alone && coarse != null ? coarse.r : null;
            crew.each(blocks, (k, to, number) -> up(block[k], block[k + 1], 0, rest));
            off = answer(crew);
        }
        System.arraycopy(s, 0, p, 0, live);
    }

    /** Blocks in a part of the rounds. */
    private static final int BLOCK = 1 << 13;
    /** Where the parts begin, each with the foot of a column: a column's answer goes through all of it. */
    private int[] block = new int[1];
    private int blocks;
    /** One of each part, added up in their order, whoever has worked it out. */
    private double[] sums = new double[1];

    private void blocks() {
        int most = live / BLOCK + 2;
        if (block.length < most) {
            block = new int[most];
            sums = new double[most];
        }
        blocks = 0;
        for (int at = 0; at < live; ) {
            block[blocks++] = at;
            at = Math.min(live, at + BLOCK);
            while (at < live && ky[at - 1] > 0) at++;
        }
        block[blocks] = live;
    }

    private double sum(int parts) {
        double sum = 0;
        for (int k = 0; k < parts; k++) sum += sums[k];
        return sum;
    }

    /** All of it, close together. */
    private void lay() {
        // until it is done: the memory may be full
        stale = true;
        dead = live = 0;
        for (int i = 0; i < n; i++) if (here[i]) live++;
        // a fall loses some blocks in every step: what was large enough for them is for those that are left, until it is about twice as much
        if (who == null || who.length > 2 * live) {
            giveBack();
            int[] last = who;
            who = null;
            store.back(last);
            who = store.ints(live);
        }
        int c = 0;
        for (int i = 0; i < n; i++) if (here[i]) {
            seat[i] = c;
            who[c++] = i;
        } else u[i] = 0;
        // what is gone lacks nothing
        for (int i = 0; i < n; i++) if (!here[i]) seat[i] = live;
        fill();
        stale = false;
    }

    /** The room of the loads. */
    private void giveBack() {
        store.back(v, r, p, ap, dg, s, lo, piv, base, ky, kx, kz, carries, weight, jx, jz, ix, iz, part, again);
        v = r = p = ap = dg = s = lo = piv = base = ky = kx = kz = carries = weight = null;
        jx = jz = ix = iz = part = null;
        again = null;
    }

    /** Nothing is to be worked out for a while: only the order of the blocks is kept, by which all else is made again as it was. */
    public void idle() {
        giveBack();
        if (coarse != null) coarse.leave();
        coarse = null;
        edge = ea = eb = new int[0];
        ek = new double[0];
    }

    /**
     * Nobody asks this look any more, once and for all: the next one takes its arrays ({@link Store}), and those that find no place there are taken by the collector in its next short pause. A look that has
     * grown old and is only dropped points at them until all of the old memory was gone through: a gigabyte of dead looks filled the memory in a raid, and the game stood still for half a second.
     */
    public void leave() {
        idle();
        store.back(x, y, z, before, a, b, first, bonds, up, seat, who, wayWas, rootWas, cells, traits, why, kind, here, fixed, touched, torn, lost, on);
        store.back(left, push, rests, askew, stiff, hangs, bears, u, weighs, felt, share, far, glazed, lone);
        x = y = z = before = a = b = first = bonds = up = seat = who = wayWas = rootWas = null;
        stuff = null;
        cells = null;
        traits = why = kind = by = null;
        here = fixed = touched = torn = lost = on = null;
        left = push = rests = askew = stiff = hangs = bears = u = weighs = felt = share = null;
        far = glazed = lone = null;
        forget();
    }

    /** What is kept of ways, footing and balance is begun anew when next asked for. */
    private void forget() {
        if (ways != null) ways.leave();
        if (glassy != null) glassy.leave();
        if (footing != null) footing.leave();
        ways = glassy = null;
        footing = null;
        poise = null;
    }

    /** What the load works with, from the bonds as they are now, every block in its place; one that is gone since the places were given weighs nothing there and holds nothing. */
    private void fill() {
        if (v == null) {
            r = store.doubles(live + 1);
            p = store.doubles(live + 1);
            ap = store.doubles(live + 1);
            ky = store.doubles(live + 1);
            kx = store.doubles(live + 1);
            kz = store.doubles(live + 1);
            dg = store.doubles(live);
            s = store.doubles(live);
            lo = store.doubles(live);
            piv = store.doubles(live);
            base = store.doubles(live);
            carries = store.doubles(live);
            weight = store.doubles(live);
            jx = store.ints(live);
            jz = store.ints(live);
            ix = store.ints(live);
            iz = store.ints(live);
            part = store.ints(live);
            again = store.marks(live);
            if (coarse == null) coarse = Coarse.of(n, x, y, z, m, a, b, store);
            // last: it tells that the others are there, and the memory may have been full
            v = store.doubles(live + 1);
        }
        edges = 0;
        for (int q = 0; q < live; q++) {
            int i = who[q];
            if (!here[i]) u[i] = 0;
            dg[q] = base[q] = ground(i);
            part[q] = coarse == null ? 0 : coarse.of(i);
            carries[q] = Double.NaN;
            v[q] = u[i];
        }
        v[live] = p[live] = r[live] = 0;
        Arrays.fill(ky, 0, live + 1, 0);
        Arrays.fill(kx, 0, live + 1, 0);
        Arrays.fill(kz, 0, live + 1, 0);
        Arrays.fill(jx, 0, live, live);
        Arrays.fill(jz, 0, live, live);
        Arrays.fill(ix, 0, live, live);
        Arrays.fill(iz, 0, live, live);
        for (int e = 0; e < m; e++) if (on[e]) {
            int i = seat[a[e]], j = seat[b[e]];
            dg[i] += stiff[e];
            dg[j] += stiff[e];
            if (kind[e] == 1) {
                if (edges == edge.length) {
                    int more = Math.max(64, edges * 2);
                    edge = Arrays.copyOf(edge, more);
                    ea = Arrays.copyOf(ea, more);
                    eb = Arrays.copyOf(eb, more);
                    ek = Arrays.copyOf(ek, more);
                }
                edge[edges] = e;
                ea[edges] = i;
                eb[edges] = j;
                ek[edges++] = stiff[e];
            } else if (kind[e] == 2) ky[i] = stiff[e];
            else if (x[a[e]] != x[b[e]]) {
                jx[i] = j;
                ix[j] = i;
                kx[i] = stiff[e];
            } else {
                jz[i] = j;
                iz[j] = i;
                kz[i] = stiff[e];
            }
        }
        for (int i = 0; i < live; i++) column(i);
        if (coarse != null) coarse.load(this::tight, this::ground);
    }

    /** For {@link #coarse}: a bond as it is now, and the hold of the ground. */
    private double tight(int e) {
        return on[e] ? stiff[e] : 0;
    }

    private double ground(int i) {
        return here[i] ? hold(i) : 0;
    }

    /** What the ground gives the block. */
    private double hold(int i) {
        return fixed[i] ? 3 * UPRIGHT * stuff[i].hold().stiffUp() : 0;
    }

    /** The column's exact answer up to this block; the bond under it, if there is one, is of the block before: columns are ordered from below. */
    private void column(int i) {
        double under = i > 0 ? ky[i - 1] : 0;
        lo[i] = under > 0 && dg[i - 1] > 0 ? under / piv[i - 1] : 0;
        piv[i] = dg[i] > 0 ? dg[i] - lo[i] * under : 1;
        if (piv[i] < 1e-9 * Math.max(1e-9, dg[i])) piv[i] = Math.max(1e-9, dg[i]);
    }

    /** Only what has changed since the last load, in its old place: what is gone weighs nothing there and holds nothing. */
    private void alter() {
        boolean over = false;
        for (int c = 0; c < altered.size(); c++) {
            int e = altered.getInt(c), i = seat[a[e]], j = seat[b[e]];
            double k = tight(e);
            if (kind[e] == 2) ky[i] = k;
            else if (kind[e] == 1) over = true;
            else if (x[a[e]] != x[b[e]]) kx[i] = k;
            else kz[i] = k;
            if (coarse != null) coarse.changed(e);
            redo(i);
            redo(j);
        }
        for (int i : gone) redo(seat[i]);
        for (int c = 0; over && c < edges; c++) ek[c] = on[edge[c]] ? stiff[edge[c]] : 0;
        for (int c = 0; c < redo.size(); c++) {
            int q = redo.getInt(c), i = who[q];
            again[q] = false;
            if (!here[i]) {
                u[i] = v[q] = base[q] = 0;
                if (coarse != null && fixed[i]) coarse.bared(i);
            }
            dg[q] = base[q];
            for (int k = first[i]; k < first[i + 1]; k++) if (on[bonds[k]]) dg[q] += stiff[bonds[k]];
            carries[q] = Double.NaN;
        }
        for (int c = 0; c < redo.size(); c++) {
            int q = redo.getInt(c);
            column(q);
            while (q + 1 < live && ky[q] > 0) column(++q);
        }
        redo.clear();
        if (coarse != null) coarse.alter(this::tight, this::ground);
    }

    private void redo(int q) {
        if (again[q]) return;
        again[q] = true;
        redo.add(q);
    }

    /**
     * A step of {@code al} on the way {@link #p}, and the first half of the columns' exact answer to what is lacking then, from their feet; {@code rest}: what each part of the building lacks of it, added up
     * on the way by one who works alone, else null.
     */
    private void up(int from, int to, double al, double @Nullable [] rest) {
        double[] u = v, r = this.r, p = this.p, ap = this.ap, s = this.s, lo = this.lo;
        int[] part = this.part;
        double under = 0;
        for (int i = from; i < to; i++) {
            u[i] += al * p[i];
            double q = r[i] - al * ap[i];
            r[i] = q;
            s[i] = under = q + (lo[i] != 0 ? lo[i] * under : 0);
            if (rest != null) rest[part[i]] += q;
        }
    }

    /** The preconditioner's second half, the columns' and that of the building seen from afar. Gives how far off the load is. */
    private double answer(Split.Crew crew) {
        double[] r = this.r, s = this.s, sums = this.sums;
        int[] part = this.part, block = this.block;
        int[] seat = this.seat;
        crew.each(blocks + (coarse == null || crew.alone ? 0 : coarse.parts()), (k, to, number) -> {
            if (k < blocks) down(block[k], block[k + 1]);
            else coarse.gather(k - blocks, r, seat);
        });
        if (coarse != null) coarse.solve(crew);
        double[] u = coarse == null ? null : coarse.u;
        crew.each(blocks, (k, to, number) -> {
            double far = 0;
            for (int i = block[k], end = block[k + 1]; i < end; i++) {
                double q = u == null ? s[i] : (s[i] += u[part[i]]);
                far += r[i] * q;
            }
            sums[k] = far;
        });
        return sum(blocks);
    }

    /** At most {@code now} rounds of {@code most}. True: the load is known. */
    private boolean rounds(int now, int most, double fine) {
        double[] u = v, p = this.p, ap = this.ap, s = this.s;
        int[] block = this.block;
        double rz = off;
        boolean known = true;
        if (round < most && rz > fine * all) try (Split.Crew crew = new Split.Crew(blocks)) {
            for (; round < most && rz > fine * all; round++) {
                if (now-- == 0) {
                    known = false;
                    break;
                }
                double al = rz / times(crew, p, ap);
                if (crew.alone && coarse != null) coarse.clear();
                double[] rest = crew.alone && coarse != null ? coarse.r : null;
                crew.each(blocks, (k, to, number) -> up(block[k], block[k + 1], al, rest));
                double next = answer(crew), be = next / rz;
                rz = next;
                crew.each(blocks, (k, to, part) -> {
                    for (int i = block[k], end = block[k + 1]; i < end; i++) p[i] = s[i] + be * p[i];
                });
            }
        }
        off = rz;
        // one that is begun anew goes on from where it came to
        for (int i = 0; i < live; i++) this.u[who[i]] = u[i];
        return known;
    }

    /** For tests: a load is being worked out in portions, and the share of the last one that was still missing when the bonds were judged by it. */
    boolean solving() {
        return solving;
    }

    double unknown() {
        return all > 0 ? off / all : 0;
    }

    /** The second half of the columns' exact answer, from their tops. */
    private void down(int from, int to) {
        double above = 0, by = 0;
        double[] s = this.s, piv = this.piv, lo = this.lo;
        for (int i = to - 1; i >= from; i--) {
            s[i] = above = s[i] / piv[i] + (by != 0 ? by * above : 0);
            by = lo[i];
        }
    }

    /**
     * What the ground and the bonds give; the sum of both, place by place. With helpers each block asks those beside it, or two would write into one place; alone each bond is gone over once and
     * told to both its blocks, for a sixth less. What is added is the same in the same order, to the last bit.
     */
    private double times(Split.Crew crew, double[] of, double[] out) {
        double[] kx = this.kx, ky = this.ky, kz = this.kz, base = this.base, sums = this.sums;
        int[] jx = this.jx, jz = this.jz, ix = this.ix, iz = this.iz, block = this.block;
        if (crew.alone) {
            for (int i = 0; i < live; i++) out[i] = base[i] * of[i];
            for (int k = 0; k < blocks; k++) {
                double sum = 0, here = of[block[k]], under = 0;
                for (int i = block[k], end = block[k + 1]; i < end; i++) {
                    double over = of[i + 1], fx = kx[i] * (here - of[jx[i]]), fz = kz[i] * (here - of[jz[i]]), up = ky[i] * (here - over), all = out[i] - under + fx + fz + up;
                    out[jx[i]] -= fx;
                    out[jz[i]] -= fz;
                    out[i] = all;
                    sum += here * all;
                    under = up;
                    here = over;
                }
                sums[k] = sum;
            }
        } else crew.each(blocks, (k, to, part) -> {
            double sum = 0, here = of[block[k]], under = 0;
            for (int i = block[k], end = block[k + 1]; i < end; i++) {
                double over = of[i + 1], up = ky[i] * (here - over);
                int bx = ix[i], bz = iz[i];
                double all = base[i] * here - kx[bx] * (of[bx] - here) - kz[bz] * (of[bz] - here) - under + kx[i] * (here - of[jx[i]]) + kz[i] * (here - of[jz[i]]) + up;
                out[i] = all;
                sum += here * all;
                under = up;
                here = over;
            }
            sums[k] = sum;
        });
        if (edges == 0) return sum(blocks);
        for (int e = 0; e < edges; e++) {
            double f = ek[e] * (of[ea[e]] - of[eb[e]]);
            out[ea[e]] += f;
            out[eb[e]] -= f;
        }
        crew.each(blocks, (k, to, part) -> {
            double sum = 0;
            for (int i = block[k], end = block[k + 1]; i < end; i++) sum += of[i] * out[i];
            sums[k] = sum;
        });
        return sum(blocks);
    }

    // ---- reach: load counts how much a bond carries, not how far; a block too far from all that holds it, and further than it stood, breaks off ----

    private static final int WAY = Reach.WAY;
    /** Bonds in a part of the work. */
    private static final int MANY = 1 << 15;
    /** So many blocks are gone through sooner than another thread wakes. */
    private static final int FEW = 256;

    /** Things that know nothing of each other, over so many blocks. */
    private static void apart(int blocks, Runnable... things) {
        if (blocks > FEW) Split.all(things);
        else for (Runnable t : things) t.run();
    }

    /**
     * Which part of its reach a step over each block of the run the given one is in takes. Glass and what is no glass are runs of their own: a wall is no deeper for the window over it.
     * The first block after that run; {@code changed}: takes those whose share is another now.
     */
    private int share(int i, @Nullable IntArrayList changed) {
        int j = i;
        while (up[j] >= 0 && on[up[j]] && stuff[j].solid() && stuff[j + 1].solid() && pane(j) == pane(j + 1)) j++;
        double root = REACH * Math.sqrt(j - i + 1);
        for (; i <= j; i++) {
            Stuff.Hold h = stuff[i].hold();
            double is = !stuff[i].solid() ? 0 : Math.sqrt((h.weight() + (stuff[i].form() == Stuff.Form.PLATE ? BORNE : 0)) / (h.pull() * left[i])) / root;
            if (changed != null && share[i] != is) changed.add(i);
            share[i] = is;
        }
        return i;
    }

    /** How many blocks one course of it reaches from what holds it. */
    static double course(Stuff s) {
        return REACH * Math.sqrt(s.hold().pull() / (s.hold().weight() + BORNE));
    }

    void shares() {
        // first let go, then given back: the memory may be full, and what is in two hands is lost to both
        double[] last = share;
        share = null;
        store.back(last);
        share = store.doubles(n);
        for (int i = 0; i < n; ) i = share(i, null);
    }

    /**
     * How far every block is from what holds it, in {@link #WAY}s: over what bears, or over glass where that is all there is. {@link #glassy}: with glass as a hold for all.
     * Were glass one hold among others, a wide floor would count as held by its windows and fall with a few of them.
     */
    void ways() {
        if (ways == null || glassy == null) {
            shares();
            ways = new Reach(this, false, share);
            glassy = new Reach(this, true, share);
            apart(n, ways::all, glassy::all);
        } else {
            for (int k = 0, c = frayed.size(); k < c; k++) {
                int i = frayed.getInt(k);
                while (i > 0 && up[i - 1] >= 0 && on[up[i - 1]] && stuff[i - 1].solid() && stuff[i].solid() && pane(i - 1) == pane(i)) i--;
                share(i, frayed);
            }
            apart(frayed.size(), () -> ways.lost(frayed), () -> glassy.lost(frayed));
        }
        frayed.clear();
    }

    private int way(int i) {
        return ways.way[i] == Integer.MAX_VALUE ? glassy.way[i] : ways.way[i];
    }

    /** The block before it on that way, -1 for none. */
    private int from(int i) {
        return ways.way[i] == Integer.MAX_VALUE ? glassy.from(i) : ways.from(i);
    }

    /**
     * Whether what reaches out here does so alone: a part joined at some way from its holds in which no way from one hold meets that from another on the other side. The nearest hold does not tell: each
     * half of a span cut in its middle is as far from its own pier as before. Told of all that is further out by {@code much} of a reach than it stood alone, and of what is joined to that; null: of none.
     * What is close to a hold does not count. A deck wider than its pier goes on past it to the next span, which is no hold for this one: so a part that does meet another is asked once more, without
     * what lies behind it ({@link #BACK}). It is alone if it met the other half so before the event: the free corner of a deck on posts never did, and stands.
     */
    private boolean @Nullable [] lonely(double much) {
        Scratch room = Scratch.own();
        int[] way = ways.way, q = null, root = null, seen = null;
        boolean[] done = null, lonely = null;
        int asked = 0;
        boolean again = false;
        for (int s = 0; s < n; s++) if (outgrows(s, much)) {
            if (q == null) {
                q = room.used(2, n);
                root = room.used(3, n);
                Arrays.fill(root, 0, n, -1);
                seen = room.ints(4, n);
                done = room.marks(4, n);
            }
            if (done[s]) continue;
            int t = part(s, false, way, root, false, q, seen, ++asked);
            for (int k = 0; k < Math.abs(t); k++) done[q[k]] = true;
            if (t < 0) {
                again = true;
                continue;
            }
            if (lonely == null) lonely = room.marks(3, n);
            for (int k = 0; k < t; k++) lonely[q[k]] = true;
        }
        if (!again) return lonely;
        boolean[] whole = done;
        int[] old = room.used(5, n);
        done = room.marks(5, n);
        for (int s = 0; s < n; s++) if (whole[s] && !done[s] && (lonely == null || !lonely[s]) && outgrows(s, much)) {
            int t = part(s, true, way, root, false, q, seen, ++asked);
            for (int k = 0; k < Math.abs(t); k++) done[q[k]] = true;
            if (t < 0 || part(s, true, wayWas, rootWas, true, old, seen, ++asked) > 0) continue;
            if (lonely == null) lonely = room.marks(3, n);
            for (int k = 0; k < t; k++) lonely[q[k]] = true;
        }
        return lonely;
    }

    /**
     * What is joined to a block at some way from its holds, into {@code q}; {@code onward}: without what lies behind the end of it ({@link #BACK}). How many, less than 0 if it meets what comes from
     * another hold. {@code before}: over all bonds there were.
     */
    private int part(int s, boolean onward, int[] way, int[] root, boolean before, int[] q, int[] seen, int mark) {
        int dx = 0, dz = 0;
        if (onward) {
            int tip = tip(s, way, root, before);
            dx = x[tip] - x[root[tip]];
            dz = z[tip] - z[root[tip]];
        }
        seen[s] = mark;
        q[0] = s;
        int t = 1;
        boolean meets = false;
        for (int k = 0; k < t; k++) for (int c = first[q[k]]; c < first[q[k] + 1]; c++) {
            int e = bonds[c], j = a[e] == q[k] ? b[e] : a[e];
            if (!before && !on[e]) continue;
            if (!meets) {
                if (!before) {
                    root(q[k], root);
                    root(j, root);
                }
                meets = meets(e, way, root);
            }
            if (seen[j] == mark || way[j] < WAY / 2 || way[j] == Integer.MAX_VALUE) continue;
            if (onward) {
                if (!before) root(j, root);
                double jx = x[j] - x[root[j]], jz = z[j] - z[root[j]], dot = jx * dx + jz * dz;
                if (dot < 0 && dot * dot > BACK * BACK * (jx * jx + jz * jz) * (dx * dx + dz * dz)) continue;
            }
            seen[j] = mark;
            q[t++] = j;
        }
        return meets ? -t : t;
    }

    /** Outwards from a block to where no neighbour is farther from the hold, and not over to what comes from another. */
    private int tip(int i, int[] way, int[] root, boolean before) {
        if (!before) root(i, root);
        for (int to = i; ; i = to) {
            for (int c = first[i]; c < first[i + 1]; c++) {
                int e = bonds[c], j = a[e] == i ? b[e] : a[e];
                if (!before && !on[e] || way[j] == Integer.MAX_VALUE || way[j] <= way[to]) continue;
                if (!before) root(j, root);
                if (!meets(e, way, root)) to = j;
            }
            if (to == i) return i;
        }
    }

    private boolean outgrows(int i, double much) {
        int way = ways.way[i];
        if (!here[i] || way <= STUB * WAY || way == Integer.MAX_VALUE || way <= (lone[i] + much) * WAY) return false;
        // what stood right on its hold was no half of a span: a canopy that has lost its post hangs on its wall
        return way > WAY || lone[i] == 0 && far[i] > 0 && !stump(i);
    }

    private boolean stump(int i) {
        int hold = i;
        for (int p = ways.from(i); p >= 0; p = ways.from(p)) hold = p;
        return Math.max(Math.abs(x[i] - x[hold]), Math.abs(z[i] - z[hold])) <= STUMP;
    }

    /** The hold at the end of its way; {@code root}: those known, else -1. */
    private void root(int i, int[] root) {
        int end = i;
        while (root[end] < 0) {
            int p = ways.from(end);
            if (p < 0) root[end] = end;
            else end = p;
        }
        for (int is = root[end]; root[i] < 0; i = ways.from(i)) root[i] = is;
    }

    /**
     * The half of a span, by how a building stood, asked of all together that reaches out from a hold: it was one if most of it leads on to the other hold, and if where it meets the other
     * half is no more than {@link #FANS} times as wide as what bears it, and about as wide as on the whole ({@link #JOINS}). The deck of a bridge is. The floors of a tower with a footbridge at one of them are not, nor a platform with a plank to the
     * next: they stood by themselves, and whoever cuts the footbridge takes nothing from them.
     */
    private boolean[] spanned() {
        // the thread is another one than the look's, maybe
        Scratch room = Scratch.own();
        int[] way = ways.way, root = room.used(0, n), q = room.used(1, n), lead = room.used(2, n);
        Arrays.fill(root, 0, n, -1);
        boolean[] seen = room.marks(0, n), leads = room.marks(1, n), spanned = room.marks(2, n);
        // what is within its reach stands by one hold as well
        for (int s = 0; s < n; s++) if (!seen[s] && way[s] > WAY && way[s] != Integer.MAX_VALUE) {
            seen[s] = true;
            q[0] = s;
            int t = 1, l = 0;
            LongOpenHashSet meets = null, holds = null, columns = new LongOpenHashSet();
            int length = 0;
            for (int k = 0; k < t; k++) {
                int i = q[k];
                columns.add(Ground.key(x[i], 0, z[i]));
                for (int c = first[i]; c < first[i + 1]; c++) {
                    int e = bonds[c], j = a[e] == i ? b[e] : a[e];
                    if (!on[e]) continue;
                    root(i, root);
                    root(j, root);
                    if (meets(e, way, root)) {
                        if (meets == null) {
                            meets = new LongOpenHashSet();
                            holds = new LongOpenHashSet();
                        }
                        if (meets.add(Ground.key(x[i], 0, z[i]))) {
                            length += along(i, way);
                            rim(i, way, holds);
                        }
                        if (!leads[i]) {
                            leads[i] = true;
                            lead[l++] = i;
                        }
                    } else if (!seen[j] && way[j] >= WAY / 2 && way[j] != Integer.MAX_VALUE) {
                        seen[j] = true;
                        q[t++] = j;
                    }
                }
            }
            // as wide as its columns over the length of a way through it
            if (meets == null || holds.size() * FANS < meets.size() || length < JOINS * columns.size()) continue;
            leading(way, leads, lead, l);
            double all = 0, over = 0;
            for (int k = 0; k < t; k++) {
                int i = q[k], b = i;
                all += weighs[i];
                // planks between two beams: their way goes to the beam first and along it, and they are as much of the span as it
                while (b >= 0 && !leads[b] && way[b] * 3 >= way[i] * 2) b = ways.from(b);
                if (b >= 0 && leads[b] && way[b] * 3 >= way[i] * 2) over += weighs[i];
            }
            if (over * 2 >= all) for (int k = 0; k < t; k++) spanned[q[k]] = true;
        }
        return spanned;
    }

    /** Adds the columns round the top of the pier a block is held by. All of them and not those its ways end at: on a pier that stands askew the shortest ways of a whole deck end at one corner. */
    private void rim(int i, int[] way, LongOpenHashSet to) {
        while (way[i] > 0) i = ways.from(i);
        if (to.contains(Ground.key(x[i], 0, z[i]))) return;
        IntArrayList q = new IntArrayList();
        IntOpenHashSet top = new IntOpenHashSet();
        q.add(i);
        top.add(i);
        for (int k = 0; k < q.size() && k < WIDEST; k++) {
            int at = q.getInt(k), sides = 0;
            for (int c = first[at]; c < first[at + 1]; c++) {
                int e = bonds[c], j = a[e] == at ? b[e] : a[e];
                if (!on[e] || kind[e] != 0 || way[j] != 0) continue;
                sides++;
                if (top.add(j)) q.add(j);
            }
            if (sides < 4) to.add(Ground.key(x[at], 0, z[at]));
        }
        to.add(Ground.key(x[i], 0, z[i]));
    }

    /** Steps sideways on its way until that is close to the hold, itself counted. */
    private int along(int i, int[] way) {
        int steps = 1;
        for (int p = ways.from(i); p >= 0 && way[p] >= WAY / 2; i = p, p = ways.from(p)) steps += Math.max(Math.abs(x[i] - x[p]), Math.abs(z[i] - z[p]));
        return steps;
    }

    /** Over which blocks the ways go that lead from a hold to one on the other side: every shortest way, not the one of them that {@link Reach} happened to find first, or the two halves of a deck were not alike. */
    private void leading(int[] way, boolean[] leads, int[] q, int t) {
        for (int k = 0; k < t; k++) {
            int i = q[k];
            for (int c = first[i]; c < first[i + 1]; c++) {
                int e = bonds[c], j = a[e] == i ? b[e] : a[e];
                if (!on[e]) continue;
                boolean plates = stuff[i].solid() && stuff[j].solid();
                // from j to i, as {@link Reach} goes
                if ((stuff[j].solid() || y[i] > y[j]) && !(slight(j) && !slight(i)) && !leads[j] && way[j] != Integer.MAX_VALUE
                        && way[j] + ways.step(j, i, e) == way[i]) {
                    leads[j] = true;
                    q[t++] = j;
                }
                if (kind[e] != 0 || !plates || pane(i) || pane(j)) continue;
                boolean alongX = x[i] != x[j];
                for (int d = first[j]; d < first[j + 1]; d++) {
                    int f = bonds[d], h = a[f] == j ? b[f] : a[f];
                    if (!on[f] || kind[f] != 0 || leads[h] || x[j] != x[h] == alongX || !stuff[h].solid() || pane(h) || way[h] == Integer.MAX_VALUE) continue;
                    if (way[h] + ways.across(h, j, i) != way[i]) continue;
                    leads[h] = true;
                    q[t++] = h;
                }
            }
        }
    }

    /** Over the bond the way from one hold meets that from another on the other side. */
    private boolean meets(int e, int[] way, int[] root) {
        int i = a[e], j = b[e];
        if (way[i] == 0 || way[j] == 0 || way[i] == Integer.MAX_VALUE || way[j] == Integer.MAX_VALUE || root[i] == root[j]) return false;
        double ix = x[root[i]] - x[i], iz = z[root[i]] - z[i], jx = x[root[j]] - x[j], jz = z[root[j]] - z[j];
        double both = ix * jx + iz * jz;
        return both <= 0 ? both < 0 || (ix != 0 || iz != 0) && (jx != 0 || jz != 0) : both * both < PARTS * PARTS * (ix * ix + iz * iz) * (jx * jx + jz * jz);
    }

    /** All blocks, each before the one its way goes through. */
    private int[] inwards(int[] from) {
        Scratch room = Scratch.own();
        int[] out = room.ints(2, n), order = room.ints(3, n);
        for (int i = 0; i < n; i++) if (from[i] >= 0) out[from[i]]++;
        int c = 0;
        for (int i = 0; i < n; i++) if (out[i] == 0) order[c++] = i;
        for (int q = 0; q < c; q++) {
            int p = from[order[q]];
            if (p >= 0 && --out[p] == 0) order[c++] = p;
        }
        return order;
    }

    /** It reaches out alone past its reach, and stood by its other end before: a span that has lost one. */
    private boolean overhangs(int i, boolean @Nullable [] lonely, double much) {
        return lonely != null && lonely[i] && outgrows(i, much);
    }

    /** Glass was the nearer hold, and so much of it is gone. */
    private boolean bared(int i, int[] near, double much) {
        return near[i] != Integer.MAX_VALUE && near[i] > (glazed[i] + much) * WAY;
    }

    /** Cuts off what reaches too far. True: something was cut. */
    private boolean sag() {
        ways();
        int[] near = glassy.way;
        boolean any = false;
        for (int i = 0; i < n && !any; i++) any = goes(i);
        if (!any && lonely(FARTHER) == null) return false;
        // of two ways as long as each other the one that is found from the beginning: where it breaks does not hang on what was cut before
        apart(n, ways::all, glassy::all);
        Scratch room = Scratch.own();
        int[] way = room.used(0, n), from = room.used(1, n);
        for (int i = 0; i < n; i++) {
            way[i] = way(i);
            from[i] = from(i);
        }
        boolean[] lonely = lonely(FARTHER / 2), lost = room.marks(0, n), starts = room.marks(1, n), goes = room.marks(2, n);
        any = false;
        for (int i = 0; i < n; i++) if (goes(i) || overhangs(i, lonely, FARTHER)) {
            any = lost[i] = goes[i] = true;
            // a pane whose neighbours broke comes out of its frame, a carpet off its floor: they take no wall with them
            if (slight(i)) continue;
            starts[i] = true;
            // what meets it there from the other side
            for (int k = first[i]; k < first[i + 1]; k++) if (on[bonds[k]]) {
                int j = a[bonds[k]] == i ? b[bonds[k]] : a[bonds[k]];
                if (way[j] > MEETS * WAY && way[j] != Integer.MAX_VALUE && !slight(j)) starts[j] = true;
            }
        }
        if (!any) return false;
        breaks(way, near, lonely, from, lost, starts, goes);
        for (int e = 0; e < m; e++) if (on[e] && goes[a[e]] != goes[b[e]]) cut(e, By.REACH);
        return changed = cut = true;
    }

    /**
     * Where a span with a part too far out breaks: at the block nearest its hold over which most of what reaches out, by weight times way, has come to be further than it stood.
     * So a floor that lost the wall under its other end breaks where it is held, and whole; a shelf that hung on a window falls alone, the floor it reached over lost nothing.
     */
    private void breaks(int[] way, int[] near, boolean @Nullable [] lonely, int[] from, boolean[] lost, boolean[] starts, boolean[] goes) {
        int[] order = inwards(from);
        // weight and weight times way of all that is held over each block, and of what is further than it stood
        double[] sum = Scratch.own().sums(4 * n);
        final int w = 0, arm = 1, fw = 2, farm = 3;
        for (int q = 0; q < n; q++) {
            int i = order[q], p = from[i];
            if (here[i] && way[i] != Integer.MAX_VALUE) {
                sum[4 * i + w] += weighs[i];
                sum[4 * i + arm] += weighs[i] * way[i];
                if (lost[i] || way[i] > (far[i] + FARTHER / 2) * WAY || bared(i, near, BARED / 2) || overhangs(i, lonely, FARTHER / 2)) {
                    sum[4 * i + fw] += weighs[i];
                    sum[4 * i + farm] += weighs[i] * way[i];
                }
            }
            if (p < 0) continue;
            // a hold counts what reaches out from it there, not from the wall over it
            if (way[i] > 0) {
                sum[4 * p + w] += sum[4 * i + w];
                sum[4 * p + arm] += sum[4 * i + arm];
                sum[4 * p + fw] += sum[4 * i + fw];
                sum[4 * p + farm] += sum[4 * i + farm];
            }
        }
        boolean[] cut = Scratch.own().marks(4, n);
        for (int i = 0; i < n; i++) if (starts[i]) {
            int at = lost[i] ? i : -1;
            for (int k = from[i]; k >= 0 && sum[4 * k + farm] - way[k] * sum[4 * k + fw] > (way[k] == 0 ? CLEAR : .5) * (sum[4 * k + arm] - way[k] * sum[4 * k + w]); k = from[k]) {
                at = k;
                if (way[k] == 0) break;
            }
            if (at >= 0) cut[at] = true;
        }
        // with a block goes all that is held over it; a hold itself stays
        for (int q = n - 1; q >= 0; q--) {
            int i = order[q];
            if (way[i] == 0) continue;
            if (from[i] >= 0 && cut[from[i]]) cut[i] = true;
            if (cut[i] && here[i]) goes[i] = true;
        }
    }

    /** It reaches too far, and further than it stood. */
    private boolean goes(int i) {
        int way = way(i);
        return here[i] && way > WAY && way != Integer.MAX_VALUE && (way > far[i] * WAY * Poise.WORSE && farther(i) || bared(i, glassy.way, BARED));
    }

    /** It, or a block its way goes through, is much further from what holds it than before. */
    private boolean farther(int i) {
        for (; way(i) > 0; i = from(i)) if (way(i) > (far[i] + FARTHER) * WAY) return true;
        return false;
    }

    // ---- balance: what stands above a cut keeps its weight over its own foot and is not too slender, or no worse than it did; only parts the event touched ----

    /** Cuts the foot of one part that must fall over: {a node of it, way x, way z}; null if none. */
    private double @Nullable [] balance() {
        if (poise == null) poise = new Poise(this);
        poise.lost(moved);
        moved.clear();
        Poise.Tip tip = poise.next(false);
        if (tip == null) return null;
        for (int e : tip.part().foot) cut(e, By.BALANCE);
        return new double[]{poise.upper(tip.part().foot[0]), tip.x(), tip.z()};
    }
}
