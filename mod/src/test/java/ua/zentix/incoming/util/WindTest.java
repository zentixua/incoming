package ua.zentix.incoming.util;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import ua.zentix.base.api.StandardAtmosphere;
import ua.zentix.base.api.Wind;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Wind of the world: one for the server and client (only depending on time), the nuke scatter, smoothly, weaker near the ground. */
class WindTest {
    @Test
    void sameForEveryoneAtTheSameTime() {
        for (long t : new long[]{0, 12_345, 24_000, 1_000_000, -5}) assertEquals(Wind.at(t), Wind.at(t));
    }

    /**
     * Limit (not physical): the wind's period is 24 000 game ticks whatever the day length, because it reads game time
     * only (a sleep or {@code /time} jump never swings it); the guide's deviation list states the same period.
     */
    @Test
    void windStaysOnGameTicks() throws Exception {
        assertEquals(24_000, Wind.DAY);
        String en = Files.readString(Path.of("../docs/guide/not-physical.md"), StandardCharsets.UTF_8);
        String ru = Files.readString(Path.of("../docs/guide/ru/not-physical.md"), StandardCharsets.UTF_8);
        assertTrue(en.contains("| Wind | ") && en.contains("every 24 000 game ticks") && en.contains("72 winds"), "not-physical.md lists the wind period");
        assertTrue(ru.contains("| Ветер | ") && ru.contains("каждые 24 000 игровых тиков") && ru.contains("72 ветра"), "ru/not-physical.md lists the wind period");
    }

    @Test
    void eachDayDrawsFromTheNukesRange() {
        for (long day = 0; day < 200; day++) {
            Wind w = Wind.at(day * 24_000);
            assertTrue(w.speed() >= 5 - 1e-9 && w.speed() <= 15 + 1e-9, "day " + day + ": " + w.speed());
        }
    }

    @Test
    void turnsSmoothlyBetweenDays() {
        for (long t = 0; t < 5 * 24_000; t += 20) {
            Wind a = Wind.at(t), b = Wind.at(t + 20);
            double dx = a.speed() * a.x() - b.speed() * b.x(), dz = a.speed() * a.z() - b.speed() * b.z();
            assertTrue(Math.sqrt(dx * dx + dz * dz) < 0.05, "in a second the wind does not jump: " + t);
        }
    }

    /** Every day the wind aloft is turned by 40–100° to one side or the other, evenly with height, smoothly between days. */
    @Test
    void turnsWithHeight() {
        int left = 0;
        for (long day = 0; day < 200; day++) {
            double turn = Math.toDegrees(aloft(day * 24_000));
            assertTrue(Math.abs(turn) >= 40 - 1e-9 && Math.abs(turn) <= 100 + 1e-9, "day " + day + ": " + turn);
            if (turn < 0) left++;
        }
        assertTrue(left > 60 && left < 140, "to one side on " + left + " days of 200");
        for (long t = 0; t < 5 * 24_000; t += 20) assertEquals(aloft(t), aloft(t + 20), 0.005, "a jump at " + t);
        double low = Wind.at(0, 1000, 0, 0).direction();
        assertEquals(low, Wind.at(0, 10, 0, 0).direction(), 0, "one direction up to 1 km");
        assertEquals(aloft(0) / 2, Wind.at(0, 5500, 0, 0).direction() - low, 1e-9);
        assertEquals(aloft(0), Wind.at(0, 20_000, 0, 0).direction() - low, 1e-9);
    }

    private static double aloft(long t) {
        return Wind.at(0, Wind.ALOFT, 0, t).direction() - Wind.at(0, Wind.REFERENCE, 0, t).direction();
    }

    /** From place to place the wind swerves by at most 40° about the world's wind, smoothly, the same whoever asks. */
    @Test
    void swervesFromPlaceToPlace() {
        double most = 0;
        for (long t : new long[]{0, 30_000, 999_999}) for (double x = -60_000; x < 60_000; x += 500) {
            double d = Wind.at(x, 100, 3 * x, t).direction() - Wind.at(t).direction();
            most = Math.max(most, Math.abs(d));
            assertEquals(d, Wind.at(x + 50, 100, 3 * x, t).direction() - Wind.at(t).direction(), 0.02, "a jump at " + x);
            assertEquals(Wind.at(x, 100, 3 * x, t), Wind.at(x, 100, 3 * x, t));
            assertEquals(Wind.at(t).speed(), Wind.at(x, 100, 3 * x, t).speed(), 0);
        }
        assertTrue(Math.toDegrees(most) > 20 && Math.toDegrees(most) <= 40, "swerves by " + Math.toDegrees(most));
    }

    @Test
    void weakerNearTheGroundAndMoreSoAtNight() {
        Wind w = new Wind(0, 10);
        assertEquals(10, w.at(Wind.REFERENCE, 0.14), 1e-12);
        assertEquals(10, w.at(5_000, 0.14), 1e-12, "above sample - as on it");
        assertEquals(10 * Math.pow(0.01, 0.14), w.at(10, 0.14), 1e-12);
        assertTrue(w.at(10, 0.35) < w.at(10, 0.1));
    }

    @Test
    void standardAtmosphere() {
        assertEquals(101_325, StandardAtmosphere.pressure(0), 1e-6);
        assertEquals(22_632, StandardAtmosphere.pressure(11_000), 2);
        assertEquals(216.65, StandardAtmosphere.temperature(11_000), 1e-9);
        assertEquals(1.225, StandardAtmosphere.density(0), 0.001);
        assertEquals(5_474.9, StandardAtmosphere.pressure(20_000), 1);
    }
}
