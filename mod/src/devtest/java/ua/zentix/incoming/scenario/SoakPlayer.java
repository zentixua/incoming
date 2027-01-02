package ua.zentix.incoming.scenario;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import ua.zentix.incoming.Incoming;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * One player of tools/soak.py: a whole client that draws nothing. It enters the server and comes back whenever it is out; {@code soak.txt} in its
 * folder, when it appears, holds one word: {@code out} (leave and stay out until {@code in}), {@code in}, {@code stop}, or a command after
 * {@code /}. A dead player stands up after two seconds.
 */
final class SoakPlayer {
    private static final String ADDRESS = System.getProperty("incoming.mp.host", "127.0.0.1") + ":" + System.getProperty("incoming.mp.port", "25599");
    private final Path orders = Path.of("soak.txt");
    private int tick, tried = -200, dead;
    private boolean out;

    SoakPlayer() {
        NeoForge.EVENT_BUS.addListener(this::onTick);
    }

    private void onTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        tick++;
        mc.noRender = mc.getOverlay() == null; // the loading screen ends in its own drawing
        if (tick % 5 == 0 && Files.exists(orders)) order(mc);
        if (mc.player == null || mc.level == null) {
            if (!out && mc.getOverlay() == null && mc.screen != null && !(mc.screen instanceof ConnectScreen) && tick - tried > 200) {
                tried = tick;
                Incoming.LOG.info("SOAK connect");
                ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(ADDRESS), new ServerData("soak", ADDRESS, ServerData.Type.OTHER), false, null);
            }
            return;
        }
        dead = mc.player.isDeadOrDying() ? dead + 1 : 0;
        if (dead == 40) mc.player.respawn();
    }

    private void order(Minecraft mc) {
        String line;
        try {
            line = Files.readString(orders).strip();
            Files.delete(orders);
        } catch (IOException e) {
            Incoming.LOG.error("SOAK order", e);
            return;
        }
        Incoming.LOG.info("SOAK {}", line);
        switch (line) {
            case "in" -> out = false;
            case "stop" -> mc.stop();
            case "out" -> {
                out = true;
                if (mc.level != null) {
                    mc.level.disconnect();
                    mc.disconnect(new TitleScreen());
                }
            }
            default -> {
                if (line.startsWith("/") && mc.player != null) mc.player.connection.sendCommand(line.substring(1));
            }
        }
    }
}
