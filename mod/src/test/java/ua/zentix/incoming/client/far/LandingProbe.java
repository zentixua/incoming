package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.SmokeGrid;
import ua.zentix.incoming.client.fx.smoke.SmokePreparation;
import ua.zentix.incoming.util.Stability;
import ua.zentix.incoming.warhead.GroundMaterial;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The landing moment (bench2 "100-hit": 100 strikes landing within half a second): the first 5 s after it at 60 frames/s, the same
 * fixture on any branch. Per second: client-thread time (preparation, flush), the plan's floor and fill (screens) and its items, and
 * JFR CPU of the client thread and the plan thread by method. {@code LANDING=1}; {@code LANDING_EYE} "x,y,z".
 */
class LandingProbe {
    @Test
    void landing() throws Exception {
        Assumptions.assumeTrue(System.getenv("LANDING") != null);
        double now = 100;
        CloudModel.Air air = new CloudModel.Air(Stability.STANDARD_N, 3, 1, 0.15, (int) Stability.D, 0.5);
        List<SmokeGrid.Source> sources = new ArrayList<>();
        double golden = Math.PI * (3 - Math.sqrt(5));
        java.util.Random rnd = new java.util.Random(5);
        for (int i = 0; i < 100; i++) {
            double r = 120 * Math.sqrt((i + 0.5) / 100), a = i * golden;
            sources.add(new SmokeRaidTest.Strike(air, i % 3 == 2 ? GroundMaterial.STONE : GroundMaterial.DIRT, r * Math.cos(a), r * Math.sin(a),
                    now - Double.parseDouble(System.getenv().getOrDefault("LANDING_AGE", "0")) + 0.5 * rnd.nextDouble(), 1000L + i));
        }
        String[] e = System.getenv().getOrDefault("LANDING_EYE", "-260,25,0").split(",");
        Vec3 eye = new Vec3(Double.parseDouble(e[0]), Double.parseDouble(e[1]), Double.parseDouble(e[2]));
        SmokePreparation prep = new SmokePreparation();
        SmokePuffs.planner(SmokePuffs.worker());
        SmokePuffs.reset();
        FarFlightView.reset();
        int frames = 300;
        double[][] sec = new double[5][6];
        jdk.jfr.Recording rec = new jdk.jfr.Recording(jdk.jfr.Configuration.getConfiguration("profile"));
        rec.enable("jdk.ExecutionSample").withPeriod(java.time.Duration.ofMillis(1));
        java.nio.file.Path file = java.nio.file.Files.createTempFile("landing", ".jfr");
        String me = Thread.currentThread().getName();
        try {
            rec.start();
            for (int k = 0; k < frames; k++) {
                double seconds = now + k / 60.0;
                FarView view = SmokeFillTest.view(eye, new Vector3f((float) -eye.x, (float) (20 - eye.y) * 0.02f, (float) -eye.z));
                PairCpuProbe.Nothing out = new PairCpuProbe.Nothing();
                FarFlightView.budget();
                long t0 = System.nanoTime();
                ua.zentix.incoming.client.fx.smoke.PreparationAccess.draw(prep, new ArrayList<>(sources), seconds, eye.x, eye.y, eye.z, b -> true,
                        (s, at) -> SmokePuffs.sink(view, out, s, at), System::nanoTime);
                long t1 = System.nanoTime();
                SmokePuffs.flush();
                long t2 = System.nanoTime();
                double[] s = sec[k / 60];
                s[0] += (t1 - t0) / 1e6 / 60;
                s[1] += (t2 - t1) / 1e6 / 60;
                s[2] += SmokePuffs.lastFloor() / 60;
                s[3] += SmokePuffs.lastFill() / 60;
                s[4] += SmokePuffs.lastItems() / 60.0;
                s[5] += out.quads / 60.0;
            }
            rec.stop();
            rec.dump(file);
        } finally {
            SmokePuffs.planner(null);
            SmokePuffs.reset();
            FarFlightView.reset();
        }
        for (int i = 0; i < 5; i++)
            System.out.printf(Locale.ROOT, "LANDING %d-%d s: preparation %.3f ms, flush %.3f ms, floor %.1f, fill %.1f screens, items %.0f, quads %.0f%n", i, i + 1,
                    sec[i][0], sec[i][1], sec[i][2], sec[i][3], sec[i][4], sec[i][5]);
        java.util.Map<String, java.util.Map<String, Integer>> by = new java.util.HashMap<>();
        java.util.Map<String, Integer> samples = new java.util.HashMap<>();
        for (jdk.jfr.consumer.RecordedEvent ev : jdk.jfr.consumer.RecordingFile.readAllEvents(file)) {
            if (!ev.getEventType().getName().equals("jdk.ExecutionSample") || ev.getStackTrace() == null) continue;
            var th = ev.getThread("sampledThread");
            if (th == null) continue;
            String t = me.equals(th.getJavaName()) ? "client" : "Incoming Smoke".equals(th.getJavaName()) ? "plan" : null;
            if (t == null) continue;
            samples.merge(t, 1, Integer::sum);
            java.util.Set<String> seen = new java.util.HashSet<>();
            for (var f : ev.getStackTrace().getFrames()) {
                String m = f.getMethod().getType().getName().replace("ua.zentix.incoming.client.", "") + "." + f.getMethod().getName();
                if (m.startsWith("f") && seen.add(m)) by.computeIfAbsent(t, x -> new java.util.HashMap<>()).merge(m, 1, Integer::sum);
            }
        }
        for (String t : new String[]{"client", "plan"}) {
            int n = samples.getOrDefault(t, 0);
            System.out.printf(Locale.ROOT, "LANDING %s samples %d (%.0f ms of CPU over the 5 s)%n", t, n, (double) n);
            by.getOrDefault(t, java.util.Map.of()).entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(30)
                    .forEach(x -> System.out.printf(Locale.ROOT, "LANDING %s %5.1f %% %s%n", t, 100.0 * x.getValue() / Math.max(n, 1), x.getKey()));
        }
    }
}
