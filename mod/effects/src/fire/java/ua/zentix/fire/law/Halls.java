package ua.zentix.fire.law;

import it.unimi.dsi.fastutil.bytes.ByteArrayList;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2IntLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.Roofs;

/**
 * The air under roofs that a fire has to do with: each run of it that hangs together is a {@link Hall}, cut into pieces a block high, by cubes of 8 and at narrow places, whose air {@link Draft} moves. Air with no roof over it,
 * and at the edge of one, is the yard: it has no state. When blocks round a hall change it is read anew, and its air goes over place by place.
 */
public final class Halls {
    /** Air past this many blocks of one hall, by its way from where the hall was found, is the yard's. */
    static final int MOST = 130_000;
    /** A hall of more blocks than this is read anew the seldomer the larger it is. */
    static final int LARGE = 10_000;
    /** A piece of fewer blocks goes to one beside it: the quickest stream through the smallest piece says how long a step is. */
    private static final int SMALL = 16;
    /** A passage one wide is an opening and no room where it is no longer than this. */
    private static final int THROAT = 2;
    /** So few blocks of air under a roof and open to the yard are the yard: what is left standing of a house is full of them. */
    private static final int NOOK = 24;
    /** Of a wall's face, its seams: a shut house loses a share of its air each minute and presses nothing (est.). */
    private static final double SEAM = 3e-4;
    /** Sides of a face: what lies over the air, under it, beside it. */
    static final byte CEILING = 0, FLOOR = 1, WALL = 2;

    /** One run of air. Its arrays are never changed once read; what moves is in {@link #air}. */
    static final class Hall {
        final Draft air = new Draft();
        final LongArrayList cells = new LongArrayList();
        final Long2IntOpenHashMap piece = new Long2IntOpenHashMap();
        int n;
        /** Of each piece: blocks of air, the piece over most of it or -1, its walls that do not burn, and of them the floor. */
        int[] size, above, inert, floor;
        /** The first place of each, by which a save finds it again; where the hall itself was found. */
        long[] first;
        long from;
        /** How warm those are, K over the world. */
        double[] wall;
        /** W of flames' light in each, for what stands round it. */
        double[] light;
        /** kg of oxygen a second its flames took in the last step. */
        double[] used;
        /** What can burn or burst round it: where, beside which piece, on which side. */
        final LongArrayList face = new LongArrayList();
        final IntArrayList of = new IntArrayList();
        final ByteArrayList side = new ByteArrayList();
        Cell[] cell;
        /** Openings to the yard: the place outside each, and the link that is its share of. */
        final LongArrayList mouth = new LongArrayList();
        final IntArrayList lets = new IntArrayList();
        /** The side of its place each opening is on. */
        final ByteArrayList way = new ByteArrayList();
        final IntArrayList parts = new IntArrayList();
        int x0 = Integer.MAX_VALUE, y0 = x0, z0 = x0, x1 = Integer.MIN_VALUE, y1 = x1, z1 = x1, roofs;
        long read;
        /** The fire's second it was read in. */
        double found;
        boolean lost, gone;
        /** Whose flames filled it, the strongest that may spread; -1: nobody's that may. */
        int by = -1;
        /** W burnt in it in the last step. */
        double watts;

        void rest() {
            size = new int[n]; first = new long[n]; above = new int[n]; inert = new int[n]; floor = new int[n]; wall = new double[n]; light = new double[n]; used = new double[n];
            cell = new Cell[face.size()];
        }
    }

    /** What a point of smoky air is asked by, on any thread: never changed once made. */
    record Smoke(int x0, int y0, int z0, int x1, int y1, int z1, Long2IntOpenHashMap piece, double[] soot) {}

    private final Place place;
    private final Changes changes;
    private final Cubes<Hall> halls = new Cubes<>();
    final List<Hall> all = new ArrayList<>();
    private final Roofs roofs;
    double clock;
    private boolean blind;
    private int high;
    private volatile Long2ObjectOpenHashMap<List<Smoke>> smoke = new Long2ObjectOpenHashMap<>();
    /** Halls a new one took a part of: the rest of each is read anew. */
    private final List<Hall> torn = new ArrayList<>();

    Halls(Place place, Changes changes) {
        this.place = place;
        this.changes = changes;
        roofs = new Roofs(new Roofs.Sky() {
            @Override
            public int at(int x, int y, int z) {
                return keepsOff(place.at(x, y, z));
            }

            @Override
            public int top(int x, int z) {
                return place.top(x, z);
            }
        });
    }

    static int keepsOff(@Nullable Stuff s) {
        return s == null ? -1 : s != Stuff.AIR && s != Stuff.LEAVES && s != Stuff.GRASS ? 1 : 0;
    }

    static boolean walls(Stuff s) {
        return s.shuts || s == Stuff.THIN;
    }

    private int roof(int x, int y, int z) {
        int up = roofs.over(x, y, z);
        high = Math.max(high, y + (up > 0 ? up : 64));
        blind |= up < 0;
        return up;
    }

    /** Has a roof, and does not stand at its edge: air under the eaves is out of doors. */
    private boolean inside(int x, int y, int z) {
        if (roof(x, y, z) <= 0) return false;
        for (int s = 2; s < 6; s++) {
            int a = x + Fire.SIDES[s][0], b = z + Fire.SIDES[s][2];
            Stuff there = place.at(a, y, b);
            blind |= there == null;
            if (there == null || !there.shuts && roof(a, y, b) <= 0) return false;
        }
        return true;
    }

    boolean any() {
        return !all.isEmpty() || !saved.isEmpty();
    }

    void clear() {
        for (Hall h : all) h.gone = true;
        saved.clear();
        torn.clear();
        asleep.clear();
        old = null;
        reading = null;
        all.clear();
        halls.clear();
        roofs.clear();
        smoke = new Long2ObjectOpenHashMap<>();
    }

    // ---- finding them

    /** Whether all round it stands as it was read. */
    boolean holds(Hall h) {
        return !h.lost && changes.holds(h.read, h.cells.getLong(0), h.x0 - 2, h.y0 - 1, h.z0 - 2, h.x1 + 2, Math.max(h.roofs, h.y1 + 1), h.z1 + 2);
    }

    /** Those that are no more leave the list: never while somebody goes through it. */
    void sweep() {
        all.removeIf(h -> h.gone);
    }

    /** It is as the yard is: let go of, and its places with the next search. */
    void sleep(Hall h) {
        h.gone = true;
        asleep.add(h);
    }

    // ---- the search of a step, a part at a time: whoever needs the law meanwhile waits for one part and not for a great hall

    private enum Look {ASLEEP, AGAIN, SOUGHT, SAVED, TORN}

    /** Places looked at in one part: some tenths of a millisecond. */
    private static final int PART = 512;
    /** A hall whose walls burn away loses a block in each step: it is read anew no oftener than so many seconds. */
    private static final double REREAD = 3;
    private Look look = Look.ASLEEP;
    private final List<Hall> asleep = new ArrayList<>();
    private List<Hall> again = List.of();
    private final LongArrayList sought = new LongArrayList();
    /** Whose six sides the first of those are. */
    private final List<Cell> askers = new ArrayList<>();
    private int next, left;
    /** The hall whose places are gone through: first for what is left of it, then to let go of them. */
    private @Nullable Hall old;
    private int oldAt;
    private @Nullable Reading reading;

    void begin() {
        roofs.clear();
        look = Look.ASLEEP;
        sought.clear();
        askers.clear();
    }

    /** The air on all sides of what burns is looked for. */
    void beside(Cell c) {
        askers.add(c);
        for (int[] s : Fire.SIDES) sought.add(Place.key(c.x + s[0], c.y + s[1], c.z + s[2]));
    }

    /** The air of a place is looked for; after all {@link #beside}. */
    void of(long at) {
        sought.add(at);
    }

    /** Does a part of it; true: all is found. */
    boolean find() {
        if (reading != null) {
            if (!reading.on()) return false;
            Hall is = reading.is;
            reading = null;
            found(is);
            return false;
        }
        for (left = PART; left > 0 && reading == null; left--) if (!goOn()) return true;
        return false;
    }

    private boolean goOn() {
        if (old != null) {
            renew(old);
            return true;
        }
        switch (look) {
            case ASLEEP -> {
                if (!asleep.isEmpty()) {
                    old = asleep.removeLast();
                    oldAt = old.cells.size();
                } else {
                    look = Look.AGAIN;
                    again = List.copyOf(all);
                    next = 0;
                }
            }
            case AGAIN -> {
                if (next < again.size()) {
                    left -= 31;
                    Hall h = again.get(next++);
                    if (!h.gone && clock - h.found >= REREAD * Math.max(1, h.cells.size() / (double) LARGE) && !holds(h)) anew(h);
                } else {
                    look = Look.SOUGHT;
                    again = List.of();
                    next = 0;
                }
            }
            case SOUGHT -> {
                if (next < sought.size()) {
                    if (next % 6 == 0 && next / 6 < askers.size()) askers.get(next / 6).seek = false;
                    seek(sought.getLong(next++));
                } else {
                    // rooms of a save in which nothing burns any more: shut, and hot still
                    look = Look.SAVED;
                    sought.clear();
                    askers.clear();
                    sought.addAll(saved.keySet());
                    next = 0;
                }
            }
            case SAVED -> {
                if (next < sought.size()) {
                    long at = sought.getLong(next++);
                    if (place.ready(Place.x(at), Place.z(at))) seek(at);
                } else {
                    look = Look.TORN;
                }
            }
            case TORN -> {
                if (torn.isEmpty()) return false;
                anew(torn.removeLast());
            }
        }
        return true;
    }

    /** Blocks round it are others now: what is left of it is read anew and has its air. From the same place first: a hall with no end is then the same part of it again. */
    private void anew(Hall h) {
        h.gone = true;
        old = h;
        oldAt = -1;
    }

    private void renew(Hall h) {
        int all = h.cells.size();
        if (oldAt >= 2 * all) {
            old = null;
            return;
        }
        int i = oldAt++;
        long at = i < 0 ? h.from : h.cells.getLong(i % all);
        if (halls.get(at) != h) return;
        if (i < all) seek(at);
        // no room any more: its air is the yard's
        else halls.remove(at, h);
    }

    /** The hall of a place of air, read if nobody has yet; {@link #found} hears of it. */
    private void seek(long at) {
        Hall was = halls.get(at);
        if (was != null && !was.gone) {
            found(was);
            return;
        }
        int x = Place.x(at), y = Place.y(at), z = Place.z(at);
        Stuff s = place.at(x, y, z);
        blind = false;
        high = Integer.MIN_VALUE;
        if (s == null || walls(s) || s == Stuff.WATER || !inside(x, y, z)) found(null);
        else reading = new Reading(at, was == null ? 64 : was.cells.size());
    }

    /** What was sought last has its answer; null: it is out of doors. */
    private void found(@Nullable Hall is) {
        if (old != null) return;
        if (look == Look.SOUGHT && next % 6 == 0 && next / 6 <= askers.size()) askers.get(next / 6 - 1).seek |= blind;
        if (look == Look.SAVED && is == null) saved.remove(sought.getLong(next - 1));
    }

    /** One hall on its way from the first place of it to a {@link Hall}. Nobody sees anything of it before its last part. */
    private final class Reading {
        private enum Part {FLOOD, ORDER, WALLS, CUT, SMALL, JOIN, NUMBER, SIZE, LINK, NAME, TAKE}

        final Hall h = new Hall();
        /** Once it is read: {@link #h}, or null where it is the yard. */
        @Nullable Hall is;
        private final LongArrayList cells = h.cells;
        private final Long2IntOpenHashMap at = h.piece;
        private Part part = Part.FLOOD;
        private int i, all, parts;
        private int[] of, to, best, number, level;
        private boolean[] narrow;
        private final IntArrayList first = new IntArrayList(), size = new IntArrayList(), q = new IntArrayList();
        private final Long2IntLinkedOpenHashMap beside = new Long2IntLinkedOpenHashMap();
        // by what they are put in order: z, x, y in turn, each by counting
        private long[] from, sorted;
        private int[] counts;
        private int key;
        private boolean counted;
        // by pair of pieces and kind: faces of both wide, of a throat, upward; to the yard by side, up and down
        private final Long2IntLinkedOpenHashMap links = new Long2IntLinkedOpenHashMap();
        private final LongArrayList outs = new LongArrayList();
        private int[] walls;
        // of each piece what its places brought
        private int[] had;
        private double[] m, e, w;
        private double[][] kg;
        private boolean any;

        Reading(long from, int likely) {
            at.ensureCapacity(likely);
            cells.ensureCapacity(likely);
            at.defaultReturnValue(-1);
            h.read = changes.step();
            h.found = clock;
            h.from = from;
            cells.add(from);
            at.put(from, 0);
        }

        private void start(Part next) {
            part = next;
            i = 0;
        }

        /** Does a part of it; true: it is done. */
        boolean on() {
            int end = part == Part.FLOOD ? i + PART / 2 : Math.min(all, i + PART);
            switch (part) {
                case FLOOD -> {
                    for (; i < end && i < cells.size(); i++) flood(cells.getLong(i));
                    if (i < cells.size()) return false;
                    if (cells.size() < NOOK && opens(h)) return true;
                    all = cells.size();
                    from = cells.toLongArray();
                    sorted = new long[all];
                    counts = new int[h.z1 - h.z0 + 2];
                    start(Part.ORDER);
                }
                case ORDER -> {
                    for (; i < end; i++) {
                        int k = key == 0 ? Place.z(from[i]) - h.z0 : key == 1 ? Place.x(from[i]) - h.x0 : Place.y(from[i]) - h.y0;
                        if (counted) sorted[counts[k]++] = from[i];
                        else counts[k + 1]++;
                    }
                    if (i < all) return false;
                    i = 0;
                    counted = !counted;
                    if (counted) {
                        for (int k = 1; k < counts.length; k++) counts[k] += counts[k - 1];
                        return false;
                    }
                    long[] was = from;
                    from = sorted;
                    sorted = was;
                    if (++key < 3) {
                        counts = new int[key == 1 ? h.x1 - h.x0 + 2 : h.y1 - h.y0 + 2];
                        return false;
                    }
                    // where the search began is no part of the answer: by height, then x, then z
                    cells.setElements(from);
                    from = sorted = null;
                    of = new int[all];
                    narrow = new boolean[all];
                    start(Part.WALLS);
                }
                case WALLS -> {
                    for (; i < end; i++) {
                        long c = cells.getLong(i);
                        at.put(c, i);
                        int x = Place.x(c), y = Place.y(c), z = Place.z(c);
                        of[i] = -1;
                        narrow[i] = wall(x - 1, y, z) && wall(x + 1, y, z) || wall(x, y, z - 1) && wall(x, y, z + 1);
                    }
                    if (i == all) start(Part.CUT);
                }
                case CUT -> {
                    // first by layer and cube, rooms and passages apart
                    for (; i < end; i++) if (of[i] < 0) cut(i);
                    if (i == all) start(Part.SMALL);
                }
                case SMALL -> {
                    // what is too small goes to the widest beside it that is large enough; a doorway to the larger of its two rooms
                    for (; i < end; i++) {
                        if (size.getInt(of[i]) >= SMALL) continue;
                        long c = cells.getLong(i);
                        int x = Place.x(c), y = Place.y(c), z = Place.z(c);
                        for (int s = 2; s < 6; s++) {
                            int j = at.get(Place.key(x + Fire.SIDES[s][0], y, z + Fire.SIDES[s][2]));
                            if (j >= 0 && of[j] != of[i]) beside.addTo((long) of[i] << 32 | of[j], 1);
                        }
                    }
                    if (i == all) start(Part.JOIN);
                }
                case JOIN -> {
                    join();
                    start(Part.NUMBER);
                }
                case NUMBER -> {
                    for (; i < end; i++) {
                        int p = of[i];
                        while (to[p] != p) p = to[p];
                        if (number[p] < 0) number[p] = h.n++;
                        of[i] = number[p];
                    }
                    if (i < all) return false;
                    h.rest();
                    level = new int[h.n];
                    start(Part.SIZE);
                }
                case SIZE -> {
                    for (; i < end; i++) {
                        int p = of[i];
                        if (h.size[p]++ == 0) {
                            h.first[p] = cells.getLong(i);
                            level[p] = Place.y(h.first[p]);
                        }
                    }
                    if (i < all) return false;
                    for (int p = 0; p < h.n; p++) h.air.piece(h.size[p], level[p] - h.y0, level[p] + 1 - h.y0);
                    walls = new int[h.n];
                    start(Part.LINK);
                }
                case LINK -> {
                    for (; i < end; i++) link(i);
                    if (i < all) return false;
                    links();
                    start(Part.NAME);
                }
                case NAME -> {
                    for (; i < end; i++) at.put(cells.getLong(i), of[i]);
                    if (i < all) return false;
                    had = new int[h.n];
                    m = new double[h.n];
                    e = new double[h.n];
                    w = new double[h.n];
                    kg = new double[Draft.KINDS][h.n];
                    start(Part.TAKE);
                }
                case TAKE -> {
                    for (; i < end; i++) take(cells.getLong(i), of[i]);
                    if (i < all) return false;
                    taken();
                    if (!saved.isEmpty()) wakes(h);
                    h.lost = blind;
                    h.roofs = high;
                    Halls.this.all.add(h);
                    is = h;
                    return true;
                }
            }
            return false;
        }

        private void flood(long c) {
            int x = Place.x(c), y = Place.y(c), z = Place.z(c);
            h.x0 = Math.min(h.x0, x); h.y0 = Math.min(h.y0, y); h.z0 = Math.min(h.z0, z); h.x1 = Math.max(h.x1, x); h.y1 = Math.max(h.y1, y); h.z1 = Math.max(h.z1, z);
            if (cells.size() >= MOST) return;
            for (int[] d : Fire.SIDES) {
                long next = Place.key(x + d[0], y + d[1], z + d[2]);
                if (at.containsKey(next)) continue;
                Stuff s = place.at(x + d[0], y + d[1], z + d[2]);
                blind |= s == null;
                if (s == null || walls(s) || s == Stuff.WATER || !inside(x + d[0], y + d[1], z + d[2])) continue;
                // what belongs to a hall without an end stays with it, and is the yard to this one
                Hall has = halls.get(next);
                if (has != null && !has.gone && has.cells.size() >= MOST) continue;
                at.put(next, 0);
                cells.add(next);
            }
        }

        private void cut(int from) {
            int p = first.size();
            first.add(from);
            of[from] = p;
            q.clear();
            q.add(from);
            for (int k = 0; k < q.size(); k++) {
                long c = cells.getLong(q.getInt(k));
                int x = Place.x(c), y = Place.y(c), z = Place.z(c);
                for (int s = 2; s < 6; s++) {
                    int a = x + Fire.SIDES[s][0], b = z + Fire.SIDES[s][2], j = at.get(Place.key(a, y, b));
                    if (j < 0 || of[j] >= 0 || narrow[j] != narrow[from] || a >> 3 != x >> 3 || b >> 3 != z >> 3) continue;
                    of[j] = p;
                    q.add(j);
                }
            }
            size.add(q.size());
        }

        private void join() {
            parts = first.size();
            to = new int[parts];
            best = new int[parts];
            number = new int[parts];
            for (int p = 0; p < parts; p++) to[p] = p;
            Arrays.fill(number, -1);
            for (var b : beside.long2IntEntrySet()) {
                int p = (int) (b.getLongKey() >> 32), o = (int) b.getLongKey();
                boolean throat = narrow[first.getInt(p)];
                if (size.getInt(o) <= size.getInt(p) && !(size.getInt(o) == size.getInt(p) && o < p) || narrow[first.getInt(o)] || throat && size.getInt(p) > THROAT || !throat && size.getInt(o) < SMALL) continue;
                int worth = throat ? size.getInt(o) : b.getIntValue();
                if (worth <= best[p]) continue;
                best[p] = worth;
                to[p] = o;
            }
        }

        private void link(int i) {
            long c = cells.getLong(i);
            int x = Place.x(c), y = Place.y(c), z = Place.z(c), p = of[i];
            for (int s = 0; s < 6; s++) {
                int a = x + Fire.SIDES[s][0], b = y + Fire.SIDES[s][1], d = z + Fire.SIDES[s][2], j = at.get(Place.key(a, b, d));
                if (j >= 0) {
                    if (s != 0 && (s == 1 || of[j] > p) && of[j] != p) links.addTo(key(p, of[j], s == 1 ? 2 : narrow[i] || narrow[j] ? 1 : 0), 1);
                    continue;
                }
                Stuff t = place.at(a, b, d);
                if (t == null || t == Stuff.WATER || walls(t)) {
                    walls[p]++;
                    if (t != null && (t.fuel() || t == Stuff.GLASS)) face(h, Place.key(a, b, d), p, s == 0 ? FLOOR : s == 1 ? CEILING : WALL);
                    else {
                        h.inert[p]++;
                        if (s == 0) h.floor[p]++;
                    }
                } else {
                    long k = key(p, -1, s == 0 ? 3 : s == 1 ? 4 : 5);
                    links.addTo(k, 1);
                    outs.add(k);
                    h.mouth.add(Place.key(a, b, d));
                    h.way.add((byte) s);
                }
            }
            Stuff own = place.at(x, y, z);
            if (own != null && own.fuel()) face(h, c, p, FLOOR);
        }

        private void links() {
            Long2IntOpenHashMap link = new Long2IntOpenHashMap();
            int[] most = new int[h.n];
            Arrays.fill(h.above, -1);
            for (var l : links.long2IntEntrySet()) {
                int a = (int) (l.getLongKey() >> 34), b = (int) (l.getLongKey() >> 4 & 0x3FFFFFFF) - 1, kind = (int) (l.getLongKey() & 15), much = l.getIntValue();
                double low = h.air.low[a];
                link.put(l.getLongKey(), switch (kind) {
                    case 0, 1 -> h.air.side(a, b, kind == 0 ? much / .7 : much, low, low + 1);
                    case 2 -> h.air.floor(a, b, much, low + 1, 2 * much >= Math.min(h.size[a], h.size[b]));
                    case 3 -> h.air.floor(a, -1, much, low, false);
                    case 4 -> h.air.floor(a, -1, much, low + 1, false);
                    default -> h.air.side(a, -1, much, low, low + 1);
                });
                if (kind == 2 && much > most[a] && 2 * much >= h.size[a]) {
                    most[a] = much;
                    h.above[a] = b;
                }
            }
            for (int i = 0; i < outs.size(); i++) {
                h.lets.add(link.get(outs.getLong(i)));
                h.parts.add(links.get(outs.getLong(i)));
            }
            for (int p = 0; p < h.n; p++) if (walls[p] > 0) h.air.side(p, -1, walls[p] * SEAM, h.air.low[p], h.air.low[p] + 1);
            h.cell = new Cell[h.face.size()];
        }

        /** Each place brings the air it had; where a block stood until now the yard's comes in. */
        private void take(long c, int p) {
            Hall was = halls.put(c, h);
            if (was == null) return;
            if (!was.gone) {
                was.gone = true;
                torn.add(was);
            }
            any = true;
            int o = was.piece.get(c);
            double part = 1. / was.size[o];
            had[p]++;
            m[p] += was.air.mass[o] * part;
            e[p] += was.air.energy[o] * part;
            w[p] += was.wall[o];
            h.air.press[p] += was.air.press[o] / h.size[p];
            h.light[p] += was.light[o] * part;
            h.used[p] += was.used[o] * part;
            for (int k = 0; k < Draft.KINDS; k++) kg[k][p] += was.air.kg[k][o] * part;
            if (was.by >= 0) h.by = was.by;
            h.watts = Math.max(h.watts, was.watts);
        }

        private void taken() {
            Draft air = h.air;
            for (int p = 0; p < h.n && any; p++) {
                if (had[p] == 0) continue;
                double fresh = 1 - had[p] / (double) h.size[p];
                air.mass[p] = air.mass[p] * fresh + m[p];
                air.energy[p] = air.energy[p] * fresh + e[p];
                h.wall[p] = w[p] / had[p];
                for (int k = 0; k < Draft.KINDS; k++) air.kg[k][p] = air.kg[k][p] * fresh + kg[k][p];
            }
        }
    }

    private boolean wall(int x, int y, int z) {
        Stuff s = place.at(x, y, z);
        return s != null && walls(s);
    }

    /** Whether it has any way to the yard. */
    private boolean opens(Hall h) {
        for (int i = 0; i < h.cells.size(); i++) {
            long c = h.cells.getLong(i);
            for (int[] d : Fire.SIDES) {
                int x = Place.x(c) + d[0], y = Place.y(c) + d[1], z = Place.z(c) + d[2];
                Stuff s = h.piece.containsKey(Place.key(x, y, z)) ? null : place.at(x, y, z);
                if (s != null && !walls(s) && s != Stuff.WATER) return true;
            }
        }
        return false;
    }

    private static long key(int a, int b, int kind) {
        return (long) a << 34 | (long) (b + 1) << 4 | kind;
    }

    private static void face(Hall h, long at, int piece, byte side) {
        h.face.add(at);
        h.of.add(piece);
        h.side.add(side);
    }

    /** The air of a piece as a save has it: its first place, how many it had, and all it holds ({@link #NUMBERS}). */
    public record Air(long first, int size, double[] holds) {
        /** Whether it is air at all: a save may be broken. */
        public boolean sound() {
            if (size <= 0 || holds.length != NUMBERS) return false;
            for (double d : holds) if (!Double.isFinite(d)) return false;
            for (int k = 0; k < Draft.KINDS; k++) if (holds[k] < 0) return false;
            return holds[Draft.KINDS] > 0 && holds[Draft.KINDS + 1] > 0 && holds[Draft.KINDS + 2] >= 0;
        }

        /** The number of whose flames filled it; -1: nobody's. */
        public int by() {
            return (int) holds[NUMBERS - 1];
        }

        public Air by(int by) {
            double[] d = holds.clone();
            d[NUMBERS - 1] = by;
            return new Air(first, size, d);
        }
    }

    private static final int NUMBERS = Draft.KINDS + 4;
    /** Read from a save, until its hall is found. */
    final Long2ObjectLinkedOpenHashMap<Air> saved = new Long2ObjectLinkedOpenHashMap<>();

    List<Air> airs() {
        List<Air> l = new ArrayList<>(saved.values());
        for (Hall h : all) {
            for (int p = 0; p < h.n; p++) {
                double[] d = new double[NUMBERS];
                for (int k = 0; k < Draft.KINDS; k++) d[k] = h.air.kg[k][p];
                d[Draft.KINDS] = h.air.mass[p];
                d[Draft.KINDS + 1] = h.air.energy[p];
                d[Draft.KINDS + 2] = h.wall[p];
                d[Draft.KINDS + 3] = h.by;
                l.add(new Air(h.first[p], h.size[p], d));
            }
        }
        return l;
    }

    /** What a save had of the pieces that are found again by their first place. */
    private void wakes(Hall h) {
        for (long at : saved.keySet().toLongArray()) {
            if (!h.piece.containsKey(at)) continue;
            Air a = saved.remove(at);
            int p = h.piece.get(a.first);
            double k = h.size[p] / (double) a.size;
            for (int j = 0; j < Draft.KINDS; j++) h.air.kg[j][p] = a.holds[j] * k;
            h.air.mass[p] = a.holds[Draft.KINDS] * k;
            h.air.energy[p] = a.holds[Draft.KINDS + 1] * k;
            h.wall[p] = a.holds[Draft.KINDS + 2];
            h.by = (int) a.holds[Draft.KINDS + 3];
        }
    }

    // ---- what of it is asked from outside

    void tell() {
        Long2ObjectOpenHashMap<List<Smoke>> now = new Long2ObjectOpenHashMap<>();
        for (Hall h : all) {
            double[] soot = new double[h.n];
            boolean any = false;
            for (int p = 0; p < h.n; p++) {
                soot[p] = h.air.kg[Draft.SOOT][p] / h.size[p];
                any |= soot[p] > SEEN;
            }
            if (!any) continue;
            Smoke s = new Smoke(h.x0, h.y0, h.z0, h.x1, h.y1, h.z1, h.piece, soot);
            for (int x = h.x0 >> 4; x <= h.x1 >> 4; x++) for (int z = h.z0 >> 4; z <= h.z1 >> 4; z++) now.computeIfAbsent(Place.key(x, 0, z), k -> new ArrayList<>(2)).add(s);
        }
        smoke = now;
    }

    /** kg of soot in a m³ from which air is smoke to whoever breathes it: one sees some 5 m through it (7600 m²/kg). */
    static final double THICK = 8e-5;
    /** And from which it is seen at all: some 20 m through it. */
    private static final double SEEN = THICK / 4;
    /** What is told of smoke just so thick, and at most: past .15 it chokes ({@code Harm}). */
    private static final double CHOKES = .16, MOST_TOLD = 1.2;

    /** How thick the smoke is a head at this point is in, about 1 in a room on fire; 0: the air is good. Between the middles of two pieces it is between theirs, so its edge hangs at a height and not at a block. */
    double smoke(double x, double y, double z) {
        int bx = (int) Math.floor(x), by = (int) Math.floor(y), bz = (int) Math.floor(z);
        List<Smoke> near = smoke.get(Place.key(bx >> 4, 0, bz >> 4));
        for (int i = 0; near != null && i < near.size(); i++) {
            Smoke s = near.get(i);
            int p = s.piece.get(Place.key(bx, by, bz));
            if (p < 0) continue;
            double up = y - by - .5;
            int o = s.piece.get(Place.key(bx, by + (up > 0 ? 1 : -1), bz));
            double k = o < 0 ? 0 : Math.abs(up), soot = s.soot[p] * (1 - k) + (o < 0 ? 0 : s.soot[o] * k);
            return soot > SEEN ? Math.min(MOST_TOLD, soot / THICK * CHOKES) : 0;
        }
        return 0;
    }
}
