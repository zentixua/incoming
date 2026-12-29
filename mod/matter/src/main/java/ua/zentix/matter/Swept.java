package ua.zentix.matter;

import it.unimi.dsi.fastutil.longs.Long2FloatOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Front;

import java.util.ArrayList;
import java.util.List;

/**
 * What waves have taken of the dust that lies on hard ground once ({@link Front#once}): the next one finds what is left. A wave takes it where and when its map of the ground is read
 * ({@link Waves}), so what it does not reach, from a shut yard or under a roof, stays as it lies. By places of the world; render thread.
 */
final class Swept {
    /** Side of a square that is remembered as one, m; how many of them at most. */
    private static final int SIDE = 4, MOST = 1 << 17;
    /** So long after the last wave dust lies there again, s: a day of the world (est.). The air's clock steps back by so much at most while a server lags: farther, and it tells of another time. */
    private static final double AGAIN = 1200, BACK = 5;

    /** By square: the air's clock when it was last swept, s, and what has been taken of a square metre, m². */
    private final Long2LongOpenHashMap taken = new Long2LongOpenHashMap();
    /** Waves that were over before the engine met them: what they took is asked square by square, when another comes there. */
    private final List<Share> unseen = new ArrayList<>();
    private double clock = Double.NEGATIVE_INFINITY;
    /** The wave that asked last: what it knows of its square still holds. */
    private Share last;

    Swept() { taken.defaultReturnValue(-1); }

    void forget() { last = null; taken.clear(); unseen.clear(); clock = Double.NEGATIVE_INFINITY; }

    /** The air's clock stands at {@code now}. */
    void at(double now) { if (now < clock - BACK) forget(); clock = now; }

    /** For the wave of an event born when the air's clock stood at {@code born}, s, in an engine whose zero is at these blocks. */
    Share share(double born, int originX, int originZ) { return new Share(born, originX, originZ); }

    /** What one wave has taken. */
    final class Share {
        private final double born; private final int originX, originZ;
        private final Long2FloatOpenHashMap mine = new Long2FloatOpenHashMap();
        /** Of one nobody saw: its law and where it began, by the world's x and z; {@code from}: {@link Waves.Wave#from}. */
        private Front law; private double x, from, z;

        /** The square asked last, what others have taken of it and it itself, and when it was last swept: a map's cells lie close. */
        private long here; private double before, own, since;

        private Share(double born, int originX, int originZ) { this.born = born; this.originX = originX; this.originZ = originZ; }

        /**
         * How much of {@code wants} m² a square metre it finds and takes in a cell {@code wide} m across, where {@code most} lie at first. {@code height}: of the ground there. The cells of one
         * wave do not take from each other: a square has given as much as the cell that took most of it.
         */
        double take(MatterBlocks ground, Dust kind, float x, float height, float z, float wide, double wants, double most) {
            double wx = (double) x + originX, wz = (double) z + originZ, sum = 0; int n = Math.max(1, (int) Math.ceil(wide / SIDE));
            for (int j = 0; j < n; j++) for (int i = 0; i < n; i++) sum += square(ground, kind, wx + ((i + .5) / n - .5) * wide, height, wz + ((j + .5) / n - .5) * wide, wants, most);
            return sum / n / n;
        }

        private double square(MatterBlocks ground, Dust kind, double wx, float height, double wz, double wants, double most) {
            int i = (int) Math.floor(wx / SIDE), j = (int) Math.floor(wz / SIDE); long key = key(i, j);
            if (key != here || last != this) {
                if (law == null) for (Share u : unseen) if (u.born <= born && !u.mine.containsKey(key)) {
                    double mx = (i + .5) * SIDE, mz = (j + .5) * SIDE, r = Math.hypot(Math.max(Math.abs(mx - u.x) - SIDE / 2., 0), Math.max(Math.abs(mz - u.z) - SIDE / 2., 0)); if (r >= u.law.outer()) continue;      // to its nearest place, which gives most
                    // under a charge in the air it lifts nothing up to the first distance
                    if (Math.hypot(Math.abs(mx - u.x) + SIDE / 2., Math.abs(mz - u.z) + SIDE / 2.) > u.law.r()[0]) r = Math.max(r, u.law.r()[0]);
                    double took = u.law.lifted(kind, r, 0, 1e9).fine();
                    if (took > 0 && !Double.isNaN(u.from) && !ground.blown(u.x - originX, u.from, u.z - originZ, mx - originX, height, mz - originZ)) took = 0;
                    if (took > 0) u.square(ground, kind, wx, height, wz, took, u.law.once(kind)); u.mine.putIfAbsent(key, 0);      // asked once
                }
                long was = taken.get(key); own = mine.get(key); before = Math.max((was == -1 || born - when(was) > AGAIN ? 0 : much(was)) - own, 0); since = was == -1 ? born : Math.max(born, when(was)); here = key; last = this;
            }
            double gives = Math.clamp(most - before, 0, wants);
            if (gives > own) { own = gives; mine.put(key, (float) own); taken.put(key, pack(since, before + own)); if (taken.size() > MOST) thin(); }
            return gives;
        }

        /** It was over before the engine met it, and lifts nothing: from ({@code x}, {@code z}) of the engine it has taken what it took. */
        void unseen(Front law, double x, double from, double z) { this.law = law; this.x = x + originX; this.from = from; this.z = z + originZ; unseen.removeIf(u -> born - u.born > AGAIN); unseen.add(this); }

        /** Its event is told anew: all it took lies there again. */
        void back() {
            last = null; unseen.remove(this);
            for (var e : mine.long2FloatEntrySet()) {
                long was = taken.get(e.getLongKey()); if (was == -1) continue;
                float left = much(was) - e.getFloatValue(); if (left > 1e-6) taken.put(e.getLongKey(), pack(when(was), left)); else taken.remove(e.getLongKey());
            }
            mine.clear();
        }
    }

    private static long key(int i, int j) { return (long) i << 32 | j & 0xFFFFFFFFL; }
    /** The clock in twentieths of a second over the amount; it begins at 0 as one joins, so what was before is under it. */
    private static long pack(double when, double much) { return Math.round(when * 20) << 32 | Float.floatToIntBits((float) much) & 0xFFFFFFFFL; }
    private static double when(long was) { return (int) (was >> 32) / 20.; }
    private static float much(long was) { return Float.intBitsToFloat((int) was); }

    /** The oldest go first. */
    private void thin() {
        double last = Double.NEGATIVE_INFINITY; for (long was : taken.values()) last = Math.max(last, when(was));
        for (double old = AGAIN; taken.size() > MOST / 2 && old > .05; old /= 2) { double before = last - old; taken.values().removeIf((long was) -> when(was) < before); }
        if (taken.size() > MOST) taken.clear();
    }
}
