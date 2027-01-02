package ua.zentix.blast.law;

import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Removals;

/** The mod's own laws of an explosion, asked at places: the wave and the gases, each worked as {@link Blast} does for a charge in the air. */
public final class Mod {
    public final Wave wave = new Wave();
    public final Room room = new Room();

    public Mod(Cells cells, double x, double y, double z, double kg) {
        Wave.Broken none = (a, b, c, s, vx, vy, vz) -> { throw new IllegalStateException("nothing may break here"); };
        wave.run(cells, x, y, z, Charge.working(cells, x, y, z, kg), null, none);
        room.run(cells, x, y, z, kg, new Removals(), new Long2DoubleOpenHashMap(), none);
    }

    /** Peak, kPa, push, kPa ms, of wave and gases, and when the wave comes, ms. */
    public double[] at(double x, double y, double z, double cx, double cy, double cz) {
        double[] g = room.gasAt(Charge.floor(x), Charge.floor(y), Charge.floor(z));
        double d = Math.sqrt((x - cx) * (x - cx) + (y - cy) * (y - cy) + (z - cz) * (z - cz));
        return new double[]{wave.peakAt(x, y, z) / 1e3, wave.impulseAt(x, y, z), g[0] / 1e3, g[1], wave.seconds(d) * 1e3};
    }
}
