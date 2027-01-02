import java.util.*;

/**
 * S37, the half that had no trace: a shot in the next room, with a silencer and without, through a wall, through a door, from far. Only *Hear*: the gas a cause puts out presses as its rate changes, p = (dm/dt)' / 4 pi r; it goes every way there is,
 * each with its delay; a wall lets by what its weight cannot hold, 1 / (1 + i w m / 2 rho c), the mass law; a door gives on what falls on its opening; an ear gets the sum. No kind of sound, no radius, no file.
 */
final class Shot {
    static final double C = 343, RHO = 1.2, DT = 2e-5;
    static final int N = 1 << 15;

    record Way(String name, double metres, double strength, double wall) {}

    /** Gas let out over some time: the rate rises and falls as a sine squared. */
    static double[] pulse(double kg, double over) { double[] p = new double[N]; for (int i = 0; i * DT < over; i++) { double w = 2 * Math.PI / over; p[i] = kg / over * w * Math.sin(w * i * DT) / (4 * Math.PI); } return p; }

    static void fft(double[] re, double[] im, boolean back) {
        for (int i = 1, j = 0; i < N; i++) { int b = N >> 1; for (; (j & b) != 0; b >>= 1) j ^= b; j ^= b; if (i < j) { double t = re[i]; re[i] = re[j]; re[j] = t; t = im[i]; im[i] = im[j]; im[j] = t; } }
        for (int l = 2; l <= N; l <<= 1) { double a = 2 * Math.PI / l * (back ? 1 : -1); for (int i = 0; i < N; i += l) for (int k = 0; k < l / 2; k++) { double c = Math.cos(a * k), s = Math.sin(a * k); int u = i + k, v = u + l / 2; double x = re[v] * c - im[v] * s, y = re[v] * s + im[v] * c; re[v] = re[u] - x; im[v] = im[u] - y; re[u] += x; im[u] += y; } }
        if (back) for (int i = 0; i < N; i++) { re[i] /= N; im[i] /= N; }
    }

    /** What an ear gets by these ways: loudest dB, where the middle of its power lies in Hz, when it begins. */
    static String hear(double[] src, List<Way> ways) {
        double[] sr = src.clone(), si = new double[N], re = new double[N], im = new double[N];
        fft(sr, si, false);
        double first = ways.stream().mapToDouble(w -> w.metres / C).min().orElse(0);
        for (Way w : ways) for (int i = 0; i < N; i++) {
            double f = (i <= N / 2 ? i : i - N) / (N * DT), o = 2 * Math.PI * f, late = -o * (w.metres / C - first), a = o * w.wall / (2 * RHO * C), g = w.strength / (1 + a * a), x = g * (Math.cos(late) + a * Math.sin(late)), y = g * (Math.sin(late) - a * Math.cos(late));
            re[i] += sr[i] * x - si[i] * y; im[i] += sr[i] * y + si[i] * x;
        }
        double all = 0, mid = 0;
        for (int i = 1; i < N / 2; i++) { double e = re[i] * re[i] + im[i] * im[i]; all += e; mid += e * i / (N * DT); }
        fft(re, im, true);
        double top = 0; for (double v : re) top = Math.max(top, Math.abs(v));
        return String.format(Locale.ROOT, "%4.0f dB, middle of its power at %5.0f Hz, begins after %5.1f ms", 20 * Math.log10(top / 2e-5), mid / all, first * 1e3);
    }

    public static void main(String[] a) {
        // 1.5 g of powder gas; 3 m to a wall or a door of 2 m2, 3 m on to the ear. Kilograms a square metre: brick of .25 m 450, boards of .04 m 30
        double door = Math.sqrt(2 / (2 * Math.PI)) / 3 / 3;
        LinkedHashMap<String, List<Way>> ears = new LinkedHashMap<>();
        ears.put("in the same room, 6 m", List.of(new Way("", 6, 1 / 6., 0)));
        ears.put("behind a brick wall, door shut", List.of(new Way("", 6, 1 / 6., 450)));
        ears.put("behind boards", List.of(new Way("", 6, 1 / 6., 30)));
        ears.put("brick wall, the door open, round by it", List.of(new Way("", 6, 1 / 6., 450), new Way("", 7.5, door, 0)));
        ears.put("in the street, 500 m", List.of(new Way("", 500, 1 / 500., 0)));
        for (double over : new double[]{1e-3, 5e-3, 2e-2}) {
            System.out.println(over < .002 ? "a shot: 1.5 g of gas in 1 ms" : "with a silencer: the same gas let out in " + Math.round(over * 1e3) + " ms (how long is the mod's number)");
            double[] p = pulse(1.5e-3, over);
            ears.forEach((n, w) -> System.out.printf("   %-40s %s%n", n, hear(p, w)));
        }
    }
}
