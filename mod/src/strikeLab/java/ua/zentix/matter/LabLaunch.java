package ua.zentix.matter;

import net.minecraft.world.phys.Vec3;
import ua.zentix.base.api.Air;
import ua.zentix.base.api.Stability;
import ua.zentix.incoming.client.ClientWeaponSpec;
import ua.zentix.incoming.client.far.FarFlightView;
import ua.zentix.incoming.client.fx.plume.Motor;
import ua.zentix.incoming.client.fx.plume.TrailModel;
import ua.zentix.incoming.client.fx.smoke.LaunchJet;
import ua.zentix.incoming.client.matter.source.Ground;
import ua.zentix.incoming.client.matter.source.Jets;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.strike.WeaponSpec;
import ua.zentix.matter.source.MatterSource;

import java.io.File;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The launch of an ICBM from a pad at the middle, in the open: what its motor gives the ground and the air in every tick of the burn, by the laws of the game's flight ({@code FarFlightView}: {@link Jets#struck}, {@link Jets#trail}, {@link FarFlightView#share}),
 * stepped by the game's {@link Matter} ({@link LabPlay}). The part the game leaves to the thin tube is only counted. Each second a line: bricks by level, whose they are, how coarse the cells are, and the smoke a metre of height holds, by height:
 * whether the column's foot is as thick as what stands on it.
 */
final class LabLaunch {
    private LabLaunch() {}

    /** Heights between which the smoke of a metre is told, m. */
    private static final int[] BANDS = {0, 10, 20, 40, 80, 160, 320, 640};

    static void run(File out, Map<String, String> set) throws Exception {
        LabScenes.words(set, "slots few angle wind windz end dist stand shots states burn cams light");
        String land = "launch@0:0:0"; LabWorld w = LabScenes.world(land); Ground ground = LabStrikes.land(set); w.ground = ground.dust;
        MatterLab lab = new MatterLab(w, (int) LabScenes.f(set, "slots", MatterSettings.MEDIUM.bricks()), out); MatterEngine e = lab.engine; lab.width = 640; lab.height = 640;
        if (set.containsKey("light")) lab.light = MatterLab.Light.of(set.get("light"));
        float dist = LabScenes.f(set, "dist", 160), stand = LabScenes.f(set, "stand", 12), end = LabScenes.f(set, "end", 90), wind = LabScenes.f(set, "wind", 3), windz = LabScenes.f(set, "windz", 1);
        LabPlay play = new LabPlay(lab, new Vec3(0, stand, -dist)); MatterSettings m = play.air.settings;
        play.air.settings = new MatterSettings(m.bricks(), (int) LabScenes.f(set, "few", m.few()), LabScenes.f(set, "angle", m.angle()), m.budget()); play.air.windX = wind; play.air.windZ = windz;

        double[] tube = new double[1]; launch(play, ground, new Air(LabMushroom.low(wind, windz), Stability.D, .5), (int) (LabScenes.f(set, "burn", 1000) * 20), tube);
        play.begin(0, 0, 0);
        List<String> shots = List.of(set.getOrDefault("shots", "").split(":")), states = List.of(set.getOrDefault("states", "").split(":")); long t0 = System.nanoTime(); int said = 0;
        while (play.time() < end - 1e-3) {
            float dt = play.step(); if (dt == 0) break; double now = play.time(); int s = (int) Math.floor(now + 1e-3);
            for (String t : states) if (at(t, now, dt)) LabState.save(e, land, new File(out, "launch-" + t + ".state"));
            for (String t : shots) if (at(t, now, dt)) {
                play.lit(1);
                // cams=height looked at/field of view/distance
                for (String c : set.getOrDefault("cams", "40/50").split(",")) { String[] p = c.split("/"); float far = p.length > 2 ? Float.parseFloat(p[2]) : dist; lab.shoot(0, stand, -far, 0, Float.parseFloat(p[0]), 0, Float.parseFloat(p[1])); }
                lab.save("launch-" + t, 4);
            }
            if (s == said) continue; said = s;
            StringBuilder b = new StringBuilder();
            for (int i = 1; i < BANDS.length; i++) { double[] h = LabReads.held(e, new double[]{-300, BANDS[i - 1], -300, 300, BANDS[i], 300}); b.append(String.format(Locale.ROOT, " %.0f", h[4] / (BANDS[i] - BANDS[i - 1]))); }
            System.out.printf(Locale.ROOT, "t=%.1f bricks=%d %s giving=%s tight=%.2f parts=%d smoke a metre, m2, to 10 20 40 80 160 320 640 m:%s; to the tube %.3g; %.0fs%n", now, e.bricksInUse(), java.util.Arrays.toString(e.bricksByLevel()), e.giving(), e.tight, e.inParts, b, tube[0], (System.nanoTime() - t0) / 1e9);
        }
    }

    /** Whether the step of {@code dt} that ended {@code now} is the first past the second {@code t}. */
    private static boolean at(String t, double now, float dt) { return !t.isEmpty() && now >= Double.parseDouble(t) - 1e-3 && now - dt < Double.parseDouble(t) - 1e-3; }

    /** The burn, a tick at a time, told a tick late as a client hears of it; {@code tube}: smoke left to the thin tube, m². */
    private static void launch(LabPlay play, Ground ground, Air air, int burn, double[] tube) {
        ClientWeaponSpec.Stage stage = ClientWeaponSpec.NUKE.airframe().far().stage(FlightPhase.BOOST); Motor motor = stage.motor(); TrailModel.Trail style = stage.trail();
        WeaponSpec.Ascent a = WeaponSpec.NUKE.ascent(); float[] angles = a.pathAngles(); double speed = 0; Vec3 at = new Vec3(0, -1, 0);       // of the nozzle, a metre in the pad while the missile stands (IcbmEntity.prepare)
        for (int t = 1; t <= Math.min(a.burnTicks(), burn); t++) {
            speed = Math.min(WeaponSpec.NUKE.airframe().cruiseSpeed(), a.step(speed, t)); double g = Math.toRadians(angles[t]);
            Vec3 v = new Vec3(0, Math.sin(g) * speed, Math.cos(g) * speed), jet = v.normalize().scale(-1), here = at = at.add(v); double fast = speed * 20; long seed = 31 + t; double born = t / 20.;
            play.at((t + 1) / 20., () -> {
                double u = air.speed(here.y), inverse = style.inverseSpeed(fast, u), high = here.y, struck = LaunchJet.groundShare(motor, high, jet.y), column = LaunchJet.column(motor, high, inverse), kept = 1, dust = 0, laid = inverse * fast,
                        own = FarFlightView.share(style, fast, high + 64, here.distanceTo(play.eye), play.matter.cell(), air);
                if (struck > 0) {
                    MatterSource s = Jets.struck(motor, new Jets.Nozzle(0, 0, high - v.y, -v.z, 0, jet.y, jet.z, 1), new Jets.Nozzle(.05, 0, high, 0, 0, jet.y, jet.z, 1), ground, LaunchJet.lands(column, laid), LaunchJet.lands(column, laid * own)); dust = LaunchJet.columnDust(motor, struck, column, laid * own) / 20;
                    play.matter.add(s, new Vec3(here.x, 0, here.z), 0, born, 3).fades(); kept = LaunchJet.pointMatter(struck, column);
                }
                tube[0] += (1 - own) * laid * kept * motor.smokeFlow() * .05 * motor.smoke().extinction;
                MatterSource s = Jets.trail(motor, new Jets.Nozzle(0, 0, -v.y, -v.z, 0, jet.y, jet.z, 1), new Jets.Nozzle(.05, 0, 0, 0, 0, jet.y, jet.z, 1), 2 * style.sigma0(), laid * own * kept, high, ground, dust, seed);
                if (own > 0 && !s.emitters().isEmpty()) play.matter.add(s, here, 0, born, seed).aside().fades().steady();
            });
        }
    }
}
