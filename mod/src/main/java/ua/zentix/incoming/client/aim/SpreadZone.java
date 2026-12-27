package ua.zentix.incoming.client.aim;

import com.mojang.blaze3d.vertex.VertexConsumer;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Where the rounds of a salvo may land, painted on the world itself: the blocks inside the spread are tinted from above and on
 * their open sides, and one line runs along the edge, climbing walls and roofs with it. Drawn with the depth test, so what
 * stands in front hides it.
 */
final class SpreadZone {
    private static final int FILL = 0x58E23220, WALL = 0x44E23220, EDGE = 0xFFFF5A48, RIM = 0xFF000000;

    private SpreadZone() {}

    static void draw(ClientLevel level, Matrix4f pose, VertexConsumer out, Vec3 cam, Vec3 centre, double radius, double pixel) {
        int cx = Mth.floor(centre.x), cz = Mth.floor(centre.z), r = Mth.ceil(radius) + 1, n = 2 * r + 1;
        int[] top = new int[n * n];
        for (int z = 0; z < n; z++) {
            for (int x = 0; x < n; x++) top[z * n + x] = height(level, cx - r + x, cz - r + z);
        }
        Pen pen = new Pen(pose, out, cam);
        Long2ObjectOpenHashMap<double[]> corners = new Long2ObjectOpenHashMap<>();
        double rr = radius * radius;
        for (int z = 1; z < n - 1; z++) {
            for (int x = 1; x < n - 1; x++) {
                if (!in(x - r, z - r, rr)) continue;
                double x0 = cx - r + x, z0 = cz - r + z, h = top[z * n + x];
                pen.lift = 0.0010;
                pen.quad(FILL, x0, h, z0, x0 + 1, h, z0, x0 + 1, h, z0 + 1, x0, h, z0 + 1);
                side(pen, h, top[z * n + x - 1], x0, z0, x0, z0 + 1);
                side(pen, h, top[z * n + x + 1], x0 + 1, z0, x0 + 1, z0 + 1);
                side(pen, h, top[(z - 1) * n + x], x0, z0, x0 + 1, z0);
                side(pen, h, top[(z + 1) * n + x], x0, z0 + 1, x0 + 1, z0 + 1);
            }
        }
        for (int pass = 0; pass < 2; pass++) {
            pen.lift = pass == 0 ? 0.0018 : 0.0026;
            int colour = pass == 0 ? RIM : EDGE;
            corners.clear();
            for (int z = 1; z < n - 1; z++) {
                for (int x = 1; x < n - 1; x++) {
                    if (!in(x - r, z - r, rr)) continue;
                    double x0 = cx - r + x, z0 = cz - r + z, h = top[z * n + x];
                    double w = Math.max(0.06, cam.distanceTo(new Vec3(x0, h, z0)) * pixel) * (pass == 0 ? 2.2 : 1);
                    if (!in(x - r - 1, z - r, rr)) edge(pen, corners, colour, w, h, x0, z0, x0, z0 + 1);
                    if (!in(x - r + 1, z - r, rr)) edge(pen, corners, colour, w, h, x0 + 1, z0, x0 + 1, z0 + 1);
                    if (!in(x - r, z - r - 1, rr)) edge(pen, corners, colour, w, h, x0, z0, x0 + 1, z0);
                    if (!in(x - r, z - r + 1, rr)) edge(pen, corners, colour, w, h, x0, z0 + 1, x0 + 1, z0 + 1);
                }
            }
            for (double[] c : corners.values()) {
                if (c[3] > c[2]) pen.beam(colour, c[4], c[0], c[2], c[1], c[0], c[3], c[1]);
            }
        }
    }

    private static boolean in(int dx, int dz, double rr) {
        return dx * dx + dz * dz <= rr;
    }

    private static void side(Pen pen, double h, double other, double x0, double z0, double x1, double z1) {
        if (other < h) pen.quad(WALL, x0, other, z0, x1, other, z1, x1, h, z1, x0, h, z0);
    }

    private static void edge(Pen pen, Long2ObjectOpenHashMap<double[]> corners, int colour, double w, double h, double x0, double z0, double x1, double z1) {
        pen.beam(colour, w, x0, h, z0, x1, h, z1);
        for (int i = 0; i < 2; i++) {
            double x = i == 0 ? x0 : x1, z = i == 0 ? z0 : z1;
            double[] c = corners.computeIfAbsent(((long) (int) x << 32) ^ ((int) z & 0xFFFFFFFFL), k -> new double[] {x, z, h, h, w});
            c[2] = Math.min(c[2], h);
            c[3] = Math.max(c[3], h);
        }
    }

    private static int height(ClientLevel level, int x, int z) {
        LevelChunk chunk = level.getChunkSource().getChunk(x >> 4, z >> 4, false);
        return chunk == null ? level.getMinBuildHeight() : chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x & 15, z & 15) + 1;
    }

    /** Puts quads a hair nearer to the eye along the ray: the same place on the screen, never fighting the blocks under them. */
    private static final class Pen {
        private final Matrix4f pose;
        private final VertexConsumer out;
        private final Vec3 cam;
        double lift;

        Pen(Matrix4f pose, VertexConsumer out, Vec3 cam) {
            this.pose = pose;
            this.out = out;
            this.cam = cam;
        }

        void quad(int c, double... p) {
            for (int i = 0; i < 12; i += 3) put(c, p[i], p[i + 1], p[i + 2]);
        }

        /** A line of the given width facing the eye, square at its ends. */
        void beam(int c, double w, double x0, double y0, double z0, double x1, double y1, double z1) {
            Vec3 a = new Vec3(x0, y0, z0), b = new Vec3(x1, y1, z1), along = b.subtract(a).normalize();
            Vec3 half = along.cross(a.add(b).scale(0.5).subtract(cam)).normalize().scale(w / 2), end = along.scale(w / 2);
            a = a.subtract(end);
            b = b.add(end);
            put(c, a.x - half.x, a.y - half.y, a.z - half.z);
            put(c, a.x + half.x, a.y + half.y, a.z + half.z);
            put(c, b.x + half.x, b.y + half.y, b.z + half.z);
            put(c, b.x - half.x, b.y - half.y, b.z - half.z);
        }

        private void put(int c, double x, double y, double z) {
            double k = 1 - lift;
            out.addVertex(pose, (float) ((x - cam.x) * k), (float) ((y - cam.y) * k), (float) ((z - cam.z) * k)).setColor(c);
        }
    }
}
