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
 * The style ({@link Preset}) is named after the values it governs: a file from before it keeps its player's own ones, as CUSTOM.
 */
public record ClientConfigMigration(ModConfigSpec delegate) implements IConfigSpec, ConfigMigration {
    static final String QUALITY = "effects_quality", GLOW = "glow";
    private static final String OLD_QUALITY = "nuke_dust_quality", OLD_BLOOM = "bloom";

    @Override
    public boolean isEmpty() { return delegate.isEmpty(); }

    @Override
    public void validateSpec(ModConfig config) { delegate.validateSpec(config); }

    @Override
    public boolean isCorrect(UnmodifiableCommentedConfig config) {
        return !config.contains(OLD_QUALITY) && !config.contains(OLD_BLOOM) && delegate.isCorrect(config) && IncomingConfig.CLIENT.style.isCorrect(config);
    }

    @Override
    public void correct(CommentedConfig config) {
        IncomingConfig.Client.EffectsQuality old = quality(config.get(OLD_QUALITY));
        if (!config.contains(QUALITY) && old != null) {
            config.set(QUALITY, old.name());
            ConfigMigration.tell(OLD_QUALITY, old, QUALITY, old);
        }
        IncomingConfig.Client.Glow bloom = parse(IncomingConfig.Client.Glow.class, config.get(OLD_BLOOM));
        if (!config.contains(GLOW) && bloom != null && bloom != IncomingConfig.Client.Glow.AUTO) {
            IncomingConfig.Client.EffectsQuality now = quality(config.get(QUALITY));
            if (bloom != IncomingConfig.Client.Glow.of(now != null ? now : IncomingConfig.CLIENT.effectsQuality.getDefault())) {
                config.set(GLOW, bloom.name());
                ConfigMigration.tell(OLD_BLOOM, bloom, GLOW, bloom);
            }
        }
        // what was not moved is said: a glow that AUTO gives as well, a value no build wrote
        for (String key : new String[]{OLD_QUALITY, OLD_BLOOM}) if (config.contains(key)) {
            Object was = config.remove(key);
            Incoming.LOG.info("Setting {} = {} of an older version left the file; {} and {} stand in its place", key, was, QUALITY, GLOW);
        }
        IncomingConfig.CLIENT.style.complete(config);
        correctRest(config);
        IncomingConfig.CLIENT.style.name(config);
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
