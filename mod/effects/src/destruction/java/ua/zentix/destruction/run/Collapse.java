package ua.zentix.destruction.run;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.longs.Long2FloatOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.TreeMap;
import java.util.function.Consumer;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import ua.zentix.destruction.api.Gust;
import ua.zentix.destruction.law.Carried;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Column;
import ua.zentix.destruction.law.Fall;
import ua.zentix.destruction.law.Frame;
import ua.zentix.destruction.law.Shot;
import ua.zentix.destruction.law.Split;
import ua.zentix.destruction.law.Store;
import ua.zentix.destruction.law.Stuff;

/**
 * One running event over one place, from the first block knocked out to the last piece at rest; further events in the same place join it.
 * {@link #remove} while the front passes: pieces fly at once. {@link #close} after it: {@link Frame} finds what lost its support, that
 * falls as whole pieces, a piece breaks by the blow it takes, the blow and the rubble load what is below. {@link #step} runs 1/60 s.
 * What changed for the world lies in the public lists; the caller empties them ({@link #taken}).
 */
public final class Collapse {
    public static final float DT = 1 / 60f;
    /** Gravity of the falls, blocks/s²: 9.81 and a little, a fall looks slow on blocks (presentation). */
    static final float G = 11.3f;
    /** Fastest along the ground a single block may hit something and stay a block, m/s (est.). */
    private static final double WHOLE = 20;
    /** Thrown out this fast or faster only {@link #LEFT} of the blocks leave a heap, the rest is bits (est.); m/s. */
    private static final double TORN = 45;
    private static final double LEFT = .5;
    /** What it takes to grind a block to bits, J/kg: as a fall of some eight metres (est.). */
    private static final float CRUSH = 80;
    /** Most of a blow that can break something, J/kg: crushed concrete leaves a gram of PM10 a kilogram (Costa and others 2025), three times what {@link #CRUSH} gives. */
    public static final float FINEST = 240;
    /** Of the energy a single block is torn out of a wall with, or loses as it bounces and rolls on whole: the share that breaks its edges (est.). */
    private static final float SCUFFED = .1f;
    /** Steps of the frame: every third of ours. */
    private static final int LOOKS = 3;
    /** Blocks times rounds of the load in one look at the frame, 10-20 ms: a house is done in one, a large building in several, and what is in the air goes on. */
    private static final long WORK = 700_000;
    /** A piece above this many blocks is a big one: the struck part breaks off it, the rest goes on. */
    private static final int BIG = 120;
    /** Standing blocks this far round the middle of a craft hold it, m. */
    private static final float HELD = 24;

    /** A block that went to rest: its number, the cell, and how it lay the moment before, for the last quarter of a second of the way. */
    public record Rest(int block, int x, int y, int z, float fx, float fy, float fz, Quaternionf turn) {}
    /** A block ground to bits: its number, place and speed. */
    public record Crumb(int block, float x, float y, float z, float vx, float vy, float vz) {}
    /**
     * A blow: the place, a block that took it, the energy, J, that left the motion, and the part of it that broke something. Noise follows from
     * the first, dust from the second.
     */
    public record Blow(float x, float y, float z, int block, float joules, float broke) {}

    /** Origin of all places of pieces: float is not enough far from the middle of the world. */
    public final int x0, y0, z0;
    /** Every block that ever left its place, by number: what it is and where it stood. */
    public int count;
    public Stuff[] stuff = new Stuff[256];
    public int[] fromX = new int[256], fromY = new int[256], fromZ = new int[256];

    public final List<Piece> pieces = new ArrayList<>();
    /** Since the last {@link #taken}: numbers of blocks that left their cells; at rest; bits; blows; pieces born and gone. */
    public final IntArrayList left = new IntArrayList();
    private final IntArrayList leftX = new IntArrayList(), leftY = new IntArrayList(), leftZ = new IntArrayList();
    public final List<Rest> rests = new ArrayList<>();
    public final List<Crumb> crumbs = new ArrayList<>();
    public final List<Blow> blows = new ArrayList<>();
    public final List<Piece> born = new ArrayList<>(), gone = new ArrayList<>();
    public float time;
    /** What lost its support falls; if not, only what is knocked out goes. */
    public boolean falls = true;
    /** What flies here is somebody else's ({@link #fly(int, float, float, float)}): he says what stands and what lies, so nothing here asks for a hold, and he is told what is struck. */
    public boolean guests;
    /** A blow on a face of what stands, of {@link #guests}: by one block of the piece, N s and Pa, at that speed, m/s. */
    public record Knock(int block, int x, int y, int z, int dx, int dy, int dz, float push, float peak, float speed) {}
    public final List<Knock> knocks = new ArrayList<>();
    /** Less is no blow, J: as {@link #struck} tells of none. */
    private static final float FELT = 500;
    /** Told why every part of a building was let go; null: nobody asks. */
    public @Nullable Consumer<String> why;
    /** For the bench: time spent on the frame, the physics, the pieces, ns. */
    public long nsFrame, nsPhysics, nsPieces;
    /** Of the frame: the looks, and the loads of the steps after them. */
    public long nsLook, nsLoad;
    /** Times the building was taken in anew: the longest single thing the laws do. */
    public int looks;

    private static final int EMPTY = -1;
    private Cells before;
    /** The world when the fall began: what hung in the air then hangs on. */
    private final Cells first;
    /** Of a fall that goes on after its server went down: what stood in the places it had changed, air where only its rubble lies. */
    private final Long2ObjectOpenHashMap<Stuff> stood = new Long2ObjectOpenHashMap<>();
    /** Cells that changed: EMPTY or number of the block that lies there now. */
    private final Changed now = new Changed();
    /** Knocked out since the last close: the frame still has to see them standing. */
    private final Long2ObjectOpenHashMap<Stuff> pending = new Long2ObjectOpenHashMap<>();
    /**
     * Blocks out of the frame that heat or water took strength from, and the share they have left. A new look at the house takes long and a fire weakens a block of it
     * in every tick, so they wait for the next look, or for one that the fire asks for ({@link #asked}) once one of them is weak enough to matter.
     */
    private final Long2FloatOpenHashMap weak = new Long2FloatOpenHashMap();
    private boolean asks;
    private float looked = -100;
    /** Down to this share of its strength a block still bears what it bore: bonds and reaches have more to spare. */
    public static final float WEAK = .75f;
    /** Ground torn off the ground beside it. */
    private final LongOpenHashSet torn = new LongOpenHashSet();
    private boolean tore;
    private final Map<Stuff, Stuff> kept = new HashMap<>();
    private final IntArrayList px = new IntArrayList(), py = new IntArrayList(), pz = new IntArrayList();
    private final IntArrayList rubble = new IntArrayList();
    /** At rest since the last {@link #taken}: they stay so till then, or the lists would tell a rest and a new fall in one breath. */
    private final IntOpenHashSet fresh = new IntOpenHashSet();
    /** Where each lying block is, by number. */
    private int[] liesX = new int[256], liesY = new int[256], liesZ = new int[256];
    private Frame frame;
    /** Null until something moves: a new one takes a tenth of a second of whoever makes it, and a fall is begun on the server's thread. */
    private Motion solids;
    private final List<Hull> hulls = new ArrayList<>();
    private final SplittableRandom rnd;
    private final int reach, most;
    /** So far sideways it is first asked whether anything gives for what fire or water took, blocks: more than twice what the stiffest floor reaches. A deep wall reaches farther ({@link Frame#leans}). */
    private static final int NEAR = 16;
    /** For tests. */
    boolean asksNear = true, keepsNear = true;
    /** The near looks by which all stood when last asked, one for each fire: the next answer asks them only what has burnt since. */
    private final List<Near> nearby = new ArrayList<>();
    /** Fires farther apart along the ground than this are asked about each for itself: neither look sees what the other's fire took. */
    private static final int APART = 2 * NEAR;
    /** A second look at a fire goes on so far past what burns, blocks: it creeps on, and at every step out of the corners the house would be looked at anew. */
    private static final int ROOM = 12;

    /** A near look, the cells it was made of, between which corners a new place is no reason for another, and what it has been told of. */
    private record Near(Frame frame, Shot seen, int[] corners, LongOpenHashSet told) {
        boolean covers(LongArrayList fire) {
            for (long k : fire) if (!told.contains(k) && !(within(corners, k, 0) && keyY(k) >= corners[1] && keyY(k) <= corners[4] && frame.at(keyX(k), keyY(k), keyZ(k)) >= 0)) return false;
            return true;
        }
    }

    private static boolean within(int[] corners, long k, int far) {
        return keyX(k) >= corners[0] - far && keyX(k) <= corners[3] + far && keyZ(k) >= corners[2] - far && keyZ(k) <= corners[5] + far;
    }

    /** Times such a look was made, for the bench and the tests. */
    int nears;
    /** Pieces of the step not looked at yet: they are out of the list and still in the physics. */
    private int waiting;
    private int open, steps, ids;
    /** Places emptied so far that the frame need not know: those of former looks, and what came down for having no hold. */
    private final LongLinkedOpenHashSet dropped = new LongLinkedOpenHashSet();
    /** Blocks that left a cell so far, and how many had when it was last asked whether all that is left stands. */
    private int moves, stands;
    /** The front has passed, the look at what it did is still to come. */
    private boolean due;
    /** Something past the frame has gone, or the world has changed there, and it is too soon to take a great building in anew ({@link #soon}): the frame goes on with what it knows. */
    private boolean owes;
    /**
     * Blocks a look goes through in a second (est.). A look is worth no more time than the motion after it: great piles of charges go off for seconds on end, and with a look for each of them
     * what is in the air would hang there till the last.
     */
    private static final int PACE = 150_000;
    /** The next steps leave the look for later: it takes long, and what is knocked out is to be told first. */
    public boolean wait;
    private float opened;

    /**
     * {@code before}: the blocks as they stand, a snapshot; {@code reach}: how far sideways a building is looked at;
     * {@code most}: pieces at once, above it breaks give fewer and larger ones.
     */
    public Collapse(Cells before, int x0, int y0, int z0, int reach, int most, long seed) {
        this.before = before;
        first = (x, y, z) -> {
            Stuff s = stood.isEmpty() ? null : stood.get(key(x, y, z));
            return s != null ? s : before.at(x, y, z);
        };
        this.x0 = x0;
        this.y0 = y0;
        this.z0 = z0;
        this.reach = reach;
        this.most = most;
        rnd = new SplittableRandom(seed);
        weak.defaultReturnValue(1);
    }

    private Motion solids() {
        if (solids == null) solids = Physics.make((x, y, z) -> at(x + x0, y + y0, z + z0).solid(), G, most);
        return solids;
    }

    /** Of a cell, and the block that lies there by this fall's own count, below 0 for none. */
    public interface Own {
        boolean is(int x, int y, int z, int block);
    }

    /** The cell itself and those beside it. */
    private static final int[] SX = {0, 1, -1, 0, 0, 0, 0}, SY = {0, 0, 0, 1, -1, 0, 0}, SZ = {0, 0, 0, 0, 0, 1, -1};

    // ---- blocks as they are now ----

    private static long key(int x, int y, int z) {
        return (long) (x & 0x3FFFFFF) << 38 | (long) (z & 0x3FFFFFF) << 12 | y & 0xFFF;
    }

    private static int keyX(long k) {
        return (int) (k >> 38);
    }

    private static int keyY(long k) {
        return (int) (k << 52 >> 52);
    }

    private static int keyZ(long k) {
        return (int) (k << 26 >> 38);
    }

    /** What stands or lies in the cell now. */
    public Stuff at(int x, int y, int z) {
        int k = now.get(x, y, z);
        return k == Changed.NONE ? before.at(x, y, z) : k == EMPTY ? Stuff.AIR : stuff[k];
    }

    private boolean solid(int x, int y, int z) {
        return at(x, y, z).solid();
    }

    private boolean full(float x, float y, float z) {
        return at(floor(x) + x0, floor(y) + y0, floor(z) + z0).solid() || hull(x, y, z);
    }

    /** A craft is in the place. */
    private boolean hull(float x, float y, float z) {
        for (Hull h : hulls) if (h.full(x, y, z)) return true;
        return false;
    }

    /** The craft near the pieces, each {@link Hull#place placed} where it is now. */
    public void hulls(List<Hull> near) {
        for (Hull h : hulls) if (!near.contains(h) && solids != null) solids.remove(h);
        hulls.clear();
        for (Hull h : near) if (h.ready()) {
            solids().put(h);
            hulls.add(h);
        } else if (solids != null) solids.remove(h);
    }

    private static int floor(float v) {
        return (int) Math.floor(v);
    }

    /** Takes the block out of its cell and gives its number. */
    private int leave(int x, int y, int z, Stuff s) {
        long k = key(x, y, z);
        int old = now.put(x, y, z, EMPTY);
        torn.remove(k);
        if (solids != null) solids.changed(x - x0, y - y0, z - z0);
        if (old >= 0) {
            rubble.rem(old);
            left(old, x, y, z);
            if (frame != null) carry(x, y, z, -stuff[old].hold().weight());
            return old;
        }
        int b = number(x, y, z, s);
        left(b, x, y, z);
        return b;
    }

    /** One more block of this fall; its number. */
    private int number(int x, int y, int z, Stuff s) {
        if (count == stuff.length) {
            int n = count * 2;
            stuff = Arrays.copyOf(stuff, n);
            fromX = Arrays.copyOf(fromX, n);
            fromY = Arrays.copyOf(fromY, n);
            fromZ = Arrays.copyOf(fromZ, n);
            liesX = Arrays.copyOf(liesX, n);
            liesY = Arrays.copyOf(liesY, n);
            liesZ = Arrays.copyOf(liesZ, n);
        }
        stuff[count] = s;
        fromX[count] = liesX[count] = x;
        fromY[count] = liesY[count] = y;
        fromZ[count] = liesZ[count] = z;
        return count++;
    }

    private void left(int block, int x, int y, int z) {
        moves++;
        left.add(block);
        leftX.add(x);
        leftY.add(y);
        leftZ.add(z);
    }

    /** Cell a block of {@link #left} stood in when it left. */
    public int cellX(int block) {
        return liesX[block];
    }

    public int cellY(int block) {
        return liesY[block];
    }

    public int cellZ(int block) {
        return liesZ[block];
    }

    /** The same by the place in {@link #left}: after {@link #finish} a block may lie again already. */
    public int leftX(int i) {
        return leftX.getInt(i);
    }

    public int leftY(int i) {
        return leftY.getInt(i);
    }

    public int leftZ(int i) {
        return leftZ.getInt(i);
    }

    /** The first standing block under a pile bears it. */
    private void carry(int x, int y, int z, double weight) {
        for (int down = 1; down < 24; down++) {
            int i = frame.at(x, y - down, z);
            if (i >= 0) {
                frame.rest(i, weight);
                return;
            }
            if (!at(x, y - down, z).solid()) return;
        }
    }

    // ---- calls ----

    /** An event begins: until it closes nothing loses its support. */
    public void open() {
        open++;
        opened = time;
    }

    /** The front has passed. */
    public void close() {
        if (open > 0 && --open == 0) due = true;
    }

    /** The look is still to come. */
    public boolean due() {
        return due;
    }

    /**
     * The world went on while this fall ran: {@code after} is how it stands now, where it differs from what this fall made of it, others have built or
     * dug. {@code own}: of a cell this fall has changed, whether what the world shows there is its own work.
     */
    public void refresh(Cells after, Own own) {
        boolean[] others = new boolean[1];
        now.each((x, y, z, b) -> {
            long k = key(x, y, z);
            // asked about already, and all stood without it: somebody has built there since
            if (b == EMPTY && !asks && weak.get(k) == 0 && !own.is(x, y, z, b) && after.at(x, y, z).solid()) {
                weak.remove(k);
                pending.remove(k);
                return Changed.NONE;
            }
            if (pending.containsKey(k) || own.is(x, y, z, b) || b == EMPTY && after.at(x, y, z).form() == Stuff.Form.VOID) return b;
            if (b >= 0) rubble.rem(b);
            others[0] = true;
            Stuff is = after.at(x, y, z);
            if (is.form() == Stuff.Form.VOID || is == Stuff.UNKNOWN) built.remove(key(x, y, z));
            else built.put(key(x, y, z), is);
            return Changed.NONE;
        });
        boolean other = others[0];
        if (frame != null && !other) {
            look:
            for (int i = 0; i < frame.n; i++) for (int s = 0; s < 7; s++) {
                int x = frame.x[i] + SX[s], y = frame.y[i] + SY[s], z = frame.z[i] + SZ[s];
                if (now.get(x, y, z) != Changed.NONE) continue;
                Stuff was = before.at(x, y, z), is = after.at(x, y, z);
                if (!was.solid() && !is.solid() || was.equals(is)) continue;
                other = true;
                break look;
            }
        }
        // by all it was made of: what bears at its edge may stand on something far beyond it
        nearby.removeIf(l -> others[0] || !l.seen.holds(after, (x, y, z, was, is) -> now.get(x, y, z) != Changed.NONE
                // it knows of one that burnt before its last word was heard
                || !is.solid() && weak.get(key(x, y, z)) == 0 && pending.containsKey(key(x, y, z))
                // a carpet, a torch, a fence that has gone is one more loss to it: at worst it says that something gives, and then a new one is asked
                || was.form() == Stuff.Form.LOOSE && is.form() == Stuff.Form.VOID && l.frame.remove(x, y, z)));
        // the fire took it before its last word was heard: the house has stood on it all the same
        for (var w : weak.long2FloatEntrySet()) {
            long k = w.getLongKey();
            int x = keyX(k), y = keyY(k), z = keyZ(k);
            if (now.get(x, y, z) != Changed.NONE || !before.at(x, y, z).solid() || after.at(x, y, z).solid()) continue;
            pending.putIfAbsent(k, before.at(x, y, z));
            w.setValue(0f);
            asks = true;
        }
        before = after;
        if (solids != null) solids.changed();
        // what the frame knows is no longer what stands
        if (other && frame != null) tore = due = true;
    }

    /** Another fall beside this one has come to its end: what held here may have hung on what that one took. */
    public void again() {
        if (frame != null) tore = due = true;
        // what stood without the burnt blocks may have stood on what the other fall took
        else if (!weak.isEmpty()) asks = true;
        nearby.clear();
    }

    /** Its laws were not at work for so long, s: nothing moved, and what waits for its time has waited. */
    public void passes(float s) {
        if (pieces.isEmpty() && open == 0) time += s;
    }

    /** What keeps it active, for the log. */
    public String waits() {
        StringBuilder b = new StringBuilder("due ").append(due).append(", owes ").append(owes).append(", frame ").append(frame != null && !frame.quiet()).append(", craft ").append(hulls.size()).append(", pieces ").append(pieces.size());
        if (solids != null) b.append(", ").append(solids.holds());
        for (Piece p : pieces.subList(0, Math.min(5, pieces.size())))
            b.append("; of ").append(p.size()).append(" for ").append(time - p.born).append(" s at ").append(p.at).append(", speed ").append(p.speed).append(", spin ").append(p.spin);
        for (Hull h : hulls) b.append("; craft at ").append(h.at()).append(", speed ").append(h.speed());
        return b.toString();
    }

    /** Still something to do. */
    public boolean active() {
        return open > 0 || due || owes || asks || !still() || frame != null && moves != stands;
    }

    private boolean still() {
        return pieces.isEmpty() && (frame == null || frame.quiet());
    }

    /**
     * All is still: is it because all that is left stands? The frame knows what it has looked at, and holds what it took for ground or for the rest of the building; that may
     * have gone since, or been cut off with it. What hangs is looked at anew, and the fall goes on.
     */
    private void settled() {
        slip();
        // one that came to lie in this tick is asked in the next
        if (!still() || hangsFresh()) return;
        // nobody steps it from here on: the next event must not wait for a load of long ago
        frame.rested();
        stands = moves;
        drop(hangs());
    }

    /**
     * What has no hold at all comes down, that and nothing else: no strength is asked for it, and the building beside it, which may have lost a wall here and a window there,
     * is not judged anew.
     */
    private void drop(LongOpenHashSet places) {
        if (places.isEmpty()) return;
        nearby.clear();
        if (why != null) why.accept(places.size() + " blocks have lost their hold and come down");
        int n = 0;
        int[] x = new int[places.size()], y = x.clone(), z = x.clone();
        Stuff[] s = new Stuff[x.length];
        for (long k : places) {
            x[n] = keyX(k);
            y[n] = keyY(k);
            z[n] = keyZ(k);
            s[n] = at(x[n], y[n], z[n]);
            if (frame != null) frame.remove(x[n], y[n], z[n]);
            dropped.add(k);
            n++;
        }
        fallen(x, y, z, s, 0, 0);
    }

    /** Glass that others broke far away, at {@code x, y, z} each, {@code was} stood there: what it alone held comes down. */
    public void unheld(int[] at, Stuff[] was) {
        for (int i = 0; i < was.length; i++) {
            int x = at[i * 3], y = at[i * 3 + 1], z = at[i * 3 + 2];
            if (first.at(x, y, z).form() == Stuff.Form.VOID) stood.put(key(x, y, z), was[i]);
            if (now.get(x, y, z) == Changed.NONE && at(x, y, z).equals(was[i])) now.put(x, y, z, EMPTY);
        }
        nearby.clear();
        if (falls) drop(Frame.beside(this::at, first, this::kept, this::loose, at, why));
    }

    private LongOpenHashSet hangs() {
        // what others built since stands or falls with what it is joined to
        return frame.hangs(this::at, first, this::kept, this::loose, dropped, why);
    }

    /** Rubble, of this fall or of the one that went down with its server. */
    private boolean loose(int x, int y, int z) {
        if (now.get(x, y, z) >= 0) return true;
        Stuff was = stood.isEmpty() ? null : stood.get(key(x, y, z));
        return was != null && now.get(x, y, z) == Changed.NONE;
    }

    private boolean kept(int x, int y, int z) {
        return now.get(x, y, z) == Changed.NONE && !stood.containsKey(key(x, y, z)) && first.at(x, y, z).equals(before.at(x, y, z));
    }

    private boolean hangsFresh() {
        for (int b : fresh) if (!at(liesX[b], liesY[b] - 1, liesZ[b]).solid()) return true;
        return false;
    }

    /**
     * A fall was cut short with its server: these places ({@code x, y, z} each) it had changed, {@code was} stood there before. The building is looked at as it stood then, or
     * what is left of it would be taken for how it always was; and what hangs comes down.
     */
    public void resume(int[] at, Stuff[] was) {
        for (int i = 0; i < was.length; i++) {
            int x = at[i * 3], y = at[i * 3 + 1], z = at[i * 3 + 2];
            stood.put(key(x, y, z), was[i]);
            pending.putIfAbsent(key(x, y, z), was[i]);
            if (was[i].form() == Stuff.Form.VOID) continue;
            px.add(x);
            py.add(y);
            pz.add(z);
        }
        LongOpenHashSet more = Frame.beside(this::at, first, this::kept, this::loose, at, why);
        for (long k : more) {
            pending.putIfAbsent(k, at(keyX(k), keyY(k), keyZ(k)));
            px.add(keyX(k));
            py.add(keyY(k));
            pz.add(keyZ(k));
        }
        drop(more);
        due = true;
    }

    /** Every piece as it is now. */
    public Flying flying() {
        return new Flying(pieces, x0, y0, z0);
    }

    /**
     * A block that was in the air when the server of its fall went down, of the body that flies so, by the cell it left then: the world has given it up already. Its number; it
     * counts as come from where it is now, or from the cell it left, or the next free one over that: players take the block out of that cell, and a wall may stand where it flies. {@link #fly} sets the body on
     * its way.
     */
    public int enlist(Flying.Way way, int x, int y, int z, Stuff s) {
        Vector3f c = way.centre(x, y, z, x0, y0, z0);
        int fx = floor(c.x) + x0, fy = floor(c.y) + y0, fz = floor(c.z) + z0;
        if (at(fx, fy, fz).form() == Stuff.Form.VOID) return number(fx, fy, fz, s);
        for (int up = 0; up < 64; up++) if (at(x, y + up, z).form() == Stuff.Form.VOID) return number(x, y + up, z, s);
        return number(x, y + 64, z, s);
    }

    /** Such a body flies on: its blocks by number, and the cells they left; {@code whole}: it was one, else it goes in parts as what loses its hold does. */
    public void fly(Flying.Way way, int[] block, int[] x, int[] y, int[] z, boolean whole) {
        int n = 0;
        int[] all = new int[block.length], lx = x.clone(), ly = y.clone(), lz = z.clone();
        for (int i = 0; i < block.length; i++) {
            lx[i] -= way.x();
            ly[i] -= way.y();
            lz[i] -= way.z();
            Stuff s = stuff[block[i]];
            if (s.solid() && s.form() != Stuff.Form.PANE) {
                all[n++] = i;
                continue;
            }
            Vector3f c = way.centre(x[i], y[i], z[i], x0, y0, z0);
            crumbs.add(new Crumb(block[i], c.x, c.y, c.z, 0, 0, 0));
        }
        if (n == 0) return;
        Groups parts = new Groups(lx, ly, lz, all, n);
        if (!whole && n > 2500) parts.shatter(n / 1200, rnd);
        parts.connect();
        Vector3f place = way.centre(way.x(), way.y(), way.z(), x0, y0, z0);
        for (int g = 0; g < parts.count; g++) {
            int[] pick = parts.of(g);
            Vector3f arm = way.turn().transform(middle(block, lx, ly, lz, pick, pick.length));
            piece(0, block, lx, ly, lz, pick, pick.length, place, 0, 0, 0, way.turn(), new Vector3f(way.spin()).cross(arm).add(way.speed()), way.spin());
        }
    }

    /** Knocks a block out with a speed, m/s; {@code crushed}: only bits of it are left. False if nothing solid is there. */
    public boolean remove(int x, int y, int z, float vx, float vy, float vz, boolean crushed) {
        return remove(x, y, z, vx, vy, vz, crushed, true);
    }

    /** {@code struck}: a blow did it, whose energy broke the block; what burnt through or was washed out is heard as it goes and gives no dust. */
    private boolean remove(int x, int y, int z, float vx, float vy, float vz, boolean crushed, boolean struck) {
        Stuff s = at(x, y, z);
        if (s.form() == Stuff.Form.VOID || s.form() == Stuff.Form.FIRM) return false;
        long k = key(x, y, z);
        if (now.get(x, y, z) < 0) pending.putIfAbsent(k, s);
        int b = leave(x, y, z, s);
        px.add(x);
        py.add(y);
        pz.add(z);
        thrown(b, s, x, y, z, vx, vy, vz, crushed, struck);
        return true;
    }

    /** A block that is out of the cell it stood or lay in goes off from there with that speed, or to bits. */
    private void thrown(int b, Stuff s, int x, int y, int z, float vx, float vy, float vz, boolean crushed, boolean struck) {
        Vector3f c = new Vector3f(x - x0 + .5f, y - y0 + .5f, z - z0 + .5f);
        double speed = Math.sqrt(vx * vx + vy * vy + vz * vz);
        // to bits by the blow itself, as at the end of a fall
        double broke = Math.max(CRUSH, speed * speed / 2);
        if (crushed || !s.solid() || s.form() == Stuff.Form.PANE || rnd.nextDouble() > flies(s, speed)) crumbs.add(new Crumb(b, c.x, c.y, c.z, vx, vy, vz));
        else {
            // what a harder blow gives goes into breaking it: the bits fly that fast, what is left of the block does not
            float slow = speed <= WHOLE ? 1 : (float) (WHOLE / speed) * (.4f + .6f * rnd.nextFloat());
            Vector3f spin = new Vector3f(rnd.nextFloat() * 8 - 4, rnd.nextFloat() * 8 - 4, rnd.nextFloat() * 8 - 4);
            piece(0, new int[]{b}, new int[1], new int[1], new int[1], new int[]{0}, 1, c, 0, 0, 0, new Quaternionf(), new Vector3f(vx, vy, vz).mul(slow), spin);
            broke = speed * speed / 2 * (1 - slow * slow * (1 - SCUFFED));
        }
        torn(b, s, c, crushed, struck ? broke : 0);
    }

    /** What its breaking gives, J/kg. What tore it out is heard as the event itself; thrown soil is dust of the crater, which whoever dug it gives. */
    private void torn(int b, Stuff s, Vector3f c, boolean crushed, double broke) {
        if (s.natural()) broke = 0;
        if (crushed || broke > 0) blows.add(new Blow(c.x, c.y, c.z, b, crushed ? (float) s.mass() * CRUSH : 0, (float) (s.mass() * Math.min(FINEST, broke))));
    }

    /** One of {@link #guests}, which leaves its cell now, whether the world shows it there yet or not: its number. Then it is {@link #fly flown} or {@link #falls(int[]) falls}. */
    public int guest(int x, int y, int z, Stuff s) {
        if (at(x, y, z).form() != Stuff.Form.VOID) {
            now.put(x, y, z, EMPTY);
            if (solids != null) solids.changed(x - x0, y - y0, z - z0);
        }
        return number(x, y, z, s);
    }

    /** It was pushed off, m/s. */
    public void fly(int block, float vx, float vy, float vz) {
        thrown(block, stuff[block], fromX[block], fromY[block], fromZ[block], vx, vy, vz, false, true);
    }

    /** It went to bits as it was sent off, m/s. */
    public void breaks(int block, float vx, float vy, float vz, boolean crushed) {
        Stuff s = stuff[block];
        Vector3f c = new Vector3f(fromX[block] - x0 + .5f, fromY[block] - y0 + .5f, fromZ[block] - z0 + .5f);
        crumbs.add(new Crumb(block, c.x, c.y, c.z, vx, vy, vz));
        torn(block, s, c, crushed, Math.max(CRUSH, (vx * vx + vy * vy + vz * vz) / 2));
    }

    /** These have lost their hold together: those that touch go as one piece. What has something firm under it and more of them on it was crushed by that. */
    public void falls(int[] block) {
        LongOpenHashSet all = new LongOpenHashSet();
        for (int b : block) all.add(key(fromX[b], fromY[b], fromZ[b]));
        int n = 0;
        int[] b = new int[block.length], x = b.clone(), y = b.clone(), z = b.clone();
        for (int k : block) {
            int a = fromX[k], h = fromY[k], c = fromZ[k];
            if (all.contains(key(a, h + 1, c)) && !all.contains(key(a, h - 1, c)) && solid(a, h - 1, c)) {
                crumbs.add(new Crumb(k, a - x0 + .5f, h - y0 + .5f, c - z0 + .5f, 0, 0, 0));
                continue;
            }
            b[n] = k;
            x[n] = a;
            y[n] = h;
            z[n++] = c;
        }
        fallen(Arrays.copyOf(b, n), Arrays.copyOf(x, n), Arrays.copyOf(y, n), Arrays.copyOf(z, n), 0, 0);
    }

    /**
     * These have lost their hold by another's word: they come down as what the frame lets go does, those that hang together as one piece. What gives way
     * though something firm is under it has been crushed by what stands on it, as with the frame: else a house let go whole would go on standing on its own posts. {@code at}: x, y, z each.
     */
    public void release(int[] at) {
        LongOpenHashSet places = new LongOpenHashSet();
        for (int i = 0; i < at.length; i += 3) {
            Stuff.Form form = at(at[i], at[i + 1], at[i + 2]).form();
            if (form != Stuff.Form.VOID && form != Stuff.Form.FIRM) places.add(key(at[i], at[i + 1], at[i + 2]));
        }
        LongArrayList crushed = new LongArrayList();
        for (long k : places) {
            int x = keyX(k), y = keyY(k), z = keyZ(k);
            if (places.contains(key(x, y + 1, z)) && !places.contains(key(x, y - 1, z)) && at(x, y - 1, z).solid()) crushed.add(k);
        }
        for (long k : crushed) {
            int x = keyX(k), y = keyY(k), z = keyZ(k);
            places.remove(k);
            crumbs.add(new Crumb(leave(x, y, z, at(x, y, z)), x - x0 + .5f, y - y0 + .5f, z - z0 + .5f, 0, 0, 0));
        }
        drop(places);
    }

    /** The ground here stays, but holds on to nothing beside it any more. */
    public void loosen(int x, int y, int z) {
        if (now.get(x, y, z) != EMPTY && torn.add(key(x, y, z))) tore = true;
    }

    /** Share of blocks knocked out that leave as a piece: fewer the harder they are thrown, and when there are many pieces already. */
    private double flies(Stuff s, double speed) {
        return Math.min(1, s.rubble() * 1.2) * Math.min(1, Math.max(LEFT, 1 - (1 - LEFT) * (speed - WHOLE) / (TORN - WHOLE))) * Math.min(1, Math.max(.1, 1.5 - 1.5 * pieces.size() / most));
    }

    /** Heat or water: share of strength left; 0: gone without a piece. */
    public void weakened(int x, int y, int z, float share) {
        weakened(x, y, z, share, true);
    }

    /** {@code bears}: something may come down with it ({@link ua.zentix.destruction.law.Bearing}); if not, a block the frame does not know asks for no look at the house. */
    public void weakened(int x, int y, int z, float share, boolean bears) {
        long k = key(x, y, z);
        boolean known = frame != null && frame.at(x, y, z) >= 0;
        if (share <= 0) {
            // rubble on a place whose block an event took, with the look at that still owed
            boolean waits = owes && pending.containsKey(k);
            if (!remove(x, y, z, 0, 0, 0, true, false)) return;
            // rubble was no part of the building: what lay on it slips by itself
            if (known || waits || !pending.containsKey(k)) due |= open == 0;
            else {
                px.removeInt(px.size() - 1);
                py.removeInt(py.size() - 1);
                pz.removeInt(pz.size() - 1);
                if (bears) {
                    weak.put(k, 0);
                    asks = true;
                } else {
                    weak.remove(k);
                    pending.remove(k);
                    for (Near l : nearby) l.frame.remove(x, y, z);
                }
            }
            return;
        }
        // what lies loose holds nothing
        if (now.get(x, y, z) >= 0) return;
        if (known) frame.weaken(x, y, z, share);
        else if (bears && share < weak.get(k)) {
            weak.put(k, share);
            asks |= share <= WEAK;
        }
    }

    /** Weakened blocks alone are worth a look once a second, a whole street, which takes a second to look at, once in five. */
    private boolean asked() {
        return asks && time - looked >= 1 + (frame == null ? 0 : frame.n) / 30_000f;
    }

    /** Looks at the building as it stood before the blocks went, then takes them out. */
    private void look() {
        boolean asked = asked();
        owes = false;
        if (px.isEmpty() && !asked && !(tore && frame != null)) return;
        if (!falls) {
            px.clear();
            py.clear();
            pz.clear();
            pending.clear();
            weak.clear();
            asks = false;
            return;
        }
        boolean known = frame != null && !tore && !asked;
        for (int i = 0; known && i < px.size(); i++) {
            int x = px.getInt(i), y = py.getInt(i), z = pz.getInt(i);
            known = frame.at(x, y, z) >= 0 || !pending.containsKey(key(x, y, z)) && !at(x, y, z).solid();
        }
        if (!known && soon()) {
            // what it has of all that is gone at once: it would fall a second time
            out();
            for (int i = 0; tore && i < frame.n; i++) if (frame.stands(i) && at(frame.x[i], frame.y[i], frame.z[i]).form() == Stuff.Form.VOID) frame.remove(frame.x[i], frame.y[i], frame.z[i]);
            owes = true;
            return;
        }
        if (why != null) why.accept(gone());
        tore = false;
        if (!known) {
            for (long k : weak.keySet()) {
                px.add(keyX(k));
                py.add(keyY(k));
                pz.add(keyZ(k));
            }
            Frame old = frame;
            // the next look does not see them any more, and the end of the fall asks beside all that went (hangs)
            if (old != null) old.gone(dropped);
            int n = px.size(), m = 0;
            for (int i = 0; old != null && i < old.n; i++) if (old.touched(i)) m++;
            int[] sx = Arrays.copyOf(px.elements(), n + m), sy = Arrays.copyOf(py.elements(), n + m), sz = Arrays.copyOf(pz.elements(), n + m);
            int c = n;
            for (int i = 0; old != null && i < old.n; i++) if (old.touched(i)) {
                sx[c] = old.x[i];
                sy[c] = old.y[i];
                sz[c++] = old.z[i];
            }
            looks++;
            nearby.clear();
            // two looks at one building are a while in memory together
            if (old != null) old.idle();
            frame = Frame.around(new Cells() {
                @Override
                public Stuff at(int x, int y, int z) {
                    Stuff s = old == null ? pending.get(key(x, y, z)) : began(x, y, z);
                    if (s == null) s = Collapse.this.at(x, y, z);
                    return loosened(x, y, z) ? kept.computeIfAbsent(s, Stuff::kept) : s;
                }

                @Override
                public boolean loosened(int x, int y, int z) {
                    return !torn.isEmpty() && torn.contains(key(x, y, z));
                }

                @Override
                public boolean gone(int x, int y, int z) {
                    return old != null && now.get(x, y, z) != Changed.NONE;
                }
            }, sx, sy, sz, c, reach, spans, Store.KEPT);
            if (why != null) frame.tells();
            if (old != null) {
                frame.suffered(old);
                // what went before, by this fall or by others, and what lies in its place; the new holes below
                for (int i = 0; i < frame.n; i++) {
                    int x = frame.x[i], y = frame.y[i], z = frame.z[i];
                    if (!pending.containsKey(key(x, y, z)) && (now.get(x, y, z) != Changed.NONE || loose(x, y, z) || at(x, y, z).form() == Stuff.Form.VOID)) frame.remove(x, y, z);
                }
                for (long k : built.keySet()) frame.built(keyX(k), keyY(k), keyZ(k));
            }
            // rubble that the frame counts as a part now is no loose rubble any more
            for (int i = rubble.size() - 1; i >= 0; i--) {
                int b = rubble.getInt(i);
                // one that lies where a block burnt a moment ago is not what the frame has there
                if (frame.at(liesX[b], liesY[b], liesZ[b]) >= 0 && !pending.containsKey(key(liesX[b], liesY[b], liesZ[b]))) rubble.removeInt(i);
                else carry(liesX[b], liesY[b], liesZ[b], stuff[b].hold().weight());
            }
            if (old != null && old.quiet()) frame.stood();
            if (old != null) old.leave();
            for (var w : weak.long2FloatEntrySet()) if (w.getFloatValue() > 0) frame.weaken(keyX(w.getLongKey()), keyY(w.getLongKey()), keyZ(w.getLongKey()), w.getFloatValue());
            weak.clear();
            asks = false;
            looked = time;
        }
        out();
        px.clear();
        py.clear();
        pz.clear();
        // those that burnt through beyond the frame are still to be seen standing
        if (weak.isEmpty()) pending.clear();
        else pending.keySet().removeIf(k -> weak.get(k) > 0);
    }

    /** The frame loses what has gone of it. */
    private void out() {
        for (int i = 0; i < px.size(); i++) {
            int x = px.getInt(i), y = py.getInt(i), z = pz.getInt(i), k = frame.at(x, y, z);
            // a place only weakened is a place to look at, not a block gone; where one went, rubble may lie by now
            if (k >= 0 && frame.stands(k) && (pending.containsKey(key(x, y, z)) || !at(x, y, z).solid())) frame.remove(x, y, z);
        }
    }

    /** The building was taken in anew a moment ago, and that took longer than what has moved since. */
    private boolean soon() {
        return frame != null && time - looked < frame.n / (float) PACE;
    }

    /** What others have put into places this fall had emptied. */
    private final Long2ObjectOpenHashMap<Stuff> built = new Long2ObjectOpenHashMap<>();

    /** What stood in the place when the fall began, or what somebody built there since; null: what is there now. */
    private @Nullable Stuff began(int x, int y, int z) {
        Stuff since = built.get(key(x, y, z));
        if (since != null) return since;
        // a place that is seen no more says nothing of what this fall has made of it, one seen since only what is there now
        Stuff s = before.at(x, y, z) == Stuff.UNKNOWN ? Stuff.AIR : first.at(x, y, z);
        if (s.form() != Stuff.Form.VOID && s != Stuff.UNKNOWN) return s;
        s = pending.get(key(x, y, z));
        // its rubble bore nothing then: a building measured with it as a part would lose it again and fall of itself
        return s == null && loose(x, y, z) ? Stuff.AIR : s;
    }

    /** What the events have taken since the last look, by material, and between which corners. */
    private String gone() {
        Map<String, Integer> what = new TreeMap<>();
        int[] c = corners();
        for (int i = 0; i < px.size(); i++) {
            Stuff s = pending.get(key(px.getInt(i), py.getInt(i), pz.getInt(i)));
            what.merge(s == null ? "weakened" : s.name(), 1, Integer::sum);
            corners(c, px.getInt(i), py.getInt(i), pz.getInt(i));
        }
        return "an event took " + what + (px.isEmpty() ? "" : box(c)) + (tore ? ", the world or the ground has changed" : "");
    }

    private static int[] corners() {
        return new int[]{Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
    }

    private static void corners(int[] c, int x, int y, int z) {
        c[0] = Math.min(c[0], x);
        c[1] = Math.min(c[1], y);
        c[2] = Math.min(c[2], z);
        c[3] = Math.max(c[3], x);
        c[4] = Math.max(c[4], y);
        c[5] = Math.max(c[5], z);
    }

    private static String box(int[] c) {
        return " from " + c[0] + " " + c[1] + " " + c[2] + " to " + c[3] + " " + c[4] + " " + c[5];
    }

    private void tell(Frame.Loose l) {
        if (why == null) return;
        int[] c = corners();
        for (int i : l.nodes()) corners(c, frame.x[i], frame.y[i], frame.z[i]);
        why.accept(l.nodes().length + " blocks let go" + box(c) + ", of " + frame.n + " looked at: " + l.why());
    }

    /** Empties the lists of changes. */
    public void taken() {
        left.clear();
        leftX.clear();
        leftY.clear();
        leftZ.clear();
        rests.clear();
        fresh.clear();
        crumbs.clear();
        blows.clear();
        knocks.clear();
        born.clear();
        gone.clear();
    }

    /** Frees the native side; the event is over. */
    public void free() {
        if (solids != null) for (Piece p : pieces) solids.remove(p);
        hulls(List.of());
        pieces.clear();
        if (solids != null) solids.close();
        // asked again it would answer from memory that is no longer there, and the game stops
        solids = null;
        if (frame != null) frame.leave();
        frame = null;
    }

    // ---- pieces ----

    /**
     * Makes a piece of the {@code n} entries {@code pick} of the given blocks. {@code place}: where the lattice point (ox, oy, oz) is now.
     */
    private void piece(int parent, int[] block, int[] lx, int[] ly, int[] lz, int[] pick, int n, Vector3f place, float ox, float oy, float oz,
                        Quaternionf turn, Vector3f speed, Vector3f spin) {
        int[] b = new int[n], x = new int[n], y = new int[n], z = new int[n];
        double w = 0, mx = 0, my = 0, mz = 0, kg = 0;
        for (int i = 0; i < n; i++) {
            int k = pick[i];
            b[i] = block[k];
            x[i] = lx[k];
            y[i] = ly[k];
            z[i] = lz[k];
            double m = Math.max(.05, stuff[b[i]].hold().weight());
            kg += stuff[b[i]].mass();
            w += m;
            mx += m * x[i];
            my += m * y[i];
            mz += m * z[i];
        }
        float cx = (float) (mx / w), cy = (float) (my / w), cz = (float) (mz / w), far = 0;
        for (int i = 0; i < n; i++) far = Math.max(far, (x[i] - cx) * (x[i] - cx) + (y[i] - cy) * (y[i] - cy) + (z[i] - cz) * (z[i] - cz));
        // more than the physics has room for: small ones go to bits at once
        if (pieces.size() + waiting > (n <= 12 ? 2 : 3) * most) {
            Vector3f c = new Vector3f();
            for (int i = 0; i < n; i++) {
                turn.transform(c.set(x[i] - ox, y[i] - oy, z[i] - oz)).add(place);
                crumbs.add(new Crumb(b[i], c.x, c.y, c.z, speed.x, speed.y, speed.z));
            }
            return;
        }
        Piece p = new Piece(++ids, parent, b, x, y, z, cx, cy, cz, (float) w, (float) Math.sqrt(far), time);
        p.kg = (float) kg;
        // half the air's density, drag of a tumbling plate, half of its face on average (est.)
        double drag = .6 * 1.2 * .5 * Math.cbrt((double) n * n) / Math.max(1, kg);
        p.drag = drag < .002 ? 0 : Math.round(drag * Shown.DRAGS) / Shown.DRAGS;
        p.turn.set(turn);
        turn.transform(p.at.set(cx - ox, cy - oy, cz - oz)).add(place);
        p.speed.set(speed);
        p.spin.set(spin);
        p.speedWas.set(speed);
        p.spinWas.set(spin);
        p.bornAt.set(p.at);
        p.bornTurn.set(p.turn);
        p.bornSpeed.set(speed);
        p.bornSpin.set(spin);
        pieces.add(p);
        born.add(p);
        if (fails == null) try {
            if (spoilt) throw new IllegalStateException("no body for a test");
            solids().add(p);
        } catch (RuntimeException e) {
            // what is on its way out of the building still becomes pieces, all of it: then the step ends with the error, and they can be laid down
            fails = e;
        }
    }

    /** A part of a piece goes on with the piece's own movement at that place. */
    private void part(Piece of, int[] pick, int n, float slow, float jitter) {
        Vector3f arm = of.turn.transform(middle(of.block, of.lx, of.ly, of.lz, pick, n).sub(of.cx, of.cy, of.cz));
        Vector3f speed = new Vector3f(of.spin).cross(arm).add(of.speed).mul(slow).add(shake(jitter), 0, shake(jitter));
        Vector3f spin = new Vector3f(of.spin).add(shake(jitter), shake(jitter) * .7f, shake(jitter));
        piece(of.id, of.block, of.lx, of.ly, of.lz, pick, n, of.at, of.cx, of.cy, of.cz, of.turn, speed, spin);
    }

    /** Centre of mass of the picked blocks in their lattice. */
    private Vector3f middle(int[] block, int[] lx, int[] ly, int[] lz, int[] pick, int n) {
        double w = 0, mx = 0, my = 0, mz = 0;
        for (int i = 0; i < n; i++) {
            double m = Math.max(.05, stuff[block[pick[i]]].hold().weight());
            w += m;
            mx += m * lx[pick[i]];
            my += m * ly[pick[i]];
            mz += m * lz[pick[i]];
        }
        return new Vector3f((float) (mx / w), (float) (my / w), (float) (mz / w));
    }

    private float shake(float j) {
        return j == 0 ? 0 : (rnd.nextFloat() - .5f) * j;
    }

    private void drop(Piece p) {
        if (solids != null) solids.remove(p);
        gone.add(p);
    }

    // ---- what the frame lets go ----

    private void fallen(Frame.Loose l) {
        int n = l.nodes().length;
        int[] x = new int[n], y = new int[n], z = new int[n];
        Stuff[] s = new Stuff[n];
        for (int k = 0; k < n; k++) {
            int i = l.nodes()[k];
            x[k] = frame.x[i];
            y[k] = frame.y[i];
            z[k] = frame.z[i];
            s[k] = frame.stuff[i];
        }
        fallen(x, y, z, s, l.tipX(), l.tipZ());
    }

    /** One half of a span fell, and the look ended before the pier of the other: all looks of this fall go so far from now on. */
    private void spans() {
        IntArrayList at = frame.halves(this::at);
        for (int i = 0; i < at.size(); i += 3) {
            px.add(at.getInt(i));
            py.add(at.getInt(i + 1));
            pz.add(at.getInt(i + 2));
            spans = due = true;
        }
    }

    private boolean spans;

    /** These leave their cells and fly on as pieces; the arrays are used up. */
    private void fallen(int[] x, int[] y, int[] z, Stuff[] of, double tipX, double tipZ) {
        int[] b = new int[x.length];
        for (int i = 0; i < b.length; i++) b[i] = leave(x[i], y[i], z[i], of[i]);
        fallen(b, x, y, z, tipX, tipZ);
    }

    /** They have left their cells. */
    private void fallen(int[] b, int[] x, int[] y, int[] z, double tipX, double tipZ) {
        int n = b.length;
        int[] all = new int[n];
        int low = Integer.MAX_VALUE, c = 0;
        for (int i = 0; i < n; i++) {
            int k = b[i];
            Stuff s = stuff[k];
            if (!s.solid() || s.form() == Stuff.Form.PANE) {
                crumbs.add(new Crumb(k, x[i] - x0 + .5f, y[i] - y0 + .5f, z[i] - z0 + .5f, 0, 0, 0));
                continue;
            }
            b[c] = k;
            // never ahead of what is still to be read
            x[c] = x[i] - x0;
            y[c] = y[i] - y0;
            z[c] = z[i] - z0;
            low = Math.min(low, y[c]);
            all[c] = c++;
        }
        if (c == 0) return;
        Vector3f lie = new Vector3f(shake(.04f), 0, shake(.04f)), half = new Vector3f(.5f, .5f, .5f);
        Groups parts = new Groups(x, y, z, all, c);
        if (c > 2500) parts.shatter(c / 1200, rnd);
        parts.connect();
        for (int g = 0; g < parts.count; g++) {
            int[] pick = parts.of(g);
            Vector3f speed = new Vector3f(0, -.2f, 0), spin = lie;
            if (tipX != 0 || tipZ != 0) {
                float w = .16f, my = 0;
                for (int k : pick) my += y[k];
                spin = new Vector3f((float) tipZ * w, 0, (float) -tipX * w);
                speed = new Vector3f((float) tipX, 0, (float) tipZ).mul(w * (my / pick.length - low));
            }
            piece(0, b, x, y, z, pick, pick.length, half, 0, 0, 0, new Quaternionf(), speed, spin);
        }
    }

    /**
     * Whether all stands though fire or water took from it, by a look at what is close by: most of what burns in a town brings nothing down, and a look at a whole city block takes a second.
     * This one only answers that nothing comes down. Where something does, or may past its end ({@link Frame#gave}, {@link Frame#leans}), the building is looked at as far as ever, as it stood before; what was taken is kept for
     * that, or for the next question.
     */
    private boolean stands() {
        List<Near> kept = new ArrayList<>(nearby);
        nearby.clear();
        List<LongArrayList> fires = keepsNear ? fires() : List.of(new LongArrayList(weak.keySet()));
        for (LongArrayList fire : fires) if (!stands(fire, kept)) {
            nearby.clear();
            // the last word has one look at all that burnt: a fire's own ends elsewhere, and a bond at its very limit may give in one and not in the other
            boolean stands = fires.size() > 1 && bears(near(new LongArrayList(weak.keySet()), 0), new LongArrayList(weak.keySet()));
            nearby.clear();
            return stands;
        }
        return true;
    }

    /** The widest look kept now, blocks; for tests. */
    int widest() {
        return nearby.stream().mapToInt(l -> l.frame.n).max().orElse(0);
    }

    /** What burnt, in parts no nearer to each other than {@link #APART}. */
    private List<LongArrayList> fires() {
        List<LongArrayList> all = new ArrayList<>();
        List<int[]> at = new ArrayList<>();
        for (long k : weak.keySet()) {
            LongArrayList of = LongArrayList.of(k);
            int[] c = corners();
            corners(c, keyX(k), keyY(k), keyZ(k));
            // whatever it comes close to becomes one with it, and may then be close to more
            for (int i = 0; i < all.size(); i++) {
                int[] o = at.get(i);
                if (o[0] - c[3] > APART || c[0] - o[3] > APART || o[2] - c[5] > APART || c[2] - o[5] > APART) continue;
                corners(c, o[0], o[1], o[2]);
                corners(c, o[3], o[4], o[5]);
                LongArrayList more = all.remove(i);
                at.remove(i);
                more.addAll(of);
                of = more;
                i = -1;
            }
            all.add(of);
            at.add(c);
        }
        return all;
    }

    private boolean stands(LongArrayList fire, List<Near> kept) {
        Near was = null;
        for (Near l : kept) if (keepsNear && within(l.corners, fire.getLong(0), APART)) was = l;
        boolean covers = was != null && was.covers(fire);
        if (covers && bears(was, fire)) return true;
        // the first is no wider than it must be, most fires end where they began; and only such a one says that something gives, a wider one may see more
        return was != null && !covers && bears(near(fire, ROOM), fire) || bears(near(fire, 0), fire);
    }

    /** A look at a fire from the beginning. */
    private Near near(LongArrayList fire, int room) {
        int n = fire.size();
        int[] x = new int[n], y = new int[n], z = new int[n], c = corners();
        for (int i = 0; i < n; i++) {
            x[i] = keyX(fire.getLong(i));
            y[i] = keyY(fire.getLong(i));
            z[i] = keyZ(fire.getLong(i));
            corners(c, x[i], y[i], z[i]);
        }
        for (int i = 0; i < 6; i++) c[i] += i < 3 ? -room : room;
        nears++;
        Shot seen = new Shot((bx, by, bz) -> {
            Stuff s = pending.get(key(bx, by, bz));
            return s == null ? at(bx, by, bz) : s;
        });
        return new Near(Frame.near(seen, x, y, z, n, NEAR + room), seen, c, new LongOpenHashSet());
    }

    /** Whether nothing comes down by this look, once all its bonds are at rest, for all that is weak by now; then it is kept. */
    private boolean bears(Near look, LongArrayList fire) {
        for (long k : fire) look.frame.weaken(keyX(k), keyY(k), keyZ(k), weak.get(k));
        look.told.addAll(fire);
        while (!look.frame.gave() && look.frame.step(LOOKS * DT)) {}
        if (look.frame.gave() || look.frame.leans()) return false;
        look.frame.idle();
        return nearby.add(look);
    }

    // ---- a step ----

    public void step() {
        Split.enter();
        try {
            go();
        } finally {
            Split.leave();
        }
    }

    private void go() {
        time += DT;
        steps++;
        long t0 = System.nanoTime();
        // a caller that forgot to close must not hold a house in the air
        if (open > 0 && time - opened > 1) {
            open = 0;
            late = true;
            due = true;
        }
        if (!due && open == 0 && asked()) {
            boolean first = frame == null && px.isEmpty() && torn.isEmpty();
            if (first && falls && asksNear && stands()) {
                asks = false;
                looked = time;
            } else due = true;
        }
        if (owes && open == 0 && !soon()) due = true;
        if (due && !wait) {
            due = false;
            long since = System.nanoTime();
            look();
            nsLook += System.nanoTime() - since;
        }
        // while the frame waits for a look, or all that strikes it till then would strike at once
        if (frame != null && steps % LOOKS == 0 && (open > 0 || due)) frame.moment();
        if (open == 0 && !due && frame != null && steps % LOOKS == 0 && frame.step(LOOKS * DT, WORK)) {
            for (int i : frame.crushed) {
                int k = leave(frame.x[i], frame.y[i], frame.z[i], frame.stuff[i]);
                crumbs.add(new Crumb(k, frame.x[i] - x0 + .5f, frame.y[i] - y0 + .5f, frame.z[i] - z0 + .5f, 0, 0, 0));
            }
            if (why != null && !frame.crushed.isEmpty()) why.accept(frame.crushed.size() + " blocks crushed");
            frame.crushed.clear();
            for (Frame.Loose l : frame.loose) {
                tell(l);
                fallen(l);
            }
            if (!spans && !frame.loose.isEmpty()) spans();
            frame.loose.clear();
        }
        if (steps % 6 == 0) slip();
        if (steps % LOOKS == 0 && open == 0 && !due && !owes && !asks && frame != null && moves != stands && still()) settled();
        long t1 = System.nanoTime();
        nsFrame += t1 - t0;
        if (frame != null) {
            nsLoad += frame.nsLoad;
            frame.nsLoad = 0;
        }
        if (fails != null) throw fails;
        if (pieces.isEmpty()) return;
        for (Piece p : pieces) {
            if (p.drag > 0) solids.speed(p, p.speed.mul(Flight.kept(p.drag, p.speed, DT)));
            p.speedWas.set(p.speed);
            p.spinWas.set(p.spin);
        }
        solids.near(pieces, DT);
        for (Hull h : hulls) solids.near(h.at().x, h.at().y, h.at().z, Math.min(HELD, h.radius()) + h.speed().length() * DT);
        solids.step(DT);
        for (Hull h : hulls) solids.read(h);
        long t2 = System.nanoTime();
        nsPhysics += t2 - t1;
        // what one of them does now is felt by the others in the next step only
        byte[] ahead = new byte[pieces.size()];
        solids.read(pieces, k -> ahead[k] = lives(pieces.get(k), true));
        List<Piece> was = new ArrayList<>(pieces);
        pieces.clear();
        still = was;
        waiting = was.size();
        try {
            for (int k = 0; k < ahead.length; k++) {
                Piece p = was.get(k);
                waiting--;
                if (fails == null && ahead[k] != STAYS && lives(p, false) == GOES) drop(p);
                else pieces.add(p);
            }
        } finally {
            // of an error on the way: those not looked at yet are still in the air
            if (waiting > 0) pieces.addAll(was.subList(was.size() - waiting, was.size()));
            waiting = 0;
        }
        nsPieces += System.nanoTime() - t2;
        if (fails != null) throw fails;
    }

    /** The physics had no body for a piece: nothing moves any more, {@link #finish} is all that is left to do. */
    private RuntimeException fails;
    /** All that was in the air before this step was looked at. */
    private List<Piece> still = List.of();
    private boolean spoilt;

    /** For tests: the physics gives way at the next piece. */
    public void spoil() {
        spoilt = true;
    }

    /** The last event was left open and closed by itself; for the log. */
    public boolean late;

    /** Rubble with nothing under it falls on. */
    private void slip() {
        if (guests) return;
        for (int i = rubble.size() - 1; i >= 0; i--) {
            int b = rubble.getInt(i), x = liesX[b], y = liesY[b], z = liesZ[b];
            if (fresh.contains(b) || at(x, y - 1, z).solid()) continue;
            leave(x, y, z, stuff[b]);
            piece(0, new int[]{b}, new int[1], new int[1], new int[1], new int[]{0}, 1, new Vector3f(x - x0 + .5f, y - y0 + .5f, z - z0 + .5f), 0, 0, 0, new Quaternionf(),
                    new Vector3f(), new Vector3f());
        }
    }

    /** Of a piece after a step: it broke or came to rest; it goes on; it touches more than itself, to be asked in its turn. */
    private static final byte GOES = 0, STAYS = 1, ASKS = 2;

    /**
     * Follows the piece after a step. {@code ahead}: of many at once on several threads, before any of them has changed what stands: most fly on or lie as they lay, and nothing but the piece itself is
     * touched. What is more than that is {@link #ASKS}, and nothing has been done.
     */
    private byte lives(Piece p, boolean ahead) {
        int s = p.size();
        if (p.at.y < -400) {
            if (ahead) return ASKS;
            // out of the world: nothing to lie on, but not lost either
            for (int k = 0; k < s; k++) {
                Vector3f c = p.centre(k, new Vector3f());
                crumbs.add(new Crumb(p.block[k], c.x, c.y, c.z, 0, 0, 0));
            }
            return GOES;
        }
        // the blow: change of speed beyond gravity, at the middle and at the rim
        Vector3f d = new Vector3f(p.speed).sub(p.speedWas).add(0, G * DT, 0), change = new Vector3f(d);
        float blow = d.length();
        if (s <= BIG) blow += .5f * p.radius * d.set(p.spin).sub(p.spinWas).length();
        Hull aboard = null;
        if (blow > .05f) {
            if (!ahead) aboard = press(p, blow, change);
            else if (!hulls.isEmpty() || leans(p) || guests && felt(p, blow)) return ASKS;
            if (guests && !ahead && felt(p, blow)) knocks(p, change);
        }
        boolean great = guests && s > BIG && time - p.born > .12f, crushed = false;
        if (great) {
            if (ahead) return ASKS;
            crushed = blow > .05f && yields(p, blow, change);
        }
        if (p.ground) {
            if (ahead) return ASKS;
            // what lay between a great piece and what stands, and bore less than came on it
            for (int k = 0; k < s; k++) {
                Vector3f c = p.centre(k, new Vector3f());
                crumbs.add(new Crumb(p.block[k], c.x, c.y, c.z, p.speed.x, p.speed.y, p.speed.z));
            }
            return GOES;
        }
        float lost = p.kg * (p.speedWas.lengthSquared() - p.speed.lengthSquared()) / 2;
        boolean young = time - p.born <= .12f;
        // thrown, not fallen: a wall's worth of brick or board does not come down whole from that and roll on
        boolean thrown = s == 1 && !young && blow > 3 && Math.hypot(p.speedWas.x, p.speedWas.z) > WHOLE && stuff[p.block[0]].rubble() <= 1;
        // what goes to bits tells of its energy itself
        boolean tells = blow > 1 && lost > 500 && !thrown, breaks = !young && s > 1 && (great ? crushed : blow > breaks(s)), crumbles = !guests && s > BIG && !young && (steps + p.id) % 6 == 0;
        if (ahead && (tells || breaks || thrown || crumbles)) return ASKS;
        p.told = tells ? lost / p.kg : 0;
        if (tells) struck(p, lost, change);
        if (great && (steps + p.id) % CARRIES == 0 && parts(p, blow > .05f, crushed)) return GOES;
        if (breaks) {
            if (s > BIG) chip(p);
            else shatter(p, s > 40 ? 14 : s > 8 ? 4 : 1, s > 40 ? .95f : .8f);
            return GOES;
        }
        if (thrown) {
            shatter(p, 1, 0);
            return GOES;
        }
        if (crumbles && crushes(p)) {
            chip(p);
            return GOES;
        }
        // beside a craft it rests on the ground or on the craft: one under way would carry it along for ever, one that pushes in vain goes past it for ever
        float moves = (aboard == null ? p.speed.length() : Math.min(p.speed.length(), p.speed.distance(aboard.speed()))) + .5f * p.spin.length();
        int still = moves < .6f ? p.still + 1 : Math.max(0, p.still - 1);
        // slow and long on its way, but on something: at the top of its flight a piece is slow too
        boolean lain = time - p.born > 5 && moves < 2 && s <= 40 && blow > .5f * G * DT, rests = still > (s > 40 ? 90 : 18) || lain;
        if (ahead && rests) return ASKS;
        p.still = still;
        if (!rests) return STAYS;
        if (s > 12) shatter(p, 5, .85f);
        else settle(p);
        return GOES;
    }

    private static boolean felt(Piece p, float blow) {
        return p.kg * blow * blow / 2 > FELT;
    }

    /** What stands right before the piece, on the side the blow came from, has had it, each face its share. */
    private void knocks(Piece p, Vector3f change) {
        float by = Math.max(Math.abs(change.y), Math.max(Math.abs(change.x), Math.abs(change.z)));
        int way = way(change), dx = way / 2 == 0 ? 1 - way % 2 * 2 : 0, dy = way / 2 == 1 ? 1 - way % 2 * 2 : 0, dz = way / 2 == 2 ? 1 - way % 2 * 2 : 0;
        Vector3f c = new Vector3f(), v = new Vector3f();
        LongOpenHashSet seen = new LongOpenHashSet();
        int first = knocks.size();
        for (int k = 0; k < p.size(); k++) {
            p.centre(k, c);
            int x = floor(c.x - .75f * dx) + x0, y = floor(c.y - .75f * dy) + y0, z = floor(c.z - .75f * dz) + z0;
            // rubble of its own is no building
            if (now.get(x, y, z) != Changed.NONE || !before.at(x, y, z).solid() || !seen.add(key(x, y, z))) continue;
            p.speedWas(c, v);
            knocks.add(new Knock(p.block[k], x, y, z, dx, dy, dz, 0, 0, Math.abs(v.x * dx + v.y * dy + v.z * dz)));
        }
        int n = knocks.size() - first;
        float push = p.kg * by / Math.max(1, n);
        // as the law has it of what a burst throws: the blow lasts as long as the block takes to go through its own thickness
        knocks.subList(first, knocks.size()).replaceAll(s -> new Knock(s.block, s.x, s.y, s.z, s.dx, s.dy, s.dz, push, (float) (push * s.speed / Math.max(.05, stuff[s.block].thickness())), s.speed));
    }

    /** The side a blow sends a piece to: 0 +x, 1 -x, 2 +y, 3 -y, 4 +z, 5 -z. */
    private static int way(Vector3f change) {
        float ax = Math.abs(change.x), ay = Math.abs(change.y), az = Math.abs(change.z);
        return ay >= ax && ay >= az ? change.y > 0 ? 2 : 3 : ax >= az ? change.x > 0 ? 0 : 1 : change.z > 0 ? 4 : 5;
    }

    /** Energy a piece lost in a step, where it meets what stands or lies; if nothing does, it met others in the air: on the side the blow came from. */
    private void struck(Piece p, float joules, Vector3f change) {
        int s = p.size(), n = Math.min(12, 1 + s / 12), m = 0, way = way(change);
        float dx = way / 2 == 0 ? .75f - way % 2 * 1.5f : 0, dy = way / 2 == 1 ? .75f - way % 2 * 1.5f : 0, dz = way / 2 == 2 ? .75f - way % 2 * 1.5f : 0;
        Vector3f c = new Vector3f(), d = new Vector3f();
        // five storeys that come down as one raise no dust under their roof
        int[] meets = s > 2 ? new int[s] : null;
        if (meets != null) for (int k = 0; k < s; k++) if (solid(floor(p.centre(k, c).x - dx) + x0, floor(c.y - dy) + y0, floor(c.z - dz) + z0)) meets[m++] = k;
        if (meets != null && m == 0) {
            float first = Float.MAX_VALUE;
            for (int k = 0; k < s; k++) first = Math.min(first, p.centre(k, c).x * dx + c.y * dy + c.z * dz);
            // a block deep, as its steps are .75 long
            for (int k = 0; k < s; k++) if (p.centre(k, c).x * dx + c.y * dy + c.z * dz < first + .75f) meets[m++] = k;
        }
        for (int i = 0; i < n; i++) {
            // the same draws either way: how a fall goes hangs on them
            int k = rnd.nextInt(s), o = rnd.nextInt(s);
            if (m > 0) p.centre(k = meets[k % m], c);
            else if (p.centre(o, d).y < p.centre(k, c).y) {
                k = o;
                c.set(d);
            }
            blows.add(new Blow(c.x, c.y, c.z, p.block[k], joules / n, Math.min(joules * (s == 1 ? SCUFFED : 1), p.kg * FINEST) / n));
        }
    }

    /** Fewer and larger pieces when there are too many. */
    private float size(float wanted) {
        float crowd = pieces.size() / (float) most;
        return crowd < .5f ? wanted : wanted * (1 + 6 * (crowd - .5f));
    }

    /** Speed a blow of this much breaks a piece of {@code n} blocks, m/s. */
    private static float breaks(int n) {
        return .6f + .6f / (float) Math.sqrt(n);
    }

    /**
     * A wave of air comes from a place and has gone over what is between {@code near} and {@code far} of it since it was last told. What stands is for whoever sent the wave; a piece in the air gets its push on
     * the face it shows, and that is a blow as any other, only on all its walls at once: of one it breaks by no great part stays whole. Places from the event's origin.
     */
    public void gust(double x, double y, double z, double near, double far, Gust by) {
        List<Piece> was = new ArrayList<>(pieces);
        pieces.clear();
        waiting = was.size();
        try {
            for (Piece p : was) {
                waiting--;
                Vector3f way = new Vector3f((float) (p.at.x - x), (float) (p.at.y - y), (float) (p.at.z - z));
                float from = way.length();
                if (fails != null || from < near || from >= far || from < 1e-3f) {
                    pieces.add(p);
                    continue;
                }
                way.div(from);
                // what a harder blow gives goes into breaking it, as with a block that an event throws; one that the wave meets again gets no more than that in all
                way.mul((float) Math.min(Math.max(0, WHOLE - p.speed.dot(way)), by.push(x0 + p.at.x, y0 + p.at.y, z0 + p.at.z) * face(p, way) / Math.max(1, p.kg)));
                p.speed.add(way);
                solids.speed(p, p.speed);
                int s = p.size();
                if (s == 1 || way.length() <= breaks(s)) {
                    pieces.add(p);
                    continue;
                }
                p.speedWas.set(p.speed);
                p.told = 0;
                shatter(p, s > 40 ? Math.max(14, 2 * s / most) : s > 8 ? 4 : 1, s > 40 ? .95f : .8f);
                drop(p);
            }
        } finally {
            if (waiting > 0) pieces.addAll(was.subList(was.size() - waiting, was.size()));
            waiting = 0;
        }
    }

    /** What a piece shows to who looks along {@code way}, m². */
    private static int face(Piece p, Vector3f way) {
        Vector3f side = Math.abs(way.y) > .9f ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0), up = new Vector3f();
        side.cross(way).normalize();
        way.cross(side, up);
        LongOpenHashSet seen = new LongOpenHashSet();
        Vector3f c = new Vector3f();
        for (int k = 0; k < p.size(); k++) {
            p.centre(k, c).sub(p.at);
            seen.add((long) Math.round(c.dot(side)) << 32 | Math.round(c.dot(up)) & 0xFFFFFFFFL);
        }
        return seen.size();
    }

    private void shatter(Piece p, int size, float keep) {
        int[] all = new int[p.size()];
        for (int i = 0; i < all.length; i++) all[i] = i;
        bits(p, all, all.length, size, keep, 1, .8f);
    }

    /** Breaks the picked blocks of a piece into parts of about {@code size}; {@code keep}: share that stays whole, of ground that sinks all. */
    private void bits(Piece p, int[] pick, int n, float size, float keep, float slow, float jitter) {
        Vector3f c = new Vector3f();
        int m = 0;
        for (int i = 0; i < n; i++) {
            int k = pick[i];
            if (rnd.nextFloat() <= keep || stuff[p.block[k]].rubble() > 1) {
                pick[m++] = k;
                continue;
            }
            p.centre(k, c);
            // the piece has told what it lost in this blow; a crumb adds what it still had, and both share one limit
            float kg = (float) stuff[p.block[k]].mass(), went = kg * Math.max(0, p.speedWas.lengthSquared() / 2 - p.told);
            blows.add(new Blow(c.x, c.y, c.z, p.block[k], went, Math.min(went, kg * Math.max(0, FINEST - p.told))));
            crumbs.add(new Crumb(p.block[k], c.x, c.y, c.z, p.speed.x * .5f, p.speed.y * .3f, p.speed.z * .5f));
        }
        if (m == 0) return;
        Groups g = new Groups(p.lx, p.ly, p.lz, pick, m);
        g.shatter(Math.round(m / size(size)), rnd);
        g.connect();
        for (int i = 0; i < g.count; i++) {
            int[] q = g.of(i);
            part(p, q, q.length, slow, jitter);
        }
    }

    /** A big piece: the part that is {@link #caught} breaks as deep as it came in fast, the rest stays one piece. */
    private void chip(Piece p) {
        int n = p.size(), hits = 0;
        float[] hit = new float[256];
        Vector3f c = new Vector3f(), tmp = new Vector3f(), lowest = new Vector3f(0, 1e9f, 0);
        for (int k = 0; k < n; k++) {
            p.centre(k, c);
            if (c.y < lowest.y) lowest.set(c);
            if (guests ? !on[k] || rnd.nextFloat() > .8f : !meets(c)) continue;
            // enough places for the shape of the wound; every contact of a wide floor would cost its square
            int o = hits < 64 ? hits++ : rnd.nextInt(64);
            hit[o * 4] = c.x;
            hit[o * 4 + 1] = c.y;
            hit[o * 4 + 2] = c.z;
            hit[o * 4 + 3] = Math.max(0, p.speedWas(c, tmp) - 7) * .45f;
        }
        if (hits == 0) {
            hit[0] = lowest.x;
            hit[1] = lowest.y;
            hit[2] = lowest.z;
            hit[3] = 0;
            hits = 1;
        }
        int[] lost = new int[n], rest = new int[n];
        int a = 0, b = 0;
        for (int k = 0; k < n; k++) {
            p.centre(k, c);
            float near = 9;
            for (int i = 0; i < hits; i++) near = Math.min(near, c.distance(hit[i * 4], hit[i * 4 + 1], hit[i * 4 + 2]) - hit[i * 4 + 3]);
            if (near < 1.3f + rnd.nextFloat() * .9f) lost[a++] = k;
            else rest[b++] = k;
        }
        if (b > 0) {
            Groups g = new Groups(p.lx, p.ly, p.lz, rest, b);
            g.connect();
            for (int i = 0; i < g.count; i++) {
                int[] q = g.of(i);
                part(p, q, q.length, 1, 0);
            }
        }
        if (a > 0) bits(p, lost, a, 3, .85f, .6f, 2);
    }

    /** Of today's way: whether it touches what stands, by chance less often. */
    private boolean meets(Vector3f c) {
        boolean under = full(c.x, c.y - .9f, c.z);
        return (under || full(c.x + .8f, c.y, c.z) || full(c.x - .8f, c.y, c.z) || full(c.x, c.y, c.z + .8f) || full(c.x, c.y, c.z - .8f)) && rnd.nextFloat() <= (under ? .8f : .6f);
    }

    /** A big piece leans on so few blocks that they cannot bear it: that edge crumbles and the lean goes on. */
    private boolean crushes(Piece p) {
        double bears = 0;
        Vector3f c = new Vector3f();
        for (int k = 0; k < p.size(); k++) {
            p.centre(k, c);
            if (full(c.x, c.y - .75f, c.z)) bears += stuff[p.block[k]].hold().crush();
        }
        return bears > 0 && p.mass > bears;
    }

    /** Steps between two questions what a great piece carries of itself. */
    private static final int CARRIES = 6;
    /** What a great piece is caught on: by its block, whether something is right before it on the side the blow came from; and of other pieces, which. */
    private boolean[] on = new boolean[1024];
    private final List<Piece> between = new ArrayList<>();
    private final Long2ObjectOpenHashMap<Piece> flies = new Long2ObjectOpenHashMap<>();
    private int fliesAt = -1;

    /** Weights of a block that what it is caught on bears: each place as much as the weaker of the two that meet there. */
    private double caught(Piece p, Vector3f change) {
        if (fliesAt != steps) {
            fliesAt = steps;
            flies.clear();
            Vector3f c = new Vector3f();
            for (Piece q : still) for (int k = 0; k < q.size(); k++) {
                q.centre(k, c);
                flies.put(key(floor(c.x), floor(c.y), floor(c.z)), q);
            }
        }
        int way = way(change), s = p.size();
        float dx = way / 2 == 0 ? .75f - way % 2 * 1.5f : 0, dy = way / 2 == 1 ? .75f - way % 2 * 1.5f : 0, dz = way / 2 == 2 ? .75f - way % 2 * 1.5f : 0;
        if (on.length < s) on = new boolean[2 * s];
        between.clear();
        double bears = 0;
        Vector3f c = new Vector3f();
        for (int k = 0; k < s; k++) {
            p.centre(k, c);
            double own = stuff[p.block[k]].hold().crush();
            c.sub(dx, dy, dz);
            Stuff there = at(floor(c.x) + x0, floor(c.y) + y0, floor(c.z) + z0);
            on[k] = there.solid() || hull(c.x, c.y, c.z);
            if (on[k]) bears += there.solid() && there.hold().crush() > 0 ? Math.min(own, there.hold().crush()) : own;
            else {
                Piece q = flies.get(key(floor(c.x), floor(c.y), floor(c.z)));
                if (q == null || q == p) continue;
                on[k] = true;
                bears += own;
                if (q.size() <= 12) between.add(q);
            }
        }
        if (bears > 0) return bears;
        // on an edge or a corner of something: by what of it lies farthest that way
        float first = Float.MAX_VALUE;
        for (int k = 0; k < s; k++) first = Math.min(first, p.centre(k, c).x * dx + c.y * dy + c.z * dz);
        for (int k = 0; k < s; k++) if (p.centre(k, c).x * dx + c.y * dy + c.z * dz < first + .2f) {
            on[k] = true;
            bears += stuff[p.block[k]].hold().crush();
        }
        return bears;
    }

    /**
     * What a great piece is caught on stops it no harder than those blocks bear: beyond that they are crushed, and the rest goes on with the speed that is left. True: they are, and its foot is to go.
     */
    private boolean yields(Piece p, float blow, Vector3f change) {
        double bears = caught(p, change);
        float may = (float) (bears / p.mass) * G * DT;
        p.load += Math.min(blow, may);
        p.pressed.add(new Vector3f(change).mul(Math.min(1, may / blow)));
        if (blow <= may || blow <= breaks(p.size()) && (p.mass <= bears || blow < .5f * G * DT)) return false;
        for (Piece q : between) q.ground = true;
        float share = Math.min(1, may / blow);
        p.speed.set(change).mul(share).add(p.speedWas).sub(0, G * DT, 0);
        p.spin.sub(p.spinWas).mul(share).add(p.spinWas);
        return true;
    }

    /** What of a great piece is joined too weakly to what it is caught on breaks off ({@link Carried}). {@code touches}: it meets something in this very step; {@code crushed}: what it is caught on goes to bits with it. */
    private boolean parts(Piece p, boolean touches, boolean crushed) {
        float times = p.load / (CARRIES * G * DT);
        Vector3f change = new Vector3f(p.pressed);
        p.load = 0;
        p.pressed.set(0);
        if (!touches || times < .2f) return false;
        int s = p.size();
        caught(p, change);
        // against what presses it, in its own axes
        Vector3f up = p.turn.transformInverse(change, new Vector3f());
        int way = way(up);
        int[] a = way / 2 == 0 ? p.ly : p.lx, h = way / 2 == 0 ? p.lx : way / 2 == 1 ? p.ly : p.lz, b = way / 2 == 2 ? p.ly : p.lz;
        if (way % 2 == 1) {
            h = h.clone();
            for (int k = 0; k < s; k++) h[k] = -h[k];
        }
        Stuff[] is = new Stuff[s];
        for (int k = 0; k < s; k++) is[k] = stuff[p.block[k]];
        boolean[] breaks = Carried.breaks(is, a, h, b, Arrays.copyOf(on, s), times);
        if (breaks == null) return false;
        int[] rest = new int[s], off = new int[s], foot = new int[s];
        int r = 0, o = 0, f = 0;
        for (int k = 0; k < s; k++) if (breaks[k]) off[o++] = k; else if (crushed && on[k]) foot[f++] = k; else rest[r++] = k;
        if (r + f == 0) return false;
        for (int half = 0; half < 2; half++) {
            if ((half == 0 ? r : o) == 0) continue;
            Groups g = new Groups(p.lx, p.ly, p.lz, half == 0 ? rest : off, half == 0 ? r : o);
            g.connect();
            for (int i = 0; i < g.count; i++) {
                int[] q = g.of(i);
                part(p, q, q.length, 1, 0);
            }
        }
        if (f > 0) bits(p, foot, f, 3, .85f, .6f, 2);
        return true;
    }

    private final int[] leans = new int[512];

    /** The block of the frame right under this one of the piece, below 0 for none. */
    private int under(Piece p, int k, Vector3f c) {
        p.centre(k, c);
        return frame.at(floor(c.x) + x0, floor(c.y - .75f) + y0, floor(c.z) + z0);
    }

    /** It lies on something the frame knows. */
    private boolean leans(Piece p) {
        Vector3f c = new Vector3f();
        for (int k = 0; frame != null && k < p.size(); k++) if (under(p, k, c) >= 0) return true;
        return false;
    }

    /** The load of a blow, or of a weight at rest, on the standing blocks right under the piece. The craft it touches, or null. */
    private @Nullable Hull press(Piece p, float blow, Vector3f change) {
        if (frame == null && hulls.isEmpty()) return null;
        Hull aboard = null;
        Vector3f c = new Vector3f();
        int under = 0, on = 0;
        int[] nodes = leans;
        for (int k = 0; frame != null && k < p.size() && under < nodes.length; k++) {
            int i = under(p, k, c);
            if (i >= 0) nodes[under++] = i;
        }
        List<IntOpenHashSet> hit = new ArrayList<>(hulls.size());
        for (Hull h : hulls) {
            var cells = new IntOpenHashSet();
            hit.add(cells);
            if (h.at().distance(p.at) > h.radius() + p.radius + 1.5f) continue;
            for (int k = 0; k < p.size() && cells.size() < 512; k++) h.near(p.centre(k, c), cells);
            on += cells.size();
        }
        double load = Math.min(150, p.mass * blow / (G * DT) * .6 / Math.max(1, under + on));
        for (int i = 0; i < under; i++) frame.press(nodes[i], load);
        for (int i = 0; on > 0 && i < hulls.size(); i++) {
            float share = (float) hit.get(i).size() / on;
            if (share > .5f) aboard = hulls.get(i);
            if (share > 0) hulls.get(i).struck(p.mass * share, change.x, change.y, change.z);
            for (int cell : hit.get(i)) hulls.get(i).press(cell, load);
        }
        return aboard;
    }

    private void settle(Piece p) {
        int n = p.size();
        Integer[] order = new Integer[n];
        Vector3f[] c = new Vector3f[n];
        for (int k = 0; k < n; k++) {
            order[k] = k;
            c[k] = p.centre(k, new Vector3f());
        }
        Arrays.sort(order, (i, j) -> Float.compare(c[i].y, c[j].y));
        for (int k : order) {
            int b = p.block[k], x = floor(c[k].x) + x0, z = floor(c[k].z) + z0, y = Column.up(this::at, this::solid, x, floor(c[k].y + .25f) + y0, z);
            // no place for it is known; a thing with something inside went as an item when it left
            if (y == Column.NOWHERE || stuff[b].rubble() == 0) {
                crumbs.add(new Crumb(b, c[k].x, c[k].y, c[k].z, 0, 0, 0));
                continue;
            }
            y = Column.down(this::solid, x, y, z);
            // a heap runs down where it is steeper than its own slope
            for (int s = 0; s < 8; s++) {
                int best = y - 1, bx = 0, bz = 0, off = rnd.nextInt(4);
                for (int i = 0; i < 4; i++) {
                    int q = i + off & 3, nx = x + (q == 0 ? 1 : q == 1 ? -1 : 0), nz = z + (q == 2 ? 1 : q == 3 ? -1 : 0);
                    if (at(nx, y, nz).solid()) continue;
                    int ny = Column.down(this::solid, nx, y, nz);
                    // a heap leans on a fence, it does not run into it
                    if (ny < best && at(nx, ny, nz).hold().weight() <= 0) {
                        best = ny;
                        bx = nx;
                        bz = nz;
                    }
                }
                if (best == y - 1) break;
                x = bx;
                y = best;
                z = bz;
            }
            if (caught(x, floor(c[k].y + .25f) + y0, y, z)) crumbs.add(new Crumb(b, c[k].x, c[k].y, c[k].z, 0, 0, 0));
            else if (comes(b, x, y, z, c[k].x, c[k].y, c[k].z, new Quaternionf(p.turn))) fresh.add(b);
        }
    }

    /** The block comes to rest in the cell, if what stands there lets it; else it goes to bits. */
    private boolean comes(int b, int x, int y, int z, float fx, float fy, float fz, Quaternionf turn) {
        Stuff there = at(x, y, z);
        // a fence or a crown stands in the only place left: it stays, and a block laid over it would be one the world never gets
        if (there.hold().weight() > 0) {
            crumbs.add(new Crumb(b, fx, fy, fz, 0, 0, 0));
            return false;
        }
        if (there.form() != Stuff.Form.VOID && !guests) {
            // grass, a torch: crushed
            crumbs.add(new Crumb(leave(x, y, z, there), x - x0 + .5f, y - y0 + .5f, z - z0 + .5f, 0, 0, 0));
            if (frame != null) frame.remove(x, y, z);
        }
        lies(b, x, y, z, fx, fy, fz, turn);
        return true;
    }

    /** The block comes to rest in the cell; {@code fx, fy, fz}: where it was the moment before. */
    private void lies(int b, int x, int y, int z, float fx, float fy, float fz, Quaternionf turn) {
        now.put(x, y, z, b);
        liesX[b] = x;
        liesY[b] = y;
        liesZ[b] = z;
        rubble.add(b);
        if (solids != null) solids.changed(x - x0, y - y0, z - z0);
        if (frame != null) carry(x, y, z, stuff[b].hold().weight());
        rests.add(new Rest(b, x, y, z, fx, fy, fz, turn));
    }

    /** A craft is in the way down, or in the place itself: rubble lies in the world's cells, and there is none for it on a craft or in it. */
    private boolean caught(int x, int from, int y, int z) {
        for (int k = Math.max(from, y); k >= y && !hulls.isEmpty(); k--) if (hull(x - x0 + .5f, k - y0 + .5f, z - z0 + .5f)) return true;
        return false;
    }

    /** Stops the motion where it is and gives the end: pieces in the air drop, the rest falls by {@link Fall}. For a server that stops, and for a fall whose motion met an error. */
    public void finish() {
        Split.enter();
        try {
            end();
        } finally {
            Split.leave();
        }
    }

    private void end() {
        // places still to be looked at without a look to come: the last one met an error
        if (open > 0 || due || owes || asks || !px.isEmpty()) {
            open = 0;
            due = owes = false;
            looked = -100;
            look();
        }
        // first what still stands and will not, then what lay on it, then what is in the air: else rubble would lie on what goes from under it
        List<Fall> falls = new ArrayList<>();
        while (frame != null) {
            Fall f = Fall.still(this::at, frame);
            falls.add(f);
            for (int[] c : f.fell) ends.put(key(c[0], c[1], c[2]), leave(c[0], c[1], c[2], at(c[0], c[1], c[2])));
            if (moves == stands) break;
            stands = moves;
            drop(hangs());
        }
        // and no more questions to it
        Frame over = frame;
        frame = null;
        // what has come to lie is its owner's, who has been told: he says what becomes of it
        List<Integer> loose = guests ? new ArrayList<>() : new ArrayList<>(rubble);
        loose.sort((i, j) -> Integer.compare(liesY[i], liesY[j]));
        for (int b : loose) {
            int x = liesX[b], y = Column.down(this::solid, x, liesY[b], liesZ[b]), z = liesZ[b];
            if (y == liesY[b]) continue;
            leave(x, liesY[b], z, stuff[b]);
            comes(b, x, y, z, x - x0 + .5f, y - y0 + .5f, z - z0 + .5f, new Quaternionf());
        }
        for (Fall f : falls) {
            f.lay();
            for (int[] c : f.lies) comes(ends.remove(key(c[3], c[4], c[5])), c[0], c[1], c[2], c[0] - x0 + .5f, c[1] - y0 + .5f, c[2] - z0 + .5f, new Quaternionf());
        }
        if (over != null) over.leave();
        // what lies nowhere went to bits
        for (int k : ends.values()) crumbs.add(new Crumb(k, liesX[k] - x0 + .5f, liesY[k] - y0 + .5f, liesZ[k] - z0 + .5f, 0, 0, 0));
        ends.clear();
        List<Piece> last = new ArrayList<>(pieces);
        last.sort((p, q) -> Float.compare(p.at.y, q.at.y));
        for (Piece p : last) {
            settle(p);
            // out of the list with its body: whoever ends this halfway frees what is still in it
            pieces.remove(p);
            drop(p);
        }
    }

    private final Long2IntOpenHashMap ends = new Long2IntOpenHashMap();
}
