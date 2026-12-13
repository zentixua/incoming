package ua.zentix.incoming.client.fx.smoke;

import ua.zentix.incoming.client.fx.probe.PuffLedger;
import ua.zentix.incoming.nuclear.model.DustModel;

/**
 * Read-only bridge from a conventional cloud model to the smoke matter probe's seed ({@code docs/design/smoke-matter.md}
 * section 4): the cap's extinction at the seed age, its place and spread, and the skirt's dust. Used only with the probe
 * switch on; changes nothing in the model.
 */
public final class ProbeSeeds {
    private ProbeSeeds() {}

    /** Share of the skirt's dust extinction that is fine (stays aloft for minutes), the rest coarse (settles in 1-2 min); est. */
    static final double SKIRT_FINE = 0.4;

    /** Seed age, s: the cloud's apex (its rise below 1 m/s), at least 2 s, at most 60 s. */
    public static double seedAge(CloudModel m) {
        double t = 2;
        while (t < 60 && m.rise(t) > 1) t += 0.25;
        return t;
    }

    /**
     * The probe seed of model {@code m} (ready) born at motion tick {@code born} + seed age, at blast point (x, y, z) over
     * floor {@code floor}; game time at the seed tick {@code gameAtSeed}.
     */
    public static PuffLedger.Seed seed(long id, CloudModel m, long born, long gameAtSeed, double x, double y, double z, double floor) {
        double ts = seedAge(m);
        long seedTick = born + Math.round(ts * 20);
        double capSoot = CloudModel.SOOT_K * m.soot, capFine = DustModel.K_MIX * m.capDust(ts);
        double skirt = DustModel.K_MIX * (m.ground().total + m.crushed().total);
        double radius = Math.max(4, m.radius(Math.min(ts, 1)));
        return PuffLedger.conventional(id, seedTick, gameAtSeed, floor, x + m.driftX(ts), y + m.height(ts), z + m.driftZ(ts), m.sigmaH(ts),
                m.sigmaV(ts), m.rise(ts), capSoot, capFine, skirt * SKIRT_FINE, skirt * (1 - SKIRT_FINE), radius);
    }

    /** The cap's sigma_h at the seed age (handover resolvability). */
    public static double capSigma(CloudModel m) {
        return m.sigmaH(seedAge(m));
    }

    /**
     * {@code out} with every soot and dust amount times {@code keep} (water, condensation and spray stay: the seed
     * carries none of them): the young cloud's share while the probe's
     * puffs take its matter ({@code Handover}); {@code out} itself at keep 1 (always with the probe off).
     */
    public static SmokeGrid.Sink faded(SmokeGrid.Sink out, double keep) {
        if (keep >= 1) return out;
        double k = Math.max(0, keep);
        return new SmokeGrid.Sink() {
            @Override
            public void slot(int id) {
                out.slot(id);
            }

            @Override
            public void part() {
                out.part();
            }

            @Override
            public void hero(boolean part) {
                out.hero(part);
            }

            @Override
            public void segment(double x, double y, double z, double ax, double ay, double az, double sh, double sv, double soot, double dust,
                                double water, float dustR, float dustG, float dustB, double kelvin, double rise) {
                out.segment(x, y, z, ax, ay, az, sh, sv, soot * k, dust * k, water, dustR, dustG, dustB, kelvin, rise);
            }

            @Override
            public void segment(double x, double y, double z, double ax, double ay, double az, double sh, double sv, double taper, double soot,
                                double dust, double water, float dustR, float dustG, float dustB, double kelvin, double rise) {
                out.segment(x, y, z, ax, ay, az, sh, sv, taper, soot * k, dust * k, water, dustR, dustG, dustB, kelvin, rise);
            }

            @Override
            public void strip(double ax, double ay, double az, double sha, double sva, double sootA, double dustA, double bx, double by, double bz,
                              double shb, double svb, double sootB, double dustB, float albedoR, float albedoG, float albedoB, double kelvin,
                              double rise, double alongA, double alongB, double ageA, double ageB) {
                out.strip(ax, ay, az, sha, sva, sootA * k, dustA * k, bx, by, bz, shb, svb, sootB * k, dustB * k, albedoR, albedoG, albedoB, kelvin, rise,
                        alongA, alongB, ageA, ageB);
            }

            @Override
            public void blob(double x, double y, double z, double sh, double sv, double soot, double dust, double water, float dustR, float dustG,
                             float dustB, double kelvin, double rise) {
                out.blob(x, y, z, sh, sv, soot * k, dust * k, water, dustR, dustG, dustB, kelvin, rise);
            }
        };
    }
}
