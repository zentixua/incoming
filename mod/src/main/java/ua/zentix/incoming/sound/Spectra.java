package ua.zentix.incoming.sound;

import ua.zentix.base.api.sound.Spectrum;

/**
 * Engine loop octave spectra (63 Hz–8 kHz, unweighted dB, total 0 dB) — the sounds played in the game.
 * Written by {@code tools/build_sounds.py} ({@code spectra} function), do not edit manually: rebuilding a loop changes
 * its spectrum, hence server audibility and client volume.
 */
public final class Spectra {
    // @spectra-begin
    public static final Spectrum DRONE_ENGINE = Spectrum.of(-19.6, 0.0, -5.1, -9.6, -14.3, -19.2, -21.1, -37.7);
    public static final Spectrum LOITER_ENGINE = Spectrum.of(-53.3, -42.9, 0.0, -2.3, -3.7, -4.2, -2.1, -11.4);
    public static final Spectrum LOITER_DIVE = Spectrum.of(-27.4, -13.9, -4.9, 0.0, -0.2, -6.2, -13.6, -16.5);
    public static final Spectrum MISSILE_ENGINE = Spectrum.of(-19.6, -9.5, -8.5, -9.4, -7.1, -3.9, 0.0, -9.9);
    public static final Spectrum MISSILE_ENGINE_REAR = Spectrum.of(-10.8, -0.4, 0.0, -5.4, -9.0, -11.8, -10.9, -20.6);
    public static final Spectrum BOMBER_ENGINE = Spectrum.of(-4.9, -1.0, 0.0, -1.2, -2.7, -3.5, -3.4, -7.7);
    public static final Spectrum BOMB_FALL = Spectrum.of(-37.6, -21.2, -10.2, -2.9, 0.0, -5.7, -15.0, -22.0);
    public static final Spectrum BOOSTER_ENGINE = Spectrum.of(0.0, -1.5, -6.4, -10.4, -11.1, -8.5, -15.8, -33.0);
    public static final Spectrum ROCKET_INCOMING = Spectrum.of(-18.8, -8.5, -0.9, 0.0, -0.0, -4.8, -15.7, -23.6);
    public static final Spectrum BOMB_DRILL = Spectrum.of(0.0, -5.0, -3.7, -3.9, -7.6, -11.8, -23.7, -47.6);
    public static final Spectrum LAUNCH_BOOSTER = Spectrum.of(-7.3, -1.9, -1.2, -0.5, 0.0, -1.5, -4.6, -12.2);
    public static final Spectrum ROCKET_LAUNCH = Spectrum.of(-10.8, -1.5, 0.0, -0.9, -2.1, -2.5, -6.8, -12.6);
    public static final Spectrum LOITER_LAUNCH = Spectrum.of(-7.7, 0.0, -2.4, -3.5, -8.8, -7.4, -3.4, -15.7);
    public static final Spectrum BOOSTER_SEPARATE = Spectrum.of(-1.4, -1.7, -0.7, -3.6, 0.0, -3.1, -3.6, -2.6);
    public static final Spectrum BLAST_FIRE = Spectrum.of(-24.0, -6.5, -6.2, -7.6, -6.3, 0.0, -3.8, -18.7);
    public static final double BLAST_FIRE_LUFS = -13.5;
    public static final Spectrum DEBRIS_FALL = Spectrum.of(-6.7, -5.2, -3.1, -2.3, 0.0, -2.2, -3.4, -4.8);
    public static final double DEBRIS_FALL_LUFS = -11.9;
    public static final Spectrum DEBRIS_LAND = Spectrum.of(-4.4, -2.4, -0.9, -0.6, 0.0, -0.6, -12.8, -22.2);
    public static final double DEBRIS_LAND_LUFS = -23.1;
    public static final Spectrum DEBRIS_LAND_METAL = Spectrum.of(-7.9, -5.4, -2.1, -3.6, 0.0, -2.2, -3.9, -6.2);
    public static final double DEBRIS_LAND_METAL_LUFS = -23.0;
    public static final Spectrum GRID_FAIL = Spectrum.of(-8.5, -4.4, 0.0, -0.4, -4.0, -5.4, -11.9, -14.6);
    public static final double GRID_FAIL_LUFS = -8.2;
    public static final Spectrum GRID_HUM = Spectrum.of(-15.0, -9.2, 0.0, -3.7, -4.2, -15.0, -39.1, -48.3);
    public static final double GRID_HUM_LUFS = -17.0;
    public static final Spectrum GRID_POWER_DOWN = Spectrum.of(-8.9, -4.4, 0.0, -1.8, -5.5, -11.2, -7.9, -7.9);
    public static final double GRID_POWER_DOWN_LUFS = -8.1;
    public static final Spectrum GRID_POWER_UP = Spectrum.of(-9.5, 0.0, -1.6, -7.6, -8.2, -8.4, -6.7, -8.4);
    public static final double GRID_POWER_UP_LUFS = -9.0;
    public static final Spectrum GRID_SPARK = Spectrum.of(-30.2, -12.7, 0.0, -4.1, -0.1, -5.0, -2.9, -3.1);
    public static final double GRID_SPARK_LUFS = -13.2;
    public static final Spectrum NUKE_ALARM = Spectrum.of(-20.6, -23.3, -23.5, 0.0, -4.7, -21.1, -32.1, -44.2);
    public static final double NUKE_ALARM_LUFS = -7.0;
    public static final Spectrum NUKE_COLLAPSE = Spectrum.of(-4.3, -1.7, 0.0, -3.4, -11.0, -17.2, -18.4, -21.6);
    public static final double NUKE_COLLAPSE_LUFS = -14.7;
    public static final Spectrum NUKE_LAUNCH = Spectrum.of(-5.7, -4.6, 0.0, -5.0, -11.0, -24.3, -34.7, -45.9);
    public static final double NUKE_LAUNCH_LUFS = -11.7;
    public static final Spectrum SIREN = Spectrum.of(-16.5, -23.2, -7.2, -1.1, 0.0, -12.7, -19.9, -37.8);
    public static final double SIREN_LUFS = -5.8;
    public static final Spectrum NUKE_FIRE = Spectrum.of(-1.7, 0.0, -5.4, -8.6, -11.2, -12.0, -9.4, -13.2);
    public static final double NUKE_FIRE_LUFS = -14.5;
    public static final Spectrum NUKE_GLASS = Spectrum.of(-31.8, -24.8, -15.2, -7.5, -3.4, -0.0, 0.0, -1.8);
    public static final double NUKE_GLASS_LUFS = -8.4;
    public static final Spectrum SAM_ENGINE = Spectrum.of(-4.3, -0.6, 0.0, -3.6, -3.7, -8.8, -16.9, -26.2);
    public static final Spectrum SAM_LAUNCH = Spectrum.of(-6.2, 0.0, -0.3, -3.5, -3.3, -5.9, -12.1, -18.1);
    public static final Spectrum SHAHED_238_ENGINE = Spectrum.of(-37.0, -22.8, -11.6, -6.9, 0.0, -3.4, -5.9, -13.1);
    public static final Spectrum KH_101_ENGINE = Spectrum.of(-15.3, -7.1, 0.0, -1.6, -4.8, -8.3, -17.4, -31.5);
    // @spectra-end

    private Spectra() {}
}
