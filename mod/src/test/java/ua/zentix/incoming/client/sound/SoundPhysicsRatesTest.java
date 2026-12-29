package ua.zentix.incoming.client.sound;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.Incoming;
import ua.zentix.scene.sound.SoundPhysicsRates;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Every sound there is of ours gets rate 0 in Sound Physics Remastered without a list anyone keeps; other sounds keep theirs. */
class SoundPhysicsRatesTest {
    @Test
    void everySoundOfOursIsLeftAlone() throws IOException {
        SoundPhysicsRates.ours(Incoming.MOD_ID);
        Path mod = Path.of(System.getProperty("user.dir"));
        List<ResourceLocation> sounds = new ArrayList<>();
        for (String[] of : new String[][]{{"incoming", "src/main"}, {"zentix_effects", "effects/src/main"}}) {
            JsonObject json = JsonParser.parseString(Files.readString(mod.resolve(of[1] + "/resources/assets/" + of[0] + "/sounds.json"))).getAsJsonObject();
            for (String id : json.keySet()) sounds.add(ResourceLocation.fromNamespaceAndPath(of[0], id));
        }
        assertTrue(sounds.contains(ResourceLocation.fromNamespaceAndPath("zentix_effects", "explosion.near")));
        ResourceLocation cow = ResourceLocation.withDefaultNamespace("entity.cow.ambient");
        Map<ResourceLocation, Integer> table = new HashMap<>(Map.of(cow, -1, sounds.getFirst(), -1));
        sounds.add(cow);
        SoundPhysicsRates.silence(table, sounds);
        assertEquals(-1, table.get(cow));
        for (ResourceLocation id : sounds) if (!id.equals(cow)) assertEquals(0, table.get(id), id.toString());
    }
}
