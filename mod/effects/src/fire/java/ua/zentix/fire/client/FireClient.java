package ua.zentix.fire.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;
import ua.zentix.base.Base;
import ua.zentix.fire.inside.Seen;
import ua.zentix.scene.Scene;

/** Shows what {@link Seen} knows: char on the blocks, flames, their light, smoke and sound. */
@Mod(value = Base.ID, dist = Dist.CLIENT)
public final class FireClient {
    public FireClient(IEventBus bus) {
        Charred.register(bus);
        Seen.listen(at -> {
            BlockPos p = BlockPos.of(at);
            var state = Minecraft.getInstance().level.getBlockState(p);
            Minecraft.getInstance().levelRenderer.setBlockDirty(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), state);
        });
        Hearths hearths = new Hearths();
        Seen.quenched(hearths::quenched);
        Flames flames = new Flames();
        Flow.begin();
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> {
            hearths.tick();
            flames.tick();
        });
        NeoForge.EVENT_BUS.addListener((LevelEvent.Unload e) -> {
            if (e.getLevel().isClientSide()) flames.clear();
        });
        Scene.lamps(hearths::lamps, hearths::shine);
        Scene.paint(flames::draw);
        Scene.cleared(Ember::clear);
    }
}
