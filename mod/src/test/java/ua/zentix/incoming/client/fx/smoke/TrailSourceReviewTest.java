package ua.zentix.incoming.client.fx.smoke;

import ua.zentix.base.api.SiteAir;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** A trail source nobody fed still ends (review of #865). */
class TrailSourceReviewTest {
    @BeforeEach
    void noTrails() {
        Puffs.forgetTrails();
    }

    private static final ThinSmoke.Strips NONE =
            (ax, ay, az, sa, ka, da, bx, by, bz, sb, kb, db, r, g, b, la, lb, ta, tb) -> {};

    /**
     * A trail source nobody fed (a clod that stops within {@code Exhaust.PUFF_S}, a strike's drops whose sparks a full pool refused)
     * ends a quiet second after its first draw; else it stays among {@link ThinSmoke}'s sources until the world changes.
     */
    @Test
    void anUnfedTrailSourceEnds() {
        Puffs p = new Puffs(SiteAir.STANDARD, 0.54f, 0.51f, 0.47f, 3);
        for (double t = 0; t < 60; t += 1) p.draw(t, NONE);
        assertTrue(p.ended(), "a trail source nobody fed ends after its quiet second");
    }

}
