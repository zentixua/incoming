package ua.zentix.matter;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** A long frame names its cause: what it did for the first time, and whether it waited for the card. */
class MatterCallsTest {
    @Test
    void aLongFrameNamesWhatItDidFirst() {
        assertEquals("; first: 2 volume, lay; frames the card had to do 2 -> 0", MatterCalls.causes(List.of("volume", "lay", "volume"), 2, 0));
        assertEquals("; frames the card had to do 1 -> 1", MatterCalls.causes(List.of(), 1, 1));
    }

    /** At 2560x1600 they are over 100 MB: all in the frame of the first cloud would hold it. */
    @Test
    void thePicturesOfAViewAreThoseMadeAhead() {
        long bytes = 0; Map<String, Integer> kinds = new HashMap<>();
        for (int[] t : MatterPicture.Screen.textures(2560, 1600)) { bytes += (long) t[1] * t[2] * Math.max(t[3], 1) * MatterGl.texel(t[0]); kinds.merge(t[1] + "x" + t[2] + "x" + t[3], 1, Integer::sum); }
        assertTrue(bytes >> 20 > 100, bytes + " bytes"); assertEquals(7, kinds.get("1280x800x0")); assertEquals(1, kinds.get("2560x800x0")); assertEquals(3, kinds.get("2560x1600x0"));
    }
}
