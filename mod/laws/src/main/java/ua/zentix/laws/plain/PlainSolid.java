package ua.zentix.laws.plain;

import ua.zentix.destruction.law.Break;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.laws.seam.Building;
import ua.zentix.laws.seam.Solid;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** A wall breaks by {@link Break}; what is joined to the ground by any way at all stands. */
public final class PlainSolid implements Solid {
    private static final int[][] D = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    private record P(int x, int y, int z) {}

    @Override public Answer ask(Building b, boolean[] gone, boolean[] taken, List<Press> presses) {
        int n = b.size();
        Map<P, Integer> at = new HashMap<>();
        for (int i = 0; i < n; i++) at.put(new P(b.x()[i], b.y()[i], b.z()[i]), i);
        Cells now = (x, y, z) -> { Integer i = at.get(new P(x, y, z)); return i != null && gone[i] ? Stuff.AIR : b.found().at(x, y, z); };
        Goes[] goes = new Goes[n];
        Arrays.fill(goes, Goes.STANDS);
        double[][] v = new double[3][n];
        for (Press p : presses) {
            int i = p.block(), way = p.face() ^ 1;
            if (gone[i] || taken[i]) continue;
            long a = Break.press(now, b.x()[i], b.y()[i], b.z()[i], p.peak(), p.push(), way);
            if (!Break.breaks(a)) continue;
            goes[i] = Goes.BREAKS;
            for (int k = 0; k < 3; k++) v[k][i] += D[way][k] * Break.speed(a);
        }
        boolean[] holds = new boolean[n];
        ArrayDeque<Integer> q = new ArrayDeque<>();
        for (int i = 0; i < n; i++) if (here(i, gone, taken, goes)) for (int[] d : D) { P p = new P(b.x()[i] + d[0], b.y()[i] + d[1], b.z()[i] + d[2]); if (!holds[i] && !at.containsKey(p) && b.found().at(p.x, p.y, p.z).solid()) { holds[i] = true; q.add(i); } }
        while (!q.isEmpty()) { int i = q.poll(); for (int[] d : D) { Integer j = at.get(new P(b.x()[i] + d[0], b.y()[i] + d[1], b.z()[i] + d[2])); if (j != null && !holds[j] && here(j, gone, taken, goes)) { holds[j] = true; q.add(j); } } }
        for (int i = 0; i < n; i++) if (here(i, gone, taken, goes) && !holds[i]) goes[i] = Goes.FALLS;
        return new Answer(goes, v[0], v[1], v[2]);
    }
    private static boolean here(int i, boolean[] gone, boolean[] taken, Goes[] goes) { return !gone[i] && !taken[i] && goes[i] == Goes.STANDS; }
}
