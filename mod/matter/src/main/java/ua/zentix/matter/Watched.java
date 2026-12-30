package ua.zentix.matter;

import java.util.Arrays;
import java.util.Locale;

/** What the engine tells whoever watches it ({@link Surroundings#told}): its figures once a second, and at once what is no ordinary step. Render thread. */
final class Watched {
    private int ticks, refused;
    private double last = Double.NaN;
    private boolean stands;

    /** Every client tick, paused or not. */
    void tick(Matter m) {
        if (!m.around.watched() || m.engine == null || !m.any()) { last = Double.NaN; stands = false; return; }
        MatterEngine e = m.engine; double now = m.around.now(0);
        if (now == last != stands) { stands = !stands; m.around.told(stands ? "clock stands" : "clock goes on", now, m.behind, "s of the air's clock, s behind"); }
        if (now < last) m.around.told("clock back", now, last, "s of the air's clock, s it was");
        last = now;
        if (e.grid.refused > refused && ticks % 20 == 0) m.around.told("room out", e.grid.refused - refused, e.bricksInUse(), "places refused since the last second, bricks held");
        if (ticks++ % 20 != 0) return;
        refused = e.grid.refused;
        m.around.told("state", e.bricksInUse(), m.behind, String.format(Locale.ROOT, "bricks, s behind: t=%.2f clock=%.2f levels=%s tight=%.2f cells=%.2f refused=%d full=%d matter=%.0f/%.0f/%.0f given=%.0f gpu=%.1f ms events=%d%s",
                e.time(), now, Arrays.toString(e.bricksByLevel()), e.tight(), m.pass.cost().coarser, e.grid.refused, e.grid.full(), e.totals[0], e.totals[1], e.totals[2], e.given, m.pass.cost().last, m.events().size(), m.past() ? " past" : ""));
    }
}
