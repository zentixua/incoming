package ua.zentix.incoming.scenario;

import net.minecraft.client.Minecraft;
import ua.zentix.incoming.Incoming;

/** Diagnostics of a run as {@code key=value} steps: the client scenario's {@code diag:} steps and the dev client's {@code diag} line (DevHands). */
final class DiagSteps {
    private DiagSteps() {}

    private static int logEvery, logTick;
    private static boolean logHooked;

    /** Applies one {@code key=value} diagnostic; throws IllegalArgumentException on an unknown key. */
    static void apply(String arg) {
        String[] kv = arg.split("=", 2);
        String v = kv.length > 1 ? kv[1].strip() : "";
        switch (kv[0].strip()) {
            case "ground" -> {
                String base = Minecraft.getInstance().gameDirectory.toPath().resolve("screenshots").resolve(v).toString();
                int i = 0;
                for (var a : ua.zentix.incoming.client.nuclear.ClientNuclear.detonations()) {
                    try {
                        a.writeGroundDiag(base + "_" + i++);
                    } catch (java.io.IOException e) {
                        Incoming.LOG.warn("SCENARIO diag ground: not written", e);
                    }
                }
            }
            // condensation rings of nuclear bursts drawn (1) or not (0): a pair for their cost
            case "rings" -> ua.zentix.incoming.client.nuclear.NukeRings.enabled = v.equals("1");
            // presses one key mapping by its name (e.g. iris.keybind.toggleShaders: the shader pack off/on mid-run), as one click
            case "key" -> {
                net.minecraft.client.KeyMapping hit = null;
                for (net.minecraft.client.KeyMapping k : Minecraft.getInstance().options.keyMappings) if (k.getName().equals(v)) hit = k;
                if (hit == null) throw new IllegalArgumentException("diag: no key mapping " + v);
                try {
                    java.lang.reflect.Field clicks = net.minecraft.client.KeyMapping.class.getDeclaredField("clickCount");
                    clicks.setAccessible(true);
                    clicks.setInt(hit, clicks.getInt(hit) + 1);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalArgumentException("diag: key " + v, e);
                }
            }
            // a Flashback recording started or finished as the player does from its menu (start|stop)
            case "flashback" -> {
                try {
                    Class.forName("com.moulberry.flashback.Flashback")
                            .getMethod(v.equals("start") ? "startRecordingReplay" : "finishRecordingReplay").invoke(null);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalArgumentException("diag: flashback " + v, e);
                }
            }
            // every N client ticks (0: stop) the layer's times and the nuclear light's, without a screenshot
            case "log" -> {
                logEvery = Integer.parseInt(v);
                if (!logHooked) {
                    logHooked = true;
                    net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post e) -> {
                        if (logEvery > 0 && ++logTick % logEvery == 0)
                            Incoming.LOG.info("SCENARIO layer {}; {}; nuclear camera: {}", ua.zentix.incoming.client.fx.layer.FxLayer.describeTiming(), ua.zentix.incoming.client.fx.layer.NukePass.describe(),
                                    ua.zentix.incoming.client.nuclear.NukeLight.describe());
                    });
                }
            }
            // far smoke in the colour of the shader pack's own air (1), as thick as that air too (2), a part as thick (3), or of the game's fog (0)
            case "packair" -> { ua.zentix.scene.light.PackAir.on = !v.equals("0"); ua.zentix.scene.light.PackAir.thick = v.equals("2") || v.equals("3"); ua.zentix.scene.light.PackAir.part = v.equals("3") ? ua.zentix.scene.light.PackAir.HALFWAY : 1; }
            // every projectile as drawn, a line for each tick (1), until 0
            case "flown" -> FlownTrace.set(v.equals("1"));
            // the server's packets come unevenly, by up to so many ticks (0: as they are)
            case "line" -> UnevenLine.set(Double.parseDouble(v));
            // the F3 debug screen on (1) or off (0), as the player's view with F3 open
            case "f3" -> {
                var overlay = Minecraft.getInstance().getDebugOverlay();
                if (overlay.showDebugScreen() != v.equals("1")) overlay.toggleOverlay();
            }
            default -> throw new IllegalArgumentException("diag: " + arg);
        }
        Incoming.LOG.info("SCENARIO diag {}", arg);
    }
}
