package ua.zentix.scene;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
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
    /** Share of a white wall at noon that is still seen at night, where a lamp's light ends (est.). */
    private static final double SEEN = .01;

    private static final Long2IntOpenHashMap LIT = new Long2IntOpenHashMap();

    private Glow() {}

    /** Light of this place's lamp, 0..15. */
    public static int at(long place) {
        return LIT.isEmpty() ? 0 : LIT.get(place);
    }

    /** The world is another one now, its light engine with it. */
    static void forget() {
        LIT.clear();
    }

    static void tick(ClientLevel level) {
        if (level.getGameTime() % EVERY != 0) return;
        var wanted = new Long2IntOpenHashMap();
        // a place stays the lamp's while it is good: light that jumps from block to block flickers
        var cells = new Long2LongOpenHashMap();
        LIT.keySet().forEach(p -> cells.put(cell(BlockPos.getX(p), BlockPos.getY(p), BlockPos.getZ(p)), p));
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
        for (long p : LIT.keySet().toLongArray()) if (!wanted.containsKey(p) && changed.size() < CHANGES) {
            LIT.remove(p);
            changed.add(p);
        }
        for (var e : wanted.long2IntEntrySet()) {
            if (changed.size() >= CHANGES) break;
            if (Math.abs(LIT.get(e.getLongKey()) - e.getIntValue()) < STEP) continue;
            LIT.put(e.getLongKey(), e.getIntValue());
            changed.add(e.getLongKey());
        }
        for (long p : changed) level.getLightEngine().checkBlock(BlockPos.of(p));
    }

    /** The game's light loses one a block: a lamp gets as many as its own light, falling with the square, is seen for. */
    static int level(double radius, double bright) {
        return Mth.clamp((int) Math.round(radius * Math.sqrt(Math.max(0, bright) / SEEN)), 0, 15);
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
