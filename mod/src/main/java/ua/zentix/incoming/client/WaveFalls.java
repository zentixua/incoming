package ua.zentix.incoming.client;

import com.mojang.blaze3d.systems.RenderSystem;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import ua.zentix.destruction.client.sweep.Cells;
import ua.zentix.destruction.client.sweep.Cut;
import ua.zentix.destruction.client.sweep.Law;
import ua.zentix.destruction.client.sweep.Sweep;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.map.VoxyCells;
import ua.zentix.incoming.client.nuclear.ClientNuclear;
import ua.zentix.incoming.client.replay.Replay;
import ua.zentix.incoming.compat.LodSections;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.nuclear.Detonation;

/**
 * Houses break as the nuclear wave reaches them, near and far alike. While the missile flies, what each chunk loses (the world as it stands less its ruins,
 * {@link RuinsAhead}) is cut into pieces and put on the graphics card ({@link Sweep}). As the front comes to a chunk its picture changes to the ruins, near by the chunk's own
 * sections, far away Voxy's, and the pieces stand where the blocks stood until the front reaches each. Render thread, but for the cutting.
 */
public final class WaveFalls {
    /**
     * The smallest thing cut takes about so many pixels, 3 to this; farther off cells of two, four, eight, sixteen blocks go as one, so that at any distance a
     * house still falls apart in as many pieces as the eye tells. What falls by fewer than {@link #LEAST} pixels only changes to its ruins.
     */
    private static final double CELL = Double.parseDouble(System.getProperty("incoming.falls.cell", "6")), LEAST = 2;
    private static final boolean ON = !Boolean.getBoolean("incoming.falls.off");
    /** The near picture changes so long before the front, s; the far one, which Voxy makes anew at its own pace. */
    private static final double NEAR_LEAD = .06, FAR_LEAD = Double.parseDouble(System.getProperty("incoming.falls.lead", "2.5"));

    /**
     * presentation: the blow itself cannot be seen and what it breaks starts so long before the wall of dust, s. In life too the
     * dust rises behind the front; ours stands right at it and would hide every break. Longer down the wave's way, where the dust hides
     * the most, and short beside the player, who feels the blow itself.
     */
    private static final double AHEAD = Double.parseDouble(System.getProperty("incoming.falls.ahead", "1.1")), BESIDE = .3, WAY = 150;

    /** When what stands at this distance breaks, s after the burst. */
    private static double breaks(Event e, double distance) {
        double comes = e.d.arrivalTicks(distance) / 20, way = Mth.clamp((e.eye - distance) / WAY, 0, 1);
        return comes - Math.min(BESIDE + (AHEAD - BESIDE) * way * way * (3 - 2 * way), comes * .45);
    }

    /** So long before its turn a far chunk is given to Voxy already while Voxy has little to do, s: thousands at once would come late. */
    private static final double FAR_EARLY = Double.parseDouble(System.getProperty("incoming.falls.early", "10"));
    private static final int VOXY_IDLE = 64;

    /** Pixels a block takes one block away, by the camera as it was in the last frame: a zoom makes everything finer that is cut while it lasts. */
    private static volatile double pixels = 1000;

    /** Cells of 2^this blocks. The fuller the card, the coarser what comes next, and that is less and less to the eye (the server sends the tallest on the screen first): a city of any size fits. */
    private static int coarse(Event e, double away) {
        double full = e.sweep.full(), cell = CELL / Math.max(.02, 1 - full * full);
        return Mth.clamp((int) Math.floor(Math.log(Math.max(1, away * cell / pixels)) / Math.log(2)), 0, 4);
    }

    private static double away(int x, int z) {
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        return Math.hypot(SectionPos.sectionToBlockCoord(x, 8) - eye.x, SectionPos.sectionToBlockCoord(z, 8) - eye.z);
    }

    /** Pieces ready later than this after their moment are not shown: their house would stand up again, s. */
    private static final double LATE = .3;
    /** So long after a burst chunks may still come, s. */
    private static final double OPEN = 20;

    /** {@code when}: the world's tick of the burst. */
    private record Warned(BlockPos ground, Vec3 burst, long when) {}

    /** One chunk: its pieces, and what it is changed to: far away for Voxy, near by the sections that change. */
    private record Part(int x, int z, @Nullable Cut cut, byte @Nullable [] far, @Nullable Ruins near) {}

    /** The sections of a held chunk that change, made ready in the background: hundreds of chunks change in the first frames after a burst. */
    private record Ruins(int[] changed, @Nullable LevelChunkSection[] sections) {}

    private static final class Standing {
        final Part part;
        final Sweep.@Nullable Batch batch;
        final double distance;
        /** When it breaks, s after the burst; known from the burst on. */
        double breaks;

        Standing(Part part, Sweep.@Nullable Batch batch, double distance) {
            this.part = part;
            this.batch = batch;
            this.distance = distance;
        }
    }

    private static final class Event {
        final Warned at;
        final Sweep sweep;
        /** Chunks that change on their own at their moment. */
        final List<Standing> waiting = new ArrayList<>();
        /** While the missile flies: far chunks Voxy was not given yet, the nearest to the burst first. */
        final PriorityQueue<Standing> next = new PriorityQueue<>(Comparator.comparingDouble(s -> s.distance));
        /** The chunks Voxy was given while the missile flew, by the square it may keep back ({@link VoxyHold}): each square changes at once. */
        final Long2ObjectOpenHashMap<List<Standing>> held = new Long2ObjectOpenHashMap<>();
        final ConcurrentLinkedQueue<Part> cut = new ConcurrentLinkedQueue<>();
        @Nullable Detonation d;
        /** How far the player was from the burst at that moment, blocks. */
        double eye;
        int near, far, late;
        /** While the missile flies: chunks given to Voxy, how many more this frame may, when the last piece came, and the last frame, ns. */
        int given;
        double turn;
        long came = System.nanoTime(), frame;

        Event(Warned at) {
            this.at = at;
            sweep = new Sweep(at.ground);
        }

        int left() {
            int left = waiting.size() + next.size();
            for (List<Standing> square : held.values()) left += square.size();
            return left;
        }
    }

    private static final Map<Integer, Warned> WARNED = new HashMap<>();
    private static final Map<Integer, Event> EVENTS = new HashMap<>();
    private static final ConcurrentLinkedQueue<S2C.RuinAhead> GOT = new ConcurrentLinkedQueue<>();
    private static final ArrayDeque<S2C.RuinAhead> TODO = new ArrayDeque<>();
    private static final ExecutorService CUTTER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Incoming wave falls");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });
    private static long report;
    /** Tells twice a second how many faces the card draws; asking holds the frame up a little. */
    private static final boolean COUNTED = Boolean.getBoolean("incoming.falls.count");
    /** The last strike that burst. */
    private static int burst = -1;
    /** For the lab: the pieces again from this moment after the burst, s; null: the game's own time. Kept as long as {@code keep}. */
    public static java.util.function.@Nullable DoubleSupplier labClock;
    public static boolean keep;

    private WaveFalls() {}

    /** Network thread. */
    static void accept(S2C.RuinAhead p) {
        ClientLevel level = Minecraft.getInstance().level;
        if (ON && level != null && !Replay.active() && level.dimension().location().equals(p.dimension())) GOT.add(p);
    }

    static void warned(S2C.NukeWarning p) {
        WARNED.put(p.strikeId(), new Warned(BlockPos.containing(p.target()), p.target().add(0, p.burstHeight(), 0), p.detonateTime()));
    }

    static void cancelled(List<Integer> strikes) {
        for (int s : strikes) {
            WARNED.remove(s);
            Event e = EVENTS.remove(s);
            if (e != null) e.sweep.free();
            if (e != null && e.given > 0) undo();
        }
    }

    static void clear() {
        if (keep) return;
        undo();
        GOT.clear();
        TODO.clear();
        WARNED.clear();
        for (Event e : EVENTS.values()) e.sweep.free();
        EVENTS.clear();
    }

    static void burst(int strike, Detonation d) {
        if (!ON || Replay.active()) return;
        // bursts without a flight have no number of their own: the one before keeps its pieces under another
        Event old = EVENTS.get(strike);
        if (old != null && old.d != null) EVENTS.put(Integer.MIN_VALUE + d.id(), EVENTS.remove(strike));
        Vec3 b = d.burst();
        // unforeseen, or nothing came yet: the chunks sent from now on take the same way, those the wave reaches first go first
        Event e = EVENTS.computeIfAbsent(strike, k -> new Event(WARNED.computeIfAbsent(k, n -> new Warned(BlockPos.containing(b.x, d.groundY(), b.z), b, 0))));
        e.d = d;
        e.eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceTo(b);
        WARNED.put(strike, e.at);
        burst = strike;
        double low = b.y - d.groundY();
        e.sweep.burst(Law.of(b, Math.max(3200, d.ruinRadius()), r -> {
            Vec3 p = new Vec3(b.x + Math.sqrt(Math.max(0, r * r - low * low)), b.y - Math.min(low, r), b.z);
            return new Law.At(breaks(e, r), d.blastWind(p), d.positivePhaseSeconds(p) * d.scale(), d.overpressureKpa(p) * 1000);
        }));
        e.waiting.addAll(e.next);
        e.next.clear();
        for (Standing s : e.waiting) s.breaks = breaks(e, s.distance);
        for (List<Standing> square : e.held.values()) for (Standing s : square) s.breaks = breaks(e, s.distance);
        e.waiting.sort(Comparator.comparingDouble(s -> s.distance));
        Incoming.LOG.info("Wave falls: burst #{}, chunks near {}, far {}, given ahead {}, {}; {}", strike, e.near, e.far, e.given, VoxyHold.state(), e.sweep);
    }

    /** Before anything of the frame is drawn. */
    public static void frame(float partial) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            if (!EVENTS.isEmpty()) clear();
            return;
        }
        for (S2C.RuinAhead p; (p = GOT.poll()) != null; ) TODO.add(p);
        if (!UNDONE.isEmpty() && System.nanoTime() > undone) {
            for (long square : UNDONE) VoxyHold.release(square, VoxyCells.engine(level), CUTTER);
            UNDONE.clear();
        }
        prepare(level);
        for (var all = EVENTS.values().iterator(); all.hasNext(); ) {
            Event e = all.next();
            // what is cut goes to the card a little a frame
            long until = System.nanoTime() + 1_500_000;
            for (Part p; System.nanoTime() < until && (p = e.cut.poll()) != null; ) {
                double away = p.cut == null ? distance(e, p.x, p.z) : p.cut.near();
                // too late: the wave's own chunk is about to come or came
                boolean late = e.d != null && seconds(e, partial) > breaks(e, away) + LATE;
                Standing s = new Standing(p, p.cut == null || late ? null : e.sweep.add(p.cut), away);
                if (e.d != null) s.breaks = breaks(e, away);
                if (e.d == null && p.far != null) e.next.add(s);
                else e.waiting.add(s);
                e.came = System.nanoTime();
                if (late) e.late++;
            }
            if (e.d == null) {
                ahead(level, e, (e.at.when - level.getGameTime() - partial) / 20);
                continue;
            }
            double now = seconds(e, partial);
            if (Double.isNaN(now)) {
                if (keep) continue;
                e.sweep.free();
                all.remove();
                continue;
            }
            show(level, e, now);
            idle = VOXY_IDLE - Math.max(0, VoxyIngest.taskCount());
            e.waiting.removeIf(s -> due(level, s, now));
            if (!keep && now > OPEN && e.waiting.isEmpty() && e.held.isEmpty() && e.cut.isEmpty() && e.sweep.batches().stream().allMatch(b -> now > b.to() + Sweep.LASTS)) {
                e.sweep.free();
                all.remove();
            }
        }
        if (System.nanoTime() - report > (COUNTED ? 500_000_000L : 5_000_000_000L) && !EVENTS.isEmpty()) {
            if (COUNTED) for (Event e : EVENTS.values()) if (e.d != null) Incoming.LOG.info("Wave falls: {} s, faces drawn {}; pieces {}", seconds(e, partial), e.sweep.drawn(), e.sweep.hidden());
            report = System.nanoTime();
            for (Event e : EVENTS.values()) Incoming.LOG.info("Wave falls: near {}, far {}, late {}, waiting {}, to cut {}, changed {} in {} ms, given ahead {}, {}; {}", e.near, e.far, e.late, e.left(), TODO.size(), ruined, ruining / 1_000_000, e.given, VoxyHold.state(), e.sweep);
        }
    }

    private static double distance(Event e, int x, int z) {
        double dx = Math.max(0, Math.abs(SectionPos.sectionToBlockCoord(x, 8) - e.at.burst.x) - 8), dz = Math.max(0, Math.abs(SectionPos.sectionToBlockCoord(z, 8) - e.at.burst.z) - 8);
        double dy = e.at.burst.y - e.at.ground.getY();
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** Seconds since the burst; NaN: it is over. */
    private static double seconds(Event e, float partial) {
        for (ClientNuclear.Active a : ClientNuclear.detonations()) if (e.d != null && a.d.id() == e.d.id()) return a.airTicks(partial) / 20;
        return Double.NaN;
    }

    /** Sections Voxy may still be given this frame before their turn. */
    private static int idle;

    /** Far ruins are made ready from so long before the burst at the latest, sooner once no pieces have come for {@link #QUIET}: a chunk cut beside a changed one would show its inside. */
    private static final double AHEAD_LATEST = 20, QUIET = 2;
    /** All are given so long before the burst, for the last of them to be meshed, s. */
    private static final double AHEAD_DONE = 4;
    /** Voxy shows what waited for a square so long before the first house in it breaks, s: until then the pieces stand in the place of all its houses. */
    private static final double SHOWN = .3;

    /** While the missile flies: Voxy meshes the ruins at an even pace and keeps them back. */
    private static void ahead(ClientLevel level, Event e, double left) {
        long was = e.frame;
        e.frame = System.nanoTime();
        int waits = e.far - e.given;
        if (waits <= 0 || left <= 0 || left > AHEAD_LATEST && (!TODO.isEmpty() || e.frame - e.came < QUIET * 1e9) || !VoxyHold.room()) return;
        e.turn = Math.min(VOXY_IDLE / 4., e.turn + waits / Math.max(1, left - AHEAD_DONE) * Math.min(.1, (e.frame - was) / 1e9));
        if (e.turn < 1 || VoxyIngest.taskCount() > VOXY_IDLE) return;
        for (Standing s; e.turn >= 1 && (s = e.next.poll()) != null; e.turn--) {
            long square = VoxyHold.square(s.part.x, s.part.z);
            e.held.computeIfAbsent(square, k -> new ArrayList<>()).add(s);
            e.given++;
            VoxyHold.hold(square);
            ruins(level, s.part);
        }
    }

    /** Squares whose first house is about to break show their ruins. */
    private static void show(ClientLevel level, Event e, double now) {
        e.held.long2ObjectEntrySet().removeIf(square -> {
            // Voxy began anew meanwhile, or another strike let it go: the ruins are on the screen already
            if (VoxyHold.holds(square.getLongKey())) {
                if (square.getValue().stream().noneMatch(s -> s.breaks - SHOWN <= now)) return false;
                VoxyHold.release(square.getLongKey(), VoxyCells.engine(level), CUTTER);
            }
            for (Standing s : square.getValue()) if (s.batch != null) s.batch.shown = true;
            return true;
        });
    }

    private static final List<Long> UNDONE = new ArrayList<>();
    private static long undone;

    /** The strike will not come: the server sends the land as it stands, and what waited is thrown away. Until all has come the screen keeps what it shows. */
    private static void undo() {
        for (long square : VoxyHold.squares()) {
            VoxyHold.forget(square);
            if (!UNDONE.contains(square)) UNDONE.add(square);
        }
        undone = System.nanoTime() + 240_000_000_000L;
    }

    private static boolean due(ClientLevel level, Standing s, double now) {
        double left = s.breaks - now;
        boolean far = s.part.far != null && s.batch != null, early = far && left <= FAR_EARLY && idle > 0;
        if (!early && left > (s.batch == null ? 0 : far ? FAR_LEAD : NEAR_LEAD)) return false;
        if (far) idle -= 4;
        return change(level, s);
    }

    private static boolean change(ClientLevel level, Standing s) {
        if (s.part.near != null) {
            ruin(level, s.part);
        } else {
            ruins(level, s.part);
        }
        if (s.batch != null) s.batch.shown = true;
        return true;
    }

    /** Voxy gets the ruins of a chunk nobody holds. */
    private static void ruins(ClientLevel level, Part p) {
        CUTTER.execute(() -> VoxyIngest.accept(new S2C.VoxyChunk(level.dimension().location(), p.x, p.z, inflate(p.far))));
    }

    /** The chunk as the server will send it in a moment: its blocks now, so that its finished sections are shown in this very frame. */
    private static void ruin(ClientLevel level, Part p) {
        LevelChunk chunk = level.getChunkSource().getChunk(p.x, p.z, false);
        if (RuinsAhead.twin(p.x, p.z) == null || chunk == null) return;
        long began = System.nanoTime();
        LevelChunkSection[] live = chunk.getSections();
        for (int i = 0; i < live.length; i++) if (p.near.sections[i] != null) live[i] = p.near.sections[i];
        // signs and chests whose block is gone: they would hang in the air, and the game would complain of each
        for (var e : List.copyOf(chunk.getBlockEntities().values())) if (!e.getType().isValid(chunk.getBlockState(e.getBlockPos()))) chunk.removeBlockEntity(e.getBlockPos());
        // the packet with these ruins finds nothing changed any more: Voxy is told from here
        VoxyIngest.changed(chunk, p.near.changed);
        RuinsAhead.arrived(chunk);
        ruined++;
        ruining += System.nanoTime() - began;
    }

    /** For the log: chunks changed, and how long the frame thread took over them, ns. */
    private static int ruined;
    private static long ruining;

    /** A section of the client's own with the twin's blocks: more blocks are set in it later, so not vanilla's copy, whose palette grows the twin instead. Any thread. */
    static LevelChunkSection ruined(LevelChunkSection to, PalettedContainerRO<Holder<Biome>> biomes) {
        return new LevelChunkSection(own(to.getStates()), biomes);
    }

    private static PalettedContainer<BlockState> own(PalettedContainer<BlockState> of) {
        var data = of.data;
        List<BlockState> kinds = new ArrayList<>();
        // the palette of all states is one for everybody
        if (data.storage().getBits() <= 8) for (int i = 0; i < data.palette().getSize(); i++) kinds.add(data.palette().valueFor(i));
        return new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, PalettedContainer.Strategy.SECTION_STATES, data.configuration(), data.storage().copy(), kinds);
    }

    private static void prepare(ClientLevel level) {
        long until = System.nanoTime() + 1_500_000;
        for (int n = TODO.size(); n > 0 && System.nanoTime() < until; n--) {
            S2C.RuinAhead p = TODO.poll();
            // sent after a burst nobody saw coming: it bears no strike
            int strike = p.strike() < 0 ? burst : p.strike();
            Warned at = WARNED.get(strike);
            if (at == null) continue;
            Event e = EVENTS.computeIfAbsent(strike, s -> new Event(at));
            if (level.getChunkSource().getChunk(p.x(), p.z(), false) == null) {
                Object voxy = VoxyCells.engine(level);
                if (voxy == null) continue;
                e.far++;
                double away = away(p.x(), p.z());
                boolean seen = away < VoxyCells.shown();
                CUTTER.execute(() -> {
                    try {
                        e.cut.add(new Part(p.x(), p.z(), !seen ? null : far(level, voxy, p, coarse(e, away), away, e.at.burst), deflate(p.sections()), null));
                    } catch (RuntimeException ex) {
                        Incoming.LOG.warn("Wave falls: far chunk {} {} goes without pieces", p.x(), p.z(), ex);
                    }
                });
                continue;
            }
            if (RuinsAhead.twin(p.x(), p.z()) == null) {
                // read in the same frame or the next; dropped there, it is of no use here either
                if (e.d == null || !(seconds(e, 0) > breaks(e, distance(e, p.x(), p.z())))) TODO.add(p);
                continue;
            }
            e.near++;
            LevelChunk then = RuinsAhead.twin(p.x(), p.z()).chunk;
            int[] changed = RuinsAhead.changed(level, RuinsAhead.twin(p.x(), p.z()));
            Cells c = near(level, p.x(), p.z(), changed);
            if (c == null) continue;
            double away = away(p.x(), p.z());
            List<PalettedContainerRO<Holder<Biome>>> biomes = new ArrayList<>();
            for (LevelChunkSection own : level.getChunk(p.x(), p.z()).getSections()) biomes.add(own.getBiomes());
            CUTTER.execute(() -> {
                try {
                    LevelChunkSection[] ruins = new LevelChunkSection[changed.length];
                    for (int i = 0; i < ruins.length; i++) if (changed[i] != 0) ruins[i] = ruined(then.getSection(i), biomes.get(i));
                    Cells of = c;
                    for (int i = coarse(e, away); i > 0; i--) of = of.coarser();
                    e.cut.add(new Part(p.x(), p.z(), Cut.of(of, e.at.burst), null, new Ruins(changed, ruins)));
                } catch (RuntimeException ex) {
                    Incoming.LOG.warn("Wave falls: chunk {} {} goes without pieces", p.x(), p.z(), ex);
                }
            });
        }
    }

    private static boolean taken(BlockState was, BlockState now) {
        return !was.isAir() && was != now && (now.isAir() || was.getBlock() != now.getBlock() && !now.isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO));
    }

    /** Where rubble lies in the place of a wall, the wall is seen until it goes; ground, which has no free side, only changes. Cells of one block. */
    private static void walls(Cells c, At ruins) {
        for (int j = 0; j < c.ny; j++) for (int k = 0; k < c.nz; k++) for (int i = 0; i < c.nx; i++) {
            BlockState was = c.state(i, j, k);
            if (was.isAir() || was.getBlock() == ruins.at(i, c.y + j, k).getBlock()) continue;
            if (open(c.state(i - 1, j, k)) || open(c.state(i + 1, j, k)) || open(c.state(i, j, k - 1)) || open(c.state(i, j, k + 1))) c.take(i, j, k);
        }
    }

    private static boolean open(BlockState s) {
        return !s.isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    /** What a loaded chunk loses. */
    private static @Nullable Cells near(ClientLevel level, int x, int z, int[] changed) {
        LevelChunk[] round = new LevelChunk[9];
        for (int i = 0; i < 9; i++) round[i] = level.getChunkSource().getChunk(x + i % 3 - 1, z + i / 3 - 1, false);
        LevelChunk live = round[4], then = RuinsAhead.twin(x, z).chunk;
        int min = level.getMinBuildHeight(), low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
        for (int s = 0; s < live.getSections().length; s++) {
            LevelChunkSection a = live.getSection(s), b = then.getSection(s);
            if (a.hasOnlyAir() || changed[s] == 0) continue;
            for (int i = 0; i < 4096; i++) {
                if (!taken(a.getBlockState(i & 15, i >> 8, i >> 4 & 15), b.getBlockState(i & 15, i >> 8, i >> 4 & 15))) continue;
                int y = min + s * 16 + (i >> 8);
                low = Math.min(low, y);
                high = Math.max(high, y);
            }
        }
        if (low > high) return null;
        Cells c = new Cells(x << 4, low, z << 4, 16, high - low + 1, 16, 1);
        var light = level.getLightEngine();
        Map<Long, DataLayer[]> layers = new HashMap<>();
        for (int j = -1; j <= c.ny; j++) {
            int y = low + j;
            if (y < min || y >= level.getMaxBuildHeight()) continue;
            for (int k = -1; k <= 16; k++) for (int i = -1; i <= 16; i++) {
                LevelChunk of = round[(k + 16 >> 4) * 3 + (i + 16 >> 4)];
                if (of == null) continue;
                BlockState s = of.getSection(of.getSectionIndex(y)).getBlockState(i & 15, y & 15, k & 15);
                DataLayer[] l = layers.computeIfAbsent(SectionPos.asLong(of.getPos().x, y >> 4, of.getPos().z), key -> {
                    SectionPos at = SectionPos.of(key);
                    return new DataLayer[] {light.getLayerListener(LightLayer.BLOCK).getDataLayerData(at), light.getLayerListener(LightLayer.SKY).getDataLayerData(at)};
                });
                c.set(i, j, k, s, l[0] == null ? 0 : l[0].get(i & 15, y & 15, k & 15), l[1] == null ? 15 : l[1].get(i & 15, y & 15, k & 15));
                if (i >= 0 && k >= 0 && j >= 0 && i < 16 && k < 16 && j < c.ny && taken(s, then.getSection(then.getSectionIndex(y)).getBlockState(i, y & 15, k))) c.take(i, j, k);
            }
        }
        walls(c, (i, y, k) -> then.getSection(then.getSectionIndex(y)).getBlockState(i, y & 15, k));
        ground(c, (i, y, k) -> y < min || y >= level.getMaxBuildHeight() ? Blocks.AIR.defaultBlockState() : then.getSection(then.getSectionIndex(y)).getBlockState(i, y & 15, k));
        return c;
    }

    private interface At {
        BlockState at(int i, int y, int k);
    }

    /** Where what falls comes to rest: on the heap or the ground of each column. */
    private static void ground(Cells c, At ruins) {
        float[] all = c.ground.clone();
        for (int k = 0; k < c.nz; k++) for (int i = 0; i < c.nx; i++) {
            int y = c.y, bx = i * c.size, bz = k * c.size;
            for (int n = 0; n < 24 && ruins.at(bx, y - 1, bz).isAir(); n++) y--;
            while (y < c.y + c.ny * c.size && !ruins.at(bx, y, bz).isAir()) y++;
            c.ground[k * c.nx + i] = all[k * c.nx + i] = y;
        }
        java.util.Arrays.sort(all);
        c.base = all[all.length / 4];
    }

    /** What a chunk nobody holds loses, from the far picture as it stands. */
    private static @Nullable Cut far(ClientLevel level, Object voxy, S2C.RuinAhead p, int coarse, double away, Vec3 burst) {
        Map<Integer, LevelChunkSection> then = new HashMap<>();
        int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
        for (LodSections.Section s : LodSections.read(p.sections(), level.registryAccess().registryOrThrow(Registries.BIOME))) {
            then.put(s.y(), s.blocks());
            low = Math.min(low, s.y() * 16);
            high = Math.max(high, s.y() * 16 + 16);
        }
        int size = 1 << coarse, n = 16 >> coarse, bottom = low;
        VoxyCells old = VoxyCells.of(voxy, coarse), finer = coarse == 0 ? old : VoxyCells.of(voxy, coarse - 1);
        At ruins = (i, y, k) -> {
            LevelChunkSection s = then.get(y >> 4);
            return s == null ? y < bottom ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState() : s.getBlockState(i, y & 15, k);
        };
        // only the layers in which something goes
        int first = Integer.MAX_VALUE, last = Integer.MIN_VALUE;
        boolean[] gone = new boolean[n * n * ((high - low) >> coarse)];
        for (int j = 0; j < (high - low) >> coarse; j++) for (int k = 0; k < n; k++) for (int i = 0; i < n; i++) {
            BlockState was = old.state((p.x() << 4 >> coarse) + i, (low >> coarse) + j, (p.z() << 4 >> coarse) + k);
            if (was.isAir()) continue;
            if (coarse == 0) {
                if (!taken(was, ruins.at(i, low + j, k))) continue;
            } else {
                // by its eighths, before and after alike: a cell goes with most of what fills it, and rubble or ground in a corner of it does not hold a wall up
                int before = 0, after = 0, half = size / 2;
                for (int m = 0; m < 8; m++) {
                    int a = i * 2 + (m & 1), b = j * 2 + (m >> 2), c = k * 2 + (m >> 1 & 1);
                    if (finer.state((p.x() << 4 >> coarse - 1) + a, (low >> coarse - 1) + b, (p.z() << 4 >> coarse - 1) + c).isAir()) continue;
                    before++;
                    for (int n8 = 0; n8 < half * half * half; n8++) {
                        if (ruins.at(a * half + n8 % half, low + b * half + n8 / half % half, c * half + n8 / half / half).isAir()) continue;
                        after++;
                        break;
                    }
                }
                if (before == 0 || after * 2 > before) continue;
            }
            gone[(j * n + k) * n + i] = true;
            first = Math.min(first, j);
            last = Math.max(last, j);
        }
        if (first > last || (last - first + 1) * size * pixels < LEAST * away) return null;
        Cells c = new Cells(p.x() << 4, low + first * size, p.z() << 4, n, last - first + 1, n, size);
        for (int j = -1; j <= c.ny; j++) for (int k = -1; k <= n; k++) for (int i = -1; i <= n; i++) {
            int vx = (p.x() << 4 >> coarse) + i, vy = (low >> coarse) + first + j, vz = (p.z() << 4 >> coarse) + k, l = old.light(vx, vy, vz);
            c.set(i, j, k, old.state(vx, vy, vz), l >> 4 & 15, l & 15);
            if (i >= 0 && k >= 0 && j >= 0 && i < n && k < n && j < c.ny && gone[((first + j) * n + k) * n + i]) c.take(i, j, k);
        }
        if (coarse == 0) walls(c, ruins);
        ground(c, ruins);
        return Cut.of(c, burst);
    }

    private static byte[] deflate(byte[] b) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(b.length / 8);
        Deflater d = new Deflater(1);
        try (DeflaterOutputStream to = new DeflaterOutputStream(out, d)) {
            to.write(b);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            d.end();
        }
        return out.toByteArray();
    }

    private static byte[] inflate(byte[] b) {
        try (InflaterInputStream in = new InflaterInputStream(new java.io.ByteArrayInputStream(b))) {
            return in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** This frame has pieces in it: the next one asks its depth what they hid. */
    public static boolean drawn;

    public static void draw(RenderLevelStageEvent e) {
        // Voxy has drawn, the entities have not: LodTarget
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS) return;
        drawn = false;
        if (EVENTS.isEmpty()) return;
        pixels = e.getProjectionMatrix().m11() * Minecraft.getInstance().getWindow().getHeight() / 2;
        for (Event v : EVENTS.values()) {
            double now = now(v);
            if (Double.isNaN(now)) continue;
            v.sweep.draw(now, e.getCamera().getPosition(), e.getModelViewMatrix(), e.getProjectionMatrix());
            drawn |= v.sweep.active > 0;
        }
    }

    private static double now(Event v) {
        if (v.d == null) return Double.NaN;
        return labClock == null ? seconds(v, Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true)) : labClock.getAsDouble();
    }

    /** For the shadow map of a shader pack. */
    public static void shadows(Matrix4f pose, Vec3 eye) {
        for (Event v : EVENTS.values()) {
            double now = now(v);
            if (!Double.isNaN(now)) v.sweep.shadows(now, eye, pose, new Matrix4f(RenderSystem.getProjectionMatrix()));
        }
    }

    /** For the lab: every chunk is changed to its ruins now. */
    public static void changeAll() {
        ClientLevel level = Minecraft.getInstance().level;
        for (Event e : EVENTS.values()) {
            show(level, e, Double.POSITIVE_INFINITY);
            e.waiting.addAll(e.next);
            e.next.clear();
            e.waiting.removeIf(s -> change(level, s));
        }
    }

    /** For the lab. */
    public static List<Sweep> sweeps() {
        return EVENTS.values().stream().map(v -> v.sweep).toList();
    }
}
