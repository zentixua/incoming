package ua.zentix.destruction.law;
import java.util.*;
/** Are there numbers next to nothing, which a processor is slow with? By known case. */
final class Tiny {
    public static void main(String[] a) {
        Solid.strength = .4;
        for (Object[] o : Quick.all()) {
            Town t = (Town) o[1]; int[] c = (int[]) o[2];
            List<int[]> at = Trial.blocks(t); if (at.size() > 3000) continue;
            Quick p = new Quick(t, at, .8);
            for (int[] b : Trial.blocks(t, c[0], c[1], c[2], c[3], c[4], c[5])) p.s.take(p.s.at(b[0], b[1], b[2]));
            Light f = new Light(p);
            for (int k = 0; k < 6000; k++) { if (k % 50 == 0) f.release(); f.step(); }
            int[] n = new int[3];
            for (float[] v : f.v) for (float x : v) if (x != 0 && Math.abs(x) < 1e-34) n[0]++;
            for (float[][] w : f.o) for (float[] v : w) for (float x : v) if (x != 0 && Math.abs(x) < 1e-34) n[1]++;
            for (float[] v : f.q) for (float x : v) if (x != 0 && Math.abs(x) < 1e-34) n[2]++;
            System.out.println(o[0] + ": cells " + f.cells + ", edges and holds " + f.odd.length + ", next to nothing: speeds " + n[0] + ", forces " + n[1] + ", places " + n[2] + "; runs " + Arrays.toString(f.runs()) );
        }
    }
}
