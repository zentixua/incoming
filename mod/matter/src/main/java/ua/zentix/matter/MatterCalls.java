package ua.zentix.matter;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Checks ({@code -Dmatter.calls=true}, or the lab): how long the render thread is in each part of the matter pass. A call that waits for the
 * card costs as much as the frames queued before it, whatever it does itself; {@link MatterGl.Watch} cannot see that, for the card is not idle.
 */
final class MatterCalls {
    private MatterCalls() {}

    static boolean on = Boolean.getBoolean("matter.calls");
    /** A frame whose calls take longer, ms, is told at once; how often the sums are, s. */
    private static final double LONG = 8;
    static double every = 2;

    private static long at, since;
    /** This frame's parts, ms; those of the frames since the last sums; and how many frames that were. */
    private static final Map<String, Double> frame = new HashMap<>();
    private static final Map<String, List<Double>> parts = new HashMap<>();
    private static int frames;
    /** Frames whose named parts took over 4 and 8 ms: what the passes cost a card done in software is not in them. */
    private static int four, eight;

    /** Checks ({@code -Dmatter.passes=true}): what each pass costs the card in the game. Its stamps are read a period later, when none makes a frame wait. */
    private static final boolean PASSES = Boolean.getBoolean("matter.passes");
    private static MatterGl.@Nullable Watch before;
    private static long turned;

    static void card(Consumer<String> tell) {
        if (!PASSES) return;
        if (MatterGl.watch == null) { MatterGl.watch = new MatterGl.Watch(); before = new MatterGl.Watch(); turned = System.nanoTime(); }
        MatterGl.watch.frame();
        if ((System.nanoTime() - turned) / 1e9 >= every) {
            List<Map<String, Double>> all = before.frames(); Map<String, Double> sum = new HashMap<>(); for (var f : all) f.forEach((k, v) -> sum.merge(k, v, Double::sum));
            if (!sum.isEmpty()) {
                StringBuilder b = new StringBuilder(String.format(Locale.ROOT, "PASSES of %d frames, card's ms a frame %.2f:", all.size(), sum.values().stream().mapToDouble(v -> v).sum() / all.size()));
                sum.entrySet().stream().sorted((x, y) -> Double.compare(y.getValue(), x.getValue())).forEach(p -> b.append(String.format(Locale.ROOT, " %s %.2f", p.getKey(), p.getValue() / all.size()))); tell.accept(b.toString());
            }
            MatterGl.Watch w = before; before = MatterGl.watch; MatterGl.watch = w; turned = System.nanoTime();
        }
        MatterGl.watch.mark(null);
    }

    static void begin() { if (on) { frame.clear(); firsts.clear(); queued = left = 0; over = -1; at = System.nanoTime(); } }

    /** The thread was in {@code part} since the last mark; null: in nothing with a name. */
    static void mark(@Nullable String part) {
        if (!on) return;
        long now = System.nanoTime(); frame.merge(part == null ? "(rest)" : part, (now - at) / 1e6, Double::sum); at = now;
    }

    /** A frame of the pass is over; tells what is due. */
    static void end(Consumer<String> tell) {
        if (!on) return;
        mark(null); frames++; double all = 0; for (double v : frame.values()) all += v;
        frame.forEach((k, v) -> parts.computeIfAbsent(k, x -> new ArrayList<>()).add(v)); parts.computeIfAbsent("(all)", x -> new ArrayList<>()).add(all);
        double named = all - frame.getOrDefault("(rest)", 0.); parts.computeIfAbsent("(named)", x -> new ArrayList<>()).add(named); if (named > LONG / 2) four++; if (named > LONG) eight++;
        if (all > LONG) {
            StringBuilder b = new StringBuilder(String.format(Locale.ROOT, "CALLS long frame %.1f ms:", all));
            frame.entrySet().stream().sorted((x, y) -> Double.compare(y.getValue(), x.getValue())).limit(4).forEach(p -> b.append(String.format(Locale.ROOT, " %s %.2f", p.getKey(), p.getValue())));
            if (over >= 0) b.append(String.format(Locale.ROOT, "; stopped by its limit, %.1f ms past it", over)); tell.accept(b.append(causes(firsts, queued, left)).toString());
        }
        long now = System.nanoTime(); if (since == 0) since = now;
        if ((now - since) / 1e9 >= every) { sums(tell); since = now; }
    }

    /** How far past its limit this frame stopped preparing a step, ms; below 0: it did all there was. */
    private static double over = -1;

    /** This frame's preparing stopped {@code ns} past its limit. */
    static void stopped(long ns) { if (on) over = Math.max(ns / 1e6, 0); }

    /** What this frame did for the first time: made memory on the card, ran a program that never ran. Either may hold the thread, and the driver tells of it in a later call. */
    private static final List<String> firsts = new ArrayList<>();

    /** This frame made or first ran {@code what}. */
    static void first(String what) { if (on) firsts.add(what); }

    /** For the line of a long frame: its firsts, the like together, and how many frames the card had still to do when it began and when it ended. A part that waited for the card ends with fewer. */
    static String causes(List<String> firsts, int before, int after) {
        Map<String, Integer> n = new java.util.LinkedHashMap<>(); for (String f : firsts) n.merge(f, 1, Integer::sum);
        StringBuilder b = new StringBuilder(); n.forEach((k, v) -> b.append(b.isEmpty() ? "; first: " : ", ").append(v > 1 ? v + " " : "").append(k));
        return b.append("; frames the card had to do ").append(before).append(" -> ").append(after).toString();
    }

    /** Frames the card had still to do when the pass began; and when it ended; set by the pass while {@link #on}. */
    static int queued, left;

    /** Forgets what was measured. */
    static void clear() { parts.clear(); frames = 0; since = 0; }

    /** Of each part, over the frames that had it: how many, half under, 95 of 100 under and the longest, ms; the longest first. */
    static void sums(Consumer<String> tell) {
        if (frames == 0) return;
        List<Map.Entry<String, List<Double>>> l = new ArrayList<>(parts.entrySet()); for (var e : l) Collections.sort(e.getValue());
        l.sort((x, y) -> Double.compare(y.getValue().getLast(), x.getValue().getLast()));
        StringBuilder b = new StringBuilder("CALLS of " + frames + " frames, " + four + " over 4, " + eight + " over 8, ms (frames with it: half/95 of 100/worst):");
        for (var e : l) { List<Double> v = e.getValue(); int n = v.size(); b.append(String.format(Locale.ROOT, " %s %d: %.2f/%.2f/%.2f |", e.getKey(), n, v.get(n / 2), v.get(n * 95 / 100), v.get(n - 1))); }
        tell.accept(b.toString()); parts.clear(); frames = four = eight = 0;
    }
}
