package ua.zentix.laws.trial;
import ua.zentix.laws.core.*;
import ua.zentix.laws.here.*;
import java.util.*;
/** In which order the steps of a run were done: tick and what came. Args: rule, seed, how many, scene. */
final class Order {
    public static void main(String[] a) {
        Scene s = Scene.of(Integer.parseInt(a[3]), 0, 0);
        List<String> l = new ArrayList<>();
        Laws told = new Watched(q -> { }, q -> { Map<String, Integer> n = new TreeMap<>(); for (Laws.Mail m : q.mail) n.merge(Here.what(m) + " " + m.deed(), 1, Integer::sum); l.add(q.tick + " " + n); });
        int seed = Integer.parseInt(a[1]);
        Engine e = new Engine(told, Wait.Rule.valueOf(a[0])); e.chance = new Random(seed); e.latest = true;
        Game g = new Game(s, new Game.Ways(seed, 20, 20, 0, 0, 1 << 30, true), told, e, new Drive());
        Runs.mixed(g, new Random(seed), 30);
        for (String q : l.subList(0, Math.min(l.size(), Integer.parseInt(a[2])))) System.out.println(q);
    }
}
