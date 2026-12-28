package ua.zentix.incoming.client.nuclear;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;

/**
 * The motion of an arm raised against a flash, played from motion capture at its own speed: real people, 100STYLE (Ian Mason, Sebastian Starke, Taku Komura, CC BY 4.0,
 * changed: {@code assets/incoming/motion/credits.txt}), baked by {@code tools/bake_flash_arm.py}. Without Minecraft.
 */
final class EyeShieldTakes {
    /** Channels: elbow and fingertips in the eyes' space, blocks (x right, y up, z back); the thumb's way; the body's angles, radians; how far the arm is raised; the hand's own
     * sway, m; the free arm. */
    static final int ELBOW = 0, TIP = 3, THUMB = 6, BOW = 9, ASIDE = 10, TILT = 11, LEAN = 12, RAISED = 13, SWAY = 14, SWING = 17, SPREAD = 18, CHANNELS = 19;
    private static final int FPS = 30;
    /** Where in the second recorded part the wrist leaves the face, s. */
    private static final double LEFT = 1.82;
    /** The arm is as good as up, {@link #UP}, so long after the flash, s: some actors take twice as long as others, and a reflex has only a second. */
    private static final double AT_FACE = .47;
    private static final float UP = .84f;
    /** From the held pose of the first part to that of the second, s. */
    private static final double JOIN = .7;

    /** One recording. {@code left}: of the left arm. */
    record Take(boolean left, float[][] up, float[][] down, double met) {
        /** How the thumb's way differs from that of the hold: the hand's own roll. */
        void roll(float[] pose, boolean mirrored, float[] out) {
            for (int i = 0; i < 3; i++) {
                float mean = 0;
                for (int f = 2 * FPS; f < 5 * FPS; f += FPS / 2) mean += up[f][THUMB + i] / 6;
                out[i] = pose[THUMB + i] - (mirrored && i == 0 ? -mean : mean);
            }
        }

        /**
         * The take {@code t} s after the flash, let go at {@code letGo} s.
         *
         * @param mirrored for the other arm
         */
        float[] at(double t, double letGo, boolean mirrored) {
            double join = Math.min(JOIN, .45 * letGo), on = EyeShield.smooth((t - (letGo - .05 - join)) / join);
            float[] a = frame(up, met + t - AT_FACE), b = frame(down, LEFT + t - letGo);
            for (int i = 0; i < CHANNELS; i++) a[i] += (float) ((b[i] - a[i]) * on);
            if (mirrored) for (int i : new int[]{ELBOW, TIP, THUMB, ASIDE, TILT, SWAY}) a[i] = -a[i];
            return a;
        }

        private static float[] frame(float[][] part, double t) {
            double at = Math.clamp(t * FPS, 0, part.length - 1.001);
            int i = (int) at;
            float k = (float) (at - i);
            float[] out = new float[CHANNELS];
            for (int c = 0; c < CHANNELS; c++) out[c] = part[i][c] + (part[i + 1][c] - part[i][c]) * k;
            return out;
        }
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
        try (InputStream raw = EyeShieldTakes.class.getResourceAsStream("/assets/incoming/motion/flash_arm.bin")) {
            if (raw == null) throw new IOException("flash_arm.bin is not in the jar");
            DataInputStream in = new DataInputStream(new BufferedInputStream(raw));
            int takes = in.readUnsignedByte();
            if (in.readUnsignedByte() != CHANNELS) throw new IOException("flash_arm.bin is of another version");
            for (int i = 0; i < takes; i++) {
                boolean isLeft = in.readBoolean();
                float[][] up = new float[in.readUnsignedShort()][CHANNELS], down = new float[in.readUnsignedShort()][CHANNELS];
                for (float[][] part : List.of(up, down)) for (float[] row : part) for (int c = 0; c < CHANNELS; c++) row[c] = in.readShort() / 4096f;
                int met = 0;
                while (met < up.length - 1 && up[met][RAISED] < UP) met++;
                (isLeft ? l : r).add(new Take(isLeft, up, down, met / (double) FPS));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        right = List.copyOf(r);
        left = List.copyOf(l);
    }
}
