package ua.zentix.incoming.client.far;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Fifth review round of the screen grid's carve ({@code hero.glsl heroCarve} + {@code heroGridTo}, mirrored by {@link CarveMirror}).
 * {@link ScreenGridCarveFuzzTest} draws its crossings log-uniform over 20-2520 m and its near crossings anywhere: few rays hold many
 * crossings of one depth group on both sides of a near crossing. A raid's ray does: its smoke is one cluster a few hundred metres
 * deep (clouds, fire plumes, spread haze), the near (ray-marched) volumes are the largest of that same cluster, so they sit inside
 * it, and a summary of the grid crossings by depth (moments drawn even over their mean ± √3σ) put them on the wrong side of the
 * near crossing.
 */
class ScreenGridRev5ProbeTest {
    /**
     * A ray across a raid through two near (ray-marched) clouds, entered at 470 m and 1090 m, and eight grid clouds of one depth
     * group (group 3: 304-2048 m view depth): four 400-460 m (own = blur = 0.25 each), four 1100-1200 m. The stretches are the near
     * crossings' entries (heroSetup's heroGridTo). The records are the first three; the fourth front cloud and the four behind are
     * one group's moments, mean 1005 m, drawn even over about 500-1510 m: the clear air between the near clouds is drawn with 0.73
     * of optical depth (a grey veil over the second near cloud wherever the first lets it through), the front stretch 0.10 too
     * clear. Truth between them 1.000.
     */
    @Test
    void aGroupSplitByANearCloudLeavesTheGapClear() throws IOException {
        CarveMirror m = new CarveMirror();
        List<CarveMirror.Vol> vols = new ArrayList<>();
        for (int i = 0; i < 4; i++) vols.add(new CarveMirror.Vol(400 + 15 * i, 412 + 15 * i, 0.25, 0.25, 0.25));
        for (int i = 0; i < 4; i++) vols.add(new CarveMirror.Vol(1100 + 25 * i, 1120 + 25 * i, 0.25, 0.25, 0.25));
        double entry = 470, next = 1090, scene = 3000;
        m.carve(vols, scene, entry, next);
        double front = m.gridTo(0, entry), frontTrue = Math.exp(-CarveMirror.truth(vols, 0, entry));
        double gap = m.gridTo(entry, next), gapTrue = Math.exp(-CarveMirror.truth(vols, entry, next));
        double back = m.gridTo(next, scene), backTrue = Math.exp(-CarveMirror.truth(vols, next, scene));
        System.out.printf(Locale.ROOT, "a group split by a near cloud: in front drawn %.3f, true %.3f; the gap %.3f, true %.3f; behind %.3f,"
                + " true %.3f (carved %b, stopped %b)%n", front, frontTrue, gap, gapTrue, back, backTrue, m.on, m.stopped);
        assertTrue(m.on && !m.stopped, "carved, not stopped");
        assertTrue(Math.abs(gap - gapTrue) <= 0.05 && Math.abs(front - frontTrue) <= 0.05, String.format(Locale.ROOT,
                "the gap between near clouds drawn %.3f for %.3f, in front %.3f for %.3f", gap, gapTrue, front, frontTrue));
    }

    /**
     * Random raid rays: 4-30 crossings in one cluster [d, d·(1.5..4)] (d 40-600 m: inside a raid, at its edge, across it), the
     * random fuzz's kinds and depths, and 1-3 near crossings inside the cluster (the near volumes are the raid's largest clouds).
     * The same bound on the worst stretch as the random fuzz (p99 0.06 over rays the walk saw whole).
     */
    @Test
    void raidRaysKeepEachStretch() throws IOException {
        CarveMirror m = new CarveMirror();
        Random random = new Random(20261203);
        List<Double> free = new ArrayList<>(), stopped = new ArrayList<>();
        for (int ray = 0; ray < 20000; ray++) {
            int count = 4 + random.nextInt(27);
            double d = 40 + random.nextDouble() * 560, far = d * (1.5 + 2.5 * random.nextDouble());
            List<CarveMirror.Vol> vols = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                double a = d + random.nextDouble() * (far - d), b = a + 10 + random.nextDouble() * 0.3 * a;
                double blur, own;
                switch (random.nextInt(4)) {
                    case 0 -> {
                        blur = 0.05 + random.nextDouble() * 0.6;
                        own = 0;
                    }
                    case 1 -> {
                        blur = 0.003 + random.nextDouble() * 0.027;
                        own = blur;
                    }
                    default -> {
                        blur = 0.05 + random.nextDouble() * 0.8;
                        own = blur * (0.3 + 1.4 * random.nextDouble());
                    }
                }
                double scale = Math.min(1, 4.0 / count);
                vols.add(new CarveMirror.Vol(a, b, blur * scale, own * scale, blur * scale));
            }
            double scene = 4000;
            double[] cuts = new double[3 + random.nextInt(3)];
            cuts[cuts.length - 1] = scene;
            for (int k = 1; k < cuts.length - 1; k++) cuts[k] = d + random.nextDouble() * (far - d);
            Arrays.sort(cuts);
            m.carve(vols, scene, Arrays.copyOfRange(cuts, 1, cuts.length - 1));
            if (!m.on) continue;
            double worst = 0;
            for (int k = 0; k + 1 < cuts.length; k++) {
                double drawn = m.gridTo(cuts[k], cuts[k + 1]);
                double truth = Math.exp(-ScreenGridCarveFuzzTest.truthSeen(m, vols, cuts[k], cuts[k + 1]));
                worst = Math.max(worst, Math.abs(drawn - truth));
            }
            (m.stopped ? stopped : free).add(worst);
        }
        double p90 = ScreenGridCarveFuzzTest.percentile(free, 0.9), p99 = ScreenGridCarveFuzzTest.percentile(free, 0.99);
        System.out.printf(Locale.ROOT, "raid rays: %d carved whole, worst stretch error p90 %.3f, p99 %.3f, max %.3f; %d stopped, p99 %.3f%n",
                free.size(), p90, p99, ScreenGridCarveFuzzTest.percentile(free, 1), stopped.size(),
                ScreenGridCarveFuzzTest.percentile(stopped, 0.99));
        assertTrue(p99 <= 0.06, String.format(Locale.ROOT, "stretch error over raid rays the walk saw whole: p99 %.3f", p99));
    }

    /**
     * heroMoments/heroMomentShare in float32 (the shader's precision) at the grid's farthest slicing (16 km): the second moment's
     * cancellation (m.z / m.x − mean²) against double. A lone 20 m crossing at 12 km and three crossings spread over 11-14 km.
     */
    @Test
    void momentsHoldAtSixteenKilometres() {
        float[][] cases = {{12000, 12020}, {11000, 11040, 12500, 12530, 13900, 13960}};
        for (float[] spans : cases) {
            float m0 = 0, m1 = 0, m2 = 0;
            double[] md = new double[3];
            for (int i = 0; i < spans.length; i += 2) {
                float a = spans[i], b = spans[i + 1], c = 0.5f * (a + b), h = b - a, dd = 0.37f;
                m0 += dd;
                m1 += dd * c;
                m2 += dd * (c * c + h * h / 12f);
                CarveMirror.moments(md, dd, a, b);
            }
            float mean = m1 / m0, var = m2 / m0 - mean * mean;
            float reach = (float) Math.sqrt(3f * Math.max(var, 0f)) + 0.5f;
            double meanD = md[1] / md[0], reachD = Math.sqrt(3 * Math.max(md[2] / md[0] - meanD * meanD, 0)) + 0.5;
            System.out.printf(Locale.ROOT, "moments at 16 km: reach float %.2f m, double %.2f m (variance float %.1f, double %.1f)%n",
                    reach, reachD, var, md[2] / md[0] - meanD * meanD);
            assertTrue(Math.abs(reach - reachD) <= Math.max(10, 0.1 * reachD), "moment reach in float32 within 10 m or 10 %");
        }
    }
}
