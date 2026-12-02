package ua.zentix.incoming.client.fx.smoke;

import net.minecraft.client.multiplayer.ClientLevel;
import ua.zentix.incoming.client.nuclear.MushroomField;
import ua.zentix.incoming.client.far.MatterRows;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.client.far.FarBlasts;
import ua.zentix.incoming.client.fx.layer.PallPass;
import ua.zentix.incoming.client.fx.layer.SmokePass;
import ua.zentix.incoming.client.nuclear.NukePall;

/**
 * Conventional blast smoke in effects-layer frame: smoke grid ({@link SmokeGrid}) into pall-pass frame
 * ({@link PallPass}), with or without nuke (then frame contains only skylight and air, {@link NukePall#lightFrame}).
 * Billow noise follows cloud wind; cloud fireballs light smoke and world (free nuclear-fireball columns,
 * {@link FarBlasts#fireballs}).
 */
public final class SmokeFrame {
    /** Two-phase billow-noise period, s ({@code fx_pall}: {@code smokeClumps}): billows travel speed × period over it (est.). */
    static final float PERIOD = 2;
    /** Altitude for billow-noise wind, blocks (clouds hundreds of blocks above ground) (est.). */
    static final double NOISE_WIND_HEIGHT = 100;

    /** Volume passes available in the last frame (scenario log). */
    public static boolean heroOn;
    /** This frame's volume passes exist ({@link #build}): every source is drawn as volume ({@code MatterRows}). */
    public static boolean volumeOn;

    /** This frame's hero row before it goes into the pall frame's table. */
    private static final org.joml.Vector3f HERO_SKY = new org.joml.Vector3f();
    /** Rows of the volume table: blast clouds first, then matter rows. */
    private static final int HERO_ROWS_ALL = MushroomField.HERO_ROWS * MushroomField.WIDTH
            / HeroShape.TEXELS;
    private static final float[] HERO_PROBE = new float[MushroomField.WIDTH * MushroomField.HERO_ROWS * 4];

    /** The raid's haze and its cells ({@link HazeField}: the table's haze rows). */
    private static final HazeField HAZE = new HazeField();
    private static final float[] HAZE_CELLS = new float[HazeField.ROWS * MushroomField.WIDTH * 4];

    /** Scenario log: the raid's haze. */
    public static String hazeDescribe() {
        return HAZE.describe();
    }

    /** This frame's grid ({@link #build}). */
    private static SmokeGrid.Frame grid;

    private SmokeFrame() {}

    /**
     * Frame smoke grid at eye, before collecting far-view quads: clouds whose billows were not placed in grid
     * ({@link SmokeGrid.Source#placed}) draw themselves as quads in same frame.
     */
    public static void build(Vec3 eye, float partial) {
        volumeOn = PallPass.available() && SmokePass.available();
        // the volume slots before any source emits this frame (FarBlasts.heroSlots): emission and the matter rows' share read
        // them. Without the volume (its programs failed, the GPU watchdog turned it off) no cloud holds a slot: the puffs draw
        // them whole. A single pall frame not drawn keeps the slots (nothing else draws that frame; resetting them crossfaded
        // every cloud from matter rows back to its volume over the next 0.6 s)
        if (volumeOn) {
            org.joml.Vector3f look = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getLookVector();
            FarBlasts.heroSlots(eye, new Vec3(look.x(), look.y(), look.z()), partial);
        } else FarBlasts.heroesLost();
        SmokeGrid.enable(volumeOn);
        grid = SmokeGrid.frame(eye.x, eye.y, eye.z, SmokeGrid.seconds(partial));
    }

    /**
     * Pall-pass frame with this frame's smoke ({@link #build}): {@code pall} is nuke frame
     * ({@link NukePall#frame}, null — no nuke). If volume unavailable (shaders failed to build), blast clouds draw
     * entirely as quads ({@link SmokeGrid#on}). null — neither pall nor smoke.
     */
    @Nullable
    public static PallPass.Frame frame(ClientLevel level, Vec3 eye, float partial, @Nullable PallPass.Frame pall) {
        boolean on = PallPass.available() && SmokePass.available();
        boolean smoke = on && grid != null && !grid.empty();
        // hero volumes of young blast clouds go in the same ray (FarBlasts.heroes): their row is written after the frame's
        // mushrooms (lightFrame clears the table)
        double sky = ua.zentix.incoming.client.far.FarView.skyLuminance(level, partial);
        float[] probe = HERO_PROBE;
        heroOn = on;
        int clouds = on ? FarBlasts.heroes(eye, partial, sky, probe, 0) : 0;
        // fire plumes as their own rows after the clouds (FireSmoke.rows: the plume law in the ray), then every other source's
        // matter in rows (MatterRows)
        int shown = FarBlasts.heroesShown();
        org.joml.Vector3f look = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getLookVector();
        int plumes = on ? ua.zentix.incoming.client.fx.FireSmoke.rows(eye, new Vec3(look.x(), look.y(), look.z()), SmokeGrid.seconds(partial), probe, 0, shown,
                HERO_ROWS_ALL - shown) : 0;
        // the raid's haze (the cloud matter no slot draws) as one row and its cells (HazeField), then the matter rows
        boolean haze = on && shown + plumes < HERO_ROWS_ALL && FarBlasts.haze(eye, partial, HAZE) > 0
                && HAZE.write(probe, (shown + plumes) * HeroShape.TEXELS * 4, HAZE_CELLS, 0);
        plumes += haze ? 1 : 0;
        int matter = on && MatterRows.on() ? MatterRows.write(eye, probe, 0, shown + plumes, HERO_ROWS_ALL - shown - plumes) : 0;
        matter += plumes;
        boolean heroes = clouds + matter > 0;
        if (!smoke && !heroes) {
            if (pall != null) {
                pall.smoke = null;
                pall.heroCount = 0;
                pall.haze = false;
            }
            return pall;
        }
        PallPass.Frame f = pall != null ? pall : NukePall.lightFrame(level, eye, partial);
        int row = MushroomField.HERO_ROW * MushroomField.WIDTH * 4;
        f.heroCount = FarBlasts.heroesShown() + matter;
        System.arraycopy(probe, 0, f.mushrooms, row, Math.min(probe.length, f.heroCount * HeroShape.TEXELS * 4));
        f.haze = haze;
        if (haze) System.arraycopy(HAZE_CELLS, 0, f.mushrooms, MushroomField.HAZE_ROW * MushroomField.WIDTH * 4, HAZE_CELLS.length);
        f.smoke = smoke ? grid : null;
        if (f.heroCount > 0) {
            // the puffs' sky light (FarView.sky: open-sky light map, clouds' tint), linear, less the sun on a white horizontal wall
            org.joml.Vector3f s = ua.zentix.incoming.client.far.FarView.sky(net.minecraft.client.Minecraft.getInstance().gameRenderer.lightTexture(),
                    level, partial, HERO_SKY);
            float up = Math.max(f.sun.y, 0);
            for (int c = 0; c < 3; c++) {
                float lin = (float) Math.pow(Math.max(s.get(c), 0), 2.2);
                HERO_SKY.setComponent(c, Math.max(lin - f.sunLight.get(c) * up, 0.1f * lin));
            }
            f.heroSky.set(HERO_SKY);
        }
        float tile = 32;
        double seconds = SmokeGrid.seconds(partial);
        f.smokeNoise.set((float) Math.floorMod((long) Math.floor(eye.x * 1024), (long) tile * 1024) / 1024f,
                (float) Math.floorMod((long) Math.floor(eye.y * 1024), (long) tile * 1024) / 1024f,
                (float) Math.floorMod((long) Math.floor(eye.z * 1024), (long) tile * 1024) / 1024f, (float) (seconds % (64 * PERIOD)));
        double y = ua.zentix.incoming.client.fx.ClientAir.now().sea() + NOISE_WIND_HEIGHT;
        f.smokeWind.set((float) (20 * ua.zentix.incoming.client.fx.ClientAir.windX(y)), 0, (float) (20 * ua.zentix.incoming.client.fx.ClientAir.windZ(y)), PERIOD);
        f.smokeBalls.zero();
        f.smokeBallLight.zero();
        FarBlasts.fireballs(eye, partial, f.exposure, 0, f.smokeBalls, f.smokeBallLight);
        // fire flames light their own smoke from below, into free slots
        ua.zentix.incoming.client.fx.FireSmoke.lights(eye, f.exposure, 0, f.smokeBalls, f.smokeBallLight);
        // conventional fireball light on world uses own pass (HeatPass); only smoke-grid lighting here
        return f;
    }

    /** Saved only for secondary views; swapping leaves the primary draw path and operation order unchanged. */
    public static final class ViewState {
        private SmokeGrid.Frame grid;

        public void swap() {
            SmokeGrid.Frame oldgrid = SmokeFrame.grid;
            SmokeFrame.grid = grid;
            grid = oldgrid;
        }
    }
}
