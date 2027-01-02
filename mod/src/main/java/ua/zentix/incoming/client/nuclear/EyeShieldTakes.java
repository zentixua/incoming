package ua.zentix.incoming.client.nuclear;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * The motion of an arm raised against a flash. The raising and the living hold are played from motion capture at its own speed: real people, 100STYLE (Ian Mason, Sebastian Starke, Taku Komura, CC BY 4.0,
 * changed: {@code assets/incoming/motion/credits.txt}), baked by {@code tools/bake_flash_arm.py}. Without Minecraft.
 */
final class EyeShieldTakes {
    /** Channels: elbow and fingertips in the eyes' space, blocks (x right, y up, z back); the thumb's way; the body's angles, radians; how far the arm is raised; the hand's own
     * sway, m; the free arm. */
    static final int ELBOW = 0, TIP = 3, THUMB = 6, BOW = 9, ASIDE = 10, TILT = 11, LEAN = 12, RAISED = 13, SWAY = 14, SWING = 17, SPREAD = 18, CHANNELS = 19;
    /** After the recorded ones: how far the arm of the body is up, which has no visor to open and goes evenly all the way. */
    static final int BODY = CHANNELS;
    private static final int FPS = 30;
    /** The arm is as good as up, {@link #UP}, so long after the flash, s: some actors take twice as long as others, and a reflex has only a second. */
    private static final double AT_FACE = .47;
    private static final float UP = .84f;
    /**
     * The way down, share of it at even instants, measured on a person who lets a hand sink from before the eyes once the light can be borne: it creeps, goes evenly with a real
     * hand's small unevenness, dies out. A lowering of a shield, which the recordings have, is over in .3 s.
     */
    private static final double[] SINKS = {0, .02, .06, .11, .18, .28, .40, .50, .60, .70, .83, .94, .985, 1};
    /** What of the body's {@code RAISED} is left at even instants of its way down, so that its arm turns evenly from the brow to the hip ({@code EyeShieldBodyTest}). */
    private static final double[] EVEN = {1, .985, .95, .905, .855, .81, .765, .715, .655, .55, .37, .18, .045, 0};
    /** The hand is a visor before it sinks: so much of the movement, 0..1, it only lifts and opens outward, and the ball comes out from under it. */
    private static final double VISOR = .42;

    /** One recording. {@code left}: of the left arm. */
    record Take(boolean left, float[][] up, double met) {
        /** How the thumb's way differs from that of the hold: the hand's own roll. */
        void roll(float[] pose, boolean mirrored, float[] out) {
            for (int i = 0; i < 3; i++) {
                float mean = 0;
                for (int f = 2 * FPS; f < 5 * FPS; f += FPS / 2) mean += up[f][THUMB + i] / 6;
                out[i] = pose[THUMB + i] - (mirrored && i == 0 ? -mean : mean);
            }
        }

        /**
         * The take {@code t} s after the flash.
         *
         * @param down     how far it is on the way down, 0..1
         * @param mirrored for the other arm
         */
        float[] at(double t, double down, boolean mirrored) {
            float[] a = frame(up, met + t - AT_FACE);
            lower(a, down, left ? -1 : 1);
            if (mirrored) for (int i : new int[]{ELBOW, TIP, THUMB, ASIDE, TILT, SWAY}) a[i] = -a[i];
            return a;
        }

        /** The way out over the held pose, {@code u} 0..1: the face comes up under the hand, the forearm opens to its own side about the elbow, then all of it sinks. */
        private static void lower(float[] a, double u, float side) {
            if (u <= 0) return;
            float lift = (float) EyeShield.smooth(u / .5), aside = (float) EyeShield.smooth((u - .06) / .72), down = (float) sunk((u - VISOR) / (1 - VISOR));
            a[TIP] += side * .64f * aside;
            a[TIP + 1] += .10f * lift - 1.40f * down;
            // forward too: held out, not past the eye
            a[TIP + 2] += (-.78f - a[TIP + 2]) * lift;
            a[ELBOW + 2] += (-.66f - a[ELBOW + 2]) * lift;
            a[ELBOW] += side * .10f * aside;
            a[ELBOW + 1] += .04f * lift - .85f * down;
            a[BOW] *= 1 - .8f * (float) EyeShield.smooth(u / .7);
            a[LEAN] *= 1 - (float) EyeShield.smooth(u / .9);
            a[BODY] *= (float) along(EVEN, (u - .26) / .74);
            a[RAISED] *= 1 - .5f * down - .5f * (float) EyeShield.smooth((u - .2) / .8);
        }

        private static float[] frame(float[][] part, double t) {
            double at = Math.clamp(t * FPS, 0, part.length - 1.001);
            int i = (int) at;
            float k = (float) (at - i);
            float[] out = new float[CHANNELS + 1];
            for (int c = 0; c < CHANNELS; c++) out[c] = part[i][c] + (part[i + 1][c] - part[i][c]) * k;
            out[BODY] = out[RAISED];
            return out;
        }
    }

    /** Of the way down, {@code v} 0..1. */
    static double sunk(double v) { return along(SINKS, v); }

    /** Through the points at even instants without a corner. */
    private static double along(double[] points, double v) {
        double at = Math.clamp(v, 0, 1) * (points.length - 1);
        int i = Math.min((int) at, points.length - 2);
        double k = at - i, a = points[i], b = points[i + 1], before = i == 0 ? a : points[i - 1], after = i + 2 == points.length ? b : points[i + 2];
        return a + k * (.5 * (b - before) + k * (before - 2.5 * a + 2 * b - .5 * after + k * (1.5 * (a - b) + .5 * (after - before))));
    }

    private static List<Take> right, left;

    private EyeShieldTakes() {}

    /** Recordings of that arm. */
    static synchronized List<Take> of(boolean leftArm) {
        if (right == null) read();
        return leftArm ? left : right;
    }

    private static void read() {
        List<Take> r = new ArrayList<>(), l = new ArrayList<>();
        try (InputStream in = EyeShieldTakes.class.getResourceAsStream("/assets/incoming/motion/flash_arm.json")) {
            if (in == null) throw new IOException("flash_arm.json is not in the jar");
            JsonObject all = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            float one = all.get("one").getAsFloat();
            for (JsonElement take : all.getAsJsonArray("takes")) {
                boolean isLeft = take.getAsJsonObject().get("left").getAsBoolean();
                JsonArray frames = take.getAsJsonObject().getAsJsonArray("frames");
                float[][] up = new float[frames.size()][CHANNELS];
                for (int f = 0; f < up.length; f++) {
                    JsonArray row = frames.get(f).getAsJsonArray();
                    if (row.size() != CHANNELS) throw new IOException("flash_arm.json is of another version");
                    for (int c = 0; c < CHANNELS; c++) up[f][c] = row.get(c).getAsInt() / one;
                }
                int met = 0;
                while (met < up.length - 1 && up[met][RAISED] < UP) met++;
                (isLeft ? l : r).add(new Take(isLeft, up, met / (double) FPS));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        right = List.copyOf(r);
        left = List.copyOf(l);
    }
}
