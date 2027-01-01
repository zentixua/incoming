package ua.zentix.scene;

import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.function.Predicate;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;

/**
 * Light of the lamps on blocks: through the game's own light engine of the client, so walls stop it, and the light map, other renderers and shader packs see
 * it as any light. No block changes. Client's main thread, as that engine.
 */
public final class Glow {
    /** One light in so many blocks each way: a burning wall is a few lamps, not a hundred. */
    private static final int CELL = 2;
    /** Ticks between looks, and changes in one: each builds the sections it reaches anew. */
    private static final int EVERY = 4, CHANGES = 12;
    /** A flame flickers: a change by less is not worth building sections. */
    private static final int STEP = 2;
    /** Levels in one look, or one more for the last: a fire that takes hold lights a yard within a second, and all at once it was a switch. */
    private static final int RAMP = 4;
    /** Share of a white wall at noon that is still seen at night, where a lamp's light ends (est.). */
    private static final double SEEN = .01;

    /** By whole new maps: the engine may read it on another thread ({@code light/LightAside}). */
    private static volatile Long2IntOpenHashMap lit = new Long2IntOpenHashMap();
    /** Lamps put out while the server's light of a chunk near them comes in. */
    private static final Long2IntOpenHashMap AWAY = new Long2IntOpenHashMap();

    private Glow() {}

    /** Light of this place's lamp, 0..15. */
    public static int at(long place) {
        Long2IntOpenHashMap now = lit;
        return now.isEmpty() ? 0 : now.get(place);
    }

    /** The world is another one now, its light engine with it. */
    static void forget() {
        lit = new Long2IntOpenHashMap();
        AWAY.clear();
    }

    /**
     * The server's light of a chunk is about to take the place of the client's, and it knows no lamps: what they gave would be gone there, and stay for
     * good in the chunks beside it. So lamps whose light may cross this chunk go out before, and {@link #back} lights them again once all chunks of the frame are in:
     * over a town that a wave rebuilds, chunks side by side come by the dozen, and each lamp went out and on again for every one round it.
     */
    public static void away(ClientLevel level, int chunkX, int chunkZ) {
        if (lit.isEmpty()) return;
        out(level, e -> {
            if (!reaches(BlockPos.getX(e.getLongKey()), BlockPos.getZ(e.getLongKey()), e.getIntValue(), chunkX, chunkZ)) return false;
            AWAY.put(e.getLongKey(), e.getIntValue());
            return true;
        });
    }

    /** These lamps go out, and their light with them. */
    private static void out(ClientLevel level, Predicate<Long2IntMap.Entry> which) {
        Long2IntOpenHashMap stay = lit.clone();
        var gone = new LongArrayList();
        stay.long2IntEntrySet().removeIf(e -> which.test(e) && gone.add(e.getLongKey()));
        if (gone.isEmpty()) return;
        lit = stay;
        gone.forEach(p -> level.getLightEngine().checkBlock(BlockPos.of(p)));
        level.getLightEngine().runLightUpdates();
    }

    /** Whether a lamp's light, one less a block along the axes, may come into a chunk. */
    static boolean reaches(int x, int z, int light, int chunkX, int chunkZ) {
        int x0 = chunkX << 4, z0 = chunkZ << 4;
        return Math.max(0, Math.max(x0 - x, x - x0 - 15)) + Math.max(0, Math.max(z0 - z, z - z0 - 15)) < light;
    }

    /** The server's light of this frame's chunks is with the engine, which takes it in at the end of a run. */
    public static void back(ClientLevel level) {
        if (AWAY.isEmpty()) return;
        level.getLightEngine().runLightUpdates();
        Long2IntOpenHashMap all = lit.clone();
        all.putAll(AWAY);
        lit = all;
        for (long p : AWAY.keySet()) level.getLightEngine().checkBlock(BlockPos.of(p));
        AWAY.clear();
    }

    /** The chunk goes, and its lamps' light must not stay in the chunks beside it. */
    static void unload(ClientLevel level, int chunkX, int chunkZ) {
        out(level, e -> BlockPos.getX(e.getLongKey()) >> 4 == chunkX && BlockPos.getZ(e.getLongKey()) >> 4 == chunkZ);
    }

    /** @param clock ticks of the client, which stand with a pause only */
    static void tick(ClientLevel level, long clock) {
        // light that came in outside a frame
        back(level);
        if (clock % EVERY != 0) return;
        var wanted = new Long2IntOpenHashMap();
        // a place stays the lamp's while it is good: light that jumps from block to block flickers
        var cells = new Long2LongOpenHashMap();
        Long2IntOpenHashMap now = lit.clone();
        now.keySet().forEach(p -> cells.put(cell(BlockPos.getX(p), BlockPos.getY(p), BlockPos.getZ(p)), p));
        Scene.lasting((x, y, z, radius, r, g, b) -> {
            int light = level(radius, Math.max(r, Math.max(g, b)));
            if (light == 0) return;
            BlockPos at = BlockPos.containing(x, y, z);
            long cell = cell(at.getX(), at.getY(), at.getZ());
            long place = cells.containsKey(cell) && open(level, BlockPos.of(cells.get(cell))) ? cells.get(cell) : free(level, at);
            if (place == Long.MIN_VALUE) return;
            cells.put(cell, place);
            wanted.mergeInt(place, light, Math::max);
        });
        var changed = new LongArrayList();
        for (long p : now.keySet()) if (!wanted.containsKey(p)) wanted.put(p, 0);
        for (var e : wanted.long2IntEntrySet()) {
            if (changed.size() >= CHANGES) break;
            long p = e.getLongKey();
            int was = now.get(p), next = toward(was, e.getIntValue());
            if (next == was) continue;
            if (next == 0) now.remove(p);
            else now.put(p, next);
            changed.add(p);
        }
        if (!changed.isEmpty()) lit = now;
        for (long p : changed) level.getLightEngine().checkBlock(BlockPos.of(p));
    }

    /** The game's light loses one a block: a lamp gets as many as its own light, falling with the square, is seen for. */
    static int level(double radius, double bright) {
        return Mth.clamp((int) Math.round(radius * Math.sqrt(Math.max(0, bright) / SEEN)), 0, 15);
    }

    /** The next light of a lamp on its way to the wanted one; out goes to the end. */
    static int toward(int now, int wanted) {
        int far = Math.abs(wanted - now);
        if (far < (wanted == 0 ? 1 : STEP)) return now;
        return far < RAMP + STEP ? wanted : now + (wanted > now ? RAMP : -RAMP);
    }

    private static long cell(int x, int y, int z) {
        return BlockPos.asLong(Math.floorDiv(x, CELL), Math.floorDiv(y, CELL), Math.floorDiv(z, CELL));
    }

    /** The place itself, or one beside it: light does not leave a full block. */
    private static long free(ClientLevel level, BlockPos at) {
        if (open(level, at)) return at.asLong();
        for (Direction d : new Direction[]{Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST}) if (open(level, at.relative(d))) return at.relative(d).asLong();
        return Long.MIN_VALUE;
    }

    private static boolean open(ClientLevel level, BlockPos at) {
        return level.isLoaded(at) && !level.getBlockState(at).isSolidRender(level, at);
    }
}
