package ua.zentix.laws.plain;

import ua.zentix.laws.seam.Facts;
import ua.zentix.laws.seam.Heat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** What has been lit burns evenly and is gone after a while; it lights the block over it on its way. Needs no air. */
public final class PlainHeat implements Heat {
    /** s from lit to burnt, and to the moment at which it has lit what is over it. */
    private static final double WHOLE = 12, UP = 1.75;

    private static double wood(int code, Facts f) { return f.turned(code, "burnt") == code ? 0 : f.holds(code).getOrDefault("wood", 0.); }

    @Override public double looks(Warm w, Facts f) { return w.since() < 0 ? 4 : w.since() < UP ? UP - w.since() : Math.max(.05, Math.min(4, WHOLE - w.since())); }

    @Override public Answer on(List<Warm> found, Place place, Facts facts, double seconds) {
        List<Warm> now = new ArrayList<>();
        List<Turned> turned = new ArrayList<>();
        List<Gives> gives = new ArrayList<>();
        for (Warm w : found) {
            double kg = wood(w.code(), facts), since = w.since() < 0 ? w.joules() > kg * 3e5 && kg > 0 ? 0 : -1 : w.since();
            if (since < 0) { if (w.joules() > 1) now.add(w); continue; }
            long all = Math.round(kg * 1e6), had = w.lost().getOrDefault("wood", 0L);
            double then = since + seconds;
            // by the age and not by steps, so that two halves give the whole
            long lost = Math.min(all, Math.round(all * Math.min(1, then / WHOLE)));
            if (lost > had) gives.add(new Gives(w.x(), w.y(), w.z(), (lost - had) / 1e6 * PlainFacts.WOOD, new TreeMap<>(Map.of("soot", (lost - had) / 1e6 * .01)), 3));
            if (since < UP && then >= UP && wood(place.code(w.x(), w.y() + 1, w.z()), facts) > 0 && found.stream().noneMatch(o -> o.x() == w.x() && o.y() == w.y() + 1 && o.z() == w.z())) {
                int c = place.code(w.x(), w.y() + 1, w.z());
                now.add(new Warm(w.x(), w.y() + 1, w.z(), c, 0, new TreeMap<>(), then - UP));
            }
            if (lost == all) turned.add(new Turned(w.x(), w.y(), w.z(), w.code(), facts.turned(w.code(), "burnt")));
            else { TreeMap<String, Long> l = new TreeMap<>(w.lost()); l.put("wood", lost); now.add(new Warm(w.x(), w.y(), w.z(), w.code(), w.joules(), l, then)); }
        }
        return new Answer(now, turned, gives);
    }
}
