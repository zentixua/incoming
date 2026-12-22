package ua.zentix.incoming.client.matter;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL42C;
import ua.zentix.incoming.client.matter.source.Amounts;
import ua.zentix.incoming.client.matter.source.Ground;
import ua.zentix.incoming.client.matter.source.GroundWave;
import ua.zentix.incoming.client.matter.source.Unevenness;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * Dust the blast waves lift. A wave gets a map of the ground it will meet, taken once when it starts: height of the first surface
 * under open sky and the dust a square metre of it gives; and a table of the front's timing by distance.
 */
final class Waves {
    static final int SIDE = 128, MOST = 16, NODES = 64;
    /** Dust thinner than this optical depth, seen from above, gets no bricks. */
    private static final float SEEN = .012f;

    private record Wave(GroundWave law, float x, float z, float outer, double born, float[] map, int layer) {}

    private final List<Wave> waves = new ArrayList<>();
    private final boolean[] taken = new boolean[MOST];
    private final int map, course;
    private final float[] place = new float[4 * MOST], age = new float[4 * MOST], kinds = new float[4 * 12];

    Waves() {
        map = texture(GL30C.GL_TEXTURE_2D_ARRAY, SIDE, SIDE, MOST); course = texture(GL30C.GL_TEXTURE_2D_ARRAY, NODES, 1, MOST);
    }

    private static int texture(int target, int w, int h, int d) {
        int t = GL11C.glGenTextures(); GL11C.glBindTexture(target, t); GL42C.glTexStorage3D(target, 1, GL30C.GL_RGBA32F, w, h, d);
        GL11C.glTexParameteri(target, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_NEAREST); GL11C.glTexParameteri(target, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_NEAREST);
        return t;
    }

    void close() { GL11C.glDeleteTextures(new int[]{map, course}); }

    /** A wave whose burst was at engine time {@code born} over ({@code x}, {@code z}). The newest wins where too many run at once. */
    void add(GroundWave law, float x, float z, double born, float uneven, long seed, MatterBlocks ground) {
        if (waves.size() == MOST) taken[waves.removeFirst().layer] = false;
        int layer = 0; while (taken[layer]) layer++;
        taken[layer] = true;
        float outer = (float) law.outer(), cell = 2 * outer / SIDE; float[] m = new float[SIDE * SIDE * 4];
        for (int j = 0; j < SIDE; j++) for (int i = 0; i < SIDE; i++) {
            float dx = (i + .5f) * cell - outer, dz = (j + .5f) * cell - outer; int k = (j * SIDE + i) * 4;
            double r = Math.hypot(dx, dz);
            m[k] = ground.height(x + dx, z + dz);
            if (r >= outer) continue;
            Ground g = ground.kind(x + dx, z + dz);
            Amounts a = law.lifted(g, r, 0, 1e9); float w = (float) Unevenness.ground(uneven, seed, dx, dz);
            m[k + 1] = (float) (a.fine() + a.mist()) * w; m[k + 2] = (float) a.coarse() * w; m[k + 3] = (float) Math.min(law.topAt(r), 999) + 1000 * g.ordinal();
        }
        float[] c = new float[NODES * 4];
        for (int i = 0; i < NODES; i++) { double r = outer * (i + .5) / NODES; c[4 * i] = (float) at(law, law.arrival(), r); c[4 * i + 1] = (float) Math.max(at(law, law.duration(), r), .01); c[4 * i + 2] = (float) at(law, law.heat(), r); c[4 * i + 3] = (float) ua.zentix.incoming.nuclear.model.DustModel.RISE_S; }
        GL11C.glPixelStorei(GL11C.GL_UNPACK_ALIGNMENT, 4);
        upload(map, SIDE, SIDE, layer, m); upload(course, NODES, 1, layer, c);
        waves.add(new Wave(law, x, z, outer, born, m, layer));
    }

    private static double at(GroundWave law, double[] v, double at) {
        double[] r = law.r();
        if (at <= r[0]) return v[0];
        for (int i = 1; i < r.length; i++) if (at < r[i]) return v[i - 1] + (v[i] - v[i - 1]) * (at - r[i - 1]) / (r[i] - r[i - 1]);
        return v[v.length - 1];
    }

    private static void upload(int t, int w, int h, int layer, float[] data) {
        FloatBuffer b = BufferUtils.createFloatBuffer(data.length); b.put(data).flip();
        GL11C.glBindTexture(GL30C.GL_TEXTURE_2D_ARRAY, t); GL12C.glTexSubImage3D(GL30C.GL_TEXTURE_2D_ARRAY, 0, 0, 0, layer, w, h, 1, GL11C.GL_RGBA, GL11C.GL_FLOAT, b);
    }

    boolean running() { return !waves.isEmpty(); }

    /** Bricks for the dust lifted from {@code from} to {@code until}, engine time. */
    void room(MatterEngine e, double from, double until) {
        waves.removeIf(w -> { boolean over = from - w.born > w.law.end(); if (over) taken[w.layer] = false; return over; });
        for (Wave w : waves) {
            float cell = 2 * w.outer / SIDE;
            // the front's place at the step's ends
            for (int j = 0; j < SIDE; j += 2) for (int i = 0; i < SIDE; i += 2) {
                int k = (j * SIDE + i) * 4;
                if (w.map[k + 1] + w.map[k + 2] < SEEN) continue;
                float dx = (i + .5f) * cell - w.outer, dz = (j + .5f) * cell - w.outer; double r = Math.hypot(dx, dz), a = at(w.law, w.law.arrival(), r);
                if (a > until - w.born || a + at(w.law, w.law.duration(), r) < from - w.born) continue;
                e.roomAt(w.x + dx, w.map[k], w.z + dz, cell, w.map[k + 3] % 1000, w.map[k + 1] + w.map[k + 2]);
            }
        }
    }

    void use(MatterGl.Program q, double from, double until) {
        int n = 0;
        for (Wave w : waves) {
            place[4 * n] = w.x; place[4 * n + 1] = w.z; place[4 * n + 2] = w.outer; place[4 * n + 3] = w.layer;
            age[4 * n] = (float) (from - w.born); age[4 * n + 1] = (float) (until - w.born); n++;
        }
        for (Ground g : Ground.values()) { kinds[4 * g.ordinal()] = g.matter.r; kinds[4 * g.ordinal() + 1] = g.matter.b; kinds[4 * g.ordinal() + 2] = g == Ground.SNOW ? 1 : 0; kinds[4 * g.ordinal() + 3] = g == Ground.WATER ? 0 : 1; }
        GL20C.glUniform4fv(q.at("KIND"), kinds);
        GL20C.glUniform4fv(q.at("WAT"), place); GL20C.glUniform4fv(q.at("WAGE"), age); q.i("WAVES", n);
        GL13C.glActiveTexture(GL13C.GL_TEXTURE5); GL11C.glBindTexture(GL30C.GL_TEXTURE_2D_ARRAY, map);
        GL13C.glActiveTexture(GL13C.GL_TEXTURE6); GL11C.glBindTexture(GL30C.GL_TEXTURE_2D_ARRAY, course);
    }
}
