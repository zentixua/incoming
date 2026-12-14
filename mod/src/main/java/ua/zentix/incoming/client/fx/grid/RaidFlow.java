package ua.zentix.incoming.client.fx.grid;

import java.util.ArrayList;
import java.util.List;

/**
 * Many strikes in one grid: the world wind plus each strike's own flow (its thermal and outflow, built over a calm wind)
 * at its own cloud age, and the largest mixing among them. Strikes born later than t do nothing yet. Per brick only the
 * strikes that reach it are kept ({@link #near}). Minecraft-free.
 */
public final class RaidFlow implements Flow {
    /** One strike: its calm flow and its birth on the motion clock, s. */
    public record Member(StrikeFlow flow, double born) {}

    final List<Member> members;
    final StrikeFlow.Wind wind;

    public RaidFlow(List<Member> members, StrikeFlow.Wind wind) {
        this.members = members;
        this.wind = wind;
    }

    @Override
    public void velocity(double x, double y, double z, double t, double[] out) {
        double[] w = new double[2], v = new double[3];
        wind.at(y, w);
        out[0] = w[0];
        out[1] = 0;
        out[2] = w[1];
        for (Member m : members) {
            if (t < m.born) continue;
            m.flow.velocity(x, y, z, t - m.born, v);
            out[0] += v[0];
            out[1] += v[1];
            out[2] += v[2];
        }
    }

    @Override
    public void diffusivity(double x, double y, double z, double t, double cell, double[] out) {
        double[] k = new double[2];
        out[0] = StrikeFlow.GROW_H * StrikeFlow.SCALE_CELLS * cell;
        out[1] = StrikeFlow.GROW_V * StrikeFlow.SCALE_CELLS * cell;
        for (Member m : members) {
            if (t < m.born) continue;
            m.flow.diffusivity(x, y, z, t - m.born, cell, k);
            out[0] = Math.max(out[0], k[0]);
            out[1] = Math.max(out[1], k[1]);
        }
    }

    @Override
    public double maxSpeed(double t) {
        double[] w = new double[2];
        double s = 0, own = 0;
        for (double y = 0; y < 2000; y += 50) {
            wind.at(y, w);
            s = Math.max(s, Math.max(Math.abs(w[0]), Math.abs(w[1])));
        }
        // overlapping strikes add: bound by the two fastest (a point is inside at most a few thermals at once)
        double a = 0, b = 0;
        for (Member m : members) {
            if (t < m.born) continue;
            double v = m.flow.maxSpeed(t - m.born);
            if (v > a) {
                b = a;
                a = v;
            } else if (v > b) b = v;
        }
        own = a + b;
        return s + own;
    }

    @Override
    public double maxStrain(double t) {
        double a = 0, b = 0;
        for (Member m : members) {
            if (t < m.born) continue;
            double v = m.flow.maxStrain(t - m.born);
            if (v > a) {
                b = a;
                a = v;
            } else if (v > b) b = v;
        }
        return a + b;
    }

    @Override
    public double maxDiffusivity(double t, double cell) {
        double k = 0;
        for (Member m : members) if (t >= m.born) k = Math.max(k, m.flow.maxDiffusivity(t - m.born, cell));
        return k;
    }

    @Override
    public Flow near(double x0, double y0, double z0, double x1, double y1, double z1, double t) {
        List<Member> keep = new ArrayList<>();
        for (Member m : members) if (t >= m.born && m.flow.reaches(x0, y0, z0, x1, y1, z1, t - m.born)) keep.add(m);
        return keep.size() == members.size() ? this : new RaidFlow(keep, wind);
    }

    /** Fills every member's model tables through motion time t + 1 s (before a parallel step). */
    public void prepare(double t) {
        for (Member m : members) if (t >= m.born) m.flow.prepare(t - m.born);
    }
}
