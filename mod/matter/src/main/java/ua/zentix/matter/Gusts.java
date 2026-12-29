package ua.zentix.matter;

import org.lwjgl.opengl.GL20C;

import java.util.Random;

/**
 * Eddies of the world's wind: a sum of still waves, each free of divergence, carried along by the wind (kinematic simulation: Kraichnan 1970; Fung et al.
 * 1992). Without them the air round a cloud slides as one block, and a head of smoke keeps its shape for minutes. The waves are the same for every
 * client. Where they stand comes from the event the engine began with, so clients that saw the same first event agree while the wind holds; others do not.
 */
final class Gusts {
    static final int WAVES = 12;
    /** Longest and shortest wave, m: from the height of the lowest air's eddies to what the cells of an old cloud can hold (est.). */
    private static final double LONG = 240, SHORT = 14;
    /**
     * Spread of the wind's speed over the wind at 10 m: 3.3 friction speeds in all three directions (2.4, 1.9 and 1.25; Panofsky and Dutton 1984), one being
     * 0.069 of the wind over grass (roughness 0.03 m).
     */
    static final double SHARE = .23;
    /**
     * Spread in still air, m/s: warm ground stirs the air by .6 of 1.5-2 m/s in each direction on a sunny day (Deardorff 1970; Stull 1988) and hardly at
     * night; one number for both (est.).
     */
    static final double STILL = 1;

    /** Per wave: number (rad/m) and phase; motion for a spread of 1 m/s, and turn (rad/s for the same). */
    private final double[][] k = new double[WAVES][3]; final double[][] a = new double[WAVES][3]; private final double[] first = new double[WAVES], turn = new double[WAVES], phase = new double[WAVES];
    private final float[] waves = new float[4 * WAVES], ways = new float[4 * WAVES];

    Gusts() {
        Random random = new Random(1970); double sum = 0;
        for (int i = 0; i < WAVES; i++) {
            double n = 2 * Math.PI / (LONG * Math.pow(SHORT / LONG, i / (WAVES - 1.))), up = 2 * (i + random.nextDouble()) / WAVES - 1, round = i * 2.39996 + random.nextDouble(), flat = Math.sqrt(1 - up * up);
            double[] d = {flat * Math.cos(round), up, flat * Math.sin(round)}, o = {random.nextGaussian(), random.nextGaussian(), random.nextGaussian()};
            double along = o[0] * d[0] + o[1] * d[1] + o[2] * d[2], size = 0;
            for (int j = 0; j < 3; j++) { k[i][j] = n * d[j]; a[i][j] = o[j] - along * d[j]; size += a[i][j] * a[i][j]; }
            // Kolmogorov: the energy of a band of waves as its number to the power -2/3
            double wanted = Math.pow(n, -1. / 3); for (int j = 0; j < 3; j++) a[i][j] *= wanted / Math.sqrt(size);
            sum += wanted * wanted / 2; first[i] = random.nextDouble() * 2 * Math.PI;
        }
        for (int i = 0; i < WAVES; i++) {
            double n = 0, v = 0; for (int j = 0; j < 3; j++) { a[i][j] /= Math.sqrt(sum); n += k[i][j] * k[i][j]; v += a[i][j] * a[i][j]; }
            turn[i] = .5 * Math.sqrt(n * v);        // half its own speed over its length (Fung et al.)
        }
        begin(0, 0, 0, 0, 0, 0);
    }

    /**
     * How the eddies that cells of {@code h} m cannot hold mix what is in them, m²/s: the variance of each one's motion in a direction times the time it lasts, summed (Taylor 1921). {@code gust} of {@code common.glsl} leaves them out of the
     * wind there, and without this a haze in cells of 64 m and more met no eddy at all: it stayed as deep as it came for hours.
     */
    double mixes(double h, double spread) {
        double sum = 0; for (int i = 0; i < WAVES; i++) { double n = 0, v = 0; for (int j = 0; j < 3; j++) { n += k[i][j] * k[i][j]; v += a[i][j] * a[i][j]; } sum += (1 - Math.clamp(Math.PI / 2 / (Math.sqrt(n) * h) - 1, 0, 1)) * v / 6 / turn[i]; }
        return sum * spread;
    }

    static double spread(double windX, double windZ) { return Math.hypot(SHARE * Math.hypot(windX, windZ), STILL); }

    /** Where the waves stand {@code at} s after the first event, of {@code seed}, with the engine's zero at the world's {@code x}, {@code z}. */
    void begin(long seed, double x, double z, double at, double windX, double windZ) {
        double spread = spread(windX, windZ); Random random = new Random(seed);
        for (int i = 0; i < WAVES; i++) phase[i] = (first[i] + random.nextDouble() * 2 * Math.PI + k[i][0] * (x - windX * at) + k[i][2] * (z - windZ * at) + turn[i] * spread * at) % (2 * Math.PI);
    }

    void pass(double dt, double windX, double windZ) {
        double spread = spread(windX, windZ);
        for (int i = 0; i < WAVES; i++) phase[i] = (phase[i] + (turn[i] * spread - k[i][0] * windX - k[i][2] * windZ) * dt) % (2 * Math.PI);
    }

    /** The eddies' motion at a place of the engine: as {@code common.glsl} has it. */
    double[] at(double x, double y, double z, double spread) {
        double[] v = new double[3];
        for (int i = 0; i < WAVES; i++) { double s = spread * Math.sin(k[i][0] * x + k[i][1] * y + k[i][2] * z + phase[i]); for (int j = 0; j < 3; j++) v[j] += a[i][j] * s; }
        return v;
    }

    void give(MatterGl.Program q, double windX, double windZ) {
        int place = q.at("GUST"); if (place < 0) return;
        double spread = spread(windX, windZ);
        for (int i = 0; i < WAVES; i++) {
            for (int j = 0; j < 3; j++) { waves[4 * i + j] = (float) k[i][j]; ways[4 * i + j] = (float) (spread * a[i][j]); }
            waves[4 * i + 3] = (float) phase[i]; ways[4 * i + 3] = (float) (spread * turn[i]);
        }
        GL20C.glUniform4fv(place, waves); GL20C.glUniform4fv(q.at("SWAY"), ways);
    }
}
