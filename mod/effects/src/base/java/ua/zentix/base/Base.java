package ua.zentix.base;

import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;
import ua.zentix.base.api.Trace;
import ua.zentix.base.api.Hung;
import ua.zentix.base.api.Vents;
import ua.zentix.base.api.WorldClock;
import ua.zentix.base.inside.Cleared;
import ua.zentix.base.inside.Events;
import ua.zentix.base.inside.Facts;
import ua.zentix.base.inside.Grains;
import ua.zentix.base.inside.Hush;
import ua.zentix.base.inside.Lanes;
import ua.zentix.base.inside.Refusals;
import ua.zentix.base.inside.SeaLevels;
import ua.zentix.base.api.Contraptions;
import ua.zentix.base.inside.Spills;
import ua.zentix.base.inside.TickTrace;

/**
 * What every part shares: facts of blocks, the cause of an event, the one writer of blocks, the work of a tick, running events. It breaks, burns
 * and shows nothing by itself. Borders: docs/design/modules.md.
 */
@Mod(Base.ID)
public final class Base {
    /** The library's own id, one for all its parts. A part with an entry of its own adds another {@code @Mod} class with it. */
    public static final String ID = "zentix_effects";

    public static final Logger LOG = LogUtils.getLogger();

    public Base(IEventBus bus) {
        // the first asking wakes the recorder's classes, a tenth of a second: not in the first blast's tick
        Trace.on();
        Facts.register(bus);
        Lanes.register(bus);
        TickTrace.register(bus);
        Events.register(bus);
        Vents.load();
        Refusals.register(bus);
        SeaLevels.register(bus);
        Contraptions.register(bus);
        Hush.register();
        Cleared.AIR.register(bus);
        Grains.register(bus);
        Hung.register(bus);
        Spills.register();
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, WorldClock::onServerTick);
        NeoForge.EVENT_BUS.addListener(WorldClock::onServerTickPre);
        NeoForge.EVENT_BUS.addListener(WorldClock::onCommand);
    }

    /**
     * The running library's version, from its mods.toml: the version of its packets. As with any mod's, a client whose library is not the
     * server's is refused at login by the game's own words, which name both, and never stumbles over a changed packet in play.
     */
    public static String version() {
        return ModList.get().getModContainerById(ID).orElseThrow().getModInfo().getVersion().toString();
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(ID, path);
    }
}
