package ua.zentix.world;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.Base;
import ua.zentix.base.api.Material;
import ua.zentix.destruction.law.Doors;
import ua.zentix.laws.seam.Facts;

/**
 * What can be put into a world: {@code data/<mod>/zentix_laws/substance/<name>.json}, numbers by the words of {@link Facts.Substance}; a mod says it as {@code mod:name}, ours have no prefix. They are read when a world is opened and
 * stay so while it is open, for an event that is under way hangs on them. A save carries those it has named, so what a mod that is gone has put there goes on as it was; data that is there wins. Any thread.
 */
final class Substances implements AutoCloseable {
    /** A word nobody knows is a slip of whoever wrote it, and is told at once. */
    private static final Set<String> WORDS = Set.of("density", "burns", "air", "lights", "speed", "soot", "melts", "boils", "soaks", "kept", "bursts", "warms");
    private static final Codec<Map<String, Double>> CODEC = Codec.unboundedMap(Codec.STRING, Codec.DOUBLE);
    private static volatile Map<String, Map<String, Double>> data = Map.of();

    /** With the game's own data, before any world is opened. */
    static final class Reads extends SimpleJsonResourceReloadListener {
        Reads() {
            super(new Gson(), "zentix_laws/substance");
        }

        @Override
        protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager from, ProfilerFiller profiler) {
            Map<String, Map<String, Double>> all = new HashMap<>();
            files.forEach((id, json) -> CODEC.parse(JsonOps.INSTANCE, json).resultOrPartial(e -> Base.LOG.error("Substance {} cannot be read: {}", id, e)).ifPresent(has -> {
                for (String w : has.keySet()) if (!WORDS.contains(w)) Base.LOG.error("Substance {}: nobody knows the word \"{}\", only {}", id, w, WORDS);
                all.put(id.getNamespace().equals(Base.ID) ? id.getPath() : id.toString(), has);
            }));
            data = Map.copyOf(all);
        }
    }

    private final Ledger file;
    private final Map<String, Map<String, Double>> now = data, saved = new HashMap<>();
    private final Map<String, Facts.Substance> known = new HashMap<>();

    Substances(Path at) {
        file = new Ledger(at);
        for (CompoundTag tag : file.found()) {
            CompoundTag has = tag.getCompound("has");
            Map<String, Double> m = new TreeMap<>();
            for (String w : has.getAllKeys()) m.put(w, has.getDouble(w));
            saved.put(tag.getString("name"), m);
        }
        // heat given at once: pressure, and nothing that weighs or burns
        known.put("heat", Doors.substance("heat", Map.of("bursts", Doors.TNT)));
    }

    synchronized @Nullable Facts.Substance of(String name) {
        Facts.Substance s = known.get(name);
        if (s != null) return s;
        Map<String, Double> has = now.getOrDefault(name, saved.get(name));
        if (has == null) {
            // what reading a block answers with: it can be named, and weighs
            Material m = Material.named(name);
            if (m == null || m.density() == 0) return null;
            known.put(name, s = Doors.substance(name, Map.of("density", m.density())));
            return s;
        }
        // whoever asks may be about to put it there
        if (!has.equals(saved.get(name))) {
            CompoundTag tag = new CompoundTag(), numbers = new CompoundTag();
            has.forEach(numbers::putDouble);
            tag.putString("name", name);
            tag.put("has", numbers);
            file.add(tag);
        }
        known.put(name, s = Doors.substance(name, has));
        return s;
    }

    void sure() {
        file.sure();
    }

    @Override
    public void close() {
        file.close();
    }
}
