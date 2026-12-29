package ua.zentix.incoming.client.far;

import org.joml.Vector3f;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Locale;

/** Trails as tubes beside the same trails as ribbons: the client thread's time, the squares and the screens they cover. */
class TubePriceTest {
    @Tag("manual")
    @Test
    void raidAndSalvo() throws Exception {
        try (TrailRaid raid = new TrailRaid()) {
            long horizon = TrailRaid.LAUNCH + 900;
            raid.sample(horizon);
            for (int round = 0; round < 3; round++) for (boolean tube : new boolean[]{false, true}) {
                SmokeTubes.on = tube;
                raid.look(TrailRaid.EYE, new Vector3f(0.6f, 0.15f, 0.8f));
                say("raid of 120 interceptors, 1-3 km", tube, round, raid, n -> {
                    raid.frame(horizon);
                    SmokeTubes.finish(raid.quads);
                });
                raid.look(TrailRaid.EYE.add(1150, 12, 380), new Vector3f(0.5f, 0.5f, 0.2f));
                say("the same, at a battery", tube, round, raid, n -> raid.frame(horizon));
            }
        }
        try (StandSalvo salvo = new StandSalvo()) {
            salvo.sample(salvo.window);
            for (int round = 0; round < 3; round++) for (boolean tube : new boolean[]{false, true}) {
                SmokeTubes.on = tube;
                salvo.raid.look(StandSalvo.EYE, StandSalvo.LOOK.subtract(StandSalvo.EYE).toVector3f(), 70, 2560, 1600);
                say("100 Shaheds' boosters", tube, round, salvo.raid, n -> salvo.frame(salvo.window, new long[2]));
                salvo.raid.look(new net.minecraft.world.phys.Vec3(790, 82, 335), new Vector3f(.8f, .15f, .3f), 70, 2560, 1600);
                say("the same, among them", tube, round, salvo.raid, n -> salvo.frame(salvo.window - 200, new long[2]));
            }
        } finally {
            SmokeTubes.on = true;
        }
    }

    interface Frame { void draw(int n) throws Exception; }

    static void say(String what, boolean tube, int round, TrailRaid raid, Frame frame) throws Exception {
        long[] ns = new long[120];
        for (int k = 0; k < ns.length; k++) {
            long t = System.nanoTime();
            SmokeTubes.begin();
            frame.draw(k);
            ns[k] = System.nanoTime() - t;
        }
        Arrays.sort(ns);
        if (round == 2) System.out.printf(Locale.ROOT, "TUBEPRICE %-36s %-6s %.3f ms, %d squares, %.2f screens%n", what, tube ? "tube" : "ribbon", ns[ns.length / 2] / 1e6,
                raid.quads.size(), tube ? SmokeTubes.fill : SmokeRibbons.lastRaw());
    }
}
