package ua.zentix.destruction.game;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import ua.zentix.base.api.BlockFacts;
import ua.zentix.base.api.BlockWindow;
import ua.zentix.base.api.BlockWriter;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Load;
import ua.zentix.base.api.Material;
import ua.zentix.base.api.WorkBudget;
import ua.zentix.destruction.DestructionMod;
import ua.zentix.destruction.api.Destruction;
import ua.zentix.destruction.api.Support;
import ua.zentix.destruction.law.Break;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Frame;
import ua.zentix.destruction.law.Removals;
import ua.zentix.destruction.law.Stuff;

/**
 * Glass far from a blast, where nothing else breaks: chunk by chunk from the middle outwards, as the wave comes to it. Only glass the street air
 * touches: a window, a shop front, a greenhouse, not a tank in a cellar. What it alone held falls, a roof on glass walls; the house it was a window of is not judged by it.
 */
public final class Panes {
    private static final Logger LOG = LogUtils.getLogger();
    /** Blocks from a pane to open sky, along its face's way: under a balcony is still the street. */
    private static final int STREET = 8;
    /** Panes written in one unit. */
    private static final int PORTION = 48;
    /** Ticks the glass found in a chunk serves other sweeps: a salvo asks for the same streets. */
    private static final int FRESH = 40;
    /** Places without a chunk in memory passed over in one unit: a strong charge reaches over kilometres, of which little is there. */
    private static final int PASSED = 256;

    /** @param sky by {@link Direction#ordinal}: the street is on this side */
    private record Pane(int x, int y, int z, int sky) {}

    /** Glass of a chunk, that of its neighbours close by, which may hold the same roof, and what stood round it. */
    private record Glass(Pane[] panes, int[][] beside, BlockWindow window, Cells cells) {}

    private record Found(long until, @Nullable CompletableFuture<Glass> glass) {}

    private record Broken(long tick, BlockPos at, BlockState was) {}

    /** @param holds whether something is held by this glass, that of the neighbours that goes too counted in, and by nothing else */
    private record Went(List<Broken> list, boolean holds) {}

    private static final class Look {
        /** Of its chunk. */
        final long key;
        final CompletableFuture<Went> broken;
        List<Broken> list = List.of();
        int written;

        Look(long key, CompletableFuture<Went> broken) {
            this.key = key;
            this.broken = broken;
        }

        /** Tick of its next pane; all gone: at once, to ask what it held. */
        long due() {
            return written < list.size() ? list.get(written).tick : Long.MIN_VALUE;
        }
    }

    private static final class Sweep {
        final ServerLevel level;
        final Load.Field field;
        final Cause cause;
        final BlockWriter writer;
        final long began;
        final int cx, cz;
        /** Those whose law still counts, and those that wait for the wave, the next one first. */
        final List<Look> looks = new ArrayList<>();
        final PriorityQueue<Look> waits = new PriorityQueue<>(Comparator.comparingLong(Look::due));
        /** What it breaks, by chunk, and the chunks whose glass holds something: a roof may stand on the glass of two, and the last to go asks for it. */
        final Long2ObjectOpenHashMap<List<Broken>> broke = new Long2ObjectOpenHashMap<>();
        final LongOpenHashSet holds = new LongOpenHashSet();
        /** The square of chunks round the middle that is looked through, and how far along it. */
        int ring, along;

        Sweep(ServerLevel level, Load.Field field, Cause cause) {
            this.level = level;
            this.field = field;
            this.cause = cause;
            writer = BlockWriter.of(level, cause);
            began = level.getGameTime();
            BlockPos m = BlockPos.containing(field.middle());
            cx = m.getX() >> 4;
            cz = m.getZ() >> 4;
        }

        boolean over() {
            return ring * 16 > field.reach() + 24;
        }

        /** The next chunk within reach that is in memory, from the middle outwards; null: none among the next places. */
        @Nullable ChunkPos next() {
            for (int k = 0; k < PASSED && !over(); k++) {
                int side = Math.max(1, 2 * ring), a = along % side - ring, x = switch (along / side) {
                    case 0 -> a;
                    case 1 -> ring;
                    case 2 -> -a;
                    default -> -ring;
                }, z = switch (along / side) {
                    case 0 -> -ring;
                    case 1 -> a;
                    case 2 -> ring;
                    default -> -a;
                };
                if (++along >= Math.max(1, 8 * ring)) {
                    ring++;
                    along = 0;
                }
                if (16 * Math.sqrt(x * x + z * z) <= field.reach() + 24 && level.getChunkSource().getChunkNow(cx + x, cz + z) != null) return new ChunkPos(cx + x, cz + z);
            }
            return null;
        }
    }

    private final List<Sweep> all = new ArrayList<>();
    private final Map<ServerLevel, Long2ObjectOpenHashMap<Found>> found = new IdentityHashMap<>();
    private int turn;
    private long cleared;
    /** Chunks whose law counts, at most: enough for the shared threads till the next tick, few enough shots of the world. */
    private static final int RUNNING = 128;
    private final List<CompletableFuture<?>> running = new ArrayList<>();

    public void sweep(ServerLevel level, Load.Field field, Cause cause) {
        all.add(new Sweep(level, field, cause));
    }

    public void forget(ServerLevel level) {
        all.removeIf(s -> s.level == level);
        found.remove(level);
    }

    /** A unit of the lane: one chunk looked at, or a portion of glass broken. */
    public boolean unit() {
        if (all.isEmpty()) {
            found.clear();
            return false;
        }
        // a sweep over kilometres lasts for seconds: shots of the world nobody will ask for again are not kept till its end
        long now = all.getFirst().level.getGameTime();
        if (Math.abs(now - cleared) > FRESH) {
            cleared = now;
            for (var of : found.entrySet()) of.getValue().values().removeIf(f -> f.until < of.getKey().getGameTime());
        }
        for (int i = all.size(); i > 0 && !all.isEmpty(); i--) {
            Sweep s = all.get(Math.floorMod(turn++, all.size()));
            if (work(s)) return true;
            if (s.looks.isEmpty() && s.waits.isEmpty() && s.over()) {
                all.remove(s);
                var known = found.get(s.level);
                if (known != null) known.values().removeIf(f -> f.until < s.level.getGameTime());
            }
        }
        return false;
    }

    private boolean work(Sweep s) {
        for (int i = 0; i < s.looks.size(); i++) {
            Look l = s.looks.get(i);
            if (l.broken.isCompletedExceptionally()) {
                LOG.error("Glass of a chunk round {} is left: its law has failed", s.field.middle(), l.broken.exceptionNow());
                s.looks.remove(i);
                return true;
            }
            if (!l.broken.isDone()) continue;
            Went went = l.broken.join();
            s.looks.remove(i);
            l.list = went.list;
            s.broke.put(l.key, l.list);
            if (went.holds) s.holds.add(l.key);
            if (!l.list.isEmpty()) s.waits.add(l);
            return true;
        }
        Look l = s.waits.peek();
        if (l != null && l.due() <= s.level.getGameTime()) {
            s.waits.poll();
            if (l.written >= l.list.size()) {
                unheld(s, l.key, l.list);
                return true;
            }
            // looked at again by the next wave: this glass is going
            var known = found.get(s.level);
            if (known != null) known.remove(l.key);
            write(s, l, l.list);
            s.waits.add(l);
            return true;
        }
        if (s.over() || !free()) return false;
        ChunkPos c = s.next();
        CompletableFuture<Glass> glass = c == null ? null : glass(s.level, c.x, c.z);
        if (glass != null) {
            boolean falls = s.cause.may().breaks() && s.cause.may().falls(), told = Support.of(s.level) != null;
            // at once behind the look and not in the tick after it: far off a town of hundreds of chunks meets the wave within a second.
            CompletableFuture<Went> broken = glass.thenCompose(g -> WorkBudget.background("glass", () -> breaks(g, s.field, s.began, falls, told)));
            s.looks.add(new Look(c.toLong(), broken));
            running.add(broken);
        }
        return true;
    }

    private boolean free() {
        running.removeIf(CompletableFuture::isDone);
        return running.size() < RUNNING;
    }

    // ---- where the glass is ----

    private @Nullable CompletableFuture<Glass> glass(ServerLevel level, int cx, int cz) {
        var known = found.computeIfAbsent(level, l -> new Long2ObjectOpenHashMap<>());
        long key = ChunkPos.asLong(cx, cz), now = level.getGameTime();
        Found f = known.get(key);
        if (f == null || f.until < now) known.put(key, f = new Found(now + FRESH, look(level, cx, cz)));
        return f.glass;
    }

    private static @Nullable CompletableFuture<Glass> look(ServerLevel level, int cx, int cz) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
        if (chunk == null) return null;
        List<Integer> has = new ArrayList<>();
        LevelChunkSection[] sections = chunk.getSections();
        for (int i = 0; i < sections.length; i++) if (!sections[i].hasOnlyAir() && sections[i].maybeHas(Panes::glass)) has.add(chunk.getSectionYFromSectionIndex(i));
        if (has.isEmpty()) return null;
        int x0 = cx << 4, z0 = cz << 4, side = 16 + 2 * STREET;
        int[] top = new int[side * side];
        for (int x = 0; x < side; x++) for (int z = 0; z < side; z++) {
            LevelChunk c = level.getChunkSource().getChunkNow(x0 + x - STREET >> 4, z0 + z - STREET >> 4);
            top[x * side + z] = c == null ? Integer.MAX_VALUE : c.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x0 + x - STREET & 15, z0 + z - STREET & 15);
        }
        BoundingBox box = new BoundingBox(x0 - STREET, (has.getFirst() << 4) - STREET, z0 - STREET, x0 + 15 + STREET, (has.getLast() << 4) + 15 + STREET, z0 + 15 + STREET);
        BlockWindow window = BlockWindow.shot(level, box);
        Cells worn = Destruction.cracked(level, box, Destruction.cells(window));
        return WorkBudget.background("glass", () -> {
            Cells cells = worn;
            List<Pane> out = new ArrayList<>();
            for (int s : has) for (int y = s << 4; y < (s << 4) + 16; y++) for (int z = z0; z < z0 + 16; z++) for (int x = x0; x < x0 + 16; x++) {
                if (!glass(window.at(x, y, z))) continue;
                int sky = 0;
                for (Direction d : Direction.values()) if (street(cells, top, x - x0 + STREET, y, z - z0 + STREET, x0 - STREET, z0 - STREET, d)) sky |= 1 << d.ordinal();
                if (sky != 0) out.add(new Pane(x, y, z, sky));
            }
            List<int[]> beside = new ArrayList<>();
            if (!out.isEmpty()) for (int x = x0 - STREET; x < x0 + 16 + STREET; x++) for (int z = z0 - STREET; z < z0 + 16 + STREET; z++) {
                if (x >> 4 == cx && z >> 4 == cz) continue;
                for (int y = (has.getFirst() << 4) - STREET; y < (has.getLast() << 4) + 16 + STREET; y++) if (glass(window.at(x, y, z))) beside.add(new int[]{x, y, z});
            }
            return new Glass(out.toArray(Pane[]::new), beside.toArray(int[][]::new), window, cells);
        });
    }

    private static boolean glass(BlockState s) {
        return !s.isAir() && BlockFacts.of(s).material() == Material.GLASS;
    }

    private static boolean street(Cells cells, int[] top, int x, int y, int z, int ox, int oz, Direction d) {
        int side = 16 + 2 * STREET;
        for (int k = 1; k <= STREET; k++) {
            x += d.getStepX();
            y += d.getStepY();
            z += d.getStepZ();
            if (cells.at(ox + x, y, oz + z).solid()) return false;
            if (y > top[x * side + z]) return true;
        }
        return false;
    }

    // ---- what the wave does to it ----

    /** In the order the wave comes. */
    private static Went breaks(Glass g, Load.Field field, long began, boolean falls, boolean told) {
        List<Broken> out = new ArrayList<>();
        double[] load = new double[3];
        Vec3 m = field.middle();
        for (Pane p : g.panes) {
            double x = p.x + .5, y = p.y + .5, z = p.z + .5;
            if (!field.at(x, y, z, load)) continue;
            double wx = x - m.x, wy = y - m.y, wz = z - m.z, l = Math.max(1e-3, Math.sqrt(wx * wx + wy * wy + wz * wz));
            boolean faces = false;
            for (Direction d : Direction.values()) faces |= (p.sky & 1 << d.ordinal()) != 0 && d.getStepX() * wx + d.getStepY() * wy + d.getStepZ() * wz < -.05 * l;
            // in the lee of its own house nothing reflects: the wave goes by
            long a = faces ? Break.ask(g.cells, p.x, p.y, p.z, load[0], load[1], wx / l, wy / l, wz / l) : Break.ask(g.cells, p.x, p.y, p.z, load[0], load[1], 0, 0, 0);
            if (Break.breaks(a)) out.add(new Broken(began + (long) (load[2] * 20), new BlockPos(p.x, p.y, p.z), g.window.at(p.x, p.y, p.z)));
        }
        out.sort(Comparator.comparingLong(Broken::tick));
        if (out.isEmpty() || !falls) return new Went(out, false);
        Removals r = new Removals();
        for (Broken b : out) r.add(b.at.getX(), b.at.getY(), b.at.getZ(), 0, 0, 0, true, false);
        // the wave takes the neighbours' too: one roof may stand on both
        for (int[] p : g.beside) {
            double wx = p[0] + .5 - m.x, wy = p[1] + .5 - m.y, wz = p[2] + .5 - m.z, l = Math.max(1e-3, Math.sqrt(wx * wx + wy * wy + wz * wz));
            if (field.at(p[0] + .5, p[1] + .5, p[2] + .5, load) && Break.breaks(Break.ask(g.cells, p[0], p[1], p[2], load[0], load[1], wx / l, wy / l, wz / l))) r.add(p[0], p[1], p[2], 0, 0, 0, true, false);
        }
        return new Went(out, rests(g.cells, r) && (told || hangs(g.cells, r)));
    }

    /**
     * Whether something round the glass is joined to nothing that goes down to the ground: a roof on glass walls, a chain between two lamps. A quick look, for almost every
     * window sits in a wall that does.
     */
    private static boolean rests(Cells cells, Removals r) {
        LongOpenHashSet glass = new LongOpenHashSet(), stands = new LongOpenHashSet(), seen = new LongOpenHashSet();
        for (int i = 0; i < r.size; i++) glass.add(BlockPos.asLong(r.x[i], r.y[i], r.z[i]));
        LongArrayList way = new LongArrayList();
        int[] lows = new int[r.size];
        for (int i = 0; i < r.size; i++) {
            lows[i] = r.y[i];
            while (glass.contains(BlockPos.asLong(r.x[i], lows[i] - 1, r.z[i]))) lows[i]--;
        }
        // from the lowest: what goes down past that goes down past the glass of every storey above
        int[] order = IntStream.range(0, r.size).boxed().sorted(Comparator.comparingInt(i -> lows[i])).mapToInt(Integer::intValue).toArray();
        for (int i : order) {
            int low = lows[i];
            for (Direction d : Direction.values()) {
                long from = BlockPos.offset(BlockPos.asLong(r.x[i], r.y[i], r.z[i]), d);
                if (glass.contains(from) || !bears(cells, from)) continue;
                seen.clear();
                way.clear();
                seen.add(from);
                way.add(from);
                boolean down = false;
                while (!way.isEmpty() && !down) {
                    long p = way.removeLong(way.size() - 1);
                    // unknown is land that goes on
                    down = BlockPos.getY(p) < low && ground(cells, p) || stands.contains(p) || cells.at(BlockPos.getX(p), BlockPos.getY(p), BlockPos.getZ(p)) == Stuff.UNKNOWN;
                    // down last, so taken first
                    for (Direction n : DOWN_LAST) {
                        long q = BlockPos.offset(p, n);
                        if (!glass.contains(q) && !seen.contains(q) && bears(cells, q)) {
                            seen.add(q);
                            way.add(q);
                        }
                    }
                }
                if (!down) return true;
                stands.addAll(seen);
            }
        }
        return false;
    }

    /** The same asked in full: what hung there with no help of the glass is let be. */
    private static boolean hangs(Cells cells, Removals r) {
        LongOpenHashSet glass = new LongOpenHashSet();
        int[] at = new int[3 * r.size];
        for (int i = 0; i < r.size; i++) {
            glass.add(BlockPos.asLong(at[3 * i] = r.x[i], at[3 * i + 1] = r.y[i], at[3 * i + 2] = r.z[i]));
        }
        return !Frame.beside((x, y, z) -> glass.contains(BlockPos.asLong(x, y, z)) ? Stuff.AIR : cells.at(x, y, z), cells, (x, y, z) -> true, (x, y, z) -> false, at, null).isEmpty();
    }

    private static final Direction[] DOWN_LAST = {Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST, Direction.DOWN};

    /** What the law of support lets fall: chains, bars and fences too. A torch or a carpet drops by the game's own rule. */
    private static boolean bears(Cells cells, long p) {
        Stuff s = cells.at(BlockPos.getX(p), BlockPos.getY(p), BlockPos.getZ(p));
        return s.solid() || s.form() == Stuff.Form.LOOSE && s.hold().weight() > 0;
    }

    /** What only hangs down past the glass does not stand. */
    private static boolean ground(Cells cells, long p) {
        int x = BlockPos.getX(p), y = BlockPos.getY(p), z = BlockPos.getZ(p);
        return cells.at(x, y, z).natural() && cells.at(x, y - 1, z).natural() && cells.at(x, y - 2, z).natural();
    }

    /** Whether the glass here or beside it holds something. */
    private static boolean near(Sweep s, long key) {
        int cx = ChunkPos.getX(key), cz = ChunkPos.getZ(key);
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) if (s.holds.contains(ChunkPos.asLong(cx + x, cz + z))) return true;
        return false;
    }

    /** What the glass of this chunk and of those round it held comes down, if all of it has gone. */
    private static void unheld(Sweep s, long key, List<Broken> list) {
        int cx = ChunkPos.getX(key), cz = ChunkPos.getZ(key);
        boolean holds = near(s, key);
        // where nothing lives nothing falls: a fall there would call for land that is not in memory
        if (!holds || list.isEmpty() || Support.of(s.level) != null || !s.level.isPositionEntityTicking(list.getFirst().at)) return;
        Map<BlockPos, BlockState> gone = new HashMap<>();
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) for (Broken b : s.broke.getOrDefault(ChunkPos.asLong(cx + x, cz + z), List.of()))
            if (s.level.getChunkSource().getChunkNow(cx + x, cz + z) != null && !s.level.getBlockState(b.at).is(b.was.getBlock())) gone.put(b.at, b.was);
        DestructionMod.falls().at(s.level, list.getFirst().at, s.cause).unheld(gone);
    }

    private static void write(Sweep s, Look l, List<Broken> list) {
        BlockWriter.Portion portion = new BlockWriter.Portion();
        List<BlockState> was = new ArrayList<>();
        long now = s.level.getGameTime();
        while (l.written < list.size() && portion.size() < PORTION && list.get(l.written).tick <= now) {
            Broken b = list.get(l.written++);
            // a chunk that is gone, and glass another wave or a fall has taken, are left
            if (s.level.getChunkSource().getChunkNow(b.at.getX() >> 4, b.at.getZ() >> 4) == null || !s.level.getBlockState(b.at).is(b.was.getBlock())) continue;
            portion.add(b.at, b.was, b.was.getFluidState().createLegacyBlock());
            was.add(b.was);
        }
        if (portion.size() == 0) return;
        List<BlockPos> done = s.writer.set(portion);
        if (done.isEmpty()) return;
        // in the tick it goes: with the glass of another chunk that has gone before, what it held stands on this
        Support by = Support.of(s.level);
        if (by != null && s.cause.may().falls() && near(s, l.key)) by.took(s.level, done, s.cause);
        s.writer.wake(done);
        show(s.level, done, was.getFirst());
    }

    /** Shards and sound of a house front, not of every pane. */
    private static void show(ServerLevel level, List<BlockPos> at, BlockState of) {
        double x = 0, y = 0, z = 0, sx = 0, sy = 0, sz = 0;
        int n = at.size();
        for (BlockPos p : at) {
            x += (p.getX() + .5) / n;
            y += (p.getY() + .5) / n;
            z += (p.getZ() + .5) / n;
        }
        for (BlockPos p : at) {
            sx += Math.abs(p.getX() + .5 - x) / n;
            sy += Math.abs(p.getY() + .5 - y) / n;
            sz += Math.abs(p.getZ() + .5 - z) / n;
        }
        var shards = new BlockParticleOption(ParticleTypes.BLOCK, of);
        for (ServerPlayer p : level.players()) if (p.distanceToSqr(x, y, z) < 96 * 96) level.sendParticles(p, shards, true, x, y, z, Math.min(120, 8 * n), sx + .3, sy + .3, sz + .3, .1);
        level.playSound(null, x, y, z, of.getSoundType(level, at.getFirst(), null).getBreakSound(), SoundSource.BLOCKS, Math.min(4, 1 + n / 8f), .9f + .2f * level.random.nextFloat());
    }
}
