package ua.zentix.base.api;

import it.unimi.dsi.fastutil.ints.Int2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.Base;
import ua.zentix.base.inside.VentsWire;

/**
 * The gas of one event by the openings it goes through, for who sees and hears it: a law that works out air says every tick what goes where ({@link #now}), as often as it likes. Players go on
 * with what they were told last, fading as it did, and are told anew only when that is no longer so; a burst room is some tens of messages of thirty bytes. Late joiners get what blows then. Server thread.
 */
public final class Vents {
    /** What is said of an opening. {@code fades}: seconds in which it falls to a third (1/e), infinite: it does not; {@code said}: game time. */
    public record Said(int key, Vent vent, double fades, long said) {
        public Vent at(double gameTime) {
            return vent.times(Math.exp(-Math.max(0, gameTime - said) / 20 / fades));
        }
    }

    public static final Running.Type<List<Said>> TYPE = Running.type(Base.id("gas"), StreamCodec.of(VentsWire::all, VentsWire::all));
    public static final Running.News NEWS = Running.news(Base.id("gas"));

    /** Told anew when the stream is off by this share of the strongest it has been; below {@link #NOTHING} of that it is over. */
    private static final double OFF = .15, NOTHING = .01;
    /** Its middle is told anew when it is so far off, m: a hole that grows. */
    private static final double MOVED = .5;
    private static final double QUICKEST = .05, SLOWEST = 120;

    private static final class One {
        Said said;
        Vent last;
        Vec3 told;
        long lastAt;
        double most, fastest;
    }

    private final ServerLevel level;
    private final Running.Event<List<Said>> event;
    private final Int2ObjectLinkedOpenHashMap<One> open = new Int2ObjectLinkedOpenHashMap<>();

    private Vents(ServerLevel level, Cause cause, Vec3 at, double reach) {
        this.level = level;
        event = Running.start(level, TYPE, cause, at, reach, List.of());
        event.newcomers(() -> open.values().stream().map(o -> o.said).toList());
    }

    /** Client: an opening as it is told of. {@code known}: what was said of one before; null: it was told of before this player came, and that is all there is to it. */
    public static @Nullable Said read(byte[] what, IntFunction<@Nullable Said> known, long now) {
        return VentsWire.one(what, known, now);
    }

    /** Loads the class, and so registers what it tells. */
    public static void load() {}

    /** @param reach how far off it is still seen or heard, m */
    public static Vents open(ServerLevel level, Cause cause, Vec3 at, double reach) {
        return new Vents(level, cause, at, reach);
    }

    /** What goes through an opening in this tick. {@code key}: the event's own number for it, the same as long as it is the same hole. */
    public void now(int key, Vent v) {
        long now = level.getGameTime();
        One o = open.get(key);
        boolean fresh = o == null;
        if (fresh) {
            if (v.kg() == 0) return;
            open.put(key, o = new One());
        }
        o.most = Math.max(o.most, Math.abs(v.kg()));
        o.fastest = Math.max(o.fastest, v.speed());
        boolean over = Math.abs(v.kg()) < NOTHING * o.most;
        if (fresh || over || moved(o, v) || off(o, v, o.said.at(now))) {
            Said said = new Said(key, over ? v.times(0) : v, fresh ? Double.POSITIVE_INFINITY : fades(o, v, now), now);
            o.said = said;
            event.tell(NEWS, VentsWire.one(said, fresh || moved(o, v)));
            if (fresh || moved(o, v)) o.told = v.at();
        }
        o.last = v;
        o.lastAt = now;
        if (over) open.remove(key);
    }

    private static boolean moved(One o, Vent v) {
        return o.told != null && o.told.distanceToSqr(v.at()) > MOVED * MOVED;
    }

    private static boolean off(One o, Vent v, Vent told) {
        return Math.abs(v.kg() - told.kg()) > OFF * o.most || Math.abs(v.speed() - told.speed()) > OFF * o.fastest || Math.abs(v.kelvin() / told.kelvin() - 1) > OFF
                || Math.abs(v.area() / told.area() - 1) > OFF;
    }

    /** As it has faded since the last word of the law; what grows or turns is taken to last. */
    private static double fades(One o, Vent v, long now) {
        double k = v.kg() / o.last.kg(), s = (now - o.lastAt) / 20.;
        return k > 0 && k < 1 && s > 0 ? Math.clamp(-s / Math.log(k), QUICKEST, SLOWEST) : Double.POSITIVE_INFINITY;
    }

    /** All that goes through in this tick, by {@link Openings}; what is not among them is shut. */
    public void now(List<Openings.One> all) {
        IntOpenHashSet left = new IntOpenHashSet(open.keySet());
        for (Openings.One o : all) {
            now(o.key(), o.vent());
            left.remove(o.key());
        }
        left.forEach(this::shut);
    }

    /** The hole is walled up, or the law is done with it. */
    public void shut(int key) {
        One o = open.get(key);
        if (o != null) now(key, o.last.times(0));
    }

    /** Openings that blow. */
    public int count() {
        return open.size();
    }

    public void end() {
        for (int key : new ArrayList<>(open.keySet())) shut(key);
        event.end();
    }
}
