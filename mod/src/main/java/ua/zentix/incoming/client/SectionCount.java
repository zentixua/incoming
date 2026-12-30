package ua.zentix.incoming.client;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.StringJoiner;
import java.util.function.LongSupplier;

/**
 * How many land sections went to the renderer's builders in the first second after a burst, and for what: each is work for all cores in the very frames of the flash. The two
 * renderers in use tell it of every mark and every build; who marks says why ({@link #by}). Render thread.
 */
public final class SectionCount {
    /** Why a section is drawn anew. Several may be true of one. */
    public enum Why {
        /** Its burnt blocks, or those beside it. */
        BURNT,
        /** The scorched colours of the ground. */
        COLOURS,
        /** Charred faces. */
        MARKS,
        /** What pieces took is gone. */
        FALL,
        /** The ruins. */
        RUINS,
        /** Anything else the game asks for: light, single blocks, chunks sent again. */
        GAME
    }

    /** Counted so long after the burst, ticks of the world. */
    static final int FOR = 20;
    private static final Why[] ALL = Why.values();

    @Nullable
    private static Why by = Why.GAME;
    private static long from = Long.MIN_VALUE;
    /** The world's tick. */
    static LongSupplier now = () -> {
        ClientLevel level = Minecraft.getInstance().level;
        return level == null ? Long.MAX_VALUE : level.getGameTime();
    };
    /** Why the sections marked and not built yet are to be. */
    private static final Long2IntOpenHashMap MARKED = new Long2IntOpenHashMap();
    private static final LongOpenHashSet BUILT = new LongOpenHashSet();
    private static final int[] WHY = new int[ALL.length], ALONE = new int[ALL.length];
    private static int built, twice, fresh, ahead, ready;

    private SectionCount() {}

    /** What {@code marks} asks to be drawn is for this reason; null: it was told already ({@link #why}). */
    static void by(@Nullable Why why, Runnable marks) {
        Why was = by;
        by = why;
        try {
            marks.run();
        } finally {
            by = was;
        }
    }

    /** @param tick of the world at the burst */
    static void burst(long tick) {
        from = tick;
        built = twice = fresh = ahead = ready = 0;
        java.util.Arrays.fill(WHY, 0);
        java.util.Arrays.fill(ALONE, 0);
        BUILT.clear();
        MARKED.clear();
    }

    private static boolean counts() {
        return from != Long.MIN_VALUE && now.getAsLong() - from < FOR;
    }

    /** The renderer was asked to draw a section anew. */
    public static void marked(long section) {
        if (by != null) why(section, by);
    }

    /** The section will be marked for this reason. */
    static void why(long section, Why why) {
        if (counts()) MARKED.mergeInt(section, 1 << why.ordinal(), (a, b) -> a | b);
    }

    /** A section goes to the builders; {@code first}: it was never drawn. */
    public static void built(long section, boolean first) {
        if (!counts()) return;
        built++;
        int why = MARKED.remove(section);
        if (first) fresh++;
        else {
            for (Why w : ALL) if ((why & 1 << w.ordinal()) != 0) WHY[w.ordinal()]++;
            if (Integer.bitCount(why) == 1) ALONE[Integer.numberOfTrailingZeros(why)]++;
        }
        if (!BUILT.add(section)) twice++;
    }

    /** A picture for later goes to the builders. */
    public static void ahead() {
        if (counts()) ahead++;
    }

    /** One made ahead is shown: nothing is built. */
    public static void ready(long section) {
        if (!counts()) return;
        ready++;
        MARKED.remove(section);
    }


    public static String describe() {
        StringJoiner why = new StringJoiner(", ");
        for (Why w : ALL) if (WHY[w.ordinal()] > 0) why.add(w.name().toLowerCase(Locale.ROOT) + " " + WHY[w.ordinal()] + " (alone " + ALONE[w.ordinal()] + ")");
        return "sections built in the first second " + built + " (" + why + (why.length() > 0 ? "; " : "") + "new to the client " + fresh + ", twice " + twice + "), for later " + ahead + ", ready ahead " + ready;
    }
}
