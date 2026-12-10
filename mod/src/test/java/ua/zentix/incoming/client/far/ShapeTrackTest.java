package ua.zentix.incoming.client.far;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.GroundDust;
import ua.zentix.incoming.client.fx.smoke.HeroShape;
import ua.zentix.incoming.strike.WeaponType;

import java.util.Locale;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A volume cloud frame to frame (60 frames/s) with starved rebuilds (a raid's budget: a due shape waits a random 0–20
 * frames): the drawn cap, stem and skirt move without steps (frames where a part appears or ends aside). Measure: the
 * largest frame-to-frame second difference |x(f) − (x(f−1) + x(f+1)) / 2| of the cap centre, cap radius, stem top and the box, over the cap radius; a rebuild that
 * snapped the shape to the model left steps of several per cent of the radius at each rebuild (raid pops).
 */
class ShapeTrackTest {
    static final double FPS = 60;
    static final int STARVE = Integer.parseInt(System.getenv().getOrDefault("STARVE", "8"));
    /** Floats watched: cap centre y, cap radius, cap σ (relative), stem top y, box min x, box max y. */
    static final int[] WATCH = {1, 3, 6, 4 * 4 + 1, 10 * 4, 11 * 4 + 1};

    @Test
    void rebuildsNeverStepTheDrawnShape() {
        for (WeaponType w : new WeaponType[]{WeaponType.DRONE, WeaponType.ROCKET, WeaponType.MISSILE}) {
            CloudModel m = new CloudModel(BlastSource.of(w, false), CloudModel.Air.STANDARD, false, 0, GroundDust.Ground.uniform(0, 1));
            float[] c = {0.8f, 0.75f, 0.7f};
            ShapeTrack.Model model = (age, out) -> HeroShape.write(m, age, c, c, c, 7, true, HeroShape.SKIRT_FINE, out, 0);
            Random rnd = new Random(3);
            int frames = (int) (Math.min(m.life(), 120) * FPS);
            float[][] drawn = new float[frames][ShapeTrack.FLOATS];
            boolean[] ok = new boolean[frames];
            ShapeTrack track = new ShapeTrack();
            boolean legacy = System.getenv("LEGACY") != null;
            float[][] lab = {null, null};
            double[] lt = {-1, -1};
            int wait = 0;
            for (int f = 0; f < frames; f++) {
                double t = 0.2 + f / FPS, iv = ShapeTrack.interval(t);
                boolean go = track.fresh(t);
                if (!go && track.overdue(t, iv) >= 0) {
                    if (wait < 0) wait = rnd.nextInt(STARVE + 1);
                    go = wait-- == 0;
                }
                if (legacy) {
                    // the extrapolate-and-snap refresh, for comparison
                    if (lab[1] == null || (track.overdue(t, iv) >= 0 && go)) {
                        wait = -1;
                        float[] n = new float[ShapeTrack.FLOATS];
                        if (!model.write(t, n)) continue;
                        lab[0] = lab[1]; lt[0] = lt[1]; lab[1] = n; lt[1] = t;
                        track.rebuild(t, 0, m.life(), (age, out) -> { System.arraycopy(n, 0, out, 0, n.length); return true; });
                    }
                    double span = lt[1] - lt[0], u = lab[0] == null || !(span > 0) ? 0 : Math.min(t - lt[1], 3 * Math.max(ShapeTrack.interval(lt[1]), 0.05)) / span;
                    for (int i = 0; i < ShapeTrack.FLOATS; i++) drawn[f][i] = (float) (lab[1][i] + (lab[0] == null ? 0 : (lab[1][i] - lab[0][i]) * u));
                    ok[f] = true;
                    continue;
                }
                if (go) {
                    wait = -1;
                    if (!track.rebuild(t, iv, m.life(), model)) continue;
                }
                if (track.empty()) continue;
                track.draw(t, drawn[f], 0);
                ok[f] = true;
            }
            // the model's own shape every frame: its own kinks (the fire stage's end, a part appearing) are no rebuild's
            float[][] raw = new float[frames][ShapeTrack.FLOATS];
            boolean[] rawOk = new boolean[frames];
            for (int f = 0; f < frames; f++) rawOk[f] = model.write(0.2 + f / FPS, raw[f]);
            double sigmaPeak = 0;
            for (int f = 0; f < frames; f++) if (ok[f]) sigmaPeak = Math.max(sigmaPeak, drawn[f][6]);
            double worst = 0, at = 0, own = 0;
            int which = -1;
            for (int f = 4; f + 4 < frames; f++) {
                if (!ok[f - 1] || !ok[f] || !ok[f + 1]) continue;
                // a part appearing or ending fades in place (aPartEndingFadesInPlace): its floats while it has no extinction draw
                // nothing, and the box takes it whole as it fades in
                if (parts(drawn[f - 1]) != parts(drawn[f]) || parts(drawn[f]) != parts(drawn[f + 1])) continue;
                // lengths over the cap radius, the cap's extinction over its peak; less the model's own largest within ±3 frames
                // and the frames a starved rebuild waits (STARVE): a track meets the model's own kink up to that late, and up to
                // a rebuild's lead early (LEAD_MIN 0.1 s, six frames: its target is the model ahead) (the ground layer's edge runs
                // 48 → 78 m round a Shahed-136 as the front crosses the torn turf in 0.1 s, and the drawn box met it eight frames on)
                double r = Math.max(drawn[f][3], 1);
                for (int q : WATCH) {
                    // the box's corners over its own half width: the widest part sets them (a meadow's ground layer 80 m round
                    // a cap of 4 m at 0.3 s), and over the cap's radius a step of a metre there read as a quarter of the cloud
                    double box = q == 10 * 4 || q == 11 * 4 + 1 ? Math.max(r, 0.5 * (drawn[f][11 * 4] - drawn[f][10 * 4])) : r;
                    double n = q == 6 ? sigmaPeak : box, d2 = Math.abs(drawn[f][q] - (drawn[f - 1][q] + drawn[f + 1][q]) / 2) / n, m2 = 0;
                    for (int g = Math.max(1, f - 3 - STARVE); g <= Math.min(frames - 2, f + 3 + STARVE); g++)
                        if (rawOk[g - 1] && rawOk[g] && rawOk[g + 1]) m2 = Math.max(m2, Math.abs(raw[g][q] - (raw[g - 1][q] + raw[g + 1][q]) / 2) / n);
                    if (d2 - m2 > worst) { worst = d2 - m2; at = 0.2 + f / FPS; which = q; own = m2; }
                }
            }
            System.out.printf(Locale.ROOT, "shape track %s: worst frame second difference over the model's own %.4f (float %d at %.2f s, the model's %.4f)%n", w, worst, which, at, own);
            assertTrue(worst < 0.1, w + ": a frame steps the drawn shape by " + worst + " (float " + which + " at " + at + " s)");
        }
    }

    /**
     * What a starved track draws lies in the box it draws (the ray marches only the box: a part past a face is cut flat). Carried
     * along as floats of their own, the corners left a raid's old low dust and stems up to 450 m outside, drawn as flat sheets
     * with straight edges (camera 1a, launch + 155 s). Every frame of the three weapons' clouds over two minutes, rebuilds
     * waiting up to 40 frames (moving on past their targets), each part with extinction within its box to a centimetre.
     */
    @Test
    void drawnPartsStayInTheirBox() {
        for (WeaponType w : new WeaponType[]{WeaponType.DRONE, WeaponType.ROCKET, WeaponType.MISSILE}) {
            CloudModel m = new CloudModel(BlastSource.of(w, false), CloudModel.Air.STANDARD, false, 0, GroundDust.Ground.uniform(0, 1));
            float[] c = {0.8f, 0.75f, 0.7f};
            ShapeTrack.Model model = (age, out) -> HeroShape.write(m, age, c, c, c, 7, true, HeroShape.SKIRT_FINE, out, 0);
            Random rnd = new Random(5);
            ShapeTrack track = new ShapeTrack();
            float[] drawn = new float[ShapeTrack.FLOATS];
            double worst = 0;
            int wait = -1;
            for (int f = 0; f < Math.min(m.life(), 120) * FPS; f++) {
                double t = 0.2 + f / FPS, iv = ShapeTrack.interval(t);
                boolean go = track.fresh(t);
                if (!go && track.overdue(t, iv) >= 0) {
                    if (wait < 0) wait = rnd.nextInt(41);
                    go = wait-- == 0;
                }
                if (go) {
                    wait = -1;
                    if (!track.rebuild(t, iv, m.life(), model)) continue;
                }
                if (track.empty()) continue;
                track.draw(t, drawn, 0);
                worst = Math.max(worst, outside(drawn));
            }
            System.out.printf(Locale.ROOT, "shape track %s: drawn parts at most %.3f m outside their box%n", w, worst);
            assertTrue(worst < 0.01, w + ": a drawn part lies " + worst + " m outside its box");
        }
    }

    /**
     * A stem that ends between two targets stays where it stood and fades (its extinction to zero); moved toward the empty
     * part's floats it slid to the blast point, out of its box.
     */
    @Test
    void aPartEndingFadesInPlace() {
        float[] withStem = new float[ShapeTrack.FLOATS], without = new float[ShapeTrack.FLOATS];
        for (float[] s : new float[][]{withStem, without}) {
            s[0] = 200; s[1] = 300; s[2] = -500; s[3] = 150; s[4] = 100; s[6] = 0.01f;
        }
        withStem[12] = 100; withStem[13] = 20; withStem[14] = -300; withStem[15] = 15;
        withStem[16] = 120; withStem[17] = 220; withStem[18] = -320; withStem[19] = 4; withStem[48] = 25;
        HeroShape.bounds(withStem, 0);
        HeroShape.bounds(without, 0);
        float[][] targets = {withStem, without};
        int[] next = {0};
        ShapeTrack track = new ShapeTrack();
        ShapeTrack.Model model = (age, out) -> {
            System.arraycopy(targets[Math.min(next[0]++, 1)], 0, out, 0, ShapeTrack.FLOATS);
            return true;
        };
        track.rebuild(10, 1, 100, model);
        track.rebuild(10, 1, 100, model);
        float[] drawn = new float[ShapeTrack.FLOATS];
        track.draw(10.5, drawn, 0);
        for (int i : new int[]{12, 13, 14, 15, 16, 17, 18, 48}) assertEquals(withStem[i], drawn[i], 1e-3, "stem float " + i + " moved");
        assertEquals(2, drawn[19], 1e-3, "the stem fades by its extinction");
        assertTrue(outside(drawn) < 0.01, "the fading stem lies outside its box by " + outside(drawn) + " m");
    }

    /** The parts drawn (with extinction), a bit each. */
    static int parts(float[] o) {
        int mask = 0;
        for (int k = 0; k < ShapeTrack.EXTINCTIONS.length; k++) if (o[ShapeTrack.EXTINCTIONS[k]] > 0) mask |= 1 << k;
        return mask;
    }

    /** How far the drawn parts with extinction reach past the drawn box, m (the shader's own extents of each part). */
    static double outside(float[] o) {
        double[] lo = {o[40], o[41], o[42]}, hi = {o[44], o[45], o[46]};
        double worst = 0;
        if (o[6] > 0) {
            double amp = 0.32 * o[11] / 0.55, r = (1 + amp) * o[3], rv = (1 + amp) * o[4];
            double[] e = {r + 1.5 * Math.abs(o[8]), rv, r + 1.5 * Math.abs(o[9])};
            for (int i = 0; i < 3; i++) worst = Math.max(worst, Math.max(lo[i] - (o[i] - e[i]), o[i] + e[i] - hi[i]));
        }
        if (o[19] > 0) {
            double rm = Math.max(o[15], o[48]);
            for (int i = 0; i < 3; i++)
                worst = Math.max(worst, Math.max(lo[i] - (Math.min(o[12 + i], o[16 + i]) - rm), Math.max(o[12 + i], o[16 + i]) + rm - hi[i]));
        }
        for (int k = 0; k < 2; k++) {
            int c = k == 0 ? 20 : 52;
            if (!(o[c + 5] > 0)) continue;
            double[] e = {o[c + 3], o[c + 4], o[c + 3]};
            for (int i = 0; i < 3; i++) {
                // mirrored below the base down to its floor (texel 12.z, 12.w)
                double bottom = i == 1 ? Math.max(o[c + 1] - e[1], Math.min(o[c + 1], o[50 + k])) : o[c + i] - e[i];
                worst = Math.max(worst, Math.max(lo[i] - bottom, o[c + i] + e[i] - hi[i]));
            }
        }
        return worst;
    }

    /**
     * A cloud drawn at 60 frames/s, then hidden for a while (a minimized window: the compositor holds its buffer swaps or lets one
     * through a second): the first frame after it is the model's shape at the present age, and so is every frame after
     * it. Measure: the largest float difference from the model over the cap radius in the 5 s after the gap; a track
     * moving from the shape last drawn toward the present over its next rebuilds plays the hidden time as a
     * fast-forward (0.72 of the cap radius off after a 10 s gap).
     */
    @Test
    void aTrackNoFrameDrewShowsThePresentAtOnce() {
        for (WeaponType w : new WeaponType[]{WeaponType.DRONE, WeaponType.MISSILE}) {
            CloudModel m = new CloudModel(BlastSource.of(w, false), CloudModel.Air.STANDARD, false, 0, GroundDust.Ground.uniform(0, 1));
            float[] c = {0.8f, 0.75f, 0.7f};
            ShapeTrack.Model model = (age, out) -> HeroShape.write(m, age, c, c, c, 7, true, HeroShape.SKIRT_FINE, out, 0);
            for (double[] gap : new double[][]{{1, 0}, {10, 0}, {60, 0}, {10, 1}, {60, 1}}) {
                double hidden = gap[0], rate = gap[1];
                ShapeTrack track = new ShapeTrack();
                float[] drawn = new float[ShapeTrack.FLOATS], want = new float[ShapeTrack.FLOATS];
                double t = 0.2;
                for (; t < 20; t += 1 / FPS) frame(track, t, m.life(), model, drawn);
                double back = t + hidden, worst = 0;
                if (rate > 0) for (double h = t + 1 / rate; h < back; h += 1 / rate) frame(track, h, m.life(), model, drawn);
                for (t = back; t < back + 5 && t < m.life() - 1; t += 1 / FPS) {
                    frame(track, t, m.life(), model, drawn);
                    assertTrue(model.write(t, want));
                    double r = Math.max(want[3], 1);
                    for (int i : WATCH) worst = Math.max(worst, Math.abs(drawn[i] - want[i]) / (i == 6 ? Math.max(want[6], 1e-9) : r));
                }
                assertTrue(worst < 0.02, String.format(Locale.ROOT, "%s, hidden %.0f s at %.0f frames/s: the drawn shape off the present by %.3f",
                        w, hidden, rate, worst));
            }
        }
    }

    /** One frame: the rebuild a frame makes when due (no starving), then the draw. */
    private static void frame(ShapeTrack track, double t, double life, ShapeTrack.Model model, float[] out) {
        double iv = ShapeTrack.interval(t);
        if (track.fresh(t) || track.overdue(t, iv) >= 0) track.rebuild(t, iv, life, model);
        track.draw(t, out, 0);
    }
}
