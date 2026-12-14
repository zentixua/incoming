package ua.zentix.incoming.probe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.SmokeGrid;
import ua.zentix.incoming.strike.WeaponType;

/**
 * The smoke probe's far gate reference (tools/smoke_probe): the Grad cap at 20 s seen from 500 m, as the exact closed-form
 * line integral of the cloud model's own Gaussians (the test the 29.11 eye grid failed, experiment E0). Writes
 * {@code tools/smoke_probe/reference/grad_cap_20s_500m.json} with {@code INCOMING_RECORD=1}; otherwise checks the recorded
 * file still matches the model (a model change shows here, and the reference is re-recorded with its reason).
 * <p>
 * Camera: on the ground plane 1.6 m up, 500 m south of the burst (calm standard air, so the cap rises straight), looking at
 * the cap's extinction-weighted centre. Profiles: horizontal (yaw) and vertical (pitch) through that centre, τ and the
 * opacity 1 − e^−τ, with full widths at half maximum in radians and in pixels of the 2560 × 1600 gate screen (70° vertical
 * field of view) and of the sandbox frame (1280 × 720, 70°).
 */
class GradCapReferenceTest {
    static final Path OUT = Path.of("..", "tools", "smoke_probe", "reference", "grad_cap_20s_500m.json");
    static final double AGE = 20, DISTANCE = 500, EYE = 1.6;
    static final int SAMPLES = 401;

    record Clump(double x, double y, double z, double sh, double sv, double km) {}

    /** Cap clumps of a Grad rocket's cloud at {@code t}: extinction × mass (m²) of soot, dust and drops, as E0 weighed them. */
    static List<Clump> cap(double t) {
        CloudModel model = new CloudModel(BlastSource.of(WeaponType.ROCKET, false), CloudModel.Air.STANDARD);
        float wd = SmokeGrid.dustAlbedo(0.6f);
        double dk = SmokeGrid.dustK(wd, wd, wd);
        List<Clump> cap = new ArrayList<>();
        model.blobs(t, new CloudModel.Blobs() {
            @Override
            public void blob(double x, double y, double z, double sh, double sv, double soot, double dust, double water, double kelvin, double rise) {
                double km = SmokeGrid.SOOT_K * soot + dk * dust + SmokeGrid.DROP_K * water;
                if (km > 0) cap.add(new Clump(x, y, z, sh, sv, km));
            }

            @Override
            public void ground(double x, double y, double z, double sh, double sv, double dust, double kelvin) {}

            @Override
            public void crushed(double x, double y, double z, double sh, double sv, double dust, double kelvin) {}

            @Override
            public void tube(double ax, double ay, double az, double sa, double dustA, double bx, double by, double bz, double sb, double dustB,
                             double kelvin, double rise) {}
        });
        return cap;
    }

    /**
     * Closed-form τ of axis-aligned Gaussians along the whole line through {@code o} with unit direction {@code d}: each clump
     * gives peak·√(2π/a)·exp(−(c − b²/a)/2) for the quadratic a·t² − 2b·t + c of its scaled distance (the cloud is far in front
     * of the eye, so the line and the ray agree).
     */
    static double tau(List<Clump> clumps, double ox, double oy, double oz, double dx, double dy, double dz) {
        double tau = 0;
        for (Clump b : clumps) {
            double ih = 1 / (b.sh * b.sh), iv = 1 / (b.sv * b.sv);
            double cx = b.x - ox, cy = b.y - oy, cz = b.z - oz;
            double a = dx * dx * ih + dy * dy * iv + dz * dz * ih;
            double bb = cx * dx * ih + cy * dy * iv + cz * dz * ih;
            double c = cx * cx * ih + cy * cy * iv + cz * cz * ih;
            double peak = b.km / (Math.pow(2 * Math.PI, 1.5) * b.sh * b.sh * b.sv);
            tau += peak * Math.sqrt(2 * Math.PI / a) * Math.exp(-0.5 * (c - bb * bb / a));
        }
        return tau;
    }

    /** Fine quadrature of the same field along the ray, for the closed form's own check. */
    static double tauQuadrature(List<Clump> clumps, double ox, double oy, double oz, double dx, double dy, double dz) {
        double tau = 0, step = 0.05;
        for (double t = DISTANCE - 300; t < DISTANCE + 300; t += step) {
            double x = ox + dx * t, y = oy + dy * t, z = oz + dz * t;
            for (Clump b : clumps) {
                double qx = (x - b.x) / b.sh, qy = (y - b.y) / b.sv, qz = (z - b.z) / b.sh;
                tau += b.km / (Math.pow(2 * Math.PI, 1.5) * b.sh * b.sh * b.sv) * Math.exp(-0.5 * (qx * qx + qy * qy + qz * qz)) * step;
            }
        }
        return tau;
    }

    static double fwhm(double[] a, double[] v) {
        double h = 0;
        for (double x : v) h = Math.max(h, x);
        h *= 0.5;
        int i = 0, j = v.length - 1;
        while (i < v.length && v[i] < h) i++;
        while (j >= 0 && v[j] < h) j--;
        if (i == 0 || j == v.length - 1) return a[v.length - 1] - a[0];
        double left = a[i - 1] + (a[i] - a[i - 1]) * (h - v[i - 1]) / (v[i] - v[i - 1]);
        double right = a[j] + (a[j + 1] - a[j]) * (v[j] - h) / (v[j] - v[j + 1]);
        return right - left;
    }

    static double pxPerRad(int height) {
        return height / 2.0 / Math.tan(Math.toRadians(35));
    }

    static String json() {
        List<Clump> cap = cap(AGE);
        assertTrue(!cap.isEmpty(), "the Grad cloud has a cap at 20 s");
        double w = 0, mx = 0, my = 0, mz = 0;
        for (Clump b : cap) {
            w += b.km;
            mx += b.km * b.x;
            my += b.km * b.y;
            mz += b.km * b.z;
        }
        mx /= w;
        my /= w;
        mz /= w;
        // eye 500 m south (+Z) of the burst at ground height + 1.6 m (clump y is relative to the burst point on the ground)
        double ox = mx, oy = EYE, oz = mz + DISTANCE;
        double fx = mx - ox, fy = my - oy, fz = mz - oz, fl = Math.sqrt(fx * fx + fy * fy + fz * fz);
        fx /= fl;
        fy /= fl;
        fz /= fl;
        double pitch0 = Math.asin(fy), yaw0 = Math.atan2(fx, -fz);
        double span = 0.25;
        double[] ang = new double[SAMPLES], th = new double[SAMPLES], tv = new double[SAMPLES], oh = new double[SAMPLES], ov = new double[SAMPLES];
        for (int s = 0; s < SAMPLES; s++) {
            double a = -span / 2 + span * s / (SAMPLES - 1);
            ang[s] = a;
            double yaw = yaw0 + a;
            th[s] = tau(cap, ox, oy, oz, Math.sin(yaw) * Math.cos(pitch0), Math.sin(pitch0), -Math.cos(yaw) * Math.cos(pitch0));
            double p = pitch0 + a;
            tv[s] = tau(cap, ox, oy, oz, Math.sin(yaw0) * Math.cos(p), Math.sin(p), -Math.cos(yaw0) * Math.cos(p));
            oh[s] = 1 - Math.exp(-th[s]);
            ov[s] = 1 - Math.exp(-tv[s]);
        }
        double peak = tau(cap, ox, oy, oz, fx, fy, fz);
        double quad = tauQuadrature(cap, ox, oy, oz, fx, fy, fz);
        assertEquals(quad, peak, 1e-3 * Math.max(peak, 1e-6) + 1e-9, "closed form equals quadrature at the centre");
        StringBuilder o = new StringBuilder("{\n");
        o.append("  \"what\": \"Grad (ROCKET) cap, age 20 s, calm standard air, eye 500 m south at 1.6 m; exact closed-form line integral of the 3.15.2 CloudModel Gaussians\",\n");
        o.append(String.format(Locale.ROOT, "  \"clumps\": %d,%n  \"centre_m\": [%.3f, %.3f, %.3f],%n  \"pitch_deg\": %.4f,%n", cap.size(), mx, my, mz, Math.toDegrees(pitch0)));
        o.append(String.format(Locale.ROOT, "  \"peak_tau\": %.6f,%n  \"peak_opacity\": %.6f,%n", peak, 1 - Math.exp(-peak)));
        double[][] widths = {{fwhm(ang, th), fwhm(ang, oh)}, {fwhm(ang, tv), fwhm(ang, ov)}};
        String[] axes = {"horizontal", "vertical"};
        for (int k = 0; k < 2; k++) {
            o.append(String.format(Locale.ROOT, "  \"%s\": {\"fwhm_tau_rad\": %.6f, \"fwhm_opacity_rad\": %.6f, \"fwhm_tau_m\": %.3f, "
                            + "\"fwhm_opacity_px_gate\": %.2f, \"fwhm_opacity_px_sandbox\": %.2f},%n", axes[k], widths[k][0], widths[k][1],
                    widths[k][0] * DISTANCE, widths[k][1] * pxPerRad(1600), widths[k][1] * pxPerRad(720)));
        }
        o.append("  \"angle_rad\": [");
        for (int s = 0; s < SAMPLES; s++) o.append(s == 0 ? "" : ", ").append(String.format(Locale.ROOT, "%.5f", ang[s]));
        o.append("],\n  \"tau_horizontal\": [");
        for (int s = 0; s < SAMPLES; s++) o.append(s == 0 ? "" : ", ").append(String.format(Locale.ROOT, "%.6g", th[s]));
        o.append("],\n  \"tau_vertical\": [");
        for (int s = 0; s < SAMPLES; s++) o.append(s == 0 ? "" : ", ").append(String.format(Locale.ROOT, "%.6g", tv[s]));
        o.append("]\n}\n");
        return o.toString();
    }

    @Test
    void gradCapReference() throws IOException {
        String now = json();
        if (System.getenv("INCOMING_RECORD") != null) {
            Files.createDirectories(OUT.getParent());
            Files.writeString(OUT, now);
            return;
        }
        assertTrue(Files.exists(OUT), "record the reference: INCOMING_RECORD=1 ./gradlew test --tests '*GradCapReferenceTest'");
        assertEquals(Files.readString(OUT), now, "the 3.15.2 cloud model changed: re-record the far-gate reference and say why in the PR");
    }
}
