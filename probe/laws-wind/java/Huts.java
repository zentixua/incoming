package ua.zentix.destruction.law;

import java.util.*;

/** Small houses with a charge inside, by the joined law: ./run.sh Huts. Lost of all, by kg. */
final class Huts {
    static final Stuff B = Stuffs.BOARDS, K = Stuffs.BRICK, S = Stuffs.MASONRY, C = Stuffs.CONCRETE;
    static final double[] KG = {.25, .5, 1, 2, 4, 8};
    record Hut(String name, Town town, int[] at) {}
    static List<Hut> of() {
        List<Hut> l = new ArrayList<>();
        for (Object[] o : new Object[][]{{"hut 3 x 3 inside, brick, boards on it", K, B}, {"the same, brick and concrete", K, C}, {"the same, stone, boards on it", S, B}, {"the same, all of boards", B, B}}) l.add(new Hut((String) o[0], new Town().house(0, 0, 5, 5, 3, (Stuff) o[1], (Stuff) o[2]).box(2, 0, 0, 2, 1, 0, Stuff.AIR), new int[]{2, 0, 2}));
        l.add(new Hut("cabin, brick and concrete", Cases.cabin(K, C, 9, 7), new int[]{4, 1, 3})); l.add(new Hut("cabin, stone, boards on it", Cases.cabin(S, B, 9, 7), new int[]{4, 1, 3}));
        l.add(new Hut("barn of the villagers", Cases.barn(), new int[]{10, 1, 6})); l.add(new Hut("brick house, one of two storeys", Twenty.village(K, C), new int[]{3, 0, 4})); l.add(new Hut("the same, board floors", Twenty.village(K, B), new int[]{3, 0, 4})); l.add(new Hut("the same in stone", Twenty.village(S, B), new int[]{3, 0, 4}));
        l.add(new Hut("seven storeys, corner flat on the third", Twenty.block(), new int[]{3, 8, 2}));
        return l;
    }
    public static void main(String[] a) {
        of().parallelStream().map(h -> { List<int[]> at = Winds.at(h.town); StringBuilder s = new StringBuilder(String.format("%-42s %5d:", h.name, at.size())); for (double kg : KG) s.append(String.format(Locale.ROOT, " %s kg %d", kg, Joined.lost(h.town, at, null, h.at, kg, 0, 1).size())); return s.toString(); }).toList().forEach(System.out::println);
    }
}
