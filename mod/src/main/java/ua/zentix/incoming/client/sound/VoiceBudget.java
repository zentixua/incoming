package ua.zentix.incoming.client.sound;

import java.util.Arrays;
import java.util.Comparator;
import java.util.stream.IntStream;
import ua.zentix.base.api.Trace;
import ua.zentix.scene.sound.Loudness;
import ua.zentix.scene.sound.PowerMix;

/**
 * Which projectile-engine layers hold an OpenAL channel (without Minecraft, covered by a unit test).
 * <p>
 * Static-sound channels are shared: OpenAL Soft has ~250 (without device information, 22), and when exhausted
 * engine silently refuses new sound, including blasts. A layer therefore plays only while audible, at most
 * {@link #CAP} engine layers simultaneously, the loudest; remaining channels are for one-shots. To avoid clicks
 * and engine churn, selection has margin: an inaudible layer holds its channel another {@link #HOLD} ticks;
 * a playing layer yields to a newcomer only if it is {@link #KEEP} times louder.
 */
final class VoiceBudget {
    /**
     * Gain relative to {@link Loudness#ENGINE_LUFS} below which a layer or one-shot is silent in game and takes no
     * channel: −46 dB, −65 LUFS, 26 dB under the ambience the player hears ({@link Loudness#BACKGROUND_LUFS}).
     * presentation: a channel floor, not hearing; audibility itself is the margin over background
     * ({@link Loudness#fade}), the same the server decides by ({@code Hearing.audible}).
     */
    static final float AUDIBLE = 0.005f;
    /** Layer inaudible for this many consecutive ticks releases channel (budget). */
    static final int HOLD = 20;
    /** Simultaneously playing engine layers (channel budget). */
    static final int CAP = 48;
    /** New layer must be this many times louder (gain, +6 dB) than playing one to take its slot (presentation). */
    static final float KEEP = 2;

    private VoiceBudget() {}

    /**
     * Which layers should play this tick.
     *
     * @param gain  each layer's gain this tick (target, before smoothing)
     * @param live  layer currently playing (holding channel)
     * @param quiet consecutive inaudible ticks ({@code gain < AUDIBLE})
     * @param cap   maximum playing layers
     */
    static boolean[] select(float[] gain, boolean[] live, int[] quiet, int cap) {
        int n = gain.length;
        boolean[] keep = new boolean[n];
        int[] wanted = IntStream.range(0, n).filter(i -> gain[i] >= AUDIBLE || live[i] && quiet[i] < HOLD).toArray();
        if (wanted.length > cap) {
            Integer[] order = Arrays.stream(wanted).boxed().toArray(Integer[]::new);
            Arrays.sort(order, Comparator.comparingDouble((Integer i) -> gain[i] * (live[i] ? KEEP : 1)).reversed());
            wanted = Arrays.stream(order, 0, cap).mapToInt(Integer::intValue).toArray();
        }
        for (int i : wanted) keep[i] = true;
        return keep;
    }

    /**
     * What each layer would play once the engine bus's power goes to the layers that can hold a channel: bus members
     * ({@code weight > 0}, {@link PowerMix#add}) rank as {@link #select} ranks layers (a playing one counts {@link #KEEP}
     * times louder); the first {@code cap} that each still play over their {@link #floor} carry the whole bus, the rest
     * play 0; other layers keep their gain. So a raid is audible as soon as its bus is, and a newcomer takes a playing
     * member's channel only past the KEEP margin.
     */
    static float[] spread(float[] gain, double[] weight, boolean[] live, int cap) {
        int n = gain.length;
        double all = 0;
        for (double w : weight) all += w;
        Integer[] bus = IntStream.range(0, n).filter(i -> weight[i] > 0).boxed()
                .sorted(Comparator.comparingDouble((Integer i) -> weight[i] * (live[i] ? KEEP * KEEP : 1)).reversed()).toArray(Integer[]::new);
        // the most members that each still play over the floor: the m-th's share grows as fewer members carry the bus
        double kept = 0, scale = 1;
        int m = 0;
        for (; m < Math.min(cap, bus.length); m++) {
            double s = Math.sqrt(all / (kept + weight[bus[m]]));
            if (gain[bus[m]] * s < floor(live[bus[m]]) && m > 0) break;
            kept += weight[bus[m]];
            scale = s;
        }
        // members past the m-th carry nothing: their power plays in the first m
        float[] out = gain.clone();
        for (int j = 0; j < bus.length; j++) out[bus[j]] = j < m ? (float) (gain[bus[j]] * scale) : 0;
        return out;
    }

    /** For a Java recording: how many of the layers that could be heard have a channel. */
    static void trace(float[] plays, boolean[] keep) {
        int heard = 0, held = 0;
        for (int i = 0; i < plays.length; i++) {
            if (plays[i] >= AUDIBLE) heard++;
            if (keep[i]) held++;
        }
        if (heard + held > 0) Trace.write("flight.sound.voices", null, heard, held, "layers to be heard, layers let play, of %d and at most %d", plays.length, CAP);
    }

    /** Audibility floor for a layer: a playing one keeps its channel down to {@link #KEEP} times quieter, as in {@link #select}. */
    static float floor(boolean live) {
        return live ? AUDIBLE / KEEP : AUDIBLE;
    }

    /**
     * Gain multiplier for the layers that play ({@code keep}) so the engine bus's power stays whole: the shares
     * ({@code weight}, {@link PowerMix#add}) of layers left without a channel go to those that play, as rumble keeps the
     * power of blasts without a voice. Without it a raid past {@link #CAP} layers would play quieter than a smaller one.
     */
    static double scale(double[] weight, boolean[] keep) {
        double all = 0, kept = 0;
        for (int i = 0; i < weight.length; i++) {
            all += weight[i];
            if (keep[i]) kept += weight[i];
        }
        return kept > 0 ? Math.sqrt(all / kept) : 1;
    }
}
