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
 * {@code bloom} (OFF / FAST / FULL: the glow around fire), are one {@code effects_quality}. A file holding the old keys
 * keeps the volumes' quality, the costlier of the two: the glow follows it ({@code FxBloom.mode}). NeoForge's spec
 * correction hook runs before load events and before unknown keys are removed ({@link ServerConfigMigration}).
 */
public record ClientConfigMigration(ModConfigSpec delegate) implements IConfigSpec, ConfigMigration {
    static final String QUALITY = "effects_quality";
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
        config.remove(OLD_QUALITY);
        config.remove(OLD_BLOOM);
        delegate.correct(config);
    }

    /** The old value as a quality; {@code null} for none or one no build wrote (the spec's correction sets the default). */
    private static @Nullable IncomingConfig.Client.EffectsQuality quality(@Nullable Object value) {
        if (value == null) return null;
        try {
            return IncomingConfig.Client.EffectsQuality.valueOf(value.toString().toUpperCase(Locale.ROOT));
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
