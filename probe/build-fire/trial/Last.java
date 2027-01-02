package ua.zentix.fire.law;
/** What still burns of the lab's wooden house long after: by seed, how long its last flame lived and what it was. args: seeds, seconds after which one is told of, seconds at most. */
final class Last { public static void main(String[] a) { int n = Integer.parseInt(a[0]), from = Integer.parseInt(a[1]), most = Integer.parseInt(a[2]); int[] ends = new int[n];
    java.util.stream.IntStream.range(0, n).parallel().forEach(s -> { Lot l = Course.house(); Fire f = l.start(s * 7919L + 1, 72); for (int x = 1; x < 3; x++) f.light(x, 1, Course.WIDE - 2, 0); int t = 0;
      while (t < most && (t < 60 || l.burning() > 0)) { f.step(1); if (++t == from) for (Cell c : f.cells()) if (c.stage() == Cell.Stage.BURNS) System.out.println("seed " + s + " at " + t + ": " + c.x + " " + c.y + " " + c.z + " " + c); } ends[s] = t; });
    java.util.Arrays.sort(ends); System.out.println("last flame out after s: half " + ends[n / 2] + ", 9 of 10 " + ends[n * 9 / 10] + ", 99 of 100 " + ends[n * 99 / 100] + ", all " + ends[n - 1]); } }
