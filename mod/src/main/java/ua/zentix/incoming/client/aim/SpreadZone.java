package ua.zentix.incoming.client.aim;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import ua.zentix.incoming.client.render.FarDraw;

/**
 * Where the rounds of a salvo may land, painted on the world itself: the blocks inside the spread are tinted from above and on
 * their open sides, and one line runs along the edge, climbing walls and roofs with it. Drawn with the depth test, so what
 * stands in front hides it; after the world, so a shader pack leaves it alone. Only on loaded ground.
 */
final class SpreadZone {
    private static final int FILL = 0x58E23220, WALL = 0x44E23220, EDGE = 0xFFFF5A48, RIM = 0xFF000000;
    /** Tops of columns, remembered by place for a second: the zone follows the eye, the ground under it hardly changes. */
    private static final int SIDE = 512, FRESH = 20, UNKNOWN = Integer.MIN_VALUE;
    private static final int[] TOPS = new int[SIDE * SIDE];
    private static final long[] PLACE = new long[SIDE * SIDE], READ = new long[SIDE * SIDE];

    private SpreadZone() {}

    static {
        java.util.Arrays.fill(READ, Long.MIN_VALUE / 2);
    }

    /** The tint, on the card: on rough ground it is tens of thousands of quads, so it is made at most once a tick and only for a new place or ground. */
    private record Fill(ClientLevel level, int cx, int cz, double radius, long made, @Nullable VertexBuffer mesh) {
        void close() {
            if (mesh != null) mesh.close();
        }
    }

    /** How much nearer to the eye the tint stands ({@link Pen}). */
    private static final double FILL_LIFT = 0.0010;
    @Nullable
    private static Fill fill;

    static void close() {
        if (fill != null) fill.close();
        fill = null;
    }

    /** @param pixel width of the edge a block away */
    static void draw(ClientLevel level, RenderLevelStageEvent e, Vec3 centre, double radius, double pixel) {
        int cx = Mth.floor(centre.x), cz = Mth.floor(centre.z);
        long now = level.getGameTime();
        Fill f = fill;
        if (f == null || f.level != level || f.made != now && (f.cx != cx || f.cz != cz || f.radius != radius || Math.abs(now - f.made) > FRESH)) {
            close();
            f = fill = new Fill(level, cx, cz, radius, now, tint(level, cx, cz, radius, now));
        }
        Vec3 eye = FarDraw.eye(e);
        BufferBuilder out = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        edges(level, new Pen(out, eye), f.cx, f.cz, f.radius, pixel, now);
        MeshData line = out.build();
        FarDraw.begin(e, eye);
        FarDraw.blend(false);
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        if (f.mesh != null) {
            Matrix4f view = new Matrix4f(RenderSystem.getModelViewMatrix()).scale((float) (1 - FILL_LIFT))
                    .translate((float) (f.cx - eye.x), (float) -eye.y, (float) (f.cz - eye.z));
            f.mesh.bind();
            f.mesh.drawWithShader(view, RenderSystem.getProjectionMatrix(), GameRenderer.getPositionColorShader());
            VertexBuffer.unbind();
        }
        if (line != null) BufferUploader.drawWithShader(line);
        FarDraw.end();
    }

    /** Tops and open sides inside the circle, from its centre; null where nothing is loaded. */
    @Nullable
    private static VertexBuffer tint(ClientLevel level, int cx, int cz, double radius, long now) {
        BufferBuilder out = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Pen pen = new Pen(out, new Vec3(cx, 0, cz));
        double rr = radius * radius;
        int r = Mth.ceil(radius);
        for (int dz = -r; dz <= r; dz++) {
            int half = (int) Math.floor(Math.sqrt(Math.max(0, rr - dz * dz)));
            // one quad over a run of columns of one height: flat ground costs next to nothing
            for (int from = -half; from <= half; ) {
                int h = top(level, cx + from, cz + dz, now), to = from + 1;
                while (to <= half && top(level, cx + to, cz + dz, now) == h) to++;
                double x0 = cx + from, x1 = cx + to, z0 = cz + dz;
                if (h != UNKNOWN) {
                    pen.quad(FILL, x0, h, z0, x1, h, z0, x1, h, z0 + 1, x0, h, z0 + 1);
                    side(pen, h, top(level, cx + from - 1, cz + dz, now), x0, z0, x0, z0 + 1);
                    side(pen, h, top(level, cx + to, cz + dz, now), x1, z0, x1, z0 + 1);
                    walls(level, pen, h, cx + from, cx + to, cz + dz, -1, now);
                    walls(level, pen, h, cx + from, cx + to, cz + dz, 1, now);
                }
                from = to;
            }
        }
        MeshData mesh = out.build();
        if (mesh == null) return null;
        VertexBuffer buffer = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
        buffer.bind();
        buffer.upload(mesh);
        VertexBuffer.unbind();
        return buffer;
    }

    private static void edges(ClientLevel level, Pen pen, int cx, int cz, double radius, double pixel, long now) {
        double rr = radius * radius;
        int r = Mth.ceil(radius);
        Long2ObjectOpenHashMap<double[]> corners = new Long2ObjectOpenHashMap<>();
        for (int pass = 0; pass < 2; pass++) {
            pen.lift = pass == 0 ? 0.0018 : 0.0026;
            int colour = pass == 0 ? RIM : EDGE;
            corners.clear();
            for (int dz = -r; dz <= r; dz++) {
                int half = (int) Math.floor(Math.sqrt(Math.max(0, rr - dz * dz)));
                for (int dx = -half; dx <= half; dx++) {
                    boolean west = dx == -half, east = dx == half, north = !in(dx, dz - 1, rr), south = !in(dx, dz + 1, rr);
                    if (!west && !east && !north && !south) continue;
                    int h = top(level, cx + dx, cz + dz, now);
                    if (h == UNKNOWN) continue;
                    double x0 = cx + dx, z0 = cz + dz, w = Math.max(0.015, pen.distance(x0, h, z0) * pixel) * (pass == 0 ? 2.2 : 1);
                    if (west) edge(pen, corners, colour, w, h, x0, z0, x0, z0 + 1);
                    if (east) edge(pen, corners, colour, w, h, x0 + 1, z0, x0 + 1, z0 + 1);
                    if (north) edge(pen, corners, colour, w, h, x0, z0, x0 + 1, z0);
                    if (south) edge(pen, corners, colour, w, h, x0, z0 + 1, x0 + 1, z0 + 1);
                }
            }
            for (double[] c : corners.values()) if (c[3] > c[2]) pen.beam(colour, c[4], c[0], c[2], c[1], c[0], c[3], c[1]);
        }
    }

    private static boolean in(int dx, int dz, double rr) {
        return dx * dx + dz * dz <= rr;
    }

    /** Open sides of a run towards the next row, in runs of their own. */
    private static void walls(ClientLevel level, Pen pen, int h, int x0, int x1, int z, int to, long now) {
        double at = to < 0 ? z : z + 1;
        for (int from = x0; from < x1; ) {
            int other = top(level, from, z + to, now), end = from + 1;
            while (end < x1 && top(level, end, z + to, now) == other) end++;
            side(pen, h, other, from, at, end, at);
            from = end;
        }
    }

    private static void side(Pen pen, int h, int other, double x0, double z0, double x1, double z1) {
        if (other < h && other != UNKNOWN) pen.quad(WALL, x0, other, z0, x1, other, z1, x1, h, z1, x0, h, z0);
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

    /** First air over the column; {@link #UNKNOWN} where the client has no chunk. */
    private static int top(ClientLevel level, int x, int z, long now) {
        int i = (z & SIDE - 1) * SIDE + (x & SIDE - 1);
        long place = (long) x << 32 | z & 0xFFFFFFFFL;
        if (PLACE[i] != place || Math.abs(now - READ[i]) > FRESH) {
            LevelChunk chunk = level.getChunkSource().getChunk(x >> 4, z >> 4, false);
            PLACE[i] = place;
            READ[i] = now;
            TOPS[i] = chunk == null ? UNKNOWN : chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x & 15, z & 15) + 1;
        }
        return TOPS[i];
    }

    /** Puts quads a hair nearer to the eye along the ray: the same place on the screen, never fighting the blocks under them. */
    private static final class Pen {
        private final BufferBuilder out;
        private final Vec3 eye;
        double lift;

        Pen(BufferBuilder out, Vec3 eye) {
            this.out = out;
            this.eye = eye;
        }

        double distance(double x, double y, double z) {
            return Math.sqrt(eye.distanceToSqr(x, y, z));
        }

        void quad(int c, double x0, double y0, double z0, double x1, double y1, double z1, double x2, double y2, double z2, double x3, double y3, double z3) {
            put(c, x0, y0, z0);
            put(c, x1, y1, z1);
            put(c, x2, y2, z2);
            put(c, x3, y3, z3);
        }

        /** A line of the given width facing the eye, square at its ends. */
        void beam(int c, double w, double x0, double y0, double z0, double x1, double y1, double z1) {
            Vec3 a = new Vec3(x0, y0, z0), b = new Vec3(x1, y1, z1), along = b.subtract(a).normalize();
            Vec3 half = along.cross(a.add(b).scale(0.5).subtract(eye)).normalize().scale(w / 2), end = along.scale(w / 2);
            a = a.subtract(end);
            b = b.add(end);
            put(c, a.x - half.x, a.y - half.y, a.z - half.z);
            put(c, a.x + half.x, a.y + half.y, a.z + half.z);
            put(c, b.x + half.x, b.y + half.y, b.z + half.z);
            put(c, b.x - half.x, b.y - half.y, b.z - half.z);
        }

        private void put(int c, double x, double y, double z) {
            double k = 1 - lift;
            out.addVertex((float) ((x - eye.x) * k), (float) ((y - eye.y) * k), (float) ((z - eye.z) * k)).setColor(c);
        }
    }
}
