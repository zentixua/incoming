package ua.zentix.world;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongUnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.Base;
import ua.zentix.base.api.BlockFacts;
import ua.zentix.base.api.BlockWriter;
import ua.zentix.base.api.Material;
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
    /** Changed since the neighbours were last told, by deed. */
    private final Map<Long, List<BlockPos>> changed = new HashMap<>();
    private long deed;
    /** The hand is at work: a change the world tells of at one place is its own. */
    private @Nullable BlockPos at;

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

    /** Which of these a claim or a rule keeps from the deed: asked at once, for each question wakes every claim mod. */
    List<BlockPos> may(long deed, List<BlockPos> at) {
        List<BlockPos> left = new ArrayList<>(at);
        WorldRules rules = deeds.cause(deed).may();
        left.removeIf(p -> !may(rules, p));
        if (!left.isEmpty()) writer(deed).filter(left);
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
    public boolean ready(Write w) {
        return w.what() != Write.What.TAKE || laws.begun(w.piece());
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
        changed.computeIfAbsent(deed, d -> new ArrayList<>()).add(p);
        // water belongs to the place and not to the block it stood in: it stays where a block goes, and none comes with one that is laid down. That is the game's, and told as its change
        BlockState then = to.isAir() && !(was.getBlock() instanceof LiquidBlock) ? was.getFluidState().createLegacyBlock() : to.hasProperty(BlockStateProperties.WATERLOGGED) ? to.setValue(BlockStateProperties.WATERLOGGED, false) : to;
        if (then != to) level.setBlock(p, then, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    @Override
    public void item(long at, Held breaks) {
        drops(at, breaks);
    }

    /** What is left of a block that is only itself says {@link WorldLaws#leaves}; one that holds something gives it up as if it broke there. */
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
        WorldLaws.Leaves by = WorldLaws.leaves;
        if (by != null && w.what() == Write.What.BITS && value.code() != 0 && value.holds() == null) by.bits(level, deeds.cause(w.deed()), pos(w.at()), names.state(value.code()));
        laws.voice.did(w, value);
    }

    @Override
    public long saved(long chunk) {
        return saved.applyAsLong(chunk);
    }

    boolean own(BlockPos p) {
        return p.equals(at);
    }

    /** What stands beside the changed places reacts now, as in the game: water runs in, a torch drops. That is the game's doing and comes back as its change. */
    void wake() {
        if (changed.isEmpty()) return;
        Map<Long, List<BlockPos>> now = new HashMap<>(changed);
        changed.clear();
        now.forEach((d, l) -> writer(d).wake(l));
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
