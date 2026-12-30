package ua.zentix.matter;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Keeps a running game's matter as the lab's states: {@code -Dmatter.states=1,6 -Dmatter.states.to=<folder>}, seconds after the first event. The lab goes on from them, and holds its own against them. */
public final class LabGame {
    private static final List<Double> LEFT = new ArrayList<>();
    static { for (String s : System.getProperty("matter.states", "").split(",")) if (!s.isBlank()) LEFT.add(Double.parseDouble(s)); }

    private static double first = Double.MAX_VALUE;
    private LabGame() {}

    /** Every client tick; with every step waited for no step is missed. */
    public static void tick(Matter matter) {
        MatterEngine e = matter.engine; if (LEFT.isEmpty()) return; if (e == null || e.time() == 0) { first = Double.MAX_VALUE; return; }
        // the burst leaves the list long before its smoke is gone
        for (Matter.Event s : matter.events()) first = Math.min(first, s.born()); if (first == Double.MAX_VALUE) return;
        double burst = first - matter.start, t = e.time() - burst;
        // an event is born at a tick, its clock may stand between two: the nearest step is meant
        if (t < LEFT.getFirst() - .4 * Matter.STEP) return;
        // at the ordinary pace a tick seldom finds the engine between two steps
        if (e.busy()) { GlKeep held = new GlKeep(); long was = e.slice; try { e.slice = 0; for (int i = 0; i < 50 && e.busy(); i++) e.work(1); } finally { e.slice = was; held.restore(); } if (e.busy()) return; }
        double at = LEFT.removeFirst(); File to = new File(System.getProperty("matter.states.to", "."), String.format(Locale.ROOT, "game-%s.state", at)); to.getParentFile().mkdirs(); GlKeep keep = new GlKeep();
        try { LabState.save(e, "mushroom@" + matter.originX + ":" + matter.originZ + ":" + burst, to); Matter.LOG.info("[matter] state of {} s, asked for {}: {}", t, at, to); } catch (IOException x) { throw new java.io.UncheckedIOException(x); } finally { keep.restore(); }
    }
}
