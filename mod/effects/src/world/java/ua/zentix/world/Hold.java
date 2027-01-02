package ua.zentix.world;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import ua.zentix.base.Base;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.WorldRules;
import ua.zentix.laws.core.At;
import ua.zentix.laws.core.Line;
import ua.zentix.laws.run.Run;

/**
 * What loses its hold in one world without a burst: blocks another law has taken, and what fire or water has left of others. Gathered over a tick and told at its end, when the world shows what has gone. What is left of a block is a
 * rule of the engine's, one for all of a chunk, so its record keeps it. Server thread.
 */
final class Hold {
    /** Of its strength: with more than this left nothing gives way, so nobody is asked (the margin with which things stand, as today's falls have it). The engine knows it all the same, for a blow that comes. */
    private static final float ASKS = .75f;
    /** Ticks: how often it is looked through for blocks that are others now. */
    private static final int TIDY = 1200;

    /** By place, the block it was and its share. */
    private record Left(int code, float share) {}

    private final ServerLevel level;
    private final Names names;
    private final LevelLaws of;
    /** By who did it; the first in a tick first. */
    private final Map<Cause, Set<Long>> taken = new LinkedHashMap<>(), burnt = new LinkedHashMap<>(), asked = new LinkedHashMap<>();
    private final Map<Long, Map<Long, Left>> weak = new HashMap<>();
    /** Chunks whose rule says something else than {@link #weak}, and whose doing it was. */
    private final Map<Long, Cause> news = new TreeMap<>();
    private int ticks;

    Hold(ServerLevel level, Names names, LevelLaws of) {
        this.level = level;
        this.names = names;
        this.of = of;
        for (long d : of.engine.ruling()) {
            var all = Run.weak(of.engine.rule(d));
            if (all != null) all.forEach((at, l) -> weak.computeIfAbsent(At.chunk(at), c -> new TreeMap<>()).put(at, new Left(l.getKey(), l.getValue())));
        }
    }

    /** One name for all that a cause does here, as long as it goes on: a fire takes blocks for an hour. */
    private record Named(long deed, int last) {}

    private final Map<UUID, Named> named = new HashMap<>();
    /** Ticks: a name nobody has used for so long may be forgotten ({@link Deeds#forget}), so another is made well before. */
    private static final int KEPT = 6000;

    private long deed(Cause cause, long at) {
        Named n = named.get(cause.event());
        if (n == null || ticks - n.last > KEPT) n = new Named(of.voice.deed(LawsOf.spot(level, pos(at)), LawsOf.cause(level, cause)), ticks);
        named.put(cause.event(), new Named(n.deed, ticks));
        return n.deed;
    }

    private static long at(BlockPos p) {
        return At.of(p.getX(), p.getY(), p.getZ());
    }

    private static BlockPos pos(long at) {
        return new BlockPos(At.x(at), At.y(at), At.z(at));
    }

    /** @param slow bit by bit, as by a fire */
    void took(Collection<BlockPos> at, Cause cause, boolean slow) {
        // who wants nothing to come down has nothing judged
        if (at.isEmpty() || !cause.may().breaks()) return;
        for (BlockPos p : at) {
            long n = at(p);
            if (cause.may().falls()) (slow ? burnt : taken).computeIfAbsent(cause, c -> new TreeSet<>()).add(n);
            Map<Long, Left> here = weak.get(At.chunk(n));
            if (here != null && here.remove(n) != null) news.put(At.chunk(n), cause);
        }
    }

    void weakened(BlockPos p, float left, Cause cause) {
        long n = at(p), c = At.chunk(n);
        weak.computeIfAbsent(c, k -> new TreeMap<>()).put(n, new Left(names.of(level.getBlockState(p)), left));
        news.put(c, cause);
        if (left <= ASKS && cause.may().breaks() && cause.may().falls()) asked.computeIfAbsent(cause, k -> new TreeSet<>()).add(n);
    }

    /** Something is under way from now on: it finds all as weak as it is. */
    void begins() {
        rules();
    }

    /** At the end of a tick, before the engine hears that it is over. */
    void tick() {
        if (++ticks % TIDY == 0) tidy();
        if (!taken.isEmpty() || !burnt.isEmpty() || !asked.isEmpty()) {
            Map<Cause, Set<Long>> gone = new LinkedHashMap<>(taken), slow = new LinkedHashMap<>(burnt), ask = new LinkedHashMap<>(asked);
            taken.clear();
            burnt.clear();
            asked.clear();
            gone.forEach((c, l) -> of.hear(new Line.Give(0, Run.took(deed(c, l.iterator().next()), array(l), false))));
            slow.forEach((c, l) -> of.hear(new Line.Give(0, Run.took(deed(c, l.iterator().next()), array(l), true))));
            long in = Run.next(of.engine.world() + 1);
            ask.forEach((c, l) -> of.hear(new Line.Give(in, Run.asks(deed(c, l.iterator().next()), array(l)))));
        }
        if (of.goes()) rules();
    }

    /** The world is being saved: what is at rest is told too, for the fire tells only what is new. */
    void saved() {
        rules();
    }

    private void rules() {
        if (news.isEmpty()) return;
        Map<Long, Cause> all = new TreeMap<>(news);
        news.clear();
        all.forEach((c, cause) -> {
            Map<Long, Left> here = weak.getOrDefault(c, Map.of());
            if (here.isEmpty()) weak.remove(c);
            int k = 0;
            int[] code = new int[here.size()];
            float[] share = new float[code.length];
            for (Left l : here.values()) {
                code[k] = l.code;
                share[k++] = l.share;
            }
            of.rule(new Line.Rule(number(c), k == 0 ? null : Run.weak(deed(cause, here.keySet().iterator().next()), array(here.keySet()), code, share)));
        });
    }

    /** A rule holds in the name of a deed, and this one in nobody's: the number of its chunk, mixed so that it meets no other. */
    private static long number(long chunk) {
        long v = (chunk ^ 0x5765616B5765616BL) * 0x9E3779B97F4A7C15L;
        return v ^ v >>> 32;
    }

    /** What fell, or was built over, is no longer weak. Of chunks in memory: what is away stands as it was. */
    private void tidy() {
        named.values().removeIf(n -> ticks - n.last > KEPT);
        weak.forEach((c, here) -> {
            LevelChunk in = level.getChunkSource().getChunkNow(At.cx(c), At.cz(c));
            if (in != null && here.entrySet().removeIf(e -> names.of(in.getBlockState(pos(e.getKey()))) != e.getValue().code)) news.putIfAbsent(c, Cause.of(Base.id("weak"), null, null, WorldRules.ALL));
        });
    }

    /** For tests: what is left of that block, 1 if nobody has said anything. */
    float left(BlockPos p) {
        Left l = weak.getOrDefault(At.chunk(at(p)), Map.of()).get(at(p));
        return l == null ? 1 : l.share;
    }

    private static long[] array(Collection<Long> l) {
        return l.stream().mapToLong(v -> v).toArray();
    }
}
