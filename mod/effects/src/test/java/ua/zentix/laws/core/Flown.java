package ua.zentix.laws.core;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Doors;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.destruction.run.Collapse;
import ua.zentix.destruction.run.Piece;
import ua.zentix.laws.plain.PlainFacts;
import ua.zentix.laws.run.Answers;
import ua.zentix.laws.run.Run;

/**
 * The engine and today's flight of what it lets loose, joined as the game joins them ({@code world/LevelLaws.flies}, {@code destruction/game/Wreck}), over a made-up place and without the game: what comes loose is handed over a tick later, the flight answers
 * in the tick after, a block leaves its place when its piece is shown. One thread, so a run comes again from its seed.
 */
final class Flown {
    static final PlainFacts FACTS = new PlainFacts();
    /** As {@code Wreck.FRESH}, {@code REACH}, {@code PIECES}, {@code STEPS}. */
    private static final int FRESH = 5, REACH = 48, PIECES = 3000, STEPS = 3;
    private static final int WIDE = 192;

    final Game g;
    final Collapse run;
    private final Map<Write.Piece, Boolean> begun = new HashMap<>();
    private final Int2ObjectOpenHashMap<Loose> keys = new Int2ObjectOpenHashMap<>();
    private final List<Loose> shown = new ArrayList<>();
    private final Map<Long, Integer> leaving = new HashMap<>();
    private final int x0, z0;
    private int ticks, shotAt = -100;
    private boolean old;
    /** Ticks a part of a house has stood in the world with no way to the ground, by its lowest block: the longest. */
    int hung;
    private final Map<Long, Integer> hangs = new HashMap<>();
    /** All that was handed over, a line each: tick, place, block, m/s. */
    List<String> told;
    long nsFlight, worst;
    /** For who watches: after each tick. */
    Runnable each = () -> { };

    Flown(Scene s, long seed, int guards) {
        // the scene lies round nought
        x0 = z0 = -WIDE / 2 + 24;
        g = new Game(s, new Game.Ways(seed, guards, 0, 0, 0, 1 << 30, false), laws(), engine(seed), new Drive());
        run = new Collapse(shot(), 24, 0, 24, REACH, PIECES, seed);
        run.falls = false;
        run.guests = true;
        g.flyer = this::flies;
        g.leaves = w -> w.what() != Write.What.TAKE || !g.engine.loose(w.piece()) || begun.getOrDefault(w.piece(), false);
    }

    private static final Answers KNOWN = new Answers();

    private static Laws laws() {
        return new Run(Doors.with(FACTS), 0, Scene.HIGH, KNOWN, true);
    }

    private static Engine engine(long seed) {
        Engine e = new Engine(laws());
        e.chance = new Random(seed);
        return e;
    }

    private Cells shot() {
        int high = Scene.HIGH;
        byte[] all = new byte[WIDE * WIDE * high];
        for (int y = 0; y < high; y++) for (int z = 0; z < WIDE; z++) for (int x = 0; x < WIDE; x++) all[(y * WIDE + z) * WIDE + x] = (byte) g.code(x + x0, y, z + z0);
        return (x, y, z) -> y < 0 ? FACTS.stuff(PlainFacts.SOIL) : y >= high || x < x0 || z < z0 || x >= x0 + WIDE || z >= z0 + WIDE ? Stuff.AIR : FACTS.stuff(all[((y * WIDE + z - z0) * WIDE) + x - x0]);
    }

    /** Takes up what the flight found out, hands over what has come loose, and lets it fly a tick. */
    private void flies() {
        ticks++;
        for (Loose l : shown) begun.put(l.piece(), true);
        shown.clear();
        for (Collapse.Knock k : run.knocks) {
            int axis = k.dx() != 0 ? 0 : k.dy() != 0 ? 1 : 2, up = k.dx() + k.dy() + k.dz() > 0 ? 0 : 1;
            g.journal.hear(new Line.Give(0, Run.knock(keys.get(k.block()).deed(), At.of(k.x(), k.y(), k.z()), 2 * axis + up, k.peak(), k.push(), k.speed())));
        }
        for (Collapse.Rest r : run.rests) ends(keys.remove(r.block()), At.of(r.x(), r.y(), r.z()), false);
        for (Collapse.Crumb c : run.crumbs) ends(keys.remove(c.block()), At.of((int) Math.floor(run.x0 + c.x()), (int) Math.floor(run.y0 + c.y()), (int) Math.floor(run.z0 + c.z())), true);
        run.taken();
        again.entrySet().removeIf(e -> end(e.getKey(), e.getValue()));
        Map<Long, List<Loose>> fresh = new java.util.LinkedHashMap<>();
        for (Loose l : g.engine.loose()) if (begun.putIfAbsent(l.piece(), false) == null) fresh.computeIfAbsent(l.deed(), d -> new ArrayList<>()).add(l);
        if (old && ticks - shotAt >= FRESH) {
            old = false;
            shotAt = ticks;
            leaving.values().removeIf(t -> ticks - t > FRESH + 20);
            Set<Long> owed = new HashSet<>(leaving.keySet());
            run.refresh(shot(), (x, y, z, b) -> owed.contains(At.of(x, y, z)) || b >= 0 && g.code(x, y, z) == keysCode(b));
        }
        for (List<Loose> all : fresh.values()) {
            old = true;
            if (told != null) for (Loose l : all) told.add(String.format(java.util.Locale.ROOT, "%d %d %d %d %d %.3f %.3f %.3f", ticks, At.x(l.piece().at()), At.y(l.piece().at()), At.z(l.piece().at()), l.code(), l.vx() * 20, l.vy() * 20, l.vz() * 20));
            IntArrayList falls = new IntArrayList();
            for (Loose l : all) {
                long at = l.piece().at();
                int n = run.guest(At.x(at), At.y(at), At.z(at), FACTS.stuff(l.code()));
                keys.put(n, l);
                codes.put(n, l.code());
                shown.add(l);
                leaving.put(at, ticks);
                if (l.vx() != 0 || l.vy() != 0 || l.vz() != 0) run.fly(n, (float) l.vx() * 20, (float) l.vy() * 20, (float) l.vz() * 20);
                else falls.add(n);
            }
            if (!falls.isEmpty()) run.falls(falls.toIntArray());
        }
        long t = System.nanoTime();
        for (int i = 0; i < STEPS; i++) run.step();
        t = System.nanoTime() - t;
        nsFlight += t;
        worst = Math.max(worst, t);
    }

    private final it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap codes = new it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap();

    private int keysCode(int block) {
        return codes.get(block);
    }

    /** Ends told before their blocks were out of their places. */
    private final Map<Loose, Laws.Mail> again = new HashMap<>();

    private void ends(Loose l, long at, boolean bits) {
        if (l == null) return;
        Laws.Mail m = bits ? Run.shattered(l, at) : Run.landed(l, at);
        if (!end(l, m)) again.put(l, m);
    }

    private boolean end(Loose l, Laws.Mail m) {
        begun.put(l.piece(), true);
        if (!g.engine.flies(l.piece())) return !g.engine.loose(l.piece());
        g.journal.hear(new Line.Give(0, m));
        return true;
    }

    /** What stands or lies, and hangs: a block that lay down with nothing under it, or a part of a house with no way to the ground over faces. By its lowest block: how many. */
    Map<Long, Integer> hanging() {
        int high = Scene.HIGH;
        int[] of = new int[WIDE * WIDE * high];
        boolean[] held = new boolean[of.length], loose = new boolean[of.length];
        ArrayDeque<Integer> q = new ArrayDeque<>();
        for (int i = 0; i < of.length; i++) {
            int x = i % WIDE + x0, z = i / WIDE % WIDE + z0, y = i / WIDE / WIDE;
            of[i] = g.code(x, y, z);
            if (of[i] == 0) continue;
            loose[i] = g.engine.loose(At.of(x, y, z), of[i], g.engine.world() + 1);
            if (y == 0) {
                held[i] = true;
                q.add(i);
            }
        }
        int[] way = {1, -1, WIDE, -WIDE, WIDE * WIDE, -WIDE * WIDE};
        while (!q.isEmpty()) {
            int i = q.poll();
            for (int w : way) {
                int j = i + w;
                // rubble holds what lies right on it and nothing else
                if (j < 0 || j >= of.length || of[j] == 0 || held[j] || (loose[i] || loose[j]) && w != WIDE * WIDE) continue;
                held[j] = true;
                q.add(j);
            }
        }
        Map<Long, Integer> all = new HashMap<>();
        for (int s = 0; s < of.length; s++) if (of[s] != 0 && !held[s]) {
            int n = 0;
            held[s] = true;
            q.add(s);
            while (!q.isEmpty()) {
                int i = q.poll();
                n++;
                for (int w : way) {
                    int j = i + w;
                    if (j < 0 || j >= of.length || of[j] == 0 || held[j]) continue;
                    held[j] = true;
                    q.add(j);
                }
            }
            all.put(At.of(s % WIDE + x0, s / WIDE / WIDE, s / WIDE % WIDE + z0), n);
        }
        return all;
    }

    void tick() {
        g.tick();
        each.run();
    }

    /** Asks after this tick how long what hangs has hung. */
    void looks() {
        Map<Long, Integer> now = hanging();
        hangs.keySet().retainAll(now.keySet());
        for (long k : now.keySet()) hung = Math.max(hung, hangs.merge(k, 1, Integer::sum));
    }

    /** Of what has hung for five ticks now: what the engine says of it. */
    void plans() {
        for (var e : hangs.entrySet()) if (e.getValue() == 5 || e.getValue() == 30) {
            long at = e.getKey(), now = g.engine.world();
            StringBuilder b = new StringBuilder("  at " + now + " " + At.x(at) + " " + At.y(at) + " " + At.z(at) + " " + FACTS.name(g.code(At.x(at), At.y(at), At.z(at))) + ": of " + hanging().get(at) + ", stands for the engine " + (g.engine.stood(at) != 0) + ", loose " + g.engine.loose(at, g.code(At.x(at), At.y(at), At.z(at)), now + 1));
            for (Laws.Kept k : g.engine.kept(At.chunk(at))) k.goes((deed, a, tick) -> { if (a == at) b.append(", goes at ").append(tick); });
            b.append(", is in the air ").append(g.engine.loose().stream().anyMatch(l -> l.piece().at() == at));
            b.append(", behind ").append(g.engine.behind());
            for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
                long near = At.of(At.x(at) + dx, At.y(at) + dy, At.z(at) + dz);
                int is = g.code(At.x(near), At.y(near), At.z(near)), was = (int) (g.scene.blocks.getOrDefault(near, 0L) & 0xFFFF);
                if (near == at || is == 0 && was == 0) continue;
                b.append("\n      ").append(dx).append(' ').append(dy).append(' ').append(dz).append(' ').append(FACTS.name(was)).append(", now ").append(FACTS.name(is));
                for (Laws.Kept k : g.engine.kept(At.chunk(near))) k.goes((deed, a, tick) -> { if (a == near) b.append(", goes at ").append(tick); });
            }
            System.out.println(b);
        }
    }

    /** What the engine holds to be in the air and nobody flies any more. */
    String waits() {
        StringBuilder b = new StringBuilder("keys " + keys.size() + ", ends untold " + again.size() + ";");
        for (Loose l : g.engine.loose()) if (!keys.containsValue(l)) b.append(" ").append(FACTS.name(l.code())).append(" of tick ").append(l.piece().tick()).append(" at ").append(At.x(l.piece().at())).append(" ").append(At.y(l.piece().at())).append(" ").append(At.z(l.piece().at())).append(g.engine.flies(l.piece()) ? " out" : " not out");
        return b.toString();
    }

    boolean over() {
        return g.engine.world() > g.scene.back && g.engine.world() > g.scene.gives.stream().mapToLong(Scene.Give::tick).max().orElse(0) + 2 && g.engine.idle() && run.pieces.isEmpty();
    }

    /** Largest pieces in the air, blocks each. */
    List<Integer> sizes() {
        return sizes(run);
    }

    static List<Integer> sizes(Collapse run) {
        return run.pieces.stream().map(Piece::size).sorted((a, b) -> b - a).limit(5).toList();
    }

    String great() {
        return great(run);
    }

    /** Of the largest piece: how high its middle is, how fast it sinks, m/s, and how far it leans, degrees. */
    static String great(Collapse run) {
        Piece p = run.pieces.stream().max(java.util.Comparator.comparingInt(Piece::size)).orElse(null);
        if (p == null) return "";
        double lean = Math.toDegrees(Math.acos(Math.min(1, p.turn.transform(new org.joml.Vector3f(0, 1, 0)).y)));
        return String.format(java.util.Locale.ROOT, " at %.1f, %.1f m/s, leans %.1f", p.at.y + run.y0, p.speed.y, lean);
    }

    void free() {
        run.free();
    }
}
