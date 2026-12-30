package ua.zentix.base.api;

import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import ua.zentix.base.Base;

/**
 * Paintings, item frames, a lead's knot: whatever hangs on a block. The game looks for the block once in a hundred ticks, and till then they hang in the air. What a part changes through
 * {@link BlockWriter} is looked at when the tick ends, by sections of 16 blocks, so that a falling street asks once for each and not for each block.
 */
public final class Hung {
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Base.ID);
    /** Sections changed in this tick. */
    private static final Supplier<AttachmentType<LongOpenHashSet>> CHANGED = ATTACHMENTS.register("hung", () -> AttachmentType.builder(() -> new LongOpenHashSet()).build());

    private Hung() {}

    public static void register(IEventBus bus) {
        ATTACHMENTS.register(bus);
        // after all that writes when the worlds are through
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ServerTickEvent.Post e) -> e.getServer().getAllLevels().forEach(Hung::look));
    }

    /** What is there has changed: what hung on it is looked at by the end of the tick. {@link BlockWriter} says it itself; for a change past it. A craft's block by its place in the plot. */
    public static void changed(ServerLevel level, BlockPos at) {
        level.getData(CHANGED).add(SectionPos.asLong(at));
    }

    private static void look(ServerLevel level) {
        if (!level.hasData(CHANGED)) return;
        LongOpenHashSet changed = level.getData(CHANGED);
        if (changed.isEmpty()) return;
        for (LongIterator i = changed.iterator(); i.hasNext(); ) {
            SectionPos s = SectionPos.of(i.nextLong());
            fall(level, new AABB(s.minBlockX(), s.minBlockY(), s.minBlockZ(), s.maxBlockX() + 1, s.maxBlockY() + 1, s.maxBlockZ() + 1));
        }
        level.removeData(CHANGED);
    }

    /** What hangs in a place or just beside it, for a picture hangs before its wall, and has lost its hold. Both sides. */
    public static List<BlockAttachedEntity> loose(Level level, AABB in) {
        return level.getEntitiesOfClass(BlockAttachedEntity.class, in.inflate(1), e -> !e.isRemoved() && ready(level, e) && !e.survives());
    }

    /** In a whole chunk. */
    public static List<BlockAttachedEntity> loose(Level level, ChunkPos in) {
        return loose(level, box(level, in));
    }

    private static AABB box(Level level, ChunkPos in) {
        return new AABB(in.getMinBlockX(), level.getMinBuildHeight(), in.getMinBlockZ(), in.getMaxBlockX() + 1, level.getMaxBuildHeight(), in.getMaxBlockZ() + 1);
    }

    /**
     * Whether its wall can be looked at: asked of a chunk that is not in memory the server would load it at once, and the client has air there. The game looks itself later. Two blocks out: a frame
     * that loses its thing tells the comparators, through a block beside it.
     */
    private static boolean ready(Level level, BlockAttachedEntity e) {
        AABB wall = e.getBoundingBox().inflate(2);
        for (int x = Mth.floor(wall.minX) >> 4; x <= Mth.floor(wall.maxX) >> 4; x++) for (int z = Mth.floor(wall.minZ) >> 4; z <= Mth.floor(wall.maxZ) >> 4; z++) {
            if (level.getChunkSource().getChunkNow(x, z) == null) return false;
        }
        return true;
    }

    /** For a part that writes a whole chunk past {@link BlockWriter}: at once, in the call. */
    public static void fall(ServerLevel level, ChunkPos in) {
        fall(level, box(level, in));
    }

    /** They go as the game lets them go, their items with them. */
    private static void fall(ServerLevel level, AABB in) {
        for (BlockAttachedEntity e : loose(level, in)) {
            e.discard();
            e.dropItem(null);
        }
    }
}
