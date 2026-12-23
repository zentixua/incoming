package ua.zentix.incoming.guidance;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.entity.flight.ProximityFuse;
import ua.zentix.incoming.strike.WeaponSpec;

/**
 * The rest of a cruise missile's flight, flown ahead of time by its own autopilot ({@link MissileAutopilot}) and launch
 * law ({@link WeaponSpec.LaunchProfile#boost}) on copies, over level ground at the aim's height and with nothing in the
 * way: time to impact and path. A missile near its target arrives high from its launch climb and may fly past and come
 * back ({@link Autopilot.Reapproach}); whether it does hangs on its height, speed and turn at that moment, and a loop
 * more or less doubles the flight, so the answer comes from the law that decides it rather than from the route's
 * geometry. Pure code without a Minecraft world.
 *
 * @param ticks ticks of flight to the aim (waiting on the launcher and ignition not counted)
 * @param blocks path flown, blocks
 */
public record MissileForecast(int ticks, double blocks) {
    /** Longest flight looked ahead, ticks: a target it cannot catch ends the forecast here. */
    private static final int HORIZON = 12_000;

    /** Horizontal distance from the aim at which an airburst warhead goes off at {@code speed}, blocks. */
    public static double burstRange(double speed) {
        return speed * 2 + 12;
    }

    /**
     * @param autopilot decisions of the approach so far; not touched
     * @param flight controls now; not touched
     * @param speed speed now, blocks/tick; on the launcher, the speed it leaves the rail with
     * @param phaseAge ticks in {@code phase}
     * @param route route ahead, null straight to the aim; not touched
     * @param airBurst the warhead bursts on the first pass over the aim ({@link #burstRange})
     */
    public static MissileForecast of(WeaponSpec.Airframe air, MissileAutopilot autopilot, FlightController flight, Vec3 pos, double speed,
                                     FlightPhase phase, int phaseAge, @Nullable Route route, Vec3 aim, boolean airBurst) {
        Ahead c = new Ahead(flight.copy(), pos, speed, phase, phaseAge);
        Route way = route == null ? Route.direct() : route.copy();
        MissileAutopilot pilot = new MissileAutopilot(air) {
            @Override
            double terrain(Craft craft, Vec3 aim, Vec3 nav, Autopilot.Turn turn, boolean finalLeg) {
                return aim.y;
            }
        };
        CompoundTag decisions = new CompoundTag();
        autopilot.save(decisions);
        pilot.load(decisions);
        // off the launcher the fuze arms by distance; later in flight it already has
        Vec3 from = phase.launching() ? pos : null;
        double blocks = 0;
        int ticks = 0;
        WeaponSpec.LaunchProfile launch = air.launchProfile();
        if (phase.launching() && launch != null) {
            for (int age = phase == FlightPhase.BOOST ? phaseAge + 1 : 1; age <= launch.boostTicks(); age++, ticks++) {
                c.speed = launch.boost(c.flight, c.speed, age);
                blocks += c.step();
            }
            c.setPhase(FlightPhase.CLIMB);
        }
        for (; ticks < HORIZON; ticks++) {
            c.age++;
            way.update(c.pos, c.speed, air.handling(), aim);
            Vec3 point = way.current();
            // tested before steering, as the missile itself does
            if (airBurst && point == null && Math.hypot(aim.x - c.pos.x, aim.z - c.pos.z) <= burstRange(c.speed)
                    && ProximityFuse.armed(c.phase, c.pos, from)) {
                return new MissileForecast(ticks, blocks);
            }
            pilot.fly(c, aim, point == null ? aim : new Vec3(point.x, aim.y, point.z), point == null);
            double left = c.pos.distanceTo(aim);
            if (point == null && left <= c.speed + air.reachPad()) return new MissileForecast(ticks + 1, blocks + left);
            blocks += c.step();
            // over level ground the flight ends at the aim's height, a dive's last step included
            if (c.phase == FlightPhase.TERMINAL && c.pos.y < aim.y - air.reachPad()) break;
        }
        return new MissileForecast(ticks, blocks);
    }

    /** The missile ahead of time: open air over level ground. */
    private static final class Ahead implements Craft {
        private final FlightController flight;
        private Vec3 pos;
        private double speed;
        private FlightPhase phase;
        private int age;

        Ahead(FlightController flight, Vec3 pos, double speed, FlightPhase phase, int age) {
            this.flight = flight;
            this.pos = pos;
            this.speed = speed;
            this.phase = phase;
            this.age = age;
        }

        /** Flies one tick along the nose; the distance, blocks. */
        double step() {
            pos = pos.add(flight.forward().scale(speed));
            return speed;
        }

        @Override
        public Vec3 position() {
            return pos;
        }

        @Override
        public FlightController flight() {
            return flight;
        }

        @Override
        public double speed() {
            return speed;
        }

        @Override
        public void setSpeed(double v) {
            speed = v;
        }

        @Override
        public FlightPhase phase() {
            return phase;
        }

        @Override
        public int phaseAge() {
            return age;
        }

        @Override
        public void setPhase(FlightPhase next) {
            if (next == phase) return;
            phase = next;
            age = 0;
        }

        @Override
        public double relief(int x, int z) {
            return Double.NEGATIVE_INFINITY;
        }

        @Override
        public double clearAlong(Vec3 to, double margin) {
            return Double.POSITIVE_INFINITY;
        }

        @Override
        public boolean covered(Vec3 aim, double margin) {
            return false;
        }
    }
}
