package ua.zentix.incoming.client.flight;

import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.entity.ArrivalQueue;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.strike.WeaponType;

import java.util.List;
import java.util.UUID;

/** The client's paths without a world, tick by tick as the game goes: packets of a tick first, then the tick itself, in it the entities and the far flights. */
public final class FlightPlay implements AutoCloseable {
    private static final WeaponType WEAPON = WeaponType.MISSILE;

    public FlightPlay() {
        FlightTracks.reset();
        at(0);
    }

    private static void at(long tick) {
        try {
            var f = FlightTracks.class.getDeclaredField("tick");
            f.setAccessible(true);
            f.setLong(null, tick);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /** Client tick {@code now} begins; its packets have been handled. */
    public void tick(long now) {
        FlightTracks.due();
        at(now);
    }

    /** The entities have ticked. */
    public void far() {
        FlightTracks.play(true);
    }

    /** The entity stands at {@code pos} after this tick. */
    public void entity(UUID id, Vec3 pos, Vec3 velocity, FlightPhase phase, int age, Vec3 aim, ArrivalQueue arrivals) {
        FlightTracks.track(id, WEAPON, false).drawn(FlightTracks.now(), pos, velocity, 0, 0, 0, phase.ordinal(), age, aim, arrivals);
        FlightTracks.came(id);
    }

    public void hear(long server, boolean whole, S2C.FarFlight... flights) {
        FlightTracks.hear(new S2C.FarFlights(List.of(flights), server, whole));
    }

    public static S2C.FarFlight packet(UUID id, int period, Vec3 pos, Vec3 velocity, FlightPhase phase, int age, Vec3 aim) {
        return new S2C.FarFlight(id, WEAPON.id(), false, false, period == S2C.FarFlights.PERIOD, pos, velocity, 0, 0, 0, phase.ordinal(), age, aim);
    }

    public void landed(UUID id, Vec3 at, Runnable show) {
        FlightTracks.landed(id, at, show);
    }

    public void intercepted(UUID id, Vec3 at, Runnable show) {
        FlightTracks.intercepted(id, at, show);
    }

    /** Where it is drawn at {@code time}; null: it is not. */
    @Nullable
    public static Vec3 drawn(UUID id, double time) {
        FlightTrack t = FlightTracks.get(id);
        double[] p = new double[3];
        return t == null || t.isDead() && time > t.deathTick() || !t.predict(time, p) ? null : new Vec3(p[0], p[1], p[2]);
    }

    /** How it was shown till its entity came at {@code at}; null: it was not. */
    @Nullable
    public static ArrivalQueue.Way way(UUID id, Vec3 at, Vec3 step) {
        Vec3 drawn = drawn(id, FlightTracks.now());
        return drawn == null ? null : FlightTracks.way(id, at, 0, 0, step, drawn);
    }

    @Override
    public void close() {
        FlightTracks.reset();
        at(0);
    }
}
