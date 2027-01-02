package clara;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import ua.zentix.laws.v1.Cause;
import ua.zentix.laws.v1.Deed;
import ua.zentix.laws.v1.Gift;
import ua.zentix.laws.v1.Laws;
import ua.zentix.laws.v1.News;
import ua.zentix.laws.v1.Place;
import ua.zentix.laws.v1.Reading;
import ua.zentix.laws.v1.Rule;

/**
 * Years painted on a build. What time does to the face of a block (moss, wear, ivy) is this mod's.
 * What gives way when wood has rotted, how it falls and how it lies is the laws': the mod only makes the wood weaker.
 */
public final class OldHandsMod {
    /** What is needed of Minecraft. */
    public interface OldHandsGame {
        /** STAIR and DOOR: walked on; GUTTER: water leaks under it; SOIL: things grow from it. */
        enum Shape { AIR, FULL, STAIR, DOOR, GUTTER, SOIL, WINDOW }
        enum Look { MOSS, STREAK, CRACK, WEATHERED_WOOD, SAG, WORN, LIFTED, IVY, SAPLING, TREE }
        Shape shape(String world, int x, int y, int z);
        boolean openSky(String world, int x, int y, int z);
        /** Gives the block its worn look; stage 1 to 3. For a block the game has no worn one of, the substance says which to take. */
        void look(String world, int x, int y, int z, Look look, int stage, String substance);
        /** The whole block with all that is in it (chests), to be given back by restore. */
        Object snapshot(String world, int x, int y, int z);
        void restore(String world, int x, int y, int z, Object snapshot);
        void show(UUID player, String text);
    }

    private record Cell(int x, int y, int z) {
        Cell to(int dx, int dy, int dz) { return new Cell(x + dx, y + dy, z + dz); }
    }

    private static final String MOD = "oldhands";
    private static final int YEARS_A_TICK = 1;      // five hundred years in 25 s: slow enough to stop at a year
    private static final int STEP = 5;              // years between two looks
    private static final double ROTS_WET = 60, ROTS_DRY = 220; // years until wood has a third of its strength (oak outdoors lasts 50 to 80, under a roof some hundreds)
    private static final int QUIET = 30;            // ticks without news until the next years pass: a fall is to be seen
    private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    private final Laws laws;
    private final Map<UUID, Job> jobs = new ConcurrentHashMap<>();   // by player
    private final Map<UUID, Job> byCause = new ConcurrentHashMap<>();
    private final OldHandsGame game;

    private static final class Part {
        String substance = "";
        boolean wood;
        double wet, walked, green;
        Deed rot;
        int shown;
    }

    private static final class Job {
        UUID player;
        String world;
        Cause cause;
        double years, wanted;
        int looked, sinceNews = QUIET, undoing = -1;
        final Map<Cell, Part> parts = new HashMap<>();
        final Set<Cell> fresh = new HashSet<>();
        final List<Cell[]> cared = new ArrayList<>();
        final Map<Cell, Object> before = new ConcurrentHashMap<>();
        final Set<Cell> grown = new HashSet<>();
        final Set<String> substances = ConcurrentHashMap.newKeySet();
        boolean replay;
    }

    public OldHandsMod(Laws laws, OldHandsGame game) {
        this.laws = laws;
        this.game = game;
        for (Deed d : laws.deeds(MOD)) d.end(); // a brush stroke does not outlive the session
        laws.guard(this::keeps, "broken", "laid", "turned");
        for (String what : List.of("broken", "laid")) laws.told(what, n -> { Job j = byCause.get(n.cause().id()); if (j != null) j.sinceNews = 0; });
    }

    private Job job(UUID player, String world) {
        return jobs.computeIfAbsent(player, p -> {
            Job j = new Job();
            j.player = p;
            j.world = world;
            j.cause = Cause.of(MOD, UUID.randomUUID(), p).spares("creatures").spares("fire");
            byCause.put(j.cause.id(), j);
            return j;
        });
    }

    /** The brush: a ball of blocks. */
    public void paint(UUID player, String world, int x, int y, int z, int radius) {
        Job j = job(player, world);
        if (j.undoing >= 0) return;
        for (int dx = -radius; dx <= radius; dx++) for (int dy = -radius; dy <= radius; dy++) for (int dz = -radius; dz <= radius; dz++) {
            Cell c = new Cell(x + dx, y + dy, z + dz);
            if (dx * dx + dy * dy + dz * dz > radius * radius + radius || j.parts.containsKey(c)) continue;
            OldHandsGame.Shape shape = game.shape(j.world, c.x, c.y, c.z);
            if (shape == OldHandsGame.Shape.AIR || cared(j, c)) continue;
            j.parts.put(c, new Part());
            j.fresh.add(c);
        }
    }

    /** One to five hundred years. Turned back, the build is brought back and ages again up to there. */
    public void dial(UUID player, int years) {
        Job j = jobs.get(player);
        if (j == null) return;
        j.wanted = Math.max(1, Math.min(500, years));
        if (j.wanted < j.years) { j.replay = true; j.undoing = 0; }
    }

    public void stop(UUID player) {
        Job j = jobs.get(player);
        if (j != null) j.wanted = j.years;
    }

    /** A box somebody lives in. */
    public void care(UUID player, String world, int x1, int y1, int z1, int x2, int y2, int z2) {
        Job j = job(player, world);
        j.cared.add(new Cell[] {new Cell(Math.min(x1, x2), Math.min(y1, y2), Math.min(z1, z2)), new Cell(Math.max(x1, x2), Math.max(y1, y2), Math.max(z1, z2))});
        j.parts.entrySet().removeIf(e -> {
            if (!cared(j, e.getKey())) return false;
            if (e.getValue().rot != null) e.getValue().rot.end();
            return true;
        });
        j.fresh.removeIf(c -> cared(j, c));
    }

    public void undo(UUID player) {
        Job j = jobs.get(player);
        if (j != null) { j.undoing = 0; j.replay = false; }
    }

    /** It stays as it is; what still stands has its strength back. */
    public void accept(UUID player) {
        Job j = jobs.remove(player);
        if (j == null) return;
        endRot(j);
        byCause.remove(j.cause.id());
    }

    private static void endRot(Job j) {
        for (Part p : j.parts.values()) if (p.rot != null) { p.rot.end(); p.rot = null; }
    }

    private static boolean cared(Job j, Cell c) {
        for (Cell[] b : j.cared) if (c.x >= b[0].x && c.x <= b[1].x && c.y >= b[0].y && c.y <= b[1].y && c.z >= b[0].z && c.z <= b[1].z) return true;
        return false;
    }

    /** Asked before each change: a cared place stays, and of any other the picture from before is kept for the undo. */
    private boolean keeps(News n) {
        Job j = byCause.get(n.cause().id());
        if (j == null || n.at().frame() != null) return false;
        Cell c = new Cell((int) Math.floor(n.at().x()), (int) Math.floor(n.at().y()), (int) Math.floor(n.at().z()));
        if (j.undoing >= 0 || cared(j, c)) return true;
        keep(j, c);
        return false;
    }

    private void keep(Job j, Cell c) { j.before.computeIfAbsent(c, k -> game.snapshot(j.world, k.x, k.y, k.z)); }

    private static Place at(Job j, Cell c) { return Place.of(j.world, null, c.x + 0.5, c.y + 0.5, c.z + 0.5); }

    public void tick() {
        for (Job j : jobs.values()) {
            j.sinceNews++;
            if (j.undoing >= 0) { back(j); continue; }
            if (!j.fresh.isEmpty()) survey(j);
            if (j.years >= j.wanted || j.sinceNews < QUIET) continue;
            j.years = Math.min(j.wanted, j.years + YEARS_A_TICK);
            if ((int) j.years / STEP == j.looked && j.years < j.wanted) continue;
            j.looked = (int) j.years / STEP;
            for (Cell c : new ArrayList<>(j.parts.keySet())) age(j, c, j.parts.get(c));
            game.show(j.player, (int) j.years + " years");
        }
    }

    /** Once for each new block: what it is made of, and how much water, feet and roots come to it. */
    private void survey(Job j) {
        for (Cell c : List.copyOf(j.fresh)) {
            Reading r = laws.read(at(j, c));
            if (!r.known()) continue; // later
            j.fresh.remove(c);
            Part p = j.parts.get(c);
            p.substance = r.text("matter"); // also for blocks of a mod that this one has never heard of
            j.substances.add(p.substance);
            p.wood = p.substance.matches(".*(wood|oak|birch|spruce|plank|timber|jungle|acacia|cherry|mangrove).*");
            p.wet = wet(j, c);
            p.walked = walked(j, c);
        }
        roots(j);
    }

    /** Rain falls past a side that sees the sky, and much more runs down below a gutter; under a roof it is dry. */
    private double wet(Job j, Cell c) {
        double wet = game.openSky(j.world, c.x, c.y + 1, c.z) ? 1 : 0;
        for (int[] s : SIDES) {
            if (game.openSky(j.world, c.x + s[0], c.y, c.z + s[1])) wet = Math.max(wet, 0.6);
            for (int up = 1; up <= 8; up++) {
                OldHandsGame.Shape over = game.shape(j.world, c.x + s[0], c.y + up, c.z + s[1]);
                if (over == OldHandsGame.Shape.GUTTER) wet = Math.max(wet, 2 - up * 0.1);
                if (over != OldHandsGame.Shape.AIR) break;
            }
        }
        return wet;
    }

    /** A threshold is trodden by all; of a flight of steps the middle. */
    private double walked(Job j, Cell c) {
        if (game.shape(j.world, c.x, c.y + 1, c.z) == OldHandsGame.Shape.DOOR) return 1;
        if (game.shape(j.world, c.x, c.y, c.z) != OldHandsGame.Shape.STAIR) return 0;
        double best = 0;
        for (int axis = 0; axis < 2; axis++) {
            int dx = axis == 0 ? 1 : 0, dz = 1 - dx, a = 0, b = 0;
            while (a < 16 && game.shape(j.world, c.x + dx * (a + 1), c.y, c.z + dz * (a + 1)) == OldHandsGame.Shape.STAIR) a++;
            while (b < 16 && game.shape(j.world, c.x - dx * (b + 1), c.y, c.z - dz * (b + 1)) == OldHandsGame.Shape.STAIR) b++;
            if (a + b > 0) best = Math.max(best, 1 - Math.abs(a - b) / (a + b + 1.0));
        }
        return best == 0 ? 1 : best;
    }

    /** How near green things are, over the blocks themselves: 1 beside soil, a tenth less with each block. */
    private void roots(Job j) {
        ArrayDeque<Cell> next = new ArrayDeque<>();
        for (Map.Entry<Cell, Part> e : j.parts.entrySet()) {
            Cell c = e.getKey();
            e.getValue().green = 0;
            boolean soil = game.shape(j.world, c.x, c.y, c.z) == OldHandsGame.Shape.SOIL || game.shape(j.world, c.x, c.y - 1, c.z) == OldHandsGame.Shape.SOIL;
            for (int[] s : SIDES) soil |= game.shape(j.world, c.x + s[0], c.y - 1, c.z + s[1]) == OldHandsGame.Shape.SOIL;
            if (soil) { e.getValue().green = 1; next.add(c); }
        }
        while (!next.isEmpty()) {
            Cell c = next.poll();
            double g = j.parts.get(c).green - 0.1;
            if (g <= 0) continue;
            for (int[] d : new int[][] {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}}) {
                Cell n = c.to(d[0], d[1], d[2]);
                Part p = j.parts.get(n);
                if (p != null && p.green < g) { p.green = g; next.add(n); }
            }
        }
    }

    /** 0 to 1, always the same for a block: so the dial gives the same ruin each time. */
    private static double luck(Cell c, int salt) {
        long h = c.x * 73856093L ^ c.y * 19349663L ^ c.z * 83492791L ^ salt * 2654435761L;
        h = (h ^ h >>> 31) * 0xbf58476d1ce4e5b9L;
        return (h >>> 40) / (double) (1 << 24);
    }

    private void age(Job j, Cell c, Part p) {
        OldHandsGame.Shape shape = game.shape(j.world, c.x, c.y, c.z);
        if (shape == OldHandsGame.Shape.AIR || p.substance.isEmpty()) return;
        double t = j.years;
        if (p.wood) {
            double strength = Math.max(0.01, Math.exp(-t / (p.wet > 0.3 ? ROTS_WET : ROTS_DRY) * (0.7 + 0.6 * luck(c, 1))));
            Rule rule = Rule.at(at(j, c), 0, j.cause).times("bears", strength);
            if (p.rot == null) p.rot = laws.hold(rule); else p.rot.change(rule);
            // It bends before it gives: shown from half of its strength on, and only where it is loaded at all.
            if (strength < 0.5 && laws.read(at(j, c)).get("load") > 0.3) look(j, c, p, OldHandsGame.Look.SAG, 1, 1);
            else if (t > 20 + 40 * luck(c, 2)) look(j, c, p, OldHandsGame.Look.WEATHERED_WOOD, strength < 0.6 ? 2 : 1, 2);
        } else if (p.wet > 0) {
            double soaked = t * p.wet * (0.5 + luck(c, 3));
            if (soaked > 40) look(j, c, p, p.wet > 1 && soaked < 100 ? OldHandsGame.Look.STREAK : OldHandsGame.Look.MOSS, (int) Math.min(3, 1 + soaked / 150), 3);
            if (soaked > 250 && luck(c, 4) < 0.3) look(j, c, p, OldHandsGame.Look.CRACK, 1, 4); // frost
        }
        if (p.walked * t > 60) look(j, c, p, OldHandsGame.Look.WORN, (int) Math.min(3, p.walked * t / 120 + 1), 5); // stone steps lose some mm in 10 years under many feet
        if (p.green > 0) green(j, c, p, shape, t);
    }

    private void green(Job j, Cell c, Part p, OldHandsGame.Shape shape, double t) {
        boolean sky = game.openSky(j.world, c.x, c.y + 1, c.z);
        if (sky && p.green > 0.6 && shape == OldHandsGame.Shape.FULL && t > 60 + 200 * luck(c, 6)) look(j, c, p, OldHandsGame.Look.LIFTED, 1, 6);
        if (sky && shape == OldHandsGame.Shape.SOIL && luck(c, 7) < 0.04 && t > 30) {
            Cell up = c.to(0, 1, 0);
            if (t > 80 || j.grown.add(up)) plant(j, up, t > 80 ? OldHandsGame.Look.TREE : OldHandsGame.Look.SAPLING);
        }
        // Ivy climbs 1 block in 8 years (est.) from the soil on, where the side sees light, and in by the windows.
        if (t < (1 - p.green) * 80 + 20 + 60 * luck(c, 8)) return;
        for (int[] s : SIDES) {
            Cell n = c.to(s[0], 0, s[1]);
            OldHandsGame.Shape there = game.shape(j.world, n.x, n.y, n.z);
            boolean light = game.openSky(j.world, n.x, n.y, n.z) || there == OldHandsGame.Shape.WINDOW;
            if (light && (there == OldHandsGame.Shape.AIR || there == OldHandsGame.Shape.WINDOW) && j.grown.add(n)) plant(j, n, OldHandsGame.Look.IVY);
        }
    }

    private void plant(Job j, Cell c, OldHandsGame.Look what) {
        if (cared(j, c) || what == OldHandsGame.Look.TREE && !j.grown.add(c.to(0, 1, 0))) return;
        // A tree is more than one block: what it may cover is kept before.
        if (what == OldHandsGame.Look.TREE) for (int x = -3; x <= 3; x++) for (int y = 0; y <= 8; y++) for (int z = -3; z <= 3; z++) {
            if (cared(j, c.to(x, y, z))) return;
            keep(j, c.to(x, y, z));
        }
        keep(j, c);
        game.look(j.world, c.x, c.y, c.z, what, 1, "");
        boolean tree = what == OldHandsGame.Look.TREE;
        laws.touched(at(j, tree ? c.to(-3, 0, -3) : c), at(j, tree ? c.to(3, 8, 3) : c), j.cause);
    }

    private void look(Job j, Cell c, Part p, OldHandsGame.Look look, int stage, int bit) {
        int mark = 1 << (bit * 4 + stage);
        if ((p.shown & mark) != 0) return;
        p.shown |= mark;
        keep(j, c);
        game.look(j.world, c.x, c.y, c.z, look, stage, p.substance);
        laws.touched(at(j, c), at(j, c), j.cause);
    }

    /** First the wood gets its strength back, two ticks later all stands again, and for 10 s the guard lets nothing of ours change. */
    private void back(Job j) {
        int t = j.undoing++;
        if (t == 0) endRot(j);
        if (t == 2 && !j.before.isEmpty()) {
            int[] lo = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE}, hi = {Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
            for (Map.Entry<Cell, Object> e : j.before.entrySet()) {
                Cell c = e.getKey();
                int[] v = {c.x, c.y, c.z};
                for (int k = 0; k < 3; k++) { lo[k] = Math.min(lo[k], v[k]); hi[k] = Math.max(hi[k], v[k]); }
                game.restore(j.world, c.x, c.y, c.z, e.getValue());
            }
            laws.touched(at(j, new Cell(lo[0], lo[1], lo[2])), at(j, new Cell(hi[0], hi[1], hi[2])), j.cause);
            double r = Math.max(hi[0] - lo[0], Math.max(hi[1] - lo[1], hi[2] - lo[2])) * 0.87 + 2; // half of the box's diagonal
            Place middle = Place.of(j.world, null, (lo[0] + hi[0] + 1) / 2.0, (lo[1] + hi[1] + 1) / 2.0, (lo[2] + hi[2] + 1) / 2.0);
            for (String s : j.substances) if (!s.isEmpty()) laws.give(Gift.at(middle, r, j.cause).put(s, -1e7), 0); // rubble and dust that lies loose; more than there can be
        }
        if (t < 200) return;
        j.undoing = -1;
        if (!j.replay) {
            jobs.remove(j.player);
            byCause.remove(j.cause.id());
            return;
        }
        j.replay = false;
        j.years = j.looked = 0;
        j.before.clear();
        j.grown.clear();
        for (Part p : j.parts.values()) p.shown = 0;
    }
}
