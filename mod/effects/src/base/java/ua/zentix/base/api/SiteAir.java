package ua.zentix.base.api;

/**
 * Air at the explosion site.
 *
 * @param n       Brunt–Väisälä frequency, 1/s
 * @param windX   x wind 10 m above open field, m/s (world wind; local near-ground wind uses {@link #wind})
 * @param windZ   and z wind
 * @param shear   wind-profile exponent u(z) = u₁₀·(z/10)^p (0.1 daytime, 0.14 neutral, 0.3 night)
 * @param spread  Pasquill stability class (0 is A … 5 is F)
 * @param humidity humidity 0..1 (condensation cloud)
 * @param site    local near-ground wind: buildings, canopy, hill ({@link LocalWind}; field: {@link LocalWind#OPEN})
 */
public record SiteAir(double n, double windX, double windZ, double shear, int spread, double humidity, LocalWind site, double lift) {
    /** In open field. */
    public SiteAir(double n, double windX, double windZ, double shear, int spread, double humidity) {
        this(n, windX, windZ, shear, spread, humidity, LocalWind.OPEN);
    }

    /** With local near-ground wind {@code site}; heights above the explosion surface. */
    public SiteAir(double n, double windX, double windZ, double shear, int spread, double humidity, LocalWind site) {
        this(n, windX, windZ, shear, spread, humidity, site, 0);
    }

    /**
     * For callers measuring height from a point {@code dz} m above the explosion surface (airburst thermal measures from the
     * burst point): site correction at its actual height above the surface, profile unchanged.
     */
    public SiteAir lifted(double dz) {
        return new SiteAir(n, windX, windZ, shear, spread, humidity, site, lift + dz);
    }

    /** Windless standard atmosphere for checks. */
    public static final SiteAir STANDARD = of(Air.CALM, 0.5);

    /**
     * Air at the explosion site from world air ({@link Air}, shared by all that asks for it): stability
     * N, wind-profile exponent and spread class from its stability class ({@link Stability}), wind at 10 m
     * above ground, humidity from it (saturated in rain).
     *
     * @param humidity humidity at the explosion site, 0..1
     */
    public static SiteAir of(Air air, double humidity) {
        return of(air, humidity, LocalWind.OPEN);
    }

    /** Same with local near-ground wind {@code site}. */
    public static SiteAir of(Air air, double humidity, LocalWind site) {
        double c = air.stability(), u = air.wind().at(10, Stability.alpha(c));
        return new SiteAir(air.brunt(), u * air.wind().x(), u * air.wind().z(), Stability.alpha(c), (int) Math.round(c), humidity, site);
    }

    /** Wind at height z (m) above the explosion surface: share of wind at 10 m over field (with site correction). */
    public double wind(double z) {
        return Math.pow(Math.max(z, 1) / 10, shear) * site.factor(z + lift);
    }
}
