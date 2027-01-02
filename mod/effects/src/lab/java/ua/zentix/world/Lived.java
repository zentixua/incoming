package ua.zentix.world;

import com.mojang.authlib.GameProfile;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.util.ReferenceCountUtil;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import ua.zentix.base.Base;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.WorldRules;
import ua.zentix.blast.api.Detonation;
import ua.zentix.laws.core.At;

/**
 * Hours of a server that is lived in (tools/laws_lived.py): players far apart and together in three dimensions come, go and leave in the middle of a fall, houses with chests, doors and redstone are built, struck, looked at and built anew
 * on the same land, and a life of the process ends by a stop or by a cut at any moment. Every chest holds things with a number of their own, so one that is lost or there twice is known by name; each house has the same charge as all of its
 * kind, so what is left of it with a cut in between has to be as without. What flies hits others on its way and never twice the same, so that holds for many houses and not for each. What is seen goes to the log as lines that begin with LIVED; the script judges them.
 */
@Mod(Base.ID)
public final class Lived {
    /** Ticks of all lives together; 0: this is not run. */
    private static final int TICKS = Integer.getInteger("lab.lived", 0);
    /** What is there of one number. */
    private static final int COUNT = 5;
    private static final int APART = 160, KINDS = 4, NEAR = 5;
    private static final String TOKEN = "lived";
    /** As any burst of the mods goes off ({@link Detonation}), by whichever law the developer's switch says, today's too: for the same play on both. Else the charge is given to the engine itself. */
    private static final boolean MODS = Boolean.getBoolean("lab.lived.mods");
    /** Now and then a house has so many blocks of TNT beside it, all gone off within ten seconds; 0: never. */
    private static final int RAID = Integer.getInteger("lab.lived.raid", 0);

    private enum State { EMPTY, BUILT, SAVED, STRUCK }

    /** A place for one house. All but the flags of this life is in the notes. */
    private static final class Plot {
        int id, kind;
        ServerLevel level;
        BlockPos at;
        State state = State.EMPTY;
        int first, tokens, struck, seen;
        /** Something of it was changed by a player, or played without the engine, since it was struck; a cut fell between. */
        boolean touched, without, cut, raid;
    }

    private final Path notes = Path.of("lived.txt");
    private final Random chance = new Random();
    private final List<Plot> plots = new ArrayList<>();
    private final Map<Integer, Integer> gone = new TreeMap<>();
    private final ServerPlayer[] players = new ServerPlayer[4];
    private final int[] until = new int[4];
    private final long[] came = new long[4];
    private final Plot[] goal = new Plot[4];
    private final Map<ServerLevel, Integer> since = new java.util.HashMap<>();
    private int total, tick, token = 1, life, ends, strikes, raids;
    private boolean cuts;
    private volatile long began;
    private long longest, longestGoing, spent, going;

    public Lived() {
        if (TICKS == 0) return;
        NeoForge.EVENT_BUS.addListener(this::starts);
        ua.zentix.base.api.Became.listen((l, at, was, is) -> answers(l, at));
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (ServerTickEvent.Pre e) -> began = System.nanoTime());
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, this::tick);
        NeoForge.EVENT_BUS.addListener((EntityJoinLevelEvent e) -> {
            if (!(e.getEntity() instanceof ItemEntity i) || e.getLevel().isClientSide || numbers(i.getItem()).isEmpty()) return;
            i.setUnlimitedLifetime();
            i.setInvulnerable(true);
        });
        NeoForge.EVENT_BUS.addListener((EntityLeaveLevelEvent e) -> {
            if (!(e.getEntity() instanceof ItemEntity i) || e.getLevel().isClientSide || clearing || i.getRemovalReason() == null || !i.getRemovalReason().shouldDestroy()) return;
            for (var n : numbers(i.getItem()).entrySet()) {
                gone.merge(n.getKey(), n.getValue(), Integer::sum);
                Base.LOG.info("LIVED gone token {} x{} at {} {}", n.getKey(), n.getValue(), i.blockPosition().toShortString(), i.getRemovalReason());
            }
        });
    }

    private boolean clearing;
    /** Houses struck in this life that have not answered yet: when their charge goes off, in ticks of this life. */
    private final Map<Plot, Integer> asked = new java.util.HashMap<>();

    /** The first block of a struck house that changes: so long after the flash it answers. */
    private void answers(ServerLevel level, BlockPos at) {
        if (asked.isEmpty() || clearing) return;
        asked.entrySet().removeIf(e -> {
            Plot p = e.getKey();
            if (p.level != level || tick < e.getValue() || plan(p.kind, at.getX() - p.at.getX(), at.getY() - p.at.getY(), at.getZ() - p.at.getZ()) == null) return false;
            Base.LOG.info("LIVED answer kind={} after {} ticks, {} ms", p.kind, tick - e.getValue(), (System.nanoTime() - flash.getOrDefault(p, System.nanoTime())) / 1_000_000);
            return true;
        });
    }

    private final Map<Plot, Long> flash = new java.util.HashMap<>();
    private final Map<String, Long> engineTook = new java.util.HashMap<>();
    private long collected;

    private void starts(ServerStartedEvent e) {
        MinecraftServer server = e.getServer();
        ServerLevel[] levels = {server.overworld(), server.overworld(), server.getLevel(Level.NETHER), server.getLevel(Level.END)};
        for (int t = 0; t < levels.length; t++) for (int h = 0; h < 3; h++) {
            Plot p = new Plot();
            p.id = plots.size();
            p.level = levels[t];
            // in the air over land of the game's own: nothing but what is built here takes part, and the chunks are like any others
            p.at = new BlockPos(3000 * (t + 1) + h * APART + 5, t == 2 ? 140 : 200, 3000 + 7);
            plots.add(p);
        }
        try {
            if (Files.exists(notes)) for (String l : Files.readAllLines(notes)) {
                String[] w = l.split(" ");
                int[] n = Stream.of(w).skip(1).mapToInt(Integer::parseInt).toArray();
                switch (w[0]) {
                    case "all" -> { total = n[0]; token = n[1]; life = n[2] + 1; }
                    case "gone" -> gone.put(n[0], n[1]);
                    default -> {
                        Plot p = plots.get(n[0]);
                        p.state = State.values()[n[1]];
                        p.kind = n[2];
                        p.first = n[3];
                        p.tokens = n[4];
                        p.touched = n[5] != 0;
                        p.without = n[6] != 0 || !WorldLaws.ON && !MODS;
                        p.raid = n[7] != 0;
                        p.cut = true;
                        // nobody knows whether the land has kept what was built: it is built anew
                        if (p.state == State.BUILT) p.state = State.EMPTY;
                    }
                }
            }
        } catch (IOException x) {
            throw new UncheckedIOException(x);
        }
        GameRules r = server.getGameRules();
        r.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, server);
        r.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, server);
        ends = 1500 + chance.nextInt(12000);
        cuts = chance.nextInt(4) != 0;
        // what a long tick is at, while it is at it
        Thread of = Thread.currentThread(), t = new Thread(() -> {
            long told = 0;
            while (of.isAlive()) try {
                Thread.sleep(50);
                long now = began;
                if (now == 0 || now == told || System.nanoTime() - now < 250_000_000) continue;
                told = now;
                Base.LOG.info("LIVED long tick is at {}", Stream.of(of.getStackTrace()).limit(40).map(f -> f.getClassName().replaceFirst(".*\\.", "") + "." + f.getMethodName()).toList());
            } catch (InterruptedException x) {
                return;
            }
        }, "lived watch");
        t.setDaemon(true);
        t.start();
        // a run with the engine off proves nothing, and says so at once
        for (ServerLevel l : server.getAllLevels()) if (WorldLaws.ON && WorldLaws.of(l) == null) {
            Base.LOG.error("LIVED the engine is off in {}: this run ends", l.dimension().location());
            Runtime.getRuntime().halt(3);
        }
        Base.LOG.info("LIVED life {} begins at {} of {}, engine {}, ends by a {} after {}", life, total, TICKS, WorldLaws.ON, cuts ? "cut" : "stop", ends);
    }

    private void note() {
        List<String> l = new ArrayList<>(List.of("all " + total + " " + token + " " + life));
        for (Plot p : plots) l.add("plot " + p.id + " " + p.state.ordinal() + " " + p.kind + " " + p.first + " " + p.tokens + " " + (p.touched ? 1 : 0) + " " + (p.without ? 1 : 0) + " " + (p.raid ? 1 : 0));
        gone.forEach((n, c) -> l.add("gone " + n + " " + c));
        try {
            Path beside = Path.of("lived.new");
            Files.write(beside, l);
            Files.move(beside, notes, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException x) {
            throw new UncheckedIOException(x);
        }
    }

    // ---- a tick ----

    private void tick(ServerTickEvent.Post e) {
        MinecraftServer server = e.getServer();
        long took = System.nanoTime() - began;
        began = 0;
        boolean busy = server.levelKeys().stream().anyMatch(k -> goes(server.getLevel(k)));
        longest = Math.max(longest, took);
        long gc = java.lang.management.ManagementFactory.getGarbageCollectorMXBeans().stream().mapToLong(java.lang.management.GarbageCollectorMXBean::getCollectionTime).sum();
        if (took > 150_000_000) {
            StringBuilder by = new StringBuilder();
            for (ServerLevel l : server.getAllLevels()) if (WorldLaws.of(l) != null) for (LevelLaws.Took k : LevelLaws.Took.values()) {
                long ms = (WorldLaws.of(l).took[k.ordinal()] - engineTook.getOrDefault(l.dimension().location().getPath() + k, 0L)) / 1_000_000;
                if (ms > 0) by.append(' ').append(l.dimension().location().getPath()).append(' ').append(k).append(' ').append(ms);
            }
            Base.LOG.info("LIVED long tick {} ms{}: collecting {}, the engine{}", took / 1_000_000, busy ? " while something goes on" : "", gc - collected, by.isEmpty() ? " 0" : by);
        }
        collected = gc;
        for (ServerLevel l : server.getAllLevels()) if (WorldLaws.of(l) != null) for (LevelLaws.Took k : LevelLaws.Took.values()) engineTook.put(l.dimension().location().getPath() + k, WorldLaws.of(l).took[k.ordinal()]);
        if (busy) {
            longestGoing = Math.max(longestGoing, took);
            spent += took;
            going++;
        }
        tick++;
        total++;
        asked.forEach((p, t) -> {
            if (t == tick) flash.put(p, System.nanoTime());
        });
        while (!later.isEmpty() && later.peek().tick <= tick) {
            Later l = later.poll();
            l.what.go(l.level);
        }
        // hours go by as fast as they can while nothing is under way; the laws work by the clock, so an event has the ticks it would have
        if (busy && server.tickRateManager().isSprinting()) server.tickRateManager().stopSprinting();
        if (!busy && !server.tickRateManager().isSprinting()) server.tickRateManager().requestGameToSprint(1_000_000);
        // a stop while land is half made never ends, with the game alone too: it spins on a chunk whose making waits for this very thread. Nobody goes anywhere until it is made
        boolean stops = !cuts && tick >= ends;
        if (!stops) for (int i = 0; i < players.length; i++) plays(server, i);
        for (Plot p : plots) if ((tick + p.id) % 10 == 0) plot(p);
        for (ServerLevel l : server.getAllLevels()) watch(l);
        // as the game does every five minutes; now and then in the middle of something
        if (tick % 1200 == 0 || busy && chance.nextInt(300) == 0) saves(server);
        if (tick % 12000 == 0) says(server);
        if (tick % 20 == 0 && ends > tick && (total >= TICKS || Files.exists(Path.of("stop")))) {
            cuts = false;
            ends = tick;
        }
        if (cuts && tick == ends) {
            note();
            Cut.ends(chance.nextInt(3000));
        } else if (stops && tick % 5 == 0 && tick > ends + 60 && whole(server)) {
            if (total >= TICKS) Base.LOG.info("LIVED over");
            says(server);
            note();
            server.halt(false);
        }
    }

    private boolean goes(ServerLevel l) {
        LevelLaws laws = WorldLaws.of(l);
        // the ways that are not the engine's do not say whether they go on
        return laws != null && laws.goes() || MODS && tick - last.getOrDefault(l, -QUIET) < QUIET;
    }

    private static final int QUIET = 300;
    /** When the last charge went off, or will. */
    private final Map<ServerLevel, Integer> last = new java.util.HashMap<>();

    private void gives(Plot p, BlockPos at, double kg, int in) {
        last.merge(p.level, tick + in, Math::max);
        Cause c = Cause.of(Base.id("lived"), null, null, WorldRules.ALL);
        if (!MODS) LineGameTests.give(p.level, at, kg, c, in);
        else later.add(new Later(tick + in, p.level, Detonation.of(net.minecraft.world.phys.Vec3.atCenterOf(at), kg, c)));
    }

    private record Later(int tick, ServerLevel level, Detonation what) {}

    private final java.util.PriorityQueue<Later> later = new java.util.PriorityQueue<>(java.util.Comparator.comparingInt(Later::tick));

    /** All land round the players is made and read. */
    private boolean whole(MinecraftServer server) {
        for (ServerPlayer p : players) if (p != null && !ChunkPos.rangeClosed(p.chunkPosition(), 10).allMatch(c -> p.serverLevel().getChunkSource().getChunkNow(c.x, c.z) != null)) return false;
        return server.levelKeys().stream().allMatch(k -> server.getLevel(k).getChunkSource().getPendingTasksCount() == 0);
    }

    private void saves(MinecraftServer server) {
        // by halves as the game does it, or all there is as a command asks
        server.saveEverything(true, chance.nextInt(12) == 0, false);
        for (ServerLevel l : server.getAllLevels()) {
            l.getChunkSource().chunkMap.worker.synchronize(true).join();
            ((net.minecraft.world.level.chunk.storage.EntityStorage) l.entityManager.permanentStorage).simpleRegionStorage.synchronize(true).join();
        }
        boolean any = false;
        // a chunk may wait up to ten seconds for its next save: only what this one has written counts
        for (Plot p : plots) if (p.state == State.BUILT && chunks(p, 1).allMatch(c -> c != null && !c.isUnsaved())) {
            p.state = State.SAVED;
            any = true;
        }
        if (any) note();
    }

    /** What is under way and does not end. */
    private void watch(ServerLevel l) {
        if (!goes(l)) {
            since.remove(l);
            return;
        }
        int n = since.merge(l, 1, Integer::sum);
        if (RAID > 0 && n % 400 == 0 && WorldLaws.of(l) != null) Base.LOG.info("LIVED raid goes on for {} ticks in {}: {} ticks behind, {} steps", n, l.dimension().location().getPath(), WorldLaws.of(l).engine.behind(), WorldLaws.of(l).engine.steps);
        if (n % 6000 == 0) {
            String doing = WorldLaws.of(l).engine.doing();
            Base.LOG.warn("LIVED stuck: {} has been under way for {} ticks: {}", l.dimension().location(), n, doing.substring(0, Math.min(2500, doing.length())));
        }
    }

    private void says(MinecraftServer server) {
        System.gc();
        Runtime r = Runtime.getRuntime();
        StringBuilder s = new StringBuilder(String.format(Locale.ROOT, "total=%d heap=%.1f longest=%.1f going=%.1f mean=%.2f", total, (r.totalMemory() - r.freeMemory()) / 1e6, longest / 1e6, longestGoing / 1e6, going == 0 ? 0 : spent / 1e6 / going));
        for (ServerLevel l : server.getAllLevels()) {
            LevelLaws laws = WorldLaws.of(l);
            if (laws == null) continue;
            long bytes = 0;
            try (Stream<Path> f = Files.list(LevelLaws.folder(l))) {
                bytes = f.mapToLong(p -> p.toFile().length()).sum();
            } catch (IOException x) {
                Base.LOG.warn("LIVED no folder", x);
            }
            s.append(String.format(Locale.ROOT, " | %s loaded=%d files=%d %s", l.dimension().location().getPath(), l.getChunkSource().getLoadedChunksCount(), bytes, laws.holds()));
        }
        Base.LOG.info("LIVED stat {}", s);
        longest = longestGoing = spent = going = 0;
    }

    // ---- players ----

    private void plays(MinecraftServer server, int i) {
        ServerPlayer p = players[i];
        if (tick >= until[i]) {
            until[i] = tick + 100 + chance.nextInt(chance.nextInt(5) == 0 ? 3000 : 500);
            if (p != null && chance.nextInt(6) == 0) {
                server.getPlayerList().remove(p);
                players[i] = null;
                return;
            }
            // most often where something is to be looked at: what was struck is seen again only when somebody comes
            List<Plot> wait = new ArrayList<>(plots);
            for (Plot q : plots) if (q.state == State.STRUCK && !goes(q.level)) for (int k = 0; k < 8; k++) wait.add(q);
            goal[i] = chance.nextInt(12) == 0 ? null : chance.nextInt(6) == 0 ? goal[chance.nextInt(4)] : wait.get(chance.nextInt(wait.size()));
            Plot g = goal[i];
            ServerLevel to = g == null ? server.overworld() : g.level;
            // somewhere nobody has been, or a little beside the house, so that its land is at the edge of what is there
            BlockPos at = g == null ? new BlockPos(chance.nextInt(16000) - 8000, 150, -2000 - chance.nextInt(8000)) : g.at.offset(chance.nextInt(3) == 0 ? chance.nextInt(200) - 100 : 0, 5, chance.nextInt(3) == 0 ? chance.nextInt(200) - 100 : 0);
            if (p == null) players[i] = p = joins(server, to, "Player" + i);
            p.teleportTo(to, at.getX(), at.getY(), at.getZ(), 0, 0);
            p.hasChangedDimension();
            came[i] = System.nanoTime();
        }
        if (p == null) return;
        // ticks go by faster than land is made or read: he waits for it, half a minute of the clock at most
        if (goal[i] != null && System.nanoTime() - came[i] < 30_000_000_000L && p.serverLevel() == goal[i].level && goal[i].seen == 0) until[i]++;
        p.connection.chunkSender.onChunkBatchReceivedByClient(64);
        p.absMoveTo(p.getX() + (chance.nextDouble() - .5) * .6, p.getY(), p.getZ() + (chance.nextDouble() - .5) * .6, 0, 0);
        p.serverLevel().getChunkSource().move(p);
    }

    /** Somebody the server believes to be there. */
    private static ServerPlayer joins(MinecraftServer server, ServerLevel l, String name) {
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)), name), false);
        ServerPlayer p = new ServerPlayer(server, l, cookie.gameProfile(), cookie.clientInformation());
        Connection line = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(new ChannelOutboundHandlerAdapter() {
            @Override
            public void write(ChannelHandlerContext c, Object packet, ChannelPromise done) {
                ReferenceCountUtil.release(packet);
                done.setSuccess();
            }
        }, line);
        NetworkRegistry.configureMockConnection(line);
        server.getPlayerList().placeNewPlayer(line, p, cookie);
        // picks nothing up
        p.setGameMode(GameType.SPECTATOR);
        return p;
    }

    // ---- houses ----

    private static Stream<LevelChunk> chunks(Plot p, int out) {
        ChunkPos c = new ChunkPos(p.at);
        return ChunkPos.rangeClosed(c, out).map(q -> p.level.getChunkSource().getChunkNow(q.x, q.z));
    }

    private void plot(Plot p) {
        if (!chunks(p, NEAR + 1).allMatch(c -> c != null && p.level.areEntitiesLoaded(c.getPos().toLong()))) {
            p.seen = 0;
            return;
        }
        p.seen += 10;
        LevelLaws laws = WorldLaws.of(p.level);
        switch (p.state) {
            case EMPTY -> {
                asked.remove(p);
                // rebuilt land is the game's change, and may fall into the middle of something a house away
                if (p.seen < 40 || tick > ends - 200) return;
                clear(p);
                p.kind = chance.nextInt(KINDS);
                p.first = token;
                build(p);
                p.tokens = token - p.first;
                p.touched = p.without = p.cut = p.raid = false;
                p.state = State.BUILT;
            }
            case BUILT -> {
                // the game saves a chunk at most every ten seconds of the clock, and here the clock is slow
                if (p.seen % 400 == 0 && !goes(p.level)) saves(p.level.getServer());
            }
            case SAVED -> {
                // events fall together, and then the world comes to rest
                if (laws == null && !MODS || tick > ends || chance.nextInt(4) != 0 || since.getOrDefault(p.level, 0) > 200) return;
                p.state = State.STRUCK;
                p.struck = total;
                note();
                strikes++;
                int in = chance.nextInt(3) == 0 ? chance.nextInt(100) : 1;
                if (RAID > 0 && (raids++ == 0 || chance.nextInt(8) == 0)) {
                    p.raid = true;
                    note();
                    int side = (int) Math.ceil(Math.cbrt(RAID));
                    Base.LOG.info("LIVED raid: {} charges beside plot {}", RAID, p.id);
                    for (int i = 0; i < RAID; i++) gives(p, p.at.offset(12 + i % side, i / side / side, i / side % side), 19, 1 + i * 200 / RAID);
                } else {
                    gives(p, charge(p), KG[p.kind], in);
                    asked.put(p, tick + in);
                    flash.remove(p);
                }
                // whoever stands there is often gone before it is over
                for (int i = 0; i < players.length; i++) if (goal[i] == p && chance.nextInt(2) == 0) until[i] = tick + in + chance.nextInt(120);
                if (cuts && chance.nextInt(6) == 0) {
                    ends = tick;
                    Cut.ends(in * 50 + chance.nextInt(4000));
                }
            }
            case STRUCK -> {
                if (goes(p.level) && chance.nextInt(300) == 0) touches(p);
                if (goes(p.level) || laws != null && (laws.goes() || laws.engine.owed().stream().anyMatch(c -> near(p, c)))) {
                    p.seen = Math.min(p.seen, 20);
                    return;
                }
                if (p.seen < 100) return;
                judges(p, laws);
            }
        }
    }

    private static boolean near(Plot p, long chunk) {
        return Math.abs(At.cx(chunk) - (p.at.getX() >> 4)) <= NEAR && Math.abs(At.cz(chunk) - (p.at.getZ() >> 4)) <= NEAR;
    }

    /** A player at work in the middle of it: a wall, and things carried from one chest to another of the same chunk. */
    private void touches(Plot p) {
        p.touched = true;
        note();
        BlockPos at = p.at.offset(chance.nextInt(9), chance.nextInt(4), chance.nextInt(9));
        if (!(p.level.getBlockEntity(at) instanceof Container)) p.level.setBlockAndUpdate(at, chance.nextBoolean() ? Blocks.GOLD_BLOCK.defaultBlockState() : Blocks.AIR.defaultBlockState());
        List<Container> all = new ArrayList<>();
        for (BlockEntity e : p.level.getChunkAt(p.at).getBlockEntities().values()) if (e instanceof Container c) all.add(c);
        if (all.size() < 2) return;
        Container from = all.get(chance.nextInt(all.size())), to = all.get(chance.nextInt(all.size()));
        for (int k = 0; k < from.getContainerSize(); k++) for (int n = 0; n < to.getContainerSize() && from != to; n++)
            if (!from.getItem(k).isEmpty() && to.getItem(n).isEmpty()) to.setItem(n, from.removeItemNoUpdate(k));
        from.setChanged();
        to.setChanged();
    }

    private void judges(Plot p, LevelLaws laws) {
        if (asked.remove(p) != null) Base.LOG.info("LIVED answer kind={} none", p.kind);
        Map<Integer, Integer> have = new TreeMap<>();
        Map<String, Integer> blocks = new TreeMap<>();
        List<String> stands = new ArrayList<>();
        chunks(p, NEAR).forEach(c -> {
            for (BlockEntity e : c.getBlockEntities().values()) if (e instanceof Container b) for (int k = 0; k < b.getContainerSize(); k++) add(have, b.getItem(k));
        });
        ChunkPos m = new ChunkPos(p.at);
        for (ItemEntity e : p.level.getEntities(net.minecraft.world.entity.EntityType.ITEM, Entity::isAlive)) {
            if (e.chunkPosition().getChessboardDistance(m) > NEAR) continue;
            add(have, e.getItem());
            if (e.getItem().getItem() instanceof net.minecraft.world.item.BlockItem b) blocks.merge(BuiltInRegistries.BLOCK.getKey(b.getBlock()).getPath(), e.getItem().getCount(), Integer::sum);
        }
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int x = -60; x <= 70; x++) for (int z = -60; z <= 70; z++) for (int y = 0; y < 30; y++) {
            BlockState s = p.level.getBlockState(at.setWithOffset(p.at, x, y, z));
            if (s.isAir()) continue;
            String name = BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
            blocks.merge(name, 1, Integer::sum);
            BlockState built = plan(p.kind, x, y, z);
            if (built != null && built.is(s.getBlock())) stands.add(x + " " + y + " " + z + " " + name);
        }
        List<String> wrong = new ArrayList<>();
        for (int n = p.first; n < p.first + p.tokens; n++) {
            int is = have.getOrDefault(n, 0) + gone.getOrDefault(n, 0);
            if (is != COUNT) wrong.add(n + " x" + is);
        }
        // what flew further than this land, or still lies where nobody is
        if (wrong.stream().anyMatch(w -> !w.endsWith("x0")) || wrong.isEmpty() || p.seen > 600) {
            Map<String, Integer> built = new TreeMap<>();
            for (int x = 0; x < 9; x++) for (int z = 0; z < 9; z++) for (int y = 0; y < 20; y++) {
                BlockState s = plan(p.kind, x, y, z);
                // a door is two blocks and one thing
                if (s != null && !(s.hasProperty(DoorBlock.HALF) && s.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER)) built.merge(BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath(), 1, Integer::sum);
            }
            List<String> more = new ArrayList<>();
            int left = 0, all = 0;
            for (var b : built.entrySet()) {
                int is = blocks.getOrDefault(b.getKey(), 0);
                if (is > b.getValue() * (b.getKey().endsWith("_door") ? 2 : 1)) more.add(b.getKey() + " " + is + " of " + b.getValue());
                left += is;
                all += b.getValue();
            }
            Base.LOG.info("LIVED judge plot={} kind={} dim={} life={} touched={} without={} cut={} raid={} tokens={} wrong={} more={} left={} of {} stands={} blocks={}", p.id, p.kind, p.level.dimension().location().getPath(), life, p.touched, p.without, p.cut, p.raid, p.tokens, wrong, more, left, all, stands.size(), blocks);
            if (laws != null) for (long off : laws.engine.audit()) if (off != 0) Base.LOG.warn("LIVED the sum does not close by {} in {}", off, p.level.dimension().location());
            for (int n = p.first; n < p.first + p.tokens; n++) gone.remove(n);
            p.state = State.EMPTY;
            p.seen = 0;
            note();
        }
    }

    private static Map<Integer, Integer> numbers(ItemStack i) {
        Map<Integer, Integer> m = new TreeMap<>();
        add(m, i);
        return m;
    }

    private static void add(Map<Integer, Integer> to, ItemStack i) {
        if (i.isEmpty()) return;
        CustomData d = i.get(DataComponents.CUSTOM_DATA);
        if (d != null && d.contains(TOKEN)) to.merge(d.copyTag().getInt(TOKEN), i.getCount(), Integer::sum);
        i.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItems().forEach(n -> add(to, n));
    }

    private ItemStack token() {
        ItemStack i = new ItemStack(Items.PAPER, COUNT);
        CompoundTag t = new CompoundTag();
        t.putInt(TOKEN, token++);
        i.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
        return i;
    }

    private void clear(Plot p) {
        chunks(p, NEAR).forEach(c -> {
            for (BlockEntity e : List.copyOf(c.getBlockEntities().values())) if (e instanceof Container b && e.getBlockPos().getY() > p.at.getY() - 10) b.clearContent();
        });
        for (int x = -66; x <= 76; x++) for (int z = -66; z <= 76; z++) for (int y = -3; y < 30; y++) {
            BlockState s = y < 0 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState();
            BlockPos at = p.at.offset(x, y, z);
            if (p.level.getBlockState(at) != s) p.level.setBlock(at, s, 2);
        }
        // last, for what hangs on others drops as they go
        clearing = true;
        ChunkPos m = new ChunkPos(p.at);
        for (ItemEntity e : p.level.getEntities(net.minecraft.world.entity.EntityType.ITEM, Entity::isAlive)) if (e.chunkPosition().getChessboardDistance(m) <= NEAR) e.discard();
        clearing = false;
    }

    private void build(Plot p) {
        for (int pass = 0; pass < 2; pass++) for (int y = 0; y < 20; y++) for (int x = 0; x < 9; x++) for (int z = 0; z < 9; z++) {
            BlockState s = plan(p.kind, x, y, z);
            // what hangs on others comes after them
            if (s == null || s.canOcclude() == (pass == 1)) continue;
            BlockPos at = p.at.offset(x, y, z);
            p.level.setBlock(at, s, 2 | 16);
            if (p.level.getBlockEntity(at) instanceof Container c) for (int k = 0; k < 3; k++) c.setItem(k * 7 % c.getContainerSize(), token());
        }
    }

    private static final double[] KG = {200, 60, 150, 100};

    private static BlockPos charge(Plot p) {
        return p.at.offset(switch (p.kind) {
            case 0 -> new BlockPos(3, 0, 3);
            case 1 -> new BlockPos(5, 0, 4);
            case 2 -> new BlockPos(-1, 0, 2);
            default -> new BlockPos(4, 0, -4);
        });
    }

    /** What is built there, from the corner of the house; null: nothing. */
    private static BlockState plan(int kind, int x, int y, int z) {
        if (x < 0 || z < 0 || y < 0) return null;
        return switch (kind) {
            // boards, a chest, a door
            case 0 -> {
                if (x > 6 || z > 6 || y > 3) yield null;
                if (x == 3 && z == 0 && y < 2) yield Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF, y == 0 ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER);
                if (x == 0 || x == 6 || z == 0 || z == 6 || y == 3) yield Blocks.OAK_PLANKS.defaultBlockState();
                yield x == 1 && z == 1 && y == 0 ? Blocks.CHEST.defaultBlockState() : x == 5 && z == 5 && y == 0 ? Blocks.SHULKER_BOX.defaultBlockState() : null;
            }
            // two storeys of stone bricks with a lamp on a wire
            case 1 -> {
                if (x > 8 || z > 8 || y > 7) yield null;
                if (x == 0 || x == 8 || z == 0 || z == 8) yield (y % 4 == 1 || y % 4 == 2) && (x + z) % 4 == 2 ? Blocks.GLASS.defaultBlockState() : Blocks.STONE_BRICKS.defaultBlockState();
                if (y % 4 == 3) yield Blocks.SPRUCE_PLANKS.defaultBlockState();
                if (y % 4 != 0) yield null;
                if (z == 2 && x == 1) yield Blocks.REDSTONE_BLOCK.defaultBlockState();
                if (z == 2 && x < 7) yield Blocks.REDSTONE_WIRE.defaultBlockState().setValue(RedStoneWireBlock.POWER, 17 - x);
                if (z == 2) yield Blocks.REDSTONE_LAMP.defaultBlockState();
                yield x == 1 && z == 6 ? Blocks.CHEST.defaultBlockState() : x == 7 && z == 7 ? Blocks.BARREL.defaultBlockState() : null;
            }
            // a tower with a barrel on each floor
            case 2 -> {
                if (x > 4 || z > 4 || y > 17) yield null;
                if (x == 0 || x == 4 || z == 0 || z == 4) yield Blocks.COBBLESTONE.defaultBlockState();
                if (y % 4 == 3) yield Blocks.OAK_PLANKS.defaultBlockState();
                yield x == 3 && z == 3 && y % 4 == 0 ? Blocks.BARREL.defaultBlockState() : null;
            }
            // a shop: bricks, a wide front of glass, sand on its roof, furnaces and hoppers over chests
            default -> {
                if (x > 8 || z > 6 || y > 4) yield null;
                if (y == 4) yield x > 2 && x < 6 && z > 1 && z < 5 ? Blocks.SAND.defaultBlockState() : null;
                if (y == 3) yield Blocks.BIRCH_PLANKS.defaultBlockState();
                if (z == 0 && x > 0 && x < 8 && y > 0) yield Blocks.GLASS.defaultBlockState();
                if (x == 0 || x == 8 || z == 0 || z == 6) yield Blocks.BRICKS.defaultBlockState();
                if (z != 5) yield null;
                if (x % 2 == 1) yield y == 0 ? Blocks.CHEST.defaultBlockState() : null;
                yield y == 0 ? Blocks.FURNACE.defaultBlockState().setValue(net.minecraft.world.level.block.FurnaceBlock.FACING, Direction.NORTH) : null;
            }
        };
    }
}
