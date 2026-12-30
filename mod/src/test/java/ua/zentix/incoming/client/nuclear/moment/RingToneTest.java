package ua.zentix.incoming.client.nuclear.moment;

import it.unimi.dsi.fastutil.floats.FloatArrayList;
import net.minecraft.client.sounds.JOrbisAudioStream;
import org.junit.jupiter.api.Test;

import java.io.InputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/** The flash's ring stands on the shared ringing recording: a new take at another tone must move {@link FlashLaw#RECORDED} with it. */
class RingToneTest {
    @Test
    void theRingKnowsItsRecording() throws Exception {
        try (InputStream in = RingToneTest.class.getResourceAsStream("/assets/incoming/sounds/nuke_tinnitus.ogg")) {
            assertNotNull(in);
            JOrbisAudioStream ogg = new JOrbisAudioStream(in);
            FloatArrayList x = new FloatArrayList();
            while (ogg.readChunk(x::add)) ;
            int ups = 0;
            for (int i = 1; i < x.size(); i++) if (x.getFloat(i - 1) < 0 && x.getFloat(i) >= 0) ups++;
            assertEquals(FlashLaw.RECORDED, ups * ogg.getFormat().getSampleRate() / x.size(), 15, "tone of nuke_tinnitus.ogg, Hz");
        }
    }
}
