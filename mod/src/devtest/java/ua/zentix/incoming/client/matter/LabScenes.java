package ua.zentix.incoming.client.matter;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Scenes of the lab. The strike here is a rough push at the ground, not a weapon's law. */
final class LabScenes {
    private LabScenes() {}

    static float[] strike(List<MatterSource> to, float x, float z, float t, float dust, float kg) {
        float k = (float) Math.cbrt(kg / 450);
        if (t < .35f) to.add(new MatterSource(x, 4 * k, z, 12 * k, 9, 26 * dust, 10 * dust, 230 / k, 0, 18 * (float) Math.sqrt(k), 0, 62 * (float) Math.sqrt(k), .7f, .85f, x * .37f + z, 9));
        else if (t < 4) to.add(new MatterSource(x, 1, z, 11 * k, .3f * (1 - t / 4), 2.5f * dust * (1 - t / 4), dust * (1 - t / 4), 0, 0, 0, 0, 0, .3f, .6f, 3.1f, 0));
        if (t >= 1.2f * k) return null;
        float r = 8 * k + 60 * k * (float) Math.pow(t / (1.2f * k), .7), a = Math.max(0, 1 - r / (75 * k)), a15 = (float) Math.pow(a, 1.5);
        return new float[]{x, z, r, 7, 9 * dust * a15, 160 * a15, 1.4f, .4f};
    }

    static float f(Map<String, String> s, String k, float d) { return s.containsKey(k) ? Float.parseFloat(s.get(k)) : d; }

    static LabWorld world(String scene) {
        LabWorld w = new LabWorld(-64, -64, 128, 128, -16, 32);
        if (scene.equals("house")) {
            w.box(18, 0, -8, 26, 6, 0, 2); w.box(19, 0, -7, 25, 5, -1, 0);                                       // closed house
            w.box(18, 0, 6, 26, 6, 14, 2); w.box(19, 0, 7, 25, 5, 13, 0); w.box(18, 0, 9, 19, 3, 11, 0);         // door toward the strike
            w.box(8, -5, -3, 14, 0, 3, 0);                                                                       // pit
            w.box(-30, 0, -20, -22, 9, 20, 2);
        }
        return w;
    }

    /** Runs a scene; every shot is a picture, and a state to look at again with {@link #view}. */
    static void run(String scene, File out, Map<String, String> set) throws Exception {
        MatterLab lab = new MatterLab(world(scene), (int) f(set, "slots", 384), out); MatterEngine e = lab.engine;
        e.law.windX = f(set, "wind", 3); e.law.windZ = 1; e.law.sweeps = (int) f(set, "sweeps", 5); e.law.angle = f(set, "angle", .002f); e.law.confinement = f(set, "conf", .25f);
        float kg = f(set, "kg", scene.equals("house") ? 50 : 450), dt = f(set, "dt", .05f), end = f(set, "end", 9);
        float[] c = camera(scene, set.getOrDefault("from", scene.equals("house") ? "near" : "mid"), f(set, "dist", 0)); e.eye(c[0], c[1], c[2]);
        float[] shots = {.5f, 1, 2, 4, 6, 9, 15, 25, 40, 60}; int shot = 0, n = 0; long t0 = System.nanoTime();
        while (e.time() < end + 1e-3) {
            List<MatterSource> now = new ArrayList<>(); float[] wave = strike(now, 0, 0, e.time(), f(set, "dust", 1), kg);
            e.step(dt, now, wave); n++;
            if (n % 20 == 0) lab.log(String.format("%.0fs", (System.nanoTime() - t0) / 1e9));
            if (shot < shots.length && e.time() >= shots[shot] - 1e-3) {
                LabState.save(e, scene, new File(out, String.format("%s-%s.state", scene, shots[shot]))); shot++;
                lab.shoot(c[0], c[1], c[2], c[3], c[4], c[5], c[6]); lab.save(scene, 3);
            }
        }
    }

    /** Eye, target, field of view. */
    static float[] camera(String scene, String name, float dist) {
        boolean house = scene.equals("house");
        float[] c = switch (name) {
            case "near" -> house ? new float[]{8, 20, -38, 8, 4, 0, 60} : new float[]{14, 2, -21, 0, 12, 0, 70};
            case "mid" -> house ? new float[]{-20, 12, -86, 10, 6, 0, 45} : new float[]{0, 2, -90, 4, 32, 0, 60};
            case "far" -> new float[]{60, 4, -500, 0, 45, 0, 24};
            case "inside" -> house ? new float[]{15, 1.6f, 3, 24, 2.5f, 8, 75} : new float[]{5, 1.6f, -9, 40, 8, 30, 75};
            case "room" -> new float[]{23.5f, 1.6f, 12.2f, 18, 1.8f, 9, 75};
            case "pit" -> new float[]{4, 4, -7, 12, -4, 1, 60};
            case "top" -> new float[]{30, 70, -40, 6, 0, 0, 60};
            default -> throw new IllegalArgumentException(name);
        };
        if (dist > 0) c[2] = -dist;
        return c;
    }

    /** Pictures of saved states: {@code state=a,b view=near,mid light=day,low}, a row for each state and view;
     * {@code on=1.5} lets the matter go on for as many seconds first, {@code save} keeps what came of it. */
    static void view(File out, Map<String, String> set) throws Exception {
        String[] states = set.get("state").split(","), views = set.getOrDefault("view", "mid").split(","), lights = set.getOrDefault("light", "day").split(",");
        MatterLab lab = null;
        for (String s : states) {
            LabState.Head h = LabState.head(new File(s));
            if (lab == null) lab = new MatterLab(world(h.scene()), h.slots(), out);
            LabState.load(lab.engine, new File(s)); MatterPicture p = lab.engine.picture;
            lab.engine.law.windX = 3; lab.engine.law.windZ = 1;
            float[] from = camera(h.scene(), views[0], 0); lab.engine.eye(from[0], from[1], from[2]);
            for (int n = Math.round(f(set, "on", 0) / .05f); n > 0; n--) { List<MatterSource> now = new ArrayList<>(); float[] wave = strike(now, 0, 0, lab.engine.time(), 1, h.scene().equals("house") ? 50 : 450); lab.engine.step(.05f, now, wave); }
            if (set.containsKey("save")) LabState.save(lab.engine, h.scene(), new File(set.get("save")));
            lab.frames = (int) f(set, "frames", 8); lab.width = (int) f(set, "width", 960); lab.height = lab.width * 9 / 16; p.detail = f(set, "detail", 1);
            if (set.containsKey("ball")) { String[] b = set.get("ball").split(":"); float[] v = new float[7]; for (int i = 0; i < 7; i++) v[i] = Float.parseFloat(b[i]); lab.ball = new MatterPicture.Ball(v[0], v[1], v[2], v[3], v[4], v[5], v[6]); }
            for (String v : views) for (String l : lights) {
                lab.light = MatterLab.Light.valueOf(l.toUpperCase(java.util.Locale.ROOT)); float[] c = camera(h.scene(), v, 0);
                if (set.containsKey("crop")) c[6] = f(set, "crop", 60);
                long t0 = System.nanoTime(); lab.shoot(c[0], c[1], c[2], c[3], c[4], c[5], c[6]);
                System.out.printf("%s %s %s %.1fs%n", new File(s).getName(), v, l, (System.nanoTime() - t0) / 1e9);
            }
        }
        lab.save(set.getOrDefault("name", "view"), (int) f(set, "across", lights.length));
        int err = org.lwjgl.opengl.GL11C.glGetError(); if (err != 0) System.out.println("GL error " + Integer.toHexString(err));
    }

    /**
     * A camera in motion past a saved state, 60 frames a second: {@code move=still|turn|walk}, {@code live=1} lets the matter go on.
     * Turn: half a turn away and back in 0.2 s, then still. Prints how far each picture is from one gathered over 64 frames.
     */
    static void film(File out, Map<String, String> set) throws Exception {
        LabState.Head h = LabState.head(new File(set.get("state"))); MatterLab lab = new MatterLab(world(h.scene()), h.slots(), out); LabState.load(lab.engine, new File(set.get("state")));
        lab.width = (int) f(set, "width", 960); lab.height = lab.width * 9 / 16; lab.light = MatterLab.Light.valueOf(set.getOrDefault("light", "day").toUpperCase(java.util.Locale.ROOT));
        MatterEngine e = lab.engine; e.law.windX = 3; e.law.windZ = 1; float kg = h.scene().equals("house") ? 50 : 450;
        float[] c = camera(h.scene(), set.getOrDefault("view", "mid"), 0), was = null; int frames = (int) f(set, "frames", 24); boolean live = f(set, "live", 0) > 0; String move = set.getOrDefault("move", "still");
        e.eye(c[0], c[1], c[2]); if (set.containsKey("crop")) c[6] = f(set, "crop", 60);
        java.awt.image.BufferedImage truth = null;
        if (!live) { lab.frames = 64; e.picture.keep = 64; truth = lab.shoot(c[0], c[1], c[2], c[3], c[4], c[5], c[6]); e.picture.keep = 16; javax.imageio.ImageIO.write(truth, "png", new File(out, "truth.png")); }
        for (int n = 0; n < frames; n++) {
            float left = (frames - 1 - n) / 60f; float[] k = c.clone();
            if (move.equals("turn")) { double a = n < 12 ? Math.PI * Math.min(1, (12 - n) / 6.) : 0, dx = c[3] - c[0], dz = c[5] - c[2]; k[3] = (float) (c[0] + dx * Math.cos(a) - dz * Math.sin(a)); k[5] = (float) (c[2] + dx * Math.sin(a) + dz * Math.cos(a)); }
            if (move.equals("walk")) { k[0] -= 6 * left; k[3] -= 6 * left; }
            if (live) {
                if (n % 3 == 0) { List<MatterSource> now = new ArrayList<>(); float[] wave = strike(now, 0, 0, e.time(), 1, kg); e.step(.05f, now, wave); }
                e.picture.since(n % 3 / 60f); lab.relight = n % 3 == 0;
            }
            var i = lab.frame(k, was, n, live ? 1 / 60f : 0, true); was = k; javax.imageio.ImageIO.write(i, "png", new File(out, String.format("f%03d.png", n)));
            if (truth != null) System.out.printf("%d %.2f%n", n, apart(i, truth));
        }
    }

    /** Mean difference of two pictures, levels of 255. */
    static double apart(java.awt.image.BufferedImage a, java.awt.image.BufferedImage b) {
        long s = 0; for (int y = 0; y < a.getHeight(); y++) for (int x = 0; x < a.getWidth(); x++) s += Math.abs((a.getRGB(x, y) >> 8 & 255) - (b.getRGB(x, y) >> 8 & 255));
        return (double) s / a.getWidth() / a.getHeight();
    }

    /**
     * Numbers of saved states: texture reads (with {@code count=1}), how well the volume of {@code front.glsl} agrees with rays that end at a
     * depth, and the optical depth of the picture with and without the detail (the detail may not add or lose matter).
     */
    static void check(Map<String, String> set) throws Exception {
        MatterLab lab = null;
        for (String st : set.get("state").split(",")) {
            LabState.Head h = LabState.head(new File(st)); if (lab == null) lab = new MatterLab(world(h.scene()), h.slots(), new File(".")); LabState.load(lab.engine, new File(st));
            MatterPicture p = lab.engine.picture; lab.width = (int) f(set, "width", 640); lab.height = lab.width * 9 / 16; p.keep = 8; int w = lab.width, ht = lab.height;
            for (String v : set.getOrDefault("view", "mid,near").split(",")) {
                float[] c = camera(h.scene(), v, 0); String line = new File(st).getName() + " " + v;
                if (set.containsKey("count")) {
                    int[] n = p.counted(); lab.flat = 0; lab.screen().forget(); lab.frame(c, null, 0, 0, false); n = p.counted();
                    System.out.printf("%s: bricks %d, light %.0f reads a node (%.1f a cell), march %.1f a pixel of %d, %.0f in matter (%.0f %% of pixels)%n", line, lab.engine.bricksInUse(), n[1] / (double) n[0], n[1] / (double) n[0] * 1000 / 4096, n[3] / (double) n[2], n[2], n[5] / (double) Math.max(n[4], 1), 100. * n[4] / n[2]);
                    continue;
                }
                float[][] t = new float[2][];
                for (int k = 0; k < 2; k++) { p.detail = 1 - k; lab.flat = 1000; lab.screen().forget(); for (int n = 0; n < 8; n++) lab.frame(c, n == 0 ? null : c, n, 0, false); t[k] = pixels(lab.screen().picture, w, ht); }
                double a = 0, b = 0; for (int i = 3; i < t[0].length; i += 4) { a += 1 - t[0][i]; b += 1 - t[1][i]; }
                System.out.printf("%s: covered with detail %.4f, without %.4f%n", line, a * 4 / t[0].length, b * 4 / t[0].length); p.detail = 0;
                float at = (float) Math.sqrt(Math.pow(c[0], 2) + Math.pow(c[1], 2) + Math.pow(c[2], 2));
                for (float d : new float[]{.9f * at, at, 1.1f * at}) {
                    lab.flat = d; lab.screen().forget(); for (int n = 0; n < 8; n++) lab.frame(c, n == 0 ? null : c, n, 0, false);
                    float[] x = pixels(lab.screen().picture, w, ht); double e = 0, big = 0; int fw = lab.screen().frontW(), fh = lab.screen().frontH(), all = 0;
                    float[] vol = new float[fw * fh * 32 * 4]; org.lwjgl.opengl.GL11C.glBindTexture(org.lwjgl.opengl.GL12C.GL_TEXTURE_3D, lab.screen().front()); org.lwjgl.opengl.GL11C.glGetTexImage(org.lwjgl.opengl.GL12C.GL_TEXTURE_3D, 0, org.lwjgl.opengl.GL11C.GL_RGBA, org.lwjgl.opengl.GL11C.GL_FLOAT, vol);
                    double z = Math.log(d + 1) / Math.log(2) * 31 / 12; int z0 = (int) z; double zf = z - z0;
                    for (int y = 0; y < fh; y++) for (int i = 0; i < fw; i++) { int px = (int) ((i + .5) * w / fw), py = (int) ((y + .5) * ht / fh); double q = vol[(z0 * fw * fh + y * fw + i) * 4 + 3] * (1 - zf) + vol[((z0 + 1) * fw * fh + y * fw + i) * 4 + 3] * zf, g = Math.abs(q - x[(py * w + px) * 4 + 3]); e += g; big = Math.max(big, g); all++; }
                    System.out.printf("  front at %.0f m: transmittance off by %.3f, at most %.2f%n", d, e / all, big);
                }
                lab.flat = 0;
            }
        }
    }

    private static float[] pixels(int t, int w, int h) { float[] p = new float[w * h * 4]; org.lwjgl.opengl.GL11C.glBindTexture(org.lwjgl.opengl.GL11C.GL_TEXTURE_2D, t); org.lwjgl.opengl.GL11C.glGetTexImage(org.lwjgl.opengl.GL11C.GL_TEXTURE_2D, 0, org.lwjgl.opengl.GL11C.GL_RGBA, org.lwjgl.opengl.GL11C.GL_FLOAT, p); return p; }
}
