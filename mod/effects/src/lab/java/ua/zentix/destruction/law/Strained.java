package ua.zentix.destruction.law;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * The trial's law of bursts asked with one thing more: how far what stands has been strained. It is read out of what the law has worked out by itself, and changes none of it; what is closed there is opened
 * by name, so the law's files stay as they come (tools/take_law.sh).
 */
public final class Strained {
    /** What the law takes for more than a block bore as found, and how it counts a load that comes at once ({@code Stand.posts}). */
    private static final double MORE = 1.15, AT_ONCE = 2, G = 9.81;

    /** @param share of its strength, 0..1 */
    public record Block(int x, int y, int z, double share) {}

    /** @param seconds of this thread it took to read the strain */
    public record Said(List<Blown.Gone> gone, List<Block> strained, double seconds) {}

    private Strained() {}

    /** As {@link Blown#burst}. {@code from}: less is not told. */
    public static Said burst(Cells world, List<int[]> blocks, int x, int y, int z, double kg, double from) {
        Blown b = Blown.begin(world, blocks, x, y, z, kg);
        b.on(Double.MAX_VALUE);
        List<Blown.Gone> gone = b.answer();
        long t = System.nanoTime();
        List<Block> strained = new ArrayList<>();
        Stand s = b.s;
        try {
            Method loads = Stand.class.getDeclaredMethod("loads");
            loads.setAccessible(true);
            long[] now = (long[]) loads.invoke(s), was = (long[]) field(Stand.class, "bore").get(s);
            double[] had = (double[]) field(Blown.class, "had").get(b), most = (double[]) field(Blown.class, "most").get(b);
            for (int i = 0; i < s.n; i++) {
                if (!s.here[i] || s.ground[i] || !s.stuff[i].solid()) continue;
                double share = 0;
                Stuff of = s.stuff[i];
                // kPa its material bears pressed, as the law has it, over the face of its material
                double bears = of.thickness() * 1000 * 5000 * of.hold().crush() / 30;
                if (now[i] > MORE * was[i] && bears > 0) share = now[i] * G * AT_ONCE / bears;
                // what it has bent under the push and held
                for (int k = 0; k < 6; k++) if (had[6 * i + k] > 0) {
                    long a = EvenBreak.press(b.t, s.x[i], s.y[i], s.z[i], most[6 * i + k], had[6 * i + k], k ^ 1);
                    if (!EvenBreak.breaks(a)) share = Math.max(share, EvenBreak.strain(a));
                }
                if (share >= from) strained.add(new Block(s.x[i], s.y[i], s.z[i], Math.min(1, share)));
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("the law has changed inside", e);
        }
        return new Said(gone, strained, (System.nanoTime() - t) / 1e9);
    }

    private static Field field(Class<?> of, String name) throws NoSuchFieldException {
        Field f = of.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }
}
