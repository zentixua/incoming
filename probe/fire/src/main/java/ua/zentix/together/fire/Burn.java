package ua.zentix.together.fire;

import java.util.*;

/**
 * The law of a fire among blocks, knowing nothing of Minecraft: heat taken in, catching, fuel running down, char, embers; heat goes on by flame
 * and glow, by wind and by the hot gas under a ceiling. Nothing here is told that it burns a house or a tree. Seconds, metres; a block is a metre.
 */
public final class Burn {
    /** What stands in a place. {@code catches}: seconds of a neighbour's full heat it needs; {@code burns}: seconds its fuel lasts; {@code stays}: how often it is left as char. Game numbers, not physical: real wood chars 0.65 mm a minute. */
    public enum Stuff {
        AIR(0, 0, 0, false), BOARDS(7, 42, .42, true), THIN(7, 46, .16, false), LOG(13, 110, .97, true), LEAVES(2.2, 9, 0, false), CLOTH(3, 16, 0, true), GRASS(1.2, 5, 0, false), GLASS(0, 0, 0, true), STONE(0, 0, 0, true);
        final double catches, burns, stays; final boolean shuts;
        Stuff(double catches, double burns, double stays, boolean shuts) { this.catches = catches; this.burns = burns; this.stays = stays; this.shuts = shuts; }
        boolean fuel() { return burns > 0; }
    }
    /** The blocks round the fire; {@code null}: not known now, the fire waits there. */
    public interface Place { Stuff at(int x, int y, int z); }
    public enum Stage { WHOLE, SMOULDERS, BURNS, BURNT }
    public static final class Cell {
        public final int x, y, z; public final Stuff stuff; /** a tree or grass that grows: burns by the dampness of the place, unlike a wall */ public final boolean alive; public Stage stage = Stage.WHOLE; double heat, in; public double fuel = 1, charred, soot, wet, ember;
        Cell(int x, int y, int z, Stuff stuff, boolean alive) { this.x = x; this.y = y; this.z = z; this.stuff = stuff; this.alive = alive; }
        /** 0..1: how high its flames stand now. */
        public double flames() { return stage != Stage.BURNS ? 0 : (.25 + .75 * rise(0, .12, 1 - fuel) * rise(0, .3, fuel)) * (1 - wet); }
        /** Share of strength left; a charred log keeps some. */
        public double strength() { return stage == Stage.BURNT ? stuff == Stuff.LOG ? .4 : .22 : 1 - (stuff == Stuff.LOG ? .6 : .8) * rise(0, 1, 1 - fuel); }
    }
    /** Hot gas shut in under a roof: {@code from}: height its lower edge hangs at; {@code heat}: 1 is a flame's. */
    public record Room(double from, double top, double heat, int openings, Set<Long> air) {}
    /** Told of what is over: the block burnt through or its glass burst. */
    public interface Gone { void gone(Cell c); }

    private static final int[][] SIDES = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};
    /** glow of one burning block at a metre, as a share of a touching flame's heat; how far it is counted */
    private static final double GLOW = .045, FAR = 12; private final Map<Long, Double> far = new HashMap<>();
    private static final int CAP = 6000, OVERHEAD = 12;
    private record Reach(int x, int y, int z, double share, double far) {}
    private static final List<Reach> REACH = new ArrayList<>();
    static {
        for (int y = -1; y <= 3; y++) for (int z = -3; z <= 3; z++) for (int x = -3; x <= 3; x++) {
            double r2 = x * x + y * y + z * z; if (r2 == 0 || r2 > 10) continue;
            REACH.add(new Reach(x, y, z, .26 * (y > 0 ? 1 : y < 0 ? .32 : .8) / (r2 * Math.sqrt(r2) * .5 + .5) * (r2 > 3 ? .45 : 1), Math.sqrt(r2)));
        }
    }

    private final Place place; private final Gone gone; private final Map<Long, Cell> cells = new LinkedHashMap<>(); private final long seed;
    private List<Room> rooms = List.of(); private final Map<Long, Double> gas = new HashMap<>(); private double sinceRooms = 9;
    /** wind, m/s */
    public double windX, windZ; public boolean rain; /** how damp what grows here is: 0 a savanna, 1 a wet wood */ public double damp = .6;

    public Burn(Place place, Gone gone, long seed) { this.place = place; this.gone = gone; this.seed = seed; }

    public static long key(int x, int y, int z) { return (x & 0x3FFFFFFL) << 38 | (z & 0x3FFFFFFL) << 12 | y & 0xFFFL; }
    public Collection<Cell> cells() { return cells.values(); }
    public List<Room> rooms() { return rooms; }
    public Cell at(int x, int y, int z) { return cells.get(key(x, y, z)); }

    private Cell cell(int x, int y, int z) {
        long k = key(x, y, z); Cell c = cells.get(k); if (c != null) return c; Stuff s = place.at(x, y, z);
        if (s == null || s == Stuff.AIR) return null; cells.put(k, c = new Cell(x, y, z, s, s == Stuff.LEAVES || s == Stuff.GRASS || s == Stuff.LOG && grows(x, y, z))); return c;
    }
    /** A trunk is a log with leaves over it; a post of a house has none. */
    private boolean grows(int x, int y, int z) { for (int k = 1; k <= 14; k++) { Stuff s = place.at(x, y + k, z); if (s == Stuff.LEAVES) return true; if (s != Stuff.LOG) return false; } return false; }
    public void light(int x, int y, int z) { Cell c = cell(x, y, z); if (c != null && c.stuff.fuel() && c.stage != Stage.BURNT) { c.stage = Stage.BURNS; c.heat = 1; c.ember = 1; } }
    /** Heat from outside: a flash on this block, in seconds of a neighbour's full flame. */
    public void warm(int x, int y, int z, double much) { Cell c = cell(x, y, z); if (c != null && c.stuff.fuel()) { c.heat += much / c.stuff.catches; if (c.heat > 1) light(x, y, z); } }
    public void douse(int x, int y, int z, double water) { Cell c = cell(x, y, z); if (c != null) c.wet = Math.min(1, c.wet + water); }
    /** Another part took the block away: its fire goes with it. */
    public Cell take(int x, int y, int z) { return cells.remove(key(x, y, z)); }
    public void lay(int x, int y, int z, Cell was) {
        Cell c = new Cell(x, y, z, was.stuff, false); c.stage = was.stage; c.heat = was.heat; c.fuel = was.fuel; c.charred = was.charred; c.soot = was.soot; c.wet = was.wet; c.ember = was.ember; cells.put(key(x, y, z), c);
    }

    public void step(double dt) {
        double wind = Math.hypot(windX, windZ);
        for (Cell b : List.copyOf(cells.values())) {
            if (b.stage != Stage.BURNS) continue; double much = b.stuff == Stuff.LEAVES ? .8 : b.stuff == Stuff.GRASS ? .5 : 1;
            for (Reach r : REACH) {
                Cell o = cell(b.x + r.x, b.y + r.y, b.z + r.z); if (o == null || !o.stuff.fuel() || o.stage.ordinal() > 1) continue;
                double lean = wind < .1 ? 1 : Math.max(.03, 1 + (r.x * windX + r.z * windZ) / wind / r.far * Math.min(1.5, wind * .28)); o.in += r.share * lean * much;
            }
            for (int up = 1; up <= 3; up++) { Cell o = cell(b.x, b.y + up, b.z); if (o == null) continue; o.soot = Math.min(1, o.soot + dt * .012 * b.flames() / up); if (up == 1 && o.stuff.shuts && !open(b, 1) && sides(b) == 0) break; }
        }
        if ((sinceRooms += dt) >= 3) { rooms(sinceRooms); glow(wind); sinceRooms = 0; }
        for (Cell c : List.copyOf(cells.values())) change(c, dt);
    }
    private boolean open(Cell c, int side) { Stuff s = place.at(c.x + SIDES[side][0], c.y + SIDES[side][1], c.z + SIDES[side][2]); return s != null && !s.shuts; }
    private int sides(Cell c) { int n = 0; for (int s = 2; s < 6; s++) if (open(c, s)) n++; return n; }
    /** Which of its six sides (down, up, north, south, west, east) see air. */
    public int open(Cell c) { int m = 0; for (int s = 0; s < 6; s++) if (open(c, s)) m |= 1 << s; return m; }

    private void change(Cell c, double dt) {
        double in = c.in; c.in = 0; int open = open(c); double hot = 0;
        for (int[] s : SIDES) hot = Math.max(hot, gas.getOrDefault(key(c.x + s[0], c.y + s[1], c.z + s[2]), 0.));
        c.wet = Math.max(0, c.wet - dt * .004); if (rain && sky(c)) c.wet = Math.min(1, c.wet + dt * .05);
        if (c.stuff == Stuff.GLASS) { c.heat += dt * Math.max(0, Math.max(hot - .3, (in - .5) * .2)) * .35; if (c.heat > 1) { cells.remove(key(c.x, c.y, c.z)); gone.gone(c); } return; }
        if (!c.stuff.fuel()) return; if (open != 0) in += far.getOrDefault(key(c.x, c.y, c.z), 0.);
        switch (c.stage) {
            case WHOLE, SMOULDERS -> {
                double q = (in * (open == 0 ? .25 : 1) + (open == 0 ? 0 : Math.max(0, hot - .42) * 1.1)) * (1 - c.wet); if (c.alive) q *= c.stuff == Stuff.LOG ? 1 - .9 * damp : damp < .5 ? 3 - 4 * damp : 1.8 - 1.7 * damp;
                c.heat = Math.max(0, c.heat + dt * (q / c.stuff.catches - .012 * c.heat)); c.stage = c.heat > .45 ? Stage.SMOULDERS : Stage.WHOLE; c.charred = Math.max(c.charred, rise(.3, 1, c.heat) * .55);
                if (c.heat > 1 && open != 0) { c.stage = Stage.BURNS; c.ember = 1; }
            }
            case BURNS -> {
                c.fuel -= dt / c.stuff.burns * (1 - .8 * c.wet) * (.75 + .5 * chance(c, 1)); if (c.wet > .75) { c.stage = Stage.BURNT; c.ember = .25; return; }
                c.charred = Math.max(c.charred, .55 + .45 * rise(1, .35, c.fuel)); c.ember = 1; if (c.fuel > 0) return;
                if (chance(c, 2) < c.stuff.stays) { c.stage = Stage.BURNT; c.charred = 1; } else { cells.remove(key(c.x, c.y, c.z)); gone.gone(c); }
            }
            case BURNT -> c.ember = Math.max(0, c.ember - dt * (.007 + .004 * chance(c, 3)));
        }
    }
    private boolean covered(int x, int y, int z) { for (int k = 1; k <= OVERHEAD; k++) { Stuff s = place.at(x, y + k, z); if (s == null) return false; if (s != Stuff.AIR && s != Stuff.LEAVES) return true; } return false; }
    private boolean sky(Cell c) { return !covered(c.x, c.y, c.z); }

    /** Two layers, not a simulation of gas: a room's heat against what its walls take and its openings let out; the hot part hangs from the ceiling. */
    private void rooms(double dt) {
        Set<Long> seen = new HashSet<>(); List<Room> now = new ArrayList<>(); gas.clear();
        for (Cell b : List.copyOf(cells.values())) {
            if (b.stage != Stage.BURNS) continue;
            for (int[] s : SIDES) {
                int X = b.x + s[0], Y = b.y + s[1], Z = b.z + s[2]; if (seen.contains(key(X, Y, Z)) || place.at(X, Y, Z) != Stuff.AIR || !covered(X, Y, Z)) continue;
                ArrayDeque<int[]> todo = new ArrayDeque<>(); List<int[]> air = new ArrayList<>(); todo.add(new int[]{X, Y, Z}); seen.add(key(X, Y, Z)); int walls = 0, openings = 0, low = Y, top = Y; double fire = 0;
                while (!todo.isEmpty() && air.size() < CAP) {
                    int[] a = todo.poll(); air.add(a); low = Math.min(low, a[1]); top = Math.max(top, a[1]);
                    for (int[] d : SIDES) {
                        int x = a[0] + d[0], y = a[1] + d[1], z = a[2] + d[2]; Stuff t = place.at(x, y, z);
                        if (t == null) { openings++; continue; } if (t.shuts || t == Stuff.THIN) { walls++; Cell c = at(x, y, z); if (c != null) fire += c.flames(); continue; }
                        if (!covered(x, y, z)) { openings++; continue; } if (seen.add(key(x, y, z))) todo.add(new int[]{x, y, z});
                    }
                }
                double heat = Math.min(1.2, fire / (.1 * walls + 1.5 * openings + 1)), deep = Math.clamp(heat * 1.5, .1, .92), from = top + 1 - deep * (top + 1 - low); Set<Long> hot = new HashSet<>();
                for (int[] a : air) if (a[1] + 1 > from) {
                    gas.put(key(a[0], a[1], a[2]), heat); hot.add(key(a[0], a[1], a[2]));
                    for (int[] d : SIDES) { Cell c = cell(a[0] + d[0], a[1] + d[1], a[2] + d[2]); if (c != null) c.soot = Math.min(1, c.soot + dt * .02 * heat); }
                }
                now.add(new Room(from, top + 1, heat, openings, hot));
            }
        }
        rooms = now;
    }
    /**
     * What a big fire does over a gap: its flames glow on whatever faces them, by their heat and the square of the distance; wind lays the flames over
     * and carries them on. A block loses its warmth, so a small or far fire never lights it: there is a distance at which a neighbour is safe.
     */
    private void glow(double wind) {
        Map<Long, double[]> fires = new HashMap<>(); far.clear();
        for (Cell b : cells.values()) { double f = b.flames(); if (f <= 0 || open(b) == 0) continue; double[] s = fires.computeIfAbsent(key(b.x >> 2, b.y >> 2, b.z >> 2), k -> new double[4]); s[0] += b.x * f; s[1] += b.y * f; s[2] += b.z * f; s[3] += f; }
        for (double[] s : fires.values()) {
            double n = s[3], X = s[0] / n, Y = s[1] / n + 1, Z = s[2] / n; if (n < 3) continue; int r = (int) Math.min(FAR, Math.sqrt(GLOW * n / .004));
            for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) for (int y = -r / 2; y <= r; y++) {
                int bx = (int) Math.round(X) + x, by = (int) Math.round(Y) + y, bz = (int) Math.round(Z) + z; double dx = bx - X, dy = by - Y, dz = bz - Z, d2 = dx * dx + dy * dy + dz * dz; if (d2 < 9 || d2 > r * r) continue;
                Stuff t = place.at(bx, by, bz); if (t == null || !t.fuel()) continue; double lean = wind < .1 ? 1 : Math.max(.2, 1 + (dx * windX + dz * windZ) / wind / Math.sqrt(d2) * Math.min(2.5, wind * .3));
                // only a face turned to it takes the glow
                int sx = Math.abs(dx) >= Math.max(Math.abs(dy), Math.abs(dz)) ? (int) -Math.signum(dx) : 0, sy = sx == 0 && Math.abs(dy) >= Math.abs(dz) ? (int) -Math.signum(dy) : 0, sz = sx == 0 && sy == 0 ? (int) -Math.signum(dz) : 0;
                Stuff front = place.at(bx + sx, by + sy, bz + sz); if (front == null || front.shuts) continue; if (cell(bx, by, bz) != null) far.merge(key(bx, by, bz), GLOW * n * lean / d2, Double::sum);
            }
        }
    }
    private double chance(Cell c, int what) { long h = (key(c.x, c.y, c.z) + seed * 31 + what) * 0x9E3779B97F4A7C15L; h ^= h >>> 32; h *= 0xD6E8FEB86659FD93L; return (h >>> 40) / (double) (1 << 24); }
    static double rise(double a, double b, double v) { double t = Math.clamp((v - a) / (b - a), 0, 1); return t * t * (3 - 2 * t); }
}
