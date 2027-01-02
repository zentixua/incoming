package ua.zentix.world;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import ua.zentix.base.api.Cause;

/**
 * Whose doing each deed is, for as long as anything of it goes on, over a start too: the engine knows a deed by a number, the game's claims, drops and blame by its {@link Cause}. {@link #sure} before a
 * line that names the number is. The number comes from the event's id, so the same event has the same chance each time. Any thread.
 */
final class Deeds implements AutoCloseable {
    private final Ledger file;
    private final Map<Long, Cause> of = new HashMap<>();

    Deeds(Path at) {
        file = new Ledger(at);
        for (CompoundTag tag : file.found()) Cause.CODEC.parse(NbtOps.INSTANCE, tag.get("cause")).resultOrPartial().ifPresent(c -> of.put(tag.getLong("deed"), c));
    }

    synchronized long of(Cause cause) {
        long n = number(cause.event());
        if (of.putIfAbsent(n, cause) == null) file.add(tag(n, cause));
        return n;
    }

    private static long number(UUID event) {
        long v = (event.getMostSignificantBits() ^ Long.rotateLeft(event.getLeastSignificantBits(), 32)) * 0x9E3779B97F4A7C15L;
        // nought is nobody's
        return (v ^ v >>> 31) == 0 ? 1 : v ^ v >>> 31;
    }

    synchronized Cause cause(long deed) {
        Cause c = of.get(deed);
        if (c == null) throw new IllegalStateException("deed " + deed + " was never given");
        return c;
    }

    /** At the start of a world: all others are over and nobody will ask for them. */
    synchronized void keep(Set<Long> still) {
        if (!of.keySet().retainAll(still)) return;
        List<CompoundTag> left = new ArrayList<>();
        of.forEach((n, c) -> left.add(tag(n, c)));
        file.replace(left);
    }

    private static CompoundTag tag(long n, Cause cause) {
        CompoundTag tag = new CompoundTag();
        tag.putLong("deed", n);
        tag.put("cause", Cause.CODEC.encodeStart(NbtOps.INSTANCE, cause).getOrThrow());
        return tag;
    }

    /** For the measurement. */
    synchronized int size() {
        return of.size();
    }

    void sure() {
        file.sure();
    }

    @Override
    public void close() {
        file.close();
    }
}
