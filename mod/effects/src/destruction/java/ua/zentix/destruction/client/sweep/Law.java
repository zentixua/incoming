package ua.zentix.destruction.client.sweep;

import java.util.function.DoubleFunction;
import net.minecraft.world.phys.Vec3;

/** A wave from one point: when it comes and how hard it blows, by the distance from {@code burst}. */
public record Law(Vec3 burst, double range, float[] table) {
    static final int STEPS = 512;

    /** {@code arrival} s after the burst, {@code wind} m/s right behind the front, {@code phase} s it blows, {@code pressure} Pa. */
    public record At(double arrival, double wind, double phase, double pressure) {}

    public static Law of(Vec3 burst, double range, DoubleFunction<At> by) {
        float[] t = new float[STEPS * 4];
        for (int i = 0; i < STEPS; i++) {
            At a = by.apply(range * i / (STEPS - 1));
            t[i * 4] = (float) a.arrival;
            t[i * 4 + 1] = (float) a.wind;
            t[i * 4 + 2] = (float) Math.max(.05, a.phase);
            t[i * 4 + 3] = (float) a.pressure;
        }
        return new Law(burst, range, t);
    }

    /** Seconds after the burst at which the front is this far. */
    public double arrival(double distance) {
        double at = Math.min(STEPS - 1.001, distance / range * (STEPS - 1));
        int i = (int) at;
        return table[i * 4] + (table[i * 4 + 4] - table[i * 4]) * (at - i);
    }
}
