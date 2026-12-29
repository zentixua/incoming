package ua.zentix.incoming.guidance;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.strike.WeaponSpec;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The B-2 as {@link BomberAutopilot} flies it: over into its turn like a large aircraft, and still to every drop. */
class BomberFlightTest {
    private static final WeaponSpec.Airframe AIR = WeaponSpec.BUNKER.airframe();
    private static final WeaponSpec.Handling B2 = AIR.handling();
    private static final double RATIO = 145.0 / 170, CRUISE = 12;
    /** Bank of the departure at most, degrees: 1.6 g; the way in may take the airframe's whole load. */
    private static final double DEPARTURE_BANK = 51;

    private static AutopilotPropertiesTest.Model aloft() {
        return new AutopilotPropertiesTest.Model((x, z) -> 0, new Vec3(0, 170, 0), CRUISE);
    }

    private static void step(AutopilotPropertiesTest.Model m) {
        m.setSpeed(AIR.airspeed(m.speed, CRUISE, m.flight.forward().y));
        m.pos = m.pos.add(m.flight.forward().scale(m.speed));
    }

    /** Bank after each tick of the departure, begun as {@code m} flies. */
    private static double[] departure(AutopilotPropertiesTest.Model m, float side, int ticks) {
        double[] bank = new double[ticks];
        for (int t = 0; t < ticks; t++) {
            BomberAutopilot.depart(m, t, side, B2);
            step(m);
            bank[t] = m.flight.bank();
        }
        return bank;
    }

    private static void smooth(double before, double[] bank) {
        double was = before, rate = Double.NaN;
        for (int t = 0; t < bank.length; t++) {
            double now = bank[t] - was;
            assertTrue(Math.abs(now) <= B2.rollRate() / 20 + 1e-3, "tick " + t + ": rolls " + now + "°");
            if (!Double.isNaN(rate)) assertTrue(Math.abs(now - rate) <= B2.rollOnset() / 400 + 1e-3, "tick " + t + ": the roll jumps from " + rate + " to " + now + "°/tick");
            was = bank[t];
            rate = now;
        }
    }

    /** From level flight: nothing in the first instant, no steep bank within the first second, one way over, held, and one way back. */
    @Test
    void goesOverSmoothlyAfterTheDrop() {
        for (float side : new float[] {1, -1}) {
            int turn = B2.bombing().egressTurnTicks();
            double[] bank = departure(aloft(), side, turn + 80);
            smooth(0, bank);
            assertTrue(side * bank[3] < 2, "at .2 s " + bank[3]);
            assertTrue(side * bank[19] > 10 && side * bank[19] < 25, "at 1 s " + bank[19]);
            assertTrue(side * bank[59] > 35, "at 3 s " + bank[59]);
            for (int t = 1; t < bank.length; t++) {
                assertTrue(side * bank[t] <= DEPARTURE_BANK, "tick " + t + ": " + bank[t]);
                double over = side * (bank[t] - bank[t - 1]);
                assertTrue(t < turn ? over > -0.1 : over < 0.1 && side * bank[t] > -0.1, "tick " + t + " goes back: " + bank[t - 1] + " to " + bank[t]);
            }
            assertEquals(0, bank[bank.length - 1], 0.1);
        }
    }

    /** Recalled in its hardest turn it eases into the gentler one: neither the roll nor the turn is cut. */
    @Test
    void recalledInATurnEasesOutOfIt() {
        for (int before = 1; before <= 80; before++) {
            AutopilotPropertiesTest.Model m = aloft();
            Vec3 aside = new Vec3(-20000, 0, 0);
            for (int t = 0; t < before; t++) {
                BomberAutopilot.approach(m, aside, 170, true, true, B2);
                step(m);
            }
            double was = m.flight.bank(), turned = m.flight.yawRate();
            double[] bank = new double[120];
            for (int t = 0; t < bank.length; t++) {
                BomberAutopilot.depart(m, t, 1, B2);
                step(m);
                bank[t] = m.flight.bank();
                // the steepest part of a turn goes fastest: 10° of bank at 83° are half of it
                assertTrue(Math.abs(m.flight.yawRate() - turned) < 0.3, "recalled at " + before + ", tick " + t + ": turn from " + turned + " to " + m.flight.yawRate());
                turned = m.flight.yawRate();
            }
            smooth(was, bank);
            assertTrue(bank[119] > 35 && bank[119] < DEPARTURE_BANK, "bank " + bank[119]);
        }
    }

    /** Leaving the ticking chunks makes a copy from the save: it rolls on from there tick for tick. */
    @Test
    void savedInItsRollGoesOnTheSame() {
        for (int at = 1; at < 60; at++) {
            AutopilotPropertiesTest.Model a = aloft(), b = aloft();
            departure(a, 1, at);
            CompoundTag tag = new CompoundTag();
            a.flight.save(tag);
            b.flight.load(tag);
            b.pos = a.pos;
            b.speed = a.speed;
            for (int t = at; t < at + 40; t++) {
                BomberAutopilot.depart(a, t, 1, B2);
                BomberAutopilot.depart(b, t, 1, B2);
                step(a);
                step(b);
                assertEquals(a.flight.bank(), b.flight.bank(), 0f);
                assertEquals(a.flight.yaw(), b.flight.yaw(), 0f);
            }
        }
    }

    /**
     * Through an operator's points anywhere, it finishes its last turn on the run and drops with its wings level. With the heading taken straight for the
     * target's to the last, half of the routes ended in a drop at 40° of bank and more.
     */
    @Test
    void dropsLevelAfterARoute() {
        SplittableRandom r = new SplittableRandom(5);
        int over = 0, routes = 150;
        for (int i = 0; i < routes; i++) {
            List<Vec3> via = new ArrayList<>();
            for (int k = r.nextInt(1, 4); k > 0; k--) via.add(new Vec3(r.nextDouble(-5000, 5000), 0, r.nextDouble(-5000, 5000)));
            Vec3 aim = new Vec3(r.nextDouble(-4000, 4000), 0, r.nextDouble(-4000, 4000)), last = via.getLast();
            Vec3 dir = new Vec3(aim.x - last.x, 0, aim.z - last.z).normalize();
            // as BomberEntity.routeThrough
            via.add(aim.subtract(dir.scale(145 + 2 * WeaponSpec.BUNKER.capture())));
            AutopilotPropertiesTest.Model m = aloft();
            m.flight.set(FlightController.anglesTo(m.pos, via.getFirst())[0], 0);
            assertTrue(drop(m, Route.operator(via, m.pos), aim, aim, 0) >= 0, "never dropped on " + aim + " through " + via);
            if (Math.abs(m.flight.bank()) > 5) over++;
        }
        assertTrue(over <= routes / 50, over + " of " + routes + " routes dropped in a bank");
    }

    @Test
    void dropsOnRetargets() {
        retargets(100);
    }

    @Tag("manual")
    @Test
    void dropsOnEveryRetarget() {
        retargets(2000);
    }

    /** Given another target anywhere round it at any moment of the run, it comes to a drop that hits. */
    private static void retargets(int runs) {
        SplittableRandom r = new SplittableRandom(1);
        for (int i = 0; i < runs; i++) {
            Vec3 first = new Vec3(0, 0, 3000), then = new Vec3(r.nextDouble(-2500, 2500), 0, r.nextDouble(-1500, 4500));
            int at = r.nextInt(10, 200);
            assertTrue(drop(aloft(), Route.direct(), first, then, at) >= 0, "never dropped on " + then + " given at tick " + at);
        }
    }

    /** Tick of the drop, −1: none; {@code m} stays as it flew then. */
    private static int drop(AutopilotPropertiesTest.Model m, Route route, Vec3 first, Vec3 then, int at) {
        for (int t = 0; t < 4000; t++) {
            Vec3 aim = t < at ? first : then;
            route.update(m.pos, m.speed, B2, aim);
            boolean run = route.finished();
            if (run && !BombDrop.passed(m.pos, aim, m.flight.yaw()) && BombDrop.releaseNow(m.pos, m.flight.forward().scale(m.speed), aim, RATIO)) return t;
            boolean steer = !run || Math.hypot(aim.x - m.pos.x, aim.z - m.pos.z) > 145 + B2.bombing().turnClearance();
            Vec3 point = run ? aim : route.current();
            BomberAutopilot.approach(m, new Vec3(point.x, 0, point.z), 170, run, steer, B2);
            step(m);
        }
        return -1;
    }
}
