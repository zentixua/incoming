package ua.zentix.destruction.client;

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;
import ua.zentix.destruction.DestructionMod;

/**
 * What the models of blocks that leave together were told of their places: char, a frame's filling, joined pictures. A model may ask for its neighbours, so it is asked about the world as it was before
 * the first of them went: of a few at once, of thousands on other threads, as the game asks it there when it builds a section.
 */
final class Before {
    private final int from;
    @Nullable
    private final Int2IntOpenHashMap index;
    private final int[] x, y, z, state;
    /** Null: not asked yet. Each answer is the same whoever asks. */
    private final ModelData[] told;
    /** Null: all are asked. */
    @Nullable
    private volatile BlockAndTintGetter world;
    final CompletableFuture<Void> done;

    /**
     * Render thread, before any of them goes.
     *
     * @param numbers of the blocks in their fall; null: they follow each other from {@code from}
     * @param out     what they leave, made already
     */
    Before(ClientLevel level, int from, int @Nullable [] numbers, int[] x, int[] y, int[] z, int[] state, @Nullable Vacated out) {
        this.from = from;
        this.x = x;
        this.y = y;
        this.z = z;
        this.state = state;
        told = new ModelData[x.length];
        index = numbers == null ? null : new Int2IntOpenHashMap(numbers.length);
        if (index != null) for (int i = 0; i < numbers.length; i++) index.put(numbers[i], i);
        if (out == null) {
            world = level;
            for (int i = 0; i < told.length; i++) told[i] = ask(level, i);
            world = null;
            done = CompletableFuture.completedFuture(null);
            return;
        }
        world = new World(level, out);
        int parts = Math.max(1, Math.min(3, Runtime.getRuntime().availableProcessors() - 1));
        CompletableFuture<?>[] all = new CompletableFuture<?>[parts];
        for (int k = 0; k < parts; k++) {
            int a = (int) ((long) told.length * k / parts), b = (int) ((long) told.length * (k + 1) / parts);
            all[k] = CompletableFuture.runAsync(() -> {
                for (int i = a; i < b; i++) answer(i);
            }, Util.backgroundExecutor());
        }
        done = CompletableFuture.allOf(all).whenComplete((v, e) -> world = null);
    }

    /** Of a block of the fall, one of these. Any thread. */
    ModelData told(int block) {
        return answer(index == null ? block - from : index.get(block));
    }

    private ModelData answer(int i) {
        if (told[i] != null) return told[i];
        BlockAndTintGetter of = world;
        // the last of them was asked this moment
        if (of == null) return told[i] == null ? ModelData.EMPTY : told[i];
        return told[i] = ask(of, i);
    }

    private ModelData ask(BlockAndTintGetter of, int i) {
        BlockPos p = new BlockPos(x[i], y[i], z[i]);
        BlockState there = of.getBlockState(p);
        if (there.getBlock() != Block.stateById(state[i]).getBlock()) return ModelData.EMPTY;
        try {
            return Minecraft.getInstance().getBlockRenderer().getBlockModel(there).getModelData(of, p, there, of.getModelData(p));
        } catch (RuntimeException e) {
            DestructionMod.LOG.warn("Destruction: {} falls without what its model knew of its place", there, e);
            return ModelData.EMPTY;
        }
    }

    /** The world round them as it was; outside their chunks as it is. */
    private static final class World implements BlockAndTintGetter {
        private final ClientLevel level;
        private final Vacated out;
        private final Map<BlockPos, BlockEntity> held = new HashMap<>();
        private final Map<BlockPos, ModelData> data = new HashMap<>();

        World(ClientLevel level, Vacated out) {
            this.level = level;
            this.out = out;
            var models = level.getModelDataManager();
            for (LevelChunk c : out.chunks()) {
                held.putAll(c.getBlockEntities());
                for (int i = 0; i < c.getSectionsCount(); i++) {
                    for (var e : models.getAt(SectionPos.of(c.getPos(), c.getSectionYFromSectionIndex(i))).long2ObjectEntrySet()) data.put(BlockPos.of(e.getLongKey()), e.getValue());
                }
            }
        }

        @Override
        public BlockState getBlockState(BlockPos p) {
            BlockState s = out.stood(p.getX(), p.getY(), p.getZ());
            return s != null ? s : level.getBlockState(p);
        }

        @Override
        public FluidState getFluidState(BlockPos p) {
            return getBlockState(p).getFluidState();
        }

        @Nullable
        @Override
        public BlockEntity getBlockEntity(BlockPos p) {
            return held.get(p);
        }

        @Override
        public ModelData getModelData(BlockPos p) {
            return data.getOrDefault(p, ModelData.EMPTY);
        }

        @Override
        public float getShade(Direction d, boolean shade) {
            return level.getShade(d, shade);
        }

        @Override
        public LevelLightEngine getLightEngine() {
            return level.getLightEngine();
        }

        @Override
        public int getBlockTint(BlockPos p, ColorResolver colour) {
            return level.getBlockTint(p, colour);
        }

        @Override
        public int getHeight() {
            return level.getHeight();
        }

        @Override
        public int getMinBuildHeight() {
            return level.getMinBuildHeight();
        }
    }
}
