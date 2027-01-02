package ua.zentix.scene.sound;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import ua.zentix.base.api.Vent;
import ua.zentix.base.api.sound.Propagation;

class RoarTest {
    private static final Propagation.Weather DAY = Propagation.Weather.NOON;
    private static final Vec3 EAR = Vec3.ZERO;

    private static Roar.Source at(double x, double z, double area, double wide, double speed, double kelvin) {
        Vec3 p = new Vec3(x, 0, z);
        return new Roar.Source(p, blows(p, area, wide, speed, kelvin));
    }

    /** An opening whose stream is so fast. */
    private static Vent blows(Vec3 at, double area, double wide, double speed, double kelvin) {
        double low = 0, high = 1e6;
        for (int i = 0; i < 80; i++) {
            double kg = (low + high) / 2;
            if (new Vent(at, new Vec3(-1, 0, 0), area, wide, kg, kelvin).speed() < speed) low = kg;
            else high = kg;
        }
        return new Vent(at, new Vec3(-1, 0, 0), area, wide, high, kelvin);
    }

    private static double lufs(Roar.Source... s) {
        var all = Roar.heard(EAR, List.of(s), DAY);
        float v = all.isEmpty() ? 0 : Roar.volume(all.getFirst(), DAY);
        return Loudness.MOTOR_LUFS + 20 * Math.log10(v);
    }

    /** From a gale to nothing: a cave's mouth of 12 m² at 30 m, as its gas leaves. The mark: over a creeper's fuse while it blows, gone with the last breath, never over a blast. */
    @Test
    void theMouthOfACave() {
        double gale = lufs(at(30, 0, 12, 3, 400, 1200)), strong = lufs(at(30, 0, 12, 3, 150, 700)), slow = lufs(at(30, 0, 12, 3, 40, 400)), breath = lufs(at(30, 0, 12, 3, 5, 300));
        System.out.printf("a cave's mouth at 30 m: 400 m/s %.1f LUFS, 150 %.1f, 40 %.1f, 5 %.1f%n", gale, strong, slow, breath);
        assertTrue(gale > strong && strong > slow && slow > breath);
        assertTrue(gale <= Loudness.CEILING_LUFS + Loudness.LIFT_DB && gale > Loudness.GAME_ZOMBIE_LUFS, "" + gale);
        assertTrue(strong > Loudness.GAME_COW_LUFS, "" + strong);
        assertTrue(breath < -55, "" + breath);
    }

    /** It sinks into the background and does not stop there: with each twentieth of its speed it loses a few decibels at most, until nothing is left. */
    @Test
    void itsEndIsNoDoorThatShuts() {
        double was = lufs(at(30, 0, 9, 3, 200, 400));
        for (double v = 190; was > -85; v *= .95) {
            double is = lufs(at(30, 0, 9, 3, v, 400));
            assertTrue(is < was && was - is < 2.5, v + " m/s: " + was + ", " + is);
            was = is;
        }
    }

    /** Only what is about as fast as sound or faster is full of little shocks. */
    @Test
    void aFastStreamCrackles() {
        double[] share = new double[3];
        for (int i = 0; i < 3; i++) share[i] = Roar.heard(EAR, List.of(at(30, 0, 4, 2, new double[]{150, 380, 600}[i], 900)), DAY).getFirst().shocks;
        assertEquals(0, share[0]);
        assertTrue(share[1] > .2 && share[1] < .8, "" + share[1]);
        assertEquals(1, share[2]);
    }

    @Test
    void aWindowIsHigherThanACaveAndASlitHigherStill() {
        double cave = Roar.pitch(.2 * 150 / 5), window = Roar.pitch(30), slit = Roar.pitch(.2 * 150 / .2);
        assertTrue(cave >= .5 && cave < .6 && window == 1 && slit > 1.8 && slit <= 2, cave + " " + window + " " + slit);
    }

    /** Twelve windows of one front are one roar with the power of all; what is on the other side is another. Never more than there are voices. */
    @Test
    void nearOnesAreOneAndNoneIsLost() {
        List<Roar.Source> front = new ArrayList<>();
        for (int i = 0; i < 12; i++) front.add(at(40, i - 6, 1, 1, 120, 600));
        var one = Roar.heard(EAR, front, DAY);
        assertEquals(1, one.size());
        double single = Roar.heard(EAR, List.of(front.get(6)), DAY).getFirst().level();
        assertEquals(10 * Math.log10(12), one.getFirst().level() - single, .3);
        front.add(at(-40, 0, 1, 1, 120, 600));
        assertEquals(2, Roar.heard(EAR, front, DAY).size());
        for (int i = 0; i < 20; i++) front.add(at(60 * Math.cos(i), 60 * Math.sin(i), 1, 1, 90, 600));
        var all = Roar.heard(EAR, front, DAY);
        assertEquals(Roar.VOICES, all.size());
        double sum = 0, each = 0;
        for (var h : all) sum += h.power;
        for (var s : front) each += Roar.heard(EAR, List.of(s), DAY).getFirst().power;
        assertEquals(each, sum, each * 1e-6, "the power of all is there");
    }
}
