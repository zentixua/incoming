package ua.zentix.incoming.client.nuclear;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.CameraShake;
import ua.zentix.incoming.client.fx.Concussion;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.model.BodySway;
import ua.zentix.incoming.nuclear.model.ShockAtBody;

import java.util.ArrayDeque;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What of a nuclear wave comes to a place, on small worlds lit by the game's rule: 15 straight down from the sky, one less with every block sideways. */
class WaveInsideTest {
    private static final int N = 48, GROUND = 30;

    /** A world of stone up to {@link #GROUND}, cut and built, then lit. */
    private static final class World implements WaveInside.Light {
        final boolean[][][] solid = new boolean[N][N][N];
        final int[][][] light = new int[N][N][N];

        World() {
            fill(0, 0, 0, N - 1, GROUND - 1, N - 1, true);
        }

        World fill(int x0, int y0, int z0, int x1, int y1, int z1, boolean stone) {
            for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) solid[x][y][z] = stone;
            return this;
        }

        World lit() {
            ArrayDeque<int[]> next = new ArrayDeque<>();
            for (int[][] a : light) for (int[] b : a) Arrays.fill(b, 0);
            for (int x = 0; x < N; x++) for (int z = 0; z < N; z++) for (int y = N - 1; y >= 0 && !solid[x][y][z]; y--) {
                light[x][y][z] = 15;
                next.add(new int[]{x, y, z});
            }
            int[][] ways = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
            while (!next.isEmpty()) {
                int[] c = next.poll();
                int l = light[c[0]][c[1]][c[2]] - 1;
                for (int[] w : ways) {
                    int x = c[0] + w[0], y = c[1] + w[1], z = c[2] + w[2];
                    if (x < 0 || y < 0 || z < 0 || x >= N || y >= N || z >= N || solid[x][y][z] || light[x][y][z] >= l) continue;
                    light[x][y][z] = l;
                    next.add(new int[]{x, y, z});
                }
            }
            return this;
        }

        @Override
        public int at(int x, int y, int z) {
            return solid[x][y][z] ? -1 : light[x][y][z];
        }

        double open(double x, double y, double z) {
            return WaveInside.open(this, x, y, z);
        }
    }

    /** A stone house 9×4×9 inside, with a window two blocks wide in each of {@code windows} walls. */
    private static World house(int windows) {
        World w = new World().fill(10, GROUND, 10, 20, GROUND + 5, 20, true).fill(11, GROUND, 11, 19, GROUND + 4, 19, false);
        if (windows > 0) w.fill(10, GROUND + 1, 15, 10, GROUND + 2, 16, false);
        if (windows > 1) w.fill(20, GROUND + 1, 15, 20, GROUND + 2, 16, false);
        return w.lit();
    }

    @Test
    void allInTheOpenAndInAHouseNothingInASealedRoomOrAMine() {
        assertEquals(1, new World().lit().open(24.3, GROUND + 0.9, 24.7), "an open field");
        World house = house(2), one = house(1);
        for (double x = 11.31; x < 19.7; x += 0.3) {
            for (double z = 11.31; z < 19.7; z += 0.3) assertTrue(house.open(x, GROUND + 0.9, z) > 0.95, "anywhere in a house, its windows whole or gone, " + x + " " + z);
            assertTrue(one.open(x, GROUND + 0.9, 15.5) > 0.9, "across a room with one window, " + x);
        }
        World room = house(0);
        for (double x = 11.31; x < 19.7; x += 0.2) assertEquals(0, room.open(x, GROUND + 0.9, 11.31), "a sealed room, also at its walls");
        // slabs let the sky's light into their own cell, not under it
        World slabs = house(0);
        for (int x = 11; x < 20; x++) for (int z = 11; z < 20; z++) {
            slabs.solid[x][GROUND + 2][z] = false;
            slabs.light[x][GROUND + 2][z] = 15;
        }
        assertTrue(slabs.open(15.5, GROUND + 1.62, 15.5) < 0.01, "under a roof of slabs " + slabs.open(15.5, GROUND + 1.62, 15.5));
        assertEquals(0, new World().fill(10, 8, 10, 30, 10, 12, false).lit().open(20.5, 8.9, 11.5), "a sealed mine 20 blocks down");
        // the same mine with its shaft open to the sky at one end
        World shaft = new World().fill(10, 8, 10, 30, 10, 12, false).fill(10, 8, 10, 10, GROUND, 10, false).lit();
        assertEquals(0, shaft.open(29.5, 8.9, 11.5), "far along the gallery from the shaft");
        assertEquals(1, shaft.open(10.5, 8.9, 10.5), "at the bottom of the shaft");
    }

    @Test
    void aCaveWithAWideMouthLiesBetweenAndNoStepIsFeltOnTheWayOut() {
        // a hill with a cave seven wide and five high going into it
        World cave = new World().fill(10, GROUND, 0, 40, GROUND + 12, N - 1, true).fill(10, GROUND, 20, 34, GROUND + 4, 26, false).lit();
        double deep = cave.open(33.5, GROUND + 0.9, 23.5), half = cave.open(22.5, GROUND + 0.9, 23.5), out = cave.open(5, GROUND + 0.9, 23.5);
        assertEquals(0, deep, 1e-9, "its end");
        assertTrue(half > 0.15 && half < 0.85, "half way " + half);
        assertEquals(1, out, "before it");
        double last = deep;
        for (double x = 33.5; x > 5; x -= 0.05) {
            double now = cave.open(x, GROUND + 0.9, 23.5);
            assertTrue(now >= last - 1e-9 && now - last < 0.02, "a step at " + x + ": " + last + " → " + now);
            last = now;
        }
    }

    @Test
    void theShareCutsPressureImpulseAndWindAndAMineHasNoJoltLeanNorStun() {
        Vec3 burst = new Vec3(0, 180, 0), body = new Vec3(1500, 65, 0);
        Detonation d = new Detonation(1, burst, 64, 15, true, 0, 0f, 6.7f, 20_000, 7, 1f, true, 1f);
        double now = d.arrivalTicks(body.distanceTo(burst));
        ShockAtBody open = d.shock(body, 1), half = d.shock(body, 0.5), mine = d.shock(body, 0);
        assertEquals(1000 * d.overpressureKpa(body), open.pressurePa(), 1e-6);
        assertEquals(open.pressurePa() * d.positivePhaseSeconds(body) / Math.E, open.impulsePaSeconds(), 1e-6);
        assertEquals(now, 20 * open.arrivalSeconds(), 1e-9);
        assertEquals(open.pressurePa() / 2, half.pressurePa(), 1e-6);
        assertEquals(open.impulsePaSeconds() / 2, half.impulsePaSeconds(), 1e-6);
        assertEquals(open.arrivalSeconds(), mine.arrivalSeconds(), "the front comes when it comes");
        assertEquals(0, mine.pressurePa() + mine.impulsePaSeconds() + mine.dynamicPressurePa() + mine.windMetresPerSecond(), "a mine: no pressure, no wind");
        assertTrue(CameraShake.tremor(open, now, 7) > 0 && Concussion.front(open, 0, now) > 0, "in the open it is felt");
        CameraShake.reset();
        Concussion.reset();
        assertEquals(0, CameraShake.tremor(mine, now, 7), "no jolt in the mine");
        assertEquals(0, Concussion.front(mine, 0, now), "nor a grey blurred screen");
        double[] tilt = CameraShake.sway(mine.pressurePa(), mine.dynamicPressurePa(), 1, 2, mine.positiveSeconds(), 0, body.subtract(burst), 0, false).body();
        assertEquals(0, BodySway.peak(tilt, 0), "nor a lean");
    }
}
