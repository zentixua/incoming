package ua.zentix.incoming.entity.flight;

import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.guidance.MissileForecast;
import ua.zentix.incoming.guidance.Route;

import java.util.function.Supplier;

/**
 * A projectile's {@link MissileForecast} as last computed; unsaved: computed again after load. Computed again once a twentieth of
 * it has passed, at every turn point and when the target moves by as much: some twenty simulated ticks per tick of flight at any
 * range.
 */
public final class FlightAhead {
    @Nullable
    private MissileForecast forecast;
    /** What {@link #forecast} was computed for: age, on the launcher or not, airburst or not, target point, route and its passed points. */
    private int madeAt, point;
    private boolean waiting, airBurst;
    private Vec3 aim = Vec3.ZERO;
    @Nullable
    private Route route;

    /** The forecast for the flight as it is now, by {@code fly} if the last one no longer holds. */
    public MissileForecast at(int age, boolean waiting, boolean airBurst, Vec3 aim, @Nullable Route route, Supplier<MissileForecast> fly) {
        int point = route == null ? 0 : route.index();
        boolean fresh = forecast != null && age >= madeAt && age - madeAt <= forecast.ticks() / 20 && this.waiting == waiting
                && this.route == route && this.airBurst == airBurst && this.point == point && aim.distanceTo(this.aim) <= forecast.blocks() / 20;
        if (!fresh) {
            forecast = fly.get();
            this.airBurst = airBurst;
            madeAt = age;
            this.waiting = waiting;
            this.route = route;
            this.point = point;
            this.aim = aim;
        }
        return forecast;
    }

    /** Ticks flown since the forecast was computed. */
    private int flown(int age) {
        return waiting ? 0 : age - madeAt;
    }

    /** Ticks left of the forecast flight. */
    public int ticksLeft(int age) {
        return forecast == null ? 0 : Math.max(0, forecast.ticks() - flown(age));
    }

    /** Path left of the forecast flight, blocks. */
    public double blocksLeft(int age) {
        return forecast == null ? 0 : forecast.blocks() * (1 - (double) flown(age) / Math.max(1, forecast.ticks()));
    }
}
