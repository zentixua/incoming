package ua.zentix.laws.core;

import ua.zentix.destruction.law.Stuff;

import java.util.*;
import java.util.function.LongFunction;

/** What hangs together: all that is built and touches by a face or an edge, a fence and a chain as well as a wall. Land is not part of it, it is what it stands on; nor is what grows on it, or a house would be one with its lawn and the wood behind. */
public final class Hangs {
    private Hangs() {}
    /** By height, then x, then z, whoever listed them. */
    public static final Comparator<Long> ORDER = Comparator.<Long>comparingInt(At::y).thenComparingInt(At::x).thenComparingInt(At::z);

    public static boolean built(Stuff s) { return s.form() != Stuff.Form.VOID && s.form() != Stuff.Form.FIRM && !s.natural() && !grows(s); }
    /** Leaves, grass, flowers: they tie nothing together. */
    private static boolean grows(Stuff s) { return s.form() == Stuff.Form.CROWN || s.name().equals("plant"); }
    /** What makes a building of all that hangs together with it: a tree is none, nor is a torch on a rock or a fence by itself. */
    public static boolean house(Stuff s) { return s.solid() && built(s) && !s.name().equals("log"); }

    public static List<Long> together(LongFunction<Stuff> land, Collection<Long> from) {
        Set<Long> in = new HashSet<>();
        ArrayDeque<Long> q = new ArrayDeque<>();
        for (long a : from) if (built(land.apply(a)) && in.add(a)) q.add(a);
        while (!q.isEmpty()) {
            long a = q.poll();
            for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
                if (dx * dx + dy * dy + dz * dz > 2) continue;
                long b = At.of(At.x(a) + dx, At.y(a) + dy, At.z(a) + dz);
                if (!in.contains(b) && built(land.apply(b))) { in.add(b); q.add(b); }
            }
        }
        List<Long> l = new ArrayList<>(in);
        l.sort(ORDER);
        return l;
    }
}
