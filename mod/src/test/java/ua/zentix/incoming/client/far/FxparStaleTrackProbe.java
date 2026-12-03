package ua.zentix.incoming.client.far;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.GroundDust;
import ua.zentix.incoming.client.fx.smoke.HeroShape;
import ua.zentix.incoming.strike.WeaponType;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Independent review (fxpar) probe: a volume track that was not drawn for a while (the volume off during a resource reload or
 * the GPU watchdog, {@code FarBlasts.heroesLost} keeps the tracks; a cloud out of every slot and past the haze's grid in a raid
 * above {@code VOL_MAX}) resumes from its stale drawn shape. {@code FarBlasts.volShape} rebuilds it only when overdue, and
 * {@link ShapeTrack#rebuild} then starts from what {@code draw} gives (the old target extrapolated at most two spans, then held)
 * and eases toward the model over up to {@code LEAD_MAX} intervals (4 × 4 % of the age). Measure: the drawn cap radius at
 * re-entry and how long it stays more than 10 % off the model's.
 */
class FxparStaleTrackProbe {
    @Test
    void resumedTrackDrawsTheModelsShape() {
        CloudModel m = new CloudModel(BlastSource.of(WeaponType.DRONE, false), CloudModel.Air.STANDARD, false, 0, GroundDust.Ground.uniform(0, 1));
        float[] c = {0.8f, 0.75f, 0.7f};
        ShapeTrack.Model model = (age, out) -> HeroShape.write(m, age, c, c, c, 7, true, HeroShape.SKIRT_FINE, out, 0);
        ShapeTrack track = new ShapeTrack();
        double fps = 60, gapFrom = 8, gapTo = 28;
        float[] drawn = new float[ShapeTrack.FLOATS], truth = new float[ShapeTrack.FLOATS];
        double worstAtEntry = 0, offFor = 0;
        boolean entered = false;
        for (int f = 0; f < 40 * fps; f++) {
            double t = 0.2 + f / fps;
            if (t > gapFrom && t < gapTo) continue; // not drawn: no slot, or the volume off
            double iv = ShapeTrack.interval(t);
            // as FarBlasts.volShape with a free budget (volGo every frame)
            if (track.fresh(t) || track.overdue(t, iv) >= 0) track.rebuild(t, iv, m.life, model);
            if (track.empty()) continue;
            track.draw(t, drawn, 0);
            if (!model.write(t, truth)) continue;
            double err = Math.abs(drawn[3] - truth[3]) / Math.max(truth[3], 1);
            if (t >= gapTo && !entered) {
                entered = true;
                worstAtEntry = err;
                System.out.printf(Locale.ROOT, "fxpar stale track: at re-entry %.2f s drawn cap R %.1f m, model %.1f m (%.0f %% off)%n", t, drawn[3], truth[3], 100 * err);
            }
            if (t >= gapTo && err > 0.10) offFor += 1 / fps;
        }
        System.out.printf(Locale.ROOT, "fxpar stale track: more than 10 %% off for %.2f s after re-entry%n", offFor);
        assertTrue(worstAtEntry < 0.10, "a resumed track draws a stale cap " + Math.round(100 * worstAtEntry) + " % off the model's");
    }
}
