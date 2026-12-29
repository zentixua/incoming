package ua.zentix.incoming.compat.ledger;

import com.github.quiltservertools.ledger.Ledger;
import com.github.quiltservertools.ledger.actions.ActionType;
import com.github.quiltservertools.ledger.actionutils.ActionFactory;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.GameProfileCache;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.BlockWriter;
import ua.zentix.base.api.Cause;
import ua.zentix.incoming.Incoming;

/**
 * Neo-Ledger's block log hears what our blasts, collapses and fires do, so {@code /ledger rollback} and Almighty can put it back. The log listens at the
 * game's own calls that change blocks, one by one; ours pass by all of them but an explosion's. One record a block, for a rollback needs each: made here,
 * written by the log's own thread. Its source is what did it ({@code tnt}, a weapon), else whose event it was ({@code strike}); its player who is answerable.
 * Installed from {@code Incoming} only when Neo-Ledger is loaded: no other class names its API.
 */
public final class LedgerLog implements BlockWriter.Log {
    private boolean broken, told;

    private LedgerLog() {}

    public static void install() {
        BlockWriter.log(new LedgerLog());
    }

    @Override
    public void changed(ServerLevel level, BlockPos at, BlockState was, BlockState now, @Nullable CompoundTag held, Cause cause) {
        if (broken) return;
        try {
            Ledger.getApi().logAction(action(level, at, was, now, held, cause));
        } catch (LinkageError e) {
            // another version of it: the world's change goes on, only the log is without it
            broken = true;
            Incoming.LOG.warn("This Neo-Ledger has another API, its log stays without our block changes", e);
        } catch (RuntimeException e) {
            // one block of it; told once, for a fall has thousands
            if (!told) Incoming.LOG.warn("Neo-Ledger did not take {} at {}", was, at.toShortString(), e);
            told = true;
        }
    }

    private static ActionType action(ServerLevel level, BlockPos at, BlockState was, BlockState now, @Nullable CompoundTag held, Cause cause) {
        String source = (cause.by() == null ? cause.origin() : BuiltInRegistries.ENTITY_TYPE.getKey(cause.by())).getPath();
        ActionType a = now.isAir() ? ActionFactory.INSTANCE.blockBreakAction(level, at, was, source, null)
                : was.isAir() ? ActionFactory.INSTANCE.blockPlaceAction(level, at, now, source, null)
                : ActionFactory.INSTANCE.blockChangeAction(level, at, was, now, null, source, null);
        if (held != null) a.setExtraData(held.toString());
        a.setSourceProfile(profile(level, cause));
        return a;
    }

    /** Also of one who is in another world or has left: the server remembers names. */
    private static @Nullable GameProfile profile(ServerLevel level, Cause cause) {
        UUID id = cause.player();
        if (id == null) return null;
        ServerPlayer here = level.getServer().getPlayerList().getPlayer(id);
        if (here != null) return here.getGameProfile();
        GameProfileCache known = level.getServer().getProfileCache();
        return known == null ? null : known.get(id).orElse(null);
    }
}
