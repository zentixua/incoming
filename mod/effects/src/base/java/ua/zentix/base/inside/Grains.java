package ua.zentix.base.inside;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FallingBlock;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.Base;

/**
 * Sand, gravel and powder beside a change of ours. The game lets a block of them fall at any change beside it, even one that has hung in the air for years, and each
 * that falls sets off those beside it: one broken pane brought down every street and roof of powder in a city. What an event changes lets go only what
 * stood on it: a block that hung already hangs on, and one that falls for us leaves and lands by the same rule. By a player's hand, or for any other cause, all
 * goes as the game has it.
 */
public final class Grains {
    private static final String OURS = "zentix_event";
    /** Ticks between two looks for places whose turn never came. */
    private static final int SWEEP = 200;
    /** So many places at most wait for a chunk that has left memory, over one look: with more, those fall as the game has it. */
    static final int MOST = 1 << 16;

    /** Places that wait for the game's tick to fall for a cause of ours. */
    private static final class Woken {
        final Long2ObjectOpenHashMap<Block> at = new Long2ObjectOpenHashMap<>();
        long swept;
    }

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Base.ID);
    private static final Supplier<AttachmentType<Woken>> WOKEN = ATTACHMENTS.register("grains", () -> AttachmentType.builder(() -> new Woken()).build());

    /** The world where a change of ours is under way; set for the length of one call on the server's thread, so nothing of a world is kept. */
    private static @Nullable ServerLevel changing;

    private Grains() {}

    public static void register(IEventBus bus) {
        ATTACHMENTS.register(bus);
    }

    /** What reacts to {@code change} reacts to an event of ours. */
    public static void during(ServerLevel level, Runnable change) {
        ServerLevel outer = changing;
        changing = level;
        try {
            change.run();
        } finally {
            changing = outer;
        }
    }

    /** Whether a block is left as it is when what lies {@code to} that side of it has changed; if not and the change is ours, so is its fall. */
    public static boolean stays(LevelAccessor in, BlockPos at, Block block, Direction to) {
        ServerLevel level = changing;
        if (level == null || level != in) return false;
        if (to != Direction.DOWN && FallingBlock.isFree(level.getBlockState(at.below()))) return true;
        wakes(level, at, block);
        return false;
    }

    /** One that we lay down, or that lands for us, takes its first turn for us too: what bore it may be gone by then. */
    public static void lies(LevelAccessor in, BlockPos at, Block block) {
        if (changing != null && changing == in) wakes(changing, at, block);
    }

    private static void wakes(ServerLevel level, BlockPos at, Block block) {
        Woken w = level.getData(WOKEN);
        long now = level.getGameTime();
        if (now - w.swept > SWEEP) {
            w.swept = now;
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            // one in a chunk that has left memory waits there for its tick, and one whose turn is in this tick is scheduled no more
            boolean many = w.at.size() > MOST;
            w.at.long2ObjectEntrySet().removeIf(e -> !level.isLoaded(p.set(e.getLongKey())) ? many : !level.getBlockTicks().hasScheduledTick(p, e.getValue()) && !level.getBlockTicks().willTickThisTick(p, e.getValue()));
        }
        w.at.put(at.asLong(), block);
    }

    /** How many places wait (for tests). */
    static int waiting(ServerLevel level) {
        return level.getData(WOKEN).at.size();
    }

    /** The game's turn of such a block has come: it leaves its place. */
    public static void leaves(ServerLevel level, BlockPos at, Runnable tick) {
        if (level.hasData(WOKEN) && level.getData(WOKEN).at.remove(at.asLong()) != null) during(level, tick);
        else tick.run();
    }

    /** One that leaves for us is known by it until it lies, over a save too. */
    public static boolean ours(FallingBlockEntity grain) {
        return grain.getPersistentData().getBoolean(OURS);
    }

    /** Marks one that leaves. */
    public static void falls(FallingBlockEntity grain) {
        if (changing != null && changing == grain.level()) grain.getPersistentData().putBoolean(OURS, true);
    }

    /** It moves, and lands. */
    public static void moves(FallingBlockEntity grain, Runnable tick) {
        if (grain.level() instanceof ServerLevel level && ours(grain)) during(level, tick);
        else tick.run();
    }
}
