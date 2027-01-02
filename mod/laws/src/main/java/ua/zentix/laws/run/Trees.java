package ua.zentix.laws.run;

import ua.zentix.destruction.law.Slender;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.laws.core.*;
import ua.zentix.laws.run.Mails.*;

import java.util.*;

/**
 * What grows is asked by the same law as what is built, with three facts a house has not: it goes on into the ground it stands on, it is narrow and shuts nothing in, and its crown is its own: leaves hang on the wood nearest to them and go where that goes.
 */
final class Trees {
    private static final int[][] D = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    /** Leaves farther from wood than this hang on nothing, as the game has it; a foot wider than that is a wall of logs. */
    private static final int HANGS = 6, FOOT = 3;

    private Trees() {}

    /** All of wood, and every foot it has in the ground a trunk's. */
    static boolean is(Run by, Sees s, long[] at, int[] code) {
        Set<Long> foot = new HashSet<>();
        for (int i = 0; i < at.length; i++) {
            if (!by.facts.grows(code[i])) return false;
            if (by.stands(s, down(at[i])).natural()) foot.add(at[i]);
        }
        boolean any = !foot.isEmpty();
        while (!foot.isEmpty()) {
            ArrayDeque<Long> q = new ArrayDeque<>();
            long first = foot.iterator().next();
            foot.remove(first);
            q.add(first);
            int x0 = At.x(first), x1 = x0, z0 = At.z(first), z1 = z0;
            while (!q.isEmpty()) {
                long a = q.poll();
                x0 = Math.min(x0, At.x(a)); x1 = Math.max(x1, At.x(a)); z0 = Math.min(z0, At.z(a)); z1 = Math.max(z1, At.z(a));
                for (int x = -1; x <= 1; x++) for (int y = -1; y <= 1; y++) for (int z = -1; z <= 1; z++) { long b = At.of(At.x(a) + x, At.y(a) + y, At.z(a) + z); if (foot.remove(b)) q.add(b); }
            }
            if (x1 - x0 >= FOOT || z1 - z0 >= FOOT) return false;
        }
        return any;
    }
    static long down(long at) { return At.of(At.x(at), At.y(at) - 1, At.z(at)); }

    /**
     * What a burst brings to a block of a trunk, Pa and Pa s: along its way, and told once, by the face that looks most toward it, for the law asks of each axis by itself; the others get nothing. Then its way, level.
     */
    static double[] gets(Run by, Blow b, int k, Stuff s) {
        double dx = At.x(b.at()[k]) - At.x(b.from()), dy = At.y(b.at()[k]) - At.y(b.from()), dz = At.z(b.at()[k]) - At.z(b.from()), level = Math.hypot(dx, dz), r = Math.max(.5, Math.sqrt(dx * dx + dy * dy + dz * dz));
        int f = b.face()[k];
        float[] v = b.brings();
        double lasts = v[Blow.OF * k + 2] / Math.E;
        if (!(lasts > 0) || level == 0 || f != (Math.abs(dx) >= Math.abs(dz) ? dx > 0 ? 1 : 0 : dz > 0 ? 5 : 4)) return new double[4];
        double push = v[Blow.OF * k + 4] * by.curve(b.substance(), b.kg()).push(r);
        double[] g = Slender.gets(s, push / lasts, push);
        return new double[]{g[0] * level / r, g[1] * level / r, dx / level, dz / level};
    }

    /** Leaves that hang on wood that goes: of each, which. Of two as near the one that stays. */
    static Map<Long, Long> crown(Run by, Step s, Set<Long> goes) {
        Map<Long, Long> of = new HashMap<>();
        Set<Long> leaves = new TreeSet<>(Hangs.ORDER), stay = new TreeSet<>(Hangs.ORDER);
        List<Long> q = new ArrayList<>(new TreeSet<>(goes));
        q.sort(Hangs.ORDER);
        for (int d = 0; d < HANGS && !q.isEmpty(); d++) q = next(by, s, q, a -> { if (by.leaf(s.at(a))) return leaves.add(a); if (by.facts.grows(s.at(a)) && !goes.contains(a)) stay.add(a); return false; });
        for (long a : stay) of.put(a, a);
        List<Long> go = goes.stream().sorted(Hangs.ORDER).toList();
        for (long a : go) of.put(a, a);
        List<Long> near = new ArrayList<>(stay);
        near.addAll(go);
        for (int d = 0; d < HANGS && !near.isEmpty(); d++) {
            List<Long> n = new ArrayList<>();
            for (long a : near) for (int[] w : D) { long b = At.of(At.x(a) + w[0], At.y(a) + w[1], At.z(a) + w[2]); if (leaves.contains(b) && of.putIfAbsent(b, of.get(a)) == null) n.add(b); }
            near = n;
        }
        Map<Long, Long> l = new TreeMap<>(Hangs.ORDER);
        for (long a : leaves) { Long w = of.get(a); if (w != null && goes.contains(w)) l.put(a, w); }
        return l;
    }
    private static List<Long> next(Run by, Step s, List<Long> q, java.util.function.LongPredicate in) {
        List<Long> n = new ArrayList<>();
        for (long a : q) for (int[] w : D) { long b = At.of(At.x(a) + w[0], At.y(a) + w[1], At.z(a) + w[2]); if (At.y(b) >= by.bottom && At.y(b) < by.top && in.test(b)) n.add(b); }
        return n;
    }
}
