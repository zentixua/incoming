package ua.zentix.incoming.client.matter.source;

import java.util.ArrayList;
import java.util.List;

/**
 * One cause over time: totals and a table of moments (age, share of the totals already released, shape), straight between them. What a
 * time step gets is totals × (share at its end − share at its start), so any division into steps releases exactly the totals, on every
 * client and at every frame rate.
 *
 * @param total  everything it releases
 * @param keys   moments in order of age, shares 0 … 1 never falling, one kind of shape
 * @param dust   whose dust and grains these are (colour)
 * @param uneven 0 (even) … 1: how much its release differs by direction ({@link Unevenness}); amounts do not change
 * @param seed   of that difference
 */
public record Emitter(Amounts total, List<Key> keys, Dust dust, double uneven, long seed) {
    /** Share {@code share} of the totals is out by age {@code age}, s; the matter is born in {@code shape} then. */
    public record Key(double age, double share, Shape shape) {}

    public Emitter {
        keys = List.copyOf(keys);
        if (keys.size() < 2) throw new IllegalArgumentException("an emitter needs a start and an end");
        if (keys.getFirst().share() != 0 || keys.getLast().share() != 1) throw new IllegalArgumentException("shares run from 0 to 1");
        for (int i = 1; i < keys.size(); i++) {
            Key a = keys.get(i - 1), b = keys.get(i);
            if (!(b.age() > a.age()) || b.share() < a.share() || a.shape().kind() != b.shape().kind())
                throw new IllegalArgumentException("moments out of order: " + a + ", " + b);
        }
    }

    /** Release at an even rate from {@code from} to {@code until}, s, out of a shape that stays. */
    public static Emitter steady(Amounts total, double from, double until, Shape shape, Dust dust, double uneven, long seed) {
        return new Emitter(total, List.of(new Key(from, 0, shape), new Key(until, 1, shape)), dust, uneven, seed);
    }

    /** Course of a release: what share is out, and the shape, at share {@code f} of its duration. */
    public interface Course {
        double share(double f);

        Shape shape(double f);
    }

    /** {@code n} even steps of {@code course} from {@code from} to {@code until}, s; the course's last share is stretched to 1. */
    public static Emitter of(Amounts total, double from, double until, int n, Course course, Dust dust, double uneven, long seed) {
        List<Key> keys = new ArrayList<>(n + 1);
        double all = course.share(1);
        for (int i = 0; i <= n; i++) {
            double f = (double) i / n;
            keys.add(new Key(from + (until - from) * f, i == 0 ? 0 : i == n ? 1 : course.share(f) / all, course.shape(f)));
        }
        return new Emitter(total, keys, dust, uneven, seed);
    }

    public double start() {
        return keys.getFirst().age();
    }

    public double end() {
        return keys.getLast().age();
    }

    /** Share of the totals out by {@code age}. */
    public double share(double age) {
        if (age <= start()) return 0;
        if (age >= end()) return 1;
        int i = after(age);
        Key a = keys.get(i - 1), b = keys.get(i);
        return a.share() + (b.share() - a.share()) * (age - a.age()) / (b.age() - a.age());
    }

    /** Shape at {@code age}, the nearest one before the start and after the end. */
    public Shape shape(double age) {
        if (age <= start()) return keys.getFirst().shape();
        if (age >= end()) return keys.getLast().shape();
        int i = after(age);
        Key a = keys.get(i - 1), b = keys.get(i);
        return a.shape().mix(b.shape(), (age - a.age()) / (b.age() - a.age()));
    }

    /** Released from age {@code from} to {@code until}. */
    public Amounts released(double from, double until) {
        double f = share(until) - share(from);
        return f <= 0 ? Amounts.NONE : total.times(f);
    }

    /** Rate at {@code age}, per second: soot, dust and mist m²/s, heat m⁴/s³, gas m³/s, push m⁴/s². */
    public Amounts rate(double age) {
        if (age < start() || age >= end()) return Amounts.NONE;
        int i = after(age);
        Key a = keys.get(i - 1), b = keys.get(i);
        return total.times((b.share() - a.share()) / (b.age() - a.age()));
    }

    private int after(double age) {
        int lo = 0, hi = keys.size() - 1;
        while (hi - lo > 1) {
            int mid = (lo + hi) >>> 1;
            if (keys.get(mid).age() <= age) lo = mid;
            else hi = mid;
        }
        return hi;
    }
}
