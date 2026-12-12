package ua.zentix.incoming.client.far;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A camera feed (a secondary view, {@code FxViews}) holds its own volume slots ({@link FarBlasts.Slots}) and chooses them by its own
 * camera: with shared slots a feed facing elsewhere faded the main view's clouds out of their volumes and back each frame, and it
 * chose by the main camera's direction.
 */
class ViewSlotsTest {
    /** A cloud as the slots see it. */
    static final class Cloud {
        FarBlasts.Slot slot = new FarBlasts.Slot();
        boolean alive = true;
    }

    private static void swap(FarBlasts.Slots<Cloud> view, List<Cloud> clouds) {
        view.swap(clouds, c -> c.slot, (c, s) -> c.slot = s, c -> c.alive);
    }

    private static void hold(Cloud c, double hero) {
        c.slot.heroSlot = hero > 0;
        c.slot.hero = hero;
        c.slot.heroWanted = hero > 0;
        c.slot.volumeShare = hero;
    }

    @Test
    void aFeedLeavesTheMainViewsSlotsAlone() {
        Cloud near = new Cloud(), far = new Cloud();
        List<Cloud> clouds = new ArrayList<>(List.of(near, far));
        // the main view: the near cloud in its volume, the far one in matter rows
        hold(near, 1);
        hold(far, 0);
        FarBlasts.Slots<Cloud> feed = new FarBlasts.Slots<>();
        for (int frame = 0; frame < 5; frame++) {
            swap(feed, clouds);
            if (frame == 0) {
                // the feed opens with the main view's slots: no volume fades in from nothing on its first frame
                assertTrue(near.slot.heroSlot, "the feed starts from the main view's slot");
                assertEquals(1, near.slot.hero, 0);
                assertFalse(far.slot.heroSlot);
            } else {
                // the feed sees its own choice from the frame before
                assertEquals(0.5, near.slot.hero, 0, "the feed's own fade");
                assertTrue(far.slot.heroSlot, "the feed's own slot");
            }
            // the feed looks at the far cloud: it fades the near one out and takes the far one
            near.slot.hero = 0.5;
            near.slot.heroWanted = false;
            hold(far, 1);
            swap(feed, clouds);
            // the main view finds its slots as it left them
            assertTrue(near.slot.heroSlot, "main: near still slotted");
            assertEquals(1, near.slot.hero, 0, "main: near not faded by the feed");
            assertEquals(1, near.slot.volumeShare, 0, "main: near drawn whole by its volume");
            assertFalse(far.slot.heroSlot, "main: far still matter rows");
            assertEquals(0, far.slot.volumeShare, 0);
        }
    }

    @Test
    void aCloudBornInsideAFeedLeavesTheMainViewAFreshSlot() {
        Cloud old = new Cloud();
        List<Cloud> clouds = new ArrayList<>(List.of(old));
        FarBlasts.Slots<Cloud> feed = new FarBlasts.Slots<>();
        swap(feed, clouds);
        Cloud born = new Cloud();
        clouds.add(born);
        hold(born, 1);
        swap(feed, clouds);
        assertFalse(born.slot.heroSlot, "the main view chooses its own slot for it");
        assertEquals(0, born.slot.hero, 0);
        // the feed keeps what it chose; an ended cloud leaves the feed's memory
        swap(feed, clouds);
        assertTrue(born.slot.heroSlot);
        born.alive = false;
        swap(feed, clouds);
        clouds.remove(born);
        swap(feed, clouds);
        swap(feed, clouds);
        assertTrue(clouds.stream().allMatch(c -> c.slot != null));
    }

    /** The slots and the plume rows' order take the drawn view's direction, never the main camera's. */
    @Test
    void slotsFollowTheDrawnViewsCamera() throws Exception {
        String frame = Review852FrameOrderTest.read("src/main/java/ua/zentix/incoming/client/fx/smoke/SmokeFrame.java");
        assertFalse(frame.contains("getMainCamera"), "SmokeFrame reads no main camera");
        String layer = Review852FrameOrderTest.read("src/main/java/ua/zentix/incoming/client/fx/layer/FxLayer.java");
        assertTrue(layer.contains("SmokeFrame.build(view.camera(), view.forward(), view.partial())"), "slots by the view's own forward");
        assertTrue(layer.contains("SmokeFrame.frame(level, view.camera(), view.forward(), view.partial(), pall)"), "rows by the view's own forward");
        String blasts = Files.readString(Path.of("src/main/java/ua/zentix/incoming/client/far/FarBlasts.java"));
        int state = blasts.indexOf("public static final class ViewState");
        assertTrue(state > 0 && blasts.indexOf("slots.swap(EVENTS", state) > state, "the view state swaps the slots");
        assertTrue(blasts.indexOf("FarBlasts.heroNanos = heroNanos", state) > state, "and the slots' fade clock");
        assertTrue(blasts.indexOf("MatterRows.fallback = fallback", state) > state, "and its own ribbon fallback");
    }
}
