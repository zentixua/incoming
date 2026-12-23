package ua.zentix.incoming.client.fx;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import ua.zentix.incoming.client.far.FarRenderer;
import ua.zentix.incoming.client.far.FarView;
import ua.zentix.incoming.client.sound.BlastSounds;
import ua.zentix.incoming.nuclear.model.ChemicalFront;
import ua.zentix.incoming.strike.WeaponType;

/**
 * What a strike asks the world on the client thread as it lands, asked at world entry about the player's surroundings and thrown away: rays
 * of its fragments, litter its wave tears off and its flight, sound's way to the ear, the trails of burning pieces. Nothing is drawn, heard
 * or kept; Java runs all this slowly until it has run it many times, and the first strike of a session took 100 ms of a frame for it. A
 * little every frame, so that no frame of the rehearsal is long either.
 */
public final class StrikeRehearsal {
    /** A frame's share, ns, and the whole of it (est.: most of the code is compiled by then). */
    static final long FRAME = 1_000_000, ALL = 600_000_000;
    private static final int STEPS = 4;
    private static long spent;
    private static int turn;

    private StrikeRehearsal() {}

    /** Every frame with a world; does nothing once done, and waits for the ground under the eye. */
    public static void frame(ClientLevel level, FarView view) {
        if (spent >= ALL) return;
        Vec3 eye = view.camera();
        if (level.getChunkSource().getChunkNow(Mth.floor(eye.x) >> 4, Mth.floor(eye.z) >> 4) == null) return;
        long from = System.nanoTime(), now;
        do {
            step(turn++, level, view, eye);
            now = System.nanoTime();
        } while (now - from < FRAME);
        spent += now - from;
    }

    private static void step(int n, ClientLevel level, FarView view, Vec3 eye) {
        double a = 2.4 * n;
        Vec3 blast = eye.add(12 * Math.cos(a), 0, 12 * Math.sin(a));
        switch (n % STEPS) {
            case 0 -> FarRenderer.warm(view);
            case 1 -> FragmentHits.rehearse(level, WeaponType.DRONE, blast, n);
            case 2 -> Fragments.rehearse(() -> {
                BlastSource s = BlastSource.of(WeaponType.DRONE, false);
                RandomSource random = RandomSource.create(n);
                if (n % (2 * STEPS) == 2) FrontLitter.spawn(level, blast, ChemicalFront.cached(s.chargeKg(), true), 2, 0, random);
                else NearLitter.spawn(level, s.chargeKg(), true, blast, eye, 0, random);
            });
            default -> BlastSounds.rehearse(level, eye, blast, n);
        }
    }
}
