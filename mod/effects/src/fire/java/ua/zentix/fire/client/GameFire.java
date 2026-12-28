package ua.zentix.fire.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import it.unimi.dsi.fastutil.longs.Long2IntLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import ua.zentix.fire.inside.Seen;
import ua.zentix.scene.view.FxViews;

/**
 * The game's own picture of fire on the open sides of burning blocks, where the card cannot let flames flow ({@link Flames#able}): a fire that burns and hurts
 * is never unseen. All of it near an eye, thinner with distance ({@link Sparse}) out to its far edge; a mesh for each chunk, looked at anew by turns, a little in every frame.
 */
final class GameFire {
    /** Burning blocks shown at most, about, for the card's sake: a chunk follows at its next turn. And how far from an eye, m. */
    private static final int MOST = 4000, FAR = 256;
    /** What a frame gives to looking and building: a part of it, and at least so much, ns. */
    private static final int SHARE = 16;
    private static final long LEAST = 500_000, LONGEST = 250_000_000;
    /** How often a chunk is looked at while there is time enough, ns; how old one counts that was never looked at. */
    private static final long LOOK = 500_000_000, NEVER = 60_000_000_000L;
    /** How far the player may go from where the meshes are counted from before they are made anew, m: a float still tells a millimetre there. */
    private static final int ASTRAY = 8192;
    /** Blocks or places done between two looks at the clock. */
    private static final int AT_ONCE = 16;

    /** A place of fire: a bit for each side it hangs on, by {@link Direction}, {@link #FLOOR} where it stands on the block below; above them how high it burns, 1 to 3. */
    private static final int FLOOR = 1 << 6, HIGH = 8;

    /** The fire of one chunk. */
    private static final class Patch {
        final int x, z;
        /** Burning blocks by their distance ({@link Sparse#ring}), when last looked at; until then all in the ring of its nearest corner. */
        int[] burn = new int[Sparse.RINGS];
        Long2IntLinkedOpenHashMap shown = new Long2IntLinkedOpenHashMap();
        @Nullable VertexBuffer mesh;
        AABB box = new AABB(0, 0, 0, 0, 0, 0);
        long looked;

        Patch(long chunk, long now) {
            x = ChunkPos.getX(chunk) << 4;
            z = ChunkPos.getZ(chunk) << 4;
            looked = now - NEVER;
        }

        double distance(List<Vec3> eyes) {
            double least = Double.MAX_VALUE;
            for (Vec3 eye : eyes) least = Math.min(least, Math.hypot(Math.max(Math.abs(eye.x - x - 8) - 8, 0), Math.max(Math.abs(eye.z - z - 8) - 8, 0)));
            return least;
        }

        void free() {
            if (mesh != null) mesh.close();
            mesh = null;
        }
    }

    /** The look at one chunk that is under way: its blocks, then the mesh if they are not what is shown. */
    private static final class Look {
        final Patch of;
        final long[] at;
        final int[] flames;
        final Long2IntLinkedOpenHashMap places = new Long2IntLinkedOpenHashMap();
        int next;
        @Nullable ObjectIterator<Long2IntMap.Entry> left;
        @Nullable BufferBuilder to;
        double low = Double.MAX_VALUE, high = -Double.MAX_VALUE;

        Look(Patch of, long[] at, int[] flames) {
            this.of = of;
            this.at = at;
            this.flames = flames;
        }
    }

    private final Long2ObjectOpenHashMap<Patch> patches = new Long2ObjectOpenHashMap<>();
    private final Set<ResourceLocation> pictures = new HashSet<>();
    private final Map<Integer, List<BakedQuad>> looks = new HashMap<>();
    private @Nullable Look look;
    private @Nullable ByteBufferBuilder bytes;
    /** Square of the distance within which every flame is shown ({@link Sparse#all}). */
    private double all2;
    private long last;
    /** The corners of all meshes are counted from here. */
    private BlockPos origin = BlockPos.ZERO;
    /** The game's model of fire the meshes are made of. */
    private @Nullable Object model;

    /** @param eyes all who look: the player and the camera feeds */
    void draw(ClientLevel level, RenderLevelStageEvent e, FxViews.Surface view, Vec3 eye, List<Vec3> eyes) {
        // once a frame, not once more for every feed; by the frames and not by the world's ticks, which stand in a paused game
        if (!FxViews.secondary()) work(level, eye, eyes);
        if (patches.isEmpty()) return;
        // a renderer that moves only the textures in use (Sodium) knows by this that they are: else the fire stood still
        var atlas = Minecraft.getInstance().getModelManager().getAtlas(InventoryMenu.BLOCK_ATLAS);
        for (ResourceLocation name : pictures) atlas.getSprite(name);
        view.bind();
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(true);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.setShaderTexture(0, InventoryMenu.BLOCK_ATLAS);
        ShaderInstance shader = GameRenderer.getPositionTexColorShader();
        if (shader != null) {
            // one shader and one place for all meshes: under a shader pack its other matrices follow from these
            Matrix4f to = new Matrix4f(e.getModelViewMatrix()).translate((float) (origin.getX() - eye.x), (float) -eye.y, (float) (origin.getZ() - eye.z));
            shader.setDefaultUniforms(VertexFormat.Mode.QUADS, to, e.getProjectionMatrix(), Minecraft.getInstance().getWindow());
            shader.apply();
            for (Patch p : patches.values()) {
                if (p.mesh == null || !e.getFrustum().isVisible(p.box)) continue;
                p.mesh.bind();
                p.mesh.draw();
            }
            shader.clear();
            VertexBuffer.unbind();
        }
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
    }

    private void work(ClientLevel level, Vec3 eye, List<Vec3> eyes) {
        long now = System.nanoTime(), until = now + Math.max(LEAST, Math.min(now - last, LONGEST) / SHARE);
        last = now;
        // other models: the resources were loaded anew, and the pictures may lie elsewhere
        Object fire = Minecraft.getInstance().getBlockRenderer().getBlockModel(Blocks.FIRE.defaultBlockState());
        if (fire != model || Math.hypot(eye.x - origin.getX(), eye.z - origin.getZ()) > ASTRAY) {
            clear();
            origin = BlockPos.containing(eye.x, 0, eye.z);
        }
        model = fire;
        if (patches.isEmpty()) origin = BlockPos.containing(eye.x, 0, eye.z);
        for (var all = patches.long2ObjectEntrySet().fastIterator(); all.hasNext(); ) {
            var p = all.next();
            if (Seen.flames(level, p.getLongKey()) != null && p.getValue().distance(eyes) < FAR) continue;
            if (look != null && look.of == p.getValue()) stop();
            p.getValue().free();
            all.remove();
        }
        int[] burn = new int[Sparse.RINGS];
        Seen.burning(level, (chunk, blocks) -> {
            Patch p = patches.get(chunk);
            if (p == null) {
                p = new Patch(chunk, now);
                double far = p.distance(eyes);
                if (far >= FAR) return;
                p.burn[Sparse.ring(far * far)] = blocks;
                patches.put(chunk, p);
            }
            for (int i = 0; i < burn.length; i++) burn[i] += p.burn[i];
        });
        if (patches.isEmpty()) return;
        all2 = Sparse.all(burn, all2, MOST);
        do {
            if (look == null) look = next(level, eyes, now);
            if (look == null) return;
            if (step(level, look)) look = null;
        } while (System.nanoTime() < until);
    }

    /** The chunk that has waited longest for its distance: near ones come first, far ones come too. */
    private @Nullable Look next(ClientLevel level, List<Vec3> eyes, long now) {
        Patch p = null;
        double most = 0;
        for (Patch o : patches.values()) {
            double waits = (now - o.looked) / (o.distance(eyes) + 16);
            if (now - o.looked < LOOK || waits <= most) continue;
            most = waits;
            p = o;
        }
        Long2IntOpenHashMap flames = p == null ? null : Seen.flames(level, ChunkPos.asLong(p.x >> 4, p.z >> 4));
        if (flames == null) return null;
        p.looked = now;
        int[] burn = p.burn = new int[Sparse.RINGS];
        long[] at = new long[flames.size()];
        int[] high = new int[at.length];
        int n = 0;
        for (var all = flames.long2IntEntrySet().fastIterator(); all.hasNext(); ) {
            var b = all.next();
            long its = b.getLongKey();
            double far = Double.MAX_VALUE;
            for (Vec3 eye : eyes) far = Math.min(far, eye.distanceToSqr(BlockPos.getX(its) + .5, BlockPos.getY(its) + .5, BlockPos.getZ(its) + .5));
            if (far >= FAR * FAR) continue;
            burn[Sparse.ring(far)]++;
            if (!Sparse.shown(its, far, all2)) continue;
            at[n] = its;
            high[n++] = b.getIntValue();
        }
        return new Look(p, Arrays.copyOf(at, n), high);
    }

    /** A little of it. @return whether it is done */
    private boolean step(ClientLevel level, Look l) {
        if (l.next < l.at.length) {
            for (int end = Math.min(l.next + AT_ONCE, l.at.length); l.next < end; l.next++) place(level, l.places, l.at[l.next], l.flames[l.next]);
            return false;
        }
        if (l.left == null) {
            if (l.places.equals(l.of.shown)) return true;
            if (bytes == null) bytes = new ByteBufferBuilder(1 << 18);
            l.to = new BufferBuilder(bytes, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            l.left = l.places.long2IntEntrySet().fastIterator();
        }
        for (int n = 0; n < AT_ONCE && l.left.hasNext(); n++) {
            var p = l.left.next();
            build(l, p.getLongKey(), p.getIntValue());
        }
        if (l.left.hasNext()) return false;
        MeshData made = l.to.build();
        l.of.shown = l.places;
        if (made == null) {
            l.of.free();
            return true;
        }
        l.of.box = new AABB(l.of.x - 1, l.low, l.of.z - 1, l.of.x + 17, l.high, l.of.z + 17).inflate(1);
        if (l.of.mesh == null) l.of.mesh = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
        l.of.mesh.bind();
        l.of.mesh.upload(made);
        VertexBuffer.unbind();
        return true;
    }

    private static void place(ClientLevel level, Long2IntLinkedOpenHashMap places, long at, int flames) {
        var p = new BlockPos.MutableBlockPos();
        BlockState its = level.getBlockState(p.set(at));
        // poured fuel, a carpet of leaves or grass: it burns where it lies
        if (its.getCollisionShape(level, p).isEmpty()) {
            put(places, at, FLOOR, flames);
            return;
        }
        // the sides its light leaves by, too (Hearths)
        for (Direction d : Direction.values()) {
            if (!level.getBlockState(p.set(at).move(d)).isSolidRender(level, p)) put(places, p.asLong(), d == Direction.UP ? FLOOR : 1 << d.getOpposite().ordinal(), flames);
        }
    }

    private static void put(Long2IntLinkedOpenHashMap places, long at, int side, int flames) {
        int was = places.get(at);
        places.put(at, was & (1 << HIGH) - 1 | side | Math.max(was >> HIGH, Math.min(flames, 3)) << HIGH);
    }

    private void build(Look l, long at, int how) {
        // presentation: a weak fire is lower than the game's
        float high = .4f + .2f * (how >> HIGH), x = BlockPos.getX(at) - origin.getX(), y = BlockPos.getY(at), z = BlockPos.getZ(at) - origin.getZ();
        l.low = Math.min(l.low, y);
        l.high = Math.max(l.high, y + 1);
        boolean hangs = (how & 1 << Direction.UP.ordinal()) != 0;
        for (BakedQuad q : looks.computeIfAbsent(how & (1 << HIGH) - 1, GameFire::look)) {
            pictures.add(q.getSprite().contents().name());
            int[] v = q.getVertices();
            for (int i = 0, n = v.length / 4; i < 4; i++) {
                float up = Float.intBitsToFloat(v[i * n + 1]);
                l.to.addVertex(x + Float.intBitsToFloat(v[i * n]), y + (hangs ? up : up * high), z + Float.intBitsToFloat(v[i * n + 2]))
                        .setUv(Float.intBitsToFloat(v[i * n + 4]), Float.intBitsToFloat(v[i * n + 5])).setColor(-1);
            }
        }
    }

    /** The faces of the game's fire that stands or hangs so. */
    private static List<BakedQuad> look(int sides) {
        BlockState fire = Blocks.FIRE.defaultBlockState();
        List<BakedQuad> all = new ArrayList<>();
        // the state with no side at all is the one that stands on the ground
        if ((sides & FLOOR) != 0) add(all, fire);
        for (Direction d : Direction.values()) {
            var side = PipeBlock.PROPERTY_BY_DIRECTION.get(d);
            if ((sides & 1 << d.ordinal()) != 0 && fire.hasProperty(side)) fire = fire.setValue(side, true);
        }
        if (fire != Blocks.FIRE.defaultBlockState()) add(all, fire);
        return all;
    }

    private static void add(List<BakedQuad> all, BlockState fire) {
        var model = Minecraft.getInstance().getBlockRenderer().getBlockModel(fire);
        all.addAll(model.getQuads(fire, null, RandomSource.create(42), ModelData.EMPTY, null));
    }

    private void stop() {
        // what an unfinished mesh has written goes with it: the buffer keeps it through its own clear
        if (look != null && look.to != null && bytes != null) {
            bytes.close();
            bytes = null;
        }
        look = null;
    }

    void clear() {
        stop();
        for (Patch p : patches.values()) p.free();
        patches.clear();
        pictures.clear();
        looks.clear();
        if (bytes != null) bytes.close();
        bytes = null;
        all2 = 0;
        model = null;
    }
}
