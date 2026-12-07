package ua.zentix.incoming.client.nuclear;

import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.model.MushroomModel;
import ua.zentix.incoming.nuclear.model.Yield;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Mushroom slots ({@link MushroomField#frame}) go to the mushrooms covering the most of the screen ({@link MushroomField#screen}
 * of {@link MushroomField#body}): one in the middle of the view is drawn without zoom while mushrooms beside or behind the
 * camera, larger by angle, are alive.
 */
class MushroomSlotsTest {
    /**
     * The map of 07.12 at 21:14:27 (22 live 2–5 kt ground bursts across ±5.5 km): id, seconds since the burst, kt, x, ground y, z.
     * The eye stood at {@link #EYE} facing yaw −128.2°, pitch −2.2°, 70° vertical view at 2561 × 1601: #44 (2 kt, 4,068 blocks)
     * at the centre was drawn only under the 4× zoom.
     */
    static final double[][] LAYOUT = {
            {25, 365, 3, -4137, 71, -495}, {26, 300, 4, -152, 84, 4990}, {27, 276, 5, 247, 63, 4054},
            {28, 242, 4, -4263, 63, -4265}, {29, 214, 4, -4505, 63, -4070}, {30, 208, 4, -3453, 63, 33},
            {31, 184, 2, 1896, 63, -3539}, {32, 170, 5, 4012, 63, -595}, {33, 154, 2, -4619, 63, 3376},
            {34, 146, 2, 1076, 64, -36}, {35, 138, 4, 5091, 69, 1623}, {36, 134, 2, 2967, 63, -1534},
            {37, 117, 5, -3998, 72, -1787}, {38, 110, 2, -1016, 63, -2875}, {39, 93, 5, -2309, 72, 114},
            {40, 75, 4, -5131, 78, -5474}, {41, 68, 4, 5489, 86, -2168}, {42, 57, 5, -5497, 68, 5558},
            {43, 45, 3, 1186, 67, 4961}, {44, 38, 2, 5280, 66, -4662}, {45, 22, 5, -3867, 77, -3701},
            {46, 10, 2, -1188, 63, 5384}};
    static final Vec3 EYE = new Vec3(2090, 451, -2139);
    static final double YAW = -128.2, PITCH = -2.2;
    /** The wind of that evening is not logged: calm, light and fresh from several sides, m/s. */
    static final double[][] WINDS = {{0, 0}, {0, 5}, {90, 5}, {200, 8}, {315, 3}};
    static final double[] NO_FOOT = {1, 0, 0, 0, 0};

    /** Eye-relative view-projection as the game's (yaw/pitch in degrees, Minecraft convention), {@code zoom} narrows the view. */
    static Matrix4f view(double yaw, double pitch, double zoom) {
        double y = Math.toRadians(yaw), p = Math.toRadians(pitch);
        float fov = (float) (2 * Math.atan(Math.tan(Math.toRadians(35)) / zoom));
        return new Matrix4f().perspective(fov, 2561f / 1601f, 0.05f, 768f)
                .lookAlong((float) (-Math.sin(y) * Math.cos(p)), (float) -Math.sin(p), (float) (Math.cos(y) * Math.cos(p)), 0, 1, 0);
    }

    record Mushroom(int id, Detonation d, MushroomModel.Shape s) {}

    static List<Mushroom> layout(double windDeg, double windSpeed) {
        List<Mushroom> out = new ArrayList<>();
        for (double[] r : LAYOUT) {
            Detonation d = new Detonation((int) r[0], new Vec3(r[3], r[4], r[5]), r[4], r[2], true, 0, (float) Math.toRadians(windDeg),
                    (float) windSpeed, 20_000, 7, 1f, false, 0.35f);
            out.add(new Mushroom((int) r[0], d, MushroomModel.shape(r[1], r[2], 0, true, 1e9)));
        }
        return out;
    }

    static double share(Mushroom m, Matrix4f view) {
        float[] boxes = new float[MushroomField.PARTS * 6];
        return MushroomField.screen(view, boxes, MushroomField.body(m.d, m.s, null, NO_FOOT, EYE.x, EYE.y, EYE.z, boxes));
    }

    /** Ids the slots take, as {@link MushroomField#frame} chooses them. */
    static Set<Integer> chosen(List<Mushroom> all, Matrix4f view) {
        double[] sizes = new double[MushroomField.MUSHROOMS];
        int[] ids = new int[MushroomField.MUSHROOMS];
        int n = 0;
        for (Mushroom m : all) {
            double size = share(m, view);
            if (size <= 0) continue;
            int at = MushroomField.slot(sizes, n, size);
            if (at < 0) continue;
            if (at == n) n++;
            sizes[at] = size;
            ids[at] = m.id;
        }
        Set<Integer> out = new HashSet<>();
        for (int k = 0; k < n; k++) out.add(ids[k]);
        return out;
    }

    @Test
    void theMushroomInTheMiddleIsDrawnWithoutZoom() {
        for (double[] wind : WINDS) {
            List<Mushroom> all = layout(wind[0], wind[1]);
            Matrix4f normal = view(YAW, PITCH, 1), zoomed = view(YAW, PITCH, 4);
            String at = String.format(Locale.ROOT, "wind %.0f° %.0f m/s", wind[0], wind[1]);
            assertTrue(chosen(all, normal).contains(44), at + ": #44 at the centre, normal view " + chosen(all, normal));
            assertTrue(chosen(all, normal).contains(41), at + ": #41 at the right edge, normal view");
            assertTrue(chosen(all, zoomed).contains(44), at + ": #44 under the zoom");
            // what the slots skip covers less of the screen than any drawn one
            Set<Integer> drawn = chosen(all, normal);
            double least = Double.POSITIVE_INFINITY, skipped = 0;
            for (Mushroom m : all) {
                if (drawn.contains(m.id)) least = Math.min(least, share(m, normal));
                else skipped = Math.max(skipped, share(m, normal));
            }
            assertTrue(skipped <= least, at + ": a skipped mushroom covers " + skipped + " > drawn " + least);
        }
    }

    @Test
    void mushroomsBehindTheCameraTakeNoSlot() {
        for (double[] wind : WINDS) {
            List<Mushroom> all = layout(wind[0], wind[1]);
            Matrix4f back = view(YAW + 180, PITCH, 1);
            for (Mushroom m : all) {
                if (m.id != 44 && m.id != 41) continue;
                assertEquals(0, share(m, back), 0, "#" + m.id + " behind the camera");
            }
            assertTrue(!chosen(all, back).contains(44));
        }
    }

    /** A mushroom filling the whole view (the eye inside its stem) and one at the screen's centre both count. */
    @Test
    void theScreenShareIsTheScreen() {
        Detonation d = new Detonation(1, new Vec3(0, 64, 0), 64, 15, true, 0, 0, 0, 20_000, 7, 1f, false, 0.35f);
        MushroomModel.Shape s = MushroomModel.shape(300, 15, 0, true, 1e9);
        float[] boxes = new float[MushroomField.PARTS * 6];
        Matrix4f level = view(0, 0, 1);
        int n = MushroomField.body(d, s, null, NO_FOOT, 0, 200, 0, boxes);
        assertTrue(MushroomField.screen(level, boxes, n) >= 1, "inside the stem");
        // far ahead, small: its share is about its boxes' angular area
        n = MushroomField.body(d, s, null, NO_FOOT, 0, 64, -200_000, boxes);
        double share = MushroomField.screen(level, boxes, n);
        assertTrue(share > 0 && share < 0.05, "far mushroom share " + share);
        // turned 90° away: nothing on screen
        assertEquals(0, MushroomField.screen(view(90, 0, 1), boxes, n), 0);
    }

    /**
     * The body boxes hold every part's matter at the reach the shader draws ({@code mushGap}): billowed ring and dome, stem
     * with its base inflow band, skirt above ground, each around the axis drifted by its share at that height.
     */
    @Test
    void bodyBoxesHoldTheBody() {
        double[] foot = {200, 0.01, 0.9, 900, 700};
        for (double y : new double[]{1, 5, 15, 300}) for (boolean surface : new boolean[]{true, false}) {
            double hob = surface ? 0 : Yield.optimalBurstHeight(y);
            for (double t : new double[]{1, 4, 10, 30, 90, 300, 900}) for (double[] wind : WINDS) for (double[] f : new double[][]{NO_FOOT, foot}) {
                MushroomModel.Shape s = MushroomModel.shape(t, y, hob, surface, 1e9);
                if (s == null) continue;
                Detonation d = new Detonation(1, new Vec3(100, 64 + hob, -50), 64, y, surface, 0, (float) Math.toRadians(wind[0]),
                        (float) wind[1], 20_000, 7, 1f, false, 0.35f);
                float[] boxes = new float[MushroomField.PARTS * 6];
                int n = MushroomField.body(d, s, null, f, 30, 80, 20, boxes);
                String at = String.format(Locale.ROOT, "%.0f kt %s t=%.0f wind %.0f/%.0f", y, surface ? "ground" : "air", t, wind[0], wind[1]);
                double end = Math.max(s.endTop(), 1), drift = wind[1] * t, u = MushroomField.capUnit(s);
                double ring = 1 + MushroomField.REACH_CAP * u / Math.min(s.ringA(), s.ringB());
                double dome = 1 + MushroomField.REACH_CAP * u / Math.min(s.domeR(), s.domeH());
                for (int i = 0; i < 64; i++) {
                    double th = 2 * Math.PI * i / 64;
                    for (int j = 0; j < 16; j++) {
                        double phi = 2 * Math.PI * j / 16;
                        // ring section edge, dome edge
                        hold(boxes, n, d, wind, drift, end, phi, s.ringR() + s.ringA() * ring * Math.cos(th), s.capY() + s.ringB() * ring * Math.sin(th), at + " ring");
                        hold(boxes, n, d, wind, drift, end, phi, s.domeR() * dome * Math.abs(Math.cos(th)), s.domeY() + s.domeH() * dome * Math.sin(th), at + " dome");
                        if (s.skirtTau() > 0) {
                            double k = 1 + MushroomField.REACH_SKIRT * MushroomField.skirtUnit(s) / Math.min(s.skirtW(), s.skirtH());
                            double h = s.skirtH() * k * Math.sin(th);
                            if (h >= 0) hold(boxes, n, d, wind, drift, end, phi, s.skirtR() + s.skirtW() * k * Math.cos(th), h, at + " skirt");
                        }
                        if (s.stemTau() > 0) {
                            double h = MushroomField.stemTop(s) * i / 63, flare = MushroomModel.dustFlare(s);
                            double r = (1 + MushroomField.REACH_STEM) * MushroomModel.stemRadius(h / Math.max(s.capBottom(), 1), s.stemR(), flare);
                            if (f[2] > 0 && h < f[4]) r += f[2] * MushroomField.footWidth(h, f[0]);
                            hold(boxes, n, d, wind, drift, end, phi, r, h, at + " stem");
                        }
                    }
                }
            }
        }
    }

    /** Body point at local radius {@code r} toward azimuth {@code phi}, height {@code h} above ground zero, in some box (eye 30 80 20). */
    private static void hold(float[] boxes, int n, Detonation d, double[] wind, double drift, double end, double phi, double r, double h,
                             String what) {
        if (h < 0) return;
        double share = MushroomModel.driftShare(h, end), dir = Math.toRadians(wind[0]);
        double x = d.burst().x + Math.cos(dir) * drift * share + r * Math.cos(phi) - 30, z = d.burst().z + Math.sin(dir) * drift * share
                + r * Math.sin(phi) - 20, y = d.groundY() + h - 80;
        for (int b = 0; b < n; b++) {
            int o = 6 * b;
            double e = 1e-3 * (1 + Math.abs(x) + Math.abs(y) + Math.abs(z));
            if (x >= boxes[o] - e && x <= boxes[o + 3] + e && y >= boxes[o + 1] - e && y <= boxes[o + 4] + e && z >= boxes[o + 2] - e
                    && z <= boxes[o + 5] + e) return;
        }
        throw new AssertionError(String.format(Locale.ROOT, "%s: (%.1f %.1f %.1f) at height %.1f outside every box", what, x, y, z, h));
    }
}
