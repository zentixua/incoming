package ua.zentix.incoming.client.nuclear;

import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.layer.DustWallPass;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The dust wave's slots ({@link DustSources#rank}, {@link DustSources#inView}): with more detonations' dust on the map than the pass
 * draws, the dust that can reach the view takes the slots before nearer dust beside or behind the camera; with no more than the
 * slots, nearest first whatever the view.
 */
class DustViewRankTest {
    /** A camera at the origin looking along +z (eye-relative, 70° vertical field, 16:9), its frustum without far plane use. */
    private static FrustumIntersection ahead() {
        Matrix4f m = new Matrix4f().perspective((float) Math.toRadians(70), 16 / 9f, 0.05f, 4000f)
                .lookAt(0, 0, 0, 0, 0, 1, 0, 1, 0);
        return new FrustumIntersection(m);
    }

    /** A source: eye-relative ground zero, dust radius and its edge distance from the eye. */
    private record Source(String name, double x, double z, double r) {
        double outside() {
            return Math.max(0, Math.hypot(x, z) - r);
        }

        boolean inView(FrustumIntersection f) {
            return DustSources.inView(x, z, r, -70, 300, f);
        }
    }

    /** The order {@link DustSources#frame} draws: by {@link DustSources#rank}, the first {@link DustWallPass#MAX_SOURCES}. */
    private static List<String> drawn(List<Source> all, FrustumIntersection f) {
        boolean over = all.size() > DustWallPass.MAX_SOURCES;
        List<Source> order = new ArrayList<>(all);
        order.sort(Comparator.comparingDouble(s -> DustSources.rank(s.outside(), over && s.inView(f), over)));
        List<String> out = new ArrayList<>();
        for (int i = 0; i < Math.min(order.size(), DustWallPass.MAX_SOURCES); i++) out.add(order.get(i).name());
        return out;
    }

    @Test
    void theBoundSeesDustAheadAroundTheEyeAndAtTheEdgeButNotBehind() {
        FrustumIntersection f = ahead();
        // ahead, 6 km off, a 1 km disc
        assertTrue(DustSources.inView(0, 6000, 1000, -70, 300, f));
        // far beyond the old far plane: dust has none
        assertTrue(DustSources.inView(0, 40000, 1000, -70, 300, f));
        // behind, nearer
        assertFalse(DustSources.inView(0, -2500, 1000, -70, 300, f));
        // the eye inside a disc behind it: the dust around the eye is on screen
        assertTrue(DustSources.inView(0, -800, 1000, -70, 300, f));
        // beside, its disc's edge reaching into the field of view: counted in
        assertTrue(DustSources.inView(3000, 1500, 1500, -70, 300, f));
        // beside at 90° and clear of the field (the horizontal half-angle is ~51°)
        assertFalse(DustSources.inView(3000, -200, 500, -70, 300, f));
        // under the eye's feet: the box's top below the view's lower edge only far down (a camera 2 km over the ground looking level
        // still sees ground ahead)
        assertTrue(DustSources.inView(0, 6000, 1000, -2000, -1700, f));
    }

    /**
     * The play report's map: 22 bursts, 16 of them beside and behind the camera within 3 km, 6 ahead 4–9 km out. Nearest first drew
     * the 16 near ones and none ahead; now every one ahead is drawn, and the remaining slots go to the nearest others.
     */
    @Test
    void dustInViewTakesTheSlotsFirst() {
        FrustumIntersection f = ahead();
        List<Source> all = new ArrayList<>();
        for (int i = 0; i < 16; i++) {
            double a = Math.toRadians(100 + i * 160 / 15.0), d = 1500 + 90 * i;
            all.add(new Source("near" + i, d * Math.sin(a), d * Math.cos(a), 600));
        }
        for (int i = 0; i < 6; i++) all.add(new Source("ahead" + i, (i - 2.5) * 900, 4000 + 1000 * i, 600));
        for (Source s : all) {
            if (s.name().startsWith("near")) assertFalse(s.inView(f), s.name() + " is beside or behind the camera");
            else assertTrue(s.inView(f), s.name() + " is ahead");
        }
        List<String> drawn = drawn(all, f);
        assertEquals(DustWallPass.MAX_SOURCES, drawn.size());
        for (int i = 0; i < 6; i++) assertTrue(drawn.contains("ahead" + i), "ahead" + i + " drawn: " + drawn);
        // then the nearest of the rest
        for (int i = 0; i < 10; i++) assertEquals("near" + i, drawn.get(6 + i));
    }

    /** No more sources than slots: nearest first, the view changes nothing (no fade or pop while turning). */
    @Test
    void withinTheSlotsTheViewChangesNothing() {
        FrustumIntersection f = ahead();
        List<Source> all = new ArrayList<>();
        for (int i = 0; i < DustWallPass.MAX_SOURCES; i++) all.add(new Source("s" + i, 0, (i % 2 == 0 ? -1 : 1) * (1500 + 300 * i), 500));
        List<String> drawn = drawn(all, f);
        for (int i = 0; i < DustWallPass.MAX_SOURCES; i++) assertEquals("s" + i, drawn.get(i));
    }
}
