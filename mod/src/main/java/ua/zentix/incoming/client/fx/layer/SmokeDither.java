package ua.zentix.incoming.client.fx.layer;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Prototype (strike-smoke alternative F, "dither"): baked smoke puffs drawn as opaque pixels kept or discarded against a
 * stable threshold pattern (stochastic, "screen-door" transparency) instead of alpha blending. Modes:
 * <ul>
 * <li>{@code off}: the ordinary blended puffs;</li>
 * <li>{@code pixel}: cells of {@code cell} metres on the puff's own plane, counted from its middle (a cell keeps its
 * threshold while the puff grows), each cell one colour and kept whole or not: a pixel-art puff at block scale;</li>
 * <li>{@code world}: thresholds from a world-fixed 3D grid of {@code cell} metres, colour unchanged;</li>
 * <li>{@code fine}: a per-screen-pixel interleaved gradient noise threshold, rotated by a puff-anchored random offset
 * (overlapping puffs stay uncorrelated);</li>
 * <li>{@code chunky}: as pixel, but a cell doubles in size with distance so it stays at least {@code to} pixels (levels
 * crossfade by coarse cell); a puff fewer than {@code from} cells in radius stays blended;</li>
 * <li>{@code grid}: as chunky, and the cell also halves near the eye: about {@code to}–2·{@code to} pixels everywhere.</li>
 * <li>{@code cutout}: one threshold per puff ({@code cell} is its middle, {@code from} its spread across puffs): each puff a
 * solid blob with a hard outline, as binary-alpha sprites draw.</li>
 * </ul>
 * Cells smaller than {@code from} screen pixels go back to blending by {@code to} pixels (a cell under ~2 pixels only
 * shimmers). Read from the system property {@code incoming.smoke.dither} ("mode[,cell[,from,to]]") and, once a second,
 * from the file named by {@code incoming.smoke.dither.file} (same syntax; or the environment variables
 * {@code INCOMING_SMOKE_DITHER}, {@code INCOMING_SMOKE_DITHER_FILE}), so a running client switches modes.
 * While a mode is on, puffs draw at full resolution ({@link HalfPass} off): the half target's bilinear upsampling
 * would blur the cells.
 */
public final class SmokeDither {
    private SmokeDither() {}

    /** Prototype branch default (the laptop film needs no flags): grid of 1 m cells, dithered from 3 px, whole from 4 px. */
    static final String DEFAULT = "grid,1,3,4";

    private static float mode, cell = 1f, from = 1.5f, to = 3f;
    private static String last = "";
    private static long readAt;

    static {
        parse(System.getProperty("incoming.smoke.dither", System.getenv().getOrDefault("INCOMING_SMOKE_DITHER", DEFAULT)));
    }

    /** True while a dither mode is on. */
    public static boolean on() {
        poll();
        return mode > 0f;
    }

    /** Uniform FxDither: mode (0 off, 1 pixel, 2 world, 3 fine, 4 chunky, 5 grid), cell metres, fade from and to (cell pixels). */
    static float[] uniform() {
        poll();
        return new float[]{mode, cell, from, to};
    }

    private static void poll() {
        String file = System.getProperty("incoming.smoke.dither.file", System.getenv("INCOMING_SMOKE_DITHER_FILE"));
        if (file == null) return;
        long now = System.nanoTime();
        if (now - readAt < 1_000_000_000L && readAt != 0) return;
        readAt = now;
        try {
            Path p = Path.of(file);
            if (Files.exists(p)) parse(Files.readString(p).strip());
        } catch (Exception ignored) {
            // prototype switch: an unreadable file keeps the mode
        }
    }

    private static void parse(String s) {
        if (s.equals(last)) return;
        last = s;
        String[] p = s.toLowerCase(Locale.ROOT).split(",");
        mode = switch (p[0].strip()) {
            case "pixel" -> 1f;
            case "world" -> 2f;
            case "fine" -> 3f;
            case "chunky" -> 4f;
            case "grid" -> 5f;
            case "cutout" -> 6f;
            case "debug" -> 9f;
            default -> 0f;
        };
        cell = p.length > 1 ? Float.parseFloat(p[1].strip()) : 1f;
        from = p.length > 2 ? Float.parseFloat(p[2].strip()) : 1.5f;
        to = p.length > 3 ? Float.parseFloat(p[3].strip()) : 3f;
        ua.zentix.incoming.Incoming.LOG.info("Smoke dither: {} (mode {}, cell {} m, fade {}–{} px)", s, mode, cell, from, to);
    }
}
