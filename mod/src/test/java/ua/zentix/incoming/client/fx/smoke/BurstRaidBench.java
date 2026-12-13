package ua.zentix.incoming.client.fx.smoke;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.client.fx.probe.Guide;
import ua.zentix.incoming.client.fx.probe.PuffLedger;
import ua.zentix.incoming.strike.WeaponType;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Smoke-options kill gate 2 (section 9): the ledger worker's CPU in the burst raid (300 strikes within 10 s over a 300 m
 * town), on a real CPU. Wall time, so a bench and not a CI test: {@code INCOMING_BENCH=1 ./gradlew test --tests '*BurstRaidBench'}.
 * The client thread's guide sampling is timed apart (it is not the worker's); with {@code INCOMING_PROFILE=1} a 1 ms stack
 * sampler records where that sampling's time goes (self and inclusive shares of the methods it runs).
 */
@EnabledIfEnvironmentVariable(named = "INCOMING_BENCH", matches = "1")
class BurstRaidBench {
    static final PuffLedger.Air AIR = (game, y, out) -> {
        double s = 5 * Math.pow(Math.max(1, y - 63) / 10, 0.15);
        out[0] = s * 0.8;
        out[1] = s * 0.6;
    };

    record Strike(long id, long born, CloudModel model, Guide guide, Object[] paths) {}

    @Test
    void burstRaid() {
        int strikes = Integer.getInteger("bench.strikes", 300);
        double seconds = Double.parseDouble(System.getProperty("bench.seconds", "180"));
        Random rnd = new Random(7);
        WeaponType[] mix = {WeaponType.ROCKET, WeaponType.ROCKET, WeaponType.ROCKET, WeaponType.ROCKET, WeaponType.ROCKET,
                WeaponType.DRONE, WeaponType.DRONE, WeaponType.DRONE, WeaponType.MISSILE, WeaponType.MISSILE};
        List<Strike> all = new ArrayList<>();
        for (int i = 0; i < strikes; i++) {
            CloudModel m = new CloudModel(BlastSource.of(mix[i % mix.length], false), CloudModel.Air.STANDARD);
            double x = rnd.nextDouble() * 300, z = rnd.nextDouble() * 300;
            long born = Math.round(rnd.nextDouble() * 200);
            all.add(new Strike(i + 1, born, m, ProbeSeeds.guide(m, x, 64 + m.hob, z), new Object[2]));
        }
        all.sort((a, b) -> Long.compare(a.born, b.born));
        PuffLedger l = new PuffLedger(AIR);
        int added = 0;
        long ticks = Math.round(seconds * 20);
        double[] workerPerSecond = new double[(int) Math.ceil(seconds) + 1];
        double[] samplePerSecond = new double[workerPerSecond.length];
        List<Double> stepMs = new ArrayList<>();
        int peakPuffs = 0;
        long steps = 0;
        float[] snap = new float[0];
        // warm the JIT on a throwaway strike
        for (int w = 0; w < 3; w++) {
            CloudModel m = new CloudModel(BlastSource.of(WeaponType.MISSILE, false), CloudModel.Air.STANDARD);
            Guide g = ProbeSeeds.guide(m, 0, 64, 0);
            while (!g.complete()) g.add(g.nextAge(), ProbeSeeds.sample(m, g.nextAge(), ProbeSeedsTest.LOOK, -m.hob));
            PuffLedger warm = new PuffLedger(AIR);
            warm.add(new PuffLedger.Seed(-1, 0, 0, 64, new double[0], g));
            warm.advanceTo(20 * 120);
        }
        Profile profile = "1".equals(System.getenv("INCOMING_PROFILE")) ? new Profile(Thread.currentThread()) : null;
        for (long now = 0; now <= ticks; now++) {
            int sec = (int) (now / 20);
            long t0 = System.nanoTime();
            while (added < all.size() && all.get(added).born <= now) {
                Strike s = all.get(added++);
                l.add(new PuffLedger.Seed(s.id, s.born, s.born, 64, new double[0], s.guide));
            }
            // the client thread: one sample ahead of each strike's age
            if (profile != null) profile.on = true;
            for (Strike s : all) {
                if (s.born > now || s.guide.complete()) continue;
                double age = (now - s.born) / 20.0;
                while (!s.guide.complete() && s.guide.nextAge() <= age + Guide.step(age))
                    s.guide.add(s.guide.nextAge(), ProbeSeeds.sample(s.model, s.guide.nextAge(), ProbeSeedsTest.LOOK, -s.model.hob, s.paths));
            }
            if (profile != null) profile.on = false;
            long t1 = System.nanoTime();
            steps += l.advanceTo(now);
            int n = l.puffs();
            if (snap.length < n * PuffLedger.STRIDE) snap = new float[n * PuffLedger.STRIDE * 2];
            l.snapshot(snap, new long[l.strikes()], now);
            long t2 = System.nanoTime();
            samplePerSecond[sec] += (t1 - t0) / 1e6;
            workerPerSecond[sec] += (t2 - t1) / 1e6;
            if (now % PuffLedger.STEP_TICKS == 0) stepMs.add((t2 - t1) / 1e6);
            peakPuffs = Math.max(peakPuffs, n);
            if (now % 200 == 0)
                System.out.printf(Locale.ROOT, "t=%5.1fs puffs=%6d strikes=%3d worker=%.1f ms/s sample=%.1f ms/s%n", now / 20.0, n, l.strikes(),
                        sec > 0 ? workerPerSecond[sec - 1] : 0, sec > 0 ? samplePerSecond[sec - 1] : 0);
        }
        double[] w = Arrays.copyOf(workerPerSecond, (int) seconds);
        double[] st = stepMs.stream().mapToDouble(Double::doubleValue).sorted().toArray();
        double max = Arrays.stream(w).max().orElse(0), mean = Arrays.stream(w).average().orElse(0);
        System.out.printf(Locale.ROOT, "BURST worker ms per s: max %.1f mean %.1f (limit 250); 4 Hz step p95 %.2f ms p99 %.2f max %.2f; peak puffs %d; steps %d%n",
                max, mean, st[(int) (st.length * 0.95)], st[(int) (st.length * 0.99)], st[st.length - 1], peakPuffs, steps);
        System.out.printf(Locale.ROOT, "BURST client-thread sampling ms per s: max %.1f mean over first 70 s %.1f%n",
                Arrays.stream(samplePerSecond).max().orElse(0), Arrays.stream(samplePerSecond, 0, 70).average().orElse(0));
        for (int i = 0; i < w.length; i += 10) System.out.printf(Locale.ROOT, "  s%3d worker %.1f sample %.1f%n", i, w[i], samplePerSecond[i]);
        if (profile != null) profile.print();
    }

    /** A 1 ms stack sampler of one thread while {@link #on}: self and inclusive counts per method. */
    static final class Profile {
        volatile boolean on;
        final java.util.Map<String, Integer> self = new java.util.HashMap<>(), incl = new java.util.HashMap<>();
        int samples;

        Profile(Thread target) {
            Thread t = new Thread(() -> {
                while (true) {
                    if (on) {
                        StackTraceElement[] st = target.getStackTrace();
                        if (on && st.length > 0) {
                            synchronized (this) {
                                samples++;
                                // self at its line; a leaf in the JDK or a small helper at its caller's line too
                                self.merge(name(st[0]) + ":" + st[0].getLineNumber(), 1, Integer::sum);
                                if (st.length > 1) self.merge("  from " + name(st[1]) + ":" + st[1].getLineNumber(), 1, Integer::sum);
                                java.util.Set<String> seen = new java.util.HashSet<>();
                                for (StackTraceElement e : st) if (seen.add(name(e))) incl.merge(name(e), 1, Integer::sum);
                            }
                        }
                    }
                    try {
                        Thread.sleep(1);
                    } catch (InterruptedException e) {
                        return;
                    }
                }
            }, "bench-profile");
            t.setDaemon(true);
            t.start();
        }

        static String name(StackTraceElement e) {
            String c = e.getClassName();
            return c.substring(c.lastIndexOf('.') + 1) + "." + e.getMethodName();
        }

        synchronized void print() {
            System.out.printf(Locale.ROOT, "PROFILE guide sampling: %d samples%n", samples);
            for (var m : new java.util.Map[] {self, incl}) {
                System.out.println(m == self ? "  self:" : "  inclusive:");
                @SuppressWarnings("unchecked")
                java.util.Map<String, Integer> mm = m;
                mm.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(40)
                        .forEach(e -> System.out.printf(Locale.ROOT, "    %5.1f %%  %s%n", 100.0 * e.getValue() / Math.max(1, samples), e.getKey()));
            }
        }
    }
}
