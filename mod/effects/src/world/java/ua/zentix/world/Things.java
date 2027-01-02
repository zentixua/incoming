package ua.zentix.world;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import org.jetbrains.annotations.Nullable;
import ua.zentix.laws.core.At;
import ua.zentix.laws.core.Unsaved;

/**
 * What the blocks we broke have dropped, over a cut of the power. The game saves what lies about apart from the blocks; each copy is marked as a chunk is ({@link Stamp}), and after a cut what dropped later than the
 * copy that is there drops once more. So nothing is lost and nothing lies there twice. What a player had picked up by then the game has forgotten with him, as it always does.
 */
final class Things implements Lies, Keeper {
    private final LevelLaws of;
    /** Which copy is on the disk, of chunks whose entities are in memory. */
    private final Map<Long, Long> onDisk = new ConcurrentHashMap<>();
    /** Where something has to drop once more, as soon as the chunk is there. */
    private final Map<Long, List<Unsaved.Op>> again = new ConcurrentHashMap<>();
    /** Of which chunks the engine knows which copy is there. */
    private final Set<Long> told = new HashSet<>();
    /** Chunks that have left memory since the last saving: what lies about there goes some ticks after the blocks. */
    private final Set<Long> gone = new HashSet<>();

    Things(LevelLaws of) {
        this.of = of;
    }

    @Override
    public boolean concerns(ChunkPos at) {
        return of.journal.unsaved.lies(LevelLaws.chunk(at));
    }

    @Override
    public void saving(ChunkPos at, CompoundTag things) {
        if (of.closed()) return;
        long n = LevelLaws.chunk(at);
        long stamp;
        if (again.containsKey(n)) {
            // what has to drop is not in it yet: it says no more than the copy that is there
            stamp = onDisk.getOrDefault(n, 0L);
            Stamp.as(things, stamp);
        } else if (of.goes() || concerns(at)) {
            // until this one is written the older one is there, and a cut may leave it so
            if (told.add(n) || !of.journal.unsaved.lies(n)) of.journal.saving(n, onDisk.getOrDefault(n, 0L), true);
            stamp = Stamp.mark(things);
            of.journal.saving(n, stamp, true);
        } else {
            // it has no mark, as all the game's own
            onDisk.put(n, 0L);
            return;
        }
        onDisk.put(n, stamp);
    }

    @Override
    public void read(ChunkPos at, @Nullable CompoundTag things) {
        long n = LevelLaws.chunk(at), stamp = things == null ? 0 : Stamp.of(things);
        onDisk.put(n, stamp);
        List<Unsaved.Op> ops = of.journal.unsaved.dropped(n, stamp);
        if (ops != null && !ops.isEmpty()) again.put(n, ops);
    }

    @Override
    public void unmarked(ChunkPos at) {
        onDisk.put(LevelLaws.chunk(at), 0L);
    }

    /** All that had dropped when this copy was made is in the log before the copy is there. */
    @Override
    public void writing(ChunkPos at, CompoundTag things) {
        of.writing(at, things);
    }

    @Override
    public void written(ChunkPos at, CompoundTag things) {}

    @Override
    public CompoundTag read(CompoundTag chunk) {
        return chunk;
    }

    void unloaded(long chunk) {
        told.remove(chunk);
        gone.add(chunk);
    }

    /** Whether something may drop there: what lies there is in memory, and the engine knows which copy of it is on the disk. */
    boolean ready(long chunk) {
        ServerLevel level = of.level;
        if (again.containsKey(chunk) || !level.areEntitiesLoaded(ChunkPos.asLong(At.cx(chunk), At.cz(chunk)))) return false;
        // told, and not forgotten since
        if (told.contains(chunk) && of.journal.unsaved.lies(chunk)) return true;
        of.journal.saving(chunk, onDisk.getOrDefault(chunk, 0L), true);
        told.add(chunk);
        return true;
    }

    /** Nothing goes on: what the engine was told of it may be let go. */
    void forget() {
        told.clear();
    }

    void again() {
        if (again.isEmpty()) return;
        for (long n : Set.copyOf(again.keySet())) {
            if (!of.hand.near(n) || !of.level.areEntitiesLoaded(ChunkPos.asLong(At.cx(n), At.cz(n)))) continue;
            // one whose land was changed without us may stand there again; that is known once it is in memory
            if (again.get(n).stream().anyMatch(o -> of.ours(At.chunk(o.from())) == null)) continue;
            for (Unsaved.Op o : again.remove(n)) if (of.ours(At.chunk(o.from()))) {
                if (o.bits()) of.hand.bits(o.at(), o.value()); else of.hand.drops(o.at(), o.value());
            }
        }
    }

    long mark(long chunk) {
        return onDisk.getOrDefault(chunk, 0L);
    }

    /** For the measurement. */
    int copies() {
        return onDisk.size();
    }

    /** With the game's own saving: what was before the copies that are sure is not needed any more. */
    void saved() {
        Map<Long, Long> there = new HashMap<>(onDisk);
        gone.removeIf(n -> {
            if (!of.there(n)) {
                if (of.level.areEntitiesLoaded(ChunkPos.asLong(At.cx(n), At.cz(n)))) return false;
                // where nothing lies the game does not read again, so nobody would say which copy that was
                if (!(of.level.entityManager.permanentStorage instanceof Lies.Holder h && h.zentix$unread(ChunkPos.asLong(At.cx(n), At.cz(n))))) onDisk.remove(n);
            }
            return true;
        });
        of.storage().synchronize(true).thenRun(() -> there.forEach((n, stamp) -> of.journal.unsaved.saved(n, stamp, true)));
    }
}
