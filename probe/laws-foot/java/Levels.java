package ua.zentix.destruction.law;

import java.util.*;

/** What is left of one of the real cases, level by level from above: # stands, x gone, o pane, _ taken. Levels <case> <from y> <to y> [x to] [z to]. */
final class Levels {
    public static void main(String[] a) {
        for (Real.Case c : Real.cases()) if (c.id().equals(a[0])) {
            List<int[]> at = Real.blocks(c.town());
            Set<Long> gone = Exam.lost(c.town(), at, c.event());
            int w = a.length > 3 ? Integer.parseInt(a[3]) : 24, d = a.length > 4 ? Integer.parseInt(a[4]) : 18;
            for (int z = 0; z <= d; z++) {
                StringBuilder s = new StringBuilder();
                for (int y = Integer.parseInt(a[1]); y <= Integer.parseInt(a[2]); y++) {
                    for (int x = 0; x <= w; x++) {
                        int[] p = {x, y, z};
                        s.append(!c.town().at(x, y, z).solid() && c.town().at(x, y, z) != Real.G ? '.' : gone.contains(Town.key(x, y, z)) ? 'x' : c.event() instanceof Real.Take t && Arrays.stream(t.boxes()).anyMatch(q -> Real.in(q, p)) ? '_' : c.town().at(x, y, z) == Real.G ? 'o' : '#');
                    }
                    s.append("  ");
                }
                System.out.println(s);
            }
        }
    }
}
