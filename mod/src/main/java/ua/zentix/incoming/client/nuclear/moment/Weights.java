package ua.zentix.incoming.client.nuclear.moment;

/**
 * What the scene of a flash asks of its effects at this moment ({@link SceneClock}). All but {@code reveal} are 0..1 and never jump; only {@code power} and {@code ears} begin at once, with the flash.
 *
 * @param power    how strongly the flash took this person: light at the eye, less for one that is expected
 * @param ears     how strongly its blow took the ears, less for one that is expected: the ring goes by it, and {@code cutOff}
 * @param eyesShut eyelids: 1 shut, .7 a slit, 0 open
 * @param glare    how far the eyes are still overwhelmed by the light: what they see is overexposed and golden
 * @param armUp    arm before the eyes: 1 it hides the ball, 0 the view is free
 * @param armHeld  how far the arm may go: 1 the whole movement, less for a weak light or a near wave, 0 at the wave; when it goes down: {@code letGo}, {@code gone}
 * @param cutOff   deafness from the flash (not from the wave: {@code Deafness})
 * @param roar     the roar of the rising cloud
 * @param hush     the quiet just before the wave
 * @param letGo    the instant the arm that is up begins to come down, s after its flash; NaN: no flash
 * @param gone     the instant it is out of the picture, s
 * @param reveal   the instant the ball is first seen, s after the flash: hearing and the roar swell towards it from a second before, the arm and the lids free the view at it; NaN: no flash
 */
public record Weights(double power, double ears, double eyesShut, double glare, double armUp, double armHeld, double cutOff, double roar, double hush, double letGo, double gone, double reveal) {
    public static final Weights QUIET = new Weights(0, 0, 0, 0, 0, 0, 0, 0, 0, Double.NaN, Double.NaN, Double.NaN);

    /** Nothing is asked. */
    public boolean quiet() { return power <= 0 && ears <= 0 && eyesShut <= 0 && glare <= 0 && armUp <= 0 && armHeld <= 0 && cutOff <= 0 && roar <= 0 && hush <= 0; }

    /** This, no further from {@code from} than {@code most} in each weight: a cut of the camera or a step out of cover moves the scene quickly, not at once; a flash's {@code power} and its blow on the {@code ears} alone do begin at once. */
    public Weights near(Weights from, double most) {
        return new Weights(Math.max(power, from.power - most), Math.max(ears, from.ears - most), near(eyesShut, from.eyesShut, most), near(glare, from.glare, most), near(armUp, from.armUp, most), near(armHeld, from.armHeld, most), near(cutOff, from.cutOff, most),
                near(roar, from.roar, most), near(hush, from.hush, most), letGo, gone, reveal);
    }

    private static double near(double to, double from, double most) { return Math.clamp(to, from - most, from + most); }

    /** Without the parts of a body: a spectator, a sleeper and a camera away from the player have no lids and no arm. */
    public Weights bodiless() { return new Weights(power, ears, 0, 0, 0, 0, cutOff, roar, hush, letGo, gone, reveal); }
}
