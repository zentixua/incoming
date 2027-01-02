package ua.zentix.destruction.law;
import java.util.*;
/** {@link Joined} as the judge's door, for {@link Theirs}. */
final class JoinedDoor implements Twenty.Law { @Override public Collection<int[]> lost(Town t, List<int[]> at, int[] take, int[] charge, double kg, double g, double fine) { return Joined.lost(t, at, take, charge, kg, g, fine); } }
