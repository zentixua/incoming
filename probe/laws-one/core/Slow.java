import java.util.*;

/** By the engineer of the eighth round. A slow step runs from 100 to 300 and what it gives comes at 300; a quick neighbour waits for it. To which tick does land in a slow step count as come: its end, or the tick before? */
public final class Slow {
    public static void main(String[] a) {
        for (int counts : new int[]{300, 299}) {
            Set<Long> ends = new HashSet<>();
            for (int k = 0; k < 2000; k++) {
                Random r = new Random(k);
                int slow = 100, quick = 290, world = 290;
                long h = 1;
                while (quick < 320 || slow < 300) {
                    int q = r.nextInt(3);
                    if (q == 0 && world < 320) world++;
                    else if (q == 1 && slow == 100 && world >= 300 && r.nextInt(5) == 0) slow = 300;
                    else if (q == 2 && quick < world && quick < 320 && (slow == 300 ? 9999 : counts) >= quick) { h = h * 31 + quick + (slow == 300 && quick >= 300 ? 77 : 0); quick++; }
                }
                ends.add(h);
            }
            System.out.println("land in a slow step to 300 counted as come to " + counts + ": 2000 orders of work, " + ends.size() + " ends");
        }
    }
}
