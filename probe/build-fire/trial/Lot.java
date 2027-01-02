package ua.zentix.fire.law;
import java.util.*;
/** Blocks for a fire to burn outside the game: {@code Yard} of the tests, for the new law. */
class Lot {
    final Map<Long, Stuff> blocks = new HashMap<>();
    Burning fire; int gone; double firstGone = -1, t;
    Lot put(int x, int y, int z, Stuff s) { if (s == Stuff.AIR) blocks.remove(Place.key(x, y, z)); else blocks.put(Place.key(x, y, z), s); if (fire != null) fire.changed(x, y, z); return this; }
    Stuff get(int x, int y, int z) { return y < 0 ? Stuff.STONE : blocks.getOrDefault(Place.key(x, y, z), Stuff.AIR); }
    Burning start(long seed, double day) {
        fire = new Burning(this::get, new Fire.Told() { @Override public void gone(Cell c) { gone++; if (firstGone < 0 && c.stuff != Stuff.GLASS && c.stuff != Stuff.CLOTH) firstGone = t; blocks.remove(Place.key(c.x, c.y, c.z)); } }, seed);
        fire.day = day;
        return fire;
    }
    /** A box of walls, floor and ceiling round nx × ny × nz of air. */
    Lot box(int nx, int ny, int nz, Stuff wall, Stuff ceiling, Stuff floor) { for (int x = -1; x <= nx; x++) for (int z = -1; z <= nz; z++) for (int y = 0; y <= ny + 1; y++) { boolean w = x < 0 || z < 0 || x == nx || z == nz; if (y == 0) put(x, y, z, floor); else if (y == ny + 1) put(x, y, z, ceiling); else if (w) put(x, y, z, wall); } return this; }
    int burning() { int n = 0; for (Cell c : fire.cells()) if (c.stage() == Cell.Stage.BURNS) n++; return n; }
    int fuel() { int n = 0; for (Stuff s : blocks.values()) if (s.fuel()) n++; return n; }
    double top() { double k = 0; for (Halls.Hall h : fire.halls().all) for (int p = 0; p < h.n; p++) k = Math.max(k, h.air.warmth(p) - 273); return k; }
    double oxygen() { double o = 0, m = 0; for (Halls.Hall h : fire.halls().all) { o += h.air.holds(Draft.O2); m += h.air.holds(-1); } return m == 0 ? 21 : o / m * 28.9 / 32 * 100; }
    String state() { double w = 0; int p = 0; for (Halls.Hall h : fire.halls().all) { w += h.watts; p += h.n; } return String.format("%5.0f s: %4d burn, %4d fuel left; rooms %.2f MW, %4.0f C, O2 %.1f %%, %d pieces", t, burning(), fuel(), w / 1e6, top(), oxygen(), p); }
}
