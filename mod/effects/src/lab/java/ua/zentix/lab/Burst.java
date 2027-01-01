package ua.zentix.lab;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.Base;
import ua.zentix.base.api.BlockWindow;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.WorkBudget;
import ua.zentix.base.api.WorldRules;
import ua.zentix.blast.api.Detonation;
import ua.zentix.blast.law.Blast;
import ua.zentix.blast.law.Room;
import ua.zentix.blast.run.Blasts;
import ua.zentix.destruction.api.Destruction;
import ua.zentix.destruction.law.Blown;
import ua.zentix.destruction.law.Break;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Given;
import ua.zentix.destruction.law.Stuff;

/**
 * The trial of the new law of bursts ({@link Blown}) in the running game beside today's way: one house, one TNT of a weight that is asked for, lit for four seconds. The new law
 * says which blocks go and when; the picture, the harm, the sound, how pieces fly and where they come to rest are today's. Nothing but what it names goes: the event may not let fall what has lost its
 * support ({@link WorldRules#falls}), and far glass stands. For nobody's game: the lab is in no jar.
 */
public final class Burst {
    /** Where the charge is, from the house's corner. */
    public enum Place {
        /** In the left room, a block over the floor. */
        INSIDE(new BlockPos(4, 1, 5)),
        /** On the ground at the front wall, between two windows. */
        WALL(new BlockPos(12, 0, -1)),
        /** The same, and a lamp post four blocks behind it. */
        POST(new BlockPos(12, 0, -1));

        final BlockPos at;

        Place(BlockPos at) {
            this.at = at;
        }
    }

    public enum Way {
        /** Today's. */
        TODAY,
        /** The new law, asked when the fuse is out: the TNT waits for the answer. */
        LAW,
        /** The new law, asked when the fuse is lit. */
        AHEAD
    }

    /**
     * @param first the wait is that of the first burst of its weight in a game, when the law still has to work out the same charge on bare ground; else of any later one
     * @param changed somebody takes a block out of the house two seconds after the fuse was lit: an answer given before is worth nothing
     */
    public record Take(Place place, double kg, Way way, boolean brick, boolean changed, boolean first) {
        @Override
        public String toString() {
            return String.format(Locale.ROOT, "%s %.0f kg %s%s%s%s", place, kg, way, brick ? " brick" : "", changed ? " changed" : "", first ? " first" : "").toLowerCase(Locale.ROOT);
        }
    }

    /** Blocks looked at round the charge: to the sides, and up. */
    private static final int WIDE = 32, HIGH = 32;
    private static final int FUSE = 80, HELD = 4;
    /** The world is asked whether it is still the same so many ticks before the answer is due. */
    private static final int LOOKS = 2;
    /** Speed of a block that is blown out though no wave of today's came to it, m/s (est.): it lets go and drops. */
    private static final double DROPS = 1;
    /** How long an answer took, s of its thread, by what was asked: a take in pictures, whose time runs slower than the clock, and the take of its sound wait alike. */
    private static final Map<String, Double> TOOK = new ConcurrentHashMap<>();
    private static final List<Burst> RUNNING = new ArrayList<>();
    private static boolean on;

    /** A copy of the land, from the house's corner: 0 is the first free layer over the ground. */
    static final class Land implements Cells {
        private final int x0, z0, wide = 2 * WIDE + 1, high = HIGH;
        private final Stuff[] stuff = new Stuff[wide * wide * high];
        final List<int[]> blocks = new ArrayList<>();
        private final Cells beyond;

        Land(BlockWindow window, BlockPos corner, BlockPos charge) {
            x0 = charge.getX() - WIDE;
            z0 = charge.getZ() - WIDE;
            Cells world = Destruction.cells(window);
            beyond = (x, y, z) -> world.at(x + corner.getX(), y + corner.getY(), z + corner.getZ());
            for (int x = 0, i = 0; x < wide; x++) for (int z = 0; z < wide; z++) for (int y = 0; y < high; y++, i++) {
                stuff[i] = beyond.at(x + x0, y, z + z0);
                if (stuff[i].form() != Stuff.Form.VOID) blocks.add(new int[]{x + x0, y, z + z0});
            }
        }

        @Override
        public Stuff at(int x, int y, int z) {
            int a = x - x0, b = z - z0;
            return a >= 0 && b >= 0 && a < wide && b < wide && y >= 0 && y < high ? stuff[(a * wide + b) * high + y] : beyond.at(x, y, z);
        }

        boolean same(Land l) {
            return Arrays.equals(stuff, l.stuff);
        }
    }

    /** @param seconds of its thread; {@code wall}: by the clock */
    public record Answer(Land land, List<Blown.Gone> gone, double seconds, double wall) {}

    private final ServerLevel level;
    private final BlockPos corner;
    private final Take take;
    private PrimedTnt tnt;
    private @Nullable Entity table;
    private final Map<BlockPos, BlockState> house = new HashMap<>();
    /** Of the house, what has left its place. */
    private final Set<BlockPos> left = new HashSet<>();
    private CompletableFuture<Answer> answer;
    private CompletableFuture<Land> now;
    private BlockWindow.Shot looked;
    private int ticks, asked, last, fired, went;
    private boolean gone, over;
    /** ns on the server's thread: of a copy of the land, the longest; of a tick, its beginning and the longest. */
    private long copy, began, longest;
    /** Seconds from the lit fuse to the burst. */
    public double burst;

    private Burst(ServerLevel level, BlockPos corner, Take take) {
        this.level = level;
        this.corner = corner.immutable();
        this.take = take;
    }

    // ---- the house ----

    private interface Put {
        void at(int x, int y, int z, BlockState s);
    }

    /** As {@code house.Home} of the laws' own measures has it, block by block: two storeys, 17 by 11, two rooms a floor. 854 blocks. */
    public static void build(ServerLevel level, BlockPos corner, Take take) {
        BlockState w = (take.brick ? Blocks.BRICKS : Blocks.OAK_PLANKS).defaultBlockState(), post = (take.brick ? Blocks.BRICKS : Blocks.OAK_LOG).defaultBlockState(),
                floor = (take.brick ? Blocks.LIGHT_GRAY_CONCRETE : Blocks.OAK_PLANKS).defaultBlockState(), glass = Blocks.GLASS.defaultBlockState(), air = Blocks.AIR.defaultBlockState();
        Put put = (x, y, z, s) -> level.setBlock(corner.offset(x, y, z), s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        for (int s = 0; s < 2; s++) {
            int y = 5 * s;
            for (int x = 0; x <= 16; x++) for (int z = 0; z <= 10; z++) {
                boolean side = x == 0 || x == 16 || z == 0 || z == 10, corners = (x == 0 || x == 8 || x == 16) && (z == 0 || z == 10);
                for (int k = 0; k < 4; k++) put.at(x, y + k, z, corners ? post : side || x == 8 && !(z == 5 && k < 2) ? w : air);
                put.at(x, y + 4, z, floor);
            }
            for (int x : new int[]{3, 5, 11, 13}) for (int z : new int[]{0, 10}) put.at(x, y + 2, z, glass);
            for (int z : new int[]{3, 7}) for (int x : new int[]{0, 16}) put.at(x, y + 2, z, glass);
        }
        for (int y = 0; y < 2; y++) put.at(4, y, 0, air);
        for (int z = 8; z < 10; z++) put.at(14, 4, z, air);
        if (take.place == Place.POST) {
            for (int y = 0; y < 4; y++) put.at(12, y, -5, Blocks.OAK_FENCE.defaultBlockState());
            put.at(12, 4, -5, Blocks.LANTERN.defaultBlockState());
        }
    }

    // ---- the law ----

    static BlockWindow.Shot shot(ServerLevel level, BlockPos charge) {
        // what the front asks for beyond the house: 60 blocks each way
        return BlockWindow.shot(level, new BoundingBox(charge).inflatedBy(64));
    }

    /** Any thread. */
    public static Answer ask(BlockWindow shot, BlockPos corner, Place place, double kg) {
        long wall = System.nanoTime(), own = ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime();
        Land land = new Land(shot, corner, place.at);
        List<Blown.Gone> gone = Blown.burst(land, land.blocks, place.at.getX(), place.at.getY(), place.at.getZ(), kg);
        return new Answer(land, gone, (ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime() - own) / 1e9, (System.nanoTime() - wall) / 1e9);
    }

    private String key() {
        return take.place + " " + take.kg + " " + take.brick + " " + take.first;
    }

    /**
     * Asks a house that stands, so that the compiler has met the law, and keeps how long an answer takes: the first of its weight, and a later one. Off the server's thread.
     */
    public static CompletableFuture<Void> ready(ServerLevel level, BlockPos corner, Take take) {
        Burst b = new Burst(level, corner, take);
        if (take.way == Way.TODAY || TOOK.containsKey(b.key())) return CompletableFuture.completedFuture(null);
        BlockWindow shot = shot(level, corner.offset(take.place.at));
        return WorkBudget.background("blast", () -> {
            double cold = ask(shot, b.corner, take.place, take.kg).seconds;
            ask(shot, b.corner, take.place, take.kg);
            forget();
            double first = ask(shot, b.corner, take.place, take.kg).seconds, later = ask(shot, b.corner, take.place, take.kg).seconds;
            TOOK.put(b.key(), take.first ? first : later);
            Base.LOG.info("BURST {}: the law takes, s of its thread: before the compiler has met this case {}, the first of its weight {}, later ones {}", take, cold, first, later);
            return null;
        });
    }

    /** The law keeps the answer of bare ground for a weight and a height; the next one of them is a first again. */
    private static void forget() {
        try {
            var kept = Class.forName(Blown.class.getName() + "$Bare").getDeclaredField("KEPT");
            kept.setAccessible(true);
            ((Map<?, ?>) kept.get(null)).clear();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Puts the law's answer in the place of today's. How a piece flies is today's law's to say: of the blocks it takes too as it had it, of the others by the same law for one that has given. */
    private void instead(Blast b, Answer a) {
        Map<Long, float[]> fly = new HashMap<>();
        for (int i = 0; i < b.size; i++) fly.put(b.place[i], new float[]{b.vx[i], b.vy[i], b.vz[i], b.crushed[i] ? 1 : 0, b.seconds[i]});
        b.told();
        Set<Long> goes = new HashSet<>();
        for (Blown.Gone g : a.gone) goes.add(Room.key(g.x() + corner.getX(), g.y() + corner.getY(), g.z() + corner.getZ()));
        int known = 0, still = 0;
        for (Blown.Gone g : a.gone) {
            int x = g.x() + corner.getX(), y = g.y() + corner.getY(), z = g.z() + corner.getZ();
            float[] v = fly.get(Room.key(x, y, z));
            if (g.fell()) {
                b.goes(x, y, z, g.when(), 0, 0, 0, false);
                continue;
            }
            if (v != null) {
                known++;
                b.goes(x, y, z, g.when(), v[0], v[1], v[2], v[3] > 0);
                continue;
            }
            double dx = x + .5 - b.x, dy = y + .5 - b.y, dz = z + .5 - b.z, d = Math.max(.1, Math.sqrt(dx * dx + dy * dy + dz * dz)), in = Math.max(0, d - .8) / d;
            dx /= d;
            dy /= d;
            dz /= d;
            double px = b.x + dx * d * in, py = b.y + dy * d * in, pz = b.z + dz * d * in;
            long s = Given.ask(a.land, g.x(), g.y(), g.z(), b.wave.peakAt(px, py, pz), b.wave.impulseAt(px, py, pz), dx, dy, dz);
            double speed = Math.max(DROPS, Break.speed(s)), sx = dx + Break.wayX(s), sy = dy + Break.wayY(s), sz = dz + Break.wayZ(s), l = Math.max(1e-3, Math.sqrt(sx * sx + sy * sy + sz * sz));
            if (Break.speed(s) == 0) still++;
            b.goes(x, y, z, g.when(), sx / l * speed, sy / l * speed, sz / l * speed, false);
        }
        // the pit in the ground is no part of the law and stays today's, but not under what stands
        int pit = 0;
        for (var e : fly.entrySet()) {
            int x = BlockPos.getX(e.getKey()), y = BlockPos.getY(e.getKey()), z = BlockPos.getZ(e.getKey());
            if (y >= corner.getY() || a.land.at(x - corner.getX(), 0, z - corner.getZ()).form() != Stuff.Form.VOID && !goes.contains(Room.key(x, corner.getY(), z))) continue;
            float[] v = e.getValue();
            b.goes(x, y, z, v[4], v[0], v[1], v[2], v[3] > 0);
            pit++;
        }
        b.sort();
        Base.LOG.info("BURST {}: the law takes {} of {} blocks, {} of them fall; today's law takes {} of these by itself; {} have no wave to fly by; {} of the ground; first {} s, last {} s", take, a.gone.size(), a.land.blocks.size(),
                a.gone.stream().filter(Blown.Gone::fell).count(), known, still, pit, a.gone.isEmpty() ? 0 : a.gone.getFirst().when(), a.gone.isEmpty() ? 0 : a.gone.getLast().when());
    }

    // ---- the take ----

    /** Lights the TNT beside or in a house that stands. Server thread. */
    public static Burst light(ServerLevel level, BlockPos corner, Take take) {
        if (!on) {
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ServerTickEvent.Pre e) -> RUNNING.forEach(b -> b.began = System.nanoTime()));
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ServerTickEvent.Post e) -> RUNNING.removeIf(b -> !b.tick()));
            NeoForge.EVENT_BUS.addListener((ServerStoppingEvent e) -> RUNNING.clear());
        }
        on = true;
        Burst b = new Burst(level, corner, take);
        for (BlockPos p : BlockPos.betweenClosed(corner.offset(0, 0, -5), corner.offset(16, 9, 10))) if (!level.getBlockState(p).isAir()) b.house.put(p.immutable(), level.getBlockState(p));
        BlockPos at = corner.offset(take.place.at);
        if (take.place == Place.INSIDE) {
            // the law's own measure has it a block over the floor: a barrel that is no block of the world bears it
            Display.BlockDisplay under = new Display.BlockDisplay(EntityType.BLOCK_DISPLAY, level);
            CompoundTag looks = new CompoundTag();
            looks.put(Display.BlockDisplay.TAG_BLOCK_STATE, NbtUtils.writeBlockState(Blocks.BARREL.defaultBlockState()));
            under.load(looks);
            under.setPos(Vec3.atLowerCornerOf(at.below()));
            level.addFreshEntity(b.table = under);
        }
        b.tnt = new PrimedTnt(level, at.getX() + .5, at.getY(), at.getZ() + .5, null);
        b.tnt.setDeltaMovement(Vec3.ZERO);
        b.tnt.setNoGravity(true);
        b.tnt.setFuse(FUSE);
        level.addFreshEntity(b.tnt);
        if (take.way == Way.AHEAD) b.asks();
        RUNNING.add(b);
        return b;
    }

    /** What runs is given up: the next take is not to hear it. Server thread. */
    public static void stop() {
        RUNNING.forEach(Burst::away);
        RUNNING.clear();
    }

    private void away() {
        tnt.discard();
        if (table != null) table.discard();
    }

    private BlockWindow.Shot copied() {
        long t = System.nanoTime();
        BlockWindow.Shot shot = shot(level, corner.offset(take.place.at));
        copy = Math.max(copy, System.nanoTime() - t);
        return shot;
    }

    private void asks() {
        BlockWindow shot = copied();
        asked = ticks;
        now = null;
        answer = WorkBudget.background("blast", () -> ask(shot, corner, take.place, take.kg));
    }

    /** Ticks the answer takes: as long as it took its thread, were the game's own time slowed for a take; where it runs as it is, it is waited for besides. */
    private int takes() {
        return (int) Math.ceil(20 * TOOK.getOrDefault(key(), answer.isDone() ? answer.join().seconds : 0.));
    }

    /** False: over. */
    private boolean tick() {
        if (began != 0) longest = Math.max(longest, System.nanoTime() - began);
        ticks++;
        if (take.changed && ticks == FUSE / 2) level.setBlockAndUpdate(corner.offset(2, 1, 0), Blocks.AIR.defaultBlockState());
        if (!gone) goes();
        else if (!tnt.isRemoved()) tnt.setFuse(HELD);
        int was = left.size();
        for (var h : house.entrySet()) if (level.getBlockState(h.getKey()) != h.getValue()) left.add(h.getKey());
        if (was == 0 && !left.isEmpty() && gone) went = ticks;
        if (left.size() != was || !gone || Destruction.falls(level, corner, 64)) last = ticks;
        if (ticks - last < 100) return true;
        over = true;
        Base.LOG.info("BURST {}: {} of {} blocks have left their places; the burst {} s after the fuse was lit, first block out of the world {} ticks after the fire, all at rest at {} s; the longest server tick {} ms, a copy of the land {} ms{}", take, left.size(), house.size(), burst, went - fired, last / 20.,
                longest / 1e6, copy / 1e6, answer == null || answer.isCompletedExceptionally() ? "" : String.format(Locale.ROOT, "; the law %.2f s of its thread, %.2f s by the clock", answer.join().seconds, answer.join().wall));
        return false;
    }

    private void goes() {
        int fuse = FUSE - ticks;
        // it waits for the answer, swollen as at its end; near 0 the players' own count of it would take it away before the burst
        tnt.setFuse(Math.max(HELD, fuse + 1));
        if (take.way == Way.TODAY) {
            if (fuse <= 0) go(null);
            return;
        }
        if (fuse <= 0 && answer == null) asks();
        if (answer != null && answer.isCompletedExceptionally()) {
            Base.LOG.error("BURST {}: the law has failed, nothing goes off", take, answer.exceptionNow());
            gone = true;
            away();
            return;
        }
        if (answer == null || fuse > LOOKS || ticks - asked < takes() - LOOKS || !answer.isDone()) return;
        if (now == null) {
            BlockWindow.Shot shot = looked = copied();
            now = WorkBudget.background("blast", () -> new Land(shot, corner, take.place.at));
        }
        if (fuse > 0 || ticks - asked < takes() || !now.isDone()) return;
        Answer a = answer.join();
        // and what goes still stands in this very tick
        if (a.land.same(now.join()) && a.gone.stream().allMatch(g -> looked.current(level, g.x() + corner.getX(), g.y() + corner.getY(), g.z() + corner.getZ()))) go(a);
        else {
            Base.LOG.info("BURST {}: the house is not as it was when the law was asked: asked again", take);
            asks();
        }
    }

    private void go(@Nullable Answer a) {
        gone = true;
        burst = ticks / 20.;
        WorldRules may = a == null ? WorldRules.ALL : new WorldRules(true, true, true, true, false);
        Detonation d = Detonation.of(Vec3.atCenterOf(corner.offset(take.place.at)), take.kg, Cause.of(Base.id("lab"), null, null, may));
        if (a != null) Blasts.ALL.instead.put(d, b -> instead(b, a));
        // seen until the fire is there
        d.go(level, x -> {
            fired = ticks;
            Blasts.ALL.instead.remove(d);
            away();
        });
    }

    // ---- for tests ----

    boolean over() {
        return over;
    }

    int lost() {
        return left.size();
    }

    /** What has left its place is what the law has named, block by block. */
    boolean asNamed() {
        Set<BlockPos> named = new HashSet<>();
        for (Blown.Gone g : answer().gone) named.add(corner.offset(g.x(), g.y(), g.z()));
        return left.equals(named);
    }

    Answer answer() {
        return answer.join();
    }
}
