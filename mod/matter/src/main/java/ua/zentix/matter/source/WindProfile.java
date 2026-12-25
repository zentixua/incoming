package ua.zentix.matter.source;

/**
 * The world's wind by height, as shares of that 10 m up; {@code common.glsl} ({@code mean}) has the same. Friction holds back the lowest hundred metres
 * (a power of the height, .15 over open land); above them the air of a day is mixed and its wind even (Stull 1988).
 */
public final class WindProfile {
    private WindProfile() {}

    /** From this height above the ground on the wind is even, m (est.). */
    public static final double EVEN = 100;
    /** Height the shares are of, m. */
    private static final double OF = 10;

    /** At a height above the ground, m. */
    public static double at(double height) { return Math.pow(Math.clamp(height, .5, EVEN) / OF, .15); }

    /** Mean from {@code low} to {@code high} m above the ground, where the lowest {@code stirred} m are mixed and have their mean wind throughout. */
    public static double mean(double low, double high, double stirred) { return (through(high, stirred) - through(low, stirred)) / (high - low); }

    /** Air that passes below a height, m2/s for 1 m/s of wind 10 m up. */
    private static double through(double height, double stirred) { return height < stirred ? height / stirred * below(stirred) : below(height); }

    private static double below(double height) { double y = Math.min(height, EVEN); return y / 1.15 * Math.pow(y / OF, .15) + (height - y) * at(EVEN); }
}
