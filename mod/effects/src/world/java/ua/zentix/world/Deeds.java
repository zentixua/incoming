package ua.zentix.world;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.Base;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.WorldRules;
import ua.zentix.laws.said.Voice;

/**
 * Whose doing each deed is, for as long as anything of it goes on, over a start too: the engine knows a deed by a number, the game's claims, drops and blame by its {@link Cause}, a mod by what it has said in the
 * language. {@link #sure} before a line that names the number is. Any thread.
 */
final class Deeds implements AutoCloseable {
    /** What of our causes has no word in the language is data of ours. */
    static final String GLASS = Base.ID + ":glass", RUBBLE = Base.ID + ":rubble";

    /** @param spoken as the mod has it, and {@code said} what it was given with */
    private record Of(Cause cause, ua.zentix.laws.v1.Cause spoken, byte[] said) {
        boolean waits(long tick) {
            return said.length > 0 && Voice.waits(said, tick);
        }
    }

    private final Ledger file;
    /** Entries at the start, the same deed said anew among them. */
    private final int lines;
    private final Map<Long, Of> of = new HashMap<>();
    /** What did it, which the language has no word for, by the event: from the moment a cause is made until it is given. */
    private final Map<UUID, EntityType<?>> doers = new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<UUID, EntityType<?>> eldest) {
            return size() > 4096;
        }
    };

    Deeds(Path at) {
        file = new Ledger(at);
        List<CompoundTag> found = file.found();
        lines = found.size();
        for (CompoundTag tag : found)
            Cause.CODEC.parse(NbtOps.INSTANCE, tag.get("cause")).resultOrPartial().ifPresent(c -> {
                byte[] said = tag.getByteArray("said");
                ua.zentix.laws.v1.Cause by = words(said);
                // another version may have said it in a way this one cannot read, or not at all: whose it is stands beside it, and its words alone are gone
                of.put(tag.getLong("deed"), new Of(c, by != null ? by : spoken(c), by != null ? said : NONE));
            });
    }

    private static final byte[] NONE = {};

    private static ua.zentix.laws.v1.@Nullable Cause words(byte[] said) {
        if (said.length == 0) return null;
        try {
            return Voice.cause(said);
        } catch (java.io.UncheckedIOException e) {
            Base.LOG.warn("What a deed was given with cannot be read: {}", e.toString());
            return null;
        }
    }

    /** @return false: that number is another's */
    synchronized boolean keep(long deed, ua.zentix.laws.v1.Cause by, byte[] said) {
        if (of.containsKey(deed)) return false;
        put(deed, new Of(ours(by, doers.get(by.id())), by, said));
        return true;
    }

    synchronized void change(long deed, byte[] said) {
        Of o = of.get(deed);
        put(deed, new Of(o.cause, o.spoken, said));
    }

    private void put(long n, Of o) {
        of.put(n, o);
        file.add(tag(n, o));
    }

    synchronized Cause cause(long deed) {
        Of o = of.get(deed);
        if (o == null) throw new IllegalStateException("deed " + deed + " was never given");
        return o.cause;
    }

    /** For the game; of one that has been forgotten, as it was said. */
    synchronized Cause ours(long deed, ua.zentix.laws.v1.Cause by) {
        Of o = of.get(deed);
        return o != null ? o.cause : ours(by, null);
    }

    /** Over for so long that nobody asks whose they were: what remembers them longest is the answer to "why", five minutes. The file is made anew at the next start. */
    synchronized void forget(Set<Long> still, long tick) {
        for (long n : still) over.remove(n);
        of.entrySet().removeIf(e -> !still.contains(e.getKey()) && over.computeIfAbsent(e.getKey(), k -> tick) < tick - 12_000 && !e.getValue().waits(tick));
        over.keySet().retainAll(of.keySet());
    }

    private final Map<Long, Long> over = new HashMap<>();

    synchronized ua.zentix.laws.v1.Cause spoken(long deed) {
        Of o = of.get(deed);
        return o == null ? ua.zentix.laws.v1.Cause.of("world", new UUID(0, deed), null) : o.spoken;
    }

    /** All that was said of deeds that may still go on. */
    synchronized List<byte[]> said() {
        List<byte[]> l = new ArrayList<>();
        for (Of o : of.values()) if (o.said.length > 0) l.add(o.said);
        return l;
    }

    // ---- a cause of ours in the language, and back ----

    synchronized ua.zentix.laws.v1.Cause speaks(Cause c) {
        if (c.by() != null) doers.put(c.event(), c.by());
        return spoken(c);
    }

    private static ua.zentix.laws.v1.Cause spoken(Cause c) {
        ua.zentix.laws.v1.Cause s = ua.zentix.laws.v1.Cause.of(c.origin().toString(), c.event(), c.player());
        WorldRules may = c.may();
        if (!may.breaks()) s = s.spares("blocks");
        if (!may.glass()) s = s.spares(GLASS);
        if (!may.burns()) s = s.spares("fire");
        if (!may.rubbleStays()) s = s.spares(RUBBLE);
        return may.falls() ? s : s.spares("falls");
    }

    private static Cause ours(ua.zentix.laws.v1.Cause c, @Nullable EntityType<?> by) {
        return new Cause(c.id(), origin(c.mod()), c.player(), by, new WorldRules(c.may("blocks"), c.may(GLASS), c.may("fire"), c.may(RUBBLE), c.may("falls")));
    }

    /** A mod says its own id, or a name of its own in it. */
    private static ResourceLocation origin(String mod) {
        ResourceLocation id = mod.indexOf(':') < 0 ? ResourceLocation.tryBuild(mod, "mod") : ResourceLocation.tryParse(mod);
        if (id == null) throw new IllegalArgumentException("a cause names the mod by its id, and this is none: " + mod);
        return id;
    }

    /** At the start of a world: all others are over and nobody will ask for them. */
    synchronized void keep(Set<Long> still, long tick) {
        of.entrySet().removeIf(e -> !still.contains(e.getKey()) && !e.getValue().waits(tick));
        if (of.size() == lines) return;
        List<CompoundTag> left = new ArrayList<>();
        of.forEach((n, o) -> left.add(tag(n, o)));
        file.replace(left);
    }

    private static CompoundTag tag(long n, Of o) {
        CompoundTag tag = new CompoundTag();
        tag.putLong("deed", n);
        tag.put("cause", Cause.CODEC.encodeStart(NbtOps.INSTANCE, o.cause).getOrThrow());
        tag.putByteArray("said", o.said);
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
