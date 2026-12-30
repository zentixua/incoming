package ua.zentix.incoming.rig;

import net.minecraft.world.level.saveddata.SavedData;
import ua.zentix.incoming.Incoming;

import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * What the five-minute save holds the server thread for, by part: {@code AUTOSAVE} in the log of a dev server, one line a save. Saved data by class
 * (writing the file is NeoForge's own thread, only making the tag is counted), chunks with their number, the attachments inside them (ours, and NeoForge's
 * holder of them), entities, players. Fed by the {@code Save*} mixins of the rig.
 */
public final class SaveWatch {
    private static boolean on;
    private static int chunks;
    private static final Map<String, Long> parts = new TreeMap<>();

    private SaveWatch() {}

    public static void around(Runnable save) {
        on = true;
        chunks = 0;
        parts.clear();
        long t = System.nanoTime();
        try {
            save.run();
        } finally {
            on = false;
            long all = System.nanoTime() - t;
            StringBuilder out = new StringBuilder();
            parts.forEach((part, ns) -> out.append(String.format(Locale.ROOT, " %s=%.1f", part, ns / 1e6)));
            Incoming.LOG.info("AUTOSAVE {} ms, {} chunks:{}", String.format(Locale.ROOT, "%.1f", all / 1e6), chunks, out);
        }
    }

    /** One part's time, on the server thread inside a save; a part inside another is counted in both. */
    public static void part(String name, long from) {
        if (on) parts.merge(name, System.nanoTime() - from, Long::sum);
    }

    public static void data(SavedData data, long from) {
        String name = data.getClass().getName();
        part("data." + (name.startsWith("ua.zentix") ? "ours." : "") + data.getClass().getSimpleName(), from);
    }

    public static void chunk() {
        if (on) chunks++;
    }
}
