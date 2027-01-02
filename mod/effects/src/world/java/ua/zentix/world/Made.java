package ua.zentix.world;

import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/** How far the game has made a saved chunk: one rule for the whole family. Any thread. */
public enum Made {
    /** Absent on disk, incomplete (rings at explored-world edge, structure starts), or read error. */
    PARTIAL,
    /**
     * Final blocks, but cannot enter the world without generation: below-zero retrogen ({@code below_zero_retrogen}) or
     * pre-1.18 format ({@code Status} inside {@code Level}: upgrade result depends on dimension).
     */
    FINAL,
    /** Full generation without retrogen: vanilla loads without generating anything. */
    WHOLE;

    /** Full-generation name in {@code Status}. */
    private static final ResourceLocation FULL = ResourceLocation.withDefaultNamespace("full");
    /**
     * Statuses after which chunk blocks are final: decorations from radius-1 neighbors (also writing into this chunk) have
     * been placed — vanilla lighting waits for them ({@code ChunkPyramid}). For 1.17 chunks, full generation in
     * {@code below_zero_retrogen} is recorded as {@code heightmaps}, renamed to {@code spawn}.
     */
    private static final Set<ResourceLocation> FINISHED = Set.of(ResourceLocation.withDefaultNamespace("light"),
            ResourceLocation.withDefaultNamespace("spawn"), ResourceLocation.withDefaultNamespace("heightmaps"), FULL);

    /** All its blocks are in place: it can be read for what stands there. */
    public boolean blocksFinal() {
        return this != PARTIAL;
    }

    /**
     * Chunk status from disk data before version upgrade. Unnamespaced status names (old saves) are {@code minecraft}, as
     * vanilla reads them ({@code ChunkStatus.byName}). No status registry needed: checked on background threads too.
     *
     * @param fields chunk data or only the fields read here; {@code null} — chunk absent
     */
    public static Made of(@Nullable CompoundTag fields) {
        if (fields == null) return PARTIAL;
        if (fields.contains("below_zero_retrogen", Tag.TAG_COMPOUND))
            return finished(fields.getCompound("below_zero_retrogen").getString("target_status")) ? FINAL : PARTIAL;
        if (fields.contains("Status", Tag.TAG_STRING))
            return FULL.equals(ResourceLocation.tryParse(fields.getString("Status"))) ? WHOLE : PARTIAL;
        if (fields.contains("Level", Tag.TAG_COMPOUND))
            return finished(fields.getCompound("Level").getString("Status")) ? FINAL : PARTIAL;
        return PARTIAL;
    }

    private static boolean finished(String status) {
        // name with invalid characters does not parse (null): not a vanilla status
        ResourceLocation name = ResourceLocation.tryParse(status);
        return name != null && FINISHED.contains(name);
    }
}
