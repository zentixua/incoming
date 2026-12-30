package ua.zentix.incoming.client;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.mixin.client.SectionBiomes;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.nuclear.world.RuinPlan;
import ua.zentix.incoming.nuclear.world.ScorchedBiomes;

/**
 * A chunk as a flash leaves it, made from a copy of the client's own on the thread that reads the packet; the render thread puts it in ({@link #put}). The copy is taken while the render thread may be
 * writing: whatever is not as it was copied is put right block by block, so a torn copy costs time and never a wrong block.
 *
 * @param chunk   whose it is
 * @param stood   the blocks each section was made from; null: the packet has nothing of it
 * @param own     the burnt sections; null: nothing changes in it
 * @param from    the biomes of every section as they were
 * @param colours the scorched ones; null: they stay
 * @param masks   by section what its burnt blocks touch ({@link SectionMarks#bit})
 * @param left    cells of the packet that must go the game's way: for light, or an entity
 * @param heights cells that may move a map of heights
 * @param surface cells after which the land is another for dust, light or shadow
 * @param straight blocks written here
 */
record BurntChunk(@Nullable LevelChunk chunk, @Nullable PalettedContainer<BlockState>[] stood, @Nullable LevelChunkSection[] own, PalettedContainerRO<Holder<Biome>>[] from,
                  @Nullable PalettedContainer<Holder<Biome>>[] colours, int[] masks, int[] left, int[] heights, int[] surface, int straight) {
    /** Of {@link #put}: by section what the blocks written touch, cells of the packet still to be written one by one, and how many blocks were not as copied. */
    record Put(int[] masks, int[] left, int since) {}

    /** Of {@link #colour}: nothing changes, the finished colours are in, or others came since and it must be done anew. */
    enum Colour {STAYS, DONE, ANEW}

    boolean of(LevelChunk live) {
        return chunk == live;
    }

    int lit() {
        return left.length;
    }

    static BurntChunk of(LevelChunk chunk, S2C.FlashBurnt p, Registry<Biome> biomes) {
        LevelChunkSection[] sections = chunk.getSections();
        PalettedContainerRO<Holder<Biome>>[] from = RuinsAhead.biomes(sections.length);
        for (int i = 0; i < from.length; i++) from[i] = sections[i].getBiomes();
        ScorchedBiomes.Colours to = p.levels().length == 0 ? null : ScorchedBiomes.colours(biomes, i -> from[i], from.length, chunk.getMinSection(), new ScorchedBiomes.Cells(p.levels(), p.from()));
        return of(chunk, chunk, chunk.getPos().getMinBlockX(), chunk.getMinBuildHeight(), chunk.getPos().getMinBlockZ(), sections, from, p, to);
    }

    static BurntChunk of(@Nullable LevelChunk chunk, BlockGetter world, int x0, int y0, int z0, LevelChunkSection[] sections, PalettedContainerRO<Holder<Biome>>[] from, S2C.FlashBurnt p,
                         @Nullable ScorchedBiomes.Colours to) {
        int n = sections.length;
        PalettedContainer<BlockState>[] stood = RuinsAhead.containers(n), burnt = RuinsAhead.containers(n);
        int[] masks = new int[n];
        IntArrayList left = new IntArrayList(), heights = new IntArrayList(), surface = new IntArrayList();
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        // a chunk burns from a few kinds of block into a few: the answer holds for the pair
        BlockState[] last = new BlockState[2];
        boolean same = false, high = false;
        int straight = 0;
        for (int c : p.cells()) {
            int i = RuinPlan.sectionOf(c), lx = c & 15, ly = c >> 8 & 15, lz = c >> 4 & 15;
            if (i >= n || RuinPlan.state(c) >= p.states().size()) continue;
            if (stood[i] == null) {
                stood[i] = WaveFalls.own(sections[i].getStates());
                burnt[i] = WaveFalls.own(stood[i]);
            }
            BlockState was = stood[i].get(lx, ly, lz), now = p.states().get(RuinPlan.state(c));
            if (was == now) continue;
            if (!FlashBurn.plain(world, at.set(x0 + lx, y0 + (i << SectionPos.SECTION_BITS) + ly, z0 + lz), was, now)) {
                left.add(c);
                continue;
            }
            burnt[i].getAndSetUnchecked(lx, ly, lz, now);
            masks[i] |= SectionMarks.around(c & 0xFFF);
            straight++;
            if (was != last[0] || now != last[1]) {
                last[0] = was;
                last[1] = now;
                same = SectionMarks.sameSurface(was, now);
                high = false;
                for (Heightmap.Types h : FlashBurn.HEIGHTS) high |= h.isOpaque().test(was) != h.isOpaque().test(now);
            }
            if (high) heights.add(c);
            if (!same) surface.add(c);
        }
        LevelChunkSection[] own = new LevelChunkSection[n];
        for (int i = 0; i < n; i++) {
            if (masks[i] != 0) own[i] = new LevelChunkSection(burnt[i], from[i]);
        }
        @SuppressWarnings("unchecked")
        PalettedContainer<Holder<Biome>>[] colours = to == null ? null : (PalettedContainer<Holder<Biome>>[]) new PalettedContainer<?>[n];
        if (to != null) for (int i = 0; i < n; i++) colours[i] = to.container(i, from[i]);
        return new BurntChunk(chunk, stood, own, from, colours, masks, left.toIntArray(), heights.toIntArray(), surface.toIntArray(), straight);
    }

    /** Whether the blocks are, to all appearance, as they were copied; if not, a new copy costs less than putting this one right. Any thread. */
    boolean fits(LevelChunkSection[] live) {
        for (int i = 0; i < live.length; i++) if (stood[i] != null && !SectionMarks.sameBits(stood[i], live[i].getStates())) return false;
        return true;
    }

    /** Whether the chunk is still as it was copied. Render thread. */
    boolean stands(LevelChunkSection[] live) {
        for (int i = 0; i < live.length; i++) {
            if (live[i].getBiomes() != from[i] || stood[i] != null && SectionMarks.differ(stood[i], live[i].getStates(), c -> {}) > 0) return false;
        }
        return true;
    }

    /** Sections of {@code live} in which nothing burns but the ground gets other colours. Any thread. */
    @Nullable
    LevelChunkSection[] recoloured(LevelChunkSection[] live) {
        LevelChunkSection[] out = new LevelChunkSection[live.length];
        if (colours != null) for (int i = 0; i < out.length; i++) if (own[i] == null && colours[i] != null) out[i] = new LevelChunkSection(live[i].getStates(), colours[i]);
        return out;
    }

    /** The whole chunk burnt, beside the {@code live} one: what does not change is the same section. Render thread, after {@link #stands}. */
    LevelChunkSection[] burnt(LevelChunkSection[] live, @Nullable LevelChunkSection[] recoloured) {
        LevelChunkSection[] out = live.clone();
        for (int i = 0; i < out.length; i++) {
            PalettedContainer<Holder<Biome>> to = colours == null ? null : colours[i];
            if (own[i] == null && to == null) continue;
            out[i] = own[i] == null ? recoloured[i] : to == null ? own[i] : dyed(own[i], to);
        }
        return out;
    }

    /**
     * Render thread: the chunk's own sections give way to these.
     *
     * @param stays what the client has changed by itself already keeps there; null: nothing
     */
    Put put(LevelChunkSection[] live, S2C.FlashBurnt p, @Nullable RuinsAhead.Stays stays) {
        IntOpenHashSet since = new IntOpenHashSet();
        LevelChunkSection[] was = live.clone();
        for (int i = 0; i < live.length; i++) {
            LevelChunkSection now = live[i], next = own[i];
            int section = i << 12;
            if (stood[i] != null) SectionMarks.differ(stood[i], now.getStates(), c -> {
                since.add(section | c);
                if (next != null) next.setBlockState(c & 15, c >> 8, c >> 4 & 15, now.getBlockState(c & 15, c >> 8, c >> 4 & 15), false);
            });
            if (next != null) live[i] = dyed(next, now.getBiomes());
        }
        int[] touched = stays == null ? masks.clone() : kept(was, live, p, stays);
        if (since.isEmpty()) return new Put(touched, left, 0);
        // the packet is newer than whatever changed there
        IntArrayList again = new IntArrayList(left);
        for (int c : p.cells()) if (RuinPlan.sectionOf(c) < live.length && since.contains(RuinPlan.sectionOf(c) << 12 | c & 0xFFF) && !again.contains(c)) again.add(c);
        return new Put(touched, again.toIntArray(), since.size());
    }

    /** What pieces took does not come back burnt; what is left of the masks. */
    private int[] kept(LevelChunkSection[] was, LevelChunkSection[] live, S2C.FlashBurnt p, RuinsAhead.Stays stays) {
        int[] out = new int[masks.length];
        for (int c : p.cells()) {
            int i = RuinPlan.sectionOf(c), cell = c & 0xFFF, x = c & 15, y = c >> 8 & 15, z = c >> 4 & 15;
            if (i >= live.length || own[i] == null || RuinPlan.state(c) >= p.states().size()) continue;
            BlockState told = p.states().get(RuinPlan.state(c)), now = stays.at(i, cell, told);
            if (now != told) live[i].setBlockState(x, y, z, now, false);
            if (now != was[i].getBlockState(x, y, z)) out[i] |= SectionMarks.around(cell);
        }
        return out;
    }

    /** Render thread: the ground gets its colours, whichever way its blocks went. */
    Colour colour(LevelChunkSection[] live) {
        Colour out = Colour.STAYS;
        for (int i = 0; i < live.length; i++) if (live[i].getBiomes() != from[i]) return Colour.ANEW;
        if (colours != null) for (int i = 0; i < live.length; i++) if (colours[i] != null) {
            live[i] = dyed(live[i], colours[i]);
            out = Colour.DONE;
        }
        return out;
    }

    private static LevelChunkSection dyed(LevelChunkSection s, PalettedContainerRO<Holder<Biome>> biomes) {
        if (s.getBiomes() == biomes) return s;
        if (!(s instanceof SectionBiomes ready)) return new LevelChunkSection(s.getStates(), biomes);
        ready.incoming$biomes(biomes);
        return s;
    }
}
