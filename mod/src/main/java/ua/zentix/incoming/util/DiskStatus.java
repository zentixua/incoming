package ua.zentix.incoming.util;

import ua.zentix.world.Made;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.visitors.CollectFields;
import net.minecraft.nbt.visitors.FieldSelector;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import org.jetbrains.annotations.Nullable;

import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * Disk chunk status — one rule for the whole mod. Final blocks ({@link Made#blocksFinal}) allow a disk ruin plan
 * ({@code nuclear.world.DiskShots}, preparation phase 2 in {@code nuclear.world.NuclearPrep}) and a ruined disk copy for
 * distant LODs ({@code nuclear.world.FarLods}: otherwise {@code nuclear.world.FarZone} loads it into the world).
 * Whole ({@link Made#WHOLE}) loads without generation. Difference: 1.17 worlds upgraded to 1.21 have
 * blocks in place, but vanilla generates the below-zero world bottom on load. Their disk plan is valid (checks old
 * states at plan positions, excluding world bottom and bedrock). Almost all chunks in old maps are such (Zearth — 77974 of 86392 disk
 * chunks, Greenfield — 295718 of 295936): classified “not whole”, they would get no disk plan and distant LODs would
 * load them into the world with generation.
 */
public final class DiskStatus {
    private DiskStatus() {}

    /** Fields used by {@link Made#of}, without decoding the whole chunk ({@code chunkScanner}). */
    private static CollectFields fields() {
        return fields(new FieldSelector[0]);
    }

    /** {@link Made#of} fields plus {@code extra} in one header read ({@link TerrainSurvey}: heightmap too). */
    static CollectFields fields(FieldSelector... extra) {
        java.util.List<FieldSelector> all = new java.util.ArrayList<>(java.util.List.of(new FieldSelector(StringTag.TYPE, "Status"),
                new FieldSelector(CompoundTag.TYPE, "below_zero_retrogen"), new FieldSelector("Level", StringTag.TYPE, "Status")));
        all.addAll(java.util.List.of(extra));
        return new CollectFields(all.toArray(FieldSelector[]::new));
    }

    /**
     * Disk chunk status from its header on the chunk I/O thread ({@code chunkScanner}: without loading or decoding the
     * chunk). Completion arrives on the I/O thread; read error — {@link Made#PARTIAL}.
     */
    public static CompletableFuture<Made> scan(ServerLevel level, ChunkPos pos) {
        if (!RegionFiles.present(RegionFiles.folder(level), pos.x, pos.z)) return CompletableFuture.completedFuture(Made.PARTIAL);
        CollectFields fields = fields();
        return level.getChunkSource().chunkMap.chunkScanner().scanChunk(pos, fields)
                .handle((v, e) -> e == null ? Made.of(fields.getResult() instanceof CompoundTag tag ? tag : null) : Made.PARTIAL);
    }
}
