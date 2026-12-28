package ua.zentix.incoming.client.nuclear;

import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.Incoming;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** With the mode off the world is heard with exactly 1, and a wave leaves nothing behind. */
class NukeDramaTest {
    @Test
    void offIsNothing() {
        SoundInstance s = new SimpleSoundInstance(Incoming.id("nuke.crack"), SoundSource.AMBIENT, 1, 1, RandomSource.create(1), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, false);
        NukeDrama.whole(s);
        assertEquals(1f, NukeDrama.gain(s));
        assertEquals(1f, NukeDrama.highs(s));
        assertEquals(1f, NukeDrama.gain(false));
        assertEquals(1f, NukeDrama.highs(true));
        assertEquals(0f, NukeDrama.ringing());
        assertFalse(NukeDrama.own(s));
        NukeDrama.reset();
    }
}
