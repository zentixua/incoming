package ua.zentix.incoming.client;

import com.mojang.blaze3d.systems.RenderSystem;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicIntegerArray;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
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
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.ticks.ProtoChunkTicks;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import ua.zentix.base.api.Hung;
import ua.zentix.destruction.api.Distances;
import ua.zentix.destruction.client.sweep.Cells;
import ua.zentix.destruction.client.sweep.Cut;
import ua.zentix.destruction.client.sweep.Law;
import ua.zentix.destruction.client.sweep.Share;
import ua.zentix.destruction.client.sweep.Sweep;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.compat.SodiumHooks;
import ua.zentix.incoming.client.fx.layer.NukePass;
import ua.zentix.incoming.client.map.VoxyCells;
import ua.zentix.incoming.client.nuclear.ClientNuclear;
import ua.zentix.incoming.client.replay.Replay;
import ua.zentix.incoming.compat.LodSections;
import ua.zentix.incoming.net.C2S;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.matter.blocks.ClientGas;
import ua.zentix.scene.view.ShaderPack;

/**
 * Houses break as the nuclear wave reaches them, near and far alike. While the missile flies, what each chunk loses (the world as it stands less its ruins,
 * {@link RuinsAhead}) is cut into pieces and put on the graphics card ({@link Sweep}). As the front comes to a chunk its picture changes to the ruins, near by the chunk's own
 * sections, far away Voxy's, and the pieces stand where the blocks stood until the front reaches each. What is new in the ruins no piece covers: it comes once the front has passed
 * ({@link Bare}). Render thread, but for the cutting.
 */
public final class WaveFalls {
    static {
        LeftWorld.level(WaveFalls::clear);
    }

    /**
     * The smallest thing cut takes about so many pixels, 3 to this; farther off cells of two, four, eight, sixteen blocks go as one, so that at any distance a
     * house still falls apart in as many pieces as the eye tells. What falls by fewer than {@link #LEAST} pixels only changes to its ruins.
     */
    private static final double CELL = 6, LEAST = 2;
    private static final boolean ON = !Boolean.getBoolean("incoming.falls.off");
    /** The near picture changes so long before the front, s; the far one, which Voxy makes anew at its own pace. */
    private static final double NEAR_LEAD = .06, FAR_LEAD = 2.5;

    /**
     * presentation: the blow comes so long before the front, s, at any distance. A wall lets go up to .2 s after its blow and needs a moment more to be a metre off its place,
     * so to the eye the house breaks as the wall of dust comes to it. By a second it broke by itself, long before the wave; under .2 s the dust covers it while it still stands whole.
     */
    private static final double AHEAD = .3;

    /** When what stands at this distance breaks, s after the burst. */
    private static double breaks(Event e, double distance) {
        return breaks(e.d, distance);
    }

    private static double breaks(Detonation d, double distance) {
        double comes = d.arrivalTicks(distance) / 20;
        return comes - Math.min(AHEAD, comes * .45);
    }

    /** So long after a burst the picture is white (15 kt at 740 m by day: .44 s) and burnt land is kept back in any case ({@link FlashSections}), s. */
    private static final double WHITE = .4;

    /** The near house in this chunk breaks before anybody sees the land under it burnt. */
    static boolean fallsUnseen(long chunk, int strike) {
        for (Event e : EVENTS.values()) {
            Standing s = e.d == null ? null : e.standing.get(chunk);
            if (s != null && s.part.strike == strike && s.part.near != null && !s.blown && !s.voxy && s.breaks <= WHITE) return true;
        }
        return false;
    }

    private static void time(Event e, Standing s) {
        s.breaks = breaks(e, s.distance);
        s.passed = passed(e, s.part.x, s.part.z, 1);
    }

    /** When the front has passed the whole of a square of so many chunks: what is new in it is nowhere seen before the wave that made it. */
    private static double passed(Event e, int x, int z, int chunks) {
        double half = chunks * 8, dx = Math.abs(SectionPos.sectionToBlockCoord(x) + half - e.at.burst().x) + half, dz = Math.abs(SectionPos.sectionToBlockCoord(z) + half - e.at.burst().z) + half;
        double dy = e.at.burst().y - e.at.ground();
        return e.d.arrivalTicks(Math.sqrt(dx * dx + dy * dy + dz * dz)) / 20;
    }

    /** So long before its turn a far chunk is given to Voxy already while Voxy has little to do, s: thousands at once would come late. */
    private static final double FAR_EARLY = 10;
    private static final int VOXY_IDLE = 64;

    /** Pixels a block takes one block away, by the camera as it was in the last frame: a zoom makes everything finer that is cut while it lasts. */
    private static volatile double pixels = 1000;

    /** Cells of 2^this blocks. What a full card makes coarser comes on top of it ({@link Share}). */
    private static int coarse(double away) {
        return Mth.clamp((int) Math.floor(Math.log(Math.max(1, away * CELL / pixels)) / Math.log(2)), 0, 4);
    }

    /** As the screen would have a chunk the client holds: blocks tell how it looks, with their own pictures as long as they are larger than some three pixels. */
    private static Share.Grade near(double away) {
        int grain = coarse(away);
        return new Share.Grade(grain, 0, grain > 0);
    }

    /** One in the place of Voxy's picture: as fine as that is drawn, or a house changes its windows and edges before it breaks. */
    private static Share.Grade far(double away, int drawn) {
        int grain = coarse(away), look = Mth.clamp(drawn, Math.max(0, grain - 2), grain);
        return new Share.Grade(grain, look, (1 << look) * pixels < PLAIN * away);
    }

    /** Of a chunk at a distance: one the client holds, or one Voxy draws. */
    public static Share.Grade screen(double away, boolean far) {
        return far ? far(away, VoxyCells.drawn(new Vec3(away, 0, 0), Vec3.ZERO, pixels)) : near(away);
    }

    /** For the reckoning of what is to come: which of the two a chunk will be does not matter much. */
    public static final Share.Screen SCREEN = away -> screen(away, coarse(away) > 0);

    /** Blocks of height ({@link S2C.RuinAhead.Coming}) that came and are not cut yet, by distance. */
    private static final AtomicIntegerArray CAME = new AtomicIntegerArray(Distances.CLASSES);

    /** And those the server has still to send, by strike, as it said last. */
    private record Rest(List<Integer> high, long at) {}

    private static final Map<Integer, Rest> REST = new ConcurrentHashMap<>();
    /** It says so with every chunk: a word older than this is of a burst whose chunks have all come, ns. */
    private static final long HEARD = 10_000_000_000L;
    /** Taken for a chunk whose height was not told, blocks. */
    private static final int HIGH = 12;

    private static double[] todo() {
        double[] all = new double[Distances.CLASSES];
        for (int i = 0; i < all.length; i++) all[i] = CAME.get(i);
        long now = System.nanoTime();
        for (Rest r : REST.values()) if (now - r.at < HEARD) for (int i = 0; i < Math.min(all.length, r.high.size()); i++) all[i] += r.high.get(i);
        return all;
    }

    /** What came, and the place it has in {@link #CAME} until it is cut or dropped. */
    private record Due(S2C.RuinAhead p, int distance, int high) {
        static Due of(S2C.RuinAhead p) {
            Due d = new Due(p, Distances.of(away(p.x(), p.z())), p.coming().high() > 0 ? p.coming().high() : HIGH);
            CAME.addAndGet(d.distance, d.high);
            if (!p.coming().rest().isEmpty()) REST.put(p.strike(), new Rest(p.coming().rest(), System.nanoTime()));
            return d;
        }

        void done() {
            CAME.addAndGet(distance, -high);
        }

        void until(Runnable cut) {
            try {
                handOver();
                cut.run();
            } finally {
                done();
            }
        }
    }

    private interface Cutting {
        @Nullable Cut as(Share.Grade g);
    }

    /** Cut as fine as its share of the card allows, room for it kept; null: nothing of it is seen to fall. */
    private static @Nullable Cut shared(Due d, double away, Share.Grade screen, Cutting cutting) {
        for (Share.Grade g = Sweep.SHARE.grade(away, screen, todo(), SCREEN); ; g = g.down(1)) {
            Cut cut = cutting.as(g);
            if (cut == null) Sweep.SHARE.bare(g, d.high);
            if (cut == null || cut.keep(g, screen, away, d.high)) return cut;
            // not even as coarse as can be: Share has counted it, and it only changes to its ruins
            if (g.last()) return null;
        }
    }

    private static double away(int x, int z) {
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        return Math.hypot(SectionPos.sectionToBlockCoord(x, 8) - eye.x, SectionPos.sectionToBlockCoord(z, 8) - eye.z);
    }

    /** A block of the far picture smaller than this on the screen has no pattern left, pixels. */
    private static final double PLAIN = 4;

    /** Pieces ready later than this after their moment are not shown: their house would stand up again, s. */
    private static final double LATE = .3;
    /** So long after a burst chunks may still come, s. */
    private static final double OPEN = 20;

    /** One chunk: its pieces, and what it is changed to: far away for Voxy, near by the sections that change; of those the far picture's kind too: a move may leave them to Voxy. {@code rim}: Voxy draws it though the client holds it. {@code print}: of the ruins it was made from. */
    private record Part(int strike, int x, int z, int print, @Nullable Cut cut, byte[] far, @Nullable Ruins near, List<Land> down, boolean rim) {
        long key() {
            return ChunkPos.asLong(x, z);
        }
    }

    /** Heights of a chunk down the wind, cells of {@code size} blocks: pieces fly there, and where nothing breaks no cut tells how high it lies. */
    private record Land(long chunk, int size, float[] heights) {}

    /** The sections of a held chunk that change and by section what pieces take ({@link Bare}), made ready in the background: hundreds of chunks change in the first frames after a burst. {@code colours}: what its leaves were coloured by. */
    private record Ruins(int[] changed, @Nullable LevelChunkSection[] sections, @Nullable BitSet[] gone, Object[] colours) {}

    private static final class Standing {
        final Part part;
        final Sweep.@Nullable Batch batch;
        final double distance;
        /** When it breaks, and when the front has passed all of it, s after the burst; known from the burst on. */
        double breaks, passed;
        /** What falls is gone from it, what is new is still to come. */
        boolean blown;
        /** Voxy was given a picture of it, and it was the one without what is new; written by the cutting thread, {@code given} last. */
        volatile boolean two, given;
        /** Voxy draws it: far away, on the edge of what the client holds, or behind a player who has left it ({@link #edge}); and it was asked to change its picture. */
        boolean voxy, asked;
        /** Of a square kept back: the far picture has changed here. */
        boolean out;
        /** What its pieces have the colours of now. */
        Object @Nullable [] colours;

        Standing(Part part, Sweep.@Nullable Batch batch, double distance) {
            this.part = part;
            this.batch = batch;
            this.distance = distance;
            voxy = part.rim;
            if (part.near != null) colours = part.near.colours;
        }
    }

    static final class Event {
        S2C.RuinAhead.Of at;
        /** None before the first pieces: without Sodium, or on a card that cannot, there are never any. */
        @Nullable Sweep sweep;
        @Nullable Law law;
        /** It has ended: nothing more is cut for it. */
        volatile boolean over;
        /** By chunk: the print of the last ruins that came, and what stands for it. The server sends all again to a renderer made anew. */
        final Long2IntOpenHashMap prints = new Long2IntOpenHashMap();
        final Long2ObjectOpenHashMap<Standing> standing = new Long2ObjectOpenHashMap<>();
        /** Far chunks whose ruins came and are not given to Voxy yet: the server believes they are. */
        final LongOpenHashSet owed = new LongOpenHashSet();
        /** Chunks whose heights were read, and those the card has them of a cut for. */
        final Set<Long> land = ConcurrentHashMap.newKeySet();
        final LongOpenHashSet cuts = new LongOpenHashSet();
        /** Chunks the client was given when their pieces were cut already, for the far picture or before it left them, with their ruins as the game keeps them ({@link #take}). */
        final Map<Long, CompletableFuture<List<LodSections.Section>>> come = new HashMap<>();
        /** Chunks the server said no wave changes. */
        final LongOpenHashSet stay = new LongOpenHashSet();
        /** Near chunks the front has passed a moment ago: Voxy hears of them with the others the client holds, and that is late for one it draws. */
        final ArrayDeque<Standing> done = new ArrayDeque<>();
        double edged;
        /** Chunks that change on their own at their moment. */
        final List<Standing> waiting = new ArrayList<>();
        /** While the missile flies: far chunks Voxy was not given yet, the nearest to the burst first. */
        final PriorityQueue<Standing> next = new PriorityQueue<>(Comparator.comparingDouble(s -> s.distance));
        /** The chunks Voxy was given before their blow, by the square it may keep back ({@link VoxyHold}). */
        final Long2ObjectOpenHashMap<List<Standing>> held = new Long2ObjectOpenHashMap<>();
        /** Our number of each square's hold ({@link VoxyHold#hold}). */
        final Long2IntOpenHashMap holds = new Long2IntOpenHashMap();
        /** When they break, by the same squares; from the burst on. */
        final Long2ObjectOpenHashMap<FirstFalls> falls = new Long2ObjectOpenHashMap<>();
        final ConcurrentLinkedQueue<Part> cut = new ConcurrentLinkedQueue<>();
        @Nullable Detonation d;
        int near, far, late, dyed;
        /** Houses of the far picture that pieces stood for, and how long all of them together till they broke, s. */
        int instead;
        double insteadFor;
        /** Of the near ones, those Voxy draws. */
        int rim;
        /** Of those, the ones Voxy was given whose wave has not come. */
        final LongOpenHashSet foretold = new LongOpenHashSet();
        /** While the missile flies: chunks given to Voxy, how many more this frame may, when the last piece came, and the last frame, ns. */
        int given;
        /** The same chunks whole, once Voxy has meshed the first pictures of all: since when it has nothing to do, ns, and those still to give. */
        @Nullable ArrayDeque<Standing> second;
        long rests;
        /** Squares whose second picture waits for the front. */
        final LongOpenHashSet passing = new LongOpenHashSet();
        double asked = Double.NEGATIVE_INFINITY;
        double turn;
        long came = System.nanoTime(), frame, reclaimed;

        Event(S2C.RuinAhead.Of at) {
            this.at = at;
            CUTTER.execute(VoxyCells::forget);
        }

        Sweep.@Nullable Batch add(Part p) {
            Sweep.Batch b = card().add(p.cut);
            if (b != null) cuts.add(p.key());
            return b;
        }

        /** Its heights are read once: they go to the card though the chunk itself comes too late. */
        void land(Part p) {
            for (Land l : p.down) if (!cuts.contains(l.chunk)) card().land(ChunkPos.getX(l.chunk) << 4, ChunkPos.getZ(l.chunk) << 4, 16 / l.size, l.size, l.heights);
        }

        /** From the cutting thread. */
        void cut(Part p) {
            cut.add(p);
            if (over) drop();
        }

        /** What is still on its way to the card gives its room back. */
        private void drop() {
            for (Part p; (p = cut.poll()) != null; ) if (p.cut != null) p.cut.drop();
        }

        private Sweep card() {
            if (sweep == null) {
                sweep = new Sweep(BlockPos.containing(at.burst().x, at.ground(), at.burst().z));
                if (law != null) sweep.burst(law);
            }
            return sweep;
        }

        void come(Standing s) {
            if (!stay.contains(s.part.key())) come.put(s.part.key(), null);
        }

        /** Other ruins came for this chunk: the older ones are not shown. */
        void retire(long chunk) {
            Standing old = standing.remove(chunk);
            if (old == null) return;
            if (old.part.near != null) RuinsAhead.await(old.part.x, old.part.z, old.part.strike, false);
            if (old.batch != null) old.batch.gone = true;
            waiting.remove(old);
            next.remove(old);
            foretold.remove(chunk);
            come.remove(chunk);
        }

        void end() {
            over = true;
            drop();
            REST.remove(at.strike());
            DONE.add(at.strike());
            for (Standing s : standing.values()) if (s.part.near != null) RuinsAhead.await(s.part.x, s.part.z, s.part.strike, false);
            if (sweep != null) sweep.free();
            CUTTER.execute(VoxyCells::forget);
        }

        int left() {
            int left = waiting.size() + next.size();
            for (List<Standing> square : held.values()) left += square.size();
            return left;
        }
    }

    static final Map<Integer, Event> EVENTS = new HashMap<>();
    private static final ConcurrentLinkedQueue<S2C.RuinAhead> GOT = new ConcurrentLinkedQueue<>();
    private static final ArrayDeque<Due> TODO = new ArrayDeque<>();
    /** Strikes that ended or were called off: what is still on its way for them is of no use. */
    private static final Set<Integer> DONE = new HashSet<>();
    /** Far chunks Voxy did not get though the server sent them: it is told, or it would never send the same again. */
    private static final ConcurrentLinkedQueue<Long> LOST = new ConcurrentLinkedQueue<>();
    private static @Nullable ClientLevel world;
    private static final ExecutorService CUTTER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Incoming wave falls");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });
    private static long report;
    /** Tells twice a second how many faces the card draws; asking holds the frame up a little. */
    private static final boolean COUNTED = Boolean.getBoolean("incoming.falls.count");
    /** For the lab: the pieces again from this moment after the burst, s; null: the game's own time. Kept as long as {@code keep}. */
    public static java.util.function.@Nullable DoubleSupplier labClock;
    public static boolean keep;
    /** For the lab: a wave of no strike, at the time of {@code labClock}. */
    public static @Nullable Sweep lab;
    /** For the lab: near houses are cut as if the far renderer had drawn them. */
    public static boolean labFar;

    private WaveFalls() {}

    /** Network thread. */
    static void accept(S2C.RuinAhead p) {
        ClientLevel level = Minecraft.getInstance().level;
        if (Replay.active()) return;
        // a city has thousands, and they wait for the one thread that cuts
        if (ON && level != null && level.dimension().location().equals(p.dimension())) GOT.add(p.far() ? new S2C.RuinAhead(p.of(), p.ticks(), true, p.dimension(), p.x(), p.z(), deflate(p.sections()), p.coming()) : p);
        else lost(p);
    }

    private static void lost(S2C.RuinAhead p) {
        if (p.far()) LOST.add(ChunkPos.asLong(p.x(), p.z()));
    }

    /** The server sends the land as it stands, and until all of it has come the screen keeps what it shows. */
    static void cancelled(List<Integer> strikes) {
        DONE.addAll(strikes);
        for (int s : strikes) {
            Event e = EVENTS.remove(s);
            if (e == null) continue;
            e.end();
            // the server does not know that Voxy was given the ruins of these too
            for (List<Standing> square : e.held.values()) for (Standing one : square) if (one.part.near != null) stands(one.part);
            for (long square : e.held.keySet()) if (EVENTS.values().stream().noneMatch(o -> o.held.containsKey(square))) UNDONE.put(square, System.nanoTime() + UNDOING);
            for (long square : e.passing) UNDONE.put(square, System.nanoTime() + UNDOING);
        }
    }

    /** Voxy has this chunk as the wave will leave it: told of it as it stands, scorched by the flash, it would show the house again. */
    static boolean foretold(long chunk) {
        for (Event e : EVENTS.values()) if (e.foretold.contains(chunk)) return true;
        return false;
    }

    private static void stands(Part p) {
        LevelChunk chunk = world == null ? null : world.getChunkSource().getChunk(p.x, p.z, false);
        if (chunk == null) LOST.add(p.key());
        else VoxyIngest.changed(chunk, p.near.changed);
    }

    /** The server told all it knows anew, as after a respawn: only bursts it has forgotten end here. A strike still in flight that ends is told apart ({@link #cancelled}). */
    static void synced(List<Detonation> known) {
        if (keep) return;
        EVENTS.values().removeIf(e -> {
            if (e.d == null || known.stream().anyMatch(d -> d.id() == e.d.id())) return false;
            leave(e);
            return true;
        });
    }

    /** Before its wave has passed: what Voxy has not got the server sends when it is time. */
    private static void leave(Event e) {
        e.end();
        // Voxy has them without what is new, or not at all: the server believes it has them
        for (Standing s : e.standing.values()) if (s.two && (s.part.near == null || s.voxy)) LOST.add(s.part.key());
        if (EVENTS.size() <= 1) UNHUNG.clear();
        for (long square : e.passing) UNDONE.put(square, System.nanoTime());
        for (long square : e.held.keySet()) if (EVENTS.values().stream().noneMatch(o -> o != e && o.held.containsKey(square))) UNDONE.put(square, System.nanoTime());
        LOST.addAll(e.owed);
    }

    /** Another world, or none. */
    static void clear() {
        for (Event e : EVENTS.values()) leave(e);
        EVENTS.clear();
        // they are of the world that is left, and would hold all of it
        UNHUNG.clear();
        for (S2C.RuinAhead p; (p = GOT.poll()) != null; ) lost(p);
        for (Due d : TODO) {
            d.done();
            lost(d.p);
        }
        TODO.clear();
        DONE.clear();
    }

    private static void tell() {
        if (LOST.isEmpty()) return;
        LongArrayList some = new LongArrayList();
        for (Long c; some.size() < C2S.VoxyStale.MAX && (c = LOST.poll()) != null; ) some.add((long) c);
        PacketDistributor.sendToServer(new C2S.VoxyStale(some.toLongArray()));
    }

    /** What the pieces fall by. */
    public static Law law(Detonation d) {
        Vec3 b = d.burst();
        double low = b.y - d.groundY();
        return Law.of(b, Math.max(3200, d.ruinRadius()), r -> {
            Vec3 p = new Vec3(b.x + Math.sqrt(Math.max(0, r * r - low * low)), b.y - Math.min(low, r), b.z);
            return new Law.At(breaks(d, r), d.blastWind(p), d.positivePhaseSeconds(p) * d.scale(), d.overpressureKpa(p) * 1000);
        });
    }

    static void burst(int strike, Detonation d) {
        if (!ON || Replay.active()) return;
        Vec3 b = d.burst();
        // what was given ahead was called off: a burst nobody foresaw, and what is still on its way for the strike finds no event
        if (DONE.contains(strike)) strike = S2C.RuinAhead.sudden(d.id());
        // unforeseen, or nothing came yet: the chunks sent from now on take the same way, those the wave reaches first go first
        Event e = EVENTS.computeIfAbsent(strike, k -> new Event(new S2C.RuinAhead.Of(k, b, Mth.floor(d.groundY()), 0)));
        e.d = d;
        e.law = law(d);
        if (e.sweep != null) e.sweep.burst(e.law);
        for (Standing s : e.next) if (s.part.near == null) e.waiting.add(s);
        e.next.clear();
        for (Standing s : e.waiting) time(e, s);
        for (var square : e.held.long2ObjectEntrySet()) {
            FirstFalls falls = new FirstFalls();
            for (Standing s : square.getValue()) {
                time(e, s);
                falls.add(s.part.x, s.part.z, s.breaks);
            }
            e.falls.put(square.getLongKey(), falls);
        }
        e.waiting.sort(Comparator.comparingDouble(s -> s.distance));
        Incoming.LOG.info("Wave falls: burst #{}, chunks near {}, at the rim {}, far {}, given ahead {}, {}; {}; the ball's shadows: {}; the smoke's ground: {}", strike, e.near, e.rim, e.far, e.given, VoxyHold.state(), e.sweep, NukePass.land(), ClientGas.asked());
    }

    /** Before anything of the frame is drawn. */
    public static void frame(float partial) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != world) {
            if (world != null && !keep) clear();
            world = level;
            signs = 0;
            if (EVENTS.isEmpty()) Sweep.expect(false);
        }
        if (level == null) {
            // the title, or a world being loaded: what the player looks at stays as it is
            if (Minecraft.getInstance().getOverlay() == null && EVENTS.isEmpty() && wanted()) Sweep.rehearse(Vec3.ZERO, new Matrix4f(), new Matrix4f().setPerspective(1, 1, .05f, 1000), false, false);
            LOST.clear();
            return;
        }
        warm();
        tell();
        for (S2C.RuinAhead p; (p = GOT.poll()) != null; ) TODO.add(Due.of(p));
        UNDONE.long2LongEntrySet().removeIf(square -> {
            if (System.nanoTime() - square.getLongValue() < 0) return false;
            VoxyHold.release(square.getLongKey(), VoxyCells.engine(level), CUTTER);
            return true;
        });
        prepare(level);
        for (var all = EVENTS.values().iterator(); all.hasNext(); ) {
            Event e = all.next();
            // what is cut goes to the card a little a frame
            long until = System.nanoTime() + 1_500_000;
            for (Part p; System.nanoTime() < until && (p = e.cut.poll()) != null; ) {
                e.land(p);
                // newer ruins of this chunk are on their way
                if (e.prints.get(p.key()) != p.print) {
                    if (p.cut != null) p.cut.drop();
                    continue;
                }
                // its pieces are in the air: others would begin anew, and none would leave its house to stand; or Voxy has these ruins from us already, and what was cut from there now is nothing
                Standing old = e.standing.get(p.key());
                if (old != null && old.batch != null && (e.d != null && seconds(e, partial) >= old.breaks || p.near == null && old.asked)) {
                    if (p.near == null) e.owed.remove(p.key());
                    if (p.cut != null) p.cut.drop();
                    continue;
                }
                e.retire(p.key());
                double away = p.cut == null ? distance(e, p.x, p.z) : p.cut.near();
                // too late: the wave's own chunk is about to come or came
                boolean late = e.d != null && seconds(e, partial) > breaks(e, away) + LATE;
                if (p.cut != null && late) p.cut.drop();
                Standing s = new Standing(p, p.cut == null || late ? null : e.add(p), away);
                e.standing.put(p.key(), s);
                if (e.d != null) time(e, s);
                if (p.near != null) join(level, p);
                if (e.d == null && s.voxy) e.next.add(s);
                if (p.near == null && level.getChunkSource().getChunk(p.x, p.z, false) != null) e.come(s);
                if (e.d != null || p.near != null) e.waiting.add(s);
                e.came = System.nanoTime();
                if (late) e.late++;
            }
            edge(level, e, e.d == null ? Double.NaN : seconds(e, partial));
            reclaim(e, partial);
            if (e.d == null) {
                ahead(level, e, (e.at.when() - level.getGameTime() - partial) / 20);
                continue;
            }
            double now = seconds(e, partial);
            if (Double.isNaN(now)) {
                if (keep) continue;
                leave(e);
                all.remove();
                continue;
            }
            show(level, e, now);
            idle = VOXY_IDLE - Math.max(0, VoxyIngest.taskCount());
            dye(level, e);
            e.waiting.removeIf(s -> due(level, e, s, now));
            if (watched != null) watch(level, e, now);
            long most = System.nanoTime() + TAKING;
            for (Long key : List.copyOf(e.come.keySet())) if (take(level, e, e.standing.get(key.longValue()), now, most)) e.come.remove(key);
            if (!keep && now > OPEN && e.waiting.isEmpty() && e.held.isEmpty() && e.passing.isEmpty() && e.cut.isEmpty() && (e.sweep == null || e.sweep.batches().stream().allMatch(b -> now > b.to() + Sweep.LASTS))) {
                leave(e);
                all.remove();
            }
        }
        if (System.nanoTime() - report > (COUNTED ? 500_000_000L : 5_000_000_000L) && !EVENTS.isEmpty()) {
            if (COUNTED) for (Event e : EVENTS.values()) if (e.d != null && e.sweep != null) Incoming.LOG.info("Wave falls: {} s, faces drawn {}; pieces {}", seconds(e, partial), e.sweep.drawn(), e.sweep.hidden());
            report = System.nanoTime();
            for (Event e : EVENTS.values()) Incoming.LOG.info("Wave falls: near {}, far {}, late {}, waiting {}, to cut {}, changed {} in {} ms ({}), came standing after the blow {} chunks, single blocks kept back till the ruins {}, given ahead {}, {}; pieces stood for {} houses of the far picture, {} s each; {}; {}; the ball's shadows: {}; the smoke's ground: {}; {}", e.near, e.far, e.late, e.left(), TODO.size(), ruined, ruining / 1_000_000, RuinsAhead.BLOWN, RuinsAhead.late, RuinsAhead.lateBlocks, e.given, VoxyHold.state(), e.instead, e.instead == 0 ? 0 : Math.round(100 * e.insteadFor / e.instead) / 100., Sweep.SHARE, e.sweep, NukePass.land(), ClientGas.asked(), FlashBurn.describe());
        }
    }

    /** What Voxy waits for goes before the next cut: after a jump hundreds of chunks are to be cut, and a house stood among its pieces meanwhile. */
    private static final ConcurrentLinkedQueue<Runnable> FIRST = new ConcurrentLinkedQueue<>();

    private static void handOver() {
        for (Runnable r; (r = FIRST.poll()) != null; ) r.run();
    }

    /** What is wanted before the next strike, a little a frame; as a rule all of it was made as the game loaded ({@link #load}). */
    private static void warm() {
        if (!wanted()) return;
        // a missile on its way, or a burst: that one's own frame has enough to do
        signs = EVENTS.isEmpty() && !ClientNuclear.warnings().iterator().hasNext() ? 0 : signs + 1;
        if (signs >= SIGNS) Sweep.expect(true);
        Sweep.warm();
        if (rehearsed) return;
        rehearsed = true;
        // the frame of the first burst ran this code for the first time, many times as slow as the second
        CUTTER.execute(() -> {
            for (int i = 0; i < 60; i++) law(new Detonation(-1, new Vec3(0, 65, 0), 64, 15, true, 0, 0, 0, 1, i, 1, false, 1));
        });
        // and Java links a call as it is first made, some ms for this one: for a wave that is over it does nothing
        var of = new S2C.RuinAhead.Of(-1, Vec3.ZERO, 0, 0);
        Event over = new Event(of);
        over.over = true;
        cut(new Due(new S2C.RuinAhead(of, 0, false, world.dimension().location(), 0, 0, new byte[0], S2C.RuinAhead.Coming.NONE), 0, 0), over, 0, null, null, new Ruins(new int[0], new LevelChunkSection[0], new BitSet[0], new Object[0]), 0, false, List.of());
    }

    private static boolean rehearsed;
    /** Frames since the first sign of a strike, and how many of them its room on the card waits. */
    private static int signs;
    private static final int SIGNS = 4;

    /** With the game's own shaders. */
    static void load() {
        if (wanted()) Sweep.load(ModList.get().isLoaded("iris"));
    }

    /** Whether anything is to be made ahead: there will be no pieces in a replay, nor in a game without a Sodium our hooks fit. */
    private static boolean wanted() {
        return Sweep.AHEAD && ON && !Replay.active() && SodiumHooks.sodium();
    }


    /** Room on the card is won back, twice a second: from what fell, what others took the place of, and what the player left behind; only the far picture shows that, and its pieces come anew. */
    private static void reclaim(Event e, float partial) {
        if (e.sweep == null || System.nanoTime() - e.reclaimed < 500_000_000L) return;
        e.reclaimed = System.nanoTime();
        // Voxy shows it from now on, with the same pieces
        if (VoxyCells.engine(world) == null) for (Standing s : List.copyOf(e.waiting)) if (s.batch != null && !s.blown && s.part.near != null && world.getChunkSource().getChunk(s.part.x, s.part.z, false) == null) {
            e.retire(s.part.key());
            // the far picture's may have come already
            e.prints.remove(s.part.key(), s.part.print);
        }
        double now = e.d == null || keep ? Double.NEGATIVE_INFINITY : seconds(e, partial);
        e.sweep.reclaim(now);
    }

    /**
     * Who draws a chunk may change while the player moves. What the game no longer draws, for a neighbour or the chunk itself is gone, Voxy does, and it must have the ruins by the blow, or the
     * house stands whole among its pieces. The client has them: nothing is asked of the server.
     */
    private static void edge(ClientLevel level, Event e, double now) {
        double at = System.nanoTime() / 1e9;
        if (at - e.edged < .1) return;
        e.edged = at;
        if (VoxyCells.engine(level) == null) return;
        for (Standing s : e.waiting) {
            if (s.part.near == null) continue;
            boolean voxy = rim(level, s.part.x, s.part.z);
            if (voxy == s.voxy) continue;
            s.voxy = voxy;
            // what Voxy was given it keeps
            if (s.asked) continue;
            e.rim += voxy ? 1 : -1;
            if (e.d == null && voxy) e.next.add(s);
            else if (!voxy) e.next.remove(s);
            // between the blow and the front
            if (voxy && s.blown) {
                among(e, s);
                first(level, e, s);
            }
        }
        e.done.removeIf(s -> {
            Part p = s.part;
            if (now > s.passed + TOLD) {
                // a claim may have kept it, and the client is no longer there to be told: the server looks
                if (s.asked && level.getChunkSource().getChunk(p.x, p.z, false) == null) LOST.add(p.key());
                return true;
            }
            if (!s.asked && rim(level, p.x, p.z)) {
                s.asked = true;
                ruins(level, e, p);
            }
            return false;
        });
    }

    /** So long after the front the server has written a chunk's ruins, or refused them, and what the client holds of it has gone to Voxy ({@link VoxyIngest#changed}), s (est.). */
    private static final double TOLD = 3;

    /** The server keeps this chunk as it is, on a claim. */
    static void stays(long chunk) {
        List<BlockAttachedEntity> hung = UNHUNG.remove(chunk);
        if (hung != null && world != null) for (BlockAttachedEntity e : hung) {
            if (e.level() != world || world.getEntity(e.getId()) != null) continue;
            e.revive();
            world.addEntity(e);
        }
        for (Event e : EVENTS.values()) {
            e.stay.add(chunk);
            e.come.remove(chunk);
        }
    }

    /** The game has just made this chunk of the client's. */
    public static void comes(int x, int z) {
        for (Event e : EVENTS.values()) {
            Standing s = e.standing.get(ChunkPos.asLong(x, z));
            if (s != null) e.come(s);
        }
    }

    /** Of a frame, for such chunks whose blow has come, ns: some twenty of them. */
    private static final long TAKING = 4_000_000;

    /**
     * A chunk that came to the client so late that nothing of its own is ready: the pieces there are fly in its place, and if its houses stand at their blow it becomes the ruins these were cut
     * for. The server's, which come with the front, take their place.
     */
    private static boolean take(ClientLevel level, Event e, @Nullable Standing s, double now, long until) {
        if (s == null) return true;
        Part p = s.part;
        if (now < s.breaks - 1) return false;
        // its own ruins came in time after all
        if (p.near != null && s.blown && RuinsAhead.knows(p.x, p.z, p.strike)) return true;
        var read = e.come.get(p.key());
        if (read == null) {
            var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
            e.come.put(p.key(), CompletableFuture.supplyAsync(() -> LodSections.read(inflate(p.far), biomes), net.minecraft.Util.backgroundExecutor()));
            return false;
        }
        if (now < s.breaks || !read.isDone() || System.nanoTime() > until) return false;
        LevelChunk chunk = level.getChunkSource().getChunk(p.x, p.z, false);
        if (chunk != null && !read.isCompletedExceptionally() && RuinsAhead.take(level, chunk, new S2C.RuinAhead(e.at, -1, false, level.dimension().location(), p.x, p.z, new byte[0], S2C.RuinAhead.Coming.NONE), p.strike, read.join())) {
            unhoused(chunk);
            unhung(level, chunk.getPos());
        }
        return true;
    }

    private static double distance(Event e, int x, int z) {
        double dx = Math.max(0, Math.abs(SectionPos.sectionToBlockCoord(x, 8) - e.at.burst().x) - 8), dz = Math.max(0, Math.abs(SectionPos.sectionToBlockCoord(z, 8) - e.at.burst().z) - 8);
        double dy = e.at.burst().y - e.at.ground();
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
    /** Voxy shows what waited for a section of its so long before the first house in it breaks, s: until then the pieces stand in the place of all its houses. */
    private static final double SHOWN = .3;

    /** The chunk's ruins are shown by us; after a new renderer or a respawn they have come anew, and are told again what pieces take. */
    private static void join(ClientLevel level, Part p) {
        if (RuinsAhead.unasked(p.x, p.z, p.strike)) RuinsAhead.falls(level, RuinsAhead.twin(p.x, p.z), p.near.gone);
        RuinsAhead.await(p.x, p.z, p.strike, true);
    }

    /** While the missile flies: Voxy meshes the ruins at an even pace and keeps them back. */
    private static void ahead(ClientLevel level, Event e, double left) {
        long was = e.frame;
        e.frame = System.nanoTime();
        if (e.next.isEmpty() && e.given > 0 && (e.second != null || rested(e, left))) {
            whole(level, e, left, was);
            return;
        }
        int waits = e.far + e.rim - e.given;
        if (waits <= 0 || left <= 0 || left > AHEAD_LATEST && (!TODO.isEmpty() || e.frame - e.came < QUIET * 1e9) || !VoxyHold.room()) return;
        e.turn = Math.min(VOXY_IDLE / 4., e.turn + waits / Math.max(1, (left - AHEAD_DONE - RESTS) / 2) * Math.min(.1, (e.frame - was) / 1e9));
        if (e.turn < 1 || VoxyIngest.taskCount() > VOXY_IDLE) return;
        for (Standing s; e.turn >= 1 && (s = e.next.poll()) != null; e.turn--) {
            long square = VoxyHold.square(s.part.x, s.part.z);
            e.held.computeIfAbsent(square, k -> new ArrayList<>()).add(s);
            e.given++;
            UNDONE.remove(square);
            e.holds.put(square, VoxyHold.hold(square, VoxyCells.engine(level), CUTTER));
            if (s.part.near != null) e.foretold.add(s.part.key());
            first(level, e, s);
        }
    }

    /** Voxy has had nothing to do for so long: the first pictures are meshed, s. One that comes later all the same is only shown later, with the second. */
    private static final double RESTS = 1.5;

    /** The second pictures are begun no sooner before the burst, s: a chunk that comes after that has its first among them, and its house would stand till the front. */
    private static final double SECOND_LATEST = 12;

    private static boolean rested(Event e, double left) {
        boolean busy = left > SECOND_LATEST || VoxyIngest.taskCount() > 0 || !VoxyHold.room() || e.rests == 0;
        for (var squares = e.held.values().iterator(); !busy && squares.hasNext(); ) for (Standing s : squares.next()) busy |= !s.given;
        if (busy) {
            e.rests = System.nanoTime();
            return false;
        }
        if (System.nanoTime() - e.rests < RESTS * 1e9 || left < AHEAD_DONE / 2) return false;
        e.second = new ArrayDeque<>();
        for (var square : e.held.long2ObjectEntrySet()) {
            boolean any = false;
            for (Standing s : square.getValue()) if (s.two) {
                e.second.add(s);
                any = true;
            }
            if (any) VoxyHold.second(square.getLongKey());
        }
        return true;
    }

    /** While the missile flies: the second pictures, for the time the front has passed. What is not given by the burst is given then. */
    private static void whole(ClientLevel level, Event e, double left, long was) {
        if (e.second.isEmpty() || left <= 0 || !VoxyHold.room()) return;
        e.turn = Math.min(VOXY_IDLE / 4., e.turn + e.second.size() / Math.max(1, left - AHEAD_DONE) * Math.min(.1, (e.frame - was) / 1e9));
        if (e.turn < 1 || VoxyIngest.taskCount() > VOXY_IDLE) return;
        for (Standing s; e.turn >= 1 && (s = e.second.poll()) != null; e.turn--) {
            // sent anew meanwhile
            if (e.standing.get(s.part.key()) != s) continue;
            s.two = false;
            ruins(level, e, s.part);
        }
    }

    /**
     * Voxy gets a chunk as it is seen between the blow and the front, or at once whole where nothing is new in it, where a block of it is less than a pixel, or where Voxy does not know
     * how it stands.
     */
    private static void first(ClientLevel level, Event e, Standing s) {
        Part p = s.part;
        s.asked = true;
        VoxyHold.late(p.x, p.z);
        e.owed.remove(p.key());
        Object voxy = away(p.x, p.z) < pixels ? VoxyCells.engine(level) : null;
        FIRST.add(() -> {
            byte[] bare = null;
            if (voxy != null && VoxyCells.enter(voxy)) try {
                bare = bare(level, VoxyCells.of(voxy, 0), p);
            } catch (RuntimeException ex) {
                Incoming.LOG.warn("Wave falls: far chunk {} {} changes to its ruins at once", p.x, p.z, ex);
            } finally {
                VoxyCells.leave(voxy);
            }
            s.two = bare != null;
            VoxyIngest.accept(new S2C.VoxyChunk(level.dimension().location(), p.x, p.z, bare != null ? bare : inflate(p.far)));
            s.given = true;
        });
        CUTTER.execute(WaveFalls::handOver);
    }

    /** A chunk of the far picture less what falls, and without what is new; null: it has only one picture. */
    private static byte @Nullable [] bare(ClientLevel level, VoxyCells old, Part p) {
        var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        List<LodSections.Section> ruins = LodSections.read(inflate(p.far), biomes);
        int n = ruins.size(), x0 = p.x << 4, z0 = p.z << 4;
        if (n == 0) return null;
        int low = ruins.getFirst().y() * 16;
        LevelChunkSection[] stands = new LevelChunkSection[n], then = new LevelChunkSection[n];
        BitSet[] gone = new BitSet[n];
        boolean known = false;
        for (int s = 0; s < n; s++) {
            then[s] = ruins.get(s).blocks();
            stands[s] = new LevelChunkSection(biomes);
            for (int c = 0; c < 4096; c++) {
                BlockState was = old.state(x0 + (c & 15), low + s * 16 + (c >> 8), z0 + (c >> 4 & 15));
                if (!was.isAir()) stands[s].setBlockState(c & 15, c >> 8, c >> 4 & 15, was, false);
            }
            known |= !stands[s].hasOnlyAir();
        }
        if (!known) return null;
        for (int s = 0; s < n; s++) for (int c = 0; !stands[s].hasOnlyAir() && c < 4096; c++) {
            int i = c & 15, k = c >> 4 & 15, y = low + s * 16 + (c >> 8);
            BlockState was = stands[s].getBlockState(i, c >> 8, k), now = then[s].getBlockState(i, c >> 8, k);
            if (was.isAir() || was == now) continue;
            if (!taken(was, now) && (was.getBlock() == now.getBlock() || !(open(old.state(x0 + i - 1, y, z0 + k)) || open(old.state(x0 + i + 1, y, z0 + k))
                    || open(old.state(x0 + i, y, z0 + k - 1)) || open(old.state(x0 + i, y, z0 + k + 1))))) continue;
            if (gone[s] == null) gone[s] = new BitSet(4096);
            gone[s].set(c);
        }
        Bare bare = Bare.of(stands, ruins.toArray(LodSections.Section[]::new), then, gone);
        if (bare.plain()) return null;
        LevelChunkSection[] blocks = new LevelChunkSection[n];
        for (int s = 0; s < n; s++) {
            LevelChunkSection b = bare.sections()[s].blocks();
            // the colours of the ground are those of the ruins, the flash has made them so
            blocks[s] = b == then[s] ? b : new LevelChunkSection(b.getStates(), then[s].getBiomes());
        }
        return LodSections.ofCopy(new ProtoChunk(new ChunkPos(p.x, p.z), UpgradeData.EMPTY, blocks, new ProtoChunkTicks<>(), new ProtoChunkTicks<>(),
                LevelHeightAccessor.create(low, n * 16), biomes, null), level.dimensionType().hasSkyLight());
    }

    /**
     * The far picture shows the ruins of each of Voxy's sections when the first house in it is about to break, and from then on our pieces stand for its houses: for as short as can be, since they are
     * like its own but not the same. A section is as large as the coarsest Voxy may draw over that square.
     */
    private static void show(ClientLevel level, Event e, double now) {
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        e.held.long2ObjectEntrySet().removeIf(square -> {
            long key = square.getLongKey();
            FirstFalls falls = e.falls.get(key);
            // Voxy began anew meanwhile, or another strike let it go: the ruins are on the screen already
            if (VoxyHold.holds(key, e.holds.get(key)) && falls.last() - SHOWN > now) {
                if (falls.first(4, ChunkPos.getX(key) << 5, ChunkPos.getZ(key) << 5) - SHOWN > now) return false;
                int x = ChunkPos.getX(key) << 9, z = ChunkPos.getZ(key) << 9;
                int drawn = VoxyCells.coarsest(new Vec3(Math.abs(x - eye.x) > Math.abs(x + 511 - eye.x) ? x : x + 511, e.at.ground(), Math.abs(z - eye.z) > Math.abs(z + 511 - eye.z) ? z : z + 511), eye, pixels);
                boolean more = false;
                for (Standing s : square.getValue()) if (!s.out && falls.first(drawn, s.part.x, s.part.z) - SHOWN <= now) {
                    more = true;
                    out(e, s, now);
                }
                if (more) VoxyHold.blow(key, e.holds.get(key), (cx, cz, chunks) -> falls.first(level(drawn, chunks), cx, cz) - SHOWN <= now, (cx, cz, chunks) -> falls.last(level(drawn, chunks), cx, cz) - SHOWN <= now,
                        VoxyCells.engine(level), CUTTER);
                e.passing.add(key);
                return false;
            }
            if (VoxyHold.holds(key, e.holds.get(key))) {
                VoxyHold.blow(key, e.holds.get(key), VoxyCells.engine(level), CUTTER);
                e.passing.add(key);
            }
            for (Standing s : square.getValue()) if (!s.out) out(e, s, now);
            e.falls.remove(key);
            return true;
        });
        // thousands of sections are asked: a few times a second is as good
        if (e.passing.isEmpty() || e.d == null || now >= e.asked && now < e.asked + .1) return;
        e.asked = now;
        e.passing.removeIf((long square) -> VoxyHold.pass(square, e.holds.get(square), (x, z, chunks) -> now >= passed(e, x, z, chunks), VoxyCells.engine(level), CUTTER));
    }

    /** Of a section so many chunks wide, or of that the screen shows in its place. */
    private static int level(int drawn, int chunks) {
        return Math.max(drawn, Integer.numberOfTrailingZeros(chunks) - 1);
    }

    /** A chunk given to Voxy after the burst beside others that are kept back: its section goes with the first of them all. */
    private static void among(Event e, Standing s) {
        long square = VoxyHold.square(s.part.x, s.part.z);
        List<Standing> held = e.held.get(square);
        if (held == null || held.contains(s)) return;
        held.add(s);
        e.falls.get(square).add(s.part.x, s.part.z, s.breaks);
    }

    /** The far picture no longer shows its house. */
    private static void out(Event e, Standing s, double now) {
        s.out = true;
        if (s.batch != null) {
            e.instead++;
            e.insteadFor += Math.max(0, s.breaks - now);
        }
        if (s.batch != null) s.batch.shown = true;
        // its second picture was not given in time
        if ((s.two || !s.given) && s.part.near == null && !s.blown) {
            s.blown = true;
            e.waiting.add(s);
        }
    }

    /** Squares held for a strike that ended, and when they are let go: by then the newest mesh of each section is of the land as it stands. */
    private static final Long2LongOpenHashMap UNDONE = new Long2LongOpenHashMap();
    private static final long UNDOING = 240_000_000_000L;

    private static boolean due(ClientLevel level, Event e, Standing s, double now) {
        if (s.blown && s.part.near == null) {
            // to Voxy, while it has little to do
            if (now < s.passed || idle <= 0 || !s.given) return false;
            if (s.two) {
                idle -= 4;
                s.two = false;
                ruins(level, e, s.part);
            }
            return true;
        }
        if (s.blown) {
            if (now < s.passed) return false;
            if (s.asked && !s.given) return false;
            whole(level, s.part);
            // it was not among those given with the second picture of their square
            if (s.asked && s.two) {
                s.two = false;
                ruins(level, e, s.part);
            }
            e.done.add(s);
            return true;
        }
        double left = s.breaks - now;
        // Voxy needs a moment for its mesh: the pieces stand in the place of the house till then, as they do far away
        if (s.voxy && !s.asked && s.part.near != null && left <= (s.batch == null ? 0 : FAR_LEAD)) {
            e.foretold.add(s.part.key());
            among(e, s);
            first(level, e, s);
            if (s.batch != null) s.batch.shown = true;
        }
        boolean far = s.part.near == null && s.batch != null, early = far && left <= FAR_EARLY && idle > 0;
        if (!early && left > (s.batch == null ? 0 : far ? FAR_LEAD : NEAR_LEAD)) return false;
        if (far) idle -= 4;
        return far && kept(level, e, s) || change(level, e, s);
    }

    /** A far chunk that came after the burst: Voxy meshes it at once and keeps it back like those given in flight, as long as its square is not all on the screen. */
    private static boolean kept(ClientLevel level, Event e, Standing s) {
        long square = VoxyHold.square(s.part.x, s.part.z);
        if (!e.held.containsKey(square)) {
            if (e.passing.contains(square) || !VoxyHold.room()) return false;
            UNDONE.remove(square);
            e.holds.put(square, VoxyHold.hold(square, VoxyCells.engine(level), CUTTER));
            e.held.put(square, new ArrayList<>());
            e.falls.put(square, new FirstFalls());
        }
        e.held.get(square).add(s);
        e.falls.get(square).add(s.part.x, s.part.z, s.breaks);
        e.given++;
        first(level, e, s);
        return true;
    }

    private static boolean change(ClientLevel level, Event e, Standing s) {
        e.foretold.remove(s.part.key());
        if (s.part.near == null) {
            s.blown = true;
            among(e, s);
            first(level, e, s);
        } else {
            LevelChunk chunk = level.getChunkSource().getChunk(s.part.x, s.part.z, false);
            // it is no longer here, or was sent anew and is not foreseen: as if there were no pieces
            if (!RuinsAhead.knows(s.part.x, s.part.z, s.part.strike) || chunk == null) {
                if (!s.voxy || chunk != null && !rim(level, s.part.x, s.part.z)) return true;
                // the player has left it: only Voxy shows it
                s.blown = true;
                if (s.batch != null) s.batch.shown = true;
                return false;
            }
            long began = System.nanoTime();
            dye(level, s);
            s.blown = RuinsAhead.blow(level, s.part.x, s.part.z, s.part.strike);
            if (s.blown) unhoused(chunk);
            if (s.blown) unhung(level, chunk.getPos());
            ruining += System.nanoTime() - began;
            if (!s.blown) whole(level, s.part);
        }
        if (s.batch != null) s.batch.shown = true;
        return !s.blown;
    }

    /** What gives a chunk's grass and leaves their colour, section by section: a flash puts others in their place. */
    private static Object[] colours(LevelChunk chunk) {
        Object[] all = new Object[chunk.getSectionsCount()];
        for (int i = 0; i < all.length; i++) all[i] = chunk.getSection(i).getBiomes();
        return all;
    }

    /** Pieces were cut before the flash: a crown it had turned brown was green again as it began to fall. */
    private static void dye(ClientLevel level, Standing s) {
        // what Voxy draws it learns with the ruins only
        if (s.batch == null || s.colours == null || s.part.near == null || s.voxy) return;
        LevelChunk chunk = level.getChunkSource().getChunk(s.part.x, s.part.z, false);
        if (chunk == null) return;
        Object[] now = colours(chunk);
        boolean same = true;
        for (int i = 0; same && i < now.length; i++) same = now[i] == s.colours[i];
        if (same) return;
        s.colours = now;
        s.batch.tint(level);
    }

    /** Between the flash and the blow, a few a frame. */
    private static void dye(ClientLevel level, Event e) {
        long until = System.nanoTime() + 500_000;
        for (int n = e.waiting.size(); n > 0 && System.nanoTime() < until; n--) {
            Standing s = e.waiting.get(e.dyed = (e.dyed + 1) % e.waiting.size());
            if (!s.blown) dye(level, s);
        }
    }

    /** Voxy gets the ruins of a chunk it draws. */
    private static void ruins(ClientLevel level, Event e, Part p) {
        e.owed.remove(p.key());
        FIRST.add(() -> VoxyIngest.accept(new S2C.VoxyChunk(level.dimension().location(), p.x, p.z, inflate(p.far))));
        CUTTER.execute(WaveFalls::handOver);
    }

    /** The front has passed: the chunk is as the server will send it in a moment, or sent it already, and its finished sections are shown in this very frame. */
    private static boolean whole(ClientLevel level, Part p) {
        LevelChunk chunk = level.getChunkSource().getChunk(p.x, p.z, false);
        if (!RuinsAhead.knows(p.x, p.z, p.strike) || chunk == null) return true;
        long began = System.nanoTime();
        if (!RuinsAhead.delivered(p.x, p.z, p.strike)) {
            LevelChunkSection[] live = chunk.getSections();
            for (int i = 0; i < live.length; i++) if (p.near.sections[i] != null) live[i] = p.near.sections[i];
            unhoused(chunk);
            unhung(level, chunk.getPos());
        }
        // the packet with these ruins finds nothing changed any more: Voxy is told from here
        VoxyIngest.changed(chunk, p.near.changed);
        RuinsAhead.whole(p.x, p.z, p.strike);
        RuinsAhead.await(p.x, p.z, p.strike, false);
        ruined++;
        ruining += System.nanoTime() - began;
        return true;
    }

    /** By chunk, the pictures and frames that went with their wall. The server lets them go when it writes the ruins; if it keeps the chunk they are back ({@link #stays}). */
    static final Map<Long, List<BlockAttachedEntity>> UNHUNG = new HashMap<>();

    private static void unhung(ClientLevel level, ChunkPos at) {
        List<BlockAttachedEntity> gone = Hung.loose(level, at);
        if (gone.isEmpty()) return;
        UNHUNG.computeIfAbsent(at.toLong(), k -> new ArrayList<>()).addAll(gone);
        for (BlockAttachedEntity e : gone) level.removeEntity(e.getId(), Entity.RemovalReason.DISCARDED);
    }

    /** Signs and chests whose block is gone: they would hang in the air, and the game would complain of each. */
    static void unhoused(LevelChunk chunk) {
        for (var e : List.copyOf(chunk.getBlockEntities().values())) if (!e.getType().isValid(chunk.getBlockState(e.getBlockPos()))) chunk.removeBlockEntity(e.getBlockPos());
    }

    /** For the log: chunks changed, and how long the frame thread took over them, ns. */
    private static int ruined;
    private static long ruining;

    /** A section of the client's own with the twin's blocks: more blocks are set in it later, so not vanilla's copy, whose palette grows the twin instead. Any thread. */
    static LevelChunkSection ruined(LevelChunkSection to, PalettedContainerRO<Holder<Biome>> biomes) {
        return new LevelChunkSection(own(to.getStates()), biomes);
    }

    /** A copy that shares nothing with {@code of}. Any thread; throws where that is being written into and the copy could take no more blocks. */
    static PalettedContainer<BlockState> own(PalettedContainer<BlockState> of) {
        var data = of.data;
        List<BlockState> kinds = new ArrayList<>();
        // the palette of all states is one for everybody
        if (data.storage().getBits() <= 8) for (int i = 0; i < data.palette().getSize(); i++) kinds.add(data.palette().valueFor(i));
        // copied beside the render thread while a new kind came in: the palette has it, and its cells no room for the number
        if (kinds.contains(null) || data.storage().getBits() <= 8 && kinds.size() > 1 << data.storage().getBits()) throw new IllegalStateException("torn copy: " + kinds.size() + " kinds in " + data.storage().getBits() + " bits");
        return new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, PalettedContainer.Strategy.SECTION_STATES, data.configuration(), data.storage().copy(), kinds);
    }

    /** Of these ruins; null: none yet, or no more. A missile whose ruins were not begun in time is a burst nobody saw coming to the server's part that sends them. */
    private static @Nullable Event event(int strike) {
        Event e = EVENTS.get(strike);
        if (e == null && strike < 0) for (Event o : EVENTS.values()) if (o.d != null && S2C.RuinAhead.sudden(o.d.id()) == strike) return o;
        return e;
    }

    private static void prepare(ClientLevel level) {
        long until = System.nanoTime() + 1_500_000;
        for (int n = TODO.size(); n > 0 && System.nanoTime() < until; n--) {
            Due due = TODO.poll();
            S2C.RuinAhead p = due.p;
            long key = ChunkPos.asLong(p.x(), p.z());
            Event e = event(p.strike());
            // after a burst there is an event as long as there is something to show
            if (e == null && (p.ticks() >= 0 || DONE.contains(p.strike()))) {
                due.done();
                lost(p);
                continue;
            }
            if (e == null) EVENTS.put(p.strike(), e = new Event(p.of()));
            Event of = e;
            Vec3 burst = p.of().burst();
            if (e.d == null) e.at = p.of();
            // the player left it, or came to it: the server sends the other kind
            if (p.far() == (level.getChunkSource().getChunk(p.x(), p.z(), false) != null)) {
                due.done();
                lost(p);
                continue;
            }
            int print = Arrays.hashCode(p.sections()) * 31 + (p.far() ? 1 : 0);
            boolean known = e.prints.containsKey(key) && e.prints.get(key) == print;
            if (known && (p.far() || !Sweep.able())) {
                due.done();
                continue;
            }
            if (p.far()) {
                Object voxy = VoxyCells.engine(level);
                if (voxy == null) {
                    due.done();
                    lost(p);
                    continue;
                }
                e.prints.put(key, print);
                e.owed.add(key);
                e.far++;
                double away = away(p.x(), p.z());
                boolean seen = away < VoxyCells.shown() && Sweep.able();
                Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(), place = new Vec3(SectionPos.sectionToBlockCoord(p.x(), 8), p.of().ground(), SectionPos.sectionToBlockCoord(p.z(), 8));
                CUTTER.execute(() -> due.until(() -> {
                    if (of.over) return;
                    Cut cut = null;
                    List<Land> down = List.of();
                    if (seen && VoxyCells.enter(voxy)) try {
                        cut = shared(due, away, far(away, VoxyCells.drawn(place, eye, pixels)), g -> far(level, voxy, p, g, away, burst));
                        if (cut != null) down = down(of, p.x(), p.z(), burst, c -> land(level, VoxyCells.of(voxy, 2), c));
                    } catch (RuntimeException ex) {
                        Incoming.LOG.warn("Wave falls: far chunk {} {} goes without pieces", p.x(), p.z(), ex);
                    } finally {
                        VoxyCells.leave(voxy);
                    }
                    of.cut(new Part(p.strike(), p.x(), p.z(), print, cut, p.sections(), null, down, true));
                }));
                continue;
            }
            if (!Sweep.able()) {
                due.done();
                continue;
            }
            if (!RuinsAhead.knows(p.x(), p.z(), p.strike())) {
                // read in the same frame or the next; dropped there, it is of no use here either
                if (e.d == null || !(seconds(e, 0) > breaks(e, distance(e, p.x(), p.z())))) TODO.add(due);
                else due.done();
                continue;
            }
            if (known) {
                Standing s = e.standing.get(key);
                if (s != null && s.part.near != null && s.part.strike == p.strike()) join(level, s.part);
                // else its pieces are still being cut, or they were cut for the same burst under another number
                if (s == null || s.part.strike == p.strike()) {
                    due.done();
                    continue;
                }
            }
            e.prints.put(key, print);
            // the player may be gone from here again before the wave
            if (e.owed.remove(key)) LOST.add(key);
            e.near++;
            LevelChunk then = RuinsAhead.twin(p.x(), p.z()).chunk;
            Object[] colours = colours(level.getChunkSource().getChunk(p.x(), p.z(), false));
            int[] changed = RuinsAhead.changed(level, RuinsAhead.twin(p.x(), p.z()));
            // null: nothing falls here, but the ground may change, and that too comes with the front
            BitSet[] gone = new BitSet[changed.length];
            Cells c = near(level, p.x(), p.z(), changed, gone);
            RuinsAhead.falls(level, RuinsAhead.twin(p.x(), p.z()), gone);
            double away = away(p.x(), p.z());
            boolean rim = e.d == null && rim(level, p.x(), p.z()) && VoxyCells.engine(level) != null;
            if (rim) e.rim++;
            List<Land> down = down(e, p.x(), p.z(), burst, at -> land(level, at));
            cut(due, of, print, then, c, new Ruins(changed, new LevelChunkSection[changed.length], gone, colours), away, rim, down);
        }
    }

    /** A chunk the client holds, for the cutting thread. {@code c}: null, nothing falls; {@code to}: without its sections yet; {@code rim}: Voxy draws it till then. */
    private static void cut(Due due, Event of, int print, LevelChunk then, @Nullable Cells c, Ruins to, double away, boolean rim, List<Land> down) {
        S2C.RuinAhead p = due.p;
        boolean lod = rim || labFar;
        CUTTER.execute(() -> due.until(() -> {
            if (of.over) return;
            try {
                for (int i = 0; i < to.changed.length; i++) if (to.changed[i] != 0) to.sections[i] = ruined(then.getSection(i), then.getSection(i).getBiomes());
                Cut cut = shared(due, away, lod ? new Share.Grade(coarse(away), 0, pixels < PLAIN * away) : near(away), g -> {
                    if (c == null) return null;
                    c.far = lod;
                    Cells cells = c.at(g.look());
                    cells.far = lod;
                    cells.flat = g.flat();
                    return Cut.of(cells, p.of().burst(), 1 << g.grain());
                });
                of.cut(new Part(p.strike(), p.x(), p.z(), print, cut, deflate(p.sections()), to, down, rim));
            } catch (RuntimeException ex) {
                Incoming.LOG.warn("Wave falls: chunk {} {} goes without pieces", p.x(), p.z(), ex);
            }
        }));
    }

    /** The game does not build a chunk before all round it are here: until then Voxy draws it, and told only when it changes it would show the house for a second more. */
    private static boolean rim(ClientLevel level, int x, int z) {
        for (int i = 0; i < 9; i++) if (level.getChunkSource().getChunk(x + i % 3 - 1, z + i / 3 - 1, false) == null) return true;
        return false;
    }

    private static boolean taken(BlockState was, BlockState now) {
        return !was.isAir() && was != now && (now.isAir() || was.getBlock() != now.getBlock() && !now.isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO));
    }

    /** Where rubble lies in the place of a wall, the wall is seen until it goes; ground, which has no free side, only changes. Cells of one block. */
    private static void walls(Cells c, At ruins, @Nullable Gone gone) {
        for (int j = 0; j < c.ny; j++) for (int k = 0; k < c.nz; k++) for (int i = 0; i < c.nx; i++) {
            BlockState was = c.state(i, j, k);
            if (was.isAir() || was.getBlock() == ruins.at(i, c.y + j, k).getBlock()) continue;
            if (open(c.state(i - 1, j, k)) || open(c.state(i + 1, j, k)) || open(c.state(i, j, k - 1)) || open(c.state(i, j, k + 1))) {
                c.take(i, j, k);
                if (gone != null) gone.gone(i, c.y + j, k);
            }
        }
    }

    /** A block a piece takes, by its height in the world. */
    private interface Gone {
        void gone(int i, int y, int k);
    }

    private static boolean open(BlockState s) {
        return !s.isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    /** What a loaded chunk loses. {@code gone}: by section, for {@link Bare}. */
    private static @Nullable Cells near(ClientLevel level, int x, int z, int[] changed, @Nullable BitSet[] gone) {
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
        Gone went = (i, y, k) -> {
            int s = live.getSectionIndex(y);
            if (gone[s] == null) gone[s] = new BitSet(4096);
            gone[s].set(Bare.cell(i, y, k));
        };
        var lamps = level.getLightEngine().getLayerListener(LightLayer.BLOCK);
        var sky = level.getLightEngine().getLayerListener(LightLayer.SKY);
        LevelChunkSection[] blocks = new LevelChunkSection[9];
        DataLayer[] lit = new DataLayer[9], open = new DataLayer[9];
        int at = Integer.MIN_VALUE;
        for (int j = -1; j <= c.ny; j++) {
            int y = low + j;
            if (y < min || y >= level.getMaxBuildHeight()) continue;
            if (y >> 4 != at) {
                at = y >> 4;
                for (int n = 0; n < 9; n++) {
                    if (round[n] == null) continue;
                    SectionPos section = SectionPos.of(round[n].getPos(), at);
                    blocks[n] = round[n].getSection(round[n].getSectionIndex(y));
                    lit[n] = lamps.getDataLayerData(section);
                    open[n] = sky.getDataLayerData(section);
                }
            }
            LevelChunkSection ruins = then.getSection(then.getSectionIndex(y));
            for (int k = -1; k <= 16; k++) for (int i = -1; i <= 16; i++) {
                int n = (k + 16 >> 4) * 3 + (i + 16 >> 4);
                if (round[n] == null) continue;
                BlockState s = blocks[n].getBlockState(i & 15, y & 15, k & 15);
                c.set(i, j, k, s, lit[n] == null ? 0 : lit[n].get(i & 15, y & 15, k & 15), open[n] == null ? 15 : open[n].get(i & 15, y & 15, k & 15));
                if (n == 4 && j >= 0 && j < c.ny && taken(s, ruins.getBlockState(i, y & 15, k))) {
                    c.take(i, j, k);
                    went.gone(i, y, k);
                }
            }
        }
        walls(c, (i, y, k) -> then.getSection(then.getSectionIndex(y)).getBlockState(i, y & 15, k), went);
        ground(c, (i, y, k) -> y < min || y >= level.getMaxBuildHeight() ? Blocks.AIR.defaultBlockState() : then.getSection(then.getSectionIndex(y)).getBlockState(i, y & 15, k));
        return c;
    }

    /** How far a piece flies at most, chunks: off a mountain it is in the air for some five seconds. */
    private static final int FLIES = 12;

    /** The land behind a chunk as seen from the burst, what of it was not read yet. */
    private static List<Land> down(Event e, int x, int z, Vec3 burst, java.util.function.LongFunction<@Nullable Land> read) {
        double dx = (x << 4) + 8 - burst.x, dz = (z << 4) + 8 - burst.z, d = Math.max(1, Math.hypot(dx, dz));
        List<Land> out = new ArrayList<>();
        for (int k = 0; k <= FLIES; k++) for (int side = -1; side <= 1; side++) {
            long c = ChunkPos.asLong(x + (int) Math.round((dx * k - dz * side) / d), z + (int) Math.round((dz * k + dx * side) / d));
            if (!e.land.add(c)) continue;
            Land l = read.apply(c);
            if (l != null) out.add(l);
            else e.land.remove(c);
        }
        return out;
    }

    /** Of a chunk the client holds. */
    private static @Nullable Land land(ClientLevel level, long at) {
        LevelChunk chunk = level.getChunkSource().getChunk(ChunkPos.getX(at), ChunkPos.getZ(at), false);
        if (chunk == null) return null;
        float[] h = new float[256];
        for (int i = 0; i < 256; i++) h[i] = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, i & 15, i >> 4) + 1;
        return new Land(at, 1, h);
    }

    /** Of a chunk only Voxy holds, by cells of four blocks. */
    private static Land land(ClientLevel level, VoxyCells cells, long at) {
        float[] h = new float[16];
        int low = level.getMinBuildHeight() >> 2, high = level.getMaxBuildHeight() >> 2;
        for (int i = 0; i < 16; i++) {
            int y = high - 1;
            while (y >= low && cells.state((ChunkPos.getX(at) << 2) + (i & 3), y, (ChunkPos.getZ(at) << 2) + (i >> 2)).isAir()) y--;
            h[i] = y < low ? -1e5f : y + 1 << 2;
        }
        return new Land(at, 4, h);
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

    /** What a chunk nobody holds loses, from the far picture as it stands: read and cut as {@code grade} says. */
    private static @Nullable Cut far(ClientLevel level, Object voxy, S2C.RuinAhead p, Share.Grade grade, double away, Vec3 burst) {
        // one finer than it is to look, for the colours of what its cells stand for
        boolean wide = grade.look() > 1;
        int coarse = wide ? grade.look() - 1 : grade.look();
        Map<Integer, LevelChunkSection> then = new HashMap<>();
        int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
        for (LodSections.Section s : LodSections.read(inflate(p.sections()), level.registryAccess().registryOrThrow(Registries.BIOME))) {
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
        c.far = true;
        c.flat = grade.flat();
        var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        for (int j = -1; j <= c.ny; j++) for (int k = -1; k <= n; k++) for (int i = -1; i <= n; i++) {
            int vx = (p.x() << 4 >> coarse) + i, vy = (low >> coarse) + first + j, vz = (p.z() << 4 >> coarse) + k, l = old.light(vx, vy, vz);
            c.set(i, j, k, old.state(vx, vy, vz), l >> 4 & 15, l & 15);
            if (i < 0 || k < 0 || j < 0 || i >= n || k >= n || j >= c.ny) continue;
            c.biome(i, j, k, old.biome(vx, vy, vz, biomes::get));
            if (gone[((first + j) * n + k) * n + i]) c.take(i, j, k);
        }
        if (coarse == 0) walls(c, ruins, null);
        ground(c, ruins);
        if (wide) {
            c = c.coarserAlike();
            c.far = true;
            c.flat = grade.flat();
        }
        return Cut.of(c, burst, 1 << grade.grain());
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
        // a pack's shadow map comes by here too, with the sun for an eye: by its pixels a house would be cut into cubes of sixteen blocks
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS || ShaderPack.shadows()) return;
        drawn = false;
        if (EVENTS.isEmpty() && lab == null) {
            if (wanted()) Sweep.rehearse(e.getCamera().getPosition(), e.getModelViewMatrix(), e.getProjectionMatrix(), false, true);
            return;
        }
        pixels = e.getProjectionMatrix().m11() * Minecraft.getInstance().getWindow().getHeight() / 2;
        if (lab != null && labClock != null) {
            double now = labClock.getAsDouble();
            for (Sweep.Batch b : lab.batches()) b.shown = now > b.from() - AHEAD;
            lab.draw(now, e.getCamera().getPosition(), e.getModelViewMatrix(), e.getProjectionMatrix());
            drawn = lab.active > 0;
        }
        for (Event v : EVENTS.values()) {
            double now = now(v);
            if (Double.isNaN(now) || v.sweep == null) continue;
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
        if (EVENTS.isEmpty() && wanted()) Sweep.rehearse(eye, pose, new Matrix4f(RenderSystem.getProjectionMatrix()), true, true);
        for (Event v : EVENTS.values()) {
            double now = now(v);
            if (!Double.isNaN(now) && v.sweep != null) v.sweep.shadows(now, eye, pose, new Matrix4f(RenderSystem.getProjectionMatrix()));
        }
    }

    /** For the lab: every chunk is changed to its ruins now. */
    public static void changeAll() {
        ClientLevel level = Minecraft.getInstance().level;
        for (Event e : EVENTS.values()) {
            show(level, e, Double.POSITIVE_INFINITY);
            for (Standing s : e.next) if (s.part.near == null) e.waiting.add(s);
            e.next.clear();
            e.waiting.removeIf(s -> change(level, e, s) || s.part.near != null && whole(level, s.part));
        }
    }

    /** For the lab ({@code falls whole}): chunks whose pieces fly, and those of them in which the house is still seen; null: not counted. */
    public static int @Nullable [] watched;
    private static final Set<Long> WATCHED = new HashSet<>();

    /** Each chunk once, a tenth of a second after its blow: whoever draws it, the game or Voxy, must have its ruins. */
    private static void watch(ClientLevel level, Event e, double now) {
        for (Standing s : e.standing.values()) {
            if (s.batch == null || s.batch.gone || now < s.breaks + .1 || now > s.breaks + 2 || !WATCHED.add(s.part.key() ^ (long) e.at.strike() << 48)) continue;
            LevelChunk live = level.getChunkSource().getChunk(s.part.x, s.part.z, false);
            boolean voxy = rim(level, s.part.x, s.part.z), knows = RuinsAhead.knows(s.part.x, s.part.z, s.part.strike);
            boolean whole = voxy ? (!s.given || VoxyHold.waits(s.part.x, s.part.z)) && VoxyCells.engine(level) != null : !knows ? e.come.containsKey(s.part.key()) : RuinsAhead.houses(live.getSections(), RuinsAhead.twin(s.part.x, s.part.z).chunk.getSections());
            watched[0]++;
            if (!whole) continue;
            watched[1]++;
            Incoming.LOG.info("Wave falls: the house of {} {} still stands, drawn by {}", s.part.x, s.part.z, voxy ? "Voxy" : "the game");
        }
    }

    /** For the lab. */
    public static List<Sweep> sweeps() {
        return EVENTS.values().stream().map(v -> v.sweep).filter(Objects::nonNull).toList();
    }
}
