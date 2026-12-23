package ua.zentix.together.scene;

import com.mojang.blaze3d.vertex.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.core.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.*;
import org.joml.Math;
import ua.zentix.collapseprobe.Sim;
import ua.zentix.together.Site;

/** Falling pieces: destruction's own drawing (as in its probe), but of the blocks as they looked in the world. All in one buffer. */
public final class Pieces {
    private final Site site; public double worstMs; public int most;
    public Pieces(Site site) { this.site = site; }

    /** five floats a corner: place from the block's middle, texture; {@code side}: hidden by a neighbour there, null: never */
    private record Face(float[] v, Vector3f normal, Direction side) {}
    private static final Map<BlockState, List<Face>> FACES = new HashMap<>();
    private static List<Face> faces(BlockState s) {
        return FACES.computeIfAbsent(s, k -> {
            List<Face> out = new ArrayList<>(); var model = Minecraft.getInstance().getBlockRenderer().getBlockModel(k);
            for (int d = -1; d < 6; d++) for (var q : model.getQuads(k, d < 0 ? null : Direction.from3DDataValue(d), RandomSource.create(1), ModelData.EMPTY, null)) {
                int[] v = q.getVertices(); int n = v.length / 4; float[] o = new float[20];
                for (int i = 0; i < 4; i++) { for (int c = 0; c < 3; c++) o[i * 5 + c] = Float.intBitsToFloat(v[i * n + c]) - .5f; o[i * 5 + 3] = Float.intBitsToFloat(v[i * n + 4]); o[i * 5 + 4] = Float.intBitsToFloat(v[i * n + 5]); }
                out.add(new Face(o, q.getDirection().step(), d < 0 ? null : Direction.from3DDataValue(d)));
            }
            return out;
        });
    }
    private record Mesh(int[] block, Face[] face) {}
    private static long key(int x, int y, int z) { return (x + 4096L) << 40 | (y + 4096L) << 20 | (z + 4096L); }
    private Mesh mesh(Sim.Body b) {
        if (b.mesh != null) return (Mesh) b.mesh; Map<Long, BlockState> c = new HashMap<>(); int n = b.v.length; int[] l = new int[n * 3];
        for (int k = 0; k < n; k++) { for (int a = 0; a < 3; a++) l[k * 3 + a] = Math.round(b.o[k * 3 + a] - b.o[a]); c.put(key(l[k * 3], l[k * 3 + 1], l[k * 3 + 2]), site.wreck.states[b.v[k]]); }
        List<Integer> at = new ArrayList<>(); List<Face> fs = new ArrayList<>();
        for (int k = 0; k < n; k++) for (Face f : faces(site.wreck.states[b.v[k]])) {
            if (f.side != null) { BlockState o = c.get(key(l[k * 3] + f.side.getStepX(), l[k * 3 + 1] + f.side.getStepY(), l[k * 3 + 2] + f.side.getStepZ())); if (o != null && o.canOcclude() && o.isSolidRender(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) continue; }
            at.add(k); fs.add(f);
        }
        Mesh m = new Mesh(at.stream().mapToInt(i -> i).toArray(), fs.toArray(new Face[0])); b.mesh = m; return m;
    }
    private static int light(double x, double y, double z) {
        BlockPos p = BlockPos.containing(x, y, z); var l = Minecraft.getInstance().level; int a = l.getBrightness(LightLayer.SKY, p), b = l.getBrightness(LightLayer.BLOCK, p);
        if (a < 15) a = java.lang.Math.max(a, l.getBrightness(LightLayer.SKY, p.above()) - 1); return LightTexture.pack(b, a);
    }
    private static void quad(BufferBuilder bb, Face f, Quaternionf q, Vector3f at, Vec3 low, Vec3 cam) {
        Vector3f n = q.transform(new Vector3f(f.normal)), p = new Vector3f(); float s = n.x * n.x * .6f + n.z * n.z * .8f + n.y * n.y * (n.y > 0 ? 1 : .5f); double x = low.x + at.x, y = low.y + at.y, z = low.z + at.z;
        int li = light(x + n.x * .8, y + n.y * .8, z + n.z * .8); float[] v = f.v;
        for (int i = 0; i < 4; i++) { q.transform(p.set(v[i * 5], v[i * 5 + 1], v[i * 5 + 2])); bb.addVertex((float) (x - cam.x) + p.x, (float) (y - cam.y) + p.y, (float) (z - cam.z) + p.z).setColor(s, s, s, 1).setUv(v[i * 5 + 3], v[i * 5 + 4]).setLight(li).setNormal(n.x, n.y, n.z); }
    }
    @SubscribeEvent public void render(RenderLevelStageEvent e) {
        var sim = site.wreck.sim; if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || sim.bodies.isEmpty() && sim.settling.isEmpty()) return;
        long t = System.nanoTime(); Vec3 cam = e.getCamera().getPosition(), low = Vec3.atLowerCornerOf(site.wreck.low); int n = 0;
        var bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
        for (var b : sim.bodies) { Mesh m = mesh(b); Vector3f p = null; int last = -1; for (int i = 0; i < m.block.length; i++) { if (m.block[i] != last) p = b.at(last = m.block[i]); quad(bb, m.face[i], b.rot, p, low, cam); n++; } }
        for (var s : sim.settling) {
            float k = java.lang.Math.min(1, (sim.time - s.t) / .2f); k = k * k * (3 - 2 * k); Vector3f p = new Vector3f(s.from).lerp(new Vector3f(sim.px[s.v] + .5f, sim.py[s.v] + .5f, sim.pz[s.v] + .5f), k); Quaternionf q = new Quaternionf(s.q).slerp(nearest(s.q), k);
            for (Face f : faces(site.wreck.states[s.v])) { quad(bb, f, q, p, low, cam); n++; }
        }
        var md = bb.build(); most = java.lang.Math.max(most, n); worstMs = java.lang.Math.max(worstMs, (System.nanoTime() - t) / 1e6); if (md != null) RenderType.cutoutMipped().draw(md);
    }
    /** the closest of the 24 cube orientations */
    private static Quaternionf nearest(Quaternionf q) {
        Vector3f x = snap(q.transform(new Vector3f(1, 0, 0)), null), y = snap(q.transform(new Vector3f(0, 1, 0)), x), z = new Vector3f(x).cross(y); return new Quaternionf().setFromNormalized(new Matrix3f(x, y, z));
    }
    private static Vector3f snap(Vector3f v, Vector3f not) {
        float a = Math.abs(v.x), b = Math.abs(v.y), c = Math.abs(v.z); if (not != null) { if (not.x != 0) a = -1; if (not.y != 0) b = -1; if (not.z != 0) c = -1; }
        return a >= b && a >= c ? new Vector3f(Math.signum(v.x), 0, 0) : b >= c ? new Vector3f(0, Math.signum(v.y), 0) : new Vector3f(0, 0, Math.signum(v.z));
    }
}
