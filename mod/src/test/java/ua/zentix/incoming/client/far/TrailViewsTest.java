package ua.zentix.incoming.client.far;

import org.joml.Vector3f;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Extra world views of one frame (camera feeds: any mod's second render of the world, such as several TV screens) take the frame's trail
 * law from the view that laid it first ({@link FarFlightView#share}) and draw what they drew working it out themselves, to the byte.
 */
class TrailViewsTest {
    @Tag("manual")
    @Test
    void feedsDrawTheSameWithTheFramesLaw() throws Exception {
        try (TrailRaid raid = new TrailRaid()) {
            int checked = 0;
            for (long horizon : new long[]{TrailRaid.LAUNCH + 60, TrailRaid.LAUNCH + 300, TrailRaid.LAUNCH + 900}) {
                raid.sample(horizon);
                for (double t : new double[]{horizon + 0.2, horizon + 0.7}) {
                    long[] alone = new long[TrailRaid.FEEDS.length];
                    FarFlightView.share = false;
                    for (int k = 0; k < TrailRaid.FEEDS.length; k++) {
                        raid.feed(k);
                        raid.frame(t);
                        alone[k] = raid.fingerprint();
                    }
                    FarFlightView.share = true;
                    // the player's view lays the frame's law, the feeds take it
                    raid.look(TrailRaid.EYE, new Vector3f(0.6f, 0.15f, 0.8f));
                    raid.frame(t);
                    for (int k = 0; k < TrailRaid.FEEDS.length; k++) {
                        raid.feed(k);
                        raid.frame(t);
                        assertEquals(alone[k], raid.fingerprint(), "feed " + k + " changed at " + t);
                        checked++;
                    }
                }
            }
            System.out.printf(Locale.ROOT, "TRAILVIEWS %d feed frames the same%n", checked);
        } finally {
            FarFlightView.share = true;
        }
    }
}
