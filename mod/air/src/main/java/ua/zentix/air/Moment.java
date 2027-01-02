package ua.zentix.air;

/**
 * When the air is asked, and what the world says of its weather then.
 *
 * @param seconds the clock of the air, s: game time, which a slept night does not move, so that no wind swings in one tick
 * @param day     the clock of the sun, 0..1 from sunrise (noon .25, midnight .75): only heating and cooling read it
 * @param rain    the world's own rain, 0..1 (0 for a moment ahead: nobody knows it)
 */
public record Moment(double seconds, double day, double rain) {
    /** From the clocks of the game, both in ticks. */
    public static Moment of(long gameTime, long dayTime, double rain) {
        return new Moment(gameTime / 20.0, Math.floorMod(dayTime, 24_000L) / 24_000.0, rain);
    }

    /** Sine of the sun's height. */
    public double sun() {
        return Math.sin(2 * Math.PI * day);
    }

    /** Warmth the ground gives the air, −1..1: greatest at three in the afternoon, least at three at night. */
    double warmth() {
        return Math.cos(2 * Math.PI * (day - .25 - .125));
    }
}
