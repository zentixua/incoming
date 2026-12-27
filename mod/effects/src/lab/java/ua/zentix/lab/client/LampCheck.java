package ua.zentix.lab.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacket;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import ua.zentix.base.Base;
import ua.zentix.scene.Scene;

/**
 * Light of a lamp beside a chunk border: the same after the server has sent the light of either chunk again, and none left once the lamp is out.
 * {@code LAB_DAY=18000 tools/parts_shots.sh lamps 6}: "LAB lamps: PASS" in the log.
 */
@Mod(value = Base.ID, dist = Dist.CLIENT)
public final class LampCheck {
    private static final BlockPos LAMP = new BlockPos(14, -60, 3), HERE = LAMP.west(3), BESIDE = LAMP.east(4);
    private int ticks;
    private String before = "";
    private boolean failed;

    public LampCheck() {
        if (!"lamps".equals(System.getProperty("zentix.lab.scene"))) return;
        Scene.lamps(to -> {
            if (ticks > 0 && ticks < 160) to.at(LAMP.getX() + .5, LAMP.getY() + .5, LAMP.getZ() + .5, .8, 2, .8, .2);
        });
        NeoForge.EVENT_BUS.addListener(this::tick);
    }

    private void tick(ClientTickEvent.Post e) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || !mc.levelRenderer.hasRenderedAllSections() && ticks == 0) return;
        ticks++;
        String now = mc.level.getBrightness(LightLayer.BLOCK, HERE) + " " + mc.level.getBrightness(LightLayer.BLOCK, BESIDE);
        switch (ticks) {
            case 20 -> expect("lit", (before = now).equals("8 7"), now);
            case 21, 61 -> resend(mc, LAMP);
            case 41, 62 -> resend(mc, BESIDE);
            case 40, 60, 80 -> expect("light sent again", now.equals(before), now);
            // out right after the lamp's own chunk came anew
            case 158 -> resend(mc, LAMP);
            case 180 -> {
                expect("out", now.equals("0 0"), now);
                System.out.println("LAB lamps: " + (failed ? "FAIL" : "PASS"));
            }
            default -> {}
        }
    }

    private void expect(String what, boolean good, String now) {
        System.out.println("LAB lamps, " + what + ": " + now + (good ? "" : " WRONG"));
        failed |= !good;
    }

    private static void resend(Minecraft mc, BlockPos at) {
        var server = mc.getSingleplayerServer();
        server.execute(() -> server.getPlayerList().getPlayers().getFirst().connection.send(
                new ClientboundLightUpdatePacket(new ChunkPos(at), server.overworld().getLightEngine(), null, null)));
    }
}
