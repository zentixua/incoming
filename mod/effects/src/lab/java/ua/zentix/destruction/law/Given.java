package ua.zentix.destruction.law;

/** What a wave leaves a block with that has given already, by today's law: the trial's law of bursts says which blocks go and when, never how they fly. */
public final class Given {
    private Given() {}

    /** As {@link Break#ask}, of a block that is at the end of what it can bend. */
    public static long ask(Cells cells, int x, int y, int z, double peak, double impulse, double wx, double wy, double wz) {
        return Break.ask(new Cells() {
            @Override
            public Stuff at(int a, int b, int c) {
                return cells.at(a, b, c);
            }

            @Override
            public double strain(int a, int b, int c) {
                return 1;
            }
        }, x, y, z, peak, impulse, wx, wy, wz);
    }
}
