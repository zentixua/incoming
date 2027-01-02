package ua.zentix.fire.law;
import java.util.*;
/** The two promises of the game's tests, without the game: four logs saved and come back burn on; a fire in a world whose law has burnt before is the same fire. */
final class Back {
  static String rows(Lot l) { StringBuilder b = new StringBuilder(); for (int x = 1; x < 5; x++) { Cell c = l.fire.at(x, 0, 0); b.append(c == null ? " -" : String.format(" %s %.2f (%.2f, cover %.2f, on %.0f)", c.stage(), c.strength(), c.fuel, c.outer, c.on)); } return b.toString(); }
  static List<String> room(Lot l, double until) { List<String> seen = new ArrayList<>(); for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) for (int y = 0; y < 5; y++) l.put(x, y, z, x % 4 == 0 || z % 4 == 0 || y == 4 ? y == 2 ? Stuff.GLASS : Stuff.BOARDS : Stuff.AIR); l.fire.light(0, 1, 2, 0);
    for (int i = 0; i < until; i++) { for (int k = 0; k < 12; k++) l.fire.step(.5); StringBuilder b = new StringBuilder(); for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) for (int y = 0; y < 5; y++) { Cell c = l.fire.at(x, y, z); b.append(l.get(x, y, z) == Stuff.AIR ? ' ' : c != null && c.stage() == Cell.Stage.BURNS ? '*' : '#'); } seen.add(b.toString()); }
    for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) for (int y = 0; y < 5; y++) l.put(x, y, z, Stuff.AIR); for (int k = 0; k < 12; k++) l.fire.step(.5); return seen; }
  public static void main(String[] a) { Lot l = new Lot(); for (int x = 1; x < 5; x++) l.put(x, 0, 0, Stuff.LOG); l.start(1, 72); for (int x = 1; x < 5; x++) l.fire.light(x, 0, 0, 0); double t = 0;
    for (; t < 900; t += .5) { l.fire.step(.5); if (t % 60 == 0) System.out.println(t + rows(l)); if (l.fire.at(1, 0, 0).strength() < .8 && l.fire.at(2, 0, 0).strength() < .8) break; } System.out.println("saved at " + t + rows(l));
    var s = l.fire.cells().stream().map(Cell::saved).toList(); l.start(1, 72); s.forEach(l.fire::put); for (double u = 0; u < 200; u += .5) { l.fire.step(.5); if (u % 20 == 0) System.out.println(u + rows(l)); }
    Lot r = new Lot(); r.start(1, 72); for (int k = 0; k < 12; k++) r.fire.step(.5); var one = room(r, 50); var two = room(r, 50); for (int i = 0; i < 50; i++) if (!one.get(i).equals(two.get(i))) { System.out.println("other after " + 6 * (i + 1) + "\n" + one.get(i) + "\n" + two.get(i)); return; } System.out.println("the same both times"); } }
