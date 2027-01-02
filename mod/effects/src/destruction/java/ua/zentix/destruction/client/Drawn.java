package ua.zentix.destruction.client;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.SectionPos;
import org.jetbrains.annotations.Nullable;

/**
 * Blocks change at once, their picture later: other threads build a section anew, and until it is on the card the old one is drawn. This tells when a change is to be
 * seen, so that what falls and the hole it leaves are drawn in the same frame, and holds what falls till then. Render thread.
 */
public final class Drawn {
    /** Answers of {@link Sections#asked}: the last change still waits for its build; nothing old is on the screen. */
    public static final int WAITS = -1, NOTHING = -2;

    /** Sections whose picture stays as it is ({@link #later}), and those of them that something else asked to be built anew meanwhile. */
    private static final LongOpenHashSet HELD = new LongOpenHashSet(), OWED = new LongOpenHashSet();

    /** Asked by who is about to have a section built anew: whether that is to wait. It is not lost. */
    public static boolean held(int x, int y, int z) {
        if (HELD.isEmpty()) return false;
        long s = SectionPos.asLong(x, y, z);
        return HELD.contains(s) && (OWED.add(s) || true);
    }

    /** What draws the world's sections ({@link GameSections}, with Sodium its own). */
    public interface Sections {
        /** From now on this section is asked about. */
        default void about(long section) {}

        /** A build asked for and not begun is given up, if it can be: whether there was one. */
        default boolean waits(long section) {
            return false;
        }

        /** The number of the last build taken on, which grows, or {@link #WAITS} or {@link #NOTHING}. {@code looks}: how many frames it has been asked for. */
        int asked(long section, int looks);

        /** The number of the last build begun, whatever has changed since. */
        int begun(long section);

        /** The number of the build that is drawn. */
        int shown(long section);
    }

    /** One change of one section, s: how long what fell out of it stands still, and how it comes to where it should be. */
    final class Hold {
        /** Past this a wait is no help any more: what falls goes, seen twice or not. A wait shorter than {@link #JUMP} needs no way back. */
        static final float MOST = 1, JUMP = .05f;

        final long section;
        private int build = WAITS, looks;
        private boolean drawn;
        private final double began = clock.now();
        private final long frame = clock.frames();
        private double gone;
        /** {@code before}: what waited already when the section was given to be built. */
        private float waited, before;

        Hold(long section) {
            this.section = section;
        }

        boolean stands() {
            return !drawn;
        }

        /** 0: it stands where it stood, 1: it is where the fall has it. As long on the way as it waited. */
        float share() {
            if (!drawn) return 0;
            float all = waited + before, k = all <= JUMP ? 1 : Math.min(1, (float) (clock.time() - gone) / all);
            return k * k * (3 - 2 * k);
        }

        private void goes() {
            drawn = true;
            gone = clock.time();
        }

        private void go() {
            if (drawn) return;
            waited = (float) Math.max(0, clock.time() - began);
            if (clock.over(began, frame, MOST)) {
                goes();
                if (lab != null) lab.drawn(section, WAITS, waited + before);
            }
        }

        private void look(Sections by) {
            int asked = by.asked(section, ++looks);
            if (build < 0 && asked >= 0) build = asked;
            if (asked == NOTHING || build >= 0 && by.shown(section) >= build) goes();
            if (drawn && lab != null) lab.drawn(section, asked == NOTHING ? NOTHING : looks - 1, waited + before);
        }
    }

    /** What let go in one breath goes in one breath, or its halves would pass through each other: it waits for the last of its sections. */
    final class Together {
        /** Null: its sections are not given to be built yet, the picture on the screen is the old one. */
        private Hold @Nullable [] of;
        private float share, waited;
        private final double began = clock.now();
        private final long frame = clock.frames();
        /** Until then: its sections, and the last build of each that had its blocks; those drawn without them already, for something else has changed in them. */
        private final Long2IntOpenHashMap old = new Long2IntOpenHashMap();
        final LongOpenHashSet bare = new LongOpenHashSet();

        boolean begun() {
            return of != null;
        }

        /** Seconds it has been there. */
        float waited() {
            return waited;
        }

        /** It has been there longer than {@code most} s. */
        boolean over(float most) {
            return clock.over(began, frame, most);
        }

        private void look(Sections by) {
            if (of != null || old.isEmpty()) return;
            for (var i = old.long2IntEntrySet().fastIterator(); i.hasNext(); ) {
                var e = i.next();
                if (by.shown(e.getLongKey()) <= e.getIntValue()) continue;
                bare.add(e.getLongKey());
                i.remove();
            }
        }

        float share() {
            return share;
        }

        private void count() {
            if (of == null) return;
            float k = 1;
            for (Hold h : of) k = Math.min(k, h.share());
            share = k;
        }
    }

    /** Sodium's, once its renderer is made ({@code client/sodium}); without that hook a change counts as drawn at once. */
    @Nullable
    public static Sections sodium;

    /** For the lab: a change is drawn so many frames and seconds after its blocks went; {@link #WAITS}: it was not waited for any longer. */
    public interface Told {
        void drawn(long section, int frames, float waited);
    }

    @Nullable
    public static Told lab;

    private final Sections by;
    private final Clock clock;
    /** Changes of this frame, by section: no build of them has begun. */
    private final Long2ObjectOpenHashMap<Hold> fresh = new Long2ObjectOpenHashMap<>();
    private final List<Hold> all = new ArrayList<>();
    private final List<Together> falls = new ArrayList<>();

    Drawn(Sections by, Clock clock) {
        this.by = by;
        this.clock = clock;
    }

    /** The section has just been changed. */
    Hold changed(long section) {
        return fresh.computeIfAbsent(section, k -> {
            Hold h = new Hold(k);
            by.about(k);
            all.add(h);
            return h;
        });
    }

    /** All these sections have just been changed by what leaves them together. */
    Together changed(LongSet sections) {
        Together t = new Together();
        falls.add(t);
        begins(t, sections);
        return t;
    }

    /** They have just been changed, but are not given to be built before {@link #begins}: what leaves them is not ready to be drawn. */
    Together later(LongSet sections) {
        Together t = new Together();
        for (long s : sections) {
            by.about(s);
            t.old.put(s, by.begun(s));
            HELD.add(s);
            if (by.waits(s)) OWED.add(s);
        }
        falls.add(t);
        return t;
    }

    /** Its sections may be built: those that somebody has asked for. */
    LongSet released(Together t) {
        HELD.clear();
        for (Together f : falls) if (f != t && !f.begun()) {
            HELD.addAll(f.old.keySet());
            HELD.addAll(f.bare);
        }
        LongOpenHashSet owed = OWED.clone();
        owed.removeAll(HELD);
        OWED.removeAll(owed);
        return owed;
    }

    /** The sections are marked. */
    void begins(Together t, LongSet sections) {
        t.of = sections.longStream().mapToObj(this::changed).toArray(Hold[]::new);
        for (Hold h : t.of) h.before = Math.max(h.before, t.waited);
        t.old.clear();
        t.bare.clear();
        t.count();
    }

    void clear() {
        HELD.clear();
        OWED.clear();
        falls.clear();
        fresh.clear();
        all.clear();
    }

    boolean busy() {
        return !all.isEmpty() || !falls.isEmpty();
    }

    /** A frame of the clock has begun. */
    void go() {
        for (Hold h : all) h.go();
        all.removeIf(h -> h.drawn && h.share() >= 1);
        for (Together t : falls) {
            if (t.of == null) t.waited = (float) Math.max(0, clock.time() - t.began);
            t.count();
        }
        falls.removeIf(t -> t.share >= 1);
    }

    /** The sections of this frame are drawn. */
    void look() {
        fresh.clear();
        for (Hold h : all) if (!h.drawn) h.look(by);
        for (Together t : falls) {
            t.look(by);
            t.count();
        }
    }
}
