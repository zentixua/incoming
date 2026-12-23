package ua.zentix.together.fire;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import org.jetbrains.annotations.Nullable;

/** How burnt each block looks, in few steps so that a section is built anew seldom. In the probe both sides of one game share it; packets are the library's work. */
public final class Marks {
    /** {@code charred} 0..4, {@code soot} 0..3, {@code ember} 0..2, {@code flame} 0..3, {@code open}: sides that see air (bits by {@code Direction}). */
    public record Mark(int charred, int soot, int ember, int flame, int open) {
        static @Nullable Mark of(double charred, double soot, double ember, double flame, int open) {
            int c = (int) Math.round(charred * 4), s = (int) Math.round(soot * 3), e = ember > .75 ? 2 : ember > .3 ? 1 : 0, f = flame <= 0 ? 0 : flame < .45 ? 1 : flame < .8 ? 2 : 3;
            return c + s + e + f == 0 ? null : new Mark(c, s, e, f, f == 0 ? 0 : open);
        }
        float dark() { return Marks.dark(charred / 4., soot / 3.); }
    }
    static float dark(double charred, double soot) { return (float) ((1 - .80 * charred) * (1 - .55 * soot)); }

    private static final Map<Long, Mark> ALL = new ConcurrentHashMap<>(); private static final Set<Long> CHANGED = ConcurrentHashMap.newKeySet();
    static void put(BlockPos p, @Nullable Mark m) { Mark was = m == null ? ALL.remove(p.asLong()) : ALL.put(p.asLong(), m); if (!Objects.equals(was, m)) CHANGED.add(SectionPos.asLong(p)); }
    static @Nullable Mark at(BlockPos p) { return ALL.isEmpty() ? null : ALL.get(p.asLong()); }
    static void burning(Flames.Burning to) { ALL.forEach((k, m) -> { if (m.flame > 0) to.face(BlockPos.of(k), m.open, m.flame / 3.); }); }
    /** Sections to build anew since the last call. */
    public static List<Long> changed() { var l = List.copyOf(CHANGED); l.forEach(CHANGED::remove); return l; }
}
