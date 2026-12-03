package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.layer.FxAtlas;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.SmokeGrid;
import ua.zentix.incoming.client.fx.smoke.SmokePreparation;
import ua.zentix.incoming.util.Stability;
import ua.zentix.incoming.warhead.GroundMaterial;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Client-thread smoke CPU per frame, the same fixture on any branch (bench1 pair: FxLayer +2 ms against main): 100 strikes of
 * SmokeRaidTest.Strike in a salvo, the game's preparation and the plan on its own thread, a do-nothing output. {@code PAIR_CPU=1}.
 */
class PairCpuProbe {
    static final class Nothing implements SmokePuffs.Out {
        int quads;

        @Override
        public void puff6(double dx, double dy, double dz, double halfA, double halfB, FxAtlas.Sprite sprite, float mix, float shade, float r, float g,
                          float b, float a) { quads++; }

        @Override
        public void puff6Flat(double dx, double dy, double dz, double halfA, double halfB, double soft, double angle, FxAtlas.Sprite sprite, float mix,
                              float shade, float r, float g, float b, float a) { quads++; }

        @Override
        public void veil(SmokePuffs.Veil veil, int light) {}

        @Override
        public boolean ribbon(double ax, double ay, double az, double halfA, float alphaA, int lightA, double bx, double by, double bz, double halfB,
                              float alphaB, int lightB, float r, float g, float b, float[] joint) { return true; }
    }

    static double mean(long[] a) { double s = 0; for (long v : a) s += v; return s / a.length / 1e6; }

    static double p95(long[] a) { long[] b = a.clone(); java.util.Arrays.sort(b); return b[(int) (0.95 * (b.length - 1))] / 1e6; }

    @Test
    void raid() throws Exception {
        Assumptions.assumeTrue(System.getenv("PAIR_CPU") != null);
        int frames = 900;
        double now = 100;
        CloudModel.Air air = new CloudModel.Air(Stability.STANDARD_N, 3, 1, 0.15, (int) Stability.D, 0.5);
        List<SmokeGrid.Source> sources = new ArrayList<>();
        double golden = Math.PI * (3 - Math.sqrt(5));
        for (int i = 0; i < 100; i++) {
            double r = 120 * Math.sqrt((i + 0.5) / 100), a = i * golden;
            sources.add(new SmokeRaidTest.Strike(air, i % 3 == 2 ? GroundMaterial.STONE : GroundMaterial.DIRT, r * Math.cos(a), r * Math.sin(a),
                    now - 3 - 1.5 * (99 - i), 1000L + i));
        }
        SmokePreparation prep = new SmokePreparation();
        SmokePuffs.planner(SmokePuffs.worker());
        SmokePuffs.reset();
        FarFlightView.reset();
        long[] prepT = new long[frames], flushT = new long[frames];
        int quads = 0;
        jdk.jfr.Recording rec = new jdk.jfr.Recording(jdk.jfr.Configuration.getConfiguration("profile"));
        rec.enable("jdk.ExecutionSample").withPeriod(java.time.Duration.ofMillis(1));
        java.nio.file.Path file = java.nio.file.Files.createTempFile("paircpu", ".jfr");
        String me = Thread.currentThread().getName();
        try {
            for (int k = -120; k < frames; k++) {
                if (k == 0) rec.start();
                double seconds = now + k / 60.0;
                FarView view = SmokeFillTest.view(new Vec3(-260, 25, 0), new Vector3f(1, -0.02f, 0));
                Nothing out = new Nothing();
                FarFlightView.budget();
                long t0 = System.nanoTime();
                ua.zentix.incoming.client.fx.smoke.PreparationAccess.draw(prep, new ArrayList<>(sources), seconds, -260, 25, 0, b -> true,
                        (s, at) -> SmokePuffs.sink(view, out, s, at), System::nanoTime);
                long t1 = System.nanoTime();
                SmokePuffs.flush();
                long t2 = System.nanoTime();
                if (k >= 0) { prepT[k] = t1 - t0; flushT[k] = t2 - t1; quads += out.quads; }
            }
            rec.stop();
            rec.dump(file);
        } finally {
            SmokePuffs.planner(null);
            SmokePuffs.reset();
            FarFlightView.reset();
        }
        System.out.printf(Locale.ROOT, "PAIRCPU preparation mean %.3f ms p95 %.3f | flush mean %.3f ms p95 %.3f | sum %.3f | quads/frame %.0f%n",
                mean(prepT), p95(prepT), mean(flushT), p95(flushT),
                mean(prepT) + mean(flushT), quads / (double) frames);
    
        java.util.Map<String, Integer> total = new java.util.HashMap<>(), self = new java.util.HashMap<>(), hyp = new java.util.HashMap<>();
        int n = 0;
        for (jdk.jfr.consumer.RecordedEvent ev : jdk.jfr.consumer.RecordingFile.readAllEvents(file)) {
            if (!ev.getEventType().getName().equals("jdk.ExecutionSample")) continue;
            var th = ev.getThread("sampledThread");
            if (th == null || !me.equals(th.getJavaName()) || ev.getStackTrace() == null) continue;
            n++;
            java.util.Set<String> seen = new java.util.HashSet<>();
            var fr = ev.getStackTrace().getFrames();
            self.merge(fr.get(0).getMethod().getType().getName() + "." + fr.get(0).getMethod().getName(), 1, Integer::sum);
            for (int q = 0; q < fr.size() - 1; q++) if (fr.get(q).getMethod().getName().equals("hypot") && !fr.get(q + 1).getMethod().getName().equals("hypot")) {
                hyp.merge(fr.get(q + 1).getMethod().getType().getName() + "." + fr.get(q + 1).getMethod().getName() + ":" + fr.get(q + 1).getLineNumber(), 1, Integer::sum);
                break;
            }
            for (var f : ev.getStackTrace().getFrames()) {
                String m = f.getMethod().getType().getName().replace("ua.zentix.incoming.client.", "") + "." + f.getMethod().getName();
                if (seen.add(m)) total.merge(m, 1, Integer::sum);
            }
        }
        int all = n;
        System.out.println("PAIRCPU samples " + n);
        self.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(15)
                .forEach(e -> System.out.printf(Locale.ROOT, "PAIRCPU self %5.1f %% %s%n", 100.0 * e.getValue() / all, e.getKey()));
        hyp.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(8)
                .forEach(e -> System.out.printf(Locale.ROOT, "PAIRCPU hypot from %5.1f %% %s%n", 100.0 * e.getValue() / all, e.getKey()));
        total.entrySet().stream().filter(e -> e.getKey().startsWith("f")).sorted((a, b) -> b.getValue() - a.getValue()).limit(40)
                .forEach(e -> System.out.printf(Locale.ROOT, "PAIRCPU %5.1f %% %s%n", 100.0 * e.getValue() / all, e.getKey()));
    }
}
