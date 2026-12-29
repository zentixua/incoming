package ua.zentix.incoming.client.nuclear;

import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.Incoming;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** Without a flash the world is heard with exactly 1, and a wave leaves nothing behind. */
class FlashSoundsTest {
    @Test
    void noFlashIsNothing() {
        SoundInstance s = new SimpleSoundInstance(Incoming.id("nuke.front_near"), SoundSource.AMBIENT, 1, 1, RandomSource.create(1), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, false);
        FlashSounds.whole(s);
        assertEquals(1f, FlashSounds.gain(s));
        assertEquals(1f, FlashSounds.highs(s));
        assertEquals(1f, FlashSounds.gain(false));
        assertEquals(1f, FlashSounds.highs(true));
        assertEquals(0f, FlashSounds.ringing());
        assertFalse(FlashSounds.own(s));
        FlashSounds.reset();
    }
}
