package ua.zentix.incoming.warhead;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Consequences;
import ua.zentix.base.api.Heat;
import ua.zentix.base.api.WorldRules;
import ua.zentix.destruction.api.Destruction;
import ua.zentix.fire.Fires;
import ua.zentix.incoming.api.ClaimQuery;
import ua.zentix.incoming.registry.ModDamageTypes;
import ua.zentix.incoming.strike.StrikeRules;

/** How the explosions, destruction and fires of a strike act on each other: a blast lights, what burns through falls, what falls burns on where it lands. */
public final class StrikeWiring implements Consequences {
    private StrikeWiring() {}

    /** Once, at mod construction: fires saved in chunks look for it when they load. */
    public static void register() {
        Consequences.register(Warheads.ORIGIN, new StrikeWiring());
    }

    /** What a strike does under {@code rules}, by {@code what}, for {@code owner}: everything that follows carries it. */
    public static Cause cause(StrikeRules rules, @Nullable UUID owner, @Nullable EntityType<?> what) {
        return new Cause(UUID.randomUUID(), Warheads.ORIGIN, owner, what,
                new WorldRules(rules.blockDamage(), rules.shatterGlass(), rules.fire(), rules.debrisStay(), rules.collapse()));
    }

    /** As {@code BlastArea} asks for the strike itself: its projectile, never its owner. */
    @Override
    public ClaimQuery question(ServerLevel level, Vec3 at, @Nullable Entity by, Cause cause) {
        return new ClaimQuery(level, by, ModDamageTypes.source(level, ModDamageTypes.STRIKE, by, null), at, cause);
    }

    @Override
    public void heat(ServerLevel level, Heat heat, Cause cause) {
        // a world where fire stands still gets none
        Fires.heat(level, heat, cause);
    }

    @Override
    public void weakened(ServerLevel level, BlockPos at, float left, Cause cause) {
        Destruction.weakened(level, at, left, cause);
    }

    @Override
    public void moved(ServerLevel level, BlockPos from, @Nullable BlockPos to, int piece, Cause cause) {
        Fires.moved(level, from, to, piece, cause);
    }
}
