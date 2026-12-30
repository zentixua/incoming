package ua.zentix.incoming.grid;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CopperBulbBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;

import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.util.Palettes;
import ua.zentix.incoming.work.BlockLighting;
import ua.zentix.incoming.work.ChunkDelivery;

import java.util.ArrayList;
import java.util.List;
import java.util.function.LongPredicate;

/**
 * Align chunk lamps to grid state: extinguish (lamps → twins) or relight (twins → lamps). Lamps are found by the numbers in
 * a section's storage ({@link Palettes.Search}): every chunk that loads is asked about, outage or not.
 */
public final class ChunkLights {
    /**
     * No neighbor or neighbor-shape updates: a twin has the lamp's shape, so neighbors need no notification (a redstone
     * lamp would relight on update). Notify clients; the world itself recalculates light.
     */
    static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private static boolean revertLogged;

    private ChunkLights() {}

    /**
     * Bounded chunk pass: number of lamps converted, whether chunk end was reached, and resume location ({@code next}:
     * section number × 4096 + block index — first lamp beyond the limit). Palette cannot reveal the end (it remembers
     * converted states too), so the pass stops at the first lamp beyond the limit rather than the last lamp
     * within it: a chunk with exactly {@code limit} lamps finishes in this pass, without an empty second one. Next pass
     * starts at {@code next}, not chunk start; otherwise a building with thousands of lamps would be rescanned dozens of times.
     */
    public record Pass(int changed, boolean done, int next, int reverted) {
        public static final Pass NONE = new Pass(0, true, 0, 0);
    }

    /** Section has blocks to convert. */
    static boolean needs(LevelChunkSection section, boolean dark) {
        return !section.hasOnlyAir() && Palettes.contains(section.getStates(), GridLights.toConvert(dark));
    }

    /** Chunk has blocks to convert. */
    static boolean needs(LevelChunk chunk, boolean dark) {
        for (LevelChunkSection section : chunk.getSections()) {
            if (needs(section, dark)) return true;
        }
        return false;
    }

    /** What to do with a block to convert at place {@code b} of {@code section}, {@code p} in the world; false: it stays as it was. */
    @FunctionalInterface
    interface Change {
        boolean to(LevelChunkSection section, int b, BlockPos p, BlockState to);
    }

    /** Written straight into the section, no light, neighbors or clients. */
    static final Change WRITE = (section, b, p, to) -> {
        section.setBlockState(b & 15, b >> 8, b >> 4 & 15, to, false);
        return true;
    };

    /**
     * Hands every block to convert to {@code change}, from {@code from} on ({@link Pass#next} of the previous pass), at most
     * {@code limit} of them; when darkening, lamps whose block position {@code keep} accepts stay lit (their own supply,
     * {@link PowerGrid#keepsLit}). The position given is the walk's own: a change keeps a copy.
     */
    static Pass convert(ChunkAccess chunk, boolean dark, int limit, int from, @Nullable LongPredicate keep, Change change) {
        LevelChunkSection[] sections = chunk.getSections();
        int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int changed = 0;
        for (int i = from >> 12; i < sections.length; i++, from = 0) {
            LevelChunkSection section = sections[i];
            if (section == null || section.hasOnlyAir()) continue;
            int y0 = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
            Palettes.Search lamps = new Palettes.Search(section.getStates(), GridLights.toConvert(dark));
            for (int b = lamps.next(from & 4095); b >= 0; b = lamps.next(b + 1)) {
                BlockState to = GridLights.toward(section.getBlockState(b & 15, b >> 8, b >> 4 & 15), dark);
                // changed meanwhile by what an earlier lamp set off
                if (to == null) continue;
                p.set(x0 + (b & 15), y0 + (b >> 8), z0 + (b >> 4 & 15));
                if (keep != null && keep.test(p.asLong())) continue;
                if (changed >= limit) return new Pass(changed, false, i << 12 | b, 0);
                if (change.to(section, b, p, to)) changed++;
            }
        }
        return new Pass(changed, true, 0, 0);
    }

    /**
     * World chunk: changes through the world (light, clients, Sable), at most {@code limit} lamps (one budgeted work unit).
     * Neighboring chunks must be loaded — checked by caller.
     * <p>
     * Signal lamps (redstone, copper) reconcile with the signal after power restoration, as on neighbor
     * update: a signal lost or gained while dark is noticed as soon as power returns.
     */
    public static Pass apply(ServerLevel level, LevelChunk chunk, boolean dark, int limit, int from, @Nullable LongPredicate keep) {
        List<BlockPos> signalled = new ArrayList<>();
        int[] reverted = {0};
        Pass pass = convert(chunk, dark, limit, from, keep, (section, b, p, to) -> {
            if (!level.setBlock(p, to, FLAGS)) return false;
            BlockLighting.changed(level, p);
            BlockState now = section.getBlockState(b & 15, b >> 8, b >> 4 & 15);
            if (now != to) {
                // Another mod restored/replaced the block: position visited (continue from resume point), do not loop.
                reverted[0]++;
                if (!revertLogged) {
                    revertLogged = true;
                    Incoming.LOG.warn("Blackout: {} was set to {}, but holds {} — another mod changes the block; such lamps are skipped", p, to, now);
                }
            } else if (!dark && signal(to)) {
                signalled.add(p.immutable());
            }
            return true;
        });
        for (BlockPos at : signalled) resignal(level, at);
        return new Pass(pass.changed(), pass.done(), pass.next(), reverted[0]);
    }

    /**
     * Change blocks directly in the section palette: to the world a lamp and its twin are the same block except for light
     * ({@link GridLights#inPlace}), so {@code setBlock} with neighbor updates, heightmaps and Sable (≈10 µs per lamp
     * in the host's pack) is unnecessary; at the loaded-world edge (chunk in memory, neighbors unloaded) it is harmful — Sable
     * and neighbors would read and synchronously load a neighboring chunk. Light: {@code checkBlock} at position (decrease and increase
     * propagate to neighboring chunks too); clients: few lamps as block changes, many as the whole chunk after its light
     * ({@link ChunkDelivery#lamps}: a lamp switched by a delta makes the client spread its light
     * removal itself, on its render thread). At most {@code limit} lamps.
     * <p>
     * Signal lamps relit here reconcile separately ({@link #resignal}): their positions go to
     * {@code signalled}. A pair that cannot change in the palette
     * (none among grid lamps — GameTest) converts through the world if neighbors are loaded ({@code neighbours});
     * otherwise skips until neighbors load.
     */
    public static Pass applyInPlace(ServerLevel level, LevelChunk chunk, boolean dark, int limit, int from,
                                    boolean neighbours, LongArrayList signalled, @Nullable LongPredicate keep) {
        var light = level.getChunkSource().getLightEngine();
        LongArrayList inPlace = new LongArrayList();
        Pass pass = convert(chunk, dark, limit, from, keep, (section, b, p, to) -> {
            if (GridLights.inPlace(to)) {
                section.setBlockState(b & 15, b >> 8, b >> 4 & 15, to);
                light.checkBlock(p);
                inPlace.add(p.asLong());
            } else if (!neighbours || !level.setBlock(p, to, FLAGS)) {
                // At the edge, such a pair waits for the next trigger (load, cascade); grid lamps have no such pairs (GameTest).
                return false;
            }
            if (!dark && signal(to)) signalled.add(p.asLong());
            return true;
        });
        if (pass.changed() > 0) {
            BlockLighting.changed(level, chunk);
            chunk.setUnsaved(true);
        }
        ChunkDelivery.lamps(level, chunk, inPlace, !pass.done());
        return pass;
    }

    /**
     * Align lamps of an outside-world chunk copy (distant Distant Horizons LOD) to grid state: {@code dark} — extinguish,
     * otherwise relight. Directly in copy sections, without light or neighbors. Server thread. Lamps on their own supply
     * ({@link PowerGrid#keepsLit}) stay lit.
     *
     * @return number of lamps converted
     */
    public static int applyToCopy(ServerLevel level, ChunkAccess copy, boolean dark) {
        ChunkPos pos = copy.getPos();
        LongPredicate keep = dark ? PowerGrid.get(level).keepsLit(pos.x, pos.z, Blackouts.now(level)) : null;
        return convert(copy, dark, Integer.MAX_VALUE, 0, keep, WRITE).changed();
    }

    /**
     * Lit grid lamps in an outside-world chunk copy (any thread): positions {@code section index << 12 | block index} —
     * extinguish later ({@link #darken}) without section scans.
     */
    public static int[] litLamps(LevelChunkSection[] sections) {
        IntArrayList out = new IntArrayList();
        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection section = sections[i];
            if (section == null || section.hasOnlyAir()) continue;
            Palettes.Search lamps = new Palettes.Search(section.getStates(), GridLights.toConvert(true));
            for (int b = lamps.next(0); b >= 0; b = lamps.next(b + 1)) out.add(i << 12 | b);
        }
        return out.toIntArray();
    }

    /** Extinguish copy lamps at positions from {@link #litLamps} (directly in sections, no light or neighbors); number extinguished. */
    public static int darken(LevelChunkSection[] sections, int[] lamps) {
        int changed = 0;
        for (int at : lamps) {
            LevelChunkSection section = sections[at >>> 12];
            int x = at & 15, z = at >> 4 & 15, y = at >> 8 & 15;
            BlockState to = GridLights.unlit(section.getBlockState(x, y, z));
            if (to == null) continue;
            section.setBlockState(x, y, z, to, false);
            changed++;
        }
        return changed;
    }

    /** Convert one twin back to a lamp (twin tick: piston, craft). */
    public static void relight(ServerLevel level, BlockPos pos, BlockState twin) {
        BlockState lit = GridLights.lit(twin);
        if (lit == null || !level.setBlock(pos, lit, FLAGS)) return;
        BlockLighting.changed(level, pos);
        if (signal(lit)) resignal(level, pos);
    }

    /** A signal-driven lamp (redstone, copper). */
    static boolean signal(BlockState state) {
        return state.getBlock() instanceof RedstoneLampBlock || state.getBlock() instanceof CopperBulbBlock;
    }

    /**
     * Signal lamp reconciles with the signal as on neighbor update (copper also toggles from it, as on
     * placement). Leave any other block at this position alone (lamp broken, district dark again).
     */
    static void resignal(ServerLevel level, BlockPos pos) {
        BlockState s = level.getBlockState(pos);
        if (signal(s)) s.handleNeighborChanged(level, pos, s.getBlock(), pos, false);
    }

    /** Sections contain extinguished lamps (by palettes). */
    static boolean anyUnlit(LevelChunkSection[] sections) {
        for (LevelChunkSection section : sections) {
            if (section != null && needs(section, false)) return true;
        }
        return false;
    }

    /** Section blocks outside a chunk (save copy): change directly in palette. Returns number of lamps converted. */
    static int apply(PalettedContainer<BlockState> states, boolean dark) {
        Palettes.Search lamps = new Palettes.Search(states, GridLights.toConvert(dark));
        int changed = 0;
        for (int b = lamps.next(0); b >= 0; b = lamps.next(b + 1), changed++) {
            int x = b & 15, z = b >> 4 & 15, y = b >> 8;
            states.set(x, y, z, GridLights.toward(states.get(x, y, z), dark));
        }
        return changed;
    }
}
