package ua.zentix.matter;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import ua.zentix.base.api.Wind;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.client.matter.Struck;
import ua.zentix.incoming.client.matter.source.Ground;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.warhead.BuriedBlast;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** The lab plays a game's strike by the words the game says of it. */
class LabStrikesTest {
    private static final LabWorld FLAT = new LabWorld(-8, -8, 16, 16, -4, 4);

    @Test
    void theLabReadsBackEveryWordOfTheGame() {
        Vec3 at = new Vec3(-39.5, 71.25, -440.5), eye = new Vec3(-515.25, 80, 102.5); Wind wind = new Wind(-.7331, 10.08);
        BlastSource rocket = BlastSource.of(WeaponType.ROCKET, false), drone = BlastSource.of(WeaponType.DRONE, false); BuriedBlast under = new BuriedBlast(2423, 9.5);
        for (Struck s : List.of(new Struck(drone, null, Ground.SOIL, 1.25, Struck.way(drone, new Vec3(1, -2, .3)), false, Double.POSITIVE_INFINITY, 0, 0, true, -1327479407486044401L),
                new Struck(rocket, null, Ground.WATER, 0, Vec3.ZERO, true, Double.POSITIVE_INFINITY, 1.5, 12, false, 3),
                new Struck(new BlastSource(WeaponType.BUNKER, under.airCharge(BlastSource.hole()), 0, true, false), under, Ground.STONE, 0, Vec3.ZERO, false, 17, 0, 0, false, 9))) {
            String words = s.words(at, 70, Ground.TURF, wind, eye); Map<String, String> set = new HashMap<>(); for (String w : words.split(" ")) set.put(w.split("=")[0], w.split("=")[1]);
            Struck back = LabStrikes.struck(set, 1, FLAT, 0, 0, 0);
            assertEquals(words, back.words(at, 70, LabStrikes.land(set), wind, eye)); assertEquals(s.matter().emitters(), back.matter().emitters());
        }
    }

    @Test
    void whatTheGameSaysIsNotTheLabs() {
        for (String word : new String[]{"dt", "calm", "nonsense"}) assertThrows(IllegalArgumentException.class, () -> LabScenes.run("strike", null, new HashMap<>(Map.of(word, "1"))), word);
    }
}
