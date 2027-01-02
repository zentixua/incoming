package ua.zentix.world;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.IntPredicate;
import java.util.function.LongUnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.Base;
import ua.zentix.base.api.BlockFacts;
import ua.zentix.base.api.BlockWriter;
import ua.zentix.base.api.Craft;
import ua.zentix.base.api.Material;
import ua.zentix.base.api.Plain;
import ua.zentix.base.api.WorldRules;
import ua.zentix.laws.core.At;
import ua.zentix.laws.core.Held;
import ua.zentix.laws.core.Laws;
import ua.zentix.laws.core.Write;
import ua.zentix.laws.core.Writer;

/** The engine's hand in the world: what it takes, lays and lets break goes through the one {@link BlockWriter}, in the name of its deed. Server thread. */
final class Hand implements Writer.Game {
    private final ServerLevel level;
    private final Names names;
    private final Deeds deeds;
    private final Things things;
    private final LevelLaws laws;
    private final LongUnaryOperator saved;
    /** One for each deed: it keeps what claims have answered it. */
    private final Map<Long, BlockWriter> writers = new HashMap<>();
    /** Changed, and what stands beside it has not been told yet; each of one deed. In the order in which it was done. */
    private record Beside(long deed, List<BlockPos> at) {}
    private final ArrayDeque<Beside> changed = new ArrayDeque<>();
    private void changed(long deed, BlockPos at) {
        Beside b = changed.peekLast();
        if (b == null || b.deed != deed || b.at.size() >= 64) changed.add(b = new Beside(deed, new ArrayList<>()));
        b.at.add(at);
    }
    private long deed;
    /** The hand is at work: a change the world tells of at one place is its own; or every one is, while much of a chunk is put at once. */
    private @Nullable BlockPos at;
    private boolean whole;
    /** The chunk last asked about for many at once; null: not in it, for a craft is near. */
    private @Nullable LevelChunk plain;
    private long plainOf;
    private int plainAt = -1;

    Hand(ServerLevel level, Names names, Deeds deeds, Things things, LongUnaryOperator saved, LevelLaws laws) {
        this.laws = laws;
        this.saved = saved;
        this.things = things;
        this.level = level;
        this.names = names;
        this.deeds = deeds;
    }

    private BlockWriter writer(long deed) {
        return writers.computeIfAbsent(deed, d -> BlockWriter.of(level, deeds.cause(d)));
    }

    static BlockPos pos(long at) {
        return new BlockPos(At.x(at), At.y(at), At.z(at));
    }

    @Override
    public boolean loaded(long chunk) {
        return near(chunk) && things.ready(chunk);
    }

    /** With those round it: what is changed here may reach over its edge. */
    boolean near(long chunk) {
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) if (level.getChunkSource().getChunkNow(At.cx(chunk) + x, At.cz(chunk) + z) == null) return false;
        return true;
    }

    /** So near a player everything is written before all else, blocks. */
    private static final double NEAR = 64;

    /**
     * What comes late is seen: near a player first, then what somebody has in view, then the rest; of each much of a chunk before a few blocks; and each as the wave comes to whoever looks on, for to the eye and the ear of one who is far off it comes later. In a city a part of it is
     * due before the players' own street and out of everybody's sight.
     */
    @Override
    public double first(long chunk, long tick, int count) {
        double far = Double.MAX_VALUE;
        int x = (At.cx(chunk) << 4) + 8, z = (At.cz(chunk) << 4) + 8;
        for (ServerPlayer p : level.players()) far = Math.min(far, (p.getX() - x) * (p.getX() - x) + (p.getZ() - z) * (p.getZ() - z));
        far = Math.max(0, Math.sqrt(far) - 8);
        return (far <= NEAR ? -4e12 : seen(chunk) ? -2e12 : 0) + (count >= MANY ? 0 : 1e12) + tick + Math.min(far, 1e9) / SOUND;
    }

    /** Somebody has that chunk in view. */
    boolean seen(long chunk) {
        int x = At.cx(chunk), z = At.cz(chunk);
        for (ServerPlayer p : level.players()) if (p.getChunkTrackingView().contains(x, z)) return true;
        return false;
    }

    /** Blocks a tick. */
    private static final double SOUND = 17.15;

    /** Places in one question at most, as many as {@code Claims} puts into one; what more there is comes in a later tick, or is asked one by one. */
    private static final int AT_ONCE = 1024;

    /** Each question wakes every claim mod, so they are asked about the next ones together; the writer keeps the answers for this tick. */
    @Override
    public void next(List<Write> due) {
        Map<Long, List<BlockPos>> by = new LinkedHashMap<>();
        Map<Long, Boolean> there = new HashMap<>();
        for (Write w : due.size() > AT_ONCE ? due.subList(0, AT_ONCE) : due)
            if (w.what() != Write.What.DROP && there.computeIfAbsent(At.chunk(w.at()), this::loaded)) by.computeIfAbsent(w.deed(), d -> new ArrayList<>()).add(pos(w.at()));
        by.forEach(this::may);
    }

    @Override
    public boolean keeps(long deed, long at, boolean lays) {
        this.deed = deed;
        return !may(deeds.cause(deed).may(), pos(at)) || !writer(deed).may(pos(at)) || laws.kept(new Laws.Ask(deed, at, lays));
    }

    @Override
    public int many() {
        return MANY;
    }

    /** From so many on a chunk is put at once. */
    static int MANY = Integer.getInteger("zentix.laws.many", 8);

    @Override
    public int plain(long at) {
        long chunk = At.chunk(at);
        // a mod's craft may come near between two ticks
        if (chunk != plainOf || plainAt != level.getServer().getTickCount()) {
            plainOf = chunk;
            plainAt = level.getServer().getTickCount();
            LevelChunk c = level.getChunkSource().getChunkNow(At.cx(chunk), At.cz(chunk));
            double high = (level.getMaxBuildHeight() - level.getMinBuildHeight()) / 2.;
            plain = c == null || Craft.mayHaveCraftNear(level, new Vec3((At.cx(chunk) << 4) + 8, level.getMinBuildHeight() + high, (At.cz(chunk) << 4) + 8), high + CRAFT) ? null : c;
        }
        int y = At.y(at);
        if (plain == null || level.isOutsideBuildHeight(y)) return -1;
        BlockState s = plain.getSection(plain.getSectionIndex(y)).getBlockState(At.x(at) & 15, y & 15, At.z(at) & 15);
        // most of a wall is one block
        if (s != state) {
            state = s;
            code = Plain.is(s) ? names.of(s) : -1;
        }
        return code;
    }

    private @Nullable BlockState state;
    private int code;

    /** So far from a craft Sable may keep a copy of the world's blocks, which hears only of those that change one by one: its sections near by, a chunk, and twenty ticks of flight. */
    private static final double CRAFT = 72;

    /** The same for who knows no world: what is given to the engine may outlive one. */
    static IntPredicate plain(Names names) {
        return c -> Plain.is(names.state(c));
    }

    @Override
    public boolean plain(int code) {
        return Plain.is(names.state(code));
    }

    @Override
    public boolean[] keep(List<Write> of) {
        boolean[] keeps = new boolean[of.size()];
        Map<Long, List<BlockPos>> by = new LinkedHashMap<>();
        for (Write w : of) by.computeIfAbsent(w.deed(), d -> new ArrayList<>()).add(pos(w.at()));
        Map<Long, LongOpenHashSet> may = new HashMap<>();
        by.forEach((d, l) -> {
            List<BlockPos> left = may(d, l, false);
            // in most places nobody keeps anything
            if (left.size() == l.size()) return;
            LongOpenHashSet in = new LongOpenHashSet();
            for (BlockPos p : left) in.add(p.asLong());
            may.put(d, in);
        });
        long last = 0;
        boolean free = false;
        for (int i = 0; i < keeps.length; i++) {
            Write w = of.get(i);
            if (i == 0 || w.deed() != last) free = laws.voice.free(last = w.deed());
            LongOpenHashSet in = may.isEmpty() ? null : may.get(w.deed());
            keeps[i] = in != null && !in.contains(pos(w.at()).asLong()) || !free && laws.kept(new Laws.Ask(w.deed(), w.at(), w.what() == Write.What.LAY));
        }
        return keeps;
    }

    @Override
    public void put(long chunk, int count, int[] places, int[] codes, long[] deed) {
        List<BlockPos> at = new ArrayList<>(count);
        List<BlockState> to = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            at.add(pos(At.out(chunk, places[i])));
            to.add(names.state(codes[i]));
        }
        List<BlockPos> heard;
        whole = true;
        try {
            heard = BlockWriter.whole(level, level.getChunk(At.cx(chunk), At.cz(chunk)), at, to, i -> deeds.cause(deed[i]));
        } finally {
            whole = false;
        }
        // in the order of the list, so each is found again going along with it
        for (int i = 0, k = 0; k < heard.size(); i++) if (at.get(i) == heard.get(k)) {
            changed(deed[i], at.get(i));
            k++;
        }
    }

    /** Which of these a claim or a rule keeps from the deed: asked at once, for each question wakes every claim mod. */
    List<BlockPos> may(long deed, List<BlockPos> at) {
        return may(deed, at, true);
    }

    private List<BlockPos> may(long deed, List<BlockPos> at, boolean again) {
        List<BlockPos> left = new ArrayList<>(at);
        WorldRules rules = deeds.cause(deed).may();
        if (!rules.breaks() || !rules.glass() || !rules.rubbleStays()) left.removeIf(p -> !may(rules, p));
        if (left.isEmpty()) return left;
        if (again) writer(deed).filter(left); else writer(deed).filterOnce(left);
        return left;
    }

    /** The world's own rules for that deed: what stands there may be broken, or a piece may stay there as a block. */
    private boolean may(WorldRules rules, BlockPos p) {
        if (!rules.breaks()) return false;
        if (rules.glass() && rules.rubbleStays()) return true;
        BlockState there = level.getBlockState(p);
        return there.isAir() ? rules.rubbleStays() : rules.glass() || BlockFacts.of(there).material() != Material.GLASS;
    }

    @Override
    public Held at(long at) {
        BlockPos p = pos(at);
        int code = names.of(level.getBlockState(p));
        return code == 0 ? Held.NOTHING : new Held(code, bytes(BlockWriter.whole(level, p)));
    }

    @Override
    public void set(long at, Held now) {
        BlockPos p = pos(at);
        BlockState was = level.getBlockState(p), to = names.state(now.code());
        this.at = p;
        try {
            if (!writer(deed).put(p, to, tag(now.holds()))) return;
        } finally {
            this.at = null;
        }
        changed(deed, p);
        // water belongs to the place and not to the block it stood in: it stays where a block goes, and none comes with one that is laid down. That is the game's, and told as its change
        BlockState then = to.isAir() && !(was.getBlock() instanceof LiquidBlock) ? was.getFluidState().createLegacyBlock() : to.hasProperty(BlockStateProperties.WATERLOGGED) ? to.setValue(BlockStateProperties.WATERLOGGED, false) : to;
        if (then != to) level.setBlock(p, then, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    @Override
    public void item(long at, Held breaks) {
        drops(at, breaks);
    }

    /** Nothing is left of a block that is only itself; one that holds something gives it up as if it broke there. */
    @Override
    public void bits(long at, Held breaks) {
        if (breaks.holds() != null) drops(at, breaks);
    }

    /** It breaks there by its own rule, which asks nobody. */
    void drops(long at, Held breaks) {
        BlockPos p = pos(at);
        this.at = p;
        try {
            BlockWriter.breaks(level, p, names.state(breaks.code()), tag(breaks.holds()));
        } finally {
            this.at = null;
        }
    }

    @Override
    public void did(Write w, Held value) {
        laws.voice.did(w, value);
    }

    @Override
    public long saved(long chunk) {
        return saved.applyAsLong(chunk);
    }

    boolean own(BlockPos p) {
        return whole || p.equals(at);
    }

    /**
     * What stands beside the changed places reacts now, as in the game: water runs in, a torch drops. That is the game's doing and comes back as its change. It costs half as much as the writing itself and comes after it: a wall that stands
     * though the wave is past is seen, and not a pane that lets go of it a little later.
     */
    void wake(BooleanSupplier time) {
        while (!changed.isEmpty() && time.getAsBoolean()) {
            Beside b = changed.poll();
            writer(b.deed).wake(b.at);
        }
    }

    /** Something has changed and those beside it have not been told. */
    boolean wakes() {
        return !changed.isEmpty();
    }

    /** Nothing goes on: claims are asked anew by whatever comes next. */
    void forget() {
        writers.clear();
    }

    static byte @Nullable [] bytes(@Nullable CompoundTag tag) {
        if (tag == null) return null;
        var out = new ByteArrayOutputStream();
        try {
            NbtIo.write(tag, new DataOutputStream(out));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    static @Nullable CompoundTag tag(byte @Nullable [] holds) {
        if (holds == null) return null;
        try {
            return NbtIo.read(new DataInputStream(new ByteArrayInputStream(holds)));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
