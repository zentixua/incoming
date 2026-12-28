package ua.zentix.incoming;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.UnmodifiableCommentedConfig;
import net.neoforged.fml.config.IConfigSpec;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * The client's two former quality settings, {@code nuke_dust_quality} (OFF / LOW / MEDIUM / HIGH: the volumes) and
 * {@code bloom} (OFF / FAST / FULL: the glow around fire), are {@code effects_quality} and {@code glow}, whose
 * {@code AUTO} follows the quality. A file holding the old keys keeps both choices: the volumes' quality becomes the
 * effects quality, and a glow other than the one that quality gives ({@link IncomingConfig.Client.Glow#of}) stays the
 * player's own {@code glow}. NeoForge's spec correction hook runs before load events and before unknown keys are removed
 * ({@link ServerConfigMigration}).
 * <p>
 * A file from before the preset ({@code atmosphere}) whose player had own values for what it governs keeps them: such a player starts with CUSTOM.
 */
public record ClientConfigMigration(ModConfigSpec delegate) implements IConfigSpec, ConfigMigration {
    static final String QUALITY = "effects_quality", GLOW = "glow", PRESET = "atmosphere";
    private static final String OLD_QUALITY = "nuke_dust_quality", OLD_BLOOM = "bloom";

    @Override
    public boolean isEmpty() { return delegate.isEmpty(); }

    @Override
    public void validateSpec(ModConfig config) { delegate.validateSpec(config); }

    @Override
    public boolean isCorrect(UnmodifiableCommentedConfig config) {
        return !config.contains(OLD_QUALITY) && !config.contains(OLD_BLOOM) && delegate.isCorrect(config);
    }

    @Override
    public void correct(CommentedConfig config) {
        IncomingConfig.Client.EffectsQuality old = quality(config.get(OLD_QUALITY));
        if (!config.contains(QUALITY) && old != null) config.set(QUALITY, old.name());
        IncomingConfig.Client.Glow bloom = parse(IncomingConfig.Client.Glow.class, config.get(OLD_BLOOM));
        if (!config.contains(GLOW) && bloom != null && bloom != IncomingConfig.Client.Glow.AUTO) {
            IncomingConfig.Client.EffectsQuality now = quality(config.get(QUALITY));
            if (bloom != IncomingConfig.Client.Glow.of(now != null ? now : IncomingConfig.CLIENT.effectsQuality.getDefault())) {
                config.set(GLOW, bloom.name());
            }
        }
        config.remove(OLD_QUALITY);
        config.remove(OLD_BLOOM);
        boolean before = !config.contains(PRESET);
        delegate.correct(config);
        if (!before) return;
        for (StyledSetting<?> s : IncomingConfig.CLIENT.styled)
            if (!same(s.set.getDefault(), config.get(s.set.getPath()))) config.set(PRESET, Atmosphere.CUSTOM);
    }

    /** The same value, as the file may write it: a whole number for a fraction, a name for a choice. */
    private static boolean same(Object a, @Nullable Object b) {
        return a instanceof Number x && b instanceof Number y ? x.doubleValue() == y.doubleValue() : a.toString().equals(String.valueOf(b));
    }

    /** The old value as a quality; {@code null} for none or one no build wrote (the spec's correction sets the default). */
    private static @Nullable IncomingConfig.Client.EffectsQuality quality(@Nullable Object value) {
        return parse(IncomingConfig.Client.EffectsQuality.class, value);
    }

    /** {@code value} as a constant of {@code type}, any case; {@code null} for none or an unknown one. */
    private static <E extends Enum<E>> @Nullable E parse(Class<E> type, @Nullable Object value) {
        if (value == null) return null;
        try {
            return Enum.valueOf(type, value.toString().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    @Override
    public void acceptConfig(@Nullable ILoadedConfig config) {
        if (config != null && !isCorrect(config.config())) {
            correct(config.config());
            config.save();
        }
        delegate.acceptConfig(config);
    }
}
