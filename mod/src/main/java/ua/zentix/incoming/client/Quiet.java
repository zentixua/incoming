package ua.zentix.incoming.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import ua.zentix.incoming.nuclear.Detonation;

/**
 * The seconds in which a nuclear wave passes the player, and the first ones of a strike near by, belong to the picture: work of other mods that can wait stands at a barrier and goes
 * on by itself afterwards (the world map's redrawing: {@code mixin/xaero}, Voxy's far meshes on fewer threads: {@code mixin/voxy}). Nothing is
 * switched off or lost: each keeps its own queue. The game's rules, the server and machines are not touched.
 */
public final class Quiet {
    private static final boolean ON = !Boolean.getBoolean("incoming.quiet.off");
    /** At most so long, ns. */
    private static final long MOST = 6_000_000_000L;
    /** After the front passed, ns. */
    private static final long AFTER = 2_000_000_000L;
    /** And at least so long: the ruins of the chunks round the player come in the first 3 s. */
    private static final long LEAST = Long.getLong("incoming.quiet.least", 4) * 1_000_000_000L;
    /** Far meshes made at once meanwhile: the far ruins fall with the wave too. */
    public static final int FAR_MESHES = 2;

    /** An ordinary strike: so long after the hit, ns, and so near, blocks. */
    private static final long STRIKE = 5_000_000_000L;
    private static final double NEAR = 256;
    /** Between two of them the others get so long, ns: in a raid what waits must not wait to its end. */
    private static final long BREATH = 2_000_000_000L;

    private static volatile long until = Long.MIN_VALUE;
    /** When strikes may ask for quiet again. */
    private static long again = Long.MIN_VALUE;

    /** What waited, for the trial's log. */
    private static final java.util.concurrent.atomic.AtomicInteger MAP = new java.util.concurrent.atomic.AtomicInteger(), FAR = new java.util.concurrent.atomic.AtomicInteger();

    private Quiet() {}

    /** Whether the world map waits now. */
    public static boolean map() {
        if (!now() || Minecraft.getInstance().screen != null) return false;
        MAP.incrementAndGet();
        return true;
    }

    /** Whether one more far mesh waits now; any thread. */
    public static boolean far(int running) {
        if (!now() || running < FAR_MESHES) return false;
        FAR.incrementAndGet();
        return true;
    }

    /** Once a frame. */
    static void frame() {
        if (until == Long.MIN_VALUE || now()) return;
        until = Long.MIN_VALUE;
        again = System.nanoTime() + BREATH;
        ua.zentix.incoming.Incoming.LOG.info("Quiet over: the map waited {} frames, far meshes were held back {} times", MAP.getAndSet(0), FAR.getAndSet(0));
    }

    /** A burst now: quiet until its front has passed the player; none if it comes later than {@link #MOST}. */
    static void burst(Detonation d) {
        Entity eye = Minecraft.getInstance().getCameraEntity();
        if (!ON || eye == null) return;
        long front = (long) (d.arrivalTicks(eye.position().distanceTo(d.burst())) * 50_000_000L) + AFTER;
        if (front > MOST) return;
        front = Math.max(front, LEAST);
        long end = System.nanoTime() + front;
        if (!now() || end - until > 0) until = end;
        ua.zentix.incoming.Incoming.LOG.info("Quiet for {} s", front / 100_000_000L / 10.0);
    }

    /** An ordinary strike hit at {@code at}: quiet while its smoke and falls begin, if the player is near. Later hits do not prolong it. */
    static void strike(net.minecraft.world.phys.Vec3 at) {
        Entity eye = Minecraft.getInstance().getCameraEntity();
        if (!ON || eye == null || now() || again != Long.MIN_VALUE && again - System.nanoTime() > 0 || eye.position().distanceToSqr(at) > NEAR * NEAR) return;
        until = System.nanoTime() + STRIKE;
    }

    /** Any thread. */
    public static boolean now() {
        long end = until;
        return end != Long.MIN_VALUE && end - System.nanoTime() > 0;
    }
}
