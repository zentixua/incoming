package ua.zentix.incoming.client.nuclear.moment;

/**
 * What the light of one flash has done to one person, without Minecraft: the one law that the blow, the ring, the deafness, the lids, the roar and the arm ask, for the
 * eyes of the picture ({@code NukeMoment}) and for the body of every player ({@code EyeShields}) alike. The ears are struck once, with
 * the white of the flash, by the light there was then: no ring and no deafness are ever stronger than that blow. The eyes answer from the moment the light stood before them, which may
 * be later: one who steps out or turns round to a ball that still blinds.
 */
public final class Struck {
    /** A blow comes no later than this after the flash, s: later it would be a second explosion. */
    public static final double BLOW_LATEST = 1;
    /** How strongly one must be taken to hear a blow at all, 0..1; and one who comes into the light within that second, for a blow of its own. */
    private static final double HEARD = .03, LOUD = .3;

    private double strength, ears, since = Double.NaN, lately = Double.NaN;
    private boolean met, silent, stands;

    /**
     * The light of this frame, {@code age} s after the flash.
     *
     * @param light  0..1, at this eye, the way it looks included
     * @param before it stands before the eyes, not behind the head
     */
    public void light(double age, double light, boolean before) {
        boolean first = !met;
        met = true;
        strength = Math.max(strength, light);
        boolean stood = stands;
        stands = before && light >= SceneClock.FELT;
        if (stands && !stood) lately = first ? 0 : age;
        if (Double.isNaN(since)) since = lately;
        double now = SceneClock.felt(light), had = SceneClock.felt(ears);
        if (!silent && age <= BLOW_LATEST && (first ? now >= HEARD : now >= Math.max(LOUD, 2 * had))) ears = light;
    }

    /** This eye was put elsewhere: what it has now is the light there, by the same law; the ears keep the blow they had. */
    public void moved(double age, double light, boolean before) {
        strength = 0;
        light(age, light, before);
    }

    /** As if this eye had stood here since the flash: a replay opened or sought behind it, another camera of a replay. */
    public void stood(double light, boolean before) {
        met = true;
        strength = ears = light;
        stands = before && light >= SceneClock.FELT;
        since = lately = stands ? 0 : Double.NaN;
    }

    /** Its blow could not sound: nothing rings after it. */
    public void unheard() {
        ears = 0;
        silent = true;
    }

    /** Its light has been taken once. */
    public boolean met() { return met; }

    /** 0..1, the strongest its light has been at this eye. */
    public double strength() { return strength; }

    /** 0..1, the light the blow came with; 0: no blow. */
    public double ears() { return ears; }

    /** When the light first stood before the eyes, s after the flash: 0 with it; NaN: not yet. */
    public double since() { return since; }

    /** The light stands before the eyes now. */
    public boolean stands() { return stands; }

    /** When it last came before them, s: later than {@link #since} for one who looked aside and back. */
    public double lately() { return lately; }
}
