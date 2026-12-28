package ua.zentix.matter;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.matter.Detonated;
import ua.zentix.incoming.client.matter.source.Ground;
import ua.zentix.incoming.nuclear.Detonation;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** The lab plays a game's burst by the words the game says of it. */
class LabMushroomTest {
    @Test
    void theLabReadsBackEveryWordOfTheGame() {
        Vec3 eye = new Vec3(-515.25, 200, 102.5);
        for (Ground earth : new Ground[]{Ground.TOWN, Ground.WATER}) {
            Detonation d = new Detonation(7, new Vec3(-39.5, 67.1 + 160.3 * .5, -440.5), 67.1, 15.7, false, 1234, -.7331f, 10.08f, 5000, -1327479407486044401L, .5f, true, .6f, 6000, false);
            String words = new Detonated(d, earth == Ground.WATER, earth, Detonated.cap(d)).words(eye); Map<String, String> set = new HashMap<>();
            for (String w : words.split(" ")) set.put(w.split("=")[0], w.split("=")[1]);
            assertEquals(words, LabMushroom.burst(set).words(eye));
        }
    }

    @Test
    void whatTheGameSaysIsNotTheLabs() {
        for (String word : new String[]{"dt", "turn", "nonsense"}) assertThrows(IllegalArgumentException.class, () -> LabMushroom.run(null, Map.of(word, "1")), word);
    }
}
