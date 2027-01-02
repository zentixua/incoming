package solidb;

import static ua.zentix.base.api.Material.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/** Every row of EXPECTED.md, run and judged. Arguments: a pattern of names; "draw" for slices. */
final class Scenes {
    record Scene(String name, Supplier<Site> run, double least, double most, Supplier<String> drawn) {}

    static final List<Scene> ALL = new ArrayList<>();

    static void add(String name, double least, double most, Supplier<Site> run) { ALL.add(new Scene(name, run, least, most, null)); }

    static {
        add("01 cabin, a corner post's foot", 0, 2, () -> Homes.cabin().found().take(0, 0, 0, 0, 0, 0).fall());
        add("02 cabin, its front", 0, 40, () -> Homes.cabin().found().take(1, 0, 0, 7, 2, 0).fall());
        add("03 cabin, 1 kg", 20, 100, () -> Homes.cabin().found().blow(4.5, .5, 3.5, 1).fall());
        add("04 hall, 1 kg", 10, 70, () -> Homes.hall().found().blow(7.5, .5, 7.5, 1).fall());
        add("05 house of wood, 1 kg", 3, 45, () -> Homes.house(BOARDS, BOARDS).found().blow(4.5, 1.5, 5.5, 1).fall());
        add("06 house of brick, 1 kg", 1, 40, () -> Homes.house(BRICK, CONCRETE).found().blow(4.5, 1.5, 5.5, 1).fall());
        add("07 house of stone, 1 kg", 1, 40, () -> Homes.house(MASONRY, MASONRY).found().blow(4.5, 1.5, 5.5, 1).fall());
        add("08 house of brick, 6 of its wall", 0, 10, () -> Homes.house(BRICK, CONCRETE).found().take(9, 0, 0, 14, 3, 0).fall());
        add("09 five storeys, one post's foot", 0, 2, () -> Homes.posts().found().take(5, 0, 5, 5, 0, 5).fall());
        add("10 five storeys, four posts of a corner", 3, 50, () -> Homes.posts().found().take(0, 0, 0, 5, 2, 5).fall());
        add("11 five storeys, every post", 95, 100, () -> Homes.posts().found().take(0, 0, 0, 15, 0, 15).fall());
        add("12 tower, three blocks of its foot", 0, 1, () -> Homes.tower().found().take(2, 0, 0, 4, 0, 0).fall());
        add("13 tower, half its foot", 25, 100, () -> Homes.tower().found().take(0, 0, 0, 3, 2, 6).fall());
        add("14 bridge, an inner pier", 10, 35, () -> Homes.bridge().found().take(17, 0, 0, 18, 10, 6).fall());
        add("15a mast in a wind", 0, 0, () -> Homes.mast().found().wind(1, 0, 550).fall());
        add("15b mast, its foot", 100, 100, () -> Homes.mast().found().take(0, 0, 0, 0, 0, 0).fall());
        add("16a barn without braces, wind", 0, 100, () -> Homes.barn(false).found().wind(1, 0, 1240).fall());
        add("16b barn with braces, wind", 0, 5, () -> Homes.barn(true).found().wind(1, 0, 1240).fall());
        add("17a wall pushed across", 40, 100, () -> Homes.wall(false).found().wind(0, 1, 2000).fall());
        add("17b wall pushed along", 0, 0, () -> Homes.wall(false).found().wind(1, 0, 2000).fall());
        add("17c wall with ribs, across", 0, 50, () -> Homes.wall(true).found().wind(0, 1, 2000).fall());
        add("18 stair, an edge block", 0, 3.3, () -> Homes.stair().found().take(2, 2, 0, 2, 2, 0).fall());
        add("19a plate, an edge block", 0, 0, () -> Homes.plate().found().take(0, 4, 3, 0, 4, 3).fall());
        add("19b plate, its post", 100, 100, () -> Homes.plate().found().take(3, 0, 3, 3, 0, 3).fall());
        add("20a village house, a wall block", 0, 1, () -> Homes.village().found().take(2, 1, 0, 2, 1, 0).fall());
        add("20b village house, 1 kg", 10, 100, () -> Homes.village().found().blow(3.5, .5, 3.5, 1).fall());
        add("21 cottage, its front half", 5, 70, () -> Homes.cottage().found().take(0, 0, 0, 10, 3, 3).fall());
        add("22 flats, 12 m of the front", 0, 25, () -> Homes.flats(9).found().take(13, 0, 0, 24, 2, 0).fall());
        add("23 flats, a corner", 0, 35, () -> Homes.flats(9).found().take(0, 0, 0, 5, 2, 5).fall());
        add("24a impossible arm, an edge block", 0, 3.6, () -> Homes.arm().found().take(10, 8, 0, 10, 8, 0).fall());
        add("24b impossible roof, an edge block", 0, .3, () -> Homes.bigRoof().found().take(12, 4, 12, 12, 4, 12).fall());
        add("24c island, an edge block", 0, 1, () -> Homes.island().found().take(8, 23, 8, 8, 23, 8).fall());
        add("25 island, its arm cut", 2.7, 2.8, () -> Homes.island().found().take(9, 23, 4, 9, 23, 4).fall());
        add("26 tree, its trunk", 100, 100, () -> Homes.tree().found().take(0, 0, 0, 0, 0, 0).fall());
        add("27a cottage, 0.1 g", 0, 0, () -> Homes.cottage().found().shake(.1, 0).fall());
        add("27b five storeys, 0.1 g", 0, 0, () -> Homes.posts().found().shake(.1, 0).fall());
        add("27c cottage, 0.6 g", 0, 20, () -> Homes.cottage().found().shake(.6, 0).fall());
        add("27d five storeys, 0.6 g", 20, 100, () -> Homes.posts().found().shake(.6, 0).fall());
    }

    public static void main(String[] a) {
        Pattern p = Pattern.compile(a.length > 0 ? a[0] : ".");
        boolean draw = a.length > 1;
        Site.strength = Double.parseDouble(System.getProperty("strength", "1"));
        int good = 0, all = 0;
        System.out.println("building                                  blocks  taken blown  fell   share  expected   ok  by material  found ms  blow ms  fall ms rounds steps stuck worked");
        for (Scene c : ALL) if (p.matcher(c.name).find()) {
            Site s = c.run.get();
            boolean ok = s.share() >= c.least - 1e-9 && s.share() <= c.most + 1e-9;
            all++;
            if (ok) good++;
            System.out.println(String.format(Locale.ROOT, "%-42s %6d %5d %5d %5d %6.1f%% %4.0f-%3.0f%%  %s  %-11s %8.0f %8.0f %8.0f %4d %5d %3d %6d", c.name, s.size(), s.taken.size(), s.blown.size(), s.fell.size(), s.share(), c.least, c.most,
                ok ? "yes" : "NO ", s.proved ? "stands" : "as found", s.msProve, s.msBlow, s.msFall, s.s.rounds, s.s.newtons, s.s.stuck, s.s.worked));
            if (draw) for (int z : new int[]{0, 3, 5}) System.out.println("z=" + z + "\n" + s.slice('z', z));
        }
        System.out.println(good + " of " + all + " as expected");
    }
}
