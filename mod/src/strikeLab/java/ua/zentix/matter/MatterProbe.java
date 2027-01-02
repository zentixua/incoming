package ua.zentix.matter;

import ua.zentix.incoming.client.matter.MatterGame;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import ua.zentix.incoming.Incoming;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * What the engine holds in boxes of the world, once a second of its time: {@code INCOMING_MATTER_PROBE="room=11,66,-5,20.9,70,1.9;…"}
 * (low x, y, z, high x, y, z). Reads every volume back: for checks.
 */
@Mod(value = "zentix_matter", dist = Dist.CLIENT)
public final class MatterProbe {
    private static final Map<String, double[]> BOXES = new LinkedHashMap<>();
    private static double last = -1;
    private static MatterEngine of;

    static {
        String s = System.getenv("INCOMING_MATTER_PROBE");
        if (s != null) for (String box : s.split(";")) {
            String[] p = box.split("=");
            BOXES.put(p[0], Arrays.stream(p[1].split(",")).mapToDouble(Double::parseDouble).toArray());
        }
    }

    public MatterProbe() {
        if (!BOXES.isEmpty()) NeoForge.EVENT_BUS.addListener(MatterProbe::frame);
    }

    private static void frame(RenderFrameEvent.Post e) {
        MatterEngine m = MatterGame.MATTER.engine;
        if (m == null || m.bricksInUse() == 0) return;
        if (m != of || m.time() < last) last = -1;
        of = m;
        if (Math.floor(m.time() + 1e-3) <= last) return;
        last = Math.floor(m.time() + 1e-3);
        tell("all", LabReads.held(m));
        BOXES.forEach((name, b) -> tell(name, LabReads.held(m, new double[]{b[0] - MatterGame.MATTER.originX, b[1], b[2] - MatterGame.MATTER.originZ, b[3] - MatterGame.MATTER.originX, b[4], b[5] - MatterGame.MATTER.originZ})));
    }

    private static void tell(String name, double[] h) {
        Incoming.LOG.info(String.format(Locale.ROOT, "[probe] t=%.0f %s soot=%.3g fine=%.3g coarse=%.3g mist=%.3g heat=%.3g extinction=%.3g/m over %.0f m3, cells to level %.0f",
                last, name, h[0], h[1], h[2], h[4], h[3], (h[0] + h[1] + h[2] + h[4]) / Math.max(h[9], 1), h[9], h[8]));
    }
}
