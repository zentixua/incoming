package ua.zentix.fires;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.WorldRules;
import ua.zentix.fire.Fires;

/**
 * The game's fire block as a flame among blocks: flint and steel, lava, lightning, a fireball put it there, and it warms what it touches until that burns by
 * itself. Then it has done its work and goes; on what burns for ever, such as netherrack, it stays.
 */
public final class OrdinaryFire {
    /** Seconds between two ticks of a fire block: 30 to 40 ticks. */
    private static final double SECONDS = 1.75;
    static final Cause NOBODY = cause(null);

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, WorldFires.ID);
    private static final Supplier<AttachmentType<Lit>> LIT = ATTACHMENTS.register("lit", () -> AttachmentType.builder(Lit::new).build());

    /** Who put down the fires that have caught on nothing yet; the oldest are forgotten first. */
    private static final class Lit {
        static final int MOST = 1024;
        /** Ticks: a fire not seen alive for so long has gone, the next one there is another's. */
        static final int LONGEST = 200;
        final Long2ObjectLinkedOpenHashMap<Hand> by = new Long2ObjectLinkedOpenHashMap<>();
    }

    private record Hand(UUID player, long seen) {}

    private OrdinaryFire() {}

    static void register(IEventBus mod, IEventBus game) {
        ATTACHMENTS.register(mod);
        game.addListener(EventPriority.LOWEST, (BlockEvent.EntityPlaceEvent e) -> {
            if (!(e.getLevel() instanceof ServerLevel level) || !e.getPlacedBlock().is(Blocks.FIRE)) return;
            var by = level.getData(LIT).by;
            if (!(e.getEntity() instanceof Player p)) {
                by.remove(e.getPos().asLong());
                return;
            }
            by.putAndMoveToLast(e.getPos().asLong(), new Hand(p.getUUID(), level.getGameTime()));
            if (by.size() > Lit.MOST) by.removeFirst();
        });
    }

    /** One for all fires of one hand: each cause has a number and a block writer of its own while it burns. */
    private static Cause cause(@Nullable UUID player) {
        return new Cause(UUID.nameUUIDFromBytes((WorldFires.ORIGIN + "/" + player).getBytes(StandardCharsets.UTF_8)), WorldFires.ORIGIN, player, null, WorldRules.ALL);
    }

    /** A fire block lives and has something to burn round it, or stands on what burns for ever. */
    public static void touches(ServerLevel level, BlockPos at) {
        if (Fires.goes(level, at)) {
            level.removeBlock(at, false);
            return;
        }
        var hands = level.hasData(LIT) ? level.getData(LIT).by : null;
        Hand by = hands == null ? null : hands.remove(at.asLong());
        long now = level.getGameTime();
        if (by != null && now - by.seen > Lit.LONGEST) by = null;
        Cause cause = by == null ? NOBODY : cause(by.player);
        boolean caught = false, fuel = false;
        for (Direction d : Direction.values()) {
            BlockPos p = at.relative(d);
            caught |= Fires.warm(level, p, SECONDS, cause);
            fuel |= Fires.fuel(level, p);
        }
        BlockState under = level.getBlockState(at.below());
        // it goes when ours goes on for it, and when all round it has burnt out: the game would keep it on a charred log for ever
        if (!caught && fuel || under.isFireSource(level, at.below(), Direction.UP)) {
            if (by != null) hands.putAndMoveToLast(at.asLong(), new Hand(by.player, now));
            return;
        }
        level.removeBlock(at, false);
    }
}
