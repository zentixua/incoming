package ua.zentix.scene.sound;

import com.mojang.logging.LogUtils;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import ua.zentix.base.Base;

/**
 * Sound Physics Remastered leaves our sounds alone, for every player: their way to the ear and their echo are ours ({@link SoundFilters}), and its
 * reflections over them are a second echo. Its own switch for that is the rate 0 of a sound id in {@code sound_rates.properties}, one line a sound without a
 * wildcard: a list kept by hand in a pack fell behind by every new sound. So the 0 of each of our sounds is put into its table once the game knows
 * its sounds; only what is played now is changed, unless the player saves that mod's settings. The table is reached by reflection (it has no interface for this): not found, we say so once and its
 * own file decides, as before.
 */
public final class SoundPhysicsRates {
    /** Whose sounds these are: ours, by namespace. */
    private static final Set<String> OURS = ConcurrentHashMap.newKeySet();
    private static boolean failed;

    static {
        OURS.add(Base.ID);
    }

    private SoundPhysicsRates() {}

    /** All sounds of {@code namespace} come by our way to the ear. At setup. */
    public static void ours(String namespace) {
        OURS.add(namespace);
    }

    static boolean ours(ResourceLocation sound) {
        return OURS.contains(sound.getNamespace());
    }

    /** Sound engine loaded, world entered: that mod may have read its file since. */
    public static void apply() {
        if (failed || !ModList.get().isLoaded("sound_physics_remastered")) return;
        try {
            Object rates = Class.forName("com.sonicether.soundphysics.SoundPhysicsMod").getField("SOUND_RATE_CONFIG").get(null);
            // its client setup comes later
            if (rates == null) return;
            @SuppressWarnings("unchecked")
            Map<ResourceLocation, Integer> table = (Map<ResourceLocation, Integer>) rates.getClass().getMethod("getSoundRateConfig").invoke(rates);
            silence(table, Minecraft.getInstance().getSoundManager().getAvailableSounds());
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            failed = true;
            LogUtils.getLogger().warn("Sound Physics Remastered: its table of rates not found, sound_rates.properties decides on our sounds: {}", e.toString());
        }
    }

    /** Rate 0 for each of our {@code sounds}; the others' stay. */
    public static void silence(Map<ResourceLocation, Integer> table, Collection<ResourceLocation> sounds) {
        for (ResourceLocation id : sounds) if (ours(id)) table.put(id, 0);
    }
}
