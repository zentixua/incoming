package ua.zentix.scene.light;

import java.util.Arrays;
import ua.zentix.base.api.Curves;

/**
 * The air before the land of a finished picture, told by the land itself: with distance it goes over to one colour, and that colour, how fast it does and how low such air lies are found together. So the thickness of a pack's air never comes without
 * its colour. The sky cannot tell that colour: over hills its lowest part is some degrees up, blue on an orange evening, and a pack's fog over the land may have a colour of its own.
 *
 * <p>Land is kept by its distance and its height against the eye, for as long as it may be believed, so that an eye that turns away forgets nothing. Heights that are kept or told are the world's: an eye that rises leaves the air where it was.
 * Water is no land: seen flat it gives back the horizon, more with distance, just as land in thick haze does, and over an open sea clear air was fog. Pure.
 */
final class LandAir {
    /** Halves of an octave of distance from {@link #NEAR} m on, and bounds of height against the eye, m: hills stand over low air, and the plain before them in it. */
    private static final int STEPS = 18;
    private static final double NEAR = 32;
    private static final double[] BANDS = {-45, -15, 15, 60};
    private static final int BINS = STEPS * (BANDS.length + 1);
    /** What is farther than this share of the farthest land may be hidden by the fog that closes a pack's world. */
    private static final double EDGE = .6;
    /** Seconds in which a piece of land takes a new look; in which an old one is forgotten; metres the eye rises or sinks by which it is. */
    private static final double SOON = .5, FORGETS = 600, RISES = 40;
    /** Up to this height over the sea, and so much more by each metre of distance (a pack sways its picture by half a pixel), what is seen is water; never over the last, m. */
    private static final double WATER = .7, SWAY = 3e-4, SHORE = 2.5;
    /** The heights in which such air may thin to a third, m: Photon's has half of itself 30 m higher by day and 7 m in the evening, Complementary's ends 90 m up. */
    private static final double[] LOWS = {12, 25, 45, 90, 180, 600};
    /** Thicknesses tried, 1/m at the height of the lowest land seen, from {@link #LEAST} to {@link #MOST}. */
    private static final int TRIES = 22;
    private static final double LEAST = 3e-5, MOST = 8e-3;
    /** How much land is off any law by its own colours and the clouds' shadows, a share of its light; by what share of itself the air over the land may be off the sky; how little is thought of an air unlike ours, by powers of e^1.5. */
    private static final double DIMMEST = .3;
    private static final double NOISE = .13, SKY = .35, LIKE = .5;

    // one frame's: sums of light and of the far sky's the same way, distance, height
    private final int[] many = new int[BINS];
    private final double[][] sums = new double[BINS][8];
    // what is kept: light, sky, distance, height in the world; and how far it is believed
    private final double[][] kept = new double[BINS][8];
    private final double[] sure = new double[BINS];
    private double eye, was, sea, far;

    /** What is told: 1/m at the lowest land, 1 / the height it thins in, how high that land is in the world; what the far air's light is of the sky's by colour. */
    private double thick, high, level;
    private final double[] hue = {1, 1, 1};

    void reset() { Arrays.fill(sure, 0); far = thick = high = level = 0; Arrays.fill(hue, 1); begin(was = eye, sea); }

    /** A frame begins; {@code up}: how high the eye is, {@code sea}: and the sea, m. */
    void begin(double up, double sea) { eye = up; this.sea = sea; Arrays.fill(many, 0); for (double[] s : sums) Arrays.fill(s, 0); }

    /** One place of the land, {@code off} m away and {@code up} m over the eye: its light and that of the far sky the same way, both shares of the open sky's. */
    void add(double off, double up, double r, double g, double b, double skyR, double skyG, double skyB) {
        if (!(off >= NEAR) || !(r + g + b < 1e6) || up + eye - sea < Math.min(WATER + SWAY * off, SHORE)) return; int k = (int) (2 * Math.log(off / NEAR) / Math.log(2)); if (k >= STEPS) return;
        int band = 0; while (band < BANDS.length && up > BANDS[band]) band++; k = k * (BANDS.length + 1) + band;
        many[k]++; double[] s = sums[k]; s[0] += r; s[1] += g; s[2] += b; s[3] += skyR; s[4] += skyG; s[5] += skyB; s[6] += off; s[7] += up + eye;
    }

    /** The light of the sky has changed: so much of what is known stays. */
    void keeps(double share) { for (int k = 0; k < BINS; k++) sure[k] *= share; }

    /** All of the frame is told. {@code own}: how thick our own air is, 1/m. */
    void end(double seconds, double own) {
        keeps(Math.exp(-seconds / FORGETS - Math.abs(eye - was) / RISES)); was = eye; if (thick > 0) thick = own * Math.pow(thick / own, Math.exp(-seconds / FORGETS)); double a = 1 - Math.exp(-seconds / SOON);
        far *= Math.exp(-seconds / FORGETS); for (int k = 0; k < BINS; k++) if (many[k] >= 8) far = Math.max(far, sums[k][6] / many[k]);
        for (int k = 0; k < BINS; k++) {
            int n = many[k]; if (n < 12) continue; double by = sure[k] < .05 ? 1 : a;
            for (int c = 0; c < 8; c++) kept[k][c] += (sums[k][c] / n - kept[k][c]) * by; sure[k] = Math.max(sure[k], Math.min(n / 60., 1));
        }
        fit(own);
    }

    /** Every law is asked how well it explains the land, and all answer together, each by how likely it is: nothing leaps where one takes over from another. */
    private void fit(double own) {
        int n = 0; int[] at = new int[BINS]; double ground = 1e9, scale = 0; double[] sky = new double[3]; double all = 0;
        for (int k = 0; k < BINS; k++) if (sure[k] > .02 && kept[k][6] < EDGE * far) {
            at[n++] = k; ground = Math.min(ground, kept[k][7]); all += sure[k]; for (int c = 0; c < 3; c++) { sky[c] += sure[k] * kept[k][3 + c]; scale += sure[k] * kept[k][c] * kept[k][c]; }
        }
        if (thick == 0) thick = own; if (n < 3) return;
        for (int c = 0; c < 3; c++) sky[c] /= all; scale = Math.max(scale / all, 1e-12) * NOISE * NOISE;
        // no air is much dimmer than the sky or brighter than all that is seen: thin air of such a light would explain any land, and clear air over hills dark with distance was a dark fog
        double[] top = new double[3]; for (int c = 0; c < 3; c++) { top[c] = sky[c]; for (int j = 0; j < n; j++) top[c] = Math.max(top[c], kept[at[j]][c]); top[c] *= 1.2; }
        double held = scale / Math.max(SKY * SKY * (sky[0] * sky[0] + sky[1] * sky[1] + sky[2] * sky[2]) / 3, 1e-12);
        double[] cost = new double[LOWS.length * TRIES]; double least = 1e300, thin = 1e300;
        for (int i = 0; i < cost.length; i++) {
            double h = 1 / LOWS[i / TRIES], s = tried(i), w = held, t1 = 0, t2 = 0, off = 0; double[] y = new double[3], yt = new double[3], yy = new double[3];
            for (int c = 0; c < 3; c++) { y[c] = held * sky[c]; yy[c] = held * sky[c] * sky[c]; }
            for (int j = 0; j < n; j++) {
                double[] l = kept[at[j]]; double q = sure[at[j]], t = Math.exp(-s * before(l, h, ground)); w += q; t1 += q * t; t2 += q * t * t;
                for (int c = 0; c < 3; c++) { y[c] += q * l[c]; yt[c] += q * t * l[c]; yy[c] += q * l[c] * l[c]; }
            }
            double det = Math.max(w * t2 - t1 * t1, 1e-9);
            for (int c = 0; c < 3; c++) { double air = Math.clamp((y[c] * t2 - yt[c] * t1) / det, Math.min(DIMMEST * sky[c], top[c]), top[c]), bare = Math.max((yt[c] - air * t1) / Math.max(t2, 1e-9), -air); off += Math.max(yy[c] - 2 * air * y[c] - 2 * bare * yt[c] + air * air * w + 2 * air * bare * t1 + bare * bare * t2, 0) / scale; }
            double like = Math.log(s / own) / 1.5; cost[i] = off + LIKE * like * like; least = Math.min(least, cost[i]); if (i % TRIES <= 2) thin = Math.min(thin, cost[i]);
        }
        // through binoculars only far land is seen, all of one colour, and any air would do: what was known stays until the land says more against clear air than chance does
        double says = Curves.smooth(2, 8, thin - least), wasThick = thick, wasHigh = high, wasLevel = level; double[] wasHue = hue.clone();
        double sum = 0, log = 0, h = 0; for (int i = 0; i < cost.length; i++) { double p = Math.exp(least - cost[i]); sum += p; log += p * Math.log(tried(i)); h += p / LOWS[i / TRIES]; }
        thick = Math.exp(log / sum); high = h / sum; level = ground;
        // the colour that the land goes over to: of each piece the part that is air, by how much of it that is; the sky's where there is hardly any
        double[] bare = new double[3], air = new double[3]; double w = 0, v = .03;
        for (int j = 0; j < n; j++) { double[] l = kept[at[j]]; double t = Math.exp(-thick * before(l, high, ground)), q = sure[at[j]] * t * t * t * t; w += q; for (int c = 0; c < 3; c++) bare[c] += q * l[c]; }
        for (int c = 0; c < 3; c++) { bare[c] /= Math.max(w, 1e-9); air[c] = .03 * sky[c]; }
        for (int j = 0; j < n; j++) {
            double[] l = kept[at[j]]; double t = Math.exp(-thick * before(l, high, ground)), q = Math.max(.6 - t, 0) / .6; q *= q * sure[at[j]]; v += q; for (int c = 0; c < 3; c++) air[c] += q * Math.max(l[c] - t * bare[c], 0) / (1 - t + 1e-3);
        }
        for (int c = 0; c < 3; c++) hue[c] = Math.clamp(air[c] / v / Math.max(sky[c], 1e-9), .2, 3);
        if (clear()) says = 1;
        thick = wasThick * Math.pow(thick / wasThick, says);
        // heights count by the air that stands in them: where nothing was known there was none
        double old = Math.max(wasThick - own, 0) * (1 - says), now = says * Math.max(thick, own) + 1e-12, q1 = now / (old + now); high = wasHigh + (high - wasHigh) * q1; level = wasLevel + (level - wasLevel) * q1; for (int c = 0; c < 3; c++) hue[c] = wasHue[c] + (hue[c] - wasHue[c]) * says;
    }

    /** Near land and far is known, so that air which takes nothing is told as well as air that does. */
    private boolean clear() { double near = 1e9, away = 0; for (int k = 0; k < BINS; k++) if (sure[k] > .8) { near = Math.min(near, kept[k][6]); away = Math.max(away, kept[k][6]); } return near < 300 && away > 1000; }

    private static double tried(int i) { return LEAST * Math.pow(MOST / LEAST, i % TRIES / (TRIES - 1.)); }

    /** Air before a piece of land, in metres of that at the lowest. */
    private double before(double[] l, double h, double ground) { return l[6] * FarAir.along((l[7] - eye) * h) * Math.exp((ground - eye) * h); }

    /** How thick it is at the height of the lowest land, 1/m. */
    double thick() { return thick; }
    /** 1 / the height in which it thins to a third, 1/m. */
    double high() { return high; }
    /** How high the lowest land is, m. */
    double level() { return level; }
    /** What the far air's light is of the sky's over the land, by colour. */
    double hue(int c) { return hue[c]; }
}
