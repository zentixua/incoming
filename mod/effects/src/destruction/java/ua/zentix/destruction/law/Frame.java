package ua.zentix.destruction.law;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import org.jetbrains.annotations.Nullable;

/**
 * What holds up a building once a part of it is gone. Blocks are nodes, faces they share are bonds, every block's weight flows through
 * the bonds to the ground, more of it the stiffer way. A bond bears its material's floor plus a margin over what it carried
 * <em>before</em> the event, so everything that stood stands, and only what an event touched can go. An overloaded bond gives, then breaks,
 * and its load goes on to the neighbours. What has no way to the ground left is handed out as {@link #loose}.
 * <p>
 * Numbers are game numbers, "not physical": no force has a direction, only an amount. Balance is a separate rule ({@link #balance}).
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
    /** What stands on a foot narrower than its height over this falls over. */
    private static final double SLENDER = 6.5;
    /** What stood askew or slender before the event topples only once it stands this many times worse. */
    private static final double WORSE = 1.15;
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
    /** Two parts of one span meet where both have come this share of their reach. */
    private static final double MEETS = .75;
    /** A block that glass was nearer to than what bears breaks off once its way is this much longer, reaches: a front of glass is gone then, not some windows. */
    private static final double BARED = 1.5;
    /** A span leaves no stub at its hold if this share of what reaches out from there, by weight times way, is lost: what stood on the other side of a post still stands. */
    private static final double CLEAR = .75;
    /** Blocks above a cut that are too low to topple. */
    private static final int LOW = 5;
    /** How far a crown is followed from its wood, blocks: past its own rim, to see where the next tree begins. */
    private static final int CROWN = 6;
    /**
     * Glass, doors, carpets ({@link #slight}) bear what nothing else does: a roof on glass walls stands on them, a floor between piers does not, so a house that loses its
     * windows is the house it was, a tower on a glazed ground floor too. Stiffness of their bonds against their material's; as a hold for what reaches out they count for as far as a step can be, {@link #STEP}, and where there is no other or most of it goes ({@link #BARED}).
     */
    private static final double IDLE = .001;
    /** What hung in the air before is held once in so many blocks. */
    private static final int HELD = 16;
    /** Most standing blocks looked at; a building larger than this is held where the look stopped, if something holds it there. {@link #WHOLE}: with those already gone. */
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
    public final int[] x, y, z;
    public final Stuff[] stuff;
    /** Parts let go since the caller last cleared the list. */
    public final List<Loose> loose = new ArrayList<>();
    /** Blocks ground to dust between two others since the caller last cleared the list. */
    public final List<Integer> crushed = new ArrayList<>();

    /** By what each block lost a bond last, by number of {@link By} and one; null: nobody asks. */
    private byte @Nullable [] by;
    private final int x0, y0, z0, w, h, d;
    private final int[] grid;
    private final boolean[] here, fixed, touched, torn;
    /** What {@link #hangs} found to have lost its hold. */
    private final boolean[] lost;
    /** Why a block is {@link #fixed}. */
    private final byte[] why;
    private static final byte GROUND = 1, ENDS = 2, HUNG = 3;
    /** Parts that had no way to the ground when looked at. */
    private final List<int[]> hung = new ArrayList<>();
    private final double[] left, push, rests;
    /** How badly what is above the block's level stood on its foot before the event. */
    private final double[] askew;
    /** How far the block stood from what holds it before the event, in shares of its reach. */
    private final double[] far;
    /** The same with glass as a hold like others, {@link #STEP} away. */
    private final double[] glazed;
    /** How far it stood out alone, in shares of its reach: 0 for the half of a span. */
    private final double[] lone;
    /** Least and greatest x and z a look could go to. */
    private int[] rim = new int[4];
    /** Blocks held by the end of the look where its reach ends, that stood on a foot within it as well. */
    private int @Nullable [] halves;
    private final int m;
    private final int[] a, b, first, bonds, up;
    private final byte[] kind;
    private final double[] stiff, whole, bears, hangs;
    private final boolean[] on;
    private final double[] u, r, p, ap, dg, s, lo, piv;
    private boolean changed, cut;
    /** Bonds, blocks or what an event touched are not as {@link #balance} last found nothing to fall over, or as {@link #release} left them: pushes and rubble change neither. */
    private boolean swayed = true, parted = true;
    /** What each block gives to the ground under it, 0 for one that is not held; and what it weighs. */
    private final double[] base, weighs;
    /**
     * What stands, for one load, close together in memory: after a fall most blocks and bonds of the look are gone. {@code who}: the block's number; {@code seat}: its
     * place among those that stand; {@code v}: {@link #u} of it. The other vectors of the load are in this order too.
     */
    private int live, bound;
    private final int[] who, seat, la, lb;
    private final double[] ls, v;
    /** The load is being worked out: rounds made, the seconds it took so far, how far off it is and the whole load; pushes that came meanwhile wait for the next one. */
    private boolean solving, anew;
    private int round;
    private double waited, off, all;
    /** The blows that the load being worked out is to answer. */
    private final double[] felt;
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

    private final int[][] levels;
    private final Coarse coarse;
    /** For {@link #coarse}: bonds as they are now, and the hold of the ground. */
    private final double[] tight, ground;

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
        private final Long2ByteOpenHashMap known = new Long2ByteOpenHashMap(), wide = new Long2ByteOpenHashMap();
        /** The run of a column asked for last: top and bottom of what is natural there, and whether it goes down to the land. */
        private final Long2ObjectOpenHashMap<int[]> runs = new Long2ObjectOpenHashMap<>();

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
            known.defaultReturnValue((byte) -1);
            wide.defaultReturnValue((byte) -1);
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
            if (c.loosened(x, y, z) || !land(c, x, y, z) || !cut.isEmpty() && cut.contains(key(x, y, z))) return NONE;
            if (deep(x, y, z)) return LAND;
            byte is = joined(x, y, z);
            return is == LAND && !own(x, y, z) ? NONE : is;
        }

        /** Whether the land goes on from here, sideways or up, over so many blocks, or stands among nothing built. What is narrower is held by the land beside it as a part of it, and may lose it. */
        private boolean own(int x, int y, int z) {
            byte was = wide.get(key(x, y, z));
            if (was >= 0) return was != 0;
            LongOpenHashSet seen = new LongOpenHashSet();
            LongArrayList q = new LongArrayList();
            q.add(key(x, y, z));
            seen.add(key(x, y, z));
            // by its columns: a wall is not the broader for its height
            LongOpenHashSet columns = new LongOpenHashSet();
            columns.add(key(x, 0, z));
            int built = 0;
            for (int k = 0; k < q.size() && columns.size() < BROAD && q.size() < LARGE; k++) {
                int cx = x(q.getLong(k)), cy = y(q.getLong(k)), cz = z(q.getLong(k));
                // its lowest layers are natural and no land by themselves
                if (cy == y && !deep(cx, cy, cz) && built(cx, runs.get(key(cx, 0, cz))[1] - 1, cz)) built++;
                for (int[] o : SIDE) {
                    int nx = cx + o[0], ny = cy + o[1], nz = cz + o[2];
                    if (o[1] == 0 && cy == y && built(nx, ny, nz)) built++;
                    if (ny >= y && land(c, nx, ny, nz) && seen.add(key(nx, ny, nz))) {
                        q.add(key(nx, ny, nz));
                        columns.add(key(nx, 0, nz));
                    }
                }
            }
            byte is = (byte) (columns.size() < BROAD && built * TOUCHED >= columns.size() ? 0 : 1);
            // those higher up may have less round them
            for (int k = 0; k < q.size(); k++) if (y(q.getLong(k)) == y) wide.put(q.getLong(k), is);
            return is != 0;
        }

        private boolean built(int x, int y, int z) {
            Stuff s = c.at(x, y, z);
            return s.form() == Stuff.Form.PLATE && !s.natural();
        }

        private byte joined(int x, int y, int z) {
            byte was = known.get(key(x, y, z));
            if (was >= 0) return was;
            // from here through land, sides and up and down, until it is deep somewhere
            LongOpenHashSet seen = new LongOpenHashSet();
            LongArrayList q = new LongArrayList();
            q.add(key(x, y, z));
            seen.add(key(x, y, z));
            boolean ground = false, vast = false;
            for (int k = 0; k < q.size() && !ground && !vast; k++) for (int[] o : SIDE) {
                int nx = x(q.getLong(k)) + o[0], ny = y(q.getLong(k)) + o[1], nz = z(q.getLong(k)) + o[2];
                long n = key(nx, ny, nz);
                if (seen.contains(n) || !land(c, nx, ny, nz)) continue;
                seen.add(n);
                q.add(n);
                ground = known.get(n) == LAND || deep(nx, ny, nz);
                vast = known.get(n) == VAST || q.size() > large;
                if (ground || vast) break;
            }
            byte is = ground ? LAND : vast ? VAST : floats(q) ? FLOATS : NONE;
            for (int k = 0; k < q.size(); k++) known.put(q.getLong(k), is);
            return is;
        }

        /** Natural material, or what never breaks, all the way down. */
        private boolean deep(int x, int y, int z) {
            long column = key(x, 0, z);
            int[] run = runs.get(column);
            if (run != null && y <= run[0] && y >= run[1]) return run[2] != 0;
            int low = y;
            while (y - low < deep && c.at(x, low, z) != Stuff.UNKNOWN && earth(c.at(x, low - 1, z))) low--;
            boolean land = y - low >= deep || c.at(x, low, z) == Stuff.UNKNOWN;
            runs.put(column, new int[]{y, low, land ? 1 : 0});
            return land;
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
            LongOpenHashSet own = new LongOpenHashSet(mass), met = new LongOpenHashSet();
            LongArrayList q = new LongArrayList(), land = new LongArrayList();
            for (long m : mass) for (int[] o : SIDE) {
                long n = beside(m, o);
                if (o[1] <= 0 && thin(n, own) && met.add(n)) q.add(n);
            }
            for (int k = 0; k < q.size() && ways > 0; k++, ways--) {
                long p = q.getLong(k);
                Stuff under = c.at(x(p), y(p) - 1, z(p));
                if (deep(x(p), y(p), z(p)) || under.form() == Stuff.Form.PLATE && !under.natural()) {
                    land.add(p);
                    continue;
                }
                for (int[] o : SIDE) {
                    long n = beside(p, o);
                    if (thin(n, own) && met.add(n)) q.add(n);
                }
            }
            Long2IntOpenHashMap far = new Long2IntOpenHashMap();
            far.defaultReturnValue(Integer.MAX_VALUE);
            for (long p : land) far.put(p, 0);
            // from the land back to the mass: first all that stands on what is so far, then one step on
            LongArrayList now = land, all = new LongArrayList();
            for (int d = 0; !now.isEmpty(); d++) {
                LongArrayList next = new LongArrayList();
                for (int i = 0; i < now.size(); i++) {
                    long p = now.getLong(i), up = key(x(p), y(p) + 1, z(p));
                    if (far.get(p) < d) continue;
                    if (met.contains(up) && far.get(up) > d) {
                        far.put(up, d);
                        now.add(up);
                    }
                }
                for (long p : now) if (far.get(p) == d) {
                    all.add(p);
                    for (int[] o : SIDE) {
                        long n = beside(p, o);
                        if (o[1] <= 0 && met.contains(n) && far.get(n) > d + 1) {
                            far.put(n, d + 1);
                            next.add(n);
                        }
                    }
                }
                now = next;
            }
            int from = Integer.MAX_VALUE;
            for (long m : mass) for (int[] o : SIDE) {
                int at = o[1] > 0 ? Integer.MAX_VALUE : far.get(beside(m, o));
                if (at != Integer.MAX_VALUE) from = Math.min(from, o[1] < 0 ? at : at + 1);
            }
            if (from == Integer.MAX_VALUE) return 0;
            if (from == 0) return Double.POSITIVE_INFINITY;
            double[] holds = new double[from + 1];
            for (long p : all) if (far.get(p) <= from) for (int[] o : SIDE) if (far.get(beside(p, o)) == far.get(p) - 1) holds[far.get(p)] += bears(p, o);
            for (long m : mass) for (int[] o : SIDE) if (o[1] == 0 && far.get(beside(m, o)) == from - 1) holds[from] += bears(m, o);
            double least = Double.POSITIVE_INFINITY;
            for (int d = 1; d <= from; d++) least = Math.min(least, holds[d]);
            return least;
        }

        /** What a block gives to the one beside or over it that holds it. */
        private double bears(long p, int[] to) {
            long n = beside(p, to);
            Stuff.Hold a = c.at(x(p), y(p), z(p)).hold(), b = c.at(x(n), y(n), z(n)).hold();
            return to[1] > 0 ? Math.min(a.pull(), b.pull()) : Math.min(a.shear(), b.shear());
        }

        private boolean thin(long p, LongOpenHashSet mass) {
            return !mass.contains(p) && !cut.contains(p) && c.at(x(p), y(p), z(p)).natural() && !c.loosened(x(p), y(p), z(p));
        }

        private static long beside(long p, int[] o) {
            return key(x(p) + o[0], y(p) + o[1], z(p) + o[2]);
        }

        private static long key(int x, int y, int z) {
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
        return around(cells, sx, sy, sz, seeds, reach, false, NOTHING);
    }

    /**
     * The same; {@code spans}: also what reaches over that to the next thing that stands on its own foot, no more than as far again. For a span of which one half has gone: the other is to be looked at to its
     * pier. Not before: over a deck on posts far apart it is a look of four times the size, at what nothing has happened to.
     */
    public static Frame around(Cells cells, int[] sx, int[] sy, int[] sz, int seeds, int reach, boolean spans) {
        return around(cells, sx, sy, sz, seeds, reach, spans, NOTHING);
    }

    /** The same after {@link #hangs} has found these to have lost their hold: neither ground nor hung there before, whatever they look like now. */
    public static Frame around(Cells cells, int[] sx, int[] sy, int[] sz, int seeds, int reach, LongOpenHashSet cut) {
        return around(cells, sx, sy, sz, seeds, reach, false, cut);
    }

    private static Frame around(Cells cells, int[] sx, int[] sy, int[] sz, int seeds, int reach, boolean spans, LongOpenHashSet cut) {
        int x0 = Integer.MAX_VALUE, y0 = x0, z0 = x0, x1 = Integer.MIN_VALUE, y1 = x1, z1 = x1;
        for (int i = 0; i < seeds; i++) {
            x0 = Math.min(x0, sx[i]);
            y0 = Math.min(y0, sy[i]);
            z0 = Math.min(z0, sz[i]);
            x1 = Math.max(x1, sx[i]);
            y1 = Math.max(y1, sy[i]);
            z1 = Math.max(z1, sz[i]);
        }
        Ground ground = new Ground(cells, cut);
        if (seeds == 0) return new Frame(cells, ground, new int[0], new int[0], new int[0], 0, 0, 0, 1, 1, 1, NOTHING);
        int far = spans ? 2 * reach : reach;
        x0 -= far;
        z0 -= far;
        x1 += far;
        z1 += far;
        y0 -= UNDER;
        y1 += OVER;
        int w = x1 - x0 + 1, h = y1 - y0 + 1, d = z1 - z0 + 1;
        long[] seen = new long[(w * h * d >> 6) + 1];
        Way way = new Way(), next = new Way();
        IntArrayList all = new IntArrayList();
        int standing = 0;
        LongOpenHashSet ends = new LongOpenHashSet();
        for (int i = 0; i < seeds; i++) for (int k = -1; k < 6; k++) {
            int cx = sx[i] + (k < 0 ? 0 : SIDE[k][0]) - x0, cy = sy[i] + (k < 0 ? 0 : SIDE[k][1]) - y0, cz = sz[i] + (k < 0 ? 0 : SIDE[k][2]) - z0;
            if (cx < 0 || cy < 0 || cz < 0 || cx >= w || cy >= h || cz >= d) continue;
            int id = cy + h * (cz + d * cx);
            if ((seen[id >> 6] >> id & 1) != 0 || !part(cells.at(cx + x0, cy + y0, cz + z0))) continue;
            seen[id >> 6] |= 1L << id;
            all.add(id);
            way.add(id, 0, false);
            if (!cells.gone(cx + x0, cy + y0, cz + z0)) standing++;
        }
        while (!way.at.isEmpty() && standing < MOST && all.size() < WHOLE) {
            while (!way.at.isEmpty() && standing < MOST && all.size() < WHOLE) {
                int id = way.at.popInt(), leafy = way.leafy.popInt(), cy = id % h, cz = id / h % d, cx = id / h / d;
                boolean paved = way.paved.popInt() != 0;
                // the ground is not looked into: it holds
                if (ground.is(cx + x0, cy + y0, cz + z0)) continue;
                boolean over = spans && (cx < reach || cz < reach || cx >= w - reach || cz >= d - reach);
                if (over && stands(cells, ground, cx + x0, cy + y0, cz + z0)) continue;
                // the span goes on where nobody sees; nearer to the event a place that is not known, a claim, bears nothing beside it
                for (int k = 0; over && k < 6; k++) if (SIDE[k][1] == 0 && cells.at(cx + SIDE[k][0] + x0, cy + y0, cz + SIDE[k][2] + z0) == Stuff.UNKNOWN) ends.add(Ground.key(cx + x0, cy + y0, cz + z0));
                boolean crown = cells.at(cx + x0, cy + y0, cz + z0).form() == Stuff.Form.CROWN;
                if (crown && leafy >= CROWN) continue;
                boolean rests = ground.is(cx + x0, cy + y0 - 1, cz + z0);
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
                    seen[j >> 6] |= 1L << j;
                    all.add(j);
                    if (!cells.gone(nx + x0, ny + y0, nz + z0)) standing++;
                    (o[0] == 0 && o[2] == 0 ? way : next).add(j, crown ? leafy + 1 : 0, along);
                }
            }
            Way empty = way;
            way = next;
            next = empty;
        }
        int t = all.size();
        LongArrayList at = new LongArrayList(t);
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
        Frame f = of(cells, ground, at, ends);
        f.rim = new int[]{x0, z0, x1, z1};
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
        final IntArrayList at = new IntArrayList(), leafy = new IntArrayList(), paved = new IntArrayList();

        void add(int id, int steps, boolean along) {
            at.add(id);
            leafy.add(steps);
            paved.add(along ? 1 : 0);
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
            if (!holds(cells.at(x, y, z)) || held.contains(from) || hangs.contains(from) || not.at(x, y, z)) return null;
            // emptying a table once large takes as long as filling it
            if (way.size() > 4096) way = new LongOpenHashSet();
            else way.clear();
            open.clear();
            if (this.from.size() > 4096) this.from = new Long2LongOpenHashMap();
            else this.from.clear();
            way.add(from);
            open.add(from);
            boolean stands = false, rubble = false;
            long last = from;
            while (!open.isEmpty() && !stands) {
                long p = open.popLong();
                int px = Ground.x(p), py = Ground.y(p), pz = Ground.z(p);
                stands = way.size() > MOST || firm.at(px, py, pz);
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
     * hung there, and holds itself and what lies on it. Empty: everything stands. {@code rubble}: what lies loose now; {@code more}: places emptied beside those of the look, {@code x, y, z} each.
     */
    public LongOpenHashSet hangs(Cells now, Cells was, Kept kept, Kept rubble, int[] more, @Nullable Consumer<String> tells) {
        IntArrayList at = new IntArrayList(more);
        gone(at);
        return beside(now, was, kept, rubble, at.toIntArray(), tells);
    }

    /** Adds the places this look has emptied, x, y, z of each. Leaves held nothing: what stands beside those that went has lost no hold. */
    public void gone(IntArrayList to) {
        for (int i = 0; i < n; i++) if (!here[i] && holds(stuff[i])) {
            to.add(x[i]);
            to.add(y[i]);
            to.add(z[i]);
        }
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
        Ground land = new Ground(now, NOTHING);
        for (int i : halves) if (here[i] && !own[i]) for (int[] o : SIDE) {
            int px = x[i] + o[0], py = y[i] + o[1], pz = z[i] + o[2];
            if (o[1] != 0 || px >= rim[0] && pz >= rim[1] && px <= rim[2] && pz <= rim[3] || !holds(now.at(px, py, pz)) || stands(now, land, px, py, pz)) continue;
            to.add(px);
            to.add(py);
            to.add(pz);
        }
        return to;
    }

    /** What has a way to the ground within the look; {@code before}: had one. */
    private boolean[] footed(boolean before) {
        boolean[] seen = new boolean[n];
        int[] q = new int[n];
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
        LongOpenHashSet all = new LongOpenHashSet();
        Ground land = new Ground(now, NOTHING, BOTTOM, WIDE), old = new Ground(was, NOTHING, BOTTOM, WIDE);
        Hold hold = new Hold(now, land::lies, NOWHERE, rubble::at), held = new Hold(was, (px, py, pz) -> old.what(px, py, pz) == Ground.LAND, NOWHERE, NOWHERE);
        for (int i = 0; i < at.length; i += 3) for (int k = 0; k < 18; k++) {
            int[] o = k < 6 ? SIDE[k] : EDGE[k - 6];
            LongOpenHashSet more = hold.lost(at[i] + o[0], at[i + 1] + o[1], at[i + 2] + o[2]);
            if (more == null) continue;
            if (!hung(more, old, held, kept)) all.addAll(more);
            else if (tells != null) tells.accept(more.size() + " blocks have no way to the land and hung before, one beside " + at[i] + " " + at[i + 1] + " " + at[i + 2] + ": left");
        }
        return all;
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
    private static Frame of(Cells cells, Ground ground, LongArrayList at, LongOpenHashSet ends) {
        int x0 = Integer.MAX_VALUE, y0 = x0, z0 = x0, x1 = Integer.MIN_VALUE, y1 = x1, z1 = x1, t = at.size();
        if (t == 0) return new Frame(cells, ground, new int[0], new int[0], new int[0], 0, 0, 0, 1, 1, 1, NOTHING);
        for (long p : at) {
            x0 = Math.min(x0, Ground.x(p));
            y0 = Math.min(y0, Ground.y(p));
            z0 = Math.min(z0, Ground.z(p));
            x1 = Math.max(x1, Ground.x(p));
            y1 = Math.max(y1, Ground.y(p));
            z1 = Math.max(z1, Ground.z(p));
        }
        int w = x1 - x0 + 1, h = y1 - y0 + 1, d = z1 - z0 + 1;
        int[] q = new int[t], px = new int[t], py = new int[t], pz = new int[t];
        for (int i = 0; i < t; i++) q[i] = Ground.y(at.getLong(i)) - y0 + h * (Ground.z(at.getLong(i)) - z0 + d * (Ground.x(at.getLong(i)) - x0));
        Arrays.sort(q);
        for (int i = 0; i < t; i++) {
            py[i] = q[i] % h + y0;
            pz[i] = q[i] / h % d + z0;
            px[i] = q[i] / h / d + x0;
        }
        return new Frame(cells, ground, px, py, pz, x0, y0, z0, w, h, d, ends);
    }

    static final int[][] SIDE = {{1, 0, 0}, {0, 0, 1}, {0, 1, 0}, {-1, 0, 0}, {0, 0, -1}, {0, -1, 0}};
    /** Blocks that touch along an edge alone hold each other too: roofs in the game are such stairs. */
    static final int[][] EDGE = {{0, 1, 1}, {0, 1, -1}, {1, 1, 0}, {-1, 1, 0}, {1, 0, 1}, {1, 0, -1}, {0, -1, -1}, {0, -1, 1}, {-1, -1, 0}, {1, -1, 0}, {-1, 0, -1}, {-1, 0, 1}};

    private Frame(Cells cells, Ground ground, int[] x, int[] y, int[] z, int x0, int y0, int z0, int w, int h, int d, LongOpenHashSet ends) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.x0 = x0;
        this.y0 = y0;
        this.z0 = z0;
        this.w = w;
        this.h = h;
        this.d = d;
        n = x.length;
        stuff = new Stuff[n];
        here = new boolean[n];
        fixed = new boolean[n];
        why = new byte[n];
        touched = new boolean[n];
        torn = new boolean[n];
        lost = new boolean[n];
        left = new double[n];
        push = new double[n];
        felt = new double[n];
        rests = new double[n];
        askew = new double[n];
        far = new double[n];
        glazed = new double[n];
        lone = new double[n];
        up = new int[n];
        grid = new int[w * h * d];
        Arrays.fill(grid, -1);
        double[] even = new double[n];
        for (int i = 0; i < n; i++) {
            stuff[i] = cells.at(x[i], y[i], z[i]);
            here[i] = true;
            left[i] = 1;
            up[i] = -1;
            even[i] = Break.uneven(x[i], y[i], z[i]);
            grid[id(x[i], y[i], z[i])] = i;
            torn[i] = cells.loosened(x[i], y[i], z[i]);
            byte is = ground.what(x[i], y[i], z[i]);
            lost[i] = !ground.cut.isEmpty() && ground.cut.contains(Ground.key(x[i], y[i], z[i]));
            if (is != Ground.NONE) fix(i, is == Ground.FLOATS ? HUNG : GROUND);
        }
        // where the look stopped, the rest of the building goes on: held there; a leaf is held by the wood of the next tree, not by its leaves
        for (int i = 0; i < n; i++) if (!fixed[i]) for (int[] o : SIDE) {
            if (at(x[i] + o[0], y[i] + o[1], z[i] + o[2]) < 0 && !torn[i] && (holds(cells.at(x[i] + o[0], y[i] + o[1], z[i] + o[2])) || ends.contains(Ground.key(x[i], y[i], z[i])))) {
                fix(i, ENDS);
                break;
            }
        }
        int[] tree = trees();
        for (int i = 0; i < n; i++) if (tree[i] == OUTSIDE && !fixed[i]) fix(i, ENDS);
        int[] ta = new int[n * 9], tb = new int[n * 9];
        byte[] tk = new byte[n * 9];
        int c = 0;
        for (int i = 0; i < n; i++) {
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
        a = Arrays.copyOf(ta, m);
        b = Arrays.copyOf(tb, m);
        kind = Arrays.copyOf(tk, m);
        on = new boolean[m];
        Arrays.fill(on, true);
        stiff = new double[m];
        bears = new double[m];
        hangs = new double[m];
        first = new int[n + 1];
        for (int e = 0; e < m; e++) {
            first[a[e] + 1]++;
            first[b[e] + 1]++;
        }
        for (int i = 0; i < n; i++) first[i + 1] += first[i];
        bonds = new int[2 * m];
        int[] fill = Arrays.copyOf(first, n);
        for (int e = 0; e < m; e++) {
            bonds[fill[a[e]]++] = e;
            bonds[fill[b[e]]++] = e;
            Stuff.Hold i = stuff[a[e]].hold(), j = stuff[b[e]].hold();
            stiff[e] = kind[e] == 2 ? (slight(a[e]) || slight(b[e]) ? 2 : 2 * UPRIGHT) * i.stiffUp() * j.stiffUp() / (i.stiffUp() + j.stiffUp()) : 2 * i.stiffSide() * j.stiffSide() / (i.stiffSide() + j.stiffSide());
            if (slight(a[e]) || slight(b[e])) stiff[e] *= IDLE;
        }
        whole = stiff.clone();
        la = new int[m];
        lb = new int[m];
        ls = new double[m];
        who = new int[n];
        seat = new int[n];
        v = new double[n];
        base = new double[n];
        weighs = new double[n];
        for (int i = 0; i < n; i++) weighs[i] = stuff[i].hold().weight();
        u = new double[n];
        r = new double[n];
        p = new double[n];
        ap = new double[n];
        dg = new double[n];
        s = new double[n];
        lo = new double[n];
        piv = new double[n];
        coarse = Coarse.of(n, x, y, z, m, a, b);
        tight = new double[m];
        this.ground = new double[n];
        hang(cells, ground.cut);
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
        int most = 0, least = Integer.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            most = Math.max(most, y[i]);
            least = Math.min(least, y[i]);
        }
        levels = new int[n == 0 ? 0 : most - least + 1][];
        int[] many = new int[levels.length];
        for (int i = 0; i < n; i++) many[y[i] - least]++;
        for (int i = 0; i < many.length; i++) {
            levels[i] = new int[many[i]];
            many[i] = 0;
        }
        for (int i = 0; i < n; i++) levels[y[i] - least][many[y[i] - least]++] = i;
        balance(true);
        int[] way = new int[n], near = new int[n];
        boolean[] spanned = new boolean[n];
        ways(way, near, spanned);
        for (int i = 0; i < n; i++) {
            far[i] = Math.max(far[i], way[i] / (double) WAY);
            glazed[i] = Math.max(glazed[i], near[i] / (double) WAY);
            // what hung in the air hangs on
            lone[i] = spanned[i] && !Double.isInfinite(far[i]) ? 0 : far[i];
        }
        // nobody has to take a block for these to go
        changed |= !ground.cut.isEmpty();
    }

    private static final int OUTSIDE = -1;

    /**
     * To which wood each block of a crown belongs, the nearest through leaves, so a felled tree does not hang on its neighbours: numbers
     * from 1 for the wood of the look with its leaves, {@link #OUTSIDE} for leaves of a tree beyond it, 0 for all else.
     */
    private int[] trees() {
        int[] tree = new int[n], q = new int[n];
        int t = 0, trees = 0;
        boolean[] crown = new boolean[n];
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
    private void hang(Cells cells, LongOpenHashSet cut) {
        boolean[] seen = new boolean[n];
        int[] q = new int[n];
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
            for (int k = 0; k < t; k++) far[q[k]] = glazed[q[k]] = Double.POSITIVE_INFINITY;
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
        changed = cut = swayed = parted = true;
        touched[a[e]] = touched[b[e]] = true;
        if (by != null) by[a[e]] = by[b[e]] = (byte) (how.ordinal() + 1);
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

    private boolean pane(int i) {
        return stuff[i].form() == Stuff.Form.PANE;
    }

    /** A pane, a door, a carpet, a torch; a fence is a post of its own. */
    private boolean slight(int i) {
        return pane(i) || stuff[i].form() == Stuff.Form.LOOSE && stuff[i].hold().weight() == 0;
    }

    /** Load on the block from the one over it. */
    private double above(int i) {
        return up[i] < 0 ? 0 : Math.max(0, stiff[up[i]] * (u[b[up[i]]] - u[i]));
    }

    private static double sq(double v) {
        return v * v;
    }

    private int id(int px, int py, int pz) {
        return py - y0 + h * (pz - z0 + d * (px - x0));
    }

    /** Node standing at the place, -1 if none. */
    public int at(int px, int py, int pz) {
        int i = px - x0, j = py - y0, k = pz - z0;
        return i < 0 || j < 0 || k < 0 || i >= w || j >= h || k >= d ? -1 : grid[j + h * (k + d * i)];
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
        swayed = parted = true;
        // a load half worked out is of another building now
        changed |= solving;
        anew |= solving;
        solving = false;
        grid[id(x[i], y[i], z[i])] = -1;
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
        for (int e = 0; e < m; e++) {
            int i = old.at(x[a[e]], y[a[e]], z[a[e]]), j = old.at(x[b[e]], y[b[e]], z[b[e]]);
            if (i < 0 || j < 0 || old.fixed[i] && old.fixed[j]) continue;
            for (int k = old.first[i]; k < old.first[i + 1]; k++) {
                int f = old.bonds[k];
                if (old.a[f] != i || old.b[f] != j) continue;
                stiff[e] = old.stiff[f];
                whole[e] = old.whole[f];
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
        changed = cut = swayed = parted = true;
    }

    /**
     * What the former look left at rest stands, whatever is found by working out its load again: bonds that gave are right at their limit, and a hair more would start a fall
     * nothing has caused. Asked after {@link #suffered} and {@link #rest}, if the former look was {@link #quiet}, before anything new is taken. What hangs on nothing is held
     * for this one sum, it is let go all the same. An overload past {@link #HAIR} is no matter of counting: something else took a support meanwhile, and that is judged.
     */
    public void stood() {
        boolean[] held = fixed.clone(), seen = fixed.clone();
        int[] q = new int[n];
        int t = 0;
        for (int i = 0; i < n; i++) if (fixed[i]) q[t++] = i;
        flood(q, t, seen);
        for (int i = 0; i < n; i++) fixed[i] |= !seen[i];
        solve(LAST, 1e-7);
        System.arraycopy(held, 0, fixed, 0, n);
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
        if (!solving) {
            if (!changed) return false;
            begin();
            load();
            solving = true;
        }
        waited += dt;
        // a building that changes all the time would never get its answer: begun anew, it is worked out to the end after a while
        int rounds = anew && waited > .2 ? LAST : (int) Math.max(8, work / Math.max(1, n));
        if (!rounds(rounds, LAST, KNOWN)) return true;
        solving = false;
        // not all it took to know it: a bond overloaded just now must not give at once, and how much falls would depend on how long the counting took
        double took = Math.min(waited, .1);
        waited = 0;
        anew = false;
        give(took);
        return true;
    }

    private void begin() {
        changed = false;
        double[] tip = null;
        if (swayed) {
            swayed = false;
            tip = balance(false);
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
        for (int e = 0; known && e < m; e++) if (on[e]) {
            double f = stiff[e] * (u[b[e]] - u[a[e]]), bearable = kind[e] == 2 && f < 0 ? hangs[e] : bears[e], q = Math.abs(f) / bearable;
            if (q <= EASE) continue;
            over = true;
            double most = kind[e] != 2 ? SHEARS : f > 0 ? CRUSHES : TEARS;
            if (Math.abs(f) / stiff[e] * whole[e] / bearable <= most) {
                // gives no faster than it can be seen to: ten a second halve it
                stiff[e] /= Math.min(q, 1 + 10 * dt);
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
        boolean[] seen = new boolean[n];
        int[] q = new int[n];
        int t = 0;
        for (int i = 0; i < n; i++) if (!here[i]) seen[i] = true;
        else if (fixed[i]) {
            seen[i] = true;
            q[t++] = i;
        }
        flood(q, t, seen);
        for (int i = 0; i < n; i++) if (!seen[i]) {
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

    // ---- load: conjugate gradients; the preconditioner solves columns exactly and what goes from column to column in large ({@link Coarse}) ----

    private void solve(int most, double fine) {
        load();
        rounds(most, most, fine);
    }

    /** What stands and what it carries now. */
    private void load() {
        round = 0;
        live = bound = 0;
        for (int i = 0; i < n; i++) if (here[i]) {
            seat[i] = live;
            who[live] = i;
            dg[live] = base[live] = fixed[i] ? 3 * UPRIGHT * stuff[i].hold().stiffUp() : 0;
            v[live++] = u[i];
        } else u[i] = 0;
        for (int e = 0; e < m; e++) if (on[e]) {
            int i = seat[a[e]], j = seat[b[e]];
            dg[i] += stiff[e];
            dg[j] += stiff[e];
            la[bound] = i;
            lb[bound] = j;
            ls[bound++] = stiff[e];
        }
        for (int i = 0; i < live; i++) {
            // the bond under it, if there is one, is of the block before: columns are ordered from below
            int under = i > 0 ? up[who[i - 1]] : -1, e = under >= 0 && on[under] ? under : -1;
            lo[i] = e >= 0 && dg[i - 1] > 0 ? stiff[e] / piv[i - 1] : 0;
            piv[i] = dg[i] > 0 ? dg[i] - (e >= 0 ? lo[i] * stiff[e] : 0) : 1;
            if (piv[i] < 1e-9 * Math.max(1e-9, dg[i])) piv[i] = Math.max(1e-9, dg[i]);
        }
        if (coarse != null) {
            for (int i = 0; i < n; i++) ground[i] = here[i] && fixed[i] ? 3 * UPRIGHT * stuff[i].hold().stiffUp() : 0;
            for (int e = 0; e < m; e++) tight[e] = on[e] ? stiff[e] : 0;
            coarse.load(tight, ground);
        }
        for (int i = 0; i < live; i++) ap[i] = base[i] * v[i];
        times(v, ap);
        double rz = 0;
        all = 0;
        for (int i = 0; i < live; i++) {
            if (dg[i] <= 0) {
                v[i] = r[i] = 0;
                continue;
            }
            int k = who[i];
            double f = weighs[k] + felt[k] + rests[k];
            all += f * f / dg[i];
            r[i] = f - ap[i];
        }
        for (int i = 0; i < live; i++) s[i] = r[i] + (lo[i] != 0 ? lo[i] * s[i - 1] : 0);
        down();
        if (coarse != null) coarse.add(r, s, who, live);
        for (int i = 0; i < live; i++) {
            p[i] = s[i];
            rz += r[i] * s[i];
        }
        off = rz;
    }

    /** At most {@code now} rounds of {@code most}. True: the load is known. */
    private boolean rounds(int now, int most, double fine) {
        int n = live;
        double[] u = v, r = this.r, p = this.p, ap = this.ap, s = this.s, lo = this.lo, base = this.base;
        double rz = off;
        boolean known = true;
        for (; round < most && rz > fine * all; round++) {
            if (now-- == 0) {
                known = false;
                break;
            }
            for (int i = 0; i < n; i++) ap[i] = base[i] * p[i];
            times(p, ap);
            double pa = 0;
            for (int i = 0; i < n; i++) pa += p[i] * ap[i];
            double al = rz / pa, next = 0, under = 0;
            for (int i = 0; i < n; i++) {
                u[i] += al * p[i];
                r[i] -= al * ap[i];
                s[i] = under = r[i] + (lo[i] != 0 ? lo[i] * under : 0);
            }
            down();
            if (coarse != null) coarse.add(r, s, who, live);
            for (int i = 0; i < n; i++) next += r[i] * s[i];
            double be = next / rz;
            rz = next;
            for (int i = 0; i < n; i++) p[i] = s[i] + be * p[i];
        }
        off = rz;
        // one that is begun anew goes on from where it came to
        for (int i = 0; i < n; i++) this.u[who[i]] = u[i];
        return known;
    }

    /** For tests: a load is being worked out in portions, and the share of the last one that was still missing when the bonds were judged by it. */
    boolean solving() {
        return solving;
    }

    double unknown() {
        return all > 0 ? off / all : 0;
    }

    /** The second half of a column's exact answer, from its top; the first goes up with the sum that asks. */
    private void down() {
        double above = 0, by = 0;
        double[] s = this.s, piv = this.piv, lo = this.lo;
        for (int i = live - 1; i >= 0; i--) {
            s[i] = above = s[i] / piv[i] + (by != 0 ? by * above : 0);
            by = lo[i];
        }
    }

    /** Adds what the bonds give. */
    private void times(double[] of, double[] out) {
        int[] la = this.la, lb = this.lb;
        double[] ls = this.ls;
        for (int e = 0; e < bound; e++) {
            int i = la[e], j = lb[e];
            double f = ls[e] * (of[i] - of[j]);
            out[i] += f;
            out[j] -= f;
        }
    }

    // ---- reach: load counts how much a bond carries, not how far; a block too far from all that holds it, and further than it stood, breaks off ----

    /** Parts of one whole reach, and the longest single step. */
    private static final int WAY = 256, STEP = 4 * WAY;

    /** Which part of its reach a step over each block takes. Glass and what is no glass are runs of their own: a wall is no deeper for the window over it. */
    private double[] shares() {
        double[] share = new double[n];
        for (int i = 0; i < n; ) {
            int j = i;
            while (up[j] >= 0 && on[up[j]] && stuff[j].solid() && stuff[j + 1].solid() && pane(j) == pane(j + 1)) j++;
            double root = REACH * Math.sqrt(j - i + 1);
            for (; i <= j; i++) {
                Stuff.Hold h = stuff[i].hold();
                share[i] = !stuff[i].solid() ? 0 : Math.sqrt((h.weight() + (stuff[i].form() == Stuff.Form.PLATE ? BORNE : 0)) / (h.pull() * left[i])) / root;
            }
        }
        return share;
    }

    /**
     * The shortest way of every block from what holds it, in {@link #WAY}s of a reach: up and down it is free, sideways a step is the longer the less of a beam
     * is there. What is no part of a plate, a carpet, a fence, a crown, carries what stands on it and nothing else: it makes no beam deeper and bridges no gap.
     * {@code from}: the block before it on that way, -1 for none; {@code glass}: what is {@link #slight} holds too, a {@link #STEP} away; {@code held}: what counts as a hold besides, null: nothing.
     */
    private void way(double[] share, int[] way, int[] from, boolean glass, boolean @Nullable [] held) {
        // buckets by the length of the way: steps are whole numbers and none is longer than STEP
        int[] bucket = new int[2 * STEP], next = new int[n], prev = new int[n];
        Arrays.fill(bucket, -1);
        Arrays.fill(way, Integer.MAX_VALUE);
        Arrays.fill(from, -1);
        int waiting = 0;
        for (int i = 0; i < n; i++) if (here[i] && (fixed[i] || held != null && held[i])) {
            way[i] = 0;
            next[i] = bucket[0];
            prev[i] = -1;
            if (bucket[0] >= 0) prev[bucket[0]] = i;
            bucket[0] = i;
            waiting++;
        }
        for (int at = 0; waiting > 0; at++) {
            int slot = at % bucket.length;
            while (bucket[slot] >= 0) {
                int i = bucket[slot];
                bucket[slot] = next[i];
                if (next[i] >= 0) prev[next[i]] = -1;
                waiting--;
                for (int k = first[i]; k < first[i + 1]; k++) {
                    int e = bonds[k];
                    if (!on[e]) continue;
                    int j = a[e] == i ? b[e] : a[e];
                    boolean plates = stuff[i].solid() && stuff[j].solid();
                    if (!stuff[i].solid() && y[j] <= y[i]) continue;
                    if (!glass && slight(i) && !slight(j)) continue;
                    int one = slight(i) && !slight(j) ? STEP : kind[e] == 2 || !plates ? 0 : sideways(Math.max(share[i], share[j]));
                    waiting += nearer(i, j, at + one, way, from, bucket, next, prev);
                    if (kind[e] != 0 || !plates || pane(i) || pane(j)) continue;
                    // across a corner of the slab
                    boolean alongX = x[i] != x[j];
                    for (int q = first[j]; q < first[j + 1]; q++) {
                        int f = bonds[q];
                        if (!on[f] || kind[f] != 0) continue;
                        int c = a[f] == j ? b[f] : a[f];
                        if (x[j] != x[c] == alongX || !stuff[c].solid() || pane(c)) continue;
                        waiting += nearer(j, c, at + sideways(1.4142 * Math.max(share[i], Math.max(share[j], share[c]))), way, from, bucket, next, prev);
                    }
                }
            }
        }
    }

    private static int sideways(double share) {
        return (int) Math.min(STEP, Math.round(share * WAY));
    }

    /** 1 if {@code j} was not waiting yet. */
    private static int nearer(int i, int j, int is, int[] way, int[] from, int[] bucket, int[] next, int[] prev) {
        if (is >= way[j]) return 0;
        int added = 1;
        if (way[j] != Integer.MAX_VALUE) {
            added = 0;
            if (prev[j] >= 0) next[prev[j]] = next[j];
            else bucket[way[j] % bucket.length] = next[j];
            if (next[j] >= 0) prev[next[j]] = prev[j];
        }
        way[j] = is;
        from[j] = i;
        int slot = is % bucket.length;
        next[j] = bucket[slot];
        prev[j] = -1;
        if (bucket[slot] >= 0) prev[bucket[slot]] = j;
        bucket[slot] = j;
        return added;
    }

    /**
     * How far every block is from what holds it, in {@link #WAY}s: over what bears, or over glass where that is all there is. {@code near}: with glass as a hold for all; {@code spanned}: what is
     * {@link #spanned}. Were glass one hold among others, a wide floor would count as held by its windows and fall with a few of them.
     */
    private void ways(int[] way, int[] near, boolean[] spanned) {
        double[] share = shares();
        int[] from = new int[n];
        way(share, way, from, false, null);
        System.arraycopy(spanned(share, way, from), 0, spanned, 0, n);
        glass(share, way, near, from);
    }

    /** The part of it that asks glass, the first way being known. */
    private void glass(double[] share, int[] way, int[] near, int[] from) {
        int[] over = new int[n];
        way(share, near, over, true, null);
        for (int i = 0; i < n; i++) if (way[i] == Integer.MAX_VALUE) {
            way[i] = near[i];
            from[i] = over[i];
        }
    }

    /**
     * What is held from both ends: over it goes the way from a hold to where another one's begins on the other side. The nearest hold alone does not tell: each half of a span
     * cut in its middle is as far from its own pier as before.
     */
    private boolean[] spans(int[] way, int[] from) {
        int[] order = inwards(from);
        boolean[] spans = between(way, order, from, roots(from, order));
        // whatever is joined to a span is no lone end: a floor round a hole hangs on the rest of it; not by what goes on past a pier narrower than the deck, close to its hold
        int[] q = new int[n];
        int t = 0;
        for (int i = 0; i < n; i++) if (spans[i] && way[i] >= WAY / 2) q[t++] = i;
        for (int k = 0; k < t; k++) for (int c = first[q[k]]; c < first[q[k] + 1]; c++) {
            int e = bonds[c], j = a[e] == q[k] ? b[e] : a[e];
            if (!on[e] || spans[j] || way[j] < WAY / 2 || way[j] == Integer.MAX_VALUE) continue;
            spans[j] = true;
            q[t++] = j;
        }
        return spans;
    }

    /**
     * The same more narrowly, for how a building stood, asked of all together that reaches out from a hold: it was half of a span if most of it leads on to the other hold, and if where it meets the other
     * half is no more than {@link #FANS} times as wide as what bears it. The deck of a bridge is. The floors of a tower with a footbridge at one of them are not, nor a platform with a plank to the
     * next: they stood by themselves, and whoever cuts the footbridge takes nothing from them.
     */
    private boolean[] spanned(double[] share, int[] way, int[] from) {
        int[] order = inwards(from), root = roots(from, order), q = new int[n];
        boolean[] between = leading(share, way, root, q), seen = new boolean[n], spanned = new boolean[n];
        for (int s = 0; s < n; s++) if (between[s] && !seen[s] && way[s] >= WAY / 2) {
            seen[s] = true;
            q[0] = s;
            int t = 1;
            double all = 0, leads = 0;
            LongOpenHashSet meets = new LongOpenHashSet(), holds = new LongOpenHashSet();
            for (int k = 0; k < t; k++) {
                int i = q[k];
                all += weighs[i];
                if (between[i]) leads += weighs[i];
                for (int c = first[i]; c < first[i + 1]; c++) {
                    int e = bonds[c], j = a[e] == i ? b[e] : a[e];
                    if (!on[e]) continue;
                    if (meets(e, way, root)) {
                        meets.add(Ground.key(x[i], 0, z[i]));
                        holds.add(Ground.key(x[root[i]], 0, z[root[i]]));
                    } else if (!seen[j] && way[j] >= WAY / 2 && way[j] != Integer.MAX_VALUE) {
                        seen[j] = true;
                        q[t++] = j;
                    }
                }
            }
            if (leads * 2 >= all && holds.size() * FANS >= meets.size()) for (int k = 0; k < t; k++) spanned[q[k]] = true;
        }
        return spanned;
    }

    /** The same as {@link #between} by every shortest way, not the one of them that {@link #way} happened to find first: the two halves of a deck are alike. */
    private boolean[] leading(double[] share, int[] way, int[] root, int[] q) {
        boolean[] leads = new boolean[n];
        int t = 0;
        for (int e = 0; e < m; e++) if (on[e] && meets(e, way, root)) for (int i : new int[]{a[e], b[e]}) if (!leads[i]) {
            leads[i] = true;
            q[t++] = i;
        }
        for (int k = 0; k < t; k++) {
            int i = q[k];
            for (int c = first[i]; c < first[i + 1]; c++) {
                int e = bonds[c], j = a[e] == i ? b[e] : a[e];
                if (!on[e]) continue;
                boolean plates = stuff[i].solid() && stuff[j].solid();
                // from j to i, as {@link #way} goes
                if ((stuff[j].solid() || y[i] > y[j]) && !(slight(j) && !slight(i)) && !leads[j] && way[j] != Integer.MAX_VALUE
                        && way[j] + (kind[e] == 2 || !plates ? 0 : sideways(Math.max(share[i], share[j]))) == way[i]) {
                    leads[j] = true;
                    q[t++] = j;
                }
                if (kind[e] != 0 || !plates || pane(i) || pane(j)) continue;
                boolean alongX = x[i] != x[j];
                for (int d = first[j]; d < first[j + 1]; d++) {
                    int f = bonds[d], h = a[f] == j ? b[f] : a[f];
                    if (!on[f] || kind[f] != 0 || leads[h] || x[j] != x[h] == alongX || !stuff[h].solid() || pane(h) || way[h] == Integer.MAX_VALUE) continue;
                    if (way[h] + sideways(1.4142 * Math.max(share[i], Math.max(share[j], share[h]))) != way[i]) continue;
                    leads[h] = true;
                    q[t++] = h;
                }
            }
        }
        return leads;
    }

    private static int[] roots(int[] from, int[] order) {
        int[] root = new int[from.length];
        for (int q = from.length - 1; q >= 0; q--) root[order[q]] = from[order[q]] < 0 ? order[q] : root[from[order[q]]];
        return root;
    }

    /** Over the bond the way from one hold meets that from another on the other side. */
    private boolean meets(int e, int[] way, int[] root) {
        int i = a[e], j = b[e];
        if (way[i] == 0 || way[j] == 0 || way[i] == Integer.MAX_VALUE || way[j] == Integer.MAX_VALUE || root[i] == root[j]) return false;
        double ix = x[root[i]] - x[i], iz = z[root[i]] - z[i], jx = x[root[j]] - x[j], jz = z[root[j]] - z[j];
        return ix * jx + iz * jz < PARTS * Math.sqrt((ix * ix + iz * iz) * (jx * jx + jz * jz));
    }

    /** Over which blocks the ways go that lead from a hold to one on the other side. */
    private boolean[] between(int[] way, int[] order, int[] from, int[] root) {
        boolean[] spans = new boolean[n];
        for (int e = 0; e < m; e++) if (on[e] && meets(e, way, root)) spans[a[e]] = spans[b[e]] = true;
        for (int i : order) if (spans[i] && from[i] >= 0) spans[from[i]] = true;
        return spans;
    }

    /** All blocks, each before the one its way goes through. */
    private int[] inwards(int[] from) {
        int[] out = new int[n], order = new int[n];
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
    private boolean overhangs(int i, int[] alone, double much) {
        return alone[i] != Integer.MAX_VALUE && alone[i] > WAY && alone[i] > (lone[i] + much) * WAY;
    }

    /** Glass was the nearer hold, and so much of it is gone. */
    private boolean bared(int i, int[] near, double much) {
        return near[i] != Integer.MAX_VALUE && near[i] > (glazed[i] + much) * WAY;
    }

    /** Cuts off what reaches too far. True: something was cut. */
    private boolean sag() {
        int[] way = new int[n], near = new int[n], alone = new int[n], from = new int[n];
        double[] share = shares();
        way(share, way, from, false, null);
        // with more to hold it no way is longer: what is not too long by the first way is not by the others, and they are not asked
        boolean glass = false, ends = false;
        for (int i = 0; i < n; i++) if (here[i] && way[i] > WAY) {
            glass |= way[i] == Integer.MAX_VALUE || way[i] > (glazed[i] + BARED) * WAY;
            ends |= way[i] > (lone[i] + FARTHER) * WAY;
        }
        if (ends) way(share, alone, new int[n], false, spans(way, from));
        int[] bare = glass && !ends ? way.clone() : way, by = glass && !ends ? from.clone() : from;
        if (glass) glass(share, way, near, from);
        boolean[] lost = new boolean[n], starts = new boolean[n], goes = new boolean[n];
        boolean any = false;
        for (int i = 0; i < n; i++) if (here[i] && way[i] > WAY && way[i] != Integer.MAX_VALUE && (way[i] > far[i] * WAY * WORSE && farther(i, way, from) || bared(i, near, BARED) || overhangs(i, alone, FARTHER))) {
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
        // where it breaks is asked more closely than whether
        if (!ends) way(share, alone, new int[n], false, spans(bare, by));
        if (!glass) glass(share, way, near, from);
        breaks(way, near, alone, from, lost, starts, goes);
        for (int e = 0; e < m; e++) if (on[e] && goes[a[e]] != goes[b[e]]) cut(e, By.REACH);
        return changed = cut = true;
    }

    /**
     * Where a span with a part too far out breaks: at the block nearest its hold over which most of what reaches out, by weight times way, has come to be further than it stood.
     * So a floor that lost the wall under its other end breaks where it is held, and whole; a shelf that hung on a window falls alone, the floor it reached over lost nothing.
     */
    private void breaks(int[] way, int[] near, int[] alone, int[] from, boolean[] lost, boolean[] starts, boolean[] goes) {
        int[] order = inwards(from);
        // weight and weight times way of all that is held over each block, and of what is further than it stood
        double[] w = new double[n], arm = new double[n], fw = new double[n], farm = new double[n];
        for (int i : order) {
            int p = from[i];
            if (here[i] && way[i] != Integer.MAX_VALUE) {
                w[i] += weighs[i];
                arm[i] += weighs[i] * way[i];
                if (lost[i] || way[i] > (far[i] + FARTHER / 2) * WAY || bared(i, near, BARED / 2) || overhangs(i, alone, FARTHER / 2)) {
                    fw[i] += weighs[i];
                    farm[i] += weighs[i] * way[i];
                }
            }
            if (p < 0) continue;
            // a hold counts what reaches out from it there, not from the wall over it
            if (way[i] > 0) {
                w[p] += w[i];
                arm[p] += arm[i];
                fw[p] += fw[i];
                farm[p] += farm[i];
            }
        }
        boolean[] cut = new boolean[n];
        for (int i = 0; i < n; i++) if (starts[i]) {
            int at = lost[i] ? i : -1;
            for (int k = from[i]; k >= 0 && farm[k] - way[k] * fw[k] > (way[k] == 0 ? CLEAR : .5) * (arm[k] - way[k] * w[k]); k = from[k]) {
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

    /** It, or a block its way goes through, is much further from what holds it than before. */
    private boolean farther(int i, int[] way, int[] from) {
        for (; way[i] > 0; i = from[i]) if (way[i] > (far[i] + FARTHER) * WAY) return true;
        return false;
    }

    // ---- balance: what stands above a cut keeps its weight over its own foot and is not too slender, or no worse than it did; only parts the event touched ----

    private int[] root;

    private int find(int i) {
        while (root[i] != i) i = root[i] = root[root[i]];
        return i;
    }

    /**
     * Cuts the foot of one part that must fall over: {a node of it, way x, way z}; null if none.
     *
     * @param before nothing happened yet: only takes down how everything stands ({@link #askew})
     */
    private double[] balance(boolean before) {
        boolean any = before;
        for (int i = 0; i < n && !any; i++) any = here[i] && touched[i];
        if (!any) return null;
        root = new int[n];
        double[] wt = new double[n], cx = new double[n], cz = new double[n];
        int[] top = new int[n];
        // anchored: held by something else than its foot, the ground on a slope, the edge of the look, the middle it hangs by
        boolean[] hit = new boolean[n], anchored = new boolean[n];
        for (int i = 0; i < n; i++) {
            root[i] = i;
            wt[i] = weighs[i];
            cx[i] = wt[i] * x[i];
            cz[i] = wt[i] * z[i];
            top[i] = y[i];
            hit[i] = (before || touched[i]) && here[i];
            anchored[i] = here[i] && fixed[i];
        }
        for (int l = levels.length - 1; l > 0; l--) {
            for (int i : levels[l]) if (here[i]) for (int k = first[i]; k < first[i + 1]; k++) {
                int e = bonds[k];
                if (!on[e]) continue;
                int j = a[e] == i ? b[e] : a[e];
                if (y[j] < y[i]) continue;
                int g = find(i), f = find(j);
                if (g == f) continue;
                root[f] = g;
                wt[g] += wt[f];
                cx[g] += cx[f];
                cz[g] += cz[f];
                hit[g] |= hit[f];
                anchored[g] |= anchored[f];
                top[g] = Math.max(top[g], top[f]);
            }
            Map<Integer, List<Integer>> feet = new HashMap<>();
            for (int i : levels[l]) if (here[i]) {
                int g = find(i);
                if (!hit[g] || top[g] - y[i] + 1 < LOW) continue;
                for (int k = first[i]; k < first[i + 1]; k++) {
                    int e = bonds[k];
                    if (on[e] && y[a[e]] + y[b[e]] == 2 * y[i] - 1) feet.computeIfAbsent(g, q -> new ArrayList<>()).add(e);
                }
            }
            for (var foot : feet.entrySet()) {
                int g = foot.getKey();
                if (anchored[g]) continue;
                // glass or a carpet is no foot beside a wall; it is cut with it all the same, or the part would hang on it and not topple
                List<Integer> firm = foot.getValue().stream().filter(e -> !slight(a[e]) && !slight(b[e])).toList();
                List<Integer> stands = firm.isEmpty() ? foot.getValue() : firm;
                double tall = top[g] - y[levels[l][0]] + 1, mx = cx[g] / wt[g], mz = cz[g] / wt[g], worst = 0, tx = 0, tz = 0, most = 0, stood = 0;
                if (!before) for (int e : stands) stood = Math.max(stood, askew[y[a[e]] > y[b[e]] ? a[e] : b[e]]);
                for (int k = 0; k < 8; k++) {
                    double dx = Math.cos(k * Math.PI / 8), dz = Math.sin(k * Math.PI / 8), min = 1e9, max = -1e9;
                    for (int e : stands) {
                        int i = y[a[e]] > y[b[e]] ? a[e] : b[e];
                        double q = x[i] * dx + z[i] * dz;
                        min = Math.min(min, q);
                        max = Math.max(max, q);
                    }
                    min -= .5;
                    max += .5;
                    double c = mx * dx + mz * dz, wide = max - min;
                    double off = (c - (min + max) / 2) / wide, bad = Math.abs(off) * 4 + tall / wide / SLENDER;
                    most = Math.max(most, bad);
                    if (c >= min + wide * .08 && c <= max - wide * .08 && tall / wide <= SLENDER) continue;
                    if (bad > worst && bad > stood * WORSE) {
                        worst = bad;
                        tx = off >= 0 ? dx : -dx;
                        tz = off >= 0 ? dz : -dz;
                    }
                }
                if (before) {
                    for (int e : foot.getValue()) askew[y[a[e]] > y[b[e]] ? a[e] : b[e]] = most;
                    continue;
                }
                if (worst == 0) continue;
                int node = -1;
                for (int e : foot.getValue()) {
                    node = y[a[e]] > y[b[e]] ? a[e] : b[e];
                    cut(e, By.BALANCE);
                }
                changed = cut = swayed = parted = true;
                return new double[]{node, tx, tz};
            }
        }
        return null;
    }
}
