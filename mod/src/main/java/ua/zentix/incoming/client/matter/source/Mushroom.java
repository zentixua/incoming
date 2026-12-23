package ua.zentix.incoming.client.matter.source;

import ua.zentix.incoming.nuclear.model.CloudModel;
import ua.zentix.incoming.nuclear.model.FireballModel;
import ua.zentix.incoming.nuclear.model.MushroomModel;
import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.Shape;

import java.util.ArrayList;
import java.util.List;

/**
 * The nuclear cloud's causes. The engine's air carries it: cap, ring, stem and the dust drawn in are the flow's. The one thing given by law is
 * the lift: the heat that a cloud of the measured size needs to rise as the measured ones did ({@link CloudModel}).
 * <p>
 * Why not simply the ball's heat: the engine's air has one density and one stability, real air thins with height and the cloud's own water gives it
 * heat on the way, so the same heat carries a real cloud two to three times higher. The balance of a rising ball (Turner 1973) tells what is missing:
 * its buoyancy B drives its momentum, B = d(1.5·V·w)/dt, 1.5 for the air it moves aside, and stable air takes N²·V·w of it each second.
 */
public final class Mushroom {
    private Mushroom() {}

    /** Moments of the rise. */
    private static final int KEYS = 160;
    /** Places round the ring the lift is given in: at first they are one ball. */
    private static final int LOBES = 8;
    /** Seconds in which a ball of the density of hot gas comes to its speed: w/2g for 15 kt. */
    private static final double START = 5;

    /** Of the cloud at one moment, metres and seconds: middle, radius across, half height, speed. */
    record Body(double y, double r, double half, double w) {
        double volume() { return 4 / 3. * Math.PI * r * r * half; }
    }

    static Body body(double t, double kt, double hob, boolean surface) {
        MushroomModel.Shape a = MushroomModel.shape(Math.max(t, .05), kt, hob, surface, 0, null), b = MushroomModel.shape(t + .5, kt, hob, surface, 0, null);
        double half = .5 * (a.top() - a.capBottom()), y = a.capBottom() + half, next = .5 * (b.top() + b.capBottom());
        return new Body(y, a.capR(), half, Math.max(0, (next - y) / (t + .5 - Math.max(t, .05))) * (1 - Math.exp(-t / START)));
    }

    /**
     * The lift of a cloud of {@code kt} kilotons {@code hob} m over the ground in air of stability {@code stable}, 1/s²; {@code core}: radius it is given in
     * over the cloud's; {@code wide}: the ring it is given in over the cloud's; {@code k}: how much of the balance's heat.
     */
    public static List<Emitter> lift(double kt, double hob, boolean surface, double stable, double core, double wide, double k) {
        double end = 1.2 * CloudModel.stabilizationSeconds(kt); double[] age = new double[KEYS + 1], sum = new double[KEYS + 1]; Body[] at = new Body[KEYS + 1];
        double before = 0, need = 0, spent = 0;
        for (int i = 0; i <= KEYS; i++) {
            double f = (double) i / KEYS; age[i] = end * f * f; at[i] = body(age[i], kt, hob, surface); if (i == 0) continue;
            double dt = age[i] - age[i - 1], p = 1.5 * at[i].volume() * at[i].w, lifts = Math.max(0, (p - before) / dt); before = p;
            Body mid = body(.5 * (age[i] + age[i - 1]), kt, hob, surface); spent += stable * mid.volume() * mid.w * dt;
            need = Math.max(need, lifts + spent); sum[i] = need;
        }
        List<Emitter> ring = new ArrayList<>(); double all = need;
        for (int n = 0; n < LOBES; n++) {
            double turn = 2 * Math.PI * (n + .25) / LOBES; List<Emitter.Key> keys = new ArrayList<>();
            for (int i = 0; i <= KEYS; i++) {
                MushroomModel.Shape s = MushroomModel.shape(Math.max(age[i], .05), kt, hob, surface, 0, null);
                keys.add(new Emitter.Key(age[i], i == KEYS ? 1 : sum[i] / all, new Shape(Shape.Kind.BALL, wide * s.ringR() * Math.cos(turn), s.capY(), wide * s.ringR() * Math.sin(turn), 0, 0, 0, core * s.ringA(), 0, core * s.ringB())));
            }
            ring.add(new Emitter(new Amounts(0, 0, 0, 0, 0, k * all / LOBES, 0, 0, 0, 0, 0), keys, Dust.GREY, 0, 5 + n));
        }
        return ring;
    }
}
