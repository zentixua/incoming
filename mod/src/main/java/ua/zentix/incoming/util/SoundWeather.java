package ua.zentix.incoming.util;

import net.minecraft.world.level.Level;
import ua.zentix.base.api.Air;
import ua.zentix.base.api.sound.Propagation;

/** Sound weather from the same world air as flight and smoke; skyless dimensions have no shadow zone. */
public final class SoundWeather {
    private SoundWeather() {}

    public static Propagation.Weather of(Level level) {
        Air air = Air.of(level);
        return new Propagation.Weather(Propagation.day(Air.sun(level)), level.getRainLevel(1), level.getThunderLevel(1),
                level.dimensionType().hasSkyLight() ? Propagation.refraction(air.stability()) : 0, air.surfaceHumidity());
    }
}
