package ua.zentix.destruction.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.SheetedDecalTextureGenerator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.TerrainParticle;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import ua.zentix.destruction.DestructionMod;

/**
 * What a first fall draws, drawn once before it, unseen. A driver finishes a program at its first draw and holds the frame for it, tens of
 * milliseconds each with a shader pack; the game and Sodium draw standing blocks by others, so the programs of moving ones are new to it when a
 * wall lets go; so are cracks on blocks. A pack changed in play brings new programs: they are met the same way. One a frame.
 */
final class FirstDraws {
    private record Kind(RenderType type, Supplier<ShaderInstance> shader) {}

    private static final List<Kind> KINDS = List.of(new Kind(RenderType.solid(), GameRenderer::getRendertypeSolidShader), new Kind(RenderType.cutoutMipped(), GameRenderer::getRendertypeCutoutMippedShader),
            new Kind(RenderType.cutout(), GameRenderer::getRendertypeCutoutShader), new Kind(RenderType.translucentMovingBlock(), GameRenderer::getRendertypeTranslucentMovingBlockShader));
    /** Kinds that cast a shadow: ice lets the light through. */
    private static final int CAST = 3;
    private static final AtomicBoolean READY = new AtomicBoolean();
    /** Longest the code is run beforehand, ns. */
    private static final long CODE = 400_000_000;
    /** Times a piece is drawn beforehand, in the player's view and in the sun's (est.: Java has its best code after some ten thousand faces). */
    private static final int PLAYS = 240;
    /** A piece of brick, planks and glass; none yet. */
    @Nullable
    private static volatile PieceMesh made;
    private final int[] played = new int[2];

    /** The piece to draw unseen in this view, null: enough of it, or it is not made yet. */
    @Nullable
    PieceMesh play(boolean sun) {
        PieceMesh m = made;
        return m == null || played[sun ? 1 : 0]++ >= PLAYS ? null : m;
    }

    /** By kind the programs it was drawn with, the player's view and then the sun's; a camera's view may use others than the player's. */
    private final List<Set<ShaderInstance>> drawn = Stream.generate(FirstDraws::none).limit(KINDS.size() + CAST).toList();
    private final Set<ShaderInstance> bits = none(), cracked = none();
    private int stage;

    private static Set<ShaderInstance> none() {
        return Collections.newSetFromMap(new WeakHashMap<>());
    }

    /** One face without size before the eye, of a kind not yet drawn with the program it has now; its kind, null: all are. */
    @Nullable
    RenderType next(MultiBufferSource buffers, @Nullable PoseStack.Pose sun) {
        for (int i = 0; i < (sun == null ? KINDS.size() : CAST); i++) {
            Kind k = KINDS.get(i);
            ShaderInstance now = k.shader.get();
            if (now == null || !drawn.get(sun == null ? i : KINDS.size() + i).add(now)) continue;
            Vector3f at = Minecraft.getInstance().gameRenderer.getMainCamera().getLookVector();
            VertexConsumer out = buffers.getBuffer(k.type);
            for (int c = 0; c < 4; c++)
                (sun == null ? out.addVertex(at.x * 4, at.y * 4, at.z * 4) : out.addVertex(sun, at.x * 4, at.y * 4, at.z * 4)).setColor(1f, 1f, 1f, 1f).setUv(0, 0).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
            return k.type;
        }
        return null;
    }

    /** The same of the game's bits of blocks: one without size. */
    void bits(ClientLevel level, Vec3 eye) {
        ShaderInstance now = GameRenderer.getParticleShader();
        if (now == null || !bits.add(now)) return;
        Vector3f to = Minecraft.getInstance().gameRenderer.getMainCamera().getLookVector();
        var bit = new TerrainParticle(level, eye.x + to.x * 4, eye.y + to.y * 4, eye.z + to.z * 4, 0, 0, 0, Blocks.STONE.defaultBlockState());
        bit.scale(0);
        bit.setLifetime(3);
        Minecraft.getInstance().particleEngine.add(bit);
    }

    /** The game's cracks on a block, too small to be seen, of one stage a frame: each has a picture of its own. Whether it drew one. */
    boolean cracks(ClientLevel level) {
        ShaderInstance now = GameRenderer.getRendertypeCrumblingShader();
        if (now == null || !cracked.add(now) && stage == ModelBakery.DESTROY_TYPES.size()) return false;
        if (stage == ModelBakery.DESTROY_TYPES.size()) stage = 0;
        RenderType type = ModelBakery.DESTROY_TYPES.get(stage++);
        Vector3f to = Minecraft.getInstance().gameRenderer.getMainCamera().getLookVector();
        PoseStack at = new PoseStack();
        at.translate(to.x * 4, to.y * 4, to.z * 4);
        // not nought: the game turns this back into the block's own place
        at.scale(1e-4f, 1e-4f, 1e-4f);
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().crumblingBufferSource();
        // above the world no neighbour hides a face
        BlockPos above = BlockPos.containing(0, level.getMaxBuildHeight() + 1, 0);
        Minecraft.getInstance().getBlockRenderer().renderBreakingTexture(Blocks.STONE.defaultBlockState(), above, level, at, new SheetedDecalTextureGenerator(buffers.getBuffer(type), at.last(), 1), ModelData.EMPTY);
        buffers.endBatch(type);
        return true;
    }

    /** The code of pieces, run beside the game once a launch: Java reads a class at its first use and runs it slowly until it has run many times. */
    static void code() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || READY.getAndSet(true)) return;
        BlockPos at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, Minecraft.getInstance().gameRenderer.getMainCamera().getBlockPosition()).below();
        Util.backgroundExecutor().execute(() -> {
            BlockState[] of = {Blocks.BRICKS.defaultBlockState(), Blocks.OAK_PLANKS.defaultBlockState(), Blocks.GLASS.defaultBlockState(), Blocks.STONE_BRICK_STAIRS.defaultBlockState()};
            int n = 64;
            BlockState[] states = new BlockState[n];
            ModelData[] data = new ModelData[n];
            BlockPos[] stood = new BlockPos[n];
            int[] x = new int[n], y = new int[n], z = new int[n];
            for (int i = 0; i < n; i++) {
                states[i] = of[(i >> 4) % of.length];
                data[i] = ModelData.EMPTY;
                stood[i] = new BlockPos(x[i] = i & 3, y[i] = i >> 2 & 3, z[i] = i >> 4);
            }
            long until = System.nanoTime() + CODE;
            try {
                while (System.nanoTime() < until) made = new PieceMesh(states, data, stood, x, y, z, 1.5f, 1.5f, 1.5f);
                Vacated.rehearse(level, at, CODE / 2);
            } catch (RuntimeException e) {
                DestructionMod.LOG.debug("Pieces are drawn unprepared", e);
            }
        });
    }
}
