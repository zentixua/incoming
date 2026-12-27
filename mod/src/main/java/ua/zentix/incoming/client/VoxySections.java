package ua.zentix.incoming.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.Incoming;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Sections whose blocks changed before the player's eyes, on their way to Voxy ({@code mixin/voxy/SectionOnceMixin}): each goes once, as it
 * stands a second after its first change, and not in the seconds of a strike ({@link Quiet}). Its far picture is not seen meanwhile: the
 * chunk itself is drawn there.
 */
public final class VoxySections {
    private static final boolean ON = !Boolean.getBoolean("incoming.once.off");
    /** From the first change to the copy, ns. */
    private static final long SETTLE = 1_000_000_000L;
    /** Copies made in a tick at most. */
    private static final int A_TICK = 16;

    private record Waiting(Object world, LevelChunkSection section, @Nullable DataLayer block, @Nullable DataLayer sky, long since) {}

    private static final LinkedHashMap<Long, Waiting> WAITING = new LinkedHashMap<>();
    /** Game thread: the copies asked for now are our own. */
    private static boolean giving;
    private static int asked, given;

    private VoxySections() {}

    /** Any thread: whether the section waits; the same section from another thread (sent by the server) is newer than one that waits. */
    public static boolean waits(Object world, LevelChunkSection section, int x, int y, int z, @Nullable DataLayer block, @Nullable DataLayer sky) {
        if (!ON) return false;
        boolean game = Minecraft.getInstance().isSameThread();
        if (game && giving) return false;
        long key = SectionPos.asLong(x, y, z);
        synchronized (WAITING) {
            if (!game) {
                WAITING.remove(key);
                return false;
            }
            Waiting was = WAITING.get(key);
            WAITING.put(key, new Waiting(world, section, block, sky, was == null ? System.nanoTime() : was.since));
            asked++;
        }
        return true;
    }

    /** Client tick. */
    static void tick() {
        synchronized (WAITING) {
            if (WAITING.isEmpty()) return;
            if (Quiet.now()) return;
            long now = System.nanoTime();
            giving = true;
            try {
                Iterator<Map.Entry<Long, Waiting>> all = WAITING.entrySet().iterator();
                for (int n = 0; n < A_TICK && all.hasNext(); n++) {
                    Map.Entry<Long, Waiting> e = all.next();
                    Waiting w = e.getValue();
                    if (now - w.since < SETTLE) break;
                    all.remove();
                    long at = e.getKey();
                    VoxyIngest.give(w.world, w.section, SectionPos.x(at), SectionPos.y(at), SectionPos.z(at), w.block, w.sky);
                    given++;
                }
            } finally {
                giving = false;
            }
            if (WAITING.isEmpty()) {
                if (asked >= 100) Incoming.LOG.info("Voxy took {} changed sections once instead of {} times", given, asked);
                asked = given = 0;
            }
        }
    }

    static void clear() {
        synchronized (WAITING) {
            WAITING.clear();
            asked = given = 0;
        }
    }
}
