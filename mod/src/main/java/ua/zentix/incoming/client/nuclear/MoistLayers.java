package ua.zentix.incoming.client.nuclear;

import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

/**
 * Layers of moist air over a place: thin sheets, one above another, nearer to saturation than the air between them, as inversions and the outflow of old
 * clouds leave them. Minecraft has no such air, so it is laid here, from the place, the hour and the weather alone: every player, one who joins late and a
 * replay have the same, and two bursts in one place minutes apart meet nearly the same layers. A nuclear wave makes them seen ({@link CondensationRings}).
 */
final class MoistLayers {
    private MoistLayers() {}

    /** One sheet: middle above sea level and half-thickness (1/e of its excess moisture), m; relative humidity in its middle, 0..1; which of the sheets it is. */
    record Layer(double height, double half, double humidity, int number) {}

    /** Sheets there can be, and the heights of the lowest and the highest, m: each stands a like share higher than the one below. */
    static final int SHEETS = 10;
    static final double LOWEST = 260, HIGHEST = 11_000;
    /** The weather over one place reaches this far, blocks, and lasts this long, ticks: three days, so that minutes change nothing. */
    static final double REACH = 6000, LASTS = 72_000;
    /** (est.) Relative humidity of the moistest sheet in clear weather: moister ones are clouds already, and a blast's mist in them would reach the horizon. */
    static final double MOISTEST = .95;
    /** Air drier than the first has no moist sheets at all (a desert's), from the second on it has them whole; clear weather is at .7. */
    private static final double DRY = .35, DAMP = .65;

    /** The sheets over (x, z), blocks, at game time {@code time} in air of humidity {@code rh} between them, from the lowest up. */
    static List<Layer> over(double x, double z, long time, double rh) {
        List<Layer> out = new ArrayList<>();
        double damp = BlastWall.smooth(DRY, DAMP, rh);
        if (damp <= 0) return out;
        double u = x / REACH, v = z / REACH, w = time / LASTS, step = Math.pow(HIGHEST / LOWEST, 1.0 / (SHEETS - 1));
        double[] moist = new double[SHEETS];
        double most = 0;
        for (int k = 0; k < SHEETS; k++) most = Math.max(most, moist[k] = spread(u, v, w, 3 * k));
        for (int k = 0; k < SHEETS; k++) {
            double place = spread(u, v, w, 3 * k + 1), thick = spread(u, v, w, 3 * k + 2);
            // the moistest sheet over the place is near its most whatever the day, and those much drier than it are none: a day without any ring at all is rare
            double share = (1 - (most - moist[k]) / 1.1) * (.7 + .3 * most) * damp;
            if (share <= .05) continue;
            double height = LOWEST * Math.pow(step, k + .7 * (place - .5));
            // (est.) sheets of moisture in soundings are metres to tens of metres thick, thicker aloft
            double half = (7 + .006 * height) * (.6 + .9 * thick);
            out.add(new Layer(height, half, rh + (Math.max(MOISTEST, rh) - rh) * share, k));
        }
        return out;
    }

    /** Smooth noise of place and time, spread over all of 0..1: the mean of eight corners alone would hardly ever leave the middle. */
    private static double spread(double x, double y, double z, int field) {
        int i = Mth.floor(x), j = Mth.floor(y), k = Mth.floor(z);
        double a = fade(x - i), b = fade(y - j), c = fade(z - k), sum = 0;
        for (int n = 0; n < 8; n++) {
            double share = ((n & 1) == 0 ? 1 - a : a) * ((n & 2) == 0 ? 1 - b : b) * ((n & 4) == 0 ? 1 - c : c);
            sum += share * corner(i + (n & 1), j + (n >> 1 & 1), k + (n >> 2), field);
        }
        return BlastWall.smooth(.12, .88, sum);
    }

    private static double fade(double t) { return t * t * t * (t * (6 * t - 15) + 10); }

    private static double corner(int x, int y, int z, int field) {
        long h = x * 0x9E3779B97F4A7C15L ^ y * 0xC2B2AE3D27D4EB4FL ^ z * 0x165667B19E3779F9L ^ field * 0xD6E8FEB86659FD93L;
        h = (h ^ h >>> 32) * 0xD6E8FEB86659FD93L; h = (h ^ h >>> 32) * 0xD6E8FEB86659FD93L;
        return ((h ^ h >>> 32) >>> 11) * 0x1p-53;
    }
}
