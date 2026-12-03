package ua.zentix.incoming.client.far;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Fourth review round of the screen grid's carve ({@code hero.glsl heroCarve} + {@code heroGridTo}, mirrored by {@link CarveMirror}):
 * cases the round-3 probes do not cover. The residual's gains are one number for the whole ray in front of the stop and one past
 * it, so a crossing whose billows miss the ray keeps its blur wherever the residual is split (a near crossing) or wherever the walk
 * did not subtract it (a crossing from an earlier bin whose span runs past the stop).
 */
class ScreenGridRev4ProbeTest {
    static double s(int bin) {
        return CarveMirror.boundary(bin * CarveMirror.PER_BIN) / CarveMirror.AXIS;
    }

    static List<CarveMirror.Vol> gaps(int count) {
        List<CarveMirror.Vol> v = new ArrayList<>();
        for (int i = 0; i < count; i++) v.add(new CarveMirror.Vol(30 + 15 * i, 40 + 15 * i, 0.04, 0, 0.04));
        return v;
    }

    /**
     * A cloud's margin (envelope on the ray, no billows: own 0, cells' blur 0.5) taken in bin 11 whose span runs past the start of
     * bin 12, where GRID_ENVELOPED stops the walk (fifteen thin gaps in front, the margin the sixteenth, a 0.1-deep volume in bin 12
     * the stop). Only the stop bin's walked crossings have their excess blur taken out of the residual past the stop: the margin's
     * blur past it stays (a halo). Truth 0.905.
     */
    @Test
    void anEarlierBinsMarginRunningPastTheStopKeepsNoHalo() throws IOException {
        CarveMirror m = new CarveMirror();
        double s11 = s(11), s12 = s(12);
        List<CarveMirror.Vol> vols = gaps(m.envelopedMost - 1);
        vols.add(new CarveMirror.Vol(s12 - 40, s12 + 40, 0.5, 0, 0.5));
        vols.add(new CarveMirror.Vol(s12 + 30, s12 + 90, 0.1, 0.1, 0.1));
        assertTrue(vols.get(vols.size() - 2).bin() == 11 && s12 - 40 > s11, "the margin is taken in bin 11");
        double[] r = m.whole(vols, 2000);
        System.out.printf(Locale.ROOT, "earlier bin's margin past the stop: drawn %.3f, true %.3f (stopped %b, stop at %.0f m)%n", r[0], r[1],
                m.stopped, m.stopZ / CarveMirror.AXIS);
        assertTrue(m.stopped, "the walk stops in bin 12");
        assertTrue(Math.abs(r[0] - r[1]) <= 0.05, String.format(Locale.ROOT, "halo past the stop: %.3f for %.3f", r[0], r[1]));
    }

    /**
     * A near (ray-marched) cloud at 500 m behind a grid cloud's margin (own 0, blur 0.5, 200-300 m) and in front of four grid
     * clouds (own = blur = 0.4 each); no stop. The fourth's own depth joins the residual, scaled by one gain over the whole front
     * residual, which spreads it as the residual lies: the margin's blur in front of the near cloud is drawn at 0.444 of itself (a
     * veil over the near cloud), the fourth cloud behind it short by as much. Truth in front 1.000.
     */
    @Test
    void aMarginInFrontOfANearCloudKeepsNoHalo() throws IOException {
        CarveMirror m = new CarveMirror();
        List<CarveMirror.Vol> vols = new ArrayList<>();
        vols.add(new CarveMirror.Vol(200, 300, 0.5, 0, 0.5));
        for (int i = 0; i < 4; i++) vols.add(new CarveMirror.Vol(700 + 100 * i, 760 + 100 * i, 0.4, 0.4, 0.4));
        double entry = 500, scene = 2000;
        m.carve(vols, scene, entry);
        double front = m.gridTo(0, entry), frontTrue = Math.exp(-CarveMirror.truth(vols, 0, entry));
        double back = m.gridTo(entry, scene), backTrue = Math.exp(-CarveMirror.truth(vols, entry, scene));
        System.out.printf(Locale.ROOT, "margin in front of a near cloud, four grid clouds behind: in front drawn %.3f, true %.3f; behind %.3f, true %.3f"
                + " (carved %b, stopped %b)%n", front, frontTrue, back, backTrue, m.on, m.stopped);
        assertTrue(m.on && !m.stopped, "carved, not stopped");
        assertTrue(Math.abs(front - frontTrue) <= 0.05 && Math.abs(back - backTrue) <= 0.05, String.format(Locale.ROOT,
                "halo in front of a near cloud: %.3f for %.3f in front, %.3f for %.3f behind", front, frontTrue, back, backTrue));
    }

    /**
     * The stop's bin: a margin (own 0, blur 0.5) the walk saw in it, a near cloud behind the margin, an unseen grid cloud (own =
     * blur = 1) behind the near cloud where the walk stops (GRID_ENVELOPED, fifteen thin gaps in front). The margin's excess blur
     * comes out of the residual past the stop by one gain, spread over the whole of it: in front of the near cloud the margin is
     * drawn at two thirds of itself, behind it the unseen cloud at two thirds. Truth: 1.000 in front, 0.368 behind.
     */
    @Test
    void aStopBinsMarginInFrontOfANearCloudKeepsNoHalo() throws IOException {
        CarveMirror m = new CarveMirror();
        double s12 = s(12);
        List<CarveMirror.Vol> vols = gaps(m.envelopedMost - 1);
        vols.add(new CarveMirror.Vol(s12 + 10, s12 + 40, 0.5, 0, 0.5));
        vols.add(new CarveMirror.Vol(s12 + 80, s12 + 140, 1.0, 1.0, 1.0));
        double entry = s12 + 60, scene = 2000;
        m.carve(vols, scene, entry);
        double front = m.gridTo(0, entry), frontTrue = Math.exp(-CarveMirror.truth(vols, 0, entry));
        double back = m.gridTo(entry, scene), backTrue = Math.exp(-CarveMirror.truth(vols, entry, scene));
        System.out.printf(Locale.ROOT, "stop bin's margin in front of a near cloud: in front drawn %.3f, true %.3f; behind %.3f, true %.3f"
                + " (carved %b, stopped %b)%n", front, frontTrue, back, backTrue, m.on, m.stopped);
        assertTrue(m.on && m.stopped, "carved and stopped");
        assertTrue(Math.abs(front - frontTrue) <= 0.05 && Math.abs(back - backTrue) <= 0.05, String.format(Locale.ROOT,
                "halo in front of a near cloud past a stop: %.3f for %.3f in front, %.3f for %.3f behind", front, frontTrue, back, backTrue));
    }
}
