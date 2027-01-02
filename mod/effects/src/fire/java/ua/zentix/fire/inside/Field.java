package ua.zentix.fire.inside;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongSets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.ChunkWatchEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.Base;
import ua.zentix.base.api.Became;
import ua.zentix.base.api.BlockWriter;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Consequences;
import ua.zentix.base.api.Heat;
import ua.zentix.base.api.Shock;
import ua.zentix.base.api.Trace;
import ua.zentix.base.api.Unopened;
import ua.zentix.base.api.Visibility;
import ua.zentix.base.api.Wind;
import ua.zentix.base.api.WorkBudget;
import ua.zentix.base.api.WorldClock;
import ua.zentix.base.api.WorldRules;
import ua.zentix.fire.law.Cell;
import ua.zentix.fire.law.Fire;
import ua.zentix.fire.law.Halls;
import ua.zentix.fire.law.Marks;
import ua.zentix.fire.law.Place;
import ua.zentix.fire.law.Stuff;

/**
 * The fires of one world as one law: its blocks, its clock, who lit what, and what comes of it. Server thread; the law itself works {@link Beside} the tick,
 * and whoever needs an answer of it at once takes it back first ({@link #mine}).
 */
public final class Field implements Place, Fire.Told {
    /** The fires of nobody: read from a save that names a cause no more. */
    private static final Cause NOBODY = new Cause(new UUID(0, 0), Base.id("fire"), null, null, WorldRules.ALL);

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Base.ID);
    /** Lives with its world; what must outlive it is in {@link Burnt}. */
    private static final Supplier<AttachmentType<Field>> FIELD = ATTACHMENTS.register("fires", () -> AttachmentType.builder(h -> new Field((ServerLevel) h)).build());

    private final ServerLevel level;
    /** Not to be touched while it runs {@link #beside}, but for the smoke. */
    private final Fire fire;
    private final Beside beside;
    /** The step under way is the tick's: no thread was free for it, or a test wants it at once. */
    private boolean here, hurries;
    /** A step is done and not yet {@link #finish}ed. */
    private boolean ends, stepped;
    /** By number. One that is {@link #free} names its last cause until it is given out again. */
    private final List<Cause> causes = new ArrayList<>(List.of(NOBODY));
    private final Map<UUID, Integer> numbers = new HashMap<>();
    /** Numbers without a cause, to be given out again. */
    private final IntArrayList free = new IntArrayList();
    /** One for a cause while anything of it burns: a place it was refused stays refused to the end. Each holds a stand-in of the projectile, some KB. */
    private final Int2ObjectOpenHashMap<BlockWriter> writers = new Int2ObjectOpenHashMap<>();
    /** Fuel that was poured and has not asked the claims yet. */
    private final LongOpenHashSet poured = new LongOpenHashSet();
    /** Protected places: they do not burn. */
    private final LongOpenHashSet refused = new LongOpenHashSet();
    /** What a piece in the air carries, by its cause and the place it left. */
    private final Map<UUID, Long2ObjectLinkedOpenHashMap<Cell>> aloft = new HashMap<>();

    // ---- written down in a step ----
    private final Long2ObjectLinkedOpenHashMap<Cell> gone = new Long2ObjectLinkedOpenHashMap<>();
    /** A bit for the hash of each place in {@link #gone}: the law asks some hundred thousand times a step, and nearly none is there. */
    private final Marks marks = new Marks(1 << 12);
    private final LongOpenHashSet looks = new LongOpenHashSet();
    private final List<Cell> news = new ArrayList<>();
    /** Of those who grew weaker and have not been told of. */
    private final Set<Cell> weaker = new LinkedHashSet<>();
    /** What was told of a block's strength and char, in tenths. */
    private final Long2ObjectLinkedOpenHashMap<int[]> said = new Long2ObjectLinkedOpenHashMap<>();
    /** The same of cells that came with their chunk, until they are told of: what fire took from them before is no news, and a town that comes back would be looked at for all of it. */
    private final Long2ObjectOpenHashMap<int[]> knew = new Long2ObjectOpenHashMap<>();
    private long last;
    private final Seats seats = new Seats();
    /** By chunk, the cells no chunk's list has, for nothing of them is seen: nobody else would take them out of the law when it goes, some ten thousand in a city that burnt. */
    private final Long2ObjectOpenHashMap<LongOpenHashSet> faint = new Long2ObjectOpenHashMap<>();
    /** Commands that wait for a step to put all of it out, and those the step under way answers. */
    private final List<PutOut.Tally> outs = new ArrayList<>(), answered = new ArrayList<>();
    /** Whose strength and char are to be told, before anything is taken out. */
    private final ArrayDeque<Cell> tells = new ArrayDeque<>();
    /** Burnt through and not yet out of the world: a step goes on when all of it is. */
    private final ArrayDeque<Cell> due = new ArrayDeque<>();
    /** What burnt through and is being taken out of the world just now. */
    private LongSet taken = LongSets.EMPTY_SET;
    /** Blocks told of or taken out in one unit of work. */
    private static final int PORTION = 64;

    // the chunk asked last: a law asks for neighbours
    private @Nullable LevelChunk chunk;
    private long chunkAt = Long.MAX_VALUE;
    /** Chunks that can be changed: those round them are in memory too. Null: not now. Good for the units of one tick. */
    private final LevelChunk[] open = new LevelChunk[OPEN * OPEN];
    /** Where each of them is, and in which count of {@link #fresh} it was asked for: burning blocks are asked about in no order of their chunks. */
    private final long[] openAt = new long[open.length];
    private final int[] openIn = new int[open.length];
    private static final int OPEN = 32;
    private int count = 1;
    private int asked;
    private final BlockPos.MutableBlockPos spot = new BlockPos.MutableBlockPos();

    private Field(ServerLevel level) {
        this.level = level;
        beside = new Beside(level);
        fire = new Fire(this, this, level.getSeed());
        last = level.getGameTime();
    }

    public static Field of(ServerLevel level) {
        return level.getData(FIELD);
    }

    static @Nullable Field there(ServerLevel level) {
        return level.hasData(FIELD) ? level.getData(FIELD) : null;
    }

    public static void register(IEventBus bus) {
        ATTACHMENTS.register(bus);
        Stuffs.register();
        WorkBudget.lane(Base.id("fire"), 100, .25, Field::work);
        Became.listen((l, at, was, is) -> {
            Field f = there(l);
            if (f != null) f.became(at, was, is);
        });
        Became.listenWritten((l, in) -> {
            Field f = there(l);
            if (f != null) f.anew(in.getPos());
        });
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Load e) -> {
            if (!(e.getLevel() instanceof ServerLevel l) || !(e.getChunk() instanceof LevelChunk c)) return;
            if (c.hasData(Burnt.TYPE)) of(l).loaded(c);
            PutOut.came(l, c);
        });
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Unload e) -> {
            if (e.getLevel() instanceof ServerLevel l && e.getChunk() instanceof LevelChunk c && there(l) != null) of(l).unloaded(c);
        });
        NeoForge.EVENT_BUS.addListener((ChunkWatchEvent.Sent e) -> {
            if (e.getChunk().hasData(Burnt.TYPE)) of(e.getLevel()).show(e);
        });
    }

    // ---- what is asked and done ----

    /** The law is this thread's until the next unit of work: a step under way stands still between two of its units. */
    void mine() {
        if (beside.runs()) fresh();
        beside.stop(this::hear);
        ends |= stepped && !fire.busy();
        stepped &= fire.busy();
    }

    /** What the law has told of a cell, as far as it is known here: to be asked while the law is at work. */
    private @Nullable Cell known(BlockPos at) {
        if (!beside.runs()) return fire.at(at.getX(), at.getY(), at.getZ());
        LevelChunk in = chunk(at.getX(), at.getZ());
        Cell c = in == null || !in.hasData(Burnt.TYPE) ? null : in.getData(Burnt.TYPE).cells.get(at.asLong());
        return c == null || c.gone() ? null : c;
    }

    public void light(BlockPos at, Cause cause) {
        if (!cause.may().burns() || !level.getGameRules().getBoolean(GameRules.RULE_DOFIRETICK)) return;
        mine();
        fresh();
        fire.off = false;
        if (ready(at.getX(), at.getZ())) {
            fire.light(at.getX(), at.getY(), at.getZ(), number(cause));
            return;
        }
        // the law cannot look round it yet: it stands lit until it can
        LevelChunk in = chunk(at.getX(), at.getZ());
        Stuff s = in == null || fire.at(at.getX(), at.getY(), at.getZ()) != null ? Stuff.AIR : Stuffs.of(in.getBlockState(at));
        if (!s.fuel()) return;
        fire.put(new Cell.Saved(at.getX(), at.getY(), at.getZ(), s, s == Stuff.LEAVES || s == Stuff.GRASS, Cell.Stage.BURNS, 1, 1, 0, 0, 0, 1, number(cause), (float) Cell.CAUGHT, (float) Cell.CAUGHT, 0, 0));
        changed(fire.at(at.getX(), at.getY(), at.getZ()));
        show();
    }

    private void anew(ChunkPos at) {
        beside.after(() -> {
            fire.changed(at.x, at.z);
            beside.forget(at.x, at.z);
        });
    }

    public void gust(LevelChunk in, Predicate<BlockPos> stays) {
        anew(in.getPos());
        if (!in.hasData(Burnt.TYPE)) return;
        mine();
        fresh();
        for (Cell c : List.copyOf(in.getData(Burnt.TYPE).cells.values())) {
            BlockPos at = new BlockPos(c.x, c.y, c.z);
            if (!c.stuff.fits(Stuffs.of(in.getBlockState(at)))) {
                // one that burnt through is the law's no more, only on its way out of the world
                if (fire.take(c.x, c.y, c.z) == null) forgotten(c);
                gone.remove(at.asLong());
            } else if (c.stage() == Cell.Stage.BURNS && !stays.test(at)) {
                fire.out(c.x, c.y, c.z);
            }
        }
        if (!fire.busy()) show();
    }

    public static boolean touched(LevelChunk in) {
        return in.hasData(Burnt.TYPE);
    }

    public static boolean consumes(BlockState block) {
        Stuff s = Stuffs.of(block);
        return s.fuel() || s == Stuff.GLASS;
    }

    public void warm(BlockPos at, double seconds, Cause cause) {
        if (!cause.may().burns() || !level.getGameRules().getBoolean(GameRules.RULE_DOFIRETICK)) return;
        mine();
        fresh();
        fire.off = false;
        Stuff s = at(at.getX(), at.getY(), at.getZ());
        // the stone round a hearth is nothing to keep a cell for
        if (s != null && s.fuel()) fire.warm(at.getX(), at.getY(), at.getZ(), seconds, number(cause));
    }

    /** Whether a flame has something left to burn there; so it is said too where it cannot be told now. */
    public boolean fuel(BlockPos at) {
        fresh();
        Stuff s = world(at.getX(), at.getY(), at.getZ());
        if (s == null) return true;
        if (!s.fuel() || refused.contains(at.asLong())) return false;
        if (!beside.runs() && gone.containsKey(at.asLong())) return false;
        LevelChunk in = beside.runs() ? chunk(at.getX(), at.getZ()) : null;
        // burnt through, and still to be taken out of the world
        if (in != null && in.hasData(Burnt.TYPE) && in.getData(Burnt.TYPE).cells.get(at.asLong()) instanceof Cell b && b.gone()) return false;
        Cell c = known(at);
        return c == null || c.stage() != Cell.Stage.BURNT;
    }

    public void douse(BlockPos where, double radius, double water) {
        BlockPos at = where.immutable();
        beside.after(() -> soak(at, radius, water));
    }

    private void soak(BlockPos at, double radius, double water) {
        fresh();
        int r = Mth.ceil(radius);
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-r, -r, -r), at.offset(r, r, r)))
            if (p.distSqr(at) <= radius * radius && fire.at(p.getX(), p.getY(), p.getZ()) != null) fire.douse(p.getX(), p.getY(), p.getZ(), water);
    }

    /** A puff of wind, m round. */
    void puff(BlockPos at, int radius) {
        mine();
        fresh();
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-radius, -radius, -radius), at.offset(radius, radius, radius)))
            if (p.distSqr(at) <= radius * radius) fire.puff(p.getX(), p.getY(), p.getZ());
        if (!fire.busy()) show();
    }

    /** All of it goes out with the next step, which begins at once and also tells the players. */
    void out(PutOut.Tally asked) {
        outs.add(asked);
        for (var carried : aloft.values()) {
            for (Cell c : carried.values()) {
                if (c.stage() == Cell.Stage.BURNS) asked.blocks++;
                c.out();
            }
        }
    }

    /** The fires of a chunk that came from the save were put out while it lay there. */
    void out(LevelChunk in) {
        mine();
        fresh();
        chunk = in;
        chunkAt = in.getPos().toLong();
        for (Cell c : List.copyOf(in.getData(Burnt.TYPE).cells.values())) fire.out(c.x, c.y, c.z);
        fire.left(in.getPos().x, in.getPos().z);
        airless(in);
        fresh();
    }

    /** The server stops: what was asked for is done now. */
    void finishOut() {
        mine();
        hurries = true;
        while (!outs.isEmpty() || !answered.isEmpty()) unit();
        hurries = false;
    }

    @Override
    public void out(Cell c) {
        if (beside.runs()) beside.tell(Beside.Told.OUT, c);
        else hear(Beside.Told.OUT, c);
    }

    private void counted(Cell c) {
        for (PutOut.Tally t : answered) {
            if (c.stuff == Stuff.POOL) t.fuel++;
            else t.blocks++;
        }
    }

    public boolean burns(BlockPos at) {
        Cell c = known(at);
        return c != null && c.stage() == Cell.Stage.BURNS;
    }

    public double smoke(Vec3 at) {
        return fire.smoke(at.x, at.y, at.z);
    }

    /** Whether anything burns or fills with smoke. */
    boolean lives() {
        return fire.lives();
    }

    /** J a kg of TNT gives at the burst; kg of oxygen it takes for the rest, and of soot it leaves. */
    private static final double BURSTS = 4.6e6, BREATHES = .79, SOOTS = .05;

    /** What a burst does to fires that burn already: its front tears their flames off where it comes straight to them, and its gas is in the air of a room that burns. */
    private void burst(Vec3 at, double kg, Cause cause) {
        mine();
        if (fire.idle()) return;
        fresh();
        // one look for those that stand together: a town has ten thousand flames, and a salvo comes at once
        Map<Long, Boolean> seen = new HashMap<>();
        for (Cell c : fire.alight()) {
            Vec3 middle = new Vec3(c.x + .5, c.y + .5, c.z + .5);
            double peak = Shock.peak(Math.sqrt(middle.distanceToSqr(at)), kg);
            if (c.gone() || c.stage() != Cell.Stage.BURNS || peak < Fire.TEARS) continue;
            if (!seen.computeIfAbsent(BlockPos.asLong(c.x >> 1, c.y >> 1, c.z >> 1), k -> sees(at, middle, new BlockPos(c.x, c.y, c.z)))) continue;
            fire.front(c.x, c.y, c.z, peak);
        }
        BlockPos in = BlockPos.containing(at);
        fire.gas(in.getX(), in.getY(), in.getZ(), BURSTS * kg, BREATHES * kg, SOOTS * kg, number(cause));
        if (!fire.busy()) show();
    }

    public void heat(Heat heat, Cause cause) {
        if (heat instanceof Heat.Pulse p && p.burst() > 0) burst(p.at(), p.burst(), cause);
        if (!cause.may().burns() || !level.getGameRules().getBoolean(GameRules.RULE_DOFIRETICK)) return;
        mine();
        fresh();
        fire.off = false;
        // a cause gets its number only with what it warms: most explosions reach nothing that burns
        switch (heat) {
            case Heat.Pulse p -> pulse(p, cause);
            case Heat.Fall f -> fall(f, cause);
        }
    }

    private void pulse(Heat.Pulse p, Cause cause) {
        BlockPos at = BlockPos.containing(p.at());
        int r = Mth.ceil(Math.min(p.reach(), 16));
        for (BlockPos q : BlockPos.betweenClosed(at.offset(-r, -r, -r), at.offset(r, r, r))) {
            Stuff s = at(q.getX(), q.getY(), q.getZ());
            if (s == null || !s.fuel()) continue;
            Vec3 middle = Vec3.atCenterOf(q);
            double touch = p.on(middle.distanceTo(p.at())) / Fire.TOUCH;
            if (touch < .2 || !sees(p.at(), middle, q)) continue;
            // uneven, as splinters and grain are: some of what stands at the same distance catches, some chars
            fire.warm(q.getX(), q.getY(), q.getZ(), touch * (.3 + 1.4 * RandomSource.create(q.asLong()).nextDouble()), number(cause));
        }
    }

    /** Nothing that shuts between; {@code to} itself does not count. */
    private boolean sees(Vec3 from, Vec3 to, BlockPos end) {
        Vec3 way = to.subtract(from);
        int n = Mth.ceil(way.length() * 2);
        for (int i = 1; i < n; i++) {
            int x = Mth.floor(from.x + way.x * i / n), y = Mth.floor(from.y + way.y * i / n), z = Mth.floor(from.z + way.z * i / n);
            if (x == end.getX() && y == end.getY() && z == end.getZ()) return true;
            Stuff s = at(x, y, z);
            if (s == null || s == Stuff.STONE || s == Stuff.LOG || s == Stuff.BOARDS) return false;
        }
        return true;
    }

    /** Burning things land on what is highest under them. */
    private void fall(Heat.Fall f, Cause cause) {
        if (f.fuel() == Heat.Fuel.LIQUID) {
            pool(f, cause);
            return;
        }
        RandomSource random = RandomSource.create(BlockPos.containing(f.at()).asLong());
        int n = Mth.clamp(Mth.ceil(f.kg() * (f.fuel() == Heat.Fuel.CHARGE ? 4 : 2)), 1, 64);
        for (int i = 0; i < n; i++) {
            double way = random.nextDouble() * Math.PI * 2, far = f.spread() * Math.sqrt(random.nextDouble());
            int x = Mth.floor(f.at().x + Math.cos(way) * far), z = Mth.floor(f.at().z + Math.sin(way) * far), y = Mth.floor(f.at().y) + 1;
            for (int k = 0; k < 5; k++, y--) {
                Stuff s = at(x, y, z);
                if (s == null || s == Stuff.WATER) break;
                if (s == Stuff.AIR) continue;
                fire.warm(x, y, z, f.fuel() == Heat.Fuel.EMBERS ? 6 : 20, number(cause));
                break;
            }
        }
    }

    /** kg of a thin layer of fuel on the ground that burn on a square metre in a second: petrol, a fifth of a deep pool's (Babrauskas; Mealy 2011). */
    private static final double LAYER = .011;

    /** Fuel falls to what is under it, runs down and lies on as many places as it was strewn over: the fewer there are, the longer each burns. */
    private void pool(Heat.Fall f, Cause cause) {
        int x = Mth.floor(f.at().x), y = Mth.floor(f.at().y), z = Mth.floor(f.at().z);
        // it may be told from inside the block that was hit
        for (int k = 0; k < 2 && at(x, y, z) != Stuff.AIR; k++) y++;
        // and it floats
        for (int k = 0; k < 64 && at(x, y, z) == Stuff.WATER; k++) y++;
        if (at(x, y, z) != Stuff.AIR) return;
        y = lands(x, y, z);
        if (y == Integer.MIN_VALUE) return;
        int most = Mth.clamp((int) Math.round(Math.PI * f.spread() * f.spread()), 1, 256);
        int x0 = x, z0 = z;
        PriorityQueue<int[]> edge = new PriorityQueue<>(Comparator.<int[]>comparingInt(p -> p[1]).thenComparingInt(p -> (p[0] - x0) * (p[0] - x0) + (p[2] - z0) * (p[2] - z0)));
        LongOpenHashSet seen = new LongOpenHashSet();
        List<int[]> lies = new ArrayList<>();
        edge.add(new int[]{x, y, z});
        seen.add(BlockPos.asLong(x, y, z));
        while (!edge.isEmpty() && lies.size() < most) {
            int[] p = edge.poll();
            lies.add(p);
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int a = p[0] + d[0], c = p[2] + d[1], b = p[1];
                // splashes reach a step up
                if (at(a, b, c) != Stuff.AIR) b++;
                if (at(a, b, c) != Stuff.AIR || (b = lands(a, b, c)) == Integer.MIN_VALUE || !seen.add(BlockPos.asLong(a, b, c))) continue;
                edge.add(new int[]{a, b, c});
            }
        }
        double seconds = f.kg() / (LAYER * lies.size());
        for (int i = 0; i < lies.size(); i++) {
            int[] p = lies.get(i);
            poured.add(BlockPos.asLong(p[0], p[1], p[2]));
            // the edge is thin and goes out first
            fire.pour(p[0], p[1], p[2], seconds * (1.2 - .4 * (i + .5) / lies.size()), number(cause));
        }
    }

    /** Height of the air over what is under a place; none within reach: the least int. */
    private int lands(int x, int y, int z) {
        for (int k = 0; k < 64; k++, y--) {
            Stuff under = at(x, y - 1, z);
            if (under == null) break;
            if (under != Stuff.AIR) return y;
        }
        return Integer.MIN_VALUE;
    }

    public void moved(BlockPos from, @Nullable BlockPos to, int piece, Cause cause) {
        BlockPos left = from.immutable(), lies = to == null ? null : to.immutable();
        // where a town comes down hundreds move in every tick: the law does not stop for them
        Cell with = beside.runs() && to == null ? known(from) : null;
        beside.after(() -> carry(left, lies, piece, cause, with));
    }

    /** @param with what burnt there when the piece left: the law may have looked meanwhile, found the block gone and let go of it. One that burnt through and is no more has nothing to take along, one that stays as char has that. */
    private void carry(BlockPos from, @Nullable BlockPos to, int piece, Cause cause, @Nullable Cell with) {
        var carried = aloft.get(cause.event());
        if (to != null) {
            Cell c = carried == null ? null : carried.remove(from.asLong());
            if (c != null) {
                fresh();
                fire.lay(to.getX(), to.getY(), to.getZ(), c);
                // into the chunk's list at once: it may be saved before the next step
                changed(fire.at(to.getX(), to.getY(), to.getZ()));
            }
        } else if (piece < 0) {
            if (carried != null) carried.remove(from.asLong());
        } else {
            Cell c = fire.take(from.getX(), from.getY(), from.getZ());
            if (c == null && with != null && (with.stage() == Cell.Stage.BURNT || with.saved().fuel() > 0)) c = with;
            if (c != null) {
                // it leaves the law while that is still to put it out
                if (!outs.isEmpty() || !answered.isEmpty()) {
                    if (c.stage() == Cell.Stage.BURNS) for (var asked : List.of(outs, answered)) for (PutOut.Tally t : asked) t.blocks++;
                    c.out();
                }
                aloft.computeIfAbsent(cause.event(), k -> new Long2ObjectLinkedOpenHashMap<>()).put(from.asLong(), c);
                return;
            }
        }
        if (carried != null && carried.isEmpty()) aloft.remove(cause.event());
    }

    private int number(Cause cause) {
        return numbers.computeIfAbsent(cause.event(), k -> {
            if (free.isEmpty()) {
                causes.add(cause);
                return causes.size() - 1;
            }
            int n = free.popInt();
            causes.set(n, cause);
            return n;
        });
    }

    /** Fewer causes and writers than this are not looked through. */
    private static final int FEW = 64;
    private int many = FEW;

    /**
     * Lets go of causes nothing carries and of writers of fires that are out, between two steps. In a world at war something always burns: waiting for the
     * last flame would keep every blast since the start. Looked through each time they have doubled, so the price is spread over the blasts.
     */
    private void forget() {
        if (numbers.size() + writers.size() < many) return;
        IntOpenHashSet used = new IntOpenHashSet();
        for (var carried : aloft.values()) for (Cell c : carried.values()) used.add(c.by());
        for (Cell c : gone.values()) used.add(c.by());
        // lit since the last step; its block may be gone already, but the step still asks and tells of it
        for (Cell c : news) used.add(c.by());
        for (Cell c : weaker) used.add(c.by());
        fire.acting(used::add);
        for (LevelChunk c : aired) if (c.hasData(Burnt.TYPE)) for (Halls.Air a : c.getData(Burnt.TYPE).airs) used.add(a.by());
        writers.keySet().removeIf((int n) -> !used.contains(n));
        for (Cell c : fire.cells()) used.add(c.by());
        numbers.values().removeIf(n -> {
            if (used.contains((int) n)) return false;
            free.add((int) n);
            return true;
        });
        many = Math.max(FEW, 2 * (numbers.size() + writers.size()));
    }

    /** Causes and writers kept now; public for tests. */
    public int held() {
        mine();
        return numbers.size() + writers.size();
    }

    /** For tests: blocks there that are at rest and marked too faintly to be seen. */
    public int unseen(ChunkPos at) {
        mine();
        int n = 0;
        for (Cell c : fire.cells()) if (c.x >> 4 == at.x && c.z >> 4 == at.z && c.shown() == 0 && c.rests()) n++;
        return n;
    }

    /** For tests: whether anything is kept of a chunk. */
    public boolean keeps(ChunkPos at) {
        mine();
        if (beside.knows(at) || faint.containsKey(at.toLong())) return true;
        for (Cell c : fire.cells()) if (c.x >> 4 == at.x && c.z >> 4 == at.z) return true;
        return false;
    }

    // ---- the law's world ----

    @Override
    public boolean spreads(int by) {
        Cause cause = causes.get(by);
        return Consequences.of(cause).spreads(cause);
    }

    /** Asked anew by everyone who comes from outside: a chunk may have gone since. */
    private void fresh() {
        chunkAt = Long.MAX_VALUE;
        count++;
    }

    private static int slot(int chunkX, int chunkZ) {
        return chunkX & OPEN - 1 | (chunkZ & OPEN - 1) * OPEN;
    }

    /** Null where a change could not be written now: there the fire waits. */
    private @Nullable LevelChunk chunkReady(int x, int z) {
        int slot = slot(x >> 4, z >> 4);
        long at = ChunkPos.asLong(x >> 4, z >> 4);
        if (openAt[slot] == at && openIn[slot] == count) return open[slot];
        LevelChunk c = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
        for (int i = -1; i <= 1 && c != null; i++) for (int k = -1; k <= 1; k++) if (level.getChunkSource().getChunkNow((x >> 4) + i, (z >> 4) + k) == null) c = null;
        openAt[slot] = at;
        openIn[slot] = count;
        return open[slot] = c;
    }

    private @Nullable LevelChunk chunk(int x, int z) {
        long at = ChunkPos.asLong(x >> 4, z >> 4);
        if (at != chunkAt) {
            chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
            chunkAt = at;
        }
        return chunk;
    }

    private @Nullable Stuff world(int x, int y, int z) {
        LevelChunk c = chunkReady(x, z);
        return c == null ? null : Stuffs.of(c.getBlockState(spot.set(x, y, z)));
    }

    @Override
    public @Nullable Stuff at(int x, int y, int z) {
        Stuff s;
        if (beside.runs()) {
            BlockState copy = beside.at(x, y, z);
            s = copy == null ? null : Stuffs.of(copy);
        } else {
            s = world(x, y, z);
        }
        if (s == null || !s.fuel() && s != Stuff.GLASS) return s;
        long key = BlockPos.asLong(x, y, z);
        return marks.may(key) && gone.containsKey(key) ? Stuff.AIR : !refused.isEmpty() && refused.contains(key) ? Stuff.STONE : s;
    }

    @Override
    public boolean ready(int x, int z) {
        return beside.runs() ? beside.ready(x, z) : chunkReady(x, z) != null;
    }

    @Override
    public int top(int x, int z) {
        if (beside.runs()) return beside.top(x, z);
        LevelChunk c = chunkReady(x, z);
        return c == null ? Integer.MAX_VALUE : c.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
    }

    @Override
    public void anew(int x, int y, int z) {
        beside.forget(x, y, z);
    }

    private Biome biome(BlockPos at) {
        return (beside.runs() ? beside.climate() : level.getBiomeManager()).getBiome(at).value();
    }

    /** Rain and heat of the biome: a savanna is dry, a jungle wet (game numbers). */
    @Override
    public double damp(int x, int y, int z, double common) {
        var climate = biome(new BlockPos(x, y, z)).getModifiedClimateSettings();
        return Math.clamp(.1 + .8 * climate.downfall() - (climate.temperature() > 1.5 ? .2 : 0), 0, 1);
    }

    @Override
    public boolean rains(int x, int y, int z) {
        BlockPos at = new BlockPos(x, y, z);
        return biome(at).getPrecipitationAt(at) == Biome.Precipitation.RAIN;
    }

    /** Stays among the chunk's cells until its block is out of the world: a save in between must not bring it back whole. */
    @Override
    public void gone(Cell c) {
        long key = BlockPos.asLong(c.x, c.y, c.z);
        gone.put(key, c);
        marks.add(key);
        if (beside.runs()) beside.tell(Beside.Told.GONE, c);
        else hear(Beside.Told.GONE, c);
    }

    @Override
    public void changed(Cell c) {
        Beside.Told of = c.stage() == Cell.Stage.BURNS || c.stage() == Cell.Stage.BURNT ? Beside.Told.BURNS : Beside.Told.CHANGED;
        if (beside.runs()) beside.tell(of, c);
        else hear(of, c);
    }

    @Override
    public void forgotten(Cell c) {
        if (beside.runs()) beside.tell(Beside.Told.FORGOTTEN, c);
        else hear(Beside.Told.FORGOTTEN, c);
    }

    @Override
    public void faint(Cell c) {
        if (beside.runs()) beside.tell(Beside.Told.FAINT, c);
        else hear(Beside.Told.FAINT, c);
    }

    /** What the law told goes into the chunk's list, and is kept for the end of the step. */
    private void hear(Beside.Told of, Cell c) {
        if (of == Beside.Told.OUT) {
            counted(c);
            return;
        }
        long key = BlockPos.asLong(c.x, c.y, c.z);
        if (of == Beside.Told.FAINT) {
            faint.computeIfAbsent(ChunkPos.asLong(c.x >> 4, c.z >> 4), k -> new LongOpenHashSet()).add(key);
            return;
        }
        LevelChunk in = chunk(c.x, c.z);
        // it left while the law was at work: what it did there is still to be saved with it
        if (in == null) in = beside.chunk(c.x >> 4, c.z >> 4);
        if (of == Beside.Told.FORGOTTEN) {
            said.remove(key);
            knew.remove(key);
            // one that goes with its chunk stays in the chunk's own list, to be saved with it
            if (in != null && in.hasData(Burnt.TYPE) && !leaving && in.getData(Burnt.TYPE).cells.remove(key) != null) {
                looks.add(key);
                in.setUnsaved(true);
            }
            return;
        }
        if (in == null) return;
        Burnt b = in.getData(Burnt.TYPE);
        b.cells.put(key, c);
        in.setUnsaved(true);
        if (of == Beside.Told.GONE) return;
        b.causes = causes;
        looks.add(key);
        if (of == Beside.Told.BURNS) news.add(c);
    }

    private void refuse(BlockPos at) {
        refused.add(at.asLong());
        fire.changed(at.getX(), at.getY(), at.getZ());
    }

    private void became(BlockPos at, BlockState was, BlockState is) {
        Stuff now = Stuffs.of(is);
        if (Stuffs.of(was) == now) return;
        // the law itself burnt that through
        boolean ours = now == Stuff.AIR && taken.contains(at.asLong());
        int x = at.getX(), y = at.getY(), z = at.getZ();
        beside.after(() -> {
            beside.forget(x, y, z);
            if (!ours) fire.changed(x, y, z);
        });
    }

    /** Another block stands there than the one that burnt: it is new. */
    void another(BlockPos where, BlockState now) {
        BlockPos at = where.immutable();
        beside.after(() -> replaced(at, now));
    }

    private void replaced(BlockPos at, BlockState now) {
        Cell c = fire.at(at.getX(), at.getY(), at.getZ());
        if (c == null || c.stuff.fits(Stuffs.of(now))) return;
        fresh();
        fire.take(at.getX(), at.getY(), at.getZ());
        if (!fire.busy()) show();
    }

    // ---- chunks come and go ----
    private boolean leaving;

    private void loaded(LevelChunk c) {
        Burnt b = c.getData(Burnt.TYPE);
        Burnt.Read read = b.read;
        if (read == null) return;
        mine();
        b.read = null;
        b.causes = causes;
        int[] by = read.causes().stream().mapToInt(x -> x == null ? 0 : number(x)).toArray();
        chunk = c;
        chunkAt = c.getPos().toLong();
        for (Cell.Saved s : read.cells())
            fire.put(new Cell.Saved(c.getPos().getBlockX(s.x()), s.y(), c.getPos().getBlockZ(s.z()), s.stuff(), s.alive(), s.stage(), s.heat(), s.fuel(), s.charred(), s.soot(), s.wet(), s.ember(),
                    s.by() < by.length ? by[s.by()] : 0, s.cover(), s.outer(), s.deep(), s.coals()));
        // a save may come before the law's next look at them
        b.airs = read.airs().stream().map(a -> a.by() < 0 ? a : a.by(a.by() < by.length ? by[a.by()] : 0)).toList();
        b.airs.forEach(fire::put);
        if (!b.airs.isEmpty()) aired.add(c);
        for (Cell.Saved s : read.cells()) {
            Cell cell = fire.at(c.getPos().getBlockX(s.x()), s.y(), c.getPos().getBlockZ(s.z()));
            if (cell == null) continue;
            long key = BlockPos.asLong(cell.x, cell.y, cell.z);
            b.cells.put(key, cell);
            knew.put(key, new int[]{strength(cell), charred(cell)});
        }
        fresh();
    }

    private void unloaded(LevelChunk c) {
        fresh();
        int slot = slot(c.getPos().x, c.getPos().z);
        if (open[slot] == c) open[slot] = null;
        if (beside.runs() && (c.hasData(Burnt.TYPE) || beside.chunk(c.getPos().x, c.getPos().z) != null)) {
            mine();
            if (c.hasData(Burnt.TYPE)) c.setUnsaved(true);
        }
        // those beside it cannot be changed now
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) anew(new ChunkPos(c.getPos().x + x, c.getPos().z + z));
        aired.remove(c);
        fire.left(c.getPos().x, c.getPos().z);
        LongOpenHashSet unseen = faint.remove(c.getPos().toLong());
        if (unseen != null) {
            mine();
            leaving = true;
            for (long k : unseen) fire.take(BlockPos.getX(k), BlockPos.getY(k), BlockPos.getZ(k));
            leaving = false;
        }
        if (!c.hasData(Burnt.TYPE)) return;
        leaving = true;
        for (Cell x : new ArrayList<>(c.getData(Burnt.TYPE).cells.values())) {
            if (fire.at(x.x, x.y, x.z) == x) fire.take(x.x, x.y, x.z);
            // saved as burnt out: it goes when the chunk is back
            else gone.remove(BlockPos.asLong(x.x, x.y, x.z));
        }
        leaving = false;
        fresh();
    }

    // ---- the clock ----

    private static boolean work(MinecraftServer server) {
        for (ServerLevel l : server.getAllLevels()) {
            Field f = there(l);
            if (f != null && f.unit()) return true;
        }
        return false;
    }

    private boolean unit() {
        // the chunks of a world come and go between two ticks, not between two units
        int tick = level.getServer().getTickCount();
        if (tick != asked || !due.isEmpty()) fresh();
        asked = tick;
        if (beside.serve()) return true;
        if (beside.runs()) {
            if (beside.waits(fire.every())) {
                // a step is due by now and no thread is to spare: this one is done here, bit by bit
                mine();
                here = true;
            } else if (!beside.collect(this::hear)) {
                return false;
            }
            mine();
        }
        if (fire.busy()) {
            // taken back in every tick, it may never have got a thread
            here |= beside.waits(fire.every());
            if (!here && beside.serve()) return true;
            if (!here && !hurries) {
                beside.start(fire);
                return false;
            }
            if (!fire.work()) return true;
            mine();
        }
        if (ends) {
            ends = false;
            finish();
            return true;
        }
        if (!tells.isEmpty()) {
            for (int i = 0; i < PORTION && !tells.isEmpty(); i++) tell(tells.poll());
            return true;
        }
        if (!due.isEmpty()) {
            through();
            return !due.isEmpty();
        }
        long now = level.getGameTime();
        if (now - last < fire.every() && now >= last && outs.isEmpty()) return false;
        forget();
        double dt = Math.min(fire.longest(), (now - last) / 20.);
        last = now;
        if (dt <= 0 && outs.isEmpty()) return false;
        if (fire.idle() && outs.isEmpty()) {
            // the next fire asks the claims anew
            refused.clear();
            writers.clear();
            if (!toldFar.isEmpty()) far(List.of());
            toldFar.clear();
            aired.forEach(Field::airless);
            aired.clear();
            fire.rest();
            beside.clear();
            return false;
        }
        fire.off = !level.getGameRules().getBoolean(GameRules.RULE_DOFIRETICK);
        if (fire.off || !outs.isEmpty()) fire.out();
        answered.addAll(outs);
        outs.clear();
        begin(dt);
        return true;
    }

    private void begin(double dt) {
        marks.clear();
        for (long key : gone.keySet()) marks.add(key);
        Wind wind = Wind.at(level).low();
        fire.windX = wind.x() * wind.speed();
        fire.windZ = wind.z() * wind.speed();
        fire.day = WorldClock.pace(level);
        fire.rain = level.isRaining() && level.dimensionType().hasSkyLight();
        beside.next();
        here = false;
        stepped = true;
        fire.begin(dt);
    }

    /** Steps between two looks at the air of rooms for the save: a save has it at most so much older than the fire itself. */
    private static final int AIRS = 5;
    private int steps;
    private Set<LevelChunk> aired = new HashSet<>();

    /** Each chunk keeps the air of the rooms that begin in it. */
    private void airs() {
        Map<LevelChunk, List<Halls.Air>> by = new HashMap<>();
        for (Halls.Air a : fire.airs()) {
            LevelChunk in = chunk(Place.x(a.first()), Place.z(a.first()));
            if (in != null) by.computeIfAbsent(in, k -> new ArrayList<>()).add(a);
        }
        for (LevelChunk c : aired) if (!by.containsKey(c)) airless(c);
        by.forEach((c, l) -> {
            Burnt b = c.getData(Burnt.TYPE);
            b.airs = l;
            b.causes = causes;
            c.setUnsaved(true);
        });
        aired = new HashSet<>(by.keySet());
    }

    private static void airless(LevelChunk c) {
        if (!c.hasData(Burnt.TYPE) || c.getData(Burnt.TYPE).airs.isEmpty()) return;
        c.getData(Burnt.TYPE).airs = List.of();
        c.setUnsaved(true);
    }

    /** What the step did goes into the world. */
    private void finish() {
        beside.rest();
        if (steps++ % AIRS == 0) airs();
        // a protected place that caught goes out at once and never burns again
        Int2ObjectOpenHashMap<List<BlockPos>> ask = new Int2ObjectOpenHashMap<>();
        for (Cell c : news) if (c.stage() == Cell.Stage.BURNS && c.stuff != Stuff.POOL && !weaker.contains(c) && !said.containsKey(BlockPos.asLong(c.x, c.y, c.z))) ask.computeIfAbsent(c.by(), k -> new ArrayList<>()).add(new BlockPos(c.x, c.y, c.z));
        for (long k : poured.toLongArray()) {
            BlockPos p = BlockPos.of(k);
            Cell c = fire.at(p.getX(), p.getY(), p.getZ());
            if (c == null || c.stuff != Stuff.POOL) poured.remove(k);
            else ask.computeIfAbsent(c.by(), x -> new ArrayList<>()).add(p);
        }
        ask.int2ObjectEntrySet().forEach(e -> {
            List<BlockPos> may = new ArrayList<>(e.getValue());
            writer(e.getIntKey()).filter(may);
            LongOpenHashSet good = new LongOpenHashSet();
            may.forEach(p -> good.add(p.asLong()));
            for (BlockPos p : e.getValue()) {
                boolean yes = good.contains(p.asLong());
                if (!yes && (chunk(p.getX(), p.getZ()) == null || !writer(e.getIntKey()).ready(p))) continue;
                poured.remove(p.asLong());
                if (yes) {
                    caught(p, e.getIntKey());
                    continue;
                }
                refuse(p);
                fire.take(p.getX(), p.getY(), p.getZ());
            }
        });
        weaker.addAll(news);
        news.clear();
        // each word of it is a question about a whole building: it goes with what burns through, which the law gathers
        boolean over = !fire.lives();
        weaker.removeIf(c -> {
            boolean now = over || c.gone() || fire.moment(c);
            if (now) tells.add(c);
            return now;
        });
        due.addAll(gone.values());
        show();
        long now = level.getGameTime();
        if (Trace.on()) seats.look(level, fire.alight(), causes, now);
        else seats.forget();
        if (now - lastFar >= FAR_EVERY || now < lastFar) {
            lastFar = now;
            far(gathered());
        }
        List<PutOut.Tally> done = List.copyOf(answered);
        answered.clear();
        done.forEach(PutOut.Tally::part);
    }

    /** A block that answers fire itself, such as TNT, does not burn: it goes, and does what its author has ruled. */
    private void caught(BlockPos p, int by) {
        BlockState now = level.getBlockState(p);
        if (!Stuffs.answers(now)) return;
        fire.take(p.getX(), p.getY(), p.getZ());
        // while it still stands, as the game does it
        now.onCaughtFire(level, p, null, causes.get(by).player(level));
        List<BlockPos> went = writer(by).set(new BlockWriter.Portion().add(p, now, now.getFluidState().createLegacyBlock()));
        writer(by).wake(went);
    }

    /** In tenths, as they are told. */
    private static int strength(Cell c) {
        return (int) Math.ceil(c.strength() * 10);
    }

    public String last(BlockPos at, int within) {
        mine();
        return fire.burning().stream().filter(c -> at.distSqr(new BlockPos(c.x, c.y, c.z)) < within * within).map(c -> (c.x - at.getX()) + " " + (c.y - at.getY()) + " " + (c.z - at.getZ()) + " " + c).toList().toString();
    }

    /** For tests: the same of a place; -1: fire has not touched it. */
    public int strength(BlockPos at) {
        Cell c = known(at);
        return c == null ? -1 : strength(c);
    }

    private static int charred(Cell c) {
        return (int) (c.charred() * 10);
    }

    private void tell(Cell c) {
        if (fire.at(c.x, c.y, c.z) != c || c.stuff == Stuff.POOL) return;
        int[] was = said.computeIfAbsent(BlockPos.asLong(c.x, c.y, c.z), k -> knew.containsKey(k) ? knew.remove(k) : new int[]{10, 0});
        int left = strength(c), charred = charred(c);
        if (left == was[0] && charred == was[1]) return;
        Cause cause = causes.get(c.by());
        BlockPos p = new BlockPos(c.x, c.y, c.z);
        if (left != was[0]) Consequences.of(cause).weakened(level, p, left / 10f, cause);
        if (charred != was[1]) Consequences.of(cause).charred(level, p, charred / 10f, cause);
        was[0] = left;
        was[1] = charred;
    }

    /** Takes some of the blocks that burnt through out of the world; one whose chunk is not ready now waits for the next step. */
    private void through() {
        Int2ObjectOpenHashMap<List<Cell>> by = new Int2ObjectOpenHashMap<>();
        for (int i = 0; i < PORTION && !due.isEmpty(); i++) {
            Cell c = due.poll();
            if (gone.get(BlockPos.asLong(c.x, c.y, c.z)) == c && ready(c.x, c.z)) by.computeIfAbsent(c.by(), k -> new ArrayList<>()).add(c);
        }
        by.int2ObjectEntrySet().forEach(e -> {
            Cause cause = causes.get(e.getIntKey());
            BlockWriter writer = writer(e.getIntKey());
            BlockWriter.Portion portion = new BlockWriter.Portion();
            List<BlockPos> may = new ArrayList<>();
            for (Cell c : e.getValue()) {
                long key = BlockPos.asLong(c.x, c.y, c.z);
                gone.remove(key);
                LevelChunk in = chunkReady(c.x, c.z);
                if (in.getData(Burnt.TYPE).cells.remove(key, c)) looks.add(key);
                BlockPos p = BlockPos.of(key);
                if (Stuffs.of(in.getBlockState(p)) == c.stuff) may.add(p);
                // something was put there since it burnt through
                else fire.changed(p.getX(), p.getY(), p.getZ());
            }
            List<BlockPos> all = List.copyOf(may);
            writer.filter(may);
            var good = new LongOpenHashSet();
            for (BlockPos p : may) {
                good.add(p.asLong());
                Consequences.of(cause).weakened(level, p, 0, cause);
                BlockState now = level.getBlockState(p);
                var held = BlockWriter.held(level, p);
                if (now.hasBlockEntity()) Unopened.falls(level, p);
                portion.add(p, now, now.getFluidState().createLegacyBlock(), held);
            }
            for (BlockPos p : all) if (!good.contains(p.asLong())) refuse(p);
            taken = good;
            List<BlockPos> went = writer.set(portion);
            taken = LongSets.EMPTY_SET;
            // one that stayed for all that is no air
            went.forEach(p -> good.remove(p.asLong()));
            for (long k : good) fire.changed(BlockPos.getX(k), BlockPos.getY(k), BlockPos.getZ(k));
            writer.wake(went);
        });
        show();
    }

    private BlockWriter writer(int by) {
        return writers.computeIfAbsent(by, k -> BlockWriter.of(level, causes.get(k)));
    }

    // ---- to the clients ----

    private void show() {
        Map<Long, IntArrayList> by = new HashMap<>();
        for (long k : looks) {
            BlockPos p = BlockPos.of(k);
            Cell c = fire.at(p.getX(), p.getY(), p.getZ());
            IntArrayList l = by.computeIfAbsent(ChunkPos.asLong(p), x -> new IntArrayList());
            l.add(Seen.place(p.getX(), p.getY(), p.getZ()));
            l.add(c == null ? 0 : c.looks());
        }
        looks.clear();
        by.forEach((at, l) -> {
            ChunkPos c = new ChunkPos(at);
            LevelChunk in = level.getChunkSource().getChunkNow(c.x, c.z);
            if (in == null) return;
            in.setUnsaved(true);
            Seen.tell(level, c, l);
        });
    }

    private void show(ChunkWatchEvent.Sent e) {
        mine();
        IntArrayList l = new IntArrayList();
        for (Cell c : e.getChunk().getData(Burnt.TYPE).cells.values()) {
            if (c.looks() == 0 || !c.stuff.fits(Stuffs.of(e.getChunk().getBlockState(spot.set(c.x, c.y, c.z))))) continue;
            l.add(Seen.place(c.x, c.y, c.z));
            l.add(c.looks());
        }
        if (!l.isEmpty()) Seen.tell(e.getPlayer(), e.getPos(), l);
    }

    /** For the lab: what {@code seconds} would do, at once. */
    public void hurry(double seconds) {
        hurry(seconds, true);
    }

    /** @param aside the law works beside the tick, which waits for it; else on this thread, as where none is free. The same comes of both. */
    public void hurry(double seconds, boolean aside) {
        mine();
        fresh();
        hurries = !aside;
        for (double t = 0; t < seconds; t += fire.every() / 20.) {
            while (beside.runs() || fire.busy() || ends || !tells.isEmpty() || !due.isEmpty()) {
                unit();
                beside.await();
            }
            begin(Math.min(seconds - t, fire.every() / 20.));
        }
        hurries = false;
    }

    /** Ticks between two looks for {@link Seen.Far}; how many to one player. */
    static final int FAR_EVERY = 40;
    private static final int FAR_MOST = 48;
    private final Set<UUID> toldFar = new HashSet<>();
    private long lastFar;

    /** Smoke of a fire is seen from much further than its blocks, until haze closes (one burning block lifts it a hundred metres, and that is a dot only beyond): players whose chunks do not reach it are told where it burns. */
    private void far(List<double[]> all) {
        for (ServerPlayer p : level.players()) {
            List<Seen.Far> to = new ArrayList<>();
            for (double[] a : all) {
                double x = a[0] / a[3] + .5, y = a[1] / a[3] + .5, z = a[2] / a[3] + .5;
                if (p.distanceToSqr(x, y, z) > Visibility.CLEAR * Visibility.CLEAR || p.getChunkTrackingView().contains(new ChunkPos(Mth.floor(x) >> 4, Mth.floor(z) >> 4))) continue;
                to.add(new Seen.Far((float) x, (float) y, (float) z, (float) a[3], (float) Math.sqrt(a[4] / Math.PI)));
            }
            to.sort(Comparator.comparingDouble(f -> p.distanceToSqr(f.x(), f.y(), f.z())));
            // an empty list once: the last of them went out or came near
            if (!to.isEmpty()) toldFar.add(p.getUUID());
            else if (!toldFar.remove(p.getUUID())) continue;
            Seen.tell(p, to.subList(0, Math.min(FAR_MOST, to.size())));
        }
    }

    /** Burning blocks by cubes of 16: sums of place by flames, of flames, and their number. */
    private List<double[]> gathered() {
        Long2ObjectLinkedOpenHashMap<double[]> by = new Long2ObjectLinkedOpenHashMap<>();
        for (Cell c : fire.alight()) {
            double f = c.gone() ? 0 : c.flames();
            if (f <= 0) continue;
            double[] s = by.computeIfAbsent(BlockPos.asLong(c.x >> 4, c.y >> 4, c.z >> 4), k -> new double[5]);
            s[0] += c.x * f;
            s[1] += c.y * f;
            s[2] += c.z * f;
            s[3] += f;
            s[4]++;
        }
        return List.copyOf(by.values());
    }

    /** For tests: burning blocks. */
    public int burning() {
        mine();
        int n = 0;
        for (Cell c : fire.cells()) if (c.stage() == Cell.Stage.BURNS) n++;
        return n;
    }

    /** For tests: burning blocks nearer than so many metres; those of others may burn elsewhere, or wait at the edge of what is in memory. */
    public int burning(BlockPos at, int near) {
        mine();
        int n = 0;
        for (Cell c : fire.cells()) if (c.stage() == Cell.Stage.BURNS && at.closerThan(new BlockPos(c.x, c.y, c.z), near)) n++;
        return n;
    }
}
