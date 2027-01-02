package ua.zentix.blast.client;

import ua.zentix.base.api.Shock;
import ua.zentix.base.api.sound.Air;
import ua.zentix.base.api.sound.BlastPulse;
import ua.zentix.base.api.sound.Outdoor;
import ua.zentix.scene.sound.Loudness;
import ua.zentix.scene.sound.Mix;
import ua.zentix.scene.sound.Rumble;

/**
 * What a blast sounds like at distance d, and how loud — from charge and pressure at the ear
 * (without Minecraft, covered by a unit test).
 * <ul>
 * <li>Timbre and duration follow Sachs scaling: a charge W's wave at distance R is the same as charge W₀'s wave at
 * R·∛(W₀/W), compressed in time by ∛(W₀/W). Perspective recordings ({@code tools/build_sounds.py}, blasts section)
 * play as recorded for charge {@link #REFERENCE_KG}; for another, ∛(W₀/W) times faster or slower: higher and shorter
 * for a small one, lower and longer for a big one ({@link #pitch}). Minecraft only plays pitch from 0.5 to 2
 * ({@code SoundEngine.calculatePitch}): recordings cannot be compressed beyond a 6.25 kg charge or stretched beyond
 * 400 kg — 3 kg sound like a recording of 6.25 kg (deviation: engine limit). The model's
 * impact at the ear ({@link BlastPulse}) has no such limit.</li>
 * <li>Volume follows peak pressure at the ear (Kinney–Graham, {@link Shock}): full from {@link #FULL_PA}, quieter
 * by half the pressure decibels, as in the distant model
 * {@link Outdoor}: far away pressure falls as 1/R — −3 dB per doubling, faster nearby.</li>
 * <li>Perspectives of one recording (near — impact and blast body, mid — recording with slope and building echoes,
 * far — the same through a kilometre of air) add by amplitude, summing to 1. Far: how much of the highs air absorbed;
 * the far perspective's share is the 4 kHz path loss (ISO 9613-1, 22.9 dB/km, the same table used to build the far
 * perspective) relative to the loss at the near model's edge ({@link Outdoor#NEAR}). There the far perspective plays
 * alone, and the distant model continues it without a step. Near or mid depends on the front at the ear: the near
 * perspective has an instantaneous pressure jump (a Friedlander pulse is embedded in it), whereas the real jump
 * rises more slowly the weaker it is ({@link BlastPulse#riseSeconds}); the near share is the jump's 2 kHz high
 * fraction ({@link #crack}). Where near fades, the model plays the impact at the ear ({@link Layers#pulse}): no
 * double impact.</li>
 * <li>The low “chest hit” is in the near perspective itself: built and limited together with the crack, for the two peak together. Where the crack does not
 * come out (under water) the hit alone plays from a recording of its own.</li>
 * </ul>
 */
public final class BlastMix {
    /** Perspective file loudness, LUFS (maximum momentary) — the same numbers as in {@code tools/build_sounds.py}. */
    public static final double NEAR_LUFS = Loudness.BLAST_LUFS, MID_LUFS = Loudness.BLAST_LUFS, FAR_LUFS = Loudness.BLAST_LUFS - 1.5;
    /**
     * Charge for which the perspective recordings play as recorded, kg TNT. (est.): perspectives are assembled and
     * mixed as one blast (near: 8 ms phase, “~50 kg charge at a couple of dozen metres”, {@code build_sounds.py});
     * the recordings themselves range from 4 kg detonations to quarry blasts.
     */
    public static final double REFERENCE_KG = 50;
    /** Volume is full from this peak pressure, Pa (1 psi). */
    public static final double FULL_PA = 6895;
    /**
     * A blast's weight in the mix grows with pressure up to here, Pa: the eardrum-rupture onset (5 psi).
     * Above it harm to the ear itself decides what the ear
     * still hears; a heavier weight would only hold every other blast further under it ({@link Mix}: at most 7 dB).
     */
    public static final double TOP_PA = 5 * FULL_PA;
    /** Track of the impact at the ear beside the recordings, gain: what it was beside those of −13.5 LUFS (presentation). */
    private static final double PULSE = Math.pow(10, (NEAR_LUFS + 13.5) / 20);
    /** Pitch played by Minecraft ({@code SoundEngine.calculatePitch}). */
    static final double PITCH_MIN = Rumble.PITCH_MIN, PITCH_MAX = Rumble.PITCH_MAX;
    /**
     * Air absorption at 4 kHz under recording conditions, dB/m ({@link Air#alpha}: ISO 9613-1, 20 °C, 70 %): controls
     * the far perspective replacing nearer ones — recording calibration (far already contains its own air), not current air.
     */
    static final double AIR_4K = Air.alpha(4000);
    /** Band whose highs control the near perspective yielding to mid, Hz ({@link Outdoor} highs). */
    static final double CRACK_HZ = BlastPulse.HIGHS_HZ;

    /**
     * Layer volumes before the mix (above 1 psi over 1, {@link #at}) and impact at the ear on our own source ({@link BlastPulse}: source
     * gain, track peak 0.98).
     */
    public record Layers(float near, float mid, float far, float sub, float pulse) {}

    /**
     * A charge as the ear takes it.
     *
     * @param kg    of TNT: tells how deep and long it sounds
     * @param works what its wave comes from, kg of TNT in free air: more over ground ({@link Shock#GROUND}), little under water
     * @param crack how much of its first jump comes out as one, 0..1: water breaks it into a roll
     */
    public record Charge(double kg, double works, double crack) {}

    private BlastMix() {}

    /** The ear learns of a wave so much later than it passed at most, ticks: the way of the news. */
    private static final double NEWS = 10;

    /**
     * Whether the wave went by before this ear was there: one that moved faster than sound since the last tick was put there, by a portal, a command or the login.
     *
     * @param since ticks since the wave passed the place where the ear is now
     * @param moved by the ear since the last tick, m; infinite: it is there for the first time
     */
    static boolean missed(double since, double moved) {
        return since > NEWS && moved > Shock.SOUND / 20;
    }

    /** Blast peak pressure at the ear, {@code d} blocks away, Pa. */
    public static double pressure(Charge c, double d) {
        return c.works > 0 ? Shock.peak(d, c.works) : 0;
    }

    /** Positive phase at the ear, s. */
    public static double phase(Charge c, double d) {
        return Shock.phase(d, Math.max(1e-9, c.works));
    }

    /** Pitch and recording speed for charge {@code chargeKg}: ∛(W₀/W) within engine limits. */
    public static float pitch(double chargeKg) {
        if (!(chargeKg > 0)) return 1;
        return (float) Math.max(PITCH_MIN, Math.min(PITCH_MAX, Math.cbrt(REFERENCE_KG / chargeKg)));
    }

    /**
     * Direct-sound loudness at the ear before the ceiling, LUFS: near perspective at {@link #FULL_PA}, half the pressure
     * decibels below and above it, up to {@link #TOP_PA}. Above the ceiling it is what the blast weighs in the mix
     * ({@link Mix}: the ceiling applies to the sum, so a blast at 13 m takes more of it than one at 50 m); one blast
     * alone plays at the ceiling.
     */
    public static double loudness(double pa) {
        return NEAR_LUFS + 10 * Math.log10(Math.max(1e-12, Math.min(pa, TOP_PA) / FULL_PA));
    }

    /**
     * High fraction of the pressure jump at the ear at {@link #CRACK_HZ}: Taylor front ½(1 + th(t/θ)) — spectrum
     * (πωθ/2)/sh(πωθ/2) relative to a jump, θ = 10–90 % rise / (2·arth 0.8). For 50 kg, almost all up to ~200 m
     * (a jump), one tenth by ~900 m.
     */
    public static double crack(double pa) {
        double theta = BlastPulse.riseSeconds(pa) / (2 * 1.0986), x = Math.PI * 2 * Math.PI * CRACK_HZ * theta / 2;
        return x < 1e-6 ? 1 : x / Math.sinh(Math.min(x, 700));
    }

    /** Far-perspective share at distance {@code d}: 4 kHz air loss relative to that at {@link Outdoor#NEAR}. */
    public static double far(double d) {
        double lost = 1 - Math.pow(10, -AIR_4K * Math.max(0, d) / 20), edge = 1 - Math.pow(10, -AIR_4K * Outdoor.NEAR / 20);
        return Math.min(1, lost / edge);
    }

    /** Far-perspective volume at the near model's edge ({@link Outdoor#NEAR}): {@link Outdoor} continues from here. */
    public static float v640(Charge c) {
        return gain(loudness(pressure(c, Outdoor.NEAR)) - FAR_LUFS);
    }

    /**
     * Layers of charge {@code c} at distance {@code d} blocks, before the mix: above {@link #FULL_PA} a volume exceeds 1
     * by the half-decibel law up to {@link #TOP_PA}, and the mix factor ({@link Mix.Blast#factor}) brings the sum to the ceiling.
     */
    public static Layers at(Charge c, double d) {
        double pa = pressure(c, d), l = loudness(pa), far = far(d), crack = c.crack * crack(pa);
        double near = (1 - far) * crack, mid = (1 - far) * (1 - crack);
        float nearV = (float) near * uncapped(l - NEAR_LUFS);
        return new Layers(nearV, (float) mid * uncapped(l - MID_LUFS), (float) far * uncapped(l - FAR_LUFS), (float) ((1 - c.crack) * (1 - far) * crack(pa)) * uncapped(l - NEAR_LUFS),
                (float) (c.crack * (1 - near) * PULSE * Math.sqrt(Math.min(pa, TOP_PA) / FULL_PA)));
    }

    /** Volume multiplier for a difference of db, at most 1 (Minecraft cannot play louder than the file). */
    public static float gain(double db) {
        return (float) Math.min(1, Math.pow(10, db / 20));
    }

    /** Unbounded volume multiplier for a difference of db (our own OpenAL sources may exceed unity). */
    public static float uncapped(double db) {
        return (float) Math.pow(10, db / 20);
    }
}
