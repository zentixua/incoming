package ua.zentix.destruction.law;

/** What a charge cuts by touch alone, by the mod's own law (Opening.contact): in solid rock, soil, brick and concrete, lying on the floor of a gallery and buried a block deep. */
final class Hole {
    public static void main(String[] a) {
        Stuff[] of = {Stuffs.SOIL, Stuffs.ROCK, Stuffs.BRICK, Stuffs.CONCRETE};
        for (double kg : new double[]{1, 2, 5, 19, 100, 1000}) {
            StringBuilder s = new StringBuilder(String.format("%5.0f kg:", kg));
            for (Stuff f : of) for (double deep : new double[]{0, 1}) {
                Town t = new Town();
                t.ground = f;
                s.append(String.format("  %s %s %d", f.name(), deep == 0 ? "lying" : "a block deep", Opening.contact(t, .5, 0, .5, 0, -1, 0, deep, kg, 1, new Removals()).size));
            }
            System.out.println(s + " blocks");
        }
    }
}
