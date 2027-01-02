package ua.zentix.lab;

import java.lang.management.ManagementFactory;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceLocation;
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
import ua.zentix.base.api.Consequences;
import ua.zentix.base.api.Dice;
import ua.zentix.base.api.WorkBudget;
import ua.zentix.base.api.WorldRules;
import ua.zentix.blast.api.Detonation;
import ua.zentix.blast.law.Blast;
import ua.zentix.blast.law.Room;
import ua.zentix.blast.run.Blasts;
import ua.zentix.destruction.api.Destruction;
import ua.zentix.destruction.law.Blown;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Strained;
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
     * @param with {@code brick}: a house of brick and concrete; {@code changed}: somebody takes a block out of the house two seconds after the fuse was lit, an answer given before is worth nothing;
     *             {@code first}: the wait is that of the first burst of its weight in a game, when the law still has to work out the same charge on bare ground, else of any later one; {@code cold}: the law is not asked before, as at the very first burst after a start; {@code twice}:
     *             when all has come to rest another charge is lit in the same place, on what lies there now; {@code again}: this is that one
     */
    public record Take(Place place, double kg, Way way, Set<String> with) {
        boolean has(String word) {
            return with.contains(word);
        }

        Take second() {
            Set<String> more = new HashSet<>(with);
            more.removeAll(Set.of("twice", "changed"));
            more.add("again");
            return new Take(place, kg, way, more);
        }

        @Override
        public String toString() {
            return String.format(Locale.ROOT, "%s %.0f kg %s %s", place, kg, way, String.join(" ", new TreeSet<>(with))).strip().toLowerCase(Locale.ROOT);
        }
    }

    /** Blocks looked at round the charge: to the sides, and up. */
    private static final int WIDE = 32, HIGH = 32;
    /** Blocks of ground under the charge that the laws may ask for. */
    private static final int GROUND = 8;
    /** Share of its strength from which a block shows cracks: the least the game draws. */
    private static final double CRACKS = .2;
    private static final int FUSE = 80, HELD = 4;
    /** The world is asked whether it is still the same so many ticks before the answer is due. */
    private static final int LOOKS = 2;
    /** The dice of every take: what differs between two is what they are taken for. */
    private static final long NUMBER = 1;
    /** How long an answer took, s of its thread, by what was asked: a take in pictures, whose time runs slower than the clock, and the take of its sound wait alike. */
    private static final Map<String, Double> TOOK = new ConcurrentHashMap<>();
    private static final List<Burst> RUNNING = new ArrayList<>();
    /** Second bursts to be lit, after the look at those that run. */
    private static final List<Runnable> NEXT = new ArrayList<>();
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

    /**
     * @param strained what stands and has been strained: it wears cracks
     * @param today  today's law asked over the same copy, from the house's corner: how pieces fly is its to say, and the same in every take
     * @param seconds of its thread; {@code wall}: by the clock
     */
    public record Answer(Land land, List<Blown.Gone> gone, List<Strained.Block> strained, Blast today, double seconds, double wall) {}

    private final ServerLevel level;
    private final BlockPos corner;
    private final Take take;
    /** From the corner. */
    private BlockPos charge;
    private PrimedTnt tnt;
    private @Nullable Entity table;
    private final Map<BlockPos, BlockState> house = new HashMap<>();
    /** Of the house, what has left its place. */
    private final Set<BlockPos> left = new HashSet<>();
    private CompletableFuture<Answer> answer;
    private CompletableFuture<Land> now;
    private BlockWindow.Shot looked;
    private int ticks, asked, last, fired, went;
    private @Nullable UUID event;
    private boolean gone, over;
    /** The second burst, once it is lit. */
    @Nullable Burst then;
    int hanging;
    /** ns on the server's thread: of a copy of the land, the longest; of a tick, its beginning and the longest. */
    private long copy, began, longest;
    /** Seconds from the lit fuse to the burst. */
    public double burst;

    private Burst(ServerLevel level, BlockPos corner, Take take) {
        this.level = level;
        this.corner = corner.immutable();
        this.take = take;
        charge = take.place.at;
    }

    // ---- what becomes of the blocks ----

    /** Of the house's blocks: how many left as a piece or with one, how many of these came to rest as blocks, how many went to bits at once, how many on the way or as they landed. */
    public record Fates(int flew, int rest, int bits, int late) {}

    private static final ResourceLocation ORIGIN = Base.id("lab_burst");
    private final Set<BlockPos> flew = new HashSet<>(), rest = new HashSet<>(), bits = new HashSet<>();

    private static void moved(BlockPos from, @Nullable BlockPos to, int piece) {
        for (Burst b : RUNNING) if (b.house.containsKey(from)) {
            (to != null ? b.rest : piece < 0 ? b.bits : b.flew).add(from);
            // another may come to lie there before the tick is over, and the world never shows the place empty
            b.left.add(from);
        }
    }

    Fates fates() {
        int late = (int) bits.stream().filter(flew::contains).count();
        return new Fates(flew.size(), (int) rest.stream().filter(p -> !bits.contains(p)).count(), bits.size() - late, late);
    }

    // ---- the house ----

    private interface Put {
        void at(int x, int y, int z, BlockState s);
    }

    /** As {@code house.Home} of the laws' own measures has it, block by block: two storeys, 17 by 11, two rooms a floor. 854 blocks. */
    public static void build(ServerLevel level, BlockPos corner, Take take) {
        BlockState w = (take.has("brick") ? Blocks.BRICKS : Blocks.OAK_PLANKS).defaultBlockState(), post = (take.has("brick") ? Blocks.BRICKS : Blocks.OAK_LOG).defaultBlockState(),
                floor = (take.has("brick") ? Blocks.LIGHT_GRAY_CONCRETE : Blocks.OAK_PLANKS).defaultBlockState(), glass = Blocks.GLASS.defaultBlockState(), air = Blocks.AIR.defaultBlockState();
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
        // what the front asks for beyond the house: 60 blocks each way, and four of the ground. All the rock to the bottom of the world was four fifths of the copy
        BoundingBox b = new BoundingBox(charge);
        return BlockWindow.shot(level, new BoundingBox(b.minX() - 64, b.minY() - GROUND, b.minZ() - 64, b.maxX() + 64, b.maxY() + 64, b.maxZ() + 64));
    }

    /** Any thread. */
    public static Answer ask(BlockWindow shot, BlockPos corner, BlockPos charge, double kg) {
        long wall = System.nanoTime(), own = ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime();
        Land land = new Land(shot, corner, charge);
        Strained.Said said = Strained.burst(land, land.blocks, charge.getX(), charge.getY(), charge.getZ(), kg, CRACKS);
        // the wait is the price of the new law alone
        double seconds = (ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime() - own) / 1e9, clock = (System.nanoTime() - wall) / 1e9;
        Blast today = new Blast();
        Vec3 at = Vec3.atCenterOf(charge);
        today.run(land, at.x, at.y, at.z, kg, 0, 0, 0, Blast.CRATER);
        return new Answer(land, said.gone(), said.strained(), today, seconds, clock);
    }

    private String key() {
        return take.place + " " + take.kg + " " + take.has("brick") + " " + take.has("first");
    }

    /**
     * Asks a house that stands, so that the compiler has met the law, and keeps how long an answer takes: the first of its weight, and a later one. Off the server's thread.
     */
    public static CompletableFuture<Void> ready(ServerLevel level, BlockPos corner, Take take) {
        Burst b = new Burst(level, corner, take);
        if (take.way == Way.TODAY || take.has("cold") || TOOK.containsKey(b.key())) return CompletableFuture.completedFuture(null);
        BlockWindow shot = shot(level, corner.offset(take.place.at));
        return WorkBudget.background("blast", () -> {
            double cold = ask(shot, b.corner, take.place.at, take.kg).seconds;
            ask(shot, b.corner, take.place.at, take.kg);
            forget();
            double first = ask(shot, b.corner, take.place.at, take.kg).seconds, later = ask(shot, b.corner, take.place.at, take.kg).seconds;
            TOOK.put(b.key(), take.has("first") ? first : later);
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

    /**
     * Puts the law's answer in the place of today's. What becomes of a block is today's law's to say, by one rule for all: what its wave or its gases push is knocked out, as they push it; what
     * nothing of today's pushes, and what the new law says has lost its hold, comes down whole, as what loses its hold does today.
     */
    private void instead(Blast b, Answer a) {
        Blast w = a.today;
        Map<Long, Integer> by = new HashMap<>();
        for (int i = 0; i < w.size; i++) by.put(w.place[i], i);
        b.told();
        Set<Long> goes = new HashSet<>();
        for (Blown.Gone g : a.gone) goes.add(Room.key(g.x(), g.y(), g.z()));
        int pushed = 0, let = 0;
        int cx = corner.getX(), cy = corner.getY(), cz = corner.getZ();
        for (Blown.Gone g : a.gone) {
            int x = g.x() + cx, y = g.y() + cy, z = g.z() + cz;
            Integer i = g.fell() ? null : by.get(Room.key(g.x(), g.y(), g.z()));
            if (i != null) {
                pushed++;
                b.goes(x, y, z, g.when(), w.vx[i], w.vy[i], w.vz[i], w.crushed[i]);
                continue;
            }
            let++;
            b.drops(x, y, z, g.when());
        }
        // the pit in the ground is no part of the law and stays today's, but not under what stands
        int pit = 0;
        for (int i = 0; i < w.size; i++) {
            int x = BlockPos.getX(w.place[i]), y = BlockPos.getY(w.place[i]), z = BlockPos.getZ(w.place[i]);
            if (y >= 0 || a.land.at(x, 0, z).form() != Stuff.Form.VOID && !goes.contains(Room.key(x, 0, z))) continue;
            b.goes(x + cx, y + cy, z + cz, w.seconds[i], w.vx[i], w.vy[i], w.vz[i], w.crushed[i]);
            pit++;
        }
        for (Strained.Block c : a.strained) b.bent.put(Room.key(c.x() + cx, c.y() + cy, c.z() + cz), (float) c.share());
        b.sort();
        Base.LOG.info("BURST {}: {} blocks that stand wear cracks, the hardest at {} of its strength", take, a.strained.size(), a.strained.stream().mapToDouble(Strained.Block::share).max().orElse(0));
        Base.LOG.info("BURST {}: the law takes {} of {} blocks: {} knocked out as today's law has it, {} let go whole ({} of them fell); {} of the ground; first {} s, last {} s", take, a.gone.size(),
                a.land.blocks.size(), pushed, let, a.gone.stream().filter(Blown.Gone::fell).count(), pit, a.gone.isEmpty() ? 0 : a.gone.getFirst().when(), a.gone.isEmpty() ? 0 : a.gone.getLast().when());
    }

    // ---- the take ----

    /** Lights the TNT beside or in a house that stands. Server thread. */
    public static Burst light(ServerLevel level, BlockPos corner, Take take) {
        if (!on) {
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ServerTickEvent.Pre e) -> RUNNING.forEach(b -> b.began = System.nanoTime()));
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ServerTickEvent.Post e) -> {
                RUNNING.removeIf(b -> !b.tick());
                List.copyOf(NEXT).forEach(Runnable::run);
                NEXT.clear();
            });
            Consequences.register(ORIGIN, new Consequences() {
                @Override
                public void moved(ServerLevel level, BlockPos from, @Nullable BlockPos to, int piece, Cause cause) {
                    Burst.moved(from, to, piece);
                }
            });
            NeoForge.EVENT_BUS.addListener((ServerStoppingEvent e) -> {
                RUNNING.clear();
                NEXT.clear();
            });
        }
        on = true;
        Burst b = new Burst(level, corner, take);
        for (BlockPos p : BlockPos.betweenClosed(corner.offset(0, 0, -5), corner.offset(16, 9, 10))) if (!level.getBlockState(p).isAir()) b.house.put(p.immutable(), level.getBlockState(p));
        // on what the first one has left there
        while (take.has("again") && !level.getBlockState(corner.offset(b.charge)).isAir()) b.charge = b.charge.above();
        BlockPos at = corner.offset(b.charge);
        if (take.place == Place.INSIDE && level.getBlockState(at.below()).isAir()) {
            // the law's own measure has it a block over the floor: a barrel that is no block of the world bears it
            Display.BlockDisplay under = new Display.BlockDisplay(EntityType.BLOCK_DISPLAY, level);
            CompoundTag looks = new CompoundTag();
            looks.put(Display.BlockDisplay.TAG_BLOCK_STATE, NbtUtils.writeBlockState(Blocks.BARREL.defaultBlockState()));
            under.load(looks);
            under.setPos(Vec3.atLowerCornerOf(at.below()));
            level.addFreshEntity(b.table = under);
        }
        if (take.has("again")) Base.LOG.info("BURST {}: the charge lies at {} from the corner of the house, on {}", take, b.charge.toShortString(), level.getBlockState(at.below()).getBlock());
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
        NEXT.clear();
    }

    private void away() {
        tnt.discard();
        if (table != null) table.discard();
    }

    private BlockWindow.Shot copied() {
        long t = System.nanoTime(), own = ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime(), loaded = ManagementFactory.getClassLoadingMXBean().getTotalLoadedClassCount(), swept = swept();
        BlockWindow.Shot shot = shot(level, corner.offset(charge));
        long took = System.nanoTime() - t;
        copy = Math.max(copy, took);
        Base.LOG.info("BURST {}: a copy of the land in {} ms, {} of them at work, {} classes loaded, the collector {} ms", take, took / 1e6, (ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime() - own) / 1e6,
                ManagementFactory.getClassLoadingMXBean().getTotalLoadedClassCount() - loaded, swept() - swept);
        return shot;
    }

    private static long swept() {
        return ManagementFactory.getGarbageCollectorMXBeans().stream().mapToLong(g -> g.getCollectionTime()).sum();
    }

    private void asks() {
        BlockWindow shot = copied();
        asked = ticks;
        now = null;
        answer = WorkBudget.background("blast", () -> ask(shot, corner, charge, take.kg));
    }

    /** Ticks the answer takes: as long as it took its thread, were the game's own time slowed for a take; where it runs as it is, it is waited for besides. */
    private int takes() {
        double own = answer.isDone() ? answer.join().seconds : 0;
        return (int) Math.ceil(20 * (take.has("cold") ? own : TOOK.getOrDefault(key(), own)));
    }

    /** False: over. */
    private boolean tick() {
        if (began != 0) longest = Math.max(longest, System.nanoTime() - began);
        ticks++;
        if (take.has("changed") && ticks == FUSE / 2) level.setBlockAndUpdate(corner.offset(2, 1, 0), Blocks.AIR.defaultBlockState());
        if (!gone) goes();
        else if (!tnt.isRemoved()) tnt.setFuse(HELD);
        int was = left.size();
        for (var h : house.entrySet()) if (level.getBlockState(h.getKey()) != h.getValue()) left.add(h.getKey());
        if (went == 0 && gone && !left.isEmpty()) went = ticks;
        if (left.size() != was || !gone || Destruction.falls(level, corner, 64)) last = ticks;
        if (ticks - last < 100) return true;
        over = true;
        if (take.has("twice")) NEXT.add(() -> then = light(level, corner, take.second()));
        hanging = hanging();
        if (event != null) Dice.SAME.remove(event);
        Base.LOG.info("BURST {}: {} of {} blocks have left their places: {}; the burst {} s after the fuse was lit, first block out of the world {} ticks after the fire, all at rest at {} s, {} blocks hang on nothing; the longest server tick {} ms, a copy of the land {} ms{}", take, left.size(), house.size(), fates(), burst, went - fired, last / 20., hanging,
                longest / 1e6, copy / 1e6, answer == null || answer.isCompletedExceptionally() ? "" : String.format(Locale.ROOT, "; the law %.2f s of its thread, %.2f s by the clock", answer.join().seconds, answer.join().wall));
        return false;
    }

    /** Blocks that stand or lie round the charge and have no way to the ground from block to block. */
    private int hanging() {
        Land l = new Land(shot(level, corner.offset(charge)), corner, charge);
        Set<BlockPos> left = new HashSet<>();
        for (int[] b : l.blocks) left.add(new BlockPos(b[0], b[1], b[2]));
        ArrayDeque<BlockPos> next = new ArrayDeque<>(left.stream().filter(p -> p.getY() == 0).toList());
        left.removeAll(next);
        while (!next.isEmpty()) {
            BlockPos p = next.poll();
            for (Direction d : Direction.values()) if (left.remove(p.relative(d))) next.add(p.relative(d));
        }
        return left.size();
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
            now = WorkBudget.background("blast", () -> new Land(shot, corner, charge));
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
        Cause cause = Cause.of(ORIGIN, null, null, may);
        event = cause.event();
        Dice.SAME.put(event, NUMBER);
        Detonation d = Detonation.of(Vec3.atCenterOf(corner.offset(charge)), take.kg, cause);
        Base.LOG.info("BURST {}: goes off {} s after the fuse was lit", take, burst);
        if (a != null) {
            // of a second burst rubble far from the house too
            for (Blown.Gone g : a.gone) {
                BlockPos p = corner.offset(g.x(), g.y(), g.z());
                house.putIfAbsent(p, level.getBlockState(p));
            }
            Blasts.ALL.instead.put(d, b -> instead(b, a));
        }
        // seen until the fire is there
        d.go(level, x -> {
            fired = ticks;
            Blasts.ALL.instead.remove(d);
            away();
        });
    }

    // ---- for tests ----

    private static final Set<Integer> MADE = new HashSet<>();

    /** Flat land of its own, far from every other test's. */
    static BlockPos land(net.minecraft.gametest.framework.GameTestHelper test, int number) {
        BlockPos at = new BlockPos(-60_000 + 320 * number, 0, 60_000);
        if (!MADE.add(number)) return at;
        Own.after(test, () -> MADE.remove(number));
        var level = test.getLevel();
        int cx = at.getX() >> 4, cz = at.getZ() >> 4;
        Own.hold(test, cx - 7, cz - 7, cx + 9, cz + 9);
        for (int x = -7; x <= 9; x++) for (int z = -7; z <= 9; z++) level.getChunk(cx + x, cz + z);
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-24, -3, -24), at.offset(40, -1, 34))) level.setBlock(p, Blocks.DIRT.defaultBlockState(), 2);
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-24, 0, -24), at.offset(40, 31, 34))) if (!level.getBlockState(p).isAir()) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        return at;
    }

    boolean over() {
        return over;
    }

    int lost() {
        return left.size();
    }

    /** Every block that has left is a piece and then a block again or bits, or bits at once. */
    boolean allEnd() {
        Fates f = fates();
        return f.flew + f.bits == left.size() && f.rest + f.late == f.flew;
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
