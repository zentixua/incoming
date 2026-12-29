package ua.zentix.matter;

/**
 * What a slow card is relieved of beside larger cells ({@link MatterCost#next}): rays of the picture and every second step. Taken at once, given back slowly: freely where the smoke has room within the time it is allowed, and
 * where the game merely has its frames only after a wait, twice as long each time that was too much. With vertical sync a frame lasts one refresh or two and does not tell how near the second is: without the wait the game
 * went from 60 frames to 30 and back every second and a half. No world or OpenGL: unit test.
 */
final class Relief {
    /** A frame, ms, at which a game runs smoothly, 50 a second: nothing is taken there. */
    static final double STEADY = 20;
    /** The least share of its rays the picture keeps: half as many pixels each way. With fewer the lumps by the eye go. */
    static final double FEWEST = .25;

    /** Windows until something may come back by the frames alone. */
    private static final class Wait {
        private static final int FIRST = 4, LAST = 1 << 20;
        private int left, next = FIRST; private boolean came;
        void taken() { if (came) next = Math.min(2 * next, LAST); came = false; left = next; }
        /** {@code room}: there is time for it whatever the frames are, and what was learned before is of another load. */
        boolean over(boolean room) { if (room) { next = FIRST; left = 0; } else if (left > 0) left--; if (left > 0) return false; came = true; return true; }
    }

    private final Wait forRays = new Wait(), forSteps = new Wait();
    /** The share of its rays the picture has. */
    double rays = 1;
    /** Every step is a tenth of a second long, as in calm smoke, and none half of that for a burst's first seconds. */
    boolean rare;

    /** The most there is, after a frame near the driver's limit. */
    void all() { rays = FEWEST; rare = true; forRays.taken(); forSteps.taken(); }

    /**
     * The picture's rays after a window of frames of {@code ms}, of them {@code step} for the steps and the light: it may take what the steps leave of the time allowed, and never less than their share leaves. It gives way
     * by its rays, for that is seen least: smoke is soft, its past goes on, and neither its shape nor its light goes by them; longer steps of a ray eat thin smoke, and light refreshed later stands still while the smoke moves.
     */
    void rays(double ms, double step, double frame, double budget) {
        double all = MatterCost.allowed(frame, budget), picture = ms - step, may = Math.max(all - step, (1 - MatterCost.STEPS) * all);
        if (picture > may && frame > STEADY) { double to = Math.max(rays * Math.max(may / picture, 1 / MatterCost.grows(frame)), FEWEST); if (to < rays) forRays.taken(); rays = to; }
        else if (rays < 1 && (picture < .85 * may || frame < .9 * STEADY) && forRays.over(picture < .85 * may)) rays = Math.min(rays * 1.04, 1);
    }

    /**
     * Whether steps are {@link #rare}: a step costs the same however long it is, so there are half as many to pay for. The cells give way first; this comes once they are as large as they get, or at once where the bricks are
     * {@code scarce}: there {@link MatterEngine#tight} sizes the cells so that all bricks but a reserve are used, and gives back whatever the cells give up for the card. So it is in a long battle, whose smoke lies over
     * kilometres: cells four times as large had the same 350 bricks, and a card on which a step takes 33 ms spent two thirds of its time on twenty of them a second. Fewer bricks would pay as well, but by the look of every
     * cloud. Short steps come back once the cells are back and there is room for twice as many, or where the game would have its frames with them.
     */
    void steps(boolean scarce, double coarser, double ms, double step, double frame, double budget) {
        double may = MatterCost.ours(ms, step, frame, budget);
        if (!rare) { if ((scarce || coarser >= MatterCost.MOST) && step > may && frame > STEADY) { rare = true; forSteps.taken(); } return; }
        double part = step / frame, then = part < .45 ? frame * (1 - part) / (1 - 2 * part) : Double.MAX_VALUE; boolean room = coarser <= 1 && 2 * step < .85 * may;
        if ((room || then < .85 * STEADY) && forSteps.over(room)) rare = false;
    }
}
