package ua.zentix.fires;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.CleanAir;
import ua.zentix.base.api.Consequences;
import ua.zentix.destruction.api.Destruction;
import ua.zentix.fire.Fires;

/** Every ordinary fire of the world, whoever lit it, burns by the laws of the fires library, and what burns through falls. */
@Mod(WorldFires.ID)
public final class WorldFires {
    public static final String ID = "zentix_fires";
    /** Whose the fires are: saved with them. */
    public static final ResourceLocation ORIGIN = ResourceLocation.fromNamespaceAndPath(ID, "world");

    private static final ModConfigSpec SPEC;
    static final ModConfigSpec.BooleanValue SPREADS;

    static {
        var b = new ModConfigSpec.Builder();
        SPREADS = b.comment("Ordinary fire passes from block to block and house to house. false: only what was lit burns, a careless hearth takes no house.",
                        "Fire of explosions and weapons goes by the rules of their own mods; the game rule doFireTick stops all of it.")
                .define("fire_spreads", true);
        SPEC = b.build();
    }

    public WorldFires(IEventBus bus, ModContainer mod) {
        mod.registerConfig(ModConfig.Type.SERVER, SPEC);
        CleanAir.command();
        Fires.command();
        OrdinaryFire.register(bus, NeoForge.EVENT_BUS);
        bus.addListener((FMLCommonSetupEvent e) -> {
            if (!Hook.took()) LogUtils.getLogger().warn("Another mod has changed the game's fire: ordinary fire burns by its rules, not by those of {}", ID);
        });
        Consequences.register(ORIGIN, new Consequences() {
            @Override
            public boolean spreads(Cause cause) {
                return !SPEC.isLoaded() || SPREADS.get();
            }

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
