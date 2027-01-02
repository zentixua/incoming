package ua.zentix.incoming.scenario;

import net.minecraft.client.Minecraft;
import ua.zentix.incoming.Incoming;

/**
 * Switches of a run as {@code key=value} steps: the client scenario's {@code dw:} steps and the dev client's {@code dw} line
 * (DevHands) take the same ones.
 */
final class DustWallSteps {
    private DustWallSteps() {}

    private static int logEvery, logTick;
    private static boolean logHooked;

    /** Applies one {@code key=value} diagnostic; throws IllegalArgumentException on an unknown key. */
    static void apply(String arg) {
        String[] kv = arg.split("=", 2);
        String v = kv.length > 1 ? kv[1].strip() : "";
        switch (kv[0].strip()) {
            case "heroprobe" -> ua.zentix.incoming.client.far.FarBlasts.scenarioHeroProbe(Integer.parseInt(v));
            case "volume" -> ua.zentix.incoming.client.fx.smoke.SmokeFrame.scenarioVolume = Integer.parseInt(v);
            // presses one key mapping by its name (e.g. iris.keybind.toggleShaders: the shader pack off/on mid-run), as one click
            case "key" -> {
                net.minecraft.client.KeyMapping hit = null;
                for (net.minecraft.client.KeyMapping k : Minecraft.getInstance().options.keyMappings) if (k.getName().equals(v)) hit = k;
                if (hit == null) throw new IllegalArgumentException("dw: no key mapping " + v);
                try {
                    java.lang.reflect.Field clicks = net.minecraft.client.KeyMapping.class.getDeclaredField("clickCount");
                    clicks.setAccessible(true);
                    clicks.setInt(hit, clicks.getInt(hit) + 1);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalArgumentException("dw: key " + v, e);
                }
            }
            // a Flashback recording started or finished as the player does from its menu (start|stop)
            case "flashback" -> {
                try {
                    Class.forName("com.moulberry.flashback.Flashback")
                            .getMethod(v.equals("start") ? "startRecordingReplay" : "finishRecordingReplay").invoke(null);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalArgumentException("dw: flashback " + v, e);
                }
            }
            // every N client ticks (0: stop) the pall's state and GPU time by part (PallPass.describe), without a screenshot
            case "log" -> {
                logEvery = Integer.parseInt(v);
                if (!logHooked) {
                    logHooked = true;
                    net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post e) -> {
                        if (logEvery > 0 && ++logTick % logEvery == 0)
                            Incoming.LOG.info("SCENARIO pall-parts {}", ua.zentix.incoming.client.fx.layer.PallPass.describe());
                    });
                }
            }
            // the F3 debug screen on (1) or off (0), as the player's view with F3 open
            case "f3" -> {
                var overlay = Minecraft.getInstance().getDebugOverlay();
                if (overlay.showDebugScreen() != v.equals("1")) overlay.toggleOverlay();
            }
            default -> throw new IllegalArgumentException("dw: " + arg);
        }
        Incoming.LOG.info("SCENARIO dw {}", arg);
    }
}
