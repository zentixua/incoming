package ua.zentix.incoming.entity;

import net.minecraft.util.Mth;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.SplittableRandom;

/**
 * Probe (analysis branch only): replays a server trajectory (per-tick CSV of {@code FlightManeuverProbe}) through the
 * real client {@link ArrivalQueue} under server tick timing and network delivery models, as a client ticking at
 * 20/s draws it ({@code StrikeProjectile.clientLerp}: one sample per client tick, frames lerp between ticks).
 * Rotation is quantised as vanilla sends it (byte, 360/256 degrees). Prints step statistics per model.
 */
class ArrivalReplayProbe {
    static final Path IN = Path.of(System.getenv().getOrDefault("PROBE_OUT", "/tmp/game-0512/probe/now"), "csv");

    record S(double x, double y, double z, float yaw, float pitch) {}

    static List<S> load(String name) throws IOException {
        List<String> lines = Files.readAllLines(IN.resolve(name));
        List<S> out = new ArrayList<>();
        for (int i = 2; i < lines.size(); i++) {
            String[] p = lines.get(i).split(","), q = lines.get(i - 1).split(",");
            // position after the tick's move (next row), rotation set during that tick (this row)
            out.add(new S(Double.parseDouble(p[2]), Double.parseDouble(p[3]), Double.parseDouble(p[4]),
                    quant(Float.parseFloat(q[5])), quant(Float.parseFloat(q[6]))));
        }
        return out;
    }

    /** Vanilla rotation on the wire: Mth.floor(deg·256/360) as a byte, decoded ·360/256. */
    static float quant(float deg) {
        byte b = (byte) Mth.floor(deg * 256f / 360f);
        return b * 360f / 256f;
    }

    interface Timing {
        /** Arrival time at the client, ms, of the server's tick {@code k} packet. */
        double[] arrivals(int n, SplittableRandom r);
    }

    /** Server tick k ends at send[k]; network adds delay; TCP keeps order. */
    static double[] deliver(double[] send, SplittableRandom r, double base, double jitterMean) {
        double[] a = new double[send.length];
        double prev = 0;
        for (int k = 0; k < send.length; k++) {
            double d = base + (jitterMean > 0 ? -jitterMean * Math.log(1 - r.nextDouble()) : 0);
            prev = Math.max(prev, send[k] + d);
            a[k] = prev;
        }
        return a;
    }

    static double[] serverTicks(int n, double tps, double hitchEveryMs, double hitchMs) {
        double[] t = new double[n];
        double now = 0, next = hitchEveryMs;
        double interval = 1000.0 / tps;
        for (int k = 0; k < n; k++) {
            now += interval;
            if (hitchEveryMs > 0 && now >= next) {
                now += hitchMs;
                next += hitchEveryMs;
            }
            t[k] = now;
        }
        // vanilla catch-up: after a hitch the server runs late ticks back to back until on schedule (only when tps 20)
        if (tps >= 20) {
            double behind = 0;
            double[] out = new double[n];
            double clock = 0;
            for (int k = 0; k < n; k++) {
                double sched = (k + 1) * 50.0 + behind;
                clock = Math.max(clock + 2, Math.max(sched - behind, t[k] - (t[k] - sched)));
                out[k] = t[k];
            }
            return catchUp(n, hitchEveryMs, hitchMs);
        }
        return t;
    }

    /** 20 TPS with a stall of {@code hitchMs} every {@code everyMs}; afterwards late ticks run 5 ms apart until on time. */
    static double[] catchUp(int n, double everyMs, double hitchMs) {
        double[] t = new double[n];
        double clock = 0, nextHitch = everyMs > 0 ? everyMs : Double.MAX_VALUE;
        for (int k = 0; k < n; k++) {
            double due = (k + 1) * 50.0;
            clock = Math.max(clock + 5, due);
            if (clock >= nextHitch) {
                clock += hitchMs;
                nextHitch += everyMs;
            }
            t[k] = clock;
        }
        return t;
    }

    record Result(String model, int ticks, int stalls, int lurches, double stepCv, double maxStep, double maxRotJump, double maxOffPath) {}

    static Result replay(String model, List<S> path, double[] arrive, double speed, SplittableRandom r) {
        ArrivalQueue q = new ArrivalQueue();
        // client starts at the first sample
        double x = path.get(0).x(), y = path.get(0).y(), z = path.get(0).z();
        float yaw = path.get(0).yaw(), pitch = path.get(0).pitch();
        int next = 0;
        double phase = r.nextDouble(50);
        List<Double> steps = new ArrayList<>();
        int stalls = 0, lurches = 0;
        double maxRot = 0, maxOff = 0;
        double end = arrive[arrive.length - 1];
        for (double t = phase + arrive[0]; t < end; t += 50) {
            while (next < path.size() && arrive[next] <= t) {
                S s = path.get(next++);
                q.add(new ArrivalQueue.Sample(s.x(), s.y(), s.z(), s.yaw(), s.pitch()));
            }
            ArrivalQueue.Sample s = q.next(x, y, z, yaw, pitch);
            double step = 0;
            if (s != null) {
                step = Math.sqrt((s.x() - x) * (s.x() - x) + (s.y() - y) * (s.y() - y) + (s.z() - z) * (s.z() - z));
                maxRot = Math.max(maxRot, Math.max(Math.abs(Mth.wrapDegrees(s.yRot() - yaw)), Math.abs(s.xRot() - pitch)));
                x = s.x(); y = s.y(); z = s.z(); yaw = s.yRot(); pitch = s.xRot();
            }
            // distance of the drawn point from the server path (nearest server sample segment)
            double off = Double.MAX_VALUE;
            for (int k = Math.max(1, next - 6); k < Math.min(path.size(), next + 3); k++) {
                off = Math.min(off, seg(path.get(k - 1), path.get(k), x, y, z));
            }
            if (off != Double.MAX_VALUE && next < path.size() - 3) maxOff = Math.max(maxOff, off);
            steps.add(step);
            if (step < 0.5 * speed) stalls++;
            if (step > 1.5 * speed) lurches++;
        }
        double mean = steps.stream().mapToDouble(d -> d).average().orElse(0);
        double var = steps.stream().mapToDouble(d -> (d - mean) * (d - mean)).average().orElse(0);
        double max = steps.stream().mapToDouble(d -> d).max().orElse(0);
        return new Result(model, steps.size(), stalls, lurches, Math.sqrt(var) / mean, max, maxRot, maxOff);
    }

    static double seg(S a, S b, double x, double y, double z) {
        double dx = b.x() - a.x(), dy = b.y() - a.y(), dz = b.z() - a.z();
        double l = dx * dx + dy * dy + dz * dz;
        double u = l == 0 ? 0 : Mth.clamp(((x - a.x()) * dx + (y - a.y()) * dy + (z - a.z()) * dz) / l, 0, 1);
        double px = a.x() + u * dx - x, py = a.y() + u * dy - y, pz = a.z() + u * dz - z;
        return Math.sqrt(px * px + py * py + pz * pz);
    }

    @Test
    void probe() throws IOException {
        StringBuilder md = new StringBuilder();
        md.append("| trajectory | delivery model | client ticks | stall ticks (<0.5 v) | lurch ticks (>1.5 v) | step CV | max step, blocks | max rot jump/tick, ° | max off server path (before the last 3 ticks), blocks |\n|---|---|---|---|---|---|---|---|---|\n");
        String[][] runs = {{"missile-ZEARTH-BYPASS-0.csv", "8"}, {"missile-ZEARTH-DIRECT-1.csv", "8"}, {"shahed-ZEARTH-BYPASS-0.csv", "2.5"}};
        for (String[] run : runs) {
            if (!Files.exists(IN.resolve(run[0]))) continue;
            List<S> path = load(run[0]);
            double v = Double.parseDouble(run[1]);
            int n = path.size();
            Object[][] models = {
                    {"LAN, 20 TPS steady", (Timing) (k, r) -> deliver(catchUp(k, 0, 0), r, 1, 0)},
                    {"LTE: 60 ms + exp jitter 20 ms, 20 TPS", (Timing) (k, r) -> deliver(catchUp(k, 0, 0), r, 60, 20)},
                    {"LTE: 60 ms + exp jitter 50 ms, 20 TPS", (Timing) (k, r) -> deliver(catchUp(k, 0, 0), r, 60, 50)},
                    {"server 18 TPS steady, LAN", (Timing) (k, r) -> deliver(serverTicks(k, 18, 0, 0), r, 1, 0)},
                    {"server 15 TPS steady, LAN", (Timing) (k, r) -> deliver(serverTicks(k, 15, 0, 0), r, 1, 0)},
                    {"20 TPS, 250 ms hitch every 5 s + catch-up, LAN", (Timing) (k, r) -> deliver(catchUp(k, 5000, 250), r, 1, 0)},
                    {"18 TPS + LTE jitter 20 ms", (Timing) (k, r) -> deliver(serverTicks(k, 18, 0, 0), r, 60, 20)},
            };
            for (Object[] m : models) {
                int stalls = 0, lurches = 0, ticks = 0;
                double cv = 0, maxStep = 0, maxRot = 0, maxOff = 0;
                int reps = 20;
                for (int rep = 0; rep < reps; rep++) {
                    SplittableRandom r = new SplittableRandom(rep * 31L + 5);
                    Result res = replay((String) m[0], path, ((Timing) m[1]).arrivals(n, r), v, r);
                    stalls += res.stalls();
                    lurches += res.lurches();
                    ticks += res.ticks();
                    cv += res.stepCv() / reps;
                    maxStep = Math.max(maxStep, res.maxStep());
                    maxRot = Math.max(maxRot, res.maxRotJump());
                    maxOff = Math.max(maxOff, res.maxOffPath());
                }
                md.append(String.format(Locale.ROOT, "| %s | %s | %d | %.1f %% | %.1f %% | %.2f | %.1f | %.1f | %.1f |%n", run[0], m[0], ticks,
                        100.0 * stalls / ticks, 100.0 * lurches / ticks, cv, maxStep, maxRot, maxOff));
            }
        }
        Files.writeString(IN.getParent().resolve("arrival.md"), md.toString());
        System.out.println(md);
    }
}
