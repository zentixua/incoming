package ua.zentix.fire.law;

import java.util.Collection;
import java.util.List;
import java.util.function.IntConsumer;
import org.jetbrains.annotations.Nullable;

/**
 * What a fire among blocks is to those who carry it into a world, whichever law burns it: {@link Burning}, by heat and air, or the older {@link Fire} until the new one has passed all its marks; then this goes with it.
 * {@code -Dzentix.fire=new} takes the new one, here and nowhere else.
 */
public abstract class AnyFire {
    /** Wind over the place, m/s. */
    public double windX, windZ;
    /** How damp what grows is where {@link Place#damp} knows no better: 0 a savanna, 1 a wet wood. */
    public double damp = .6;
    public boolean rain;
    /** Nothing catches; {@link #out()} puts out what burns. */
    public boolean off;
    /** How many times quicker than a fire's own pace the world's day goes ({@code WorldClock.rate}): a vanilla day 72, one of 24 hours 1. The older law knows its own pace alone. */
    public double day = 72;

    public static AnyFire of(Place place, Fire.Told told, long seed) {
        return "new".equals(System.getProperty("zentix.fire")) ? new Burning(place, told, seed) : new Fire(place, told, seed);
    }

    public abstract Collection<Cell> cells();

    public abstract List<Cell> burning();

    public abstract List<Cell> alight();

    public abstract List<Cell> active();

    public abstract void acting(IntConsumer by);

    public abstract @Nullable Cell at(int x, int y, int z);

    public abstract double smoke(double x, double y, double z);

    public abstract void light(int x, int y, int z, int by);

    public abstract void warm(int x, int y, int z, double much, int by);

    public abstract void douse(int x, int y, int z, double water);

    public abstract void pour(int x, int y, int z, double seconds, int by);

    public abstract void out();

    public abstract void puff(int x, int y, int z);

    public abstract void out(int x, int y, int z);

    public abstract @Nullable Cell take(int x, int y, int z);

    public abstract void lay(int x, int y, int z, Cell was);

    public abstract void put(Cell.Saved saved);

    public abstract boolean step(double seconds);

    public abstract void begin(double seconds);

    abstract int kept();

    public abstract boolean busy();

    public abstract void changed(int x, int y, int z);

    public abstract void changed(int chunkX, int chunkZ);

    public abstract void rest();

    public abstract boolean idle();

    public abstract boolean lives();

    public abstract boolean work();

    /** The air of its rooms, for a save, between two steps. */
    public List<Halls.Air> airs() {
        return List.of();
    }

    public void put(Halls.Air air) {}

    /** Ticks between two steps, and the longest of them, s. */
    public int every() {
        return 10;
    }

    public double longest() {
        return 1.2;
    }
}
