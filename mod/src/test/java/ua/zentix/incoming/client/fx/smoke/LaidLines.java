package ua.zentix.incoming.client.fx.smoke;

import java.util.ArrayList;
import java.util.List;

/** The lines a source of thin smoke lays in a frame. */
final class LaidLines implements ThinSmoke.Lines {
    record Line(ThinSmoke.End a, ThinSmoke.End b) {
        double length() {
            return Math.sqrt((b.x - a.x) * (b.x - a.x) + (b.y - a.y) * (b.y - a.y) + (b.z - a.z) * (b.z - a.z));
        }

        /** m² of extinction, linear between its ends. */
        double matter() {
            return 0.5 * (a.extinction + b.extinction) * length();
        }
    }

    final List<Line> lines = new ArrayList<>();
    private ThinSmoke.End a = new ThinSmoke.End(), b = new ThinSmoke.End();

    static List<Line> of(ThinSmoke.Source s, double seconds) {
        LaidLines out = new LaidLines();
        s.lines(seconds, out);
        return out.lines;
    }

    static double matter(List<Line> lines) {
        return lines.stream().mapToDouble(Line::matter).sum();
    }

    /** Depth across at an end of extinction e per metre and width sigma. */
    static double depth(ThinSmoke.End e) {
        return e.extinction / (Math.sqrt(2 * Math.PI) * e.sigma);
    }

    @Override
    public ThinSmoke.End end(boolean first) {
        return first ? a : b;
    }

    @Override
    public void line() {
        lines.add(new Line(a, b));
        a = new ThinSmoke.End();
        b = new ThinSmoke.End();
    }
}
