package ua.zentix.destruction.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.AddSectionGeometryEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import ua.zentix.base.api.Running;
import ua.zentix.destruction.DestructionMod;
import ua.zentix.destruction.game.FallPackets;
import ua.zentix.destruction.game.Materials;
import ua.zentix.destruction.run.Shown;
import ua.zentix.scene.Scene;
import ua.zentix.scene.light.WorldLight;
import ua.zentix.scene.view.ShaderPack;

/**
 * The falls a player sees. The server tells a tick of a fall at a time; between two of them the pieces go on by their own speed, never
 * further than told, so a server that is late shows a slower fall and not a jump.
 */
public final class FallsShown {
    /** Seconds a block takes from where its piece stopped to its cell; longest wait for the world to show it there. */
    private static final float SETTLES = .2f, WAITS = 1;
    private static final float TICK = .05f;
    /** A recording's past comes in portions this far apart at most, s. */
    private static final float PAUSES = .3f;

    private static final class One {
        final Shown shown;
        final Int2ObjectOpenHashMap<PieceMesh> meshes = new Int2ObjectOpenHashMap<>();
        final List<Settling> settling = new ArrayList<>();
        final Int2ObjectOpenHashMap<List<InTheWay>> solids = new Int2ObjectOpenHashMap<>();
        /** What the models of blocks that left were told of their places, by number; most: nothing. */
        final Int2ObjectOpenHashMap<ModelData> told = new Int2ObjectOpenHashMap<>();
        /** By block: with what it went, which is not seen to go before its place is seen empty. */
        Drawn.Together[] holds = new Drawn.Together[0];
        /** Blocks that have come to rest once. */
        final BitSet lay = new BitSet();
        /** By piece: all its blocks wait for. */
        final Int2ObjectOpenHashMap<Stands> stands = new Int2ObjectOpenHashMap<>();
        final Struck struck;
        /** Seconds since the last word of the past ({@link Shown#past}). */
        float quiet;
        float credit;

        One(int x, int y, int z) {
            shown = new Shown(x, y, z);
            struck = new Struck(new BlockPos(x, y, z));
        }
    }

    /** {@code of}: which of the piece's blocks tells where it stood. */
    private record Stands(Drawn.Together[] holds, int of) {
        static final Stands NOT = new Stands(new Drawn.Together[0], 0);

        static Stands of(One o, Shown.Part p) {
            ReferenceOpenHashSet<Drawn.Together> all = new ReferenceOpenHashSet<>();
            int of = 0;
            for (int i = 0; i < p.block.length; i++) {
                Drawn.Together t = p.block[i] < o.holds.length ? o.holds[p.block[i]] : null;
                if (t == null || t.share() >= 1) continue;
                all.add(t);
                of = i;
            }
            return all.isEmpty() ? NOT : new Stands(all.toArray(Drawn.Together[]::new), of);
        }
    }

    private static final class Settling {
        final Shown.Lies lies;
        final Quaternionf end;
        final PieceMesh mesh;
        float age, there;
        /** The section it lies in, since the world has it there. */
        @Nullable
        Drawn.Hold hold;

        Settling(Shown.Lies lies, PieceMesh mesh) {
            this.lies = lies;
            this.mesh = mesh;
            end = square(lies.turn());
        }
    }

    private final Int2ObjectOpenHashMap<One> all = new Int2ObjectOpenHashMap<>();
    private final RandomSource random = RandomSource.create();
    private final FirstDraws firsts = new FirstDraws();
    private final GameSections game = new GameSections();
    private final Drawn drawn = new Drawn(new Drawn.Sections() {
        private Drawn.Sections now() {
            return Drawn.sodium != null ? Drawn.sodium : game;
        }

        @Override
        public void about(long section) {
            now().about(section);
        }

        @Override
        public int asked(long section, int looks) {
            return now().asked(section, looks);
        }

        @Override
        public int shown(long section) {
            return now().shown(section);
        }
    });
    private long last;
    /** For the lab. */
    public int faces, pieces;
    public long drawNs;

    public boolean busy() {
        return !all.isEmpty();
    }

    // ---- what the server tells ----

    void began(Running.Shown<FallPackets.Whole> e) {
        BlockPos o = e.state().origin();
        One one = new One(o.getX(), o.getY(), o.getZ());
        all.put(e.id(), one);
        try {
            one.shown.read(e.state().told());
        } catch (IllegalStateException x) {
            broken(e.id(), x);
            return;
        }
        // blocks that went before this player came: the server's own word is in the world already, and rubble may lie in their cells
        one.shown.left.clear();
        one.credit = TICK;
        changes(Minecraft.getInstance().level, one);
    }

    void ended(Running.Shown<FallPackets.Whole> e) {
        over(all.remove(e.id()));
    }

    private void broken(int id, IllegalStateException e) {
        DestructionMod.LOG.warn("Destruction: a fall is not shown to its end: {}", e.getMessage());
        over(all.remove(id));
    }

    private static void over(@Nullable One o) {
        if (o == null) return;
        o.struck.give();
        o.solids.values().forEach(w -> w.forEach(Scene::remove));
    }

    /** @param news false: a recording run to another place, over a world that is there already ({@link Running#through}) */
    void told(FallPackets.Tick f, boolean news) {
        One o = all.get(f.id());
        if (o != null) told(f.id(), o, f.told(), news);
    }

    private void told(int id, One o, byte[] told, boolean news) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        go(o, o.credit);
        try {
            o.shown.read(told);
        } catch (IllegalStateException e) {
            broken(id, e);
            return;
        }
        o.credit = TICK;
        if (!news) {
            for (Shown.Lies l : o.shown.lies) lies(o.shown, l);
            o.shown.past();
            o.quiet = 0;
        } else holes(level, o.shown);
        changes(level, o);
    }

    /** The past is told to its end: what flies there is not in its wall as well. */
    private static void holes(ClientLevel level, Shown s) {
        s.holes.forEach((at, b) -> leaves(level, new BlockPos(at.x, at.y, at.z), s.state[b]));
        s.holes.clear();
    }

    /** A block goes out of the cell it stood in, if it is there. */
    private static boolean leaves(ClientLevel level, BlockPos p, int state) {
        BlockState there = level.getBlockState(p);
        return !there.isAir() && there.getBlock() == Block.stateById(state).getBlock() && level.setBlock(p, there.getFluidState().createLegacyBlock(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    /** What is drawn anew when the block of this cell goes: its section, and one beside it that shows a face there now. */
    private static void touches(ClientLevel level, BlockPos p, LongSet out) {
        out.add(SectionPos.asLong(p));
        int x = p.getX(), y = p.getY(), z = p.getZ();
        beside(level, x, y, z, x & 15, 1, 0, 0, out);
        beside(level, x, y, z, y & 15, 0, 1, 0, out);
        beside(level, x, y, z, z & 15, 0, 0, 1, out);
    }

    /** {@code in}: how far into its section the cell lies along the axis. */
    private static void beside(ClientLevel level, int x, int y, int z, int in, int dx, int dy, int dz, LongSet out) {
        if (in != 0 && in != 15) return;
        int to = in == 0 ? -1 : 1;
        BlockPos q = new BlockPos(x + dx * to, y + dy * to, z + dz * to);
        long s = SectionPos.asLong(q);
        if (!out.contains(s) && !level.getBlockState(q).isAir()) out.add(s);
    }

    /** The block looks from now on as it lies: a half, a turned log. */
    private static void lies(Shown s, Shown.Lies l) {
        s.state[l.block()] = Block.getId(Materials.lies(Block.stateById(s.state[l.block()]), l.turn(), l.block()));
    }

    /** Blocks go and bodies come in the same breath. */
    private void changes(ClientLevel level, One o) {
        Shown s = o.shown;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        // before the first of them goes: a model may ask for its neighbours
        for (int i = 0; i < s.left.size(); i++) {
            int b = s.left.getInt(i);
            p.set(s.liesX[b], s.liesY[b], s.liesZ[b]);
            BlockState there = level.getBlockState(p);
            ModelData data = there.getBlock() != Block.stateById(s.state[b]).getBlock() ? ModelData.EMPTY : data(level, p.immutable(), there);
            if (data == ModelData.EMPTY) o.told.remove(b);
            else o.told.put(b, data);
        }
        IntArrayList gone = new IntArrayList();
        for (int i = 0; i < s.left.size(); i++) {
            int b = s.left.getInt(i);
            if (leaves(level, p.set(s.liesX[b], s.liesY[b], s.liesZ[b]), s.state[b])) gone.add(b);
        }
        s.left.clear();
        if (!gone.isEmpty()) {
            LongOpenHashSet touched = new LongOpenHashSet();
            for (int i = 0; i < gone.size(); i++) {
                int b = gone.getInt(i);
                touches(level, p.set(s.liesX[b], s.liesY[b], s.liesZ[b]), touched);
            }
            Drawn.Together t = drawn.changed(touched);
            if (o.holds.length < s.count) o.holds = Arrays.copyOf(o.holds, Math.max(s.count, o.holds.length * 2));
            for (int i = 0; i < gone.size(); i++) o.holds[gone.getInt(i)] = t;
        }
        for (Shown.Lies l : s.lies) o.settling.add(new Settling(seen(o, l), mesh(o, new int[]{l.block()}, new int[1], new int[1], new int[1], 0, 0, 0)));
        for (Shown.Lies l : s.lies) lies(s, l);
        IntOpenHashSet laid = new IntOpenHashSet();
        for (Shown.Lies l : s.lies) laid.add(l.block());
        s.lies.clear();
        bits(level, s);
        o.struck.take(s);
        o.meshes.keySet().removeIf(id -> !s.parts.containsKey(id));
        o.stands.keySet().removeIf(id -> !s.parts.containsKey(id));
        // smoke goes round a piece from the frame its blocks are gone to the frame they stand again
        o.solids.int2ObjectEntrySet().removeIf(e -> {
            if (s.parts.containsKey(e.getIntKey())) return false;
            // broken up in the air, its pieces go on: nothing takes its place
            boolean lies = false;
            for (int b : e.getValue().getFirst().blocks()) lies |= laid.contains(b);
            e.getValue().forEach(lies ? Scene::remove : Scene::vanish);
            return true;
        });
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Vector3f at = new Vector3f();
        for (Shown.Part part : s.parts.values()) if (part.block.length >= InTheWay.LEAST && !o.solids.containsKey(part.id)) {
            int others = 0;
            for (One x : all.values()) for (var w : x.solids.values()) others += w.size();
            part.at(at);
            List<InTheWay> w = InTheWay.of(s, part, others, eye.distanceTo(new Vec3(s.x0 + at.x, s.y0 + at.y, s.z0 + at.z)));
            if (w.isEmpty()) continue;
            o.solids.put(part.id, w);
            w.forEach(Scene::add);
        }
    }

    /** A block that comes to rest while its piece has not caught up yet ({@link #place}) goes to its cell from where it was drawn. */
    private static Shown.Lies seen(One o, Shown.Lies l) {
        int b = l.block();
        float k = b < o.holds.length && o.holds[b] != null ? o.holds[b].share() : 1;
        // rubble that fell on did not stand in its first place
        if (o.lay.get(b)) k = 1;
        o.lay.set(b);
        if (k >= 1) return l;
        Shown s = o.shown;
        Vector3f from = new Vector3f(s.fromX[b] - s.x0 + .5f, s.fromY[b] - s.y0 + .5f, s.fromZ[b] - s.z0 + .5f).lerp(l.from(), k);
        return new Shown.Lies(b, l.x(), l.y(), l.z(), from, new Quaternionf().slerp(l.turn(), k));
    }

    /** What a block's model knows of its place. */
    private static ModelData data(ClientLevel level, BlockPos p, BlockState there) {
        try {
            return Minecraft.getInstance().getBlockRenderer().getBlockModel(there).getModelData(level, p, there, level.getModelData(p));
        } catch (RuntimeException e) {
            DestructionMod.LOG.warn("Destruction: {} falls without what its model knew of its place", there, e);
            return ModelData.EMPTY;
        }
    }

    /** Bits in the game's own particles; blows give dust and sound ({@link Struck}). */
    private void bits(ClientLevel level, Shown s) {
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        int left = 400;
        for (Shown.Bit b : s.bits) {
            double x = s.x0 + b.at().x, y = s.y0 + b.at().y, z = s.z0 + b.at().z, far = eye.distanceToSqr(x, y, z);
            int n = far < 32 * 32 ? 6 : far < 96 * 96 ? 3 : far < 200 * 200 ? 1 : 0;
            var bit = new BlockParticleOption(ParticleTypes.BLOCK, Block.stateById(s.state[b.block()]));
            for (int i = 0; i < n && left > 0; i++, left--)
                level.addParticle(bit, true, x + spread(.4), y + spread(.4), z + spread(.4), b.speed().x / 20 + spread(.1), b.speed().y / 20 + spread(.1), b.speed().z / 20 + spread(.1));
        }
        s.bits.clear();
    }

    private double spread(double by) {
        return (random.nextDouble() - random.nextDouble()) * by;
    }

    // ---- between ----

    private static void go(One o, float dt) {
        if (dt <= 0) return;
        o.shown.go(dt);
        o.credit -= dt;
    }

    void frame() {
        long now = Util.getNanos();
        float dt = Math.min(.1f, (now - last) / 1e9f);
        last = now;
        var mc = Minecraft.getInstance();
        if (all.isEmpty()) drawn.clear();
        if (all.isEmpty() || mc.level == null || mc.isPaused()) return;
        drawn.go(dt);
        for (One o : all.values()) {
            o.quiet += dt;
            if (o.quiet > PAUSES && !o.shown.holes.isEmpty()) holes(mc.level, o.shown);
            go(o, Math.min(dt, o.credit));
            for (int i = o.settling.size() - 1; i >= 0; i--) {
                Settling s = o.settling.get(i);
                s.age += dt;
                // the world shows a block some frames after it has it: till then the body stays
                BlockPos at = new BlockPos(s.lies.x(), s.lies.y(), s.lies.z());
                if (!mc.level.getBlockState(at).isAir()) {
                    s.there += dt;
                    if (s.hold == null) s.hold = drawn.changed(SectionPos.asLong(at));
                }
                if (s.age > SETTLES && s.there > SETTLES && !s.hold.stands() || s.age > WAITS) o.settling.remove(i);
            }
        }
    }

    // ---- the picture ----

    void builds(AddSectionGeometryEvent e) {
        game.builds(e);
    }

    /**
     * Where a piece is drawn. Its blocks are gone from the world, but the wall they stood in is on the screen until its sections are built anew: till then the piece stands
     * there too, whole, and then goes where the fall has it. {@code at} from the event's origin; returns the way it has come, 0 to 1.
     */
    private static float place(One o, Shown.Part p, Vector3f at, Quaternionf turn) {
        p.at(at);
        p.turn(turn);
        Stands w = o.stands.computeIfAbsent(p.id, id -> Stands.of(o, p));
        float k = 1;
        for (Drawn.Together t : w.holds) k = Math.min(k, t.share());
        if (k >= 1) return 1;
        int of = w.of;
        Shown s = o.shown;
        int b = p.block[of];
        Vector3f stood = new Vector3f(s.liesX[b] - s.x0 + .5f - p.lx[of] + p.cx, s.liesY[b] - s.y0 + .5f - p.ly[of] + p.cy, s.liesZ[b] - s.z0 + .5f - p.lz[of] + p.cz);
        at.set(stood.lerp(at, k));
        turn.set(new Quaternionf().slerp(turn, k));
        return k;
    }

    private static PieceMesh mesh(One o, int[] block, int[] lx, int[] ly, int[] lz, float cx, float cy, float cz) {
        Shown s = o.shown;
        BlockState[] states = new BlockState[block.length];
        ModelData[] data = new ModelData[block.length];
        BlockPos[] stood = new BlockPos[block.length];
        for (int i = 0; i < block.length; i++) {
            states[i] = Block.stateById(s.state[block[i]]);
            data[i] = o.told.getOrDefault(block[i], ModelData.EMPTY);
            stood[i] = new BlockPos(s.fromX[block[i]], s.fromY[block[i]], s.fromZ[block[i]]);
        }
        try {
            return new PieceMesh(states, data, stood, lx, ly, lz, cx, cy, cz);
        } catch (RuntimeException e) {
            DestructionMod.LOG.warn("Destruction: a piece is not drawn", e);
            java.util.Arrays.fill(states, Blocks.AIR.defaultBlockState());
            return new PieceMesh(states, data, stood, lx, ly, lz, cx, cy, cz);
        }
    }

    private static boolean sees(Frustum view, double x, double y, double z, float r) {
        return view.isVisible(new AABB(x - r, y - r, z - r, x + r, y + r, z + r));
    }

    private record Wanted(One of, Shown.Part part) {}

    /**
     * Faces of the pieces that come into sight. A house that lets go needs thousands in one frame, for its blocks are gone in that frame: the
     * game's other threads help, and this one takes part, so it never waits for a thread that is busy with something else.
     */
    private void meshes(Frustum view) {
        List<Wanted> wanted = new ArrayList<>();
        Vector3f at = new Vector3f();
        Quaternionf turn = new Quaternionf();
        int blocks = 0;
        for (One o : all.values()) for (Shown.Part p : o.shown.parts.values()) {
            if (o.meshes.containsKey(p.id)) continue;
            place(o, p, at, turn);
            if (!sees(view, o.shown.x0 + at.x, o.shown.y0 + at.y, o.shown.z0 + at.z, p.radius + 1)) continue;
            wanted.add(new Wanted(o, p));
            blocks += p.block.length;
        }
        if (wanted.isEmpty()) return;
        wanted.sort((a, b) -> b.part.block.length - a.part.block.length);
        PieceMesh[] made = new PieceMesh[wanted.size()];
        AtomicInteger next = new AtomicInteger();
        CountDownLatch left = new CountDownLatch(made.length);
        Runnable work = () -> {
            for (int i; (i = next.getAndIncrement()) < made.length; ) {
                Shown.Part p = wanted.get(i).part;
                try {
                    made[i] = mesh(wanted.get(i).of, p.block, p.lx, p.ly, p.lz, p.cx, p.cy, p.cz);
                } finally {
                    left.countDown();
                }
            }
        };
        for (int i = Math.min(3, Math.min(made.length - 1, blocks / 200)); i > 0; i--) Util.backgroundExecutor().execute(work);
        work.run();
        try {
            left.await();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
        for (int i = 0; i < made.length; i++) wanted.get(i).of.meshes.put(wanted.get(i).part.id, made[i]);
    }

    void draw(Vec3 eye, Frustum view) {
        faces = pieces = 0;
        FirstDraws.code();
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        RenderType first = firsts.next(buffers, null);
        if (first != null) buffers.endBatch(first);
        else if (Minecraft.getInstance().level != null && !firsts.cracks(Minecraft.getInstance().level)) firsts.bits(Minecraft.getInstance().level, eye);
        PieceMesh play = firsts.play(false);
        if (play != null) for (PieceMesh.Layer l : play.layers) {
            put(buffers, null, l, unseen(play));
            buffers.endBatch(l.type());
        }
        // a shader pack's shadow map comes before the frame's own sections
        if (!ShaderPack.shadows()) {
            drawn.look();
            game.frame(!drawn.busy());
        }
        if (all.isEmpty()) return;
        long t = System.nanoTime();
        for (RenderType type : draw(buffers, null, eye, view)) buffers.endBatch(type);
        drawNs = System.nanoTime() - t;
    }

    /** The same bodies into the shadow map of a shader pack. */
    void shadows(MultiBufferSource buffers, PoseStack.Pose sun, Frustum view, Vec3 eye) {
        firsts.next(buffers, sun);
        PieceMesh play = firsts.play(true);
        if (play != null) for (PieceMesh.Layer l : play.layers) put(buffers, sun, l, unseen(play));
        if (!all.isEmpty()) draw(buffers, sun, eye, view);
    }

    private static final List<RenderType> LAYERS = List.of(RenderType.solid(), RenderType.cutoutMipped(), RenderType.cutout());

    private record Placed(PieceMesh mesh, Matrix3f turn, float x, float y, float z) {}

    /** {@code sun}: null for the player's own view, whose turn is the game's; the kinds of drawing used. */
    private java.util.Set<RenderType> draw(MultiBufferSource buffers, @Nullable PoseStack.Pose sun, Vec3 eye, Frustum view) {
        var mc = Minecraft.getInstance();
        List<Placed> placed = new ArrayList<>();
        Quaternionf q = new Quaternionf();
        Vector3f at = new Vector3f();
        int now = mc.levelRenderer.getTicks();
        // the order a chunk is drawn in: char and moss lie on the solid face under them
        java.util.Set<RenderType> used = new java.util.LinkedHashSet<>(LAYERS);
        meshes(view);
        for (One o : all.values()) {
            Shown s = o.shown;
            for (Shown.Part p : s.parts.values()) {
                float gone = place(o, p, at, q);
                double x = s.x0 + at.x, y = s.y0 + at.y, z = s.z0 + at.z;
                if (!sees(view, x, y, z, p.radius + 1)) continue;
                PieceMesh m = o.meshes.get(p.id);
                if (m.lit < 0 || now - m.lit > 3) {
                    m.lit = now + (p.id & 1);
                    Vector3f c = new Vector3f();
                    for (int k = 0; k < p.block.length; k++) {
                        p.centre(k, c);
                        m.light[k] = light(mc.level, s.x0 + c.x, s.y0 + c.y, s.z0 + c.z);
                    }
                }
                // the wall it stood in is drawn under it as well: a hair nearer to the eye, it alone is seen
                float near = gone == 0 && sun == null ? .999f : 1;
                placed.add(new Placed(m, new Matrix3f().set(q).scale(near), (float) (x - eye.x) * near, (float) (y - eye.y) * near, (float) (z - eye.z) * near));
                if (sun == null) pieces++;
            }
            for (Settling l : o.settling) {
                float k = Math.min(1, l.age / SETTLES);
                k = k * k * (3 - 2 * k);
                Vector3f from = l.lies.from();
                double x = from.x + (l.lies.x() - s.x0 + .5f - from.x) * k + s.x0, y = from.y + (l.lies.y() - s.y0 + .5f - from.y) * k + s.y0, z = from.z + (l.lies.z() - s.z0 + .5f - from.z) * k + s.z0;
                if (!view.isVisible(new AABB(x - 1, y - 1, z - 1, x + 1, y + 1, z + 1))) continue;
                if (l.mesh.lit < 0) {
                    l.mesh.lit = now;
                    l.mesh.light[0] = light(mc.level, x, y, z);
                }
                placed.add(new Placed(l.mesh, new Matrix3f().set(q.set(l.lies.turn()).slerp(l.end, k)), (float) (x - eye.x), (float) (y - eye.y), (float) (z - eye.z)));
            }
        }
        for (Placed p : placed) for (PieceMesh.Layer l : p.mesh.layers) used.add(l.type());
        // one kind of drawing after another: every change from one to the next is a draw call of its own
        for (RenderType type : used) for (Placed p : placed) for (PieceMesh.Layer l : p.mesh.layers) if (l.type() == type) {
            int shown = put(buffers, sun, l, p);
            if (sun == null) faces += shown;
        }
        return used;
    }

    /** Light of the place; inside a block that stands, of the one above it. */
    private static int light(ClientLevel level, double x, double y, double z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, y, z);
        for (int up = 0; up < 3 && level.getBlockState(p).isSolidRender(level, p); up++) p.move(0, 1, 0);
        return WorldLight.at(level, p);
    }

    /** Turned some way before the eye, a thousandth of a millimetre big. */
    private Placed unseen(PieceMesh m) {
        Vector3f to = Minecraft.getInstance().gameRenderer.getMainCamera().getLookVector();
        return new Placed(m, new Matrix3f().rotateXYZ(random.nextFloat() * 6, random.nextFloat() * 6, 0).scale(1e-6f), to.x * 4, to.y * 4, to.z * 4);
    }

    private static int put(MultiBufferSource buffers, @Nullable PoseStack.Pose sun, PieceMesh.Layer l, Placed at) {
        // ice lets the light through
        if (sun != null && l.type() == RenderType.translucentMovingBlock()) return 0;
        PieceMesh m = at.mesh;
        Matrix3f t = at.turn;
        float x = at.x, y = at.y, z = at.z;
        // the way to the sun
        float sx = 0, sy = 0, sz = 0;
        if (sun != null) {
            Matrix4f to = sun.pose();
            sx = to.m02();
            sy = to.m12();
            sz = to.m22();
        }
        VertexConsumer out = buffers.getBuffer(l.type());
        int shown = 0;
        float[] c = l.corners(), n = l.normals();
        for (int f = 0; f < l.block().length; f++) {
            float ax = n[f * 3], ay = n[f * 3 + 1], az = n[f * 3 + 2];
            float nx = t.m00 * ax + t.m10 * ay + t.m20 * az, ny = t.m01 * ax + t.m11 * ay + t.m21 * az, nz = t.m02 * ax + t.m12 * ay + t.m22 * az;
            int o = f * PieceMesh.Layer.FACE;
            // faces turned away are half of all: they are not sent
            float mx = c[o] + c[o + 16], my = c[o + 1] + c[o + 17], mz = c[o + 2] + c[o + 18];
            float wx = (t.m00 * mx + t.m10 * my + t.m20 * mz) / 2 + x, wy = (t.m01 * mx + t.m11 * my + t.m21 * mz) / 2 + y, wz = (t.m02 * mx + t.m12 * my + t.m22 * mz) / 2 + z;
            if (l.type() == RenderType.solid() && (sun == null ? nx * wx + ny * wy + nz * wz > 0 : nx * sx + ny * sy + nz * sz < 0)) continue;
            // the game's shades of a block's sides, for any turn
            float shade = l.shade()[f] ? nx * nx * .6f + nz * nz * .8f + ny * ny * (ny > 0 ? 1 : .5f) : 1;
            int light = l.glows()[f] ? LightTexture.FULL_BRIGHT : m.light[l.block()[f]];
            for (int k = 0; k < 4; k++, o += PieceMesh.Layer.CORNER) {
                float px = c[o], py = c[o + 1], pz = c[o + 2];
                float qx = t.m00 * px + t.m10 * py + t.m20 * pz + x, qy = t.m01 * px + t.m11 * py + t.m21 * pz + y, qz = t.m02 * px + t.m12 * py + t.m22 * pz + z;
                (sun == null ? out.addVertex(qx, qy, qz) : out.addVertex(sun, qx, qy, qz))
                        .setColor(c[o + 5] * shade, c[o + 6] * shade, c[o + 7] * shade, 1).setUv(c[o + 3], c[o + 4]).setLight(light).setNormal(nx, ny, nz);
            }
            shown++;
        }
        return shown;
    }

    /** The nearest turn in which a cube fits the grid. */
    private static Quaternionf square(Quaternionf q) {
        Vector3f x = q.transform(new Vector3f(1, 0, 0)), y = q.transform(new Vector3f(0, 1, 0));
        float ax = Math.abs(x.x), ay = Math.abs(x.y), az = Math.abs(x.z);
        if (ax >= ay && ax >= az) {
            x.set(Math.signum(x.x), 0, 0);
            y.x = 0;
        } else if (ay >= az) {
            x.set(0, Math.signum(x.y), 0);
            y.y = 0;
        } else {
            x.set(0, 0, Math.signum(x.z));
            y.z = 0;
        }
        ax = Math.abs(y.x);
        ay = Math.abs(y.y);
        az = Math.abs(y.z);
        if (ax >= ay && ax >= az) y.set(Math.signum(y.x), 0, 0);
        else if (ay >= az) y.set(0, Math.signum(y.y), 0);
        else y.set(0, 0, Math.signum(y.z));
        return new Quaternionf().setFromNormalized(new Matrix3f(x, y, new Vector3f(x).cross(y)));
    }
}
