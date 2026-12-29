package ua.zentix.incoming;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.UnmodifiableCommentedConfig;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Function;
import net.neoforged.neoforge.common.ModConfigSpec.ConfigValue;
import net.neoforged.neoforge.common.ModConfigSpec.EnumValue;
import org.jetbrains.annotations.Nullable;

/**
 * One question answered by one choice, over settings that exist: each value but CUSTOM is a row of them. A choice writes its row, so the settings themselves are always what is
 * in effect and nobody reads the preset; it is a name for them. A hand on one of them, in a screen, by a command or in the file, and the name follows: another row that fits, or
 * CUSTOM. The scale alone ({@code lenient}) reads its three numbers only under CUSTOM, and old files hold numbers there that never counted: a file's word stands as it is.
 */
public final class Preset<P extends Enum<P>> {
    public final EnumValue<P> choice;
    private final P custom;
    private final boolean lenient;
    private final Map<ConfigValue<?>, Function<P, ?>> parts = new LinkedHashMap<>();

    Preset(EnumValue<P> choice, P custom, boolean lenient) {
        this.choice = choice;
        this.custom = custom;
        this.lenient = lenient;
    }

    <T> Preset<P> over(ConfigValue<T> part, Function<P, T> row) {
        parts.put(part, row);
        return this;
    }

    public java.util.Set<ConfigValue<?>> parts() { return parts.keySet(); }

    /** The choices of the button: CUSTOM comes by itself. */
    public List<P> choices() { return java.util.Arrays.stream(custom.getDeclaringClass().getEnumConstants()).filter(p -> p != custom).toList(); }

    /** What the row of {@code p} has for a part; null under CUSTOM. */
    @Nullable
    public Object row(P p, ConfigValue<?> part) { return p == custom ? null : parts.get(part).apply(p); }

    /** What a part is in effect, whatever an old file holds for it. */
    public Object active(ConfigValue<?> part) {
        Object row = row(choice.get(), part);
        return row == null ? part.get() : row;
    }

    /** The player's or the owner's choice. {@code write} stores a value; a screen remembers the old one for its undo. */
    public void choose(P p, BiConsumer<ConfigValue<?>, Object> write) {
        for (ConfigValue<?> v : parts.keySet()) if (p != custom) write.accept(v, row(p, v));
        write.accept(choice, p);
    }

    /** {@code part} has been set by hand: the rest stays as it was in effect, and the name follows. */
    public void touched(ConfigValue<?> part, BiConsumer<ConfigValue<?>, Object> write) { touched(java.util.Set.of(part), write); }

    private void touched(java.util.Collection<ConfigValue<?>> hands, BiConsumer<ConfigValue<?>, Object> write) {
        P was = choice.get();
        for (ConfigValue<?> v : parts.keySet()) if (!hands.contains(v) && was != custom && !same(v.get(), row(was, v))) write.accept(v, row(was, v));
        P is = name(was, ConfigValue::get);
        if (is != was) write.accept(choice, is);
    }

    /** Values under it have been put back one by one: the name follows them. */
    public void settle(BiConsumer<ConfigValue<?>, Object> write) {
        P is = lenient && choice.get() != custom ? choice.get() : name(choice.get(), ConfigValue::get);
        if (is != choice.get()) write.accept(choice, is);
    }

    /** All that a hand on one of {@code values} may change, as it is stored now. */
    public static Map<ConfigValue<?>, Object> stored(java.util.Collection<ConfigValue<?>> values, List<Preset<?>> presets) {
        Map<ConfigValue<?>, Object> out = new LinkedHashMap<>();
        for (ConfigValue<?> v : values) out.put(v, v.get());
        for (Preset<?> p : presets) if (values.contains(p.choice) || values.stream().anyMatch(p.parts.keySet()::contains)) {
            for (ConfigValue<?> v : p.parts.keySet()) out.put(v, v.get());
            out.put(p.choice, p.choice.get());
        }
        return out;
    }

    /** {@code values}, a section of the settings, back to their defaults: a preset among them with all it governs, wherever that stands; else its part is a hand on it. */
    public static void reset(java.util.Collection<ConfigValue<?>> values, List<Preset<?>> presets, BiConsumer<ConfigValue<?>, Object> write) {
        for (ConfigValue<?> v : values) if (presets.stream().noneMatch(p -> p.choice == v)) write.accept(v, v.getDefault());
        for (Preset<?> p : presets) p.reset(values, write);
    }

    private void reset(java.util.Collection<ConfigValue<?>> values, BiConsumer<ConfigValue<?>, Object> write) {
        if (values.contains(choice)) choose(choice.getDefault(), write);
        else if (values.stream().anyMatch(parts.keySet()::contains)) touched(values, write);
    }

    /** The name for these values: {@code was} if it fits still, the first other that does, or CUSTOM. */
    private P name(@Nullable P was, Function<ConfigValue<?>, Object> held) {
        if (was != null && was != custom && fits(was, held)) return was;
        for (P p : choices()) if (fits(p, held)) return p;
        return custom;
    }

    private boolean fits(P p, Function<ConfigValue<?>, Object> held) {
        for (ConfigValue<?> v : parts.keySet()) if (!same(row(p, v), held.apply(v))) return false;
        return true;
    }

    // ---------------------------------------------------------------- the file

    /** The name in the file fits the values in it. */
    boolean isCorrect(UnmodifiableCommentedConfig file) {
        P named = named(file);
        return lenient || named != null && named == name(named, v -> file.get(v.getPath()));
    }

    /**
     * Before the spec's own correction: a file that names a preset but lacks a part, new since it was written, gets that part from the preset's row, not from the default's.
     * After it ({@link #name(CommentedConfig)}): values set by hand, or from before the preset, stay, and the name follows them.
     */
    void complete(CommentedConfig file) {
        P named = named(file);
        if (named == null || named == custom) return;
        for (ConfigValue<?> v : parts.keySet()) if (!lenient && !file.contains(v.getPath())) file.set(v.getPath(), row(named, v));
    }

    void name(CommentedConfig file) {
        if (!isCorrect(file)) file.set(choice.getPath(), name(named(file), v -> file.get(v.getPath())));
    }

    @Nullable
    private P named(UnmodifiableCommentedConfig file) {
        Object text = file.get(choice.getPath());
        for (P p : custom.getDeclaringClass().getEnumConstants()) if (text != null && p.name().equalsIgnoreCase(text.toString())) return p;
        return null;
    }

    /** The same value, as a file may write it: a whole number for a fraction, a name for a choice. */
    private static boolean same(@Nullable Object a, @Nullable Object b) {
        return a instanceof Number x && b instanceof Number y ? x.doubleValue() == y.doubleValue() : a != null && b != null && a.toString().equalsIgnoreCase(b.toString());
    }
}
