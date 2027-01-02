package ua.zentix.destruction.client;

import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;
import ua.zentix.base.Base;
import ua.zentix.base.api.Running;
import ua.zentix.destruction.client.compat.Balloons;
import ua.zentix.destruction.client.sweep.Sweep;
import ua.zentix.destruction.game.Cracks;
import ua.zentix.destruction.game.FallPackets;
import ua.zentix.scene.Shadows;

/** Entry of the part's client half. */
@Mod(value = Base.ID, dist = Dist.CLIENT)
public final class DestructionClient {
    private static final FallsShown SHOWN = new FallsShown();
    private static final CracksShown CRACKS = new CracksShown();

    public DestructionClient(IEventBus mod) {
        mod.addListener(Sweep::shaders);
        Balloons.register();
        Running.hear(FallPackets.TICK, SHOWN::receive);
        Running.hear(Cracks.NEWS, CRACKS::heard);
        Running.watch(FallPackets.FALL, new Running.Watcher<>() {
            @Override
            public void began(Running.Shown<FallPackets.Whole> event) {
                SHOWN.began(event);
            }

            @Override
            public void ended(Running.Shown<FallPackets.Whole> event) {
                SHOWN.ended(event);
            }
        });
        var bus = NeoForge.EVENT_BUS;
        Shadows.add(SHOWN::shadows);
        bus.addListener((ClientTickEvent.Post e) -> CRACKS.tick());
        // sent again, as by a recording that jumps, a chunk is told anew with all that is cracked in it
        bus.addListener((ChunkEvent.Load e) -> {
            if (e.getLevel() instanceof Level l && l.isClientSide()) CRACKS.gone(l, e.getChunk().getPos().toLong());
        });
        bus.addListener((ChunkEvent.Unload e) -> {
            if (e.getLevel() instanceof Level l && l.isClientSide()) CRACKS.gone(l, e.getChunk().getPos().toLong());
        });
        bus.addListener((RenderFrameEvent.Pre e) -> SHOWN.frame());
        bus.addListener(SHOWN::builds);
        bus.addListener((RenderLevelStageEvent e) -> {
            if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) SHOWN.draw(e.getCamera().getPosition(), e.getFrustum());
        });
    }

    /** For the lab: falls on the screen, faces drawn in the last frame, ns it took. */
    public static FallsShown shown() {
        return SHOWN;
    }
}
