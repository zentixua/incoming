package ua.zentix.blast.run;

import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import ua.zentix.base.api.BlockWindow;
import ua.zentix.destruction.game.Materials;
import ua.zentix.blast.law.Reach;
import ua.zentix.destruction.law.Ruin;
import ua.zentix.destruction.law.Stuff;

/**
 * A window as the laws read it, translated by whole sections as they are touched: a strong wave asks for a million cells, and one by one through
 * windows laid over windows that took most of its time. For one thread.
 */
final class Sections implements Ruin.Land, Reach.Empty {
    private static final Stuff[] EMPTY = new Stuff[4096];

    static {
        Arrays.fill(EMPTY, Stuff.AIR);
    }

    private final BlockWindow window;
    final BoundingBox box;
    private final int x0, y0, z0, x1, y1, z1, nx, ny;
    private final Stuff[][] sections;

    /** @param box nothing is known outside it */
    Sections(BlockWindow window, BoundingBox box) {
        this.window = window;
        this.box = box;
        x0 = box.minX();
        y0 = box.minY();
        z0 = box.minZ();
        x1 = box.maxX();
        y1 = box.maxY();
        z1 = box.maxZ();
        nx = (x1 >> 4) - (x0 >> 4) + 1;
        ny = (y1 >> 4) - (y0 >> 4) + 1;
        sections = new Stuff[nx * ny * ((z1 >> 4) - (z0 >> 4) + 1)][];
    }

    /** All of it read, with one strength everywhere ({@link Stuff#even}): what the engine's laws are asked with. Any thread may ask it. */
    Sections even() {
        all();
        Sections e = new Sections(window, box);
        Map<Stuff, Stuff> known = new IdentityHashMap<>();
        for (int i = 0; i < sections.length; i++) {
            Stuff[] s = sections[i];
            if (s == EMPTY) e.sections[i] = s;
            if (s == null || s == EMPTY) continue;
            Stuff[] t = e.sections[i] = new Stuff[4096];
            Stuff last = null, of = null;
            for (int k = 0; k < 4096; k++) {
                if (s[k] != last) of = known.computeIfAbsent(last = s[k], x -> x == Stuff.AIR || x == Stuff.UNKNOWN ? x : x.even());
                t[k] = of;
            }
        }
        return e;
    }

    @Override
    public Stuff at(int x, int y, int z) {
        if (x < x0 || y < y0 || z < z0 || x > x1 || y > y1 || z > z1) return Stuff.UNKNOWN;
        int i = (x >> 4) - (x0 >> 4) + nx * ((y >> 4) - (y0 >> 4) + ny * ((z >> 4) - (z0 >> 4)));
        Stuff[] s = sections[i];
        if (s == null) s = sections[i] = section(x & ~15, y & ~15, z & ~15);
        return s[(y & 15) << 8 | (z & 15) << 4 | x & 15];
    }

    /** Reads all of it: then any thread may ask. */
    void all() {
        for (int y = y0; y <= y1; y = (y | 15) + 1) for (int z = z0; z <= z1; z = (z | 15) + 1) for (int x = x0; x <= x1; x = (x | 15) + 1) at(x, y, z);
    }

    /** Whether the same lies in this part of both. Both read whole. */
    boolean same(Sections o, BoundingBox part) {
        for (int y = Math.max(part.minY(), Math.max(y0, o.y0)); y <= Math.min(part.maxY(), Math.min(y1, o.y1)); y++) for (int z = part.minZ(); z <= part.maxZ(); z++) for (int x = part.minX(); x <= part.maxX(); x++) {
            Stuff a = at(x, y, z), b = o.at(x, y, z);
            if (a != b && !a.equals(b)) return false;
        }
        return true;
    }

    /** Of a section looked into before: nothing is in it. */
    @Override
    public boolean empty(int x, int y, int z) {
        return sections[(x >> 4) - (x0 >> 4) + nx * ((y >> 4) - (y0 >> 4) + ny * ((z >> 4) - (z0 >> 4)))] == EMPTY;
    }

    private Stuff[] section(int x, int y, int z) {
        if (window.empty(x, y, z)) return EMPTY;
        Stuff[] s = new Stuff[4096];
        BlockState last = null;
        Stuff of = Stuff.AIR;
        for (int i = 0; i < 4096; i++) {
            int a = x + (i & 15), b = y + (i >> 8), c = z + (i >> 4 & 15);
            if (!window.known(a, b, c)) {
                s[i] = Stuff.UNKNOWN;
                continue;
            }
            BlockState state = window.at(a, b, c);
            if (state != last) of = Matter.of(last = state);
            s[i] = Materials.cobbles(state) ? Materials.of(window, a, b, c) : of;
        }
        return s;
    }
}
