package ua.zentix.incoming.exam;

/**
 * One scene of the exam: what stands there, what happens to it and for how long it is watched. It says nothing of what ought to come of it: that is {@code exam/bands.json}.
 *
 * @param parts whose work it judges: burst, solid, fire, craft, world, weapon, city
 * @param quick of the short set, run at every merge
 * @param half  blocks from its middle to the edge of the box that is watched
 * @param up    height of that box over the ground; {@code down}: depth under it
 * @param least ticks it is watched at least, and {@code most}: at most
 */
record Scene(String id, String parts, boolean quick, int half, int up, int down, int least, int most, Play build, Play act) {
    interface Play {
        void on(Stage s);
    }

    Scene wide(int half, int up, int down) {
        return new Scene(id, parts, quick, half, up, down, least, most, build, act);
    }

    Scene lasts(int least, int most) {
        return new Scene(id, parts, quick, half, up, down, least, most, build, act);
    }

    Scene often() {
        return new Scene(id, parts, true, half, up, down, least, most, build, act);
    }
}
