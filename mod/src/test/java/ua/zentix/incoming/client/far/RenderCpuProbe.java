package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.smoke.SmokeGrid;
import ua.zentix.incoming.client.fx.smoke.SmokePreparation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Client-thread CPU of the smoke per frame on the 100-strike raid (bench1: FxLayer +2.0–2.3 ms render-thread CPU against main at
 * the same quad count): the game's preparation (snapshot replay with extrapolation) and {@code SmokePuffs.flush} (seal, hand-over,
 * the recording drawn), the plan on its own thread as in the game. Prints mean and p95 per phase and the client thread's
 * hottest frames from a JFR recording. {@code RENDER_CPU=1}.
 */
class RenderCpuProbe {
    @Test
    void raid() throws Exception {
        Assumptions.assumeTrue(System.getenv("RENDER_CPU") != null);
        int frames = Integer.parseInt(System.getenv().getOrDefault("RENDER_CPU_FRAMES", "900"));
        double now = 100;
        List<SmokeGrid.Source> sources = SmokeJitterTest.strikes(100, now);
        SmokePreparation prep = new SmokePreparation();
        SmokePuffs.planner(SmokePuffs.worker());
        SmokePuffs.reset();
        FarFlightView.reset();
        long[] prepT = new long[frames], flushT = new long[frames];
        jdk.jfr.Recording rec = new jdk.jfr.Recording(jdk.jfr.Configuration.getConfiguration("profile"));
        rec.enable("jdk.ExecutionSample").withPeriod(java.time.Duration.ofMillis(1));
        java.nio.file.Path file = java.nio.file.Files.createTempFile("rendercpu", ".jfr");
        String me = Thread.currentThread().getName();
        try {
            for (int k = -120; k < frames; k++) {
                if (k == 0) rec.start();
                double seconds = now + k / SmokeJitterTest.FPS;
                FarView view = SmokeJitterTest.view(SmokeJitterTest.Camera.STILL, Math.max(k, 0));
                SmokeJitterTest.Frames out = new SmokeJitterTest.Frames(view);
                FarFlightView.budget();
                Vec3 e = view.camera();
                long t0 = System.nanoTime();
                ua.zentix.incoming.client.fx.smoke.PreparationAccess.draw(prep, new ArrayList<>(sources), seconds, e.x, e.y, e.z, b -> true,
                        (s, at) -> SmokePuffs.sink(view, out, s, at), System::nanoTime);
                long t1 = System.nanoTime();
                SmokePuffs.flush();
                long t2 = System.nanoTime();
                if (k >= 0) { prepT[k] = t1 - t0; flushT[k] = t2 - t1; }
            }
            rec.stop();
            rec.dump(file);
        } finally {
            SmokePuffs.planner(null);
            SmokePuffs.reset();
            FarFlightView.reset();
        }
        System.out.printf(Locale.ROOT, "RENDERCPU preparation mean %.3f ms p95 %.3f | flush mean %.3f ms p95 %.3f | sum mean %.3f%n", mean(prepT), p95(prepT),
                mean(flushT), p95(flushT), mean(prepT) + mean(flushT));
        Map<String, Integer> self = new HashMap<>(), total = new HashMap<>();
        int samples = 0;
        for (jdk.jfr.consumer.RecordedEvent ev : jdk.jfr.consumer.RecordingFile.readAllEvents(file)) {
            if (!ev.getEventType().getName().equals("jdk.ExecutionSample")) continue;
            var thread = ev.getThread("sampledThread");
            if (thread == null || !me.equals(thread.getJavaName())) continue;
            var st = ev.getStackTrace();
            if (st == null || st.getFrames().isEmpty()) continue;
            samples++;
            var f0 = st.getFrames().get(0).getMethod();
            self.merge(f0.getType().getName() + "." + f0.getName(), 1, Integer::sum);
            java.util.Set<String> seen = new java.util.HashSet<>();
            for (var f : st.getFrames()) {
                String n = f.getMethod().getType().getName() + "." + f.getMethod().getName();
                if (n.contains("ua.zentix") && seen.add(n)) total.merge(n, 1, Integer::sum);
            }
        }
        System.out.println("RENDERCPU samples " + samples);
        int fs = samples;
        self.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(25)
                .forEach(x -> System.out.printf(Locale.ROOT, "RENDERCPU self %5.1f %% %s%n", 100.0 * x.getValue() / fs, x.getKey()));
        total.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(35)
                .forEach(x -> System.out.printf(Locale.ROOT, "RENDERCPU total %5.1f %% %s%n", 100.0 * x.getValue() / fs, x.getKey()));
    }

    static double mean(long[] a) {
        double s = 0;
        for (long v : a) s += v;
        return s / a.length / 1e6;
    }

    static double p95(long[] a) {
        long[] b = a.clone();
        java.util.Arrays.sort(b);
        return b[(int) (0.95 * (b.length - 1))] / 1e6;
    }
}
