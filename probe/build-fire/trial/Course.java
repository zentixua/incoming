package ua.zentix.fire.law;
/** The course of the lab's wooden house (FireScene, the one the owner has seen) in the mean of many seeds, nothing falls: blocks that burn and that are left by the half minute. args: seeds, seconds. */
final class Course { static final int LONG = 11, WIDE = 7, HIGH = 4;
  static Lot house() { Lot l = new Lot(); for (int x = 0; x < LONG; x++) for (int z = 0; z < WIDE; z++) { boolean ex = x == 0 || x == LONG - 1, ez = z == 0 || z == WIDE - 1, post = ez && (ex || x == LONG / 2); l.put(x, 0, z, Stuff.BOARDS);
      for (int y = 0; y < HIGH && (ex || ez); y++) { boolean window = y > 0 && y < 3 && (ez && x % 5 >= 2 && x % 5 <= 3 || ex && z == WIDE / 2), door = z == 0 && x == 7 && y < 2; if (!window && !door) l.put(x, y + 1, z, post ? Stuff.LOG : Stuff.BOARDS); }
      l.put(x, HIGH + 1, z, ez ? Stuff.LOG : Stuff.BOARDS); l.put(x, HIGH + 2 + Math.min(z, WIDE - 1 - z), z, z != WIDE / 2 ? Stuff.BOARDS : Stuff.LOG); }
    for (int x = 1; x < 3; x++) l.put(x, 1, WIDE - 2, Stuff.CLOTH); l.put(LONG - 2, 1, WIDE - 2, Stuff.BOARDS); return l; }
  public static void main(String[] a) { int n = Integer.parseInt(a[0]); double end = Double.parseDouble(a[1]); int m = (int) (end / 30); java.util.concurrent.atomic.AtomicIntegerArray burn = new java.util.concurrent.atomic.AtomicIntegerArray(m + 1), left = new java.util.concurrent.atomic.AtomicIntegerArray(m + 1);
    java.util.stream.IntStream.range(0, n).parallel().forEach(s -> { Lot l = house(); Fire f = l.start(s * 7919L + 1, 72); for (int x = 1; x < 3; x++) f.light(x, 1, WIDE - 2, 0);
      for (int t = 1; t <= m * 30; t++) { f.step(1); if (t % 30 == 0) { burn.addAndGet(t / 30, l.burning()); left.addAndGet(t / 30, l.fuel()); } } });
    for (int i = 1; i <= m; i++) System.out.printf("%d:%02d %d/%d%s", i / 2, i % 2 * 30, burn.get(i) / n, left.get(i) / n, i % 10 == 0 ? "\n" : " | "); } }
