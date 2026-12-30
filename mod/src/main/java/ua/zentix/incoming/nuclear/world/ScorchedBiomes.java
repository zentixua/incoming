package ua.zentix.incoming.nuclear.world;

import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.nuclear.model.Fragility;
import ua.zentix.incoming.registry.ModTags;
import ua.zentix.incoming.work.ChunkDelivery;

import java.util.List;
import java.util.function.IntFunction;
import java.util.function.ToIntFunction;

/**
 * Scorched biomes: light pulse dries and burns grass and leaves kilometers beyond wave destruction; their color
 * (and water color) changes in tiers: singed ground (brown-yellow), scorched (brown), charred (dark brown). Own
 * data biomes ({@code data/incoming/worldgen/biome}), differing from plains only in grass, foliage and water colors.
 * Client blends neighboring-cell colors (biome blend), giving smooth edge on ground and maps.
 * <p>
 * Tier on biome grid (4×4 horizontal blocks), by cell ground light and world noise ({@link Fragility}): chunk ruin
 * plan computes it in background ({@code RuinPlanner}); written on replacement like {@code /fillbiome}
 * ({@code fillBiomesFromNoise} per section: old biome except tiered cells), with biome packet to players viewing
 * chunk. Cells change from {@link #BELOW} blocks underground upward: deeper caves/biomes untouched. Preserve
 * biomes tagged {@link ModTags#NUKE_KEEPS_BIOME} (oceans, rivers, caves), without precipitation (desert, badlands, savanna,
 * already dry; plains rain would arrive permanently) or with cured grass ({@link Kindling#cured}: already dry, and the flash fire
 * law reads it from the biome before and after the layer alike), and snowy biomes (warm biome would prevent future snow and ice permanently); own
 * biomes only advance in tier. Permanent change: singed-biome grass stays brown.
 */
public final class ScorchedBiomes {
    /** Tiers in order: 1 singed ground, 3 charred. */
    static final List<ResourceKey<Biome>> LEVELS = List.of(key("singed"), key("scorched"), key("charred"));
    /** Ground light (cal/cm²) where half the cells reach tier: foliage browns from ~3, grass burns from ~5–6. */
    static final double[] MEDIAN = {3, 6, 12};
    /** Tier spread (lognormal, {@link Fragility}). */
    static final double BETA = 0.35;
    /** Blocks beneath surface still changed (client biome blending also samples vertical neighbors). */
    static final int BELOW = 8;
    /** Below this temperature biome is snowy ({@code Biome.coldEnoughToSnow} at sea level). */
    private static final float SNOWY = 0.15f;

    private ScorchedBiomes() {}

    private static ResourceKey<Biome> key(String name) {
        return ResourceKey.create(Registries.BIOME, Incoming.id(name));
    }

    /** Cell tier by ground light and local randomness {@code z} (~N(0, 1)): 0 unchanged. */
    static int level(double q, double z) {
        for (int i = LEVELS.size(); i >= 1; i--) if (Fragility.hit(q, MEDIAN[i - 1], BETA, z)) return i;
        return 0;
    }

    /** Biome tier if ours, otherwise 0. */
    static int levelOf(Holder<Biome> biome) {
        for (int i = 0; i < LEVELS.size(); i++) if (biome.is(LEVELS.get(i))) return i + 1;
        return 0;
    }

    /** The tier it counts as: only a higher one replaces it; {@link #KEPT}: none does. Of a biome, not of a place: asked once a chunk ({@link #colours}). */
    static int standing(Holder<Biome> biome) {
        int now = levelOf(biome);
        if (now > 0) return now;
        return !biome.is(ModTags.NUKE_KEEPS_BIOME) && biome.value().hasPrecipitation() && !Kindling.cured(biome) && biome.value().getBaseTemperature() >= SNOWY ? 0 : KEPT;
    }

    private static final int KEPT = 99;

    /**
     * Chunk tiers from plan: {@code levels} by cell columns ({@code qz << 2 | qx}, 0 unchanged); {@code from} is
     * lowest block (world y) where column cells change.
     */
    public record Cells(byte[] levels, int[] from) {
        boolean same(@Nullable Cells o) {
            return o != null && java.util.Arrays.equals(levels, o.levels) && java.util.Arrays.equals(from, o.from);
        }

        @Override
        public String toString() {
            return java.util.Arrays.toString(levels);
        }
    }

    /**
     * Write tiers into chunk sections: server thread in world, disk-chunk copy thread for copies ({@link FarLods}).
     * {@code minSection} is vertical section index of {@code sections[0]}.
     *
     * @return changed cell count
     */
    public static int write(Registry<Biome> registry, LevelChunkSection[] sections, int minSection, Cells cells) {
        Colours to = colours(registry, i -> sections[i].getBiomes(), sections.length, minSection, cells);
        if (to == null) return 0;
        for (int i = 0; i < sections.length; i++) {
            Holder<Biome>[] next = to.next[i];
            if (next == null) continue;
            sections[i].fillBiomesFromNoise((x, y, z, sampler) -> next[y << 4 | z << 2 | x], null, 0, 0, 0);
        }
        return to.changed;
    }

    /** The scorched biomes of a chunk by section, cells by y, z, x; null: they stay. */
    public record Colours(@Nullable Holder<Biome>[][] next, int changed) {
        /** As a section holds them; null: they stay. */
        @Nullable
        public PalettedContainer<Holder<Biome>> container(int section, PalettedContainerRO<Holder<Biome>> was) {
            Holder<Biome>[] to = next[section];
            if (to == null) return null;
            PalettedContainer<Holder<Biome>> out = was.recreate();
            for (int i = 0; i < to.length; i++) out.getAndSetUnchecked(i & 3, i >> 4, i >> 2 & 3, to[i]);
            return out;
        }
    }

    /** What {@link #write} writes. Any thread, over biomes nobody writes into ({@link LevelChunkSection} takes new ones whole). Null: nothing changes. */
    @Nullable
    public static Colours colours(Registry<Biome> registry, IntFunction<PalettedContainerRO<Holder<Biome>>> sections, int count, int minSection, Cells cells) {
        Holder<Biome>[] ours = holders(LEVELS.size());
        for (int i = 0; i < ours.length; i++) {
            ours[i] = registry.getHolder(LEVELS.get(i)).orElse(null);
            // mod data absent (datapack removed biomes): colors unchanged
            if (ours[i] == null) return null;
        }
        return colours(ours, ScorchedBiomes::standing, sections, count, minSection, cells);
    }

    @Nullable
    static Colours colours(Holder<Biome>[] ours, ToIntFunction<Holder<Biome>> standing, IntFunction<PalettedContainerRO<Holder<Biome>>> sections, int count, int minSection, Cells cells) {
        int lowest = Integer.MAX_VALUE, changed = 0;
        for (int c = 0; c < 16; c++) if (cells.levels[c] > 0) lowest = Math.min(lowest, cells.from[c]);
        @SuppressWarnings("unchecked")
        Holder<Biome>[][] out = (Holder<Biome>[][]) new Holder<?>[count][];
        // a chunk has a few biomes: their answers hold for all its cells
        Reference2IntOpenHashMap<Holder<Biome>> known = new Reference2IntOpenHashMap<>(8);
        known.defaultReturnValue(-1);
        for (int i = 0; i < count; i++) {
            int y0 = (minSection + i) << 4;
            if (lowest == Integer.MAX_VALUE || y0 + 15 < lowest) continue;
            PalettedContainerRO<Holder<Biome>> was = sections.apply(i);
            Holder<Biome>[] next = holders(64);
            boolean any = false;
            for (int cell = 0; cell < 64; cell++) {
                Holder<Biome> biome = was.get(cell & 3, cell >> 4, cell >> 2 & 3);
                int column = cell & 15, level = cells.levels[column];
                next[cell] = biome;
                // cell entirely below column start: underground cave, untouched
                if (level <= 0 || y0 + (cell >> 4 << 2) + 3 < cells.from[column]) continue;
                int stands = known.getInt(biome);
                if (stands < 0) known.put(biome, stands = standing.applyAsInt(biome));
                if (level <= stands) continue;
                next[cell] = ours[level - 1];
                any = true;
                changed++;
            }
            if (any) out[i] = next;
        }
        return changed == 0 ? null : new Colours(out, changed);
    }

    @SuppressWarnings("unchecked")
    private static Holder<Biome>[] holders(int n) {
        return (Holder<Biome>[]) new Holder<?>[n];
    }

    /** Apply tiers to world chunk (server thread): true if anything changed, then the viewers wait for {@link #send}. */
    static boolean write(ServerLevel level, LevelChunk chunk, Cells cells) {
        if (write(level.registryAccess().registryOrThrow(Registries.BIOME), chunk.getSections(), chunk.getMinSection(), cells) == 0) return false;
        chunk.setUnsaved(true);
        return true;
    }

    /** The chunk's new biomes to its viewers, after its blocks are written: a chunk that goes to them whole takes them along. */
    static void send(ServerLevel level, LevelChunk chunk) {
        if (!ChunkDelivery.waiting(level, chunk)) level.getChunkSource().chunkMap.resendBiomesForChunks(List.of(chunk));
    }
}
