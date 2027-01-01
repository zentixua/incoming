package edith;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import ua.zentix.laws.v1.Cause;
import ua.zentix.laws.v1.Deed;
import ua.zentix.laws.v1.Gift;
import ua.zentix.laws.v1.Laws;
import ua.zentix.laws.v1.News;
import ua.zentix.laws.v1.Place;

/** 17. Herds. What they want, remember and fear is all ours; the library is asked for the wind, the fence and the river's pull. */
public final class TheHerdMod {

    public record Beast(UUID id, boolean calf, boolean lame, UUID mother) {}

    public interface TheHerdGame {
        String world();
        boolean loaded(double x, double z);
        /** The day of the year, 0 to 1, 0 in midwinter. */
        double yearDay();
        /** Null: dead or not in memory. */
        double[] position(UUID body);
        List<UUID> players();
        /** m/s over the ground. */
        double speed(UUID player);
        void walk(UUID beast, double x, double z, double metresPerSecond);
        void graze(UUID beast);
        /** Raises its head and looks there. */
        void stare(UUID beast, double x, double z);
        /** 0: no water. */
        double depth(double x, double z);
        /** m/s of the river there, x and z. */
        double[] current(double x, double z);
        /** The middle of the block that bars a beast's way from one point to the next, null: open. */
        double[] barrier(double x, double z, double toX, double toZ);
        /** True: a fence, gate or hedge, something a beast dares to lean on. */
        boolean looksWeak(double[] block);
        /** Grass to trodden grass to bare path; null: nothing changed, else the block's middle. */
        double[] tread(int x, int z, int stage);
        /** In mud to the belly, or shut in by ice. */
        boolean stuck(UUID beast);
        void wolves(UUID herd, double x, double z, double metresPerSecond);
        void bite(UUID beast);
        void ravens(double x, double z, double seconds);
        void playedWith(UUID beast, UUID friend, boolean trusts);
    }

    private static final String MOD = "herd";
    private static final double GRAZE = 0.3, TRAVEL = 1.4, RUN = 11; // m/s of a bison
    /** m: seen when it walks; creeping half. */
    private static final double SEES = 24, SMELLS = 60, FLEES = 12;
    /** Steps on one block until the grass is thin, then gone. A herd of 20 in one file, twice a year: thin in the first year, bare in the third. */
    private static final int THIN = 30, BARE = 100;
    /** N a beast of 900 kg leans with: about a third of its weight. */
    private static final double LEAN = 3000;

    private enum Mood { GRAZE, TRAVEL, ALERT, FLEE, FORD, WALL }

    private final Laws laws;
    private final TheHerdGame game;
    private final List<Herd> herds = new ArrayList<>();
    private final Map<Long, Integer> steps = new HashMap<>();
    /** What is trodden but was not in memory: changed when it is. */
    private final Map<Long, Integer> owedTracks = new HashMap<>();
    private final Map<UUID, UUID> trusts = new HashMap<>();
    private final Map<UUID, Long> lastStuck = new HashMap<>();
    private final Queue<News> heard = new ConcurrentLinkedQueue<>();
    private long now;

    public TheHerdMod(Laws laws, TheHerdGame game) {
        this.laws = laws;
        this.game = game;
        for (Deed old : laws.deeds(MOD)) old.end();
        laws.hear("broken", heard::add);
        laws.hear("turned", heard::add);
    }

    /** A herd with its two pastures, x and z. */
    public UUID settle(List<Beast> beasts, double[] summer, double[] winter) {
        Herd h = new Herd(beasts, summer, winter);
        herds.add(h);
        return h.id;
    }

    /** A player pulled a beast out of the mud by a rope or a spade. */
    public void freed(UUID player, UUID beast) {
        trusts.put(beast, player);
        game.playedWith(beast, player, true);
    }

    /** Held: a player has a calf by the neck in the water. */
    public void hold(UUID player, UUID calf) {
        for (Herd h : herds) h.held.put(calf, now + 10);
    }

    public void tick() {
        now++;
        for (News n; (n = heard.poll()) != null; ) ice(n);
        for (Herd h : herds) h.tick();
        if (now % 100 == 0) {
            owedTracks.entrySet().removeIf(t -> game.loaded(x(t.getKey()), z(t.getKey())) && wear(t.getKey(), t.getValue()));
        }
        herds.removeIf(h -> h.beasts.isEmpty());
    }

    /** Ice broken or melted beside a stuck beast, by whatever means: the cause says whose doing it was. */
    private void ice(News n) {
        if (n.cause().player() == null || n.at().frame() != null || !n.text("was").contains("ice")) return;
        for (Herd h : herds) {
            for (Beast b : h.beasts) {
                if (!lastStuck.containsKey(b.id)) continue;
                double[] p = game.position(b.id);
                if (p != null && Math.hypot(p[0] - n.at().x(), p[2] - n.at().z()) < 3 && !game.stuck(b.id)) freed(n.cause().player(), b.id);
            }
        }
    }

    private void step(double x, double z) {
        long block = key((int) Math.floor(x), (int) Math.floor(z));
        int n = steps.merge(block, 1, Integer::sum);
        int stage = n == THIN ? 1 : n == BARE ? 2 : 0;
        if (stage > 0 && !(game.loaded(x, z) && wear(block, stage))) owedTracks.put(block, stage);
    }

    private boolean wear(long block, int stage) {
        double[] m = game.tread((int) x(block), (int) z(block), stage);
        if (m != null) {
            Place at = Place.of(game.world(), null, m[0], m[1], m[2]);
            laws.touched(at, at, Cause.of(MOD, new UUID(0x4845524454524bL, block), null));
        }
        return true;
    }

    private static long key(int x, int z) {
        return (long) x << 32 | z & 0xffffffffL;
    }

    private static double x(long key) {
        return (int) (key >> 32);
    }

    private static double z(long key) {
        return (int) key;
    }

    private final class Herd {
        final UUID id = UUID.randomUUID();
        final List<Beast> beasts;
        final double[] summer, winter;
        final Map<UUID, Long> held = new HashMap<>();
        final Map<UUID, Deed> pulled = new HashMap<>();
        final Map<UUID, double[]> lastStep = new HashMap<>();
        Mood mood = Mood.GRAZE;
        double x, z; // where the herd as a whole is, also when nobody looks
        double fromX, fromZ;
        long since;
        double[] ford, across;
        int crossing;
        double[] wallAt, wallWay;
        double weakest;
        double[] weakBlock;
        Deed lean;
        double wolfX, wolfZ;
        long hunt;

        Herd(List<Beast> beasts, double[] summer, double[] winter) {
            this.beasts = new ArrayList<>(beasts);
            this.summer = summer.clone();
            this.winter = winter.clone();
            x = summer[0];
            z = summer[1];
            wolfX = x + 60;
            wolfZ = z;
            hunt = now + 24000;
        }

        double[] goal() {
            double d = game.yearDay();
            return d > 0.25 && d < 0.75 ? summer : winter;
        }

        void tick() {
            if (!game.loaded(x, z)) {
                // Nobody looks: the herd walks on as one point and its steps are counted all the same.
                double[] g = goal();
                double far = Math.hypot(g[0] - x, g[1] - z);
                if (far > 20) {
                    double before = Math.floor(x) + Math.floor(z);
                    x += (g[0] - x) / far * TRAVEL / 20;
                    z += (g[1] - z) / far * TRAVEL / 20;
                    if (Math.floor(x) + Math.floor(z) != before) for (int i = 0; i < beasts.size(); i++) step(x + i % 3 - 1, z);
                }
                letGo();
                return;
            }
            middle();
            if (beasts.isEmpty()) {
                letGo();
                return;
            }
            for (Beast b : beasts) footprints(b);
            river();
            if (mood != Mood.FLEE && now % 5 == 0) watch();
            switch (mood) {
                case GRAZE -> graze();
                case TRAVEL -> travel();
                case ALERT -> {
                    if (now - since > 120) mood = Mood.GRAZE;
                }
                case FLEE -> flee();
                case FORD -> cross();
                case WALL -> wall();
            }
            if (mood != Mood.WALL && lean != null) { // frightened away from it
                lean.end();
                lean = null;
            }
            wolves();
        }

        void middle() {
            double sx = 0, sz = 0;
            int n = 0;
            for (Iterator<Beast> it = beasts.iterator(); it.hasNext(); ) {
                Beast b = it.next();
                double[] p = game.position(b.id);
                if (p == null) {
                    it.remove();
                    Deed d = pulled.remove(b.id);
                    if (d != null) d.end();
                    continue;
                }
                if (game.stuck(b.id)) lastStuck.put(b.id, now);
                else if (now - lastStuck.getOrDefault(b.id, now) > 200) lastStuck.remove(b.id); // ten seconds to hear who did it
                sx += p[0];
                sz += p[2];
                n++;
            }
            if (n > 0) {
                x = sx / n;
                z = sz / n;
            }
        }

        void footprints(Beast b) {
            double[] p = game.position(b.id), l = lastStep.get(b.id);
            if (l == null || Math.hypot(p[0] - l[0], p[2] - l[2]) > 1) {
                lastStep.put(b.id, p);
                if (l != null) step(p[0], p[2]);
            }
        }

        // ---- senses ----

        void watch() {
            for (UUID player : game.players()) {
                double[] p = game.position(player);
                if (p == null) continue;
                Beast nearest = null;
                double far = 1e9;
                boolean friendOnly = true;
                for (Beast b : beasts) {
                    double[] q = game.position(b.id);
                    double d = Math.hypot(p[0] - q[0], p[2] - q[2]);
                    if (!player.equals(trusts.get(b.id)) && d < far) {
                        nearest = b;
                        far = d;
                        friendOnly = false;
                    }
                }
                if (friendOnly) continue;
                double[] q = game.position(nearest.id);
                // The wind at the beast's nose, as the library has it: m/s from the player towards it.
                double[] w = laws.read(Place.of(game.world(), null, q[0], q[1] + 1.5, q[2])).way("wind");
                double to = Double.isNaN(w[0]) ? 0 : ((q[0] - p[0]) * w[0] + (q[2] - p[2]) * w[2]) / Math.max(far, 0.1);
                double walks = game.speed(player);
                double seen = walks > 3 ? SEES * 1.5 : walks > 1.5 ? SEES : FLEES;
                double smelt = to > 0.5 ? Math.min(SMELLS, 20 + 10 * to) : 0;
                double notice = Math.max(seen, smelt);
                if (far > notice) continue;
                if (far < FLEES * 0.8 || mood == Mood.ALERT && now - since > 30 && far < notice * 0.7 && walks > 0.5) {
                    mood = Mood.FLEE;
                    since = now;
                    fromX = p[0];
                    fromZ = p[2];
                    return;
                }
                if (mood == Mood.GRAZE || mood == Mood.TRAVEL) {
                    mood = Mood.ALERT;
                    since = now;
                }
                if (mood == Mood.ALERT) {
                    // First the one that noticed, the rest half a second later.
                    for (Beast b : beasts) if (b == nearest || now - since > 10) game.stare(b.id, p[0], p[2]);
                }
                return;
            }
        }

        // ---- moods ----

        void graze() {
            double[] g = goal();
            if (Math.hypot(g[0] - x, g[1] - z) > 40) {
                mood = Mood.TRAVEL;
                return;
            }
            for (Beast b : beasts) {
                if ((now + (b.id.hashCode() & 255)) % 256 != 0) continue;
                double a = (now * 31 + b.id.hashCode()) % 628 / 100.0;
                double[] p = game.position(b.id);
                UUID friend = trusts.get(b.id);
                double[] f = friend == null ? null : game.position(friend);
                if (f != null && Math.hypot(f[0] - p[0], f[2] - p[2]) < 15) game.walk(b.id, f[0] + 2, f[2], TRAVEL); // walks beside its friend
                else if (Math.hypot(p[0] - x, p[2] - z) > 15) game.walk(b.id, x, z, TRAVEL);
                else {
                    game.walk(b.id, p[0] + 3 * Math.cos(a), p[2] + 3 * Math.sin(a), GRAZE);
                    game.graze(b.id);
                }
            }
        }

        void travel() {
            double[] g = goal();
            double far = Math.hypot(g[0] - x, g[1] - z);
            if (far < 20) {
                mood = Mood.GRAZE;
                return;
            }
            if (now % 20 != 0) return;
            double wx = (g[0] - x) / far, wz = (g[1] - z) / far;
            double[] lead = game.position(beasts.get(0).id);
            if (game.depth(lead[0] + wx * 6, lead[2] + wz * 6) > 0.3) {
                findFord(lead, wx, wz);
                return;
            }
            double[] bar = game.barrier(lead[0], lead[2], lead[0] + wx * 4, lead[2] + wz * 4);
            if (bar != null) {
                mood = Mood.WALL;
                since = now;
                wallAt = bar;
                wallWay = new double[] {wx, wz};
                weakBlock = null;
                weakest = Double.POSITIVE_INFINITY;
                return;
            }
            // In one file, each in the steps of the one before: that is what makes a track and not a meadow.
            for (int i = 0; i < beasts.size(); i++) {
                double[] before = i == 0 ? new double[] {lead[0] + wx * 8, 0, lead[2] + wz * 8} : game.position(beasts.get(i - 1).id);
                game.walk(beasts.get(i).id, before[0], before[2], beasts.get(i).lame ? TRAVEL * 0.8 : TRAVEL);
            }
        }

        void flee() {
            if (now - since > 200 && Math.hypot(x - fromX, z - fromZ) > 2 * SEES || now - since > 600) {
                mood = Mood.GRAZE;
                return;
            }
            if (now % 10 != 0) return;
            double d = Math.max(0.1, Math.hypot(x - fromX, z - fromZ));
            double wx = (x - fromX) / d, wz = (z - fromZ) / d;
            int ring = 0, grown = (int) beasts.stream().filter(b -> !b.calf).count();
            for (Beast b : beasts) {
                double a = 2 * Math.PI * ring / Math.max(1, grown), r = b.calf ? 1 : 5; // calves in the middle
                if (!b.calf) ring++;
                game.walk(b.id, x + wx * 15 + r * Math.cos(a), z + wz * 15 + r * Math.sin(a), b.lame ? RUN * 0.5 : b.calf ? RUN * 0.8 : RUN);
            }
        }

        // ---- the river ----

        void findFord(double[] lead, double wx, double wz) {
            double best = 1e9;
            for (int side = -64; side <= 64; side++) {
                double bx = lead[0] - wz * side, bz = lead[2] + wx * side, deepest = 0;
                int width = 0;
                for (int i = 2; i < 40; i++) {
                    double depth = game.depth(bx + wx * i, bz + wz * i);
                    if (depth > 0) width = i;
                    else if (width > 0) break;
                    deepest = Math.max(deepest, depth);
                }
                double cost = deepest * 40 + Math.abs(side) * 0.2;
                if (cost < best) {
                    best = cost;
                    ford = new double[] {bx, bz};
                    across = new double[] {bx + wx * (width + 4), bz + wz * (width + 4)};
                }
            }
            crossing = 0;
            mood = Mood.FORD;
            since = now;
        }

        void cross() {
            if (now % 10 != 0) return;
            boolean all = true;
            for (int i = 0; i < beasts.size(); i++) {
                Beast b = beasts.get(i);
                double[] p = game.position(b.id);
                if (Math.hypot(p[0] - across[0], p[2] - across[1]) < 4) {
                    crossing = Math.max(crossing, i + 1);
                    continue;
                }
                all = false;
                boolean in = i <= crossing || i > 0 && inWater(beasts.get(i - 1)); // one after another
                if (in) game.walk(b.id, across[0], across[1], b.calf ? 0.7 : 1);
                else game.walk(b.id, ford[0] - (across[0] - ford[0]) * 0.02 * i, ford[1] - (across[1] - ford[1]) * 0.02 * i, TRAVEL);
            }
            if (all || now - since > 2400) mood = Mood.TRAVEL;
        }

        boolean inWater(Beast b) {
            double[] p = game.position(b.id);
            return game.depth(p[0], p[2]) > 0.3;
        }

        /** The river's drag: half of 1000 kg/m3 x face x v^2. A grown one stands against 300 N on four legs; a calf of 60 kg does not. */
        void river() {
            if (now % 5 != 0) return;
            for (Beast b : beasts) {
                double[] p = game.position(b.id);
                double depth = game.depth(p[0], p[2]);
                double[] c = depth > 0.3 ? game.current(p[0], p[2]) : new double[2];
                double v = Math.hypot(c[0], c[1]);
                double[] m = b.mother == null ? null : game.position(b.mother);
                boolean helped = held.getOrDefault(b.id, 0L) > now || m != null && Math.hypot(m[0] - p[0], m[2] - p[2]) < 2;
                double legs = b.calf || b.lame ? 60 * 9.81 * 0.3 * Math.max(0, 1 - depth) : 2500; // what the feet hold, less the deeper it stands
                double pull = 0.5 * 1000 * (b.calf ? 0.5 : 1.2) * Math.min(depth, 1.2) * v * v;
                Deed old = pulled.get(b.id);
                if (helped || pull <= legs) {
                    if (old != null) old.end();
                    pulled.remove(b.id);
                    continue;
                }
                Gift drag = Gift.at(Place.of(game.world(), null, p[0], p[1] + 0.5, p[2]), 0.6, Cause.of(MOD, b.id, null))
                        .push(c[0] / v * (pull - legs), 0, c[1] / v * (pull - legs)).steady();
                if (old == null) pulled.put(b.id, laws.give(drag, 0));
                else old.change(drag);
            }
        }

        // ---- the wall ----

        void wall() {
            long t = now - since;
            if (t % 20 != 0) return;
            double ax = -wallWay[1], az = wallWay[0]; // along it
            if (t < 1200) {
                // Half go left, half go right, 1 m a second; each looks for a gap and remembers the weakest thing it passes.
                double reach = t / 20.0;
                for (int i = 0; i < beasts.size(); i++) {
                    double s = (i % 2 == 0 ? 1 : -1) * Math.max(0, reach - i / 2 * 2.0);
                    double px = wallAt[0] + ax * s - wallWay[0] * 2, pz = wallAt[2] + az * s - wallWay[1] * 2;
                    game.walk(beasts.get(i).id, px, pz, 1);
                    if (i > 1) continue;
                    double[] bar = game.barrier(px, pz, px + wallWay[0] * 4, pz + wallWay[1] * 4);
                    if (bar == null) {
                        for (Beast b : beasts) game.walk(b.id, px + wallWay[0] * 6, pz + wallWay[1] * 6, TRAVEL);
                        since = now;
                        mood = Mood.TRAVEL;
                        return;
                    }
                    if (!game.looksWeak(bar)) continue;
                    double bears = laws.read(Place.of(game.world(), null, bar[0], bar[1], bar[2])).get("bears");
                    if (bears < weakest) {
                        weakest = bears;
                        weakBlock = bar;
                    }
                }
                return;
            }
            if (weakBlock == null) { // solid all along: give up for a day's tenth and try again
                if (t > 3600) since = now;
                return;
            }
            if (lean == null) {
                int pushing = Math.min(6, beasts.size());
                for (int i = 0; i < pushing; i++) game.walk(beasts.get(i).id, weakBlock[0] - wallWay[0] * (1 + i), weakBlock[2] - wallWay[1] * (1 + i), 1);
                // All of them lean on one post for ten seconds. Whether it gives, and what comes down with it, is not ours to say.
                lean = laws.give(Gift.at(Place.of(game.world(), null, weakBlock[0], weakBlock[1], weakBlock[2]), 0, Cause.of(MOD, UUID.randomUUID(), null))
                        .push(wallWay[0] * LEAN * pushing, 0, wallWay[1] * LEAN * pushing).steady(), 0.5);
            } else if (t > 1400 || game.barrier(weakBlock[0] - wallWay[0] * 2, weakBlock[2] - wallWay[1] * 2, weakBlock[0] + wallWay[0], weakBlock[2] + wallWay[1]) == null) {
                lean.end();
                lean = null;
                mood = Mood.TRAVEL; // through, or to the next try
            }
        }

        // ---- wolves ----

        void wolves() {
            if (now % 20 != 0) return;
            Beast prey = beasts.stream().filter(b -> b.lame || b.calf)
                    .max(Comparator.comparingDouble(b -> (b.lame ? 100 : 0) + alone(b))).orElse(null);
            boolean hunting = now > hunt && prey != null;
            double[] to = hunting ? game.position(prey.id) : new double[] {x, 0, z};
            double d = Math.hypot(to[0] - wolfX, to[2] - wolfZ), pace = hunting ? 9 : 1.5;
            if (hunting || d > 50) {
                wolfX += (to[0] - wolfX) / Math.max(d, 1) * Math.min(d, pace);
                wolfZ += (to[2] - wolfZ) / Math.max(d, 1) * Math.min(d, pace);
            }
            game.wolves(id, wolfX, wolfZ, pace);
            if (hunting && d < 15 && mood != Mood.FLEE) {
                mood = Mood.FLEE;
                since = now;
                fromX = wolfX;
                fromZ = wolfZ;
            }
            if (hunting && d < 2) {
                game.bite(prey.id);
                if (game.position(prey.id) == null) {
                    game.ravens(to[0], to[2], 1200); // a whole day of the game, seen from afar
                    hunt = now + 72000;
                }
            }
        }

        double alone(Beast b) {
            double[] p = game.position(b.id);
            return Math.hypot(p[0] - x, p[2] - z);
        }

        void letGo() {
            for (Deed d : pulled.values()) d.end();
            pulled.clear();
            if (lean != null) lean.end();
            lean = null;
        }
    }
}
