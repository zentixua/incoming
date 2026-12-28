package ua.zentix.air;

import ua.zentix.base.api.Stability;
import ua.zentix.base.api.StandardAtmosphere;

import java.util.List;

/**
 * The air of one world: ask it at a point and a moment. The masses ({@link AirMasses}) come from the seed and the clock alone; the land under
 * them adds the climate, the day's heat, the friction, the breeze of a coast and the climb over hills; a {@link AirSource} that knows better is heard first.
 * Holds no state and may be asked from any thread, as long as its land and sources may.
 */
public final class WorldAir {
    /** Below this height above ground the wind rubs against it, m ({@code Wind.REFERENCE}). */
    static final double RUBBED = 1_000;
    /** The wind near the ground turns towards the low, rad: least by day, more the calmer the air (est.: 11 degrees by day, 15 in neutral air, 35 on a clear night). */
    static final double TURN = Math.toRadians(8), TURN_CALM = Math.toRadians(27);
    /** The day's swing of temperature about its mean, K, over land and sea, and how high it reaches, m (est.). */
    static final double DAY_LAND = 6, DAY_SEA = 1, DAY_TOP = 1_000;
    /** Breeze of a coast at noon, m/s, the height where it turns back, m, and how far around the land is felt, m (est.: 50 to 70 km / {@link AirMasses#HASTE}). */
    static final double BREEZE = 4, BREEZE_TOP = 500, AROUND = 1_000;
    /** Height of the air that rises over a front, m; warmth that slid over the cold for each m/s of climb, K (est.). */
    static final double SLIDE = 3_000, SLIDE_WARMTH = 5;
    static final double ZERO = 273.15;

    private final AirMasses masses;
    private final Land land;
    private final List<AirSource> sources;

    /** {@code sources}: the first that answers with trust is heard before the next; ours fills what they leave. */
    public WorldAir(long seed, Land land, List<AirSource> sources) {
        masses = new AirMasses(seed);
        this.land = land;
        this.sources = List.copyOf(sources);
    }

    public WorldAir(long seed) {
        this(seed, Land.PLAIN, List.of());
    }

    /** The air at one moment: for whoever asks about many points. */
    public Now at(Moment moment) {
        return new Now(moment);
    }

    public AirAt at(double x, double altitude, double z, Moment moment) {
        return at(moment).at(x, altitude, z);
    }

    public final class Now {
        private final Moment moment;
        private final AirMasses.Now now;

        private Now(Moment moment) {
            this.moment = moment;
            now = masses.at(moment.seconds());
        }

        /** The air at a point {@code altitude} m above sea level. */
        public AirAt at(double x, double altitude, double z) {
            AirAt air = ours(x, altitude, z);
            double left = 1;
            double windX = 0, windZ = 0, windLeft = 1, kelvin = 0, kelvinLeft = 1, humidity = 0, humidityLeft = 1;
            for (int i = 0; i < sources.size() && left > 0; i++) {
                AirSource.Offer o = sources.get(i).at(x, altitude, z, moment);
                if (o == null || !(o.trust() > 0)) continue;
                double trust = Math.min(1, o.trust());
                left *= 1 - trust;
                if (Double.isFinite(o.windX()) && Double.isFinite(o.windZ())) {
                    windX += windLeft * trust * o.windX();
                    windZ += windLeft * trust * o.windZ();
                    windLeft *= 1 - trust;
                }
                if (Double.isFinite(o.kelvin())) {
                    kelvin += kelvinLeft * trust * o.kelvin();
                    kelvinLeft *= 1 - trust;
                }
                if (Double.isFinite(o.humidity())) {
                    humidity += humidityLeft * trust * Math.clamp(o.humidity(), 0, 1);
                    humidityLeft *= 1 - trust;
                }
            }
            if (left == 1) return air;
            return new AirAt(kelvin + kelvinLeft * air.kelvin(), humidity + humidityLeft * air.humidity(), air.pascal(),
                    windX + windLeft * air.windX(), windZ + windLeft * air.windZ(), air.stability(), air.cloud(), air.rain(), air.front(), air.warming());
        }

        private AirAt ours(double x, double altitude, double z) {
            Land.Place here = land.at(x, z);
            double height = Math.max(0, altitude - here.height()), high = here.height() + height;
            AirMasses.Mass[] near = now.near(x, z);
            AirMasses.Blend mix = now.blend(near, x, high, z), low = now.blend(near, x, 0, z), slid = now.blend(near, x, SLIDE, z);
            double toSeaX = 0, toSeaZ = 0, upX = 0, upZ = 0;
            if (land != Land.PLAIN) {
                Land.Place w = land.at(x - AROUND, z), e = land.at(x + AROUND, z), n = land.at(x, z - AROUND), s = land.at(x, z + AROUND);
                toSeaX = e.sea() - w.sea();
                toSeaZ = s.sea() - n.sea();
                upX = (e.height() - w.height()) / (2 * AROUND);
                upZ = (s.height() - n.height()) / (2 * AROUND);
            }
            // air climbs over a front, where warm air has slid over cold, and up a slope the wind blows against; damp air that climbs is cloud, then rain
            double climb = Math.max(0, slid.warm() - low.warm()) / SLIDE_WARMTH + Math.max(0, slid.windX() * upX + slid.windZ() * upZ);
            double damp = Math.min(low.dry(), slid.dry());
            double cloud = Math.max(.5 * step(8, 3, low.dry()), step(.1, .7, climb) * step(13, 7, damp)), rain = step(.4, 1.2, climb) * step(11, 6, damp);
            // where the game says it rains, it does
            double wet = Math.max(rain, moment.rain());
            cloud = Math.max(cloud, wet);

            double windX = mix.windX(), windZ = mix.windZ(), speed = Math.hypot(windX, windZ), sun = moment.sun(), stability = Stability.D;
            for (int i = 0; i < 2; i++) stability = Stability.of(speed * rubbed(10, stability), sun, cloud);
            double slow = rubbed(height, stability), turn = -turn(stability) * Math.max(0, 1 - height / RUBBED);
            double cos = slow * Math.cos(turn), sin = slow * Math.sin(turn);
            double clear = 1 - .6 * cloud, heat = moment.warmth() * clear;
            // by day the land is warmer than the sea and draws its air in; at night it is the other way round, more weakly
            double breeze = -BREEZE * (heat > 0 ? heat : heat / 2) * (1 - height / BREEZE_TOP) * Math.exp(-height / BREEZE_TOP);
            double day = heat * (DAY_LAND + (DAY_SEA - DAY_LAND) * here.sea()) * Math.exp(-height / DAY_TOP);

            double kelvin = StandardAtmosphere.temperature(high) - StandardAtmosphere.T0 + ZERO + here.celsius() + mix.warm() + day;
            // the dew point keeps through the day: warm afternoons are dry, clear nights damp, to the full
            double humidity = Math.min(1, saturation(kelvin - day - mix.dry()) / saturation(kelvin));
            humidity += (1 - humidity) * wet;
            return new AirAt(kelvin, humidity, StandardAtmosphere.pressure(high) + mix.pascal(), cos * windX - sin * windZ + breeze * toSeaX,
                    sin * windX + cos * windZ + breeze * toSeaZ, stability, cloud, rain, low.front(), low.warming());
        }
    }

    /** Share of the free wind left at a height above ground ({@code Wind.at(height, alpha)}). */
    private static double rubbed(double height, double stability) {
        return Math.pow(Math.clamp(height, 1, RUBBED) / RUBBED, Stability.alpha(stability));
    }

    private static double turn(double stability) {
        return TURN + TURN_CALM * Stability.alpha(stability) / Stability.alpha(Stability.F);
    }

    /** Pressure of saturated vapour, hPa (Magnus, WMO-No. 8). */
    static double saturation(double kelvin) {
        double c = Math.max(-80, kelvin - ZERO);
        return 6.112 * Math.exp(17.62 * c / (243.12 + c));
    }

    /** Smooth from 0 at {@code from} to 1 at {@code to}, either way round. */
    private static double step(double from, double to, double v) {
        double t = Math.clamp((v - from) / (to - from), 0, 1);
        return t * t * (3 - 2 * t);
    }
}
