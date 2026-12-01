package ua.zentix.incoming.client.far;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.GroundDust;
import ua.zentix.incoming.client.fx.smoke.HeroShape;
import ua.zentix.incoming.strike.WeaponType;

import java.util.Locale;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A fullvol cloud frame to frame (60 frames/s) with starved rebuilds (a raid's budget: a due shape waits a random 0–20
 * frames): the drawn cap, stem and skirt move without steps. Measure: the largest frame-to-frame second difference
 * |x(f) − (x(f−1) + x(f+1)) / 2| of the cap centre, cap radius, stem top and the box, over the cap radius; a rebuild that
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
            int frames = (int) (Math.min(m.life, 120) * FPS);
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
                        track.rebuild(t, 0, m.life, (age, out) -> { System.arraycopy(n, 0, out, 0, n.length); return true; });
                    }
                    double span = lt[1] - lt[0], u = lab[0] == null || !(span > 0) ? 0 : Math.min(t - lt[1], 3 * Math.max(ShapeTrack.interval(lt[1]), 0.05)) / span;
                    for (int i = 0; i < ShapeTrack.FLOATS; i++) drawn[f][i] = (float) (lab[1][i] + (lab[0] == null ? 0 : (lab[1][i] - lab[0][i]) * u));
                    ok[f] = true;
                    continue;
                }
                if (go) {
                    wait = -1;
                    if (!track.rebuild(t, iv, m.life, model)) continue;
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
                // lengths over the cap radius, the cap's extinction over its peak; less the model's own largest within ±3 frames
                double r = Math.max(drawn[f][3], 1);
                for (int q : WATCH) {
                    double n = q == 6 ? sigmaPeak : r, d2 = Math.abs(drawn[f][q] - (drawn[f - 1][q] + drawn[f + 1][q]) / 2) / n, m2 = 0;
                    for (int g = f - 3; g <= f + 3; g++)
                        if (rawOk[g - 1] && rawOk[g] && rawOk[g + 1]) m2 = Math.max(m2, Math.abs(raw[g][q] - (raw[g - 1][q] + raw[g + 1][q]) / 2) / n);
                    if (d2 - m2 > worst) { worst = d2 - m2; at = 0.2 + f / FPS; which = q; own = m2; }
                }
            }
            System.out.printf(Locale.ROOT, "shape track %s: worst frame second difference over the model's own %.4f (float %d at %.2f s, the model's %.4f)%n", w, worst, which, at, own);
            assertTrue(worst < 0.1, w + ": a frame steps the drawn shape by " + worst + " (float " + which + " at " + at + " s)");
        }
    }
}
