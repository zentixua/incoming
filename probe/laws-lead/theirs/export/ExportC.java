package ua.zentix.destruction.law;
import java.util.*;
/** Road C's committed cases as plain text; wind, pushes and cuts of more than one box are left out, the door knows none. */
final class ExportC {
    public static void main(String[] a) {
        for (Cases.Case c : Cases.LIST) {
            String cause = c.event() instanceof Cases.Take k && k.boxes().length == 1 ? "take " + box(k.boxes()[0]) : c.event() instanceof Cases.Charge q ? "charge " + q.kg() + " " + box(q.x(), q.y(), q.z()) : c.event() instanceof Cases.Shake s ? "shake " + s.g() : null;
            if (cause == null) continue;
            int[][] b = Run.blocks(c.town());
            System.out.println("CASE|C" + c.id() + " " + c.name() + "|" + cause + "|" + String.join("/", Arrays.stream(c.wants()).map(w -> box(w.box()) + " " + w.lo() + " " + w.hi()).toList()));
            StringBuilder s = new StringBuilder();
            for (int i = 0; i < b[0].length; i++) s.append(b[0][i]).append(' ').append(b[1][i]).append(' ').append(b[2][i]).append(' ').append(c.town().at(b[0][i], b[1][i], b[2][i]).name()).append(';');
            System.out.println(s);
        }
    }
    static String box(int... b) { return Arrays.stream(b).mapToObj(Integer::toString).reduce((x, y) -> x + " " + y).get(); }
}
