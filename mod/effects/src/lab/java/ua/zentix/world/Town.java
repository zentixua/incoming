package ua.zentix.world;

import com.mojang.authlib.GameProfile;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.util.ReferenceCountUtil;
import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.ChatVisiblity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.Base;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.WorkBudget;
import ua.zentix.base.api.WorldRules;
import ua.zentix.laws.core.At;
import ua.zentix.laws.core.Laws;
import ua.zentix.laws.core.Loose;
import ua.zentix.laws.core.Step;
import ua.zentix.laws.core.Write;
import ua.zentix.laws.run.Run;

/**
 * How soon a town is written when much of it goes at once: a real server on flat ground, houses of nine kinds 28 blocks apart, all in memory, one player, and a wave that comes over them. What goes is
 * made up, seven blocks of ten and three of those back as rubble, so that the writer is measured and no law. In the whole mod, for there the game's saving leaves our work its part of the tick and chunks reach players whole: LAB_TOWN=&lt;houses along a side&gt; ./gradlew :runServer -PserverDir=run/town; the world run/town is made anew. Ends by itself; its lines begin with TOWN.
 * {@code LAB_TOWN_WARM}: so many rows of houses at the far edge go long before the wave: then the server has done this before, as after the first strike of an evening. {@code LAB_TOWN_WARN}: seconds of warning, 90 as it is. {@code LAB_TOWN_LASTS}: ticks over which one house goes, 1. {@code LAB_TOWN_VIEW}: chunks he sees, 16. {@code LAB_TOWN_RAID}: no wave, but so many small charges of 40 blocks each and 30 large ones, within five seconds.
 */
@Mod(Base.ID)
public final class Town {
    private static final int SIDE = Integer.getInteger("lab.town", 0), WARN = 20 * Integer.getInteger("lab.town.warn", 90), LASTS = Integer.getInteger("lab.town.lasts", 1), WARM = Integer.getInteger("lab.town.warm", 0), RAID = Integer.getInteger("lab.town.raid", 0);
    private static final int APART = 28, FLOOR = -60, RUBBLE = 10;
    /** The wave comes along x at 380 m/s from so far before the first house. */
    private static final double WAVE = 19;
    private static final int OFF = 1200;

    public Town() {
        if (SIDE == 0) return;
        LevelLaws.over = Made::new;
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (ServerTickEvent.Pre e) -> began = System.nanoTime());
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, this::tick);
    }

    // ---- the town, known by its place alone ----

    private static long mix(long v) {
        v = (v ^ v >>> 30) * 0xBF58476D1CE4E5B9L;
        v = (v ^ v >>> 27) * 0x94D049BB133111EBL;
        return v ^ v >>> 31;
    }

    private static double chance(long at, int what) {
        return (mix(at * 31 + what) >>> 11) / (double) (1L << 53);
    }

    record House(int i, int j, int x, int z, int w, int d, int storeys) {
        static House of(int i, int j) {
            long h = mix(i * 7919L + j);
            boolean tall = Math.floorMod(h, 30) == 0;
            int w = tall ? 17 : 11 + (int) (h >>> 8 & 3) * 2, d = tall ? 17 : 11 + (int) (h >>> 12 & 3) * 2;
            return new House(i, j, (i - SIDE / 2) * APART + 2, (j - SIDE / 2) * APART + 2, w, d, tall ? 9 : 2 + (int) (h >>> 16 & 1));
        }

        int top() {
            return FLOOR + storeys * 4 + 1;
        }

        /** What stands there; null: nothing. */
        @Nullable BlockState at(int px, int py, int pz) {
            int a = px - x, b = py - FLOOR, c = pz - z;
            if (a < 0 || c < 0 || b < 0 || a >= w || c >= d || b > storeys * 4) return null;
            int kind = Math.floorMod(i * 5 + j * 3, 4);
            boolean wall = a == 0 || c == 0 || a == w - 1 || c == d - 1, floor = b % 4 == 0;
            long at = At.of(px, py, pz);
            if (b == storeys * 4 && wall && kind == 1) return Blocks.OAK_STAIRS.defaultBlockState();
            if (wall) {
                if (!floor && b % 4 != 1 && (a + c) % 3 == 1) return Blocks.GLASS_PANE.defaultBlockState();
                return (switch (kind) { case 0 -> Blocks.BRICKS; case 1 -> Blocks.OAK_PLANKS; case 2 -> Blocks.WHITE_CONCRETE; default -> Blocks.STONE_BRICKS; }).defaultBlockState();
            }
            if (floor) return (kind == 2 ? Blocks.SMOOTH_STONE : Blocks.SPRUCE_PLANKS).defaultBlockState();
            if (a == w / 2 && c != d / 2) return Blocks.WHITE_TERRACOTTA.defaultBlockState();
            if (b % 4 == 1 && a == 1 && c == 1) return Blocks.CHEST.defaultBlockState();
            if (b % 4 == 1 && chance(at, 5) < .02) return Blocks.TORCH.defaultBlockState();
            return null;
        }

        /** Which of its turns takes that block, or -1: it stays. */
        int goes(long at, int part, int parts) {
            return chance(at, 1) < .7 && (int) (chance(at, 4) * parts) == part ? (int) (chance(at, 2) * LASTS) : -1;
        }

        static boolean stays(long at) {
            return chance(at, 3) < .3;
        }
    }

    // ---- the answer that is made up ----

    /** One house, or a part of one, on its turn; the last turn lays the rubble. */
    private record Comes(long deed, int i, int j, long first, int turn, int part, int parts) implements Laws.Mail {
        @Override
        public long[] chunks() {
            return CHUNKS.computeIfAbsent(i * SIDE + j, k -> under());
        }

        private long[] under() {
            House h = House.of(i, j);
            List<Long> l = new ArrayList<>();
            for (int x = h.x - 3 >> 4; x <= h.x + h.w + 2 >> 4; x++) for (int z = h.z - 3 >> 4; z <= h.z + h.d + 2 >> 4; z++) l.add(At.chunk(x, z));
            return l.stream().mapToLong(c -> c).toArray();
        }

        private static final Map<Integer, long[]> CHUNKS = new ConcurrentHashMap<>();

        @Override
        public void write(DataOutput o) throws IOException {
            o.writeByte(99);
            for (long v : new long[]{deed, i, j, first, turn, part, parts}) o.writeLong(v);
        }
    }

    private static final long NOWHERE = Long.MIN_VALUE;
    private static final Map<Object, Answer> ANSWERS = new ConcurrentHashMap<>();

    /** Of one house: what goes, on which turn, and where it lies then. */
    private record Answer(long[] at, int[] code, int[] turn, long[] lies) {
        static Answer of(Comes m) {
            House h = House.of(m.i, m.j);
            List<long[]> l = new ArrayList<>();
            Set<Long> laid = new HashSet<>(), stands = new HashSet<>();
            for (int y = FLOOR; y < h.top(); y++) for (int x = h.x; x < h.x + h.w; x++) for (int z = h.z; z < h.z + h.d; z++) {
                BlockState was = h.at(x, y, z);
                long at = At.of(x, y, z);
                int turn = was == null ? -1 : h.goes(at, m.part, m.parts);
                if (turn >= 0) l.add(new long[]{at, names.of(was), turn, NOWHERE}); else if (was != null) stands.add(at);
            }
            // the lowest place that is free once all has gone
            for (long[] v : l) if (House.stays(v[0])) {
                int x = h.x - 3 + (int) (chance(v[0], 7) * (h.w + 6)), z = h.z - 3 + (int) (chance(v[0], 8) * (h.d + 6)), y = FLOOR;
                while (stands.contains(At.of(x, y, z)) || !laid.add(At.of(x, y, z))) y++;
                v[3] = At.of(x, y, z);
            }
            return new Answer(l.stream().mapToLong(v -> v[0]).toArray(), l.stream().mapToInt(v -> (int) v[1]).toArray(), l.stream().mapToInt(v -> (int) v[2]).toArray(), l.stream().mapToLong(v -> v[3]).toArray());
        }
    }

    /** What the town is asked to answer for; all else goes to the real one. */
    private record Made(Run of) implements Laws {
        @Override
        public void step(Step s) {
            List<Comes> mine = s.mail.stream().filter(m -> m instanceof Comes).map(m -> (Comes) m).toList();
            if (mine.isEmpty()) {
                of.step(s);
                return;
            }
            Set<Long> own = new TreeSet<>();
            for (Comes m : mine) for (long c : m.chunks()) own.add(c);
            s.own(own);
            s.read(own);
            for (Comes m : mine) {
                // what an answer costs is the laws' affair and no part of this: worked out ahead, it is remembered as they remember theirs
                Answer a = ANSWERS.computeIfAbsent(List.of(m.i, m.j, m.part, m.parts), k -> Answer.of(m));
                for (int k = 0; k < a.at.length; k++) {
                    long at = a.at[k], lies = a.lies[k];
                    if (a.turn[k] == m.turn) {
                        // a pane beside one that went has another shape by now
                        int is = s.at(at);
                        if (!names.state(is).is(names.state(a.code[k]).getBlock())) continue;
                        Write.Piece p = s.take(m.deed, at, 1);
                        if (lies == NOWHERE) s.bits(m.deed, at, p, is, 1);
                    } else if (m.turn == LASTS && lies != NOWHERE) {
                        Write.Piece p = new Write.Piece(at, m.first + a.turn[k]);
                        if (s.at(lies) == 0) s.lay(m.deed, lies, p, a.code[k], 1); else s.item(m.deed, lies, p, a.code[k], 1);
                    }
                }
                if (m.turn < LASTS) s.send(m.turn == LASTS - 1 ? RUBBLE : 1, new Comes(m.deed, m.i, m.j, m.first, m.turn + 1, m.part, m.parts));
            }
        }

        @Override
        public int ahead(Mail m) {
            return m instanceof Comes ? 0 : of.ahead(m);
        }

        @Override
        public double range(Mail m) {
            return m instanceof Comes ? 0 : of.range(m);
        }

        @Override
        public double head(Mail m) {
            return m instanceof Comes ? 0 : of.head(m);
        }

        @Override
        public boolean said(Mail m) {
            return !(m instanceof Comes) && of.said(m);
        }

        @Override
        public Write.@Nullable Piece lands(Mail m) {
            return m instanceof Comes ? null : of.lands(m);
        }

        @Override
        public long has(Mail m, int kind) {
            return m instanceof Comes ? 0 : of.has(m, kind);
        }

        @Override
        public long has(Loose l, int kind) {
            return of.has(l, kind);
        }

        @Override
        public long lacks(Kept k) {
            return of.lacks(k);
        }

        @Override
        public long mg(int code) {
            return of.mg(code);
        }

        @Override
        public boolean bare(int code) {
            return of.bare(code);
        }

        @Override
        public double store(int code) {
            return of.store(code);
        }

        @Override
        public Mail mail(DataInput i) throws IOException {
            return of.mail(i);
        }

        @Override
        public Kept kept(DataInput i) throws IOException {
            return of.kept(i);
        }
    }

    private static Names names;

    // ---- the run ----

    /** One house under way: when its last block was due, and some of its blocks by which it is seen to be written. */
    private static final class Way {
        final long due;
        final double far;
        final List<BlockPos> watch = new ArrayList<>();
        int late = -1;

        Way(long due, double far) {
            this.due = due;
            this.far = far;
        }
    }

    private long began;
    private int tick, built, quiet = -1;
    private List<ChunkPos> chunks;
    private ServerPlayer player;
    private final List<Way> ways = new ArrayList<>();
    private final List<double[]> ticks = new ArrayList<>();
    private long start;

    private void tick(ServerTickEvent.Post e) {
        ServerLevel level = e.getServer().overworld();
        LevelLaws laws = WorldLaws.of(level);
        if (player != null) player.connection.chunkSender.onChunkBatchReceivedByClient(64);
        if (tick++ == 0) {
            names = laws.names;
            chunks = new ArrayList<>();
            int out = (SIDE / 2 * APART >> 4) + 4;
            for (int x = -out; x <= out; x++) for (int z = -out; z <= out; z++) chunks.add(new ChunkPos(x, z));
            // in memory and no more: the game's own turn of so much land is not what is measured
            chunks.forEach(c -> level.getChunkSource().addRegionTicket(HOLDS, c, 0, c));
            Base.LOG.info("TOWN {} houses, {} chunks", SIDE * SIDE, chunks.size());
        }
        if (built < chunks.size()) {
            for (int k = 0; k < 300 && built < chunks.size(); k++, built++) {
                ChunkPos c = chunks.get(built);
                LevelChunk in = level.getChunkSource().getChunkNow(c.x, c.z);
                if (in == null) return;
                build(level, in);
            }
            return;
        }
        if (quiet < 0) {
            quiet = tick;
            player = joins(level);
            Base.LOG.info("TOWN stands: {} blocks", count);
        }
        if (tick - quiet < 200) return;
        if (tick - quiet == 200) {
            System.gc();
            gives(level, laws);
            return;
        }
        watches(level, laws);
    }

    private static final TicketType<ChunkPos> HOLDS = TicketType.create("zentix_town", Comparator.comparingLong(ChunkPos::toLong));
    private long count;

    private void build(ServerLevel level, LevelChunk c) {
        int x0 = c.getPos().getMinBlockX(), z0 = c.getPos().getMinBlockZ();
        boolean any = false;
        for (int x = x0; x < x0 + 16; x++) for (int z = z0; z < z0 + 16; z++) {
            int i = Math.floorDiv(x - 2, APART) + SIDE / 2, j = Math.floorDiv(z - 2, APART) + SIDE / 2;
            if (i < 0 || j < 0 || i >= SIDE || j >= SIDE) continue;
            House h = House.of(i, j);
            for (int y = FLOOR; y < h.top(); y++) {
                BlockState s = h.at(x, y, z);
                if (s == null) continue;
                count++;
                any = true;
                if (s.hasBlockEntity()) c.setBlockState(new BlockPos(x, y, z), s, false);
                else c.getSection(c.getSectionIndex(y)).setBlockState(x & 15, y & 15, z & 15, s, false);
            }
        }
        if (!any) return;
        Heightmap.primeHeightmaps(c, EnumSet.of(Heightmap.Types.MOTION_BLOCKING, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Heightmap.Types.OCEAN_FLOOR, Heightmap.Types.WORLD_SURFACE));
        c.getSkyLightSources().fillFrom(c);
        c.setUnsaved(true);
        var light = level.getChunkSource().getLightEngine();
        for (int s = 0; s < c.getSectionsCount(); s++) light.updateSectionStatus(SectionPos.of(c.getPos(), c.getSectionYFromSectionIndex(s)), c.getSection(s).hasOnlyAir());
        light.lightChunk(c, false);
    }

    private static ServerPlayer joins(ServerLevel level) {
        ClientInformation sees = new ClientInformation("en_us", 32, ChatVisiblity.FULL, true, 0, HumanoidArm.RIGHT, false, false);
        GameProfile who = new GameProfile(UUID.randomUUID(), "watcher");
        ServerPlayer p = new ServerPlayer(level.getServer(), level, who, sees);
        Connection line = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(new ChannelOutboundHandlerAdapter() {
            @Override
            public void write(ChannelHandlerContext c, Object packet, ChannelPromise done) {
                ReferenceCountUtil.release(packet);
                done.setSuccess();
            }
        }, line);
        NetworkRegistry.configureMockConnection(line);
        level.getServer().getPlayerList().placeNewPlayer(line, p, new CommonListenerCookie(who, 0, sees, false, ConnectionType.NEOFORGE));
        p.setGameMode(GameType.SPECTATOR);
        p.teleportTo(0.5, FLOOR + 2, 0.5);
        return p;
    }

    private void gives(ServerLevel level, LevelLaws laws) {
        long world = laws.engine.world() + 1;
        start = world;
        int n = SIDE * SIDE, small = RAID;
        for (int k = 0; k < (RAID > 0 ? RAID + 30 : n); k++) {
            int i = (k % n) / SIDE, j = k % n % SIDE;
            House h = House.of(i, j);
            // a raid: each small charge takes some forty blocks of its house, each large one all the others leave
            int parts = RAID > 0 ? Math.max(2, 1300 * 7 / 10 / 40) : 1, part = k < small ? k / n % (parts - 1) : parts - 1;
            boolean before = j < WARM;
            long in = before ? 200 : RAID > 0 ? (long) (chance(k, 9) * 100) + 20 : WARN + (long) ((h.x + SIDE / 2. * APART + OFF) / WAVE);
            Cause cause = Cause.of(Base.id("town"), null, null, WorldRules.ALL);
            laws.give(RAID > 0 ? cause : ONE, in, deed -> new Comes(deed, i, j, world + in, 0, part, parts));
            Way w = new Way(world + in + LASTS - 1 + RUBBLE, Math.hypot(h.x + h.w / 2., h.z + h.d / 2.));
            List<BlockPos> goes = new ArrayList<>();
            for (int y = FLOOR; y < h.top(); y++) for (int x = h.x; x < h.x + h.w; x++) for (int z = h.z; z < h.z + h.d; z++)
                if (h.at(x, y, z) != null && h.goes(At.of(x, y, z), part, parts) >= 0) goes.add(new BlockPos(x, y, z));
            // in each of its chunks, some of them
            for (int q = 0; q < goes.size(); q += Math.max(1, goes.size() / 8)) w.watch.add(goes.get(q));
            if (!before) ways.add(w);
        }
        Base.LOG.info("TOWN given at tick {}", world);
    }

    private static final Cause ONE = Cause.of(Base.id("town"), null, null, WorldRules.ALL);

    private void watches(ServerLevel level, LevelLaws laws) {
        long now = laws.engine.world();
        int open = 0;
        // one tick of two: it costs the thread that is measured
        if (tick % 2 == 0) for (Way w : ways) {
            if (w.late >= 0) continue;
            open++;
            if (w.due > now) continue;
            // what was not there last time is looked at first: thousands are open at once
            while (!w.watch.isEmpty() && gone(level, w.watch.getLast())) w.watch.removeLast();
            if (w.watch.isEmpty()) w.late = (int) (now - w.due);
        }
        ticks.add(new double[]{(System.nanoTime() - began) / 1e6, WorkBudget.spent(level.getServer(), Base.id("laws")).nanos() / 1e6, now});
        if (now % 25 == 0) Base.LOG.info("TOWN tick {}: {} houses open, {} steps, behind {}, chunks owed {}", now - start, open, laws.engine.steps, laws.engine.behind(), laws.engine.owed().size());
        if (laws.engine.faults > 0) {
            Base.LOG.error("TOWN a law failed", laws.engine.fault);
            level.getServer().halt(false);
        }
        // half a minute after the last was due it is known that it does not come
        if ((tick % 2 != 0 || open > 0 || laws.goes()) && now < ways.stream().mapToLong(w -> w.due).max().orElse(0) + 600) return;
        says(level, laws);
        level.getServer().halt(false);
    }

    /** Something else stands there than did, rubble perhaps. */
    private static boolean gone(ServerLevel level, BlockPos p) {
        House h = House.of(Math.floorDiv(p.getX() - 2, APART) + SIDE / 2, Math.floorDiv(p.getZ() - 2, APART) + SIDE / 2);
        BlockState was = h.at(p.getX(), p.getY(), p.getZ()), is = level.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4).getBlockState(p);
        return was == null || !is.is(was.getBlock()) || p.getY() < FLOOR + 12;
    }

    private void says(ServerLevel level, LevelLaws laws) {
        says("within 64", w -> w.far <= 64);
        says("within 160", w -> w.far <= 160);
        double sees = 16. * level.getServer().getPlayerList().getViewDistance();
        says("in view", w -> w.far <= sees);
        says("all", w -> true);
        long first = ways.stream().mapToLong(w -> w.due).min().orElse(0) - LASTS - RUBBLE;
        List<double[]> on = ticks.stream().filter(t -> t[2] >= first).toList();
        says("server tick, ms", on.stream().mapToDouble(t -> t[0]).sorted().toArray());
        says("engine on the world's thread, ms", on.stream().mapToDouble(t -> t[1]).sorted().toArray());
        StringBuilder s = new StringBuilder();
        for (LevelLaws.Took k : LevelLaws.Took.values()) s.append(' ').append(k).append(' ').append(laws.took[k.ordinal()] / 1_000_000);
        Base.LOG.info("TOWN from the first wave to the end {} ticks; ms in all:{}; log {} MB", on.size(), s, laws.journal.logged >> 20);
    }

    private void says(String what, Predicate<Way> which) {
        says(what + ": ticks behind", ways.stream().filter(which).mapToDouble(w -> w.late < 0 ? 1e6 : w.late).sorted().toArray());
    }

    private static void says(String what, double[] v) {
        if (v.length == 0) return;
        Base.LOG.info(String.format(Locale.ROOT, "TOWN %s: %d, half %.1f, 99%% %.1f, most %.1f, mean %.2f", what, v.length, v[v.length / 2], v[v.length * 99 / 100], v[v.length - 1], Arrays.stream(v).average().orElse(0)));
    }
}
