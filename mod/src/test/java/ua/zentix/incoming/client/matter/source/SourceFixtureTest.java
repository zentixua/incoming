package ua.zentix.incoming.client.matter.source;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.nuclear.model.FuelPool;
import ua.zentix.incoming.warhead.BuriedBlast;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Sources of four strikes on turf, sand and stone for {@code tools/matter_lab/sources.py}, which runs them in the solver outside the game
 * and checks its own reading of them against the numbers here ({@code "check"}). The file is this code's: it fails when a law moves
 * without the file ({@code INCOMING_RECORD=1} in the environment rewrites it).
 */
class SourceFixtureTest {
    static final Path FIXTURE = Path.of("../tools/matter_lab/sources.json");
    private static final double[] CUTS = {0, 0.1, 0.5, 2, 60};

    static String json() {
        StringBuilder b = new StringBuilder("{\n");
        double tnt = BlastSource.Explosive.TNT.freeCarbon(), rdx = BlastSource.Explosive.RDX.freeCarbon();
        for (Ground g : List.of(Ground.TURF, Ground.SAND, Ground.STONE)) {
            // impact speeds, angles, charges and fuel of the weapons' passports (WeaponSpec)
            add(b, "grad", g, Burst.of(Charge.bare(6.4, tnt), g, 0, 337 * cos(62), -337 * sin(62), 0, 11));
            add(b, "shahed", g, Burst.of(new Charge(50, tnt, FuelPool.Fuel.PETROL, 30), g, 0, 99 * cos(60), -99 * sin(60), 0, 12));
            add(b, "missile", g, Burst.of(new Charge(150, rdx, FuelPool.Fuel.JP10, 275), g, 0, 250 * cos(45), -250 * sin(45), 0, 13));
            add(b, "buster", g, Buried.of(new BuriedBlast(2423, g == Ground.STONE ? 6 : 10), tnt, g, Math.PI * 0.16, 14));
        }
        return b.replace(b.length() - 2, b.length(), "\n}\n").toString();
    }

    private static double cos(double deg) {
        return Math.cos(Math.toRadians(deg));
    }

    private static double sin(double deg) {
        return Math.sin(Math.toRadians(deg));
    }

    private static void add(StringBuilder b, String weapon, Ground g, MatterSource s) {
        b.append("\"").append(weapon).append(' ').append(g.name().toLowerCase(Locale.ROOT)).append("\": {\"dust\": ")
                .append(row(g.matter.r, g.matter.g, g.matter.b)).append(",\n \"emitters\": [\n");
        for (Emitter e : s.emitters()) {
            b.append("  {\"total\": ").append(row(e.total())).append(", \"uneven\": ").append(num(e.uneven())).append(", \"seed\": ").append(e.seed())
                    .append(", \"kind\": \"").append(e.keys().getFirst().shape().kind()).append("\", \"keys\": [");
            for (Emitter.Key k : e.keys()) {
                Shape p = k.shape();
                b.append(row(k.age(), k.share(), p.x(), p.y(), p.z(), p.ax(), p.ay(), p.az(), p.radius(), p.inner(), p.height())).append(", ");
            }
            b.setLength(b.length() - 2);
            b.append("]},\n");
        }
        b.setLength(b.length() - 2);
        GroundWave w = s.wave();
        int k = g.ordinal();
        b.append("],\n \"wave\": {\"r\": ").append(row(w.r())).append(",\n  \"arrival\": ").append(row(w.arrival())).append(",\n  \"duration\": ")
                .append(row(w.duration())).append(",\n  \"top\": ").append(row(w.top())).append(",\n  \"fine\": ").append(row(w.fine()[k]))
                .append(",\n  \"coarse\": ").append(row(w.coarse()[k])).append("},\n \"check\": {\"cuts\": ").append(row(CUTS)).append(", \"released\": [");
        for (int i = 1; i < CUTS.length; i++) b.append(i > 1 ? ", " : "").append(row(s.released(CUTS[i - 1], CUTS[i])));
        Amounts wave = w.total(g);
        b.append("], \"wave\": ").append(row(wave.fine(), wave.coarse())).append(", \"weights\": ")
                .append(row(Unevenness.weight(0.5, 12, 0.6, 0.48, 0.64), Unevenness.weight(0.5, 13, -0.6, 0, 0.8), Unevenness.ground(0.6, 11, 31.3, -12.7))).append("}},\n");
    }

    private static String row(Amounts a) {
        return row(a.soot(), a.fine(), a.coarse(), a.mist(), a.grains(), a.heat(), a.gas(), a.pushX(), a.pushY(), a.pushZ(), a.outward());
    }

    private static String row(double... v) {
        StringBuilder b = new StringBuilder("[");
        for (int i = 0; i < v.length; i++) b.append(i > 0 ? "," : "").append(num(v[i]));
        return b.append("]").toString();
    }

    /** Five digits; the last place of a sine differs between machines, five digits do not. */
    private static String num(double v) {
        if (Math.abs(v) < 1e-9) return "0";
        return String.valueOf(Double.parseDouble(String.format(Locale.ROOT, "%.5g", v)));
    }

    @Test
    void fixtureIsTheJavaLaw() throws IOException {
        String now = json();
        if (System.getenv("INCOMING_RECORD") != null) Files.writeString(FIXTURE, now);
        assertEquals(now, Files.readString(FIXTURE), "tools/matter_lab/sources.json is this package's: rewrite it with INCOMING_RECORD=1");
    }
}
