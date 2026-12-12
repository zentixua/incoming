package ua.zentix.stand;

import java.lang.reflect.Field;
import java.util.Map;

/**
 * Bench splits from the client environment: {@code INCOMING_DIAG_NEAR} (above 0: every conventional volume in the per-pixel
 * ray, the all-ray reference), {@code INCOMING_DIAG_RAYS} (pall ray terms left out, 65536: no carve), {@code
 * INCOMING_DIAG_RUNG} (−2: the pall rung follows the GPU budget as in play). Set on Incoming's {@code DustWallDiag} by
 * reflection, so the shipped mod reads no environment; a jar without the class or field ignores the switch.
 */
final class DiagSwitches {
    private static final String CLASS = "ua.zentix.incoming.client.fx.layer.DustWallDiag";
    private static final Map<String, String> FIELDS = Map.of("INCOMING_DIAG_NEAR", "heroNear", "INCOMING_DIAG_RAYS", "rays",
            "INCOMING_DIAG_RUNG", "rung");

    private DiagSwitches() {}

    static void apply() {
        for (var e : FIELDS.entrySet()) {
            String v = System.getenv(e.getKey());
            if (v == null) continue;
            try {
                int value = Integer.parseInt(v.strip());
                Field f = Class.forName(CLASS, true, DiagSwitches.class.getClassLoader()).getField(e.getValue());
                f.setInt(null, value);
                Stand.LOG.info("STAND: {}={} set {}", e.getKey(), value, e.getValue());
            } catch (ReflectiveOperationException | RuntimeException ex) {
                Stand.LOG.warn("STAND: {}={} not applied ({})", e.getKey(), v, ex.toString());
            }
        }
    }
}
