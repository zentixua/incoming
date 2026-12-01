package ua.zentix.incoming.client.fx.smoke;

import java.util.ArrayList;
import java.util.List;

/**
 * Smoke trails of burning debris and falling pieces as smoke tubes (strike-smoke review, flipbook technique, group 4): a
 * client cloud source of polylines whose pieces go to {@link SmokeGrid.Sink#tube}, drawn as the flipbook's strips
 * ({@code far/FlipbookTubes}) like every other tube. It replaces the spark tails and path segments of effect particles
 * ({@code Explosions.solids}, {@code Exhaust.segment}) while the flipbook draws, with their own look carried over: a point's
 * visible size grows from {@link Style#size0} to {@link Style#size1} over its {@link Style#life}, its opacity
 * {@link Style#alpha} fades from {@link Style#fadeFrom} of its life (presentation, as those particles: their smoke is not
 * computed). That opacity is laid as the optical depth across the tube's axis, −ln(1 − α), σ a third of the visible
 * half-size (its edge at the opacity threshold); the points drift with the wind from their birth.
 */
public final class DebrisSmoke implements SmokeGrid.Source {
    /**
     * Look of one trail: visible half-size at birth and at the end, m; life, s; opacity at birth; life share from which it
     * fades; soot share of its extinction (the rest light dust of albedo {@code albedo}).
     */
    public record Style(double size0, double size1, double life, double alpha, double fadeFrom, double soot, float albedo) {}

    private static final class Line {
        final Style style;
        double[] p = new double[5 * 32];
        int n;
        boolean closed;

        Line(Style style) {
            this.style = style;
        }

        void add(double x, double y, double z, double born, double scale) {
            if (5 * (n + 1) > p.length) p = java.util.Arrays.copyOf(p, 2 * p.length);
            int o = 5 * n++;
            p[o] = x;
            p[o + 1] = y;
            p[o + 2] = z;
            p[o + 3] = born;
            p[o + 4] = scale;
        }
    }

    /** A trail without a new point for this long, s, is closed. */
    static final double QUIET = 1;
    private final List<Line> lines = new ArrayList<>();
    private final double windX, windZ;
    private final long seed;
    private boolean closed, done;

    /** A source in air {@code air} (its wind drifts the points), identity {@code seed}. */
    public DebrisSmoke(CloudModel.Air air, long seed) {
        this.windX = air.windX();
        this.windZ = air.windZ();
        this.seed = seed;
    }

    /** A new trail; points are added in the order of birth. Returns its number. */
    public int line(Style style) {
        lines.add(new Line(style));
        return lines.size() - 1;
    }

    /** Point of trail k born at {@code born} (grid seconds), its opacity scaled by {@code scale}. */
    public void point(int k, double x, double y, double z, double born, double scale) {
        lines.get(k).add(x, y, z, born, scale);
    }

    /** Trail k gets no more points. */
    public void close(int k) {
        lines.get(k).closed = true;
    }

    /** No more trails: the source ends when its last point's smoke is gone. */
    public void close() {
        closed = true;
        for (Line l : lines) l.closed = true;
    }

    @Override
    public boolean emit(double seconds, SmokeGrid.Sink out) {
        // alive while a trail still lays or shows; a source whose pieces all stopped feeding ends with them
        boolean alive = !closed && lines.isEmpty();
        int id = 0;
        for (Line l : lines) {
            Style s = l.style;
            double[] p = l.p;
            // a piece that stopped feeding (landed, left tracking, removed) lays no more
            if (!l.closed && l.n > 0 && seconds - p[5 * (l.n - 1) + 3] > QUIET) l.closed = true;
            int last = -1;
            for (int i = 0; i < l.n; i++) {
                if (p[5 * i + 3] > seconds) break;
                last = i;
            }
            if (!l.closed || last < l.n - 1 || last >= 0 && seconds - p[5 * last + 3] < s.life) alive = true;
            for (int i = 0; i < last; i++) {
                out.slot(id + i);
                int a = 5 * i, b = a + 5;
                double ta = seconds - p[a + 3], tb = seconds - p[b + 3];
                if (ta >= s.life && tb >= s.life) continue;
                double sa = sigma(s, ta), sb = sigma(s, tb);
                double ea = extinction(s, ta, p[a + 4], sa), eb = extinction(s, tb, p[b + 4], sb);
                double ka = s.soot / CloudModel.SOOT_K, kb = (1 - s.soot) / SmokeGrid.dustK(s.albedo, s.albedo, s.albedo);
                out.tube(p[a] + windX * ta, p[a + 1], p[a + 2] + windZ * ta, sa, sa, ea * ka, ea * kb, p[b] + windX * tb, p[b + 1], p[b + 2] + windZ * tb,
                        sb, sb, eb * ka, eb * kb, s.albedo, s.albedo, s.albedo, CloudModel.T_AIR, 0, sigma(s, 0));
            }
            id += 64;
        }
        done = !alive;
        return alive;
    }

    /** σ across the trail at a point's age t, s: a third of its visible half-size (est.). */
    static double sigma(Style s, double t) {
        return (s.size0 + (s.size1 - s.size0) * Math.clamp(t / s.life, 0, 1)) / 3;
    }

    /** Extinction per metre of axis at age t (opacity across the axis −ln(1 − α) at σ), m. */
    static double extinction(Style s, double t, double scale, double sigma) {
        double f = t / s.life, fade = f < s.fadeFrom ? 1 : Math.max(0, 1 - (f - s.fadeFrom) / (1 - s.fadeFrom));
        double a = Math.min(s.alpha * scale * fade, 0.95);
        return a <= 0 ? 0 : -Math.log(1 - a) * Math.sqrt(2 * Math.PI) * sigma;
    }

    /** A laid trail: its texture stays in the world. */
    @Override
    public boolean flows() {
        return false;
    }

    @Override
    public boolean ended() {
        return done;
    }

    @Override
    public long seed() {
        return seed;
    }
}
