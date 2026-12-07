package ua.zentix.incoming.nuclear.world;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;

/** Durable scan cursor and unconfirmed chunks. A cursor alone can run ahead of vanilla chunk saves. */
final class RuinProgress extends SavedData {
    static final class Pass {
        long cursor;
        /** Positions of the last built layout ({@code RuinSettle}); -1: not built yet. */
        long total = -1;
        boolean complete;
        final LongOpenHashSet pending = new LongOpenHashSet();
    }

    private final Map<Integer, Pass> passes = new HashMap<>();

    static RuinProgress get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(RuinProgress::new, RuinProgress::load, null), "incoming_ruin_settle");
    }

    Pass pass(int id) {
        return passes.computeIfAbsent(id, ignored -> new Pass());
    }

    /** Detonation {@code id}'s pass, or null if none was ever started (does not create one). */
    @org.jetbrains.annotations.Nullable
    Pass passIfPresent(int id) {
        return passes.get(id);
    }

    static RuinProgress load(CompoundTag tag, HolderLookup.Provider registries) {
        RuinProgress progress = new RuinProgress();
        for (String key : tag.getAllKeys()) {
            if (!tag.contains(key, Tag.TAG_COMPOUND)) continue;
            CompoundTag saved = tag.getCompound(key);
            Pass p = progress.pass(Integer.parseInt(key));
            // Early development builds used a north-to-south cursor. Restart that scan safely;
            // storage scar marks make revisiting completed positions harmless.
            // 3.10.4 and earlier counted every position of the circle; the layout now holds only region files on disk, so
            // that cursor would skip unscanned chunks: restart the pass (repeats are harmless, see above)
            p.cursor = saved.getBoolean("radial") && saved.getBoolean("on_disk") ? Math.max(0, saved.getLong("cursor")) : 0;
            p.complete = saved.getBoolean("radial") && saved.getBoolean("complete");
            p.pending.addAll(new LongOpenHashSet(saved.getLongArray("pending")));
            p.total = saved.contains("total") ? saved.getLong("total") : -1;
        }
        return progress;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        passes.forEach((id, p) -> {
            CompoundTag saved = new CompoundTag();
            saved.putLong("cursor", p.cursor);
            saved.putBoolean("radial", true);
            saved.putBoolean("on_disk", true);
            saved.putBoolean("complete", p.complete);
            saved.putLongArray("pending", p.pending.toLongArray());
            saved.putLong("total", p.total);
            tag.put(Integer.toString(id), saved);
        });
        return tag;
    }
}
