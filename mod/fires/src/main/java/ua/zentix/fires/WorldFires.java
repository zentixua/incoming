package ua.zentix.fires;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Consequences;
import ua.zentix.destruction.api.Destruction;
import ua.zentix.fire.Fires;

/** Every ordinary fire of the world, whoever lit it, burns by the laws of the fires library, and what burns through falls. */
@Mod(WorldFires.ID)
public final class WorldFires {
    public static final String ID = "zentix_fires";
    /** Whose the fires are: saved with them. */
    public static final ResourceLocation ORIGIN = ResourceLocation.fromNamespaceAndPath(ID, "world");

    public WorldFires(IEventBus bus) {
        OrdinaryFire.register(bus, NeoForge.EVENT_BUS);
        Consequences.register(ORIGIN, new Consequences() {
            @Override
            public void weakened(ServerLevel level, BlockPos at, float left, Cause cause) {
                Destruction.weakened(level, at, left, cause);
            }

            @Override
            public void moved(ServerLevel level, BlockPos from, @Nullable BlockPos to, int piece, Cause cause) {
                Fires.moved(level, from, to, piece, cause);
            }
        });
    }
}
