package ua.zentix.destruction.law;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.stream.*;
/** More charge, less ruin: T2's blast scenes at twenty charges, what the push takes worked once and kept in a file, then the solid alone on it. So a rule of the solid is tried in seconds. Args: file, seeds. */
final class Backs {
    public static void main(String[] a) throws Exception {
        Path f = Path.of(a[0]);
        List<String> seeds = List.of(a).subList(1, a.length);
        int n = 20;
        List<Mark.Scene> sc = new ArrayList<>();
        for (String s : seeds) sc.addAll(Mark.scenes(Long.decode("0x" + s)));
        long[][][] kept;
        if (Files.exists(f)) try (ObjectInputStream i = new ObjectInputStream(new BufferedInputStream(Files.newInputStream(f)))) { kept = (long[][][]) i.readObject(); }
        else {
            kept = IntStream.range(0, sc.size() * n).parallel().mapToObj(k -> { Mark.Scene q = sc.get(k / n); Stand s = Blown.stand(q.town(), q.at()); Blown b = new Blown(q.town(), s, q.charge(), Math.pow(19, (k % n + .5) / n), 1);
                long[] br = new long[s.n]; for (int i = 0; i < s.n; i++) br[i] = b.broken[i] ? 1 : 0; return new long[][]{br, b.px.force, b.px.blow, b.pz.force, b.pz.blow}; }).toArray(long[][][]::new);
            try (ObjectOutputStream o = new ObjectOutputStream(new BufferedOutputStream(Files.newOutputStream(f)))) { o.writeObject(kept); }
        }
        int[] lost = IntStream.range(0, kept.length).parallel().map(k -> { Mark.Scene q = sc.get(k / n); Stand s = Blown.stand(q.town(), q.at()); boolean[] br = new boolean[s.n]; for (int i = 0; i < s.n; i++) br[i] = kept[k][0][i] != 0;
            Stand.Push x = new Stand.Push(s.n, true, true), z = new Stand.Push(s.n, false, true); System.arraycopy(kept[k][1], 0, x.force, 0, s.n); System.arraycopy(kept[k][2], 0, x.blow, 0, s.n); System.arraycopy(kept[k][3], 0, z.force, 0, s.n); System.arraycopy(kept[k][4], 0, z.blow, 0, s.n);
            s.blow(br, x, z); return s.lost(); }).toArray();
        int out = 0, far = 0;
        for (int s = 0; s < sc.size(); s++) {
            int[] l = Arrays.copyOfRange(lost, s * n, s * n + n);
            int most = 0; boolean o = false, w = false;
            for (int i = 0; i < n; i++) for (int j = i + 1; j < n; j++) { int d = l[i] - l[j]; most = Math.max(most, d); o |= d > Math.max(20, .1 * l[i]); w |= d > Math.max(20, .25 * l[i]); }
            if (o) { out++; System.out.println("  " + seeds.get(s / 16) + " " + sc.get(s).name() + " back " + most + " | " + Arrays.toString(l)); }
            if (w) far++;
        }
        System.out.println(out + " of " + sc.size() + " rows go back by a tenth, " + far + " by a quarter; blocks lost in all " + Arrays.stream(lost).asLongStream().sum());
    }
}
