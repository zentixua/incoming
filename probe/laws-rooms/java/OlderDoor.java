package ua.zentix.destruction.law;

import java.util.*;

/** {@link Older} behind the judge's door, as {@link Joined} has the law. */
public final class OlderDoor {
    public static Collection<int[]> lost(Town t, List<int[]> at, int[] take, int[] charge, double kg, double g, double fine) {
        if (charge == null || take != null) return Door.lost(t, at, take, charge, kg, g, fine);
        Stand s = Blown.stand(t, at);
        Older j = new Older(t, s, charge, kg, fine);
        s.blow(j.broken, j.px, j.pz);
        List<int[]> l = new ArrayList<>();
        for (int i = 0; i < s.n; i++) if (!s.here[i]) l.add(new int[]{s.x[i], s.y[i], s.z[i]});
        return l;
    }
}
