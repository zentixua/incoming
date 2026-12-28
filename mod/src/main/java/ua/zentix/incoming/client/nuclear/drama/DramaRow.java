package ua.zentix.incoming.client.nuclear.drama;

import java.util.ArrayList;
import java.util.List;

/**
 * The clock of the dramatic mode at one pair of ears (presentation, not physical; after a film reference): at a flash the world goes
 * dull as under water, a tone rings in it, hearing comes back, and only then the burning cloud is heard. It runs on client ticks, no
 * Minecraft here. Several flashes make one dullness, prolonged, and one ring: the strongest of them at each moment.
 */
public final class DramaRow {
    /** With the wave far off or never coming the ears are clear again this long after a full flash, s; the coming back takes {@link #BACK} of it. */
    static final double WHOLE = 27, BACK = 7;
    /**
     * A wave that comes later than this, s, finds the ears clear, with time left for the cloud's roar before it ({@link #CLEAR_SHARE}
     * of its way). One that comes sooner strikes through the dullness: its blow is heard whole, the wind behind it dull, and the ears clear after it.
     */
    static final double SOON = 7, CLEAR_SHARE = 0.6, AFTER = 14;
    /** Full dullness, dB: of everything, and of the highs besides. */
    static final double DEEP = 24, DEEP_HIGHS = 46;
    /** The wave closing over the listener: the ears stop at once and clear within seconds. */
    static final double COVER_HOLD = 1.6, COVER_BACK = 4.5, COVER_DEPTH = 0.75;
    /** The ring of the recording, Hz ({@code nuke.tinnitus}), where it slides from and where it stays. */
    static final double RECORDED = 4870, RING_FROM = 5300, RING_AT = 4740, RING_DRIFT = 55;

    /** One stopping of the ears: {@code hold} s dull, {@code back} s of return; {@code flash}: with the ring, and the roar waits for its end. */
    private record Spell(double at, double hold, double back, double depth, double onset, boolean flash) {
        double end() {
            return at + hold + back;
        }
    }

    private final List<Spell> spells = new ArrayList<>();
    private double now, pitch = RING_AT, level, highs, hum, ring, open = 1, calm = 1;

    /** When the ears are clear again after a flash of strength {@code v} (0..1) whose wave comes in {@code wave} s (NaN or infinite: never). */
    static double clear(double v, double wave) {
        double whole = WHOLE * (0.4 + 0.6 * Math.clamp(v, 0, 1));
        if (!(wave < Double.POSITIVE_INFINITY)) return whole;
        return wave > SOON ? Math.min(whole, CLEAR_SHARE * wave) : Math.min(whole, wave + AFTER);
    }

    /** A flash of strength {@code v}, 0..1, is seen now; its wave comes in {@code wave} s. */
    public void flash(double v, double wave) {
        if (v <= 0) return;
        double clear = clear(v, wave), back = Math.min(BACK, BACK / WHOLE * 1.4 * clear);
        add(new Spell(now, clear - back, back, Math.min(1, v), 0.6, true));
    }

    /** The wave closes over the listener now, strength 0..1. */
    public void cover(double v) {
        if (v > 0) add(new Spell(now, COVER_HOLD, COVER_BACK, COVER_DEPTH * Math.min(1, v), 0.3, false));
    }

    private void add(Spell s) {
        spells.add(s);
        // what a stronger one that ends later covers is not kept: any number of flashes stays a short list
        spells.removeIf(o -> o != s && o.flash == s.flash && o.depth <= s.depth && o.end() <= s.end() && s.at - o.at < 0.5);
    }

    /** One client tick. */
    public void tick() {
        now += 0.05;
        spells.removeIf(s -> now >= s.end());
        level = highs = hum = ring = 0;
        open = calm = 1;
        Spell loudest = null;
        for (Spell s : spells) {
            double t = now - s.at, in = smooth(0, s.onset, t) * s.depth, u = (t - s.hold) / s.back;
            // mids come back first, the highs after them
            double low = in * (1 - smooth(0, 0.8, u)), high = in * (1 - smooth(0.2, 1, u));
            level = Math.max(level, low);
            highs = Math.max(highs, high);
            if (!s.flash) continue;
            // the hum gives way to the cloud: no silence between them
            hum = Math.max(hum, in * smooth(0.4, 2, t) * (1 - smooth(0.45, 1, u)));
            open = Math.min(open, smooth(0.45, 1, u));
            calm = Math.min(calm, smooth(2.5, 5, t));
            double r = ring(t, s.hold + s.back) * s.depth;
            if (r > ring) {
                ring = r;
                loudest = s;
            }
        }
        if (loudest != null) {
            double want = tone(now - loudest.at);
            // a second flash under a sounding ring bends it, never jumps
            pitch += Math.clamp(want - pitch, -40, 40);
        } else pitch = RING_FROM;
        if (spells.isEmpty()) now = 0;
    }

    /** Loudness of the ring {@code t} s after a flash whose ears clear at {@code clear}, 0..1: faint in the dying strike, highest in the silence, gone before the world is back. */
    static double ring(double t, double clear) {
        double k = Math.clamp(clear / 20, 0.5, 1);
        return (0.3 * smooth(0.4 * k, 1.2 * k, t) + 0.7 * smooth(1.5 * k, 5 * k, t)) * (1 - smooth(0.5 * clear, 0.9 * clear, t));
    }

    /** The ring's tone, Hz: slides down in two seconds, then drifts, with no period the ear can catch. */
    static double tone(double t) {
        return RING_AT + (RING_FROM - RING_AT) * Math.exp(-Math.max(0, t - 0.5) / 0.65)
                + RING_DRIFT * smooth(2, 4, t) * (0.65 * Math.sin(2 * Math.PI * t / 8.3) + 0.35 * Math.sin(2 * Math.PI * t / 5.1 + 1));
    }

    /** Whether the ears are stopped or a ring sounds. */
    public boolean any() {
        return !spells.isEmpty();
    }

    public void clear() {
        spells.clear();
        now = level = highs = hum = ring = 0;
        open = calm = 1;
        pitch = RING_FROM;
    }

    /** Volume left of the world, exactly 1 with clear ears. */
    public float gain() {
        return level <= 0 ? 1 : (float) Math.pow(10, -DEEP * level / 20);
    }

    /** Highs left of the world besides, exactly 1 with clear ears. */
    public float highs() {
        return highs <= 0 ? 1 : (float) Math.pow(10, -DEEP_HIGHS * highs / 20);
    }

    /** The hum heard in stopped ears, 0..1. */
    public float hum() {
        return (float) hum;
    }

    /** The ring, 0..1. */
    public float ring() {
        return (float) ring;
    }

    /** Playing speed of the ring's recording. */
    public float ringPitch() {
        return (float) (pitch / RECORDED);
    }

    /**
     * How far the cloud may be heard, 0..1: 0 while the ears are stopped by a flash, 1 once clear. For a player who switched the stopped ears off
     * ({@code dull} false) there is nothing to wait for but the end of the strike.
     */
    public double open(boolean dull) {
        return dull ? open : calm;
    }

    public static double smooth(double from, double to, double x) {
        double f = Math.clamp((x - from) / (to - from), 0, 1);
        return f * f * (3 - 2 * f);
    }
}
