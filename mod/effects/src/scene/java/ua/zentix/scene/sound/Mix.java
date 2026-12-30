package ua.zentix.scene.sound;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Blast mix at the ear: game loudness is half the <b>total</b> level's decibels, ceiling on the sum, and each
 * blast's share is its real-life power share (without Minecraft, covered by a unit test).
 * <p>
 * Each blast's volume follows pressure at the ear: half the pressure decibels, below and above 1 psi up to the
 * eardrum-rupture onset; the ceiling ({@link Loudness#BLAST_LUFS}) applies to the sum,
 * so one blast from 1 psi plays at the ceiling and inside a barrage a nearer one takes a larger share. This maps to
 * speakers, not a law: outside has ~110 dB from quiet night to near blast, home speakers ~60. Speaker sounds sum by
 * power, so the sum is mapped and divided within it (mapped one by one, a Grad salvo of 40 bursts at 30 blocks plays
 * 4–5 dB above the ceiling and reaches full scale):
 * <ul>
 * <li>a blast is one wave: perspectives of one recording sum by amplitude, separate recordings (chest hit, model
 * impact at ear, terrain echoes) by power; p_b is game power relative to ceiling before allocation;</li>
 * <li>the mix keeps one window gain L for all blasts (HDR audio: Wwise, Frostbite — Clerwall, GDC 2009): the window
 * top is H = (Σ h_b²)^½, where h_b is blast b's peak so far, held until its own power falls under {@link #FLOOR}
 * (known from the recordings' envelopes; attack, hold and release as a bus limiter), and L = min(1, 1/H). A blast
 * alone above 1 psi plays at the ceiling at its peak and then follows its recording's decay to under the
 * background;</li>
 * <li>blast b's share is Q_b = L·p_b²/(Σ p²)^½, its power factor k_b² = Q_b / p_b = L·p_b/(Σ p²)^½. One blast below
 * ceiling plays as is (k = 1); N equal blasts: k² = 1/√N, above ceiling: 1/(N·p); near at p = 1 plus a hundred
 * distant at 0.01: near is 0.04 dB quieter than alone, each distant 40 dB below it, all together 20 dB below
 * (a common k² = L/(Σp²)^½ would give −3 dB and equal loudness); ΣQ_b ≤ 1;</li>
 * <li>a blast added to the mix only raises H and the sum Σp², so it never raises another blast (attack: the window
 * comes down in the tick the blast starts, before it sounds); a nearer blast inside a barrage stands out by its
 * pressure share, and the rest stay under it by at most the weight range above 1 psi (7 dB at 5 psi);</li>
 * <li>when H falls (a blast fell under the floor or its recording ended), L rises at {@link #RELEASE}, the engines' duck release
 * ({@link #RELEASE}), so the remaining blasts come back to their level without a jump.</li>
 * </ul>
 * The audible sum sets the window top; ratios inside are preserved. Presentation, not a reconstruction of life: p_b
 * is power after half-decibel mapping over the largest 400 ms window ({@link Envelope#of}); its square is only
 * approximately physical power (real life uses mean-square pressure, no window or variant maximum); masking is
 * by loudness only, without bands or temporal masking.
 * <p>
 * Current sound follows the recording's own envelope ({@link Envelope}: momentary loudness looking 400 ms ahead
 * from each tick, faster or slower with pitch), so an early blast's tail takes a share of the window only as much
 * as it still sounds; the window itself stays at each blast's held peak. A blast without an engine voice (yielded its slot,
 * {@link BlastVoices}) stays in the mix with the same power, played by rumble ({@link Rumble}); rumble itself is
 * not mixed again, or the sum would depend on channel count.
 */
public final class Mix {
    /** Ceiling momentary-loudness mean square ({@link Loudness#BLAST_LUFS}; the mix as a whole plays {@link Loudness#LIFT} louder). */
    public static final double CEILING = Envelope.meanSquare(Loudness.BLAST_LUFS);
    /** Window release, dB per tick; engines that duck under a blast come back by the same. */
    public static final double RELEASE = 0.3;
    /** Ticks in the momentary window ({@link Envelope#WINDOW}). */
    private static final int WINDOW_TICKS = (int) Math.round(Envelope.WINDOW / Envelope.STEP);
    /**
     * A blast holds its peak in the window top until its own power falls under this, relative to the ceiling: the
     * quiet-night background of the usual law ({@link Loudness#BACKGROUND_LUFS}, 28 dB under the ceiling). Lifting
     * the window then cannot be heard on its own tail (it stays under the background even unducked), while a tail
     * that has gone quiet stops holding later blasts down.
     */
    public static final double FLOOR = Envelope.meanSquare(Loudness.BACKGROUND_LUFS) / CEILING;

    /** What plays a layer. */
    public enum Kind {
        /** Perspective of the shared blast recording — engine voice; amplitude sum with other perspectives. */
        VIEW,
        /** Separate recording on an engine voice (chest hit, bomb sounds): power sum. */
        APART,
        /** Own track on our own OpenAL source (impact at ear, echoes): power sum; never goes to rumble — not an engine voice. */
        OWN
    }

    /**
     * One layer: recording envelope for ceiling ({@link Envelope#of}, tickwise mean square at volume 1), energy of
     * the playing recording ({@link Envelope#energy}: used by rumble), pitch, volume, what plays it and ticks after
     * blast start before it begins (echoes after direct impact).
     */
    public record Layer(float[] envelope, float[] energy, double pitch, double volume, Kind kind, double delay) {
        public Layer(float[] envelope, double pitch, double volume) {
            this(envelope, envelope, pitch, volume, Kind.VIEW, 0);
        }

        /** {@code apart} is a separate recording, not a shared perspective: incoherent with perspectives, summed by power. */
        public Layer(float[] envelope, double pitch, double volume, boolean apart) {
            this(envelope, envelope, pitch, volume, apart ? Kind.APART : Kind.VIEW, 0);
        }

        /** Own track on a source of its own, {@code delay} ticks after blast start. */
        public static Layer own(float[] envelope, float[] energy, double volume, double delay) {
            return new Layer(envelope, energy, 1, volume, Kind.OWN, delay);
        }

        public boolean apart() {
            return kind != Kind.VIEW;
        }

        /** Layer power {@code age} ticks after blast start, relative to ceiling (envelope is an upper bound). */
        public double power(double age) {
            return volume * volume * at(envelope, age) / CEILING;
        }

        /** Playing recording energy after {@code age} ticks, relative to ceiling. */
        public double energy(double age) {
            return volume * volume * at(energy, age) / CEILING;
        }

        /**
         * The playing recording's loudest 400 ms window containing {@code age}, relative to ceiling: {@link #power} for
         * the chosen variant, not the loudest one (an energy tick closes the window that started
         * {@link Envelope#WINDOW} earlier).
         */
        public double played(double age) {
            double m = 0, step = 1 / Math.max(pitch, 1e-6);
            for (int j = 0; j < WINDOW_TICKS; j++) m = Math.max(m, at(energy, age + j * step));
            return volume * volume * m / CEILING;
        }

        private double at(float[] e, double age) {
            double at = (age - delay) * pitch;
            // already use first sample a tick before start: a frame- or sound-thread-driven voice starts a fraction of a tick
            // before mix tick counting, and its first frame's volume already follows this layer
            if (at < 0 && at >= -pitch) at = 0;
            if (at < 0 || e.length == 0) return 0;
            int i = (int) Math.floor(at);
            if (i >= e.length) return 0;
            double f = at - i;
            return i + 1 < e.length ? e[i] + (e[i + 1] - e[i]) * f : e[i] * (1 - f);
        }

        /** Ticks from blast start to layer end: both ceiling envelope and energy (its tail window follows recording). */
        public double ticks() {
            return delay + Math.max(envelope.length, energy.length) / Math.max(pitch, 1e-6) + 1;
        }
    }

    /** Blast: start tick and layers; factor comes from mix ({@link #factor}). */
    public final class Blast {
        public double start;
        public final List<Layer> layers = new ArrayList<>(5);
        public double end;
        /** Power before allocation and volume factor at {@link Mix#now} tick. */
        private double p, k = 1;
        /**
         * Its held power h squared at whole ticks from {@link #base} to its playing recordings' last sounding tick
         * ({@link #last}): its part of the window top, the peak so far until its power falls under {@link #FLOOR}.
         * Ticks before {@link #from} count 0: a blast rejoining the mix (an echo after its direct sound ended) holds
         * only what it still plays.
         */
        private double[] squares = new double[0];
        /** Its layers or its start changed since {@link #squares} were worked out: a blast gets four or five layers in one tick. */
        private boolean stale;
        private long base, last, from = Long.MIN_VALUE;
        /** Past {@link #last}: no longer holds the window. */
        private boolean silent;
        /** In the mix (not ended). */
        private boolean live = true;

        public Blast(double start) {
            this.start = start;
            this.end = start;
            this.base = (long) Math.floor(start);
            this.last = base - 1;
        }

        /** Add layer to mix; blast whose previous layers ended (echo ready after direct impact) rejoins it. */
        public void add(Layer l) {
            layers.add(l);
            end = Math.max(end, start + l.ticks());
            if (!live || silent) from = (long) Math.ceil(now);
            if (!live) {
                live = true;
                blasts.add(this);
            }
            changed();
        }

        /**
         * Sound actually started {@code ticks} after the tick it was requested: all blast
         * layers start from the actual start, like their voices.
         */
        public void late(double ticks) {
            if (!(ticks > 0)) return;
            start += ticks;
            end += ticks;
            changed();
        }

        /**
         * Blast power at {@code tick}, relative to ceiling: perspectives sum by amplitude (one recording, amplitude
         * mixed; power sum would underestimate by up to 3 dB), separate recordings
         * ({@link Layer#apart}: chest hit, impact at ear, echoes) by power (amplitude sum would double a blast
         * from 1 psi, making it play 3 dB below ceiling).
         */
        public double power(double tick) {
            return power(tick, false);
        }

        /** Like {@link #power}, from the recordings it plays ({@link Layer#played}) or the loudest variants. */
        private double power(double tick, boolean played) {
            double a = 0, apart = 0;
            for (Layer l : layers) {
                double p = played ? l.played(tick - start) : l.power(tick - start);
                if (l.apart()) apart += p;
                else a += Math.sqrt(p);
            }
            return a * a + apart;
        }

        /**
         * This blast's engine-voice energy at {@code tick} (perspectives and separate recordings, excluding our
         * own sources), relative to ceiling, before factor: summed like {@link #power} but from playing recordings'
         * energy, used by rumble when voices are absent.
         */
        public double voiced(double tick) {
            return voiced(tick, null);
        }

        /**
         * Like {@link #voiced(double)}, but only {@code voices}: i-th is i-th blast layer played by an engine voice
         * (not {@link Kind#OWN}), in layer order; null — all.
         */
        public double voiced(double tick, boolean @Nullable [] voices) {
            double a = 0, apart = 0;
            int i = 0;
            for (Layer l : layers) {
                if (l.kind() == Kind.OWN) continue;
                boolean on = voices == null || i < voices.length && voices[i];
                i++;
                if (!on) continue;
                double e = l.energy(tick - start);
                if (l.kind() == Kind.APART) apart += e;
                else a += Math.sqrt(e);
            }
            return a * a + apart;
        }

        /** Mix tick for which factors were computed. */
        public double now() {
            return now;
        }

        private void changed() {
            stale = true;
            silent = false;
            held = true;
            dirty = true;
        }

        private void squares() {
            if (!stale) return;
            stale = false;
            base = (long) Math.floor(start);
            last = base - 1;
            for (long t = (long) Math.ceil(end); t >= base; t--) {
                if (energy(t) > 0) {
                    last = t;
                    break;
                }
            }
            squares = new double[(int) (last - base + 1)];
            double h = 0;
            boolean released = false;
            for (int i = 0; i < squares.length; i++) {
                double p = base + i < from ? 0 : power(base + i);
                // under the floor by the recording it plays, not the loudest variant's longer tail; once under it, a
                // tail hovering at the floor does not hold again
                if (base + i >= from && !released && power(base + i, true) < FLOOR && h > 0) released = true;
                h = released || base + i < from ? p : Math.max(h, p);
                squares[i] = h * h;
            }
        }

        /** Energy of the recordings it plays at {@code tick}, our own sources included (the chosen variants). */
        private double energy(double tick) {
            double e = 0;
            for (Layer l : layers) e += l.energy(tick - start);
            return e;
        }

        /** Current volume factor for this blast's sounds (0..1): k_b = (L·p_b / (Σ p²)^½)^½. */
        public double factor() {
            update();
            return k;
        }

        /** What its sounds on our own sources are multiplied by: {@link #factor}, with the lift of the whole mix ({@link Loudness#LIFT}). */
        public double lifted() {
            return factor() * Loudness.LIFT;
        }

        /** Blast share in currently audible sound, relative to ceiling: Q_b = k_b²·p_b. */
        public double heard() {
            update();
            return k * k * p;
        }

        public boolean ended(double tick) {
            return end < tick;
        }
    }

    private final List<Blast> blasts = new ArrayList<>();
    /** Tick for which factors were computed. */
    private double now = Double.NaN;
    private boolean dirty = true;
    /** Window gain L at {@link #now} and its target 1/H; {@code held}: H needs recomputing. */
    private double window = 1, target = 1;
    private boolean held;

    /** Blast starting at {@code tick}: add layers with {@link Blast#add}. */
    public Blast blast(double tick) {
        at(tick);
        Blast b = new Blast(tick);
        blasts.add(b);
        held = true;
        dirty = true;
        return b;
    }

    /** Mix tick: remove ended blasts, compute factors for this tick. */
    public void at(double tick) {
        double dt = tick - now;
        if (tick != now) {
            now = tick;
            dirty = true;
            held = true;
        }
        blasts.removeIf(b -> {
            if (!b.ended(tick)) return false;
            b.live = false;
            held = true;
            return true;
        });
        // a blast whose playing recordings ended no longer holds the window
        boolean sounding = false;
        for (Blast b : blasts) {
            b.squares();
            if (!b.silent && b.last < tick) {
                b.silent = true;
                held = true;
            }
            sounding |= !b.silent;
        }
        if (dt > 0) {
            settle();
            if (window < target) window = Math.min(target, window * Math.pow(10, RELEASE * dt / 10));
        }
        // nothing plays: nothing to bring back slowly
        if (!sounding) window = target = 1;
    }

    /** Window target 1/H after the window moved or blasts came, went or fell silent: down at once, up at {@link #RELEASE} ({@link #at}). */
    private void settle() {
        if (!held) return;
        held = false;
        target = 1 / Math.max(1, top());
        if (target < window) window = target;
    }

    private void update() {
        if (!dirty && !held) return;
        dirty = false;
        settle();
        double sq = 0;
        for (Blast b : blasts) {
            // its playing recordings ended: it plays nothing (the envelope is the loudest variant's)
            b.p = b.silent ? 0 : b.power(now);
            sq += b.p * b.p;
        }
        double root = Math.sqrt(sq);
        // silence — factor 1: sound unknown to the envelope is not attenuated
        for (Blast b : blasts) b.k = sq > 0 ? Math.sqrt(Math.min(1, window * b.p / root)) : 1;
    }

    /** Window top H: the highest (Σ h²)^½ at this whole tick and the next (mix ticks are whole in play). */
    private double top() {
        long lo = (long) Math.floor(now), hi = lo + 2;
        double[] sum = new double[(int) (hi - lo)];
        for (Blast b : blasts) {
            if (b.silent) continue;
            b.squares();
            long from = Math.max(lo, b.base), to = Math.min(hi, b.base + b.squares.length);
            for (long t = from; t < to; t++) sum[(int) (t - lo)] += b.squares[(int) (t - b.base)];
        }
        double top = 0;
        for (double v : sum) top = Math.max(top, v);
        return Math.sqrt(top);
    }

    /** Window gain L at the current tick. */
    public double gain() {
        update();
        return window;
    }

    /** Game mix power at {@code tick}, relative to ceiling: Σ Q_b = L·(Σ p²)^½ ≤ 1 (checked in tests). */
    public double heard(double tick) {
        at(tick);
        return heard();
    }

    /** Current game mix power, relative to ceiling. */
    public double heard() {
        update();
        double sum = 0;
        for (Blast b : blasts) sum += b.k * b.k * b.p;
        return sum;
    }

    public void reset() {
        blasts.forEach(b -> b.live = false);
        blasts.clear();
        held = true;
        dirty = true;
    }

    public int size() {
        return blasts.size();
    }
}
