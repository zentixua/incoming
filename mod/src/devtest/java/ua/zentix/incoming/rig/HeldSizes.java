package ua.zentix.incoming.rig;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.attachment.AttachmentHolder;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * How many things every queue, list and map of ours holds: all of them, found by reflection from the worlds' attachments and saved data, so that a new one
 * is counted without being named here. {@code Class.field} to its size, summed over the worlds; empty ones are left out.
 */
final class HeldSizes {
    private static final Field ATTACHED = field(AttachmentHolder.class, "attachments"), SAVED = ObfuscationReflectionHelper.findField(DimensionDataStorage.class, "cache");
    private static final int DEEP = 4;
    private final Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Map<String, Integer> sizes = new TreeMap<>();

    static Map<String, Integer> of(MinecraftServer server) {
        // threads of the pool write some of these while they are counted
        for (int i = 0; i < 20; i++) {
            try {
                return once(server);
            } catch (java.util.ConcurrentModificationException e) {
                Thread.yield();
            }
        }
        return Map.of("unknown", 0);
    }

    private static Map<String, Integer> once(MinecraftServer server) {
        HeldSizes held = new HeldSizes();
        try {
            for (ServerLevel level : server.getAllLevels()) {
                if (ATTACHED.get(level) instanceof Map<?, ?> m) for (Object o : m.values()) held.look(o, 0);
                for (Object o : ((Map<?, ?>) SAVED.get(level.getDataStorage())).values()) if (o instanceof SavedData) held.look(o, 0);
            }
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
        return held.sizes;
    }

    private void look(Object o, int depth) throws IllegalAccessException {
        if (o == null || depth > DEEP || !o.getClass().getName().startsWith("ua.zentix") || !seen.add(o)) return;
        for (Class<?> c = o.getClass(); c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive() || !f.trySetAccessible()) continue;
                Object v = f.get(o);
                int n = v instanceof Collection<?> list ? list.size() : v instanceof Map<?, ?> m ? m.size() : 0;
                if (n > 0) sizes.merge(c.getSimpleName() + "." + f.getName(), n, Integer::sum);
                look(v, depth + 1);
                if (v instanceof Collection<?> list) for (Object x : list) look(x, depth + 1);
                if (v instanceof Map<?, ?> m) for (Object x : m.values()) look(x, depth + 1);
            }
        }
    }

    private static Field field(Class<?> c, String name) {
        try {
            Field f = c.getDeclaredField(name);
            f.setAccessible(true);
            return f;
        } catch (NoSuchFieldException e) {
            throw new IllegalStateException(e);
        }
    }
}
