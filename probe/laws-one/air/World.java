/** Blocks as the trial knows them: solid or air. Coordinates are blocks. */
interface World {
    boolean solid(int x, int y, int z);

    /** The cave of the task: 30 x 10 x 30, a mouth of one block and one of 3 x 3 through two blocks of rock to open ground, a side room behind a door of 1 x 2. */
    int OUT = 32;
    World CAVE = (x, y, z) -> {
        if (x >= OUT) return y < 0;
        if (in(x, 0, 29) && in(y, 0, 9) && in(z, 0, 29)) return false;
        if (in(x, 30, 31) && (y == 4 && z == 5 || in(y, 0, 2) && in(z, 20, 22))) return false;
        if (x == -1 && z == 14 && in(y, 0, 1)) return false;
        return !(in(x, -9, -2) && in(y, 0, 4) && in(z, 10, 17));
    };
    World OPEN = (x, y, z) -> y < 0;

    static boolean in(int v, int a, int b) {
        return v >= a && v <= b;
    }

    /** Of the cave's own air, not the sky's. */
    static boolean inside(double x) {
        return x < OUT;
    }

    static boolean side(double x) {
        return x < -1;
    }
}
