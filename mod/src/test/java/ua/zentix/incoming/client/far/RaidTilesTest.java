package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.client.fx.FireSmoke;
import ua.zentix.incoming.client.fx.layer.HeroTiles;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.FirePlume;
import ua.zentix.incoming.client.fx.smoke.GroundDust;
import ua.zentix.incoming.client.fx.smoke.HeroShape;
import ua.zentix.incoming.client.fx.smoke.PlumeShape;
import ua.zentix.incoming.client.nuclear.MushroomField;
import ua.zentix.incoming.nuclear.model.FuelPool;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.util.Stability;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Volumes at a raid's peak: 150 blast clouds of 5–140 s over a 300 m town with their crater-fuel plumes, seen from 100 m up and
 * 40° down (the raid view), binned into the screen tiles. Every cloud and plume-segment box a tile overlaps is listed there: the
 * centre tiles hold more than a fixed per-tile list did (64: the far boxes of the densest tiles were dropped, holes and pops at
 * 135–140 s of the rig's raid), so the lists share one pool.
 */
class RaidTilesTest {
    static final float[] DUST = {0.45f, 0.40f, 0.33f};
    static final int BASE = MushroomField.HERO_ROW * MushroomField.WIDTH * 4;
    static final int[] POSITIONS = {0, 3, 4, 5, 10, 11, 13, 15};

    /** The raid's volume table (clouds, then the plume rows) at eye-relative positions; returns rows written. */
    static int raid(float[] table, int strikes, long seed) {
        return raid(table, strikes, seed, new Vec3(0, 100, 0));
    }

    /** The raid's volume table seen from {@code eye} (the strikes lie at x −150..150, z 60..360 on the ground at y 0). */
    static int raid(float[] table, int strikes, long seed, Vec3 eye) {
        Random r = new Random(seed);
        WeaponType[] weapons = {WeaponType.DRONE, WeaponType.ROCKET, WeaponType.MISSILE};
        double u = 3, stab = Stability.D;
        CloudModel.Air air = new CloudModel.Air(Stability.STANDARD_N, u, 0, 0.15, (int) stab, 0.5);
        int rows = MushroomField.HERO_ROWS * MushroomField.WIDTH / HeroShape.TEXELS, clouds = 0, plumes = 0;
        float[] plumeRows = new float[rows * HeroShape.TEXELS * 4];
        for (int i = 0; i < strikes; i++) {
            double x = -150 + 300 * r.nextDouble(), z = 60 + 300 * r.nextDouble(), age = 5 + 135 * r.nextDouble();
            BlastSource source = BlastSource.of(weapons[i % 3], false);
            CloudModel m = new CloudModel(source, air, false, 0, GroundDust.Ground.uniform(0, 1));
            int at = BASE + clouds * HeroShape.TEXELS * 4;
            if (age < m.life() && HeroShape.write(m, age, DUST, DUST, DUST, i, true, HeroShape.SKIRT_FINE, table, at)) {
                for (int texel : POSITIONS) {
                    table[at + texel * 4] += (float) (x - eye.x);
                    table[at + texel * 4 + 1] += (float) -eye.y;
                    table[at + texel * 4 + 2] += (float) (z - eye.z);
                }
                table[at + 7 * 4 + 3] = 1;
                table[at + 14 * 4 + 2] = 1;
                clouds++;
            }
            FuelPool pool = m.pool;
            if (pool.watts() > 0 && age < pool.seconds()) {
                double sootPerJ = pool.fuel().sootYield / pool.fuel().heatJPerKg;
                FireSmoke.Fuel fuel = new FireSmoke.Fuel(pool.watts(), pool.area(), sootPerJ);
                FirePlume plume = new FirePlume(pool.watts(), Math.sqrt(pool.area() / Math.PI), sootPerJ, u, stab);
                double far = Math.min(plume.visible(FireSmoke.REACH), u * age);
                int n = PlumeShape.KNOTS;
                double[] rise = new double[n], sy = new double[n], sz = new double[n], lambda = new double[n];
                FireSmoke.knots(fuel, u, stab, far, plume.size, p -> 1, p -> 1, rise, sy, sz, lambda);
                if (plumes < rows && PlumeShape.write(x - eye.x, -eye.y, z - eye.z, 1, 0, far, rise, sy, sz, lambda, 0, far, 8, 0, plumeRows,
                        plumes * HeroShape.TEXELS * 4)) plumes++;
            }
        }
        // fire plumes as plume rows after the clouds (SmokeFrame's order)
        plumes = Math.min(plumes, rows - clouds);
        System.arraycopy(plumeRows, 0, table, BASE + clouds * HeroShape.TEXELS * 4, plumes * HeroShape.TEXELS * 4);
        return clouds + plumes;
    }

    /** The raid view: 40° down, 70° vertical field, 16:9 (eye-relative world to clip). */
    static Matrix4f view() {
        double pitch = Math.toRadians(40);
        return new Matrix4f().perspective((float) Math.toRadians(70), 16 / 9f, 0.05f, 4000f)
                .lookAt(0, 0, 0, 0, (float) -Math.sin(pitch), (float) Math.cos(pitch), 0, 1, 0);
    }

    @Test
    void peakListsEveryBoxItsTilesOverlap() {
        float[] table = new float[MushroomField.WIDTH * MushroomField.ROWS * 4];
        int n = raid(table, 150, 7);
        HeroTiles.bin(table, n, view());
        System.out.println("raid peak: " + n + " rows, " + HeroTiles.describe());
        assertTrue(n > 150, "clouds and plume rows " + n);
        // the densest tiles hold more than a fixed list of 64 did
        assertTrue(HeroTiles.densest() > 64, "densest tile " + HeroTiles.densest());
        assertEquals(0, HeroTiles.dropped(), "boxes dropped at the raid's peak");
    }
}
