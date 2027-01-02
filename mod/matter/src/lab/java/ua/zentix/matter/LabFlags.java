package ua.zentix.matter;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Locale;
import net.neoforged.fml.common.Mod;

/**
 * Java arguments of a run from the sources into the fields of {@link Checks}: {@code -Dmatter.exact=true}. The libraries' and Incoming's own are set the same way: a field {@code fallsWhy} by
 * {@code -Dzentix.falls.why}. Not in the jar, where nothing reads such arguments.
 */
@Mod("zentix_matter")
public final class LabFlags {
    public LabFlags() {
        read();
    }

    static void read() {
        read(Checks.class, "matter.");
    }

    public static void read(Class<?> checks, String prefix) {
        for (Field f : checks.getFields()) {
            if (Modifier.isFinal(f.getModifiers())) continue;
            String name = prefix + f.getName().replaceAll("([A-Z])", ".$1").toLowerCase(Locale.ROOT), s = System.getProperty(name);
            if (s == null) continue;
            try {
                Class<?> t = f.getType();
                if (t == boolean.class) f.setBoolean(null, Boolean.parseBoolean(s));
                else if (t == int.class) f.setInt(null, Integer.parseInt(s));
                else if (t == long.class) f.setLong(null, Long.parseLong(s));
                else f.setDouble(null, Double.parseDouble(s));
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(name, e);
            }
        }
    }
}
