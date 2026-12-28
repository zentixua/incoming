package ua.zentix.fire.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import it.unimi.dsi.fastutil.longs.Long2IntLinkedOpenHashMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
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
 * is never unseen.
 */
final class GameFire {
    /** Burning blocks shown at most, the nearest, and how far from an eye, m: 2 to 5 ms of work each time they change (measured on a cloud processor). */
    private static final int MOST = 768, FAR = 128;
    /** Ticks between two looks at what burns. */
    private static final int LOOK = 10;

    /** Places of fire: a bit for each side it hangs on, by {@link Direction}, {@link #FLOOR} where it stands on the block below; above them how high it burns, 1 to 3. */
    private Long2IntLinkedOpenHashMap shown = new Long2IntLinkedOpenHashMap();
    private static final int FLOOR = 1 << 6, HIGH = 8;
    private @Nullable VertexBuffer mesh;
    private final Set<ResourceLocation> pictures = new HashSet<>();
    private BlockPos origin = BlockPos.ZERO;
    private long looked = Long.MIN_VALUE;
    /** The game's model of fire the mesh was made of. */
    private @Nullable Object model;

    /** @param eyes all who look: the player and the camera feeds */
    void draw(ClientLevel level, RenderLevelStageEvent e, FxViews.Surface view, Vec3 eye, List<Vec3> eyes, long tick) {
        if (tick >= looked + LOOK || tick < looked) {
            looked = tick;
            var now = find(level, eyes);
            // other models: the resources were loaded anew, and the pictures may lie elsewhere
            Object fire = Minecraft.getInstance().getBlockRenderer().getBlockModel(Blocks.FIRE.defaultBlockState());
            if (!now.equals(shown) || fire != model) {
                shown = now;
                model = fire;
                build(BlockPos.containing(eye));
            }
        }
        if (mesh == null || shown.isEmpty()) return;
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
        mesh.bind();
        mesh.drawWithShader(new Matrix4f(e.getModelViewMatrix()).translate((float) (origin.getX() - eye.x), (float) (origin.getY() - eye.y), (float) (origin.getZ() - eye.z)),
                e.getProjectionMatrix(), GameRenderer.getPositionTexColorShader());
        VertexBuffer.unbind();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
    }

    private record Burning(long at, int flames, double far) {}

    private static Long2IntLinkedOpenHashMap find(ClientLevel level, List<Vec3> eyes) {
        List<Burning> all = new ArrayList<>();
        Seen.flames(level, (at, flames) -> {
            double far = Double.MAX_VALUE;
            for (Vec3 eye : eyes) far = Math.min(far, eye.distanceToSqr(BlockPos.getX(at) + .5, BlockPos.getY(at) + .5, BlockPos.getZ(at) + .5));
            if (far < FAR * FAR) all.add(new Burning(at, flames, far));
        });
        if (all.size() > MOST) all.sort(Comparator.comparingDouble(Burning::far));
        var places = new Long2IntLinkedOpenHashMap();
        var p = new BlockPos.MutableBlockPos();
        for (Burning b : all.subList(0, Math.min(MOST, all.size()))) {
            BlockState its = level.getBlockState(p.set(b.at));
            // poured fuel, a carpet of leaves or grass: it burns where it lies
            if (its.getCollisionShape(level, p).isEmpty()) {
                put(places, b.at, FLOOR, b.flames);
                continue;
            }
            // the sides its light leaves by, too (Hearths)
            for (Direction d : Direction.values()) {
                if (!level.getBlockState(p.set(b.at).move(d)).isSolidRender(level, p)) put(places, p.asLong(), d == Direction.UP ? FLOOR : 1 << d.getOpposite().ordinal(), b.flames);
            }
        }
        return places;
    }

    private static void put(Long2IntLinkedOpenHashMap places, long at, int side, int flames) {
        int was = places.get(at);
        places.put(at, was & (1 << HIGH) - 1 | side | Math.max(was >> HIGH, Math.min(flames, 3)) << HIGH);
    }

    private void build(BlockPos from) {
        origin = from;
        pictures.clear();
        BufferBuilder to = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        Map<Integer, List<BakedQuad>> looks = new HashMap<>();
        shown.forEach((at, how) -> {
            // presentation: a weak fire is lower than the game's
            float high = .4f + .2f * (how >> HIGH), x = BlockPos.getX(at) - from.getX(), y = BlockPos.getY(at) - from.getY(), z = BlockPos.getZ(at) - from.getZ();
            boolean hangs = (how & 1 << Direction.UP.ordinal()) != 0;
            for (BakedQuad q : looks.computeIfAbsent(how & (1 << HIGH) - 1, GameFire::look)) {
                pictures.add(q.getSprite().contents().name());
                int[] v = q.getVertices();
                for (int i = 0, n = v.length / 4; i < 4; i++) {
                    float up = Float.intBitsToFloat(v[i * n + 1]);
                    to.addVertex(x + Float.intBitsToFloat(v[i * n]), y + (hangs ? up : up * high), z + Float.intBitsToFloat(v[i * n + 2]))
                            .setUv(Float.intBitsToFloat(v[i * n + 4]), Float.intBitsToFloat(v[i * n + 5])).setColor(-1);
                }
            }
        });
        MeshData made = to.build();
        if (made == null) return;
        if (mesh == null) mesh = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
        mesh.bind();
        mesh.upload(made);
        VertexBuffer.unbind();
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

    void clear() {
        if (mesh != null) mesh.close();
        mesh = null;
        shown = new Long2IntLinkedOpenHashMap();
        looked = Long.MIN_VALUE;
    }
}
