package ua.zentix.incoming.nuclear.world;

import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Consequences;
import ua.zentix.base.api.WorldRules;
import ua.zentix.destruction.api.Destruction;
import ua.zentix.fire.Fires;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.api.ClaimQuery;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.NuclearEvents;
import ua.zentix.incoming.nuclear.model.Blowout;
import ua.zentix.incoming.registry.ModDamageTypes;

/**
 * Fires a nuclear strike lights burn by the shared library of fires, like any other. The strike brings two things: which
 * dry fuel the light sets burning ({@link RuinPlanner#kindling}) and what its wave blows out ({@link #wave}). What burns
 * through falls by the library of destruction, and what falls burns on where it lands.
 */
public final class NukeFires implements Consequences {
    private static final ResourceLocation ORIGIN = ResourceLocation.fromNamespaceAndPath(Incoming.MOD_ID, "nuke");
    /** Salt of the roll by place: whether the wave leaves a flame there. */
    private static final int STAYS = 33;

    private NukeFires() {}

    /** Once, at mod construction: fires saved in chunks look for it when they load. */
    public static void register() {
        Consequences.register(ORIGIN, new NukeFires());
    }

    /** What the detonation is answerable for; the same after a restart. */
    static Cause cause(ServerLevel level, Detonation d) {
        NuclearEvents.Impact impact = NuclearEvents.get(level).impact(d.id());
        UUID event = UUID.nameUUIDFromBytes((level.dimension().location() + " " + d.id() + " " + d.seed()).getBytes(StandardCharsets.UTF_8));
        boolean blocks = IncomingConfig.SERVER.nukeBlockDamage.get();
        return new Cause(event, ORIGIN, Optional.ofNullable(impact).flatMap(NuclearEvents.Impact::owner).orElse(null), null,
                new WorldRules(blocks, blocks, true, true, blocks));
    }

    /** Whether the wave leaves a flame at the place burning ({@link Blowout}): the same answer whoever asks, in advance too. */
    static boolean stays(Detonation d, int x, int y, int z) {
        return RuinPlanner.hash(x, y, z, STAYS) < Blowout.keep(d.psi(new Vec3(x + 0.5, y, z + 0.5)));
    }

    /** The wave has gone through a chunk and its ruins are written: it blows out its share of all that burns there. */
    static void wave(ServerLevel level, LevelChunk chunk, Detonation d) {
        Fires.gust(level, chunk, at -> stays(d, at.getX(), at.getY(), at.getZ()));
    }

    /** As {@code NuclearClaims} asks for the detonation itself: no source entity. */
    @Override
    public ClaimQuery question(ServerLevel level, Vec3 at, @Nullable Entity by, Cause cause) {
        return new ClaimQuery(level, null, ModDamageTypes.source(level, ModDamageTypes.NUCLEAR_BLAST, null, null), at, cause);
    }

    @Override
    public void weakened(ServerLevel level, BlockPos at, float left, Cause cause) {
        if (cause.may().falls()) Destruction.weakened(level, at, left, cause);
    }

    @Override
    public void moved(ServerLevel level, BlockPos from, @Nullable BlockPos to, int piece, Cause cause) {
        Fires.moved(level, from, to, piece, cause);
    }
}
