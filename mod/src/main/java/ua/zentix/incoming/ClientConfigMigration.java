package ua.zentix.incoming;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.UnmodifiableCommentedConfig;
import net.neoforged.fml.config.IConfigSpec;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * The client config's renamed keys, read once from an older file before NeoForge's correction removes them: the volume's
 * {@code nuke_dust_quality} and the glow's {@code bloom} are one {@code effects_quality}. NeoForge's spec correction hook
 * runs before load events and before unknown keys are removed (as {@link ServerConfigMigration}).
 */
public record ClientConfigMigration(ModConfigSpec delegate) implements IConfigSpec, MigratingSpec {
    static final String DUST = "nuke_dust_quality", BLOOM = "bloom", CURRENT = "effects_quality";

    @Override
    public boolean isEmpty() { return delegate.isEmpty(); }

    @Override
    public void validateSpec(ModConfig config) { delegate.validateSpec(config); }

    @Override
    public boolean isCorrect(UnmodifiableCommentedConfig config) {
        return !config.contains(DUST) && !config.contains(BLOOM) && delegate.isCorrect(config);
    }

    /**
     * The effects quality an older file chose: its volume quality (the same four steps); a file holding only the glow takes
     * OFF for no glow, MEDIUM for the cheaper glow, HIGH for the finer one. Null — neither key, or a value no step reads.
     */
    @Nullable
    static IncomingConfig.Client.EffectsQuality migrated(@Nullable Object dust, @Nullable Object bloom) {
        if (dust != null) {
            String v = dust.toString().toUpperCase(Locale.ROOT);
            for (IncomingConfig.Client.EffectsQuality q : IncomingConfig.Client.EffectsQuality.values()) if (q.name().equals(v)) return q;
        }
        if (bloom != null) {
            return switch (bloom.toString().toUpperCase(Locale.ROOT)) {
                case "OFF" -> IncomingConfig.Client.EffectsQuality.OFF;
                case "FAST" -> IncomingConfig.Client.EffectsQuality.MEDIUM;
                case "FULL" -> IncomingConfig.Client.EffectsQuality.HIGH;
                default -> null;
            };
        }
        return null;
    }

    @Override
    public void correct(CommentedConfig config) {
        IncomingConfig.Client.EffectsQuality q = migrated(config.get(DUST), config.get(BLOOM));
        if (!config.contains(CURRENT) && q != null) config.set(CURRENT, q.name());
        config.remove(DUST);
        config.remove(BLOOM);
        delegate.correct(config);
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
