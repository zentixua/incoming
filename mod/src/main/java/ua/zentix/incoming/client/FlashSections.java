package ua.zentix.incoming.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.client.nuclear.ClientNuclear;
import ua.zentix.incoming.client.replay.Replay;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.world.FlashScorch;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * The land a nuclear flash burns is shown burnt all at once. The server sends the burnt chunks over some ticks ({@code nuclear/world/FlashScorch}) and the
 * renderer builds their sections one by one: shown as they are ready, the land turns brown in squares. So from the burst on every rebuilt section within
 * the light's reach is kept beside the one that is drawn, until the server has said that none in sight is still to come ({@link #done}) and all of it is built;
 * then all are shown in one frame. In time that is under the white of the flash; on a slow server the land changes later, but as a whole. A section whose wave
 * is there is not kept: ruins come with their wave.
 * <p>
 * The renderer in use keeps the sections: {@code mixin/client/FlashSection*} the game's own, {@code mixin/sodium/FlashSectionsMixin} Sodium's. Only
 * {@link #holds} may be asked off the render thread.
 */
public final class FlashSections {
    /** No word from the server for so long after the burst, ticks: what is kept is shown. */
    static final double MOST = 200;
    /** At most so many ns after the word: something in view may change all the time. */
    private static final long BUILD_NANOS = 1_000_000_000L;
    /** Of a frame for the light of burnt chunks ({@link #light}): ns at least, and one part in this many of the last frame. */
    private static final long LIGHT_NANOS = 4_000_000L, LIGHT_SHARE = 8;
    /** The wave is this near, ticks: its ruins are on their way. */
    private static final double WAVE_LEAD = 3;

    /** One burst whose land is still coming. {@code front}: where its wave is, blocks from the burst; NaN: not known. */
    record Burst(int id, double x, double z, double reach, double front, boolean sight, boolean all) {
        boolean holds(double x, double z) {
            double r = Math.hypot(x - this.x, z - this.z);
            return r <= reach + 24 && !(r <= front + 24);
        }
    }

    /** Replaced whole on the render thread, read by the builders. */
    private static volatile List<Burst> bursts = List.of();
    private static final List<Detonation> OF = new ArrayList<>();
    /** Sections of the game's own renderer that are kept, or at the builder to be kept; Sodium keeps its own. Render thread. */
    public static final List<KeptSection> KEPT = new ArrayList<>();
    @Nullable
    private static ClientLevel world;
    /** Frames in a row with nothing to build. */
    private static int still;
    private static long word, last;

    private FlashSections() {}

    /** A detonation as the server tells it at its burst. A replay has the picture of its recording: it holds nothing back. */
    public static void burst(Detonation d) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || Replay.active() || mc.level.getGameTime() - d.gameTime() > MOST) return;
        world = mc.level;
        OF.add(d);
        List<Burst> now = new ArrayList<>(bursts);
        now.add(new Burst(d.id(), d.burst().x, d.burst().z, FlashScorch.reach(d), Double.NaN, false, false));
        bursts = List.copyOf(now);
        still = 0;
    }

    /** No burnt land in sight is still to come, or with {@code all} none the player holds; said again after more has come. */
    public static void done(int detonation, boolean all) {
        // the server says it every tick while more goes out behind the player: only the first word begins the wait for the builders
        boolean first = bursts.stream().anyMatch(b -> b.id() == detonation && !b.sight());
        bursts = bursts.stream().map(b -> b.id() == detonation ? new Burst(b.id(), b.x(), b.z(), b.reach(), b.front(), true, all) : b).toList();
        if (!first) return;
        still = 0;
        word = System.nanoTime();
    }

    /** Whether a section of chunk {@code x, z} built now waits for the others. Any thread. */
    public static boolean holds(int x, int z) {
        for (Burst b : bursts) if (b.holds((x << 4) + 8, (z << 4) + 8)) return true;
        return false;
    }

    /** Whether anything may be kept now: a frame without a burst costs nothing. */
    public static boolean idle() {
        return bursts.isEmpty();
    }

    /**
     * Once a frame, after the sections of this frame were given to the builders.
     *
     * @param built nothing in view that {@link #holds} is still to be built
     * @param quiet for so many frames, where the renderer takes up a mark a frame later
     * @return the kept sections are to be shown now
     */
    public static boolean frame(boolean built, int quiet) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || level != world) {
            reset();
            return true;
        }
        List<Burst> now = new ArrayList<>();
        for (Burst b : bursts) {
            Detonation d = of(b.id());
            double age = ClientNuclear.age(b.id()) * 20;
            // gone from the client too: cleared by an operator
            if (d == null || Double.isNaN(age) || age > MOST) continue;
            now.add(new Burst(b.id(), b.x(), b.z(), b.reach(), onGround(d, d.frontRadius(age + WAVE_LEAD)), b.sight(), b.all()));
        }
        still = built && level.isLightUpdateQueueEmpty() ? still + 1 : 0;
        boolean show = shows(now, still >= quiet || System.nanoTime() - word > BUILD_NANOS);
        if (show) {
            now.removeIf(Burst::all);
            // what comes after waits for the next word
            now.replaceAll(b -> new Burst(b.id(), b.x(), b.z(), b.reach(), b.front(), false, false));
        }
        OF.removeIf(d -> now.stream().noneMatch(b -> b.id() == d.id()));
        bursts = List.copyOf(now);
        return show;
    }

    /**
     * Before a frame: the light of the chunks that came, for a section is built only after it. The game takes in ten chunks' light a frame however many wait, which
     * for a burnt view is a quarter of a second at 60 frames a second, half of what the white lasts.
     */
    public static void light() {
        ClientLevel level = Minecraft.getInstance().level;
        long now = System.nanoTime(), frame = now - last;
        last = now;
        if (idle() || level == null) return;
        long until = now + Math.max(LIGHT_NANOS, Math.min(frame, 1_000_000_000L) / LIGHT_SHARE);
        while (!level.isLightUpdateQueueEmpty() && System.nanoTime() < until) level.pollLightUpdates();
    }

    /** The game's own renderer, once a frame before the land is drawn. */
    public static void showKept() {
        if (idle() && KEPT.isEmpty()) return;
        KEPT.removeIf(k -> ((KeptSection.Holder) k.section).incoming$kept() != k);
        boolean built = true;
        for (KeptSection k : KEPT) built &= !k.building();
        boolean show = frame(built, 1);
        for (Iterator<KeptSection> it = KEPT.iterator(); it.hasNext(); ) {
            KeptSection k = it.next();
            if (k.building() || !show && holds(k.section.getOrigin().getX() >> 4, k.section.getOrigin().getZ() >> 4)) continue;
            it.remove();
            k.show();
            ((KeptSection.Holder) k.section).incoming$forget();
        }
    }

    /** How far over the ground a front of this radius has come; 0: it has not touched it. */
    private static double onGround(Detonation d, double front) {
        double height = d.burst().y - d.groundY();
        return front <= height ? 0 : Math.sqrt(front * front - height * height);
    }

    /** The land in sight of every burst has come and is built. */
    static boolean shows(List<Burst> bursts, boolean built) {
        return bursts.isEmpty() || built && bursts.stream().allMatch(Burst::sight);
    }

    @Nullable
    private static Detonation of(int id) {
        for (Detonation d : OF) if (d.id() == id) return d;
        return null;
    }

    public static void reset() {
        bursts = List.of();
        OF.clear();
        world = null;
    }
}
