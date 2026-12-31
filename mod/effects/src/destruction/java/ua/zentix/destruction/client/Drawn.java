package ua.zentix.destruction.client;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.List;
import org.jetbrains.annotations.Nullable;

/**
 * Blocks change at once, their picture later: other threads build a section anew, and until it is on the card the old one is drawn. This tells when a change is to be
 * seen, so that what falls and the hole it leaves are drawn in the same frame, and holds what falls till then. Render thread.
 */
public final class Drawn {
    /** Answers of {@link Sections#asked}: the last change still waits for its build; nothing old is on the screen. */
    public static final int WAITS = -1, NOTHING = -2;

    /** What draws the world's sections ({@link GameSections}, with Sodium its own). */
    public interface Sections {
        /** From now on this section is asked about. */
        default void about(long section) {}

        /** The number of the last build taken on, which grows, or {@link #WAITS} or {@link #NOTHING}. {@code looks}: how many frames it has been asked for. */
        int asked(long section, int looks);

        /** The number of the build that is drawn. */
        int shown(long section);
    }

    /** One change of one section, s: how long what fell out of it stands still, and how it comes to where it should be. */
    static final class Hold {
        /** Past this a wait is no help any more: what falls goes, seen twice or not. A wait shorter than {@link #JUMP} needs no way back. */
        static final float MOST = 1, JUMP = .05f;

        final long section;
        private int build = WAITS, looks;
        private boolean drawn;
        private float waited, since;

        Hold(long section) {
            this.section = section;
        }

        boolean stands() {
            return !drawn;
        }

        /** 0: it stands where it stood, 1: it is where the fall has it. As long on the way as it waited. */
        float share() {
            if (!drawn) return 0;
            float k = waited <= JUMP ? 1 : Math.min(1, since / waited);
            return k * k * (3 - 2 * k);
        }

        private void go(float dt) {
            if (drawn) since += dt;
            else if ((waited += dt) > MOST) {
                drawn = true;
                if (lab != null) lab.drawn(section, WAITS, waited);
            }
        }

        private void look(Sections by) {
            int asked = by.asked(section, ++looks);
            if (build < 0 && asked >= 0) build = asked;
            drawn = asked == NOTHING || build >= 0 && by.shown(section) >= build;
            if (drawn && lab != null) lab.drawn(section, asked == NOTHING ? NOTHING : looks - 1, waited);
        }
    }

    /** What let go in one breath goes in one breath, or its halves would pass through each other: it waits for the last of its sections. */
    static final class Together {
        private final Hold[] of;
        private float share;

        private Together(Hold[] of) {
            this.of = of;
        }

        float share() {
            return share;
        }

        private void count() {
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
    /** Changes of this frame, by section: no build of them has begun. */
    private final Long2ObjectOpenHashMap<Hold> fresh = new Long2ObjectOpenHashMap<>();
    private final List<Hold> all = new ArrayList<>();
    private final List<Together> falls = new ArrayList<>();

    Drawn(Sections by) {
        this.by = by;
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
        Together t = new Together(sections.longStream().mapToObj(this::changed).toArray(Hold[]::new));
        t.count();
        falls.add(t);
        return t;
    }

    void clear() {
        falls.clear();
        fresh.clear();
        all.clear();
    }

    boolean busy() {
        return !all.isEmpty();
    }

    void go(float dt) {
        for (Hold h : all) h.go(dt);
        all.removeIf(h -> h.drawn && h.share() >= 1);
        falls.forEach(Together::count);
        falls.removeIf(t -> t.share >= 1);
    }

    /** The sections of this frame are drawn. */
    void look() {
        fresh.clear();
        for (Hold h : all) if (!h.drawn) h.look(by);
        falls.forEach(Together::count);
    }
}
