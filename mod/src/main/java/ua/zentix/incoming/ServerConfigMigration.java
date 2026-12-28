package ua.zentix.incoming;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.UnmodifiableCommentedConfig;
import net.neoforged.fml.config.IConfigSpec;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.jetbrains.annotations.Nullable;

/** NeoForge's spec correction hook runs before load events and before unknown keys are removed. */
public record ServerConfigMigration(ModConfigSpec delegate) implements IConfigSpec, ConfigMigration {
    private static final String OLD = "world.siren", CURRENT = "world.early_warning";
    /**
     * Substation repair time was real minutes; it is game hours now (on the world clock): 15 minutes were 18 000 ticks,
     * 18 hours under a vanilla day, so the value keeps its meaning there.
     */
    private static final String OLD_RESTORE = "grid.restore_minutes", RESTORE = "grid.restore_hours";
    /**
     * The GAME wave default rose from 0.25 to 0.35, then to 0.6. Only a file whose preset is not CUSTOM moves: there the
     * value is inert, so 0.25 or 0.35 is an old default left in the file, not a choice in effect; under CUSTOM it is the wave
     * the world runs and stays. And only once: the key's comment must come from an older jar; the spec's correction then
     * rewrites it, so a 0.35 a player sets afterwards stays too.
     */
    private static final String WAVE = "nuclear.wave_speed", PRESET = "scale.scale_preset";

    @Override
    public boolean isEmpty() { return delegate.isEmpty(); }

    @Override
    public void validateSpec(ModConfig config) { delegate.validateSpec(config); }

    @Override
    public boolean isCorrect(UnmodifiableCommentedConfig config) {
        return !config.contains(OLD) && !config.contains(OLD_RESTORE) && !oldWaveDefault(config) && delegate.isCorrect(config) && IncomingConfig.SERVER.leaves.isCorrect(config);
    }

    private boolean oldWaveDefault(UnmodifiableCommentedConfig config) {
        if (!(config.get(WAVE) instanceof Number n) || !IncomingConfig.OLD_GAME_WAVE_SPEEDS.contains(n.doubleValue())) return false;
        Object preset = config.get(PRESET);
        if (preset != null && IncomingConfig.ScalePreset.CUSTOM.name().equalsIgnoreCase(preset.toString())) return false;
        String written = config.getComment(WAVE), current = delegate.getSpec().<ModConfigSpec.ValueSpec>get(WAVE).getComment();
        // line ends normalized as the spec's own comment check does
        return written == null || !written.replace("\r\n", "\n").equals(current.replace("\r\n", "\n"));
    }

    @Override
    public void correct(CommentedConfig config) {
        Object old = config.get(OLD);
        if (!config.contains(CURRENT) && old instanceof Boolean) {
            config.set(CURRENT, old);
            config.remove(OLD);
            ConfigMigration.tell(OLD, old, CURRENT, old);
        }
        if (!config.contains(RESTORE) && config.get(OLD_RESTORE) instanceof Number minutes) {
            double hours = minutes.doubleValue() * 1200 / 1000;
            config.set(RESTORE, hours);
            config.remove(OLD_RESTORE);
            ConfigMigration.tell(OLD_RESTORE, minutes, RESTORE, hours);
        }
        if (oldWaveDefault(config)) {
            ConfigMigration.tell(WAVE, config.get(WAVE), WAVE, IncomingConfig.GAME_WAVE_SPEED);
            config.set(WAVE, IncomingConfig.GAME_WAVE_SPEED);
        }
        // named after the switches it governs: those a world had before it, and those set by hand in the file, stay
        IncomingConfig.SERVER.leaves.complete(config);
        correctRest(config);
        IncomingConfig.SERVER.leaves.name(config);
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
