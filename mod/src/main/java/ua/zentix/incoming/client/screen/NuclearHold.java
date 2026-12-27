package ua.zentix.incoming.client.screen;

import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.net.C2S;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.strike.NuclearReview;

import java.util.UUID;

/**
 * The hold that launches a nuclear weapon, the same on the map and in the binoculars: the press sends the order for the server's
 * review, its answer starts the count, and only the server ends it with a launch. Letting go forgets the order. One at a time:
 * the player has one trigger.
 */
public final class NuclearHold {
    /** The server's own three seconds and a little for the way there. */
    static final int TICKS = NuclearReview.HOLD_TICKS + 2;
    /** Ticks without the server's review after which the press counts as refused. */
    private static final int NO_REVIEW = 40;

    @Nullable
    private static NuclearHold now;

    /** Called when the server has ended it: launched or called off. */
    private final Runnable over;
    @Nullable
    private UUID review;
    private int held, waited;

    private NuclearHold(Runnable over) {
        this.over = over;
    }

    public static void begin(C2S.Fire order, Runnable over) {
        release();
        now = new NuclearHold(over);
        PacketDistributor.sendToServer(new C2S.ReviewNuclear(order));
    }

    public static boolean active() {
        return now != null;
    }

    /** Share of the hold behind, 0..1; −1 when nothing is held. */
    public static float progress() {
        return now == null ? -1 : Math.min(1, (float) now.held / TICKS);
    }

    /** Let go before the end: nothing is launched and the server forgets the order. */
    public static void release() {
        if (now != null && now.review != null) {
            PacketDistributor.sendToServer(new C2S.NuclearAction(now.review, C2S.NuclearAction.RELEASE));
            PacketDistributor.sendToServer(new C2S.NuclearAction(now.review, C2S.NuclearAction.DISCARD));
        }
        now = null;
    }

    /** One client tick with the trigger still pressed. */
    public static void tick() {
        NuclearHold h = now;
        if (h == null) return;
        if (h.review == null) {
            if (++h.waited > NO_REVIEW) release();
        } else if (++h.held >= TICKS && (h.held - TICKS) % 10 == 0) {
            PacketDistributor.sendToServer(new C2S.NuclearAction(h.review, C2S.NuclearAction.COMMIT));
        }
    }

    /** The server's word: the review of the order held here (one that comes after the release is thrown away), or the end of it. */
    public static void answered(S2C.NuclearReview p) {
        NuclearHold h = now;
        if (p.finished()) {
            // a refusal has come before this and ended the hold: what is still held has gone, or was called off
            if (h != null && p.id().equals(h.review)) abort();
        } else if (h == null || h.review != null) {
            PacketDistributor.sendToServer(new C2S.NuclearAction(p.id(), C2S.NuclearAction.DISCARD));
        } else {
            h.review = p.id();
            PacketDistributor.sendToServer(new C2S.NuclearAction(p.id(), C2S.NuclearAction.BEGIN));
        }
    }

    /** Ended by the server: a launch or a server-wide abort. */
    public static void abort() {
        NuclearHold h = now;
        now = null;
        if (h != null) h.over.run();
    }

    /** Left the world: nobody to tell. */
    public static void forget() {
        now = null;
    }
}
