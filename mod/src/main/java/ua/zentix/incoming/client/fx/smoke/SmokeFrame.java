package ua.zentix.incoming.client.fx.smoke;

import net.minecraft.client.multiplayer.ClientLevel;
import ua.zentix.incoming.client.nuclear.MushroomField;
import ua.zentix.incoming.client.far.MatterRows;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.client.far.FarBlasts;
import ua.zentix.incoming.client.fx.layer.PallPass;
import ua.zentix.incoming.client.nuclear.NukePall;

/**
 * Conventional blast cloud volumes in the effects-layer frame ({@link PallPass}): the volume slots before any source emits,
 * then the clouds' volume rows and every other source's matter rows in the pall frame, with or without a nuke (then the frame
 * holds only skylight and air, {@link NukePall#lightFrame}). Cloud fireballs and fire flames light them.
 */
public final class SmokeFrame {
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

    private SmokeFrame() {}

    /** The volume slots at the eye, before collecting far-view quads: sources emit by them this frame. */
    public static void build(Vec3 eye, float partial) {
        volumeOn = PallPass.available();
        // the volume slots before any source emits this frame (FarBlasts.heroSlots): emission and the matter rows' share read
        // them. Without the volume (its programs failed, the GPU watchdog turned it off) no cloud holds a slot: the puffs draw
        // them whole. A single pall frame not drawn keeps the slots (nothing else draws that frame; resetting them crossfaded
        // every cloud from matter rows back to its volume over the next 0.6 s)
        if (volumeOn) {
            org.joml.Vector3f look = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getLookVector();
            FarBlasts.heroSlots(eye, new Vec3(look.x(), look.y(), look.z()), partial);
        } else FarBlasts.heroesLost();
    }

    /**
     * Pall-pass frame with this frame's cloud volumes and matter rows ({@link #build}): {@code pall} is the nuke frame
     * ({@link NukePall#frame}, null — no nuke). If the volume is unavailable (shaders failed to build), blast clouds draw
     * entirely as quads. null — neither pall nor volumes.
     */
    @Nullable
    public static PallPass.Frame frame(ClientLevel level, Vec3 eye, float partial, @Nullable PallPass.Frame pall) {
        boolean on = PallPass.available();
        // cloud volumes go in the same ray (FarBlasts.heroes): their row is written after the frame's mushrooms (lightFrame
        // clears the table)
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
        if (clouds + matter == 0) {
            if (pall != null) {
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
        f.smokeBalls.zero();
        f.smokeBallLight.zero();
        FarBlasts.fireballs(eye, partial, f.exposure, 0, f.smokeBalls, f.smokeBallLight);
        // fire flames light their own smoke from below, into free slots
        ua.zentix.incoming.client.fx.FireSmoke.lights(eye, f.exposure, 0, f.smokeBalls, f.smokeBallLight);
        return f;
    }
}
