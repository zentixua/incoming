package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.smoke.SmokeGrid;
import ua.zentix.incoming.client.fx.smoke.SmokePreparation;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

class StreetVeilProbe {
    @Test
    void print() {
        for (double distance : new double[]{120, 200}) for (double ago : new double[]{0, 40}) for (String off : new String[]{"", "soft", "noground"}) { boolean free = false; 
            double now = 1000;
            List<SmokeGrid.Source> sources = MatureRaidJitterTest.raid(150, now, ago, 0, 1);
            if (!off.isEmpty()) {
                double k = off.equals("soft") ? ua.zentix.incoming.client.fx.layer.SoftLook.dustK() : 0, spread = off.equals("soft") ? ua.zentix.incoming.client.fx.layer.SoftLook.dustSpread() : 1;
                for (int i = 0; i < sources.size(); i += 2) {
                    SmokeJitterTest.Live live = (SmokeJitterTest.Live) sources.get(i);
                    SmokeRaidTest.Strike st = live.s;
                    sources.set(i, new SmokeGrid.Source() {
                        @Override public boolean emit(double seconds, SmokeGrid.Sink out) {
                            SmokeGrid.Look[] look = {SmokeGrid.Look.SMOKE};
                            return live.emit(seconds, new SmokeGrid.Sink() {
                                @Override public void slot(int id) { out.slot(id); }
                                @Override public void look(SmokeGrid.Look l, double frame) { look[0] = l; out.look(l, frame); }
                                @Override public void tube(double ax, double ay, double az, double sha, double sva, double sootA, double dustA, double bx, double by, double bz,
                                                           double shb, double svb, double sootB, double dustB, float dr, float dg, float db, double kelvin, double rise, double sigma0) {
                                    out.tube(ax, ay, az, sha, sva, sootA, dustA, bx, by, bz, shb, svb, sootB, dustB, dr, dg, db, kelvin, rise, sigma0);
                                }
                                @Override public void segment(double x, double y, double z, double ax, double ay, double az, double sh, double sv, double soot, double dust,
                                                              double water, float dr, float dg, float db, double kelvin, double rise) {
                                    boolean point = ax == 0 && ay == 0 && az == 0;
                                    boolean ground = point && soot == 0 && water == 0 && rise == 0
                                            && (look[0] != SmokeGrid.Look.SMOKE || dr == st.dustR && dg == st.dustG && db == st.dustB);
                                    if (ground) {
                                        if (k == 0) return;
                                        x = st.x + (x - st.x) * spread;
                                        z = st.z + (z - st.z) * spread;
                                        sh *= spread;
                                        dust *= spread * spread * k;
                                    }
                                    out.segment(x, y, z, ax, ay, az, sh, sv, soot, dust, water, dr, dg, db, kelvin, rise);
                                }
                            });
                        }
                        @Override public double puffGrowth(double seconds) { return live.puffGrowth(seconds); }
                        @Override public long seed() { return live.seed(); }
                        @Override public boolean drawsGlow() { return true; }
                        @Override public boolean budgeted() { return true; }
                        @Override public double settled(double seconds) { return live.settled(seconds); }
                        @Override public double age(double seconds) { return live.age(seconds); }
                        @Override public boolean bounds(double seconds, ua.zentix.incoming.client.fx.smoke.SmokeBounds out) { return live.bounds(seconds, out); }
                    });
                }
            }
            SmokePreparation prep = new SmokePreparation();
            SmokePuffs.resetBudget();
            if (free) SmokePuffs.budget = 1e9;
            FarFlightView.reset();
            Vec3 eye = new Vec3(-distance, 8, 0);
            FarView view = SmokeFillTest.view(eye, new Vector3f((float) distance, 0, 0));
            double veil = 0, centre = 0;
            int level = 0;
            try {
                for (int k = -30; k < 20; k++) {
                    double seconds = now + k / 60.0;
                    WaterSalvoTest.Screen out = new WaterSalvoTest.Screen(view);
                    FarFlightView.budget();
                    List<SmokeGrid.Source> landed = new ArrayList<>();
                    for (int i = 0; i + 1 < sources.size(); i += 2) {
                        if (((MatureRaidJitterTest.Fire) sources.get(i + 1)).start > seconds) continue;
                        landed.add(sources.get(i));
                        landed.add(sources.get(i + 1));
                    }
                    ua.zentix.incoming.client.fx.smoke.PreparationAccess.draw(prep, landed, seconds, eye.x, eye.y, eye.z, b -> true,
                            (s, at) -> SmokePuffs.sink(view, out, s, at), () -> SmokeJitterTest.CLOCK[0]);
                    SmokePuffs.flush();
                    veil = out.veiled();
                    centre = 1 - out.through(0, 0);
                    level = SmokePuffs.lastLevel();
                    if (k == 19 && out.veil != null) {
                        SmokePuffs.Veil v = out.veil;
                        for (int j : new int[]{2, 6, 8, 10}) {
                            int c = SmokePuffs.Veil.index(6, j);
                            System.out.printf(Locale.ROOT, "  row %d tau %.2f near %.2f nearW %.1f middle %.1f width %.1f before15 %.3f before100 %.3f before300 %.3f%n", j, v.tau[c], v.near[c], v.nearWidth[c],
                                    v.middle[c], v.width[c], v.before(c, 15), v.before(c, 100), v.before(c, 300));
                        }
                    }
                }
            } finally {
                SmokePuffs.budget = SmokePuffs.FILL_BUDGET;
                SmokePuffs.resetBudget();
                FarFlightView.reset();
            }
            System.out.printf(Locale.ROOT, "STREET d %.0f ago %.0f off %s level %d veil max %.3f centre %.3f%n", distance, ago, off, level, veil, centre);
        }
    }
}
