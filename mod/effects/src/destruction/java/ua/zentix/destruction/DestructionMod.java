package ua.zentix.destruction;

import com.mojang.logging.LogUtils;
import net.minecraft.server.level.ServerLevel;
import ua.zentix.destruction.game.Aloft;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.datamaps.DataMapsUpdatedEvent;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import ua.zentix.base.api.Became;
import ua.zentix.base.Base;
import ua.zentix.base.api.Became;
import ua.zentix.base.api.WorkBudget;
import ua.zentix.destruction.game.Cracks;
import ua.zentix.destruction.game.FallPackets;
import ua.zentix.destruction.game.Falls;
import ua.zentix.destruction.game.Materials;
import ua.zentix.destruction.game.Panes;
import ua.zentix.destruction.law.Split;
import ua.zentix.destruction.law.Store;
import ua.zentix.destruction.run.Physics;
import ua.zentix.destruction.run.Warm;

/** Entry of the part; what others use is in {@code api}. */
@Mod(Base.ID)
public final class DestructionMod {
    public static final Logger LOG = LogUtils.getLogger();
    /** Of the running server: made when it starts, gone when it has stopped. */
    private static @Nullable Falls falls;
    private static @Nullable Panes panes;
    private static @Nullable Cracks cracks;

    public DestructionMod(IEventBus mod) {
        FallPackets.load();
        Cracks.register(mod);
        Aloft.register(mod);
        WorkBudget.lane(Base.id("falls"), 0, .4, server -> falls != null && falls.write());
        WorkBudget.lane(Base.id("glass"), 100, .2, server -> panes != null && panes.unit());
        var bus = NeoForge.EVENT_BUS;
        bus.addListener((ServerAboutToStartEvent e) -> {
            var helpers = WorkBudget.helpers();
            Split.with(helpers.threads(), helpers.help(), helpers.room());
            var folder = FMLPaths.GAMEDIR.get().resolve("zentix_effects");
            if (Physics.load(folder)) LOG.info("Destruction: falling pieces move by Jolt Physics, its native library is in {}", folder);
            else LOG.warn("Destruction: the physics library does not run here, falls go without motion", Physics.why());
            Warm.up(error -> LOG.warn("Destruction: the made-up fall at the start met an error", error));
            falls = new Falls();
            panes = new Panes();
            cracks = new Cracks();
        });
        bus.addListener(EventPriority.HIGH, (ServerTickEvent.Post e) -> {
            falls().tick(e.getServer());
            cracks.tick();
        });
        Became.listen(Cracks::became);
        // one put in the place of the same is a new one
        bus.addListener((BlockEvent.EntityPlaceEvent e) -> {
            if (!(e.getLevel() instanceof ServerLevel l)) return;
            if (e instanceof BlockEvent.EntityMultiPlaceEvent m) m.getReplacedBlockSnapshots().forEach(b -> Cracks.forget(l, b.getPos()));
            else Cracks.forget(l, e.getPos());
        });
        bus.addListener(Cracks::sent);
        bus.addListener((ChunkEvent.Load e) -> {
            if (falls != null && e.getLevel() instanceof ServerLevel l && e.getChunk() instanceof LevelChunk c) falls.read(l, c);
        });
        // last: what other mods made of them
        bus.addListener(EventPriority.LOWEST, (BlockDropsEvent e) -> {
            if (falls != null) falls.drops(e);
        });
        bus.addListener(EventPriority.LOWEST, (EntityJoinLevelEvent e) -> {
            if (falls != null && !e.getLevel().isClientSide) falls.joins(e);
        });
        // last: a mod or a blast that ends now may still take blocks
        Became.listen((level, at, was, is) -> {
            if (was.getBlock() != is.getBlock()) falls().became(level, at);
        });
        bus.addListener(EventPriority.LOWEST, (ServerStoppingEvent e) -> falls().finish(null));
        bus.addListener((ServerStoppedEvent e) -> {
            falls = null;
            // the last falls ended after the last tick
            Store.KEPT.clear();
            panes = null;
            cracks = null;
        });
        bus.addListener((LevelEvent.Unload e) -> {
            if (panes != null && e.getLevel() instanceof ServerLevel level) panes.forget(level);
            if (falls != null && e.getLevel() instanceof ServerLevel level) falls.forget(level);
        });
        bus.addListener((TagsUpdatedEvent e) -> Materials.forget());
        bus.addListener((DataMapsUpdatedEvent e) -> Materials.forget());
    }

    public static Panes panes() {
        if (panes == null) throw new IllegalStateException("no server runs");
        return panes;
    }

    /** Null: no server runs. */
    public static @Nullable Cracks cracks() {
        return cracks;
    }

    /** Server thread. */
    public static Falls falls() {
        if (falls == null) throw new IllegalStateException("no server runs");
        return falls;
    }
}
