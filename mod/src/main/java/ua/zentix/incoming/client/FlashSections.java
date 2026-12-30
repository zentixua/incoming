package ua.zentix.incoming.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.LevelAccessor;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.client.nuclear.ClientNuclear;
import ua.zentix.incoming.client.nuclear.NukeFlash;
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
 * then all are shown in one frame. In time that is under the white of the flash; on a slow server or line the land changes in a few steps after it, not section by
 * section ({@link #WHITE}). A section whose wave
 * is there is not kept: ruins come with their wave.
 * <p>
 * The renderer in use keeps the sections: {@code mixin/client/FlashSection*} the game's own, {@code mixin/sodium/FlashSectionsMixin} Sodium's. Only
 * {@link #holds} may be asked off the render thread.
 */
public final class FlashSections {
    /** So long after the burst nothing more is kept, ticks. */
    static final double MOST = 200;
    /**
     * Nothing waits without end for a word that is late or lost: from the end of the white on, and this long after the burst at least, ticks, what has come is shown
     * once nothing more comes ({@link #RESTS_NANOS}: half a view with the rest some ticks away would be the squares again), or at {@link #ENOUGH} whatever comes; and
     * what comes after it once in {@link #EVERY_NANOS}.
     */
    static final double WHITE = 20, ENOUGH = 60;
    private static final long RESTS_NANOS = 300_000_000L;
    private static final long EVERY_NANOS = 1_000_000_000L;
    /** The picture is this white while the flash still outshines the land ({@code NukeFlash.whiteness}: overexposed half as much again). */
    private static final float STILL_WHITE = 1 / 3f;
    /** And so long after the burst by the real clock, ns, whatever its age says: a server whose ticks stand still sends no word, and the burst does not age. */
    private static final long LONGEST_NANOS = 10_000_000_000L;
    /** At most so many ns after the word: something in view may change all the time. */
    private static final long BUILD_NANOS = 1_000_000_000L;
    /** Of a frame for the light of burnt chunks and as much for giving them to the builders ({@link #share}): ns at least, and one part in this many of the last frame. */
    private static final long A_FRAME = 4_000_000L, SHARE = 8;
    /** Ruins are written this many ticks before their wave: with it they are shown. */
    private static final double WAVE_LEAD = 1;

    /** One burst whose land is still coming. {@code front}: where its wave is, blocks from the burst; NaN: not known. */
    record Burst(int id, double x, double z, double reach, double front, boolean sight, boolean all) {
        boolean holds(double x, double z) {
            double r = Math.hypot(x - this.x, z - this.z);
            return r <= reach + 24 && !(r <= front);
        }
    }

    /** The renderer in use shows what is kept: said by its own hook, for without it, where another mod has taken its place, nothing may be kept. */
    private static volatile boolean shown;
    /** Sodium draws the land: the game's own hook, if it is still called, has nothing to say. */
    public static boolean sodium;
    /** Replaced whole on the render thread, read by the builders. */
    private static volatile List<Burst> bursts = List.of();
    private static final List<Detonation> OF = new ArrayList<>();
    /** Sections of the game's own renderer that are kept, or at the builder to be kept; Sodium keeps its own. Render thread. */
    public static final List<KeptSection> KEPT = new ArrayList<>();
    @Nullable
    private static ClientLevel world;
    /** Frames in a row with nothing to build. */
    private static int still;
    private static long word, last, frame, showed, came, born;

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
        born = System.nanoTime();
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
        if (!shown) return false;
        for (Burst b : bursts) if (b.holds((x << 4) + 8, (z << 4) + 8)) return true;
        return false;
    }

    /** What of this frame may go into the burnt land, ns: once for its light, once for its sections. */
    public static long share() {
        return Math.max(A_FRAME, Math.min(frame, 1_000_000_000L) / SHARE);
    }

    /** The renderer's hook that shows what is kept is there. */
    public static void shows() {
        shown = true;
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
        double youngest = Double.MAX_VALUE;
        for (Burst b : bursts) {
            Detonation d = of(b.id());
            double age = ClientNuclear.age(b.id()) * 20;
            // gone from the client too: cleared by an operator
            if (d == null || Double.isNaN(age) || age > MOST) continue;
            youngest = Math.min(youngest, age);
            now.add(new Burst(b.id(), b.x(), b.z(), b.reach(), onGround(d, d.frontRadius(age + WAVE_LEAD)), b.sight(), b.all()));
        }
        still = built && level.isLightUpdateQueueEmpty() ? still + 1 : 0;
        boolean white = NukeFlash.whiteness(Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false)) > STILL_WHITE;
        long time = System.nanoTime();
        boolean show = shows(now, still >= quiet || time - word > BUILD_NANOS) || late(youngest, white, time - came, time - showed)
                || time - born > LONGEST_NANOS && time - showed >= EVERY_NANOS;
        if (show) {
            showed = time;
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
        FlashBurn.draw();
        ClientLevel level = Minecraft.getInstance().level;
        long now = System.nanoTime();
        frame = now - last;
        last = now;
        if (idle() || level == null) return;
        // the light of a chunk comes with it
        if (!level.isLightUpdateQueueEmpty()) came = now;
        long until = now + share();
        while (!level.isLightUpdateQueueEmpty() && System.nanoTime() < until) level.pollLightUpdates();
    }

    /** The game's own renderer, once a frame before the land is drawn. */
    public static void showKept() {
        if (sodium) return;
        shown = true;
        if (idle() && KEPT.isEmpty()) return;
        KEPT.removeIf(KeptSection::stale);
        boolean built = true;
        for (KeptSection k : KEPT) built &= !k.building();
        boolean show = frame(built, 1);
        for (Iterator<KeptSection> it = KEPT.iterator(); it.hasNext(); ) {
            KeptSection k = it.next();
            if (k.building() || !show && holds(k.section.getOrigin().getX() >> 4, k.section.getOrigin().getZ() >> 4)) continue;
            it.remove();
            k.show();
            k.leave();
        }
    }

    /** How far over the ground a front of this radius has come; 0: it has not touched it. */
    private static double onGround(Detonation d, double front) {
        double height = d.burst().y - d.groundY();
        return front <= height ? 0 : Math.sqrt(front * front - height * height);
    }

    /**
     * Without a word: the youngest burst is so many ticks old, the picture still {@code white} or not, the last burnt chunk came {@code quiet} ns ago, and something was
     * shown {@code since} ns ago.
     */
    static boolean late(double youngest, boolean white, long quiet, long since) {
        return youngest >= WHITE && !white && since >= EVERY_NANOS && (quiet >= RESTS_NANOS || youngest >= ENOUGH);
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

    /**
     * The player leaves the world: what waited there is over. The game draws one frame more between letting a world go and taking the next ({@code Minecraft.setLevel}),
     * and light worked off in it ({@link #light}) was a sign of life: Flywheel, which had let the world go too, took it back for good, some 35 MB a time.
     */
    public static void left(LevelAccessor level) {
        if (level.isClientSide()) reset();
    }

    /** Tests: a burst whose land waits. */
    static void holdForTest(Burst b) {
        bursts = List.of(b);
    }

    public static void reset() {
        for (KeptSection k : KEPT) k.leave();
        KEPT.clear();
        bursts = List.of();
        OF.clear();
        world = null;
    }
}
