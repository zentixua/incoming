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

    private LabGame() {}

    /** Every client tick; with every step waited for no step is missed. */
    public static void tick(Matter matter) {
        MatterEngine e = matter.engine; if (LEFT.isEmpty() || e == null || e.busy() || matter.events().isEmpty()) return;
        double burst = matter.events().stream().mapToDouble(Matter.Event::born).min().orElse(0) - matter.start, t = e.time() - burst;
        // an event is born at a tick, its clock may stand between two: the nearest step is meant
        if (t < LEFT.getFirst() - .4 * Matter.STEP) return;
        double at = LEFT.removeFirst(); File to = new File(System.getProperty("matter.states.to", "."), String.format(Locale.ROOT, "game-%s.state", at)); to.getParentFile().mkdirs(); GlKeep keep = new GlKeep();
        try { LabState.save(e, "mushroom@" + matter.originX + ":" + matter.originZ + ":" + burst, to); Matter.LOG.info("[matter] state of {} s, asked for {}: {}", t, at, to); } catch (IOException x) { throw new java.io.UncheckedIOException(x); } finally { keep.restore(); }
    }
}
