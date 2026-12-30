package ua.zentix.incoming.client.nuclear;

import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.model.BlastModel;
import ua.zentix.incoming.nuclear.model.DustModel;
import ua.zentix.incoming.nuclear.model.FireballModel;
import ua.zentix.incoming.nuclear.model.HobBlast;
import ua.zentix.incoming.nuclear.model.WaterModel;

/**
 * Head of the shock-wave dust layer (DESIGN-nuke §6): youngest, lowest and densest part of the same layer that later remains
 * as pall ({@link PallField}), governed by the same laws ({@link DustModel}). The front itself is invisible — a pressure jump in transparent
 * air; wind behind it along the ground ({@link Detonation#groundWind}) lofts ground dust and debris, or spray over water
 * ({@link WaterModel#spray}). The wave has no matter of its own.
 * <p>
 * The head is a wedge from the front back to where the positive phase ended (different at every distance, {@link HobBlast},
 * {@link #length}; shorter for the first ~0.6 s of a surface burst: the head and its pall transition do not enter the ground-level fireball,
 * {@link #underBall}): no dust yet at the leading edge, and zero layer height; rearward, lofted material grows with dynamic-pressure
 * impulse ({@link DustModel#lifted}), while the top follows Kuhl's dusty boundary layer, u^(5/6) ({@link #top}); thus
 * ground density peaks in the front part of the wedge ({@link #shape}: 2.6 times denser than at its end one tenth into it with
 * steady lofting; saltation still develops right behind the front, {@link #develop}, so for 15 kt 4 s after the burst — 1.4 times at a
 * third), while the column above ground grows rearward. Over hard ground (rock, roofs, roads, snow) only debris dust rises
 * ({@link #pavedShare}, the pall map's hard share): the foot follows the terrain instead of an even ring. Behind the wedge, dust remains as a pall layer (the same dust,
 * {@link PallField}): the head hands over across half a wedge length ({@link #handoff}). Where wind no longer lofts dust,
 * edge density vanishes and the head fades, separating from the front — dust remains in place (MET: "stopped moving along the ground at
 * 945 m").
 * <p>
 * The head ({@link #head}) serves the camera: dust at the eye, sound muffling ({@code NukePall}); the ground dust on screen is the matter engine's
 * ({@code matter/source/GroundWave}); mist behind the front: {@link CondensationRings}. Model meters and seconds; world conversion through {@link Detonation#blocks}.
 */
public final class BlastWall {
    /**
     * Head at a time: dust leading edge (ground blocks from ground zero), wedge top (blocks), density 0..1 relative to the former
     * densest pall dust ({@link PallField#SIGMA_DENSE}, visibility 40 m; 0 — no head).
     */
    public record Wall(double head, double height, double density) {
        static final Wall NONE = new Wall(0, 0, 0);
    }

    /** Deepest negative phase of a nuclear blast wave, kPa: never more than about 4 psi below ambient (Glasstone &amp; Dolan 1977, §3.05). */
    static final double UNDER_MAX_KPA = BlastModel.kpa(4);
    /** Head hands over to pall from the wedge end (fraction of its length) to this fraction ({@link #handoff}). */
    static final double HANDOFF_FROM = 1, HANDOFF_TO = 1.5;
    /** No head when its extinction is below this, 1/m (visibility 4 km). */
    static final double GONE = 1e-3;
    /** Layer-table nodes by distance. */
    private static final int NODES = 256;

    private final Detonation d;
    /** Burst height above ground, m. */
    private final double hob;
    /** Ground reach of the layer table, m. */
    private final double tableM;
    /**
     * Layer by distance (nodes 0 to {@link #tableM}): optical depth of all lofted material ({@link DustModel.Column#lifted}) and when the local
     * positive phase ends — game front arrival plus local phase ({@link DustModel.Column#positive}), in
     * model seconds (nondecreasing with distance).
     */
    private final double[] lifted = new double[NODES], phaseEnd = new double[NODES];
    /**
     * Per node: optical depth of all lofted material over hard ground ({@link DustModel.Surface#PAVED}: rock, roofs, roads, snow),
     * and the share of dust rising at once behind the front ({@link DustModel.Place#prompt}; the rest develops over
     * {@link DustModel#SALTATION_S}).
     */
    private final double[] paved = new double[NODES], prompt = new double[NODES];
    /** Positive phase at the table end, model s: beyond the table, wedge end follows front travel over this phase. */
    private final double lastPositive;
    /** The moment asked for last: several ask in a tick, all of the same one. */
    private Moment last = new Moment(Double.NaN, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);

    public BlastWall(Detonation d) {
        this.d = d;
        hob = Math.max(0, d.hobMetres());
        tableM = Math.max(1, HobBlast.rangeFor(0.2, hob, d.yieldKt()));
        double positive = 0;
        for (int i = 0; i < NODES; i++) {
            double g = tableM * i / (NODES - 1);
            DustModel.Place at = new DustModel.Place(g, hob, d.yieldKt(), d.surface(), d.visibility());
            lifted[i] = at.lifted(DustModel.Surface.REFERENCE);
            paved[i] = at.lifted(DustModel.Surface.PAVED);
            prompt[i] = at.prompt(DustModel.Surface.REFERENCE);
            positive = at.positive();
            phaseEnd[i] = arrival(g) + positive;
            if (i > 0) phaseEnd[i] = Math.max(phaseEnd[i], phaseEnd[i - 1]);
        }
        lastPositive = positive;
    }

    /** Layer table at {@code groundM} m from ground zero (linear between nodes; no dust beyond the table). */
    private double at(double[] table, double groundM) {
        double x = Math.max(0, groundM) / tableM * (NODES - 1);
        if (x >= NODES - 1) return 0;
        int i = (int) x;
        return Mth.lerp(x - i, table[i], table[i + 1]);
    }

    /** Node value at {@code groundM} m (linear between nodes; beyond the table — the last node). */
    private double clamped(double[] table, double groundM) {
        return at(table, Math.min(Math.max(0, groundM), tableM * (1 - 1e-9)));
    }

    /**
     * Dust over hard ground relative to soil at {@code groundM} m ({@link DustModel.Surface#PAVED} against
     * {@link DustModel.Surface#REFERENCE}): debris dust only, where buildings collapse; 1 where nothing is lofted.
     */
    double pavedShare(double groundM) {
        double soil = clamped(lifted, groundM);
        return soil > 0 ? Math.min(1, clamped(paved, groundM) / soil) : 1;
    }

    /** Game-front arrival at ground distance {@code groundM} m from ground zero, model seconds. */
    private double arrival(double groundM) {
        return d.arrivalTicks(d.slantOf(d.blocks(groundM))) / (20 * d.scale());
    }

    /**
     * The head at time {@code t}, model metres and seconds ({@link #at}).
     *
     * @param edge  dust leading edge on the ground: the game front itself, its slant range as ground distance; dust rises right behind it
     * @param ball  ground reach of the fireball ({@link #underBall})
     * @param length of the wedge: from the edge to where the local positive phase has ended ({@link #tail}); until it has anywhere, the whole way of the front. With the
     *              transition to pall ({@link #HANDOFF_TO} lengths) it stays outside the ball, where there is no dust, so there the wedge is shorter
     * @param back  end of the wedge
     * @param share of the local positive phase that has passed there, 0..1: 1 where the wedge reaches its end, less before that and near the ball. Such dust is lower and
     *              optically thinner: the boundary layer behind a fresh front starts at zero thickness
     * @param grown seconds of that phase
     * @param top   of the wedge at its end: dusty boundary layer from the front's way along its own normal past the place ({@link DustModel#waveTop}; at phase end — {@link DustModel.Column#first})
     * @param atEdge extinction of the ground dust at wave phase end, 1/m, at the edge (dust being lofted now); 0, as the next two, while the edge is inside the ball
     * @param atBack the same at the wedge's end
     * @param spray  extinction of spray over water, 1/m
     */
    private record Moment(double t, double edge, double ball, double length, double back, double share, double grown, double top, double atEdge, double atBack, double spray) {
        /** The densest of the head. */
        double most() {
            return Math.max(atEdge, Math.max(atBack, spray));
        }
    }

    private Moment at(double t) {
        Moment m = last;
        if (m.t == t) return m;
        double edge = shock(t), ball = underBall(t), length = edge - tail(t);
        if (ball > 0) length = Math.min(length, (edge - ball) / HANDOFF_TO);
        length = Math.max(1e-3, length);
        double back = Math.max(0, edge - length), positive = HobBlast.positivePhaseSeconds(back, hob, d.yieldKt()), since = t - arrival(back);
        double share = Mth.clamp(since / Math.max(1e-9, positive), 0, 1);
        // at least a millimetre: it divides
        double top = Math.max(1e-3, DustModel.waveTop(back, hob, d.yieldKt(), Mth.clamp(since, 0, positive)));
        double atEdge = 0, atBack = 0, spray = 0;
        if (edge > ball) {
            // a wedge shorter than the phase (near the ball, or no phase has ended yet): the dust at its end holds a part of what the phase lofts (DustModel.lifted) under a
            // lower top; the same share at the edge, where what is lofted grows linearly with age
            atEdge = share * sigma(edge, top);
            atBack = DustModel.lifted(share) * sigma(back, top);
            spray = PallField.SIGMA_SPRAY * WaterModel.spray(wind(edge - 0.5 * length));
        }
        return last = new Moment(t, edge, ball, length, back, share, share * positive, top, atEdge, atBack, spray);
    }

    /** Dust leading edge on the ground at time t (model seconds), m: the game front, its slant range as ground distance. */
    double shock(double t) {
        if (t <= 0) return 0;
        double front = d.metres(d.frontRadius(t * 20 * d.scale()));
        return Math.sqrt(Math.max(0, front * front - hob * hob));
    }

    /** Wedge length at time t, m. */
    double length(double t) {
        return at(t).length;
    }

    /**
     * Ground reach of the fireball from ground zero at time t (model seconds), m; 0 if it does not touch the ground
     * ({@link FireballModel#groundRadius}: the same ball as in the mushroom). For a 15 kt surface burst the front exits the ball by ~0.13 s
     * (for the first 2 ms it is a meter ahead of the ball — the head is a centimeter high), the wedge reaches phase end by ~0.6 s, and the ball
     * lifts off the ground by ~4.4 s; an airburst (592 m) ball does not touch ground.
     */
    double underBall(double t) {
        return FireballModel.groundRadius(t, hob, d.yieldKt(), d.surface());
    }

    /** Share of the local positive phase that has passed at the wedge's end, 0..1. */
    double backAge(double t) {
        return at(t).share;
    }

    /**
     * Ground distance at which the positive phase has ended by t (model seconds), m: game-front arrival plus local phase
     * is no later than t (0 — nowhere). Beyond the table, front travel over the phase at its end.
     */
    double tail(double t) {
        if (t <= phaseEnd[0]) return 0;
        if (t >= phaseEnd[NODES - 1]) return Math.max(tableM, shock(t - lastPositive));
        int lo = 0, hi = NODES - 1;
        while (hi - lo > 1) {
            int m = (lo + hi) >>> 1;
            if (phaseEnd[m] <= t) lo = m;
            else hi = m;
        }
        double f = (t - phaseEnd[lo]) / Math.max(1e-12, phaseEnd[hi] - phaseEnd[lo]);
        return tableM * (lo + Mth.clamp(f, 0, 1)) / (NODES - 1);
    }

    /** Ground extinction at wave phase end where dust was lofted at {@code groundM}, with top {@code top} (1/m). */
    private double sigma(double groundM, double top) {
        return at(lifted, groundM) / (PallField.column(0) * Math.max(top, 1e-3));
    }

    /** Wind immediately behind the front along the ground at ground distance {@code groundM} from ground zero, m/s. */
    double wind(double groundM) {
        return d.groundWind(d.blocks(Math.max(0, groundM)));
    }

    /** Head at time t (model seconds): blocks and density relative to the former densest pall dust. */
    public Wall wall(double t) {
        if (t <= 0) return Wall.NONE;
        Moment m = at(t);
        return m.most() < GONE ? Wall.NONE : new Wall(d.blocks(m.edge), d.blocks(m.top), Math.min(1, Math.max(m.atEdge, m.atBack) / PallField.SIGMA_DENSE));
    }

    /** Maximum ground distance from ground zero (without drift) for the head at time t, blocks; 0 — no head. */
    public double reach(double t) {
        if (t <= 0) return 0;
        Moment m = at(t);
        return m.most() < GONE ? 0 : d.blocks(m.edge);
    }

    /** The mean head at time t (model seconds) as the camera meets it; null — no head. */
    @Nullable
    public Head head(double t) {
        if (t <= 0) return null;
        Moment m = at(t);
        double most = m.most();
        if (most < GONE) return null;
        double middle = Math.max(0, m.edge - 0.5 * m.length);
        // spray is lower than dust (crest stripping height) and behind its edge by the front's way over SPRAY_LAG, but also outside the ground fireball: closer to the front there
        double lag = Math.max(0, m.edge - shock(Math.max(0, t - WaterModel.SPRAY_LAG)));
        if (m.ball > 0) lag = Math.min(lag, Math.max(0, m.edge - m.ball - HANDOFF_TO * m.length));
        return new Head(d.blocks(m.edge), d.blocks(m.length), d.blocks(m.top), most / d.scale(), m.atEdge / most, m.atBack / most, m.grown / DustModel.SALTATION_S, clamped(prompt, middle),
                pavedShare(m.edge), pavedShare(m.back), d.blocks(lag), Mth.clamp(WaterModel.sprayHeight(wind(middle)) / Math.max(1, m.top), 0.15, 1), m.spray / d.scale());
    }

    // ---------------------------------------------------------------- wedge laws

    /** Wedge top at fraction u of its length behind the edge, fraction of end top: u^(5/6) (Kuhl); full behind the wedge. */
    static double top(double u) {
        return Math.pow(Mth.clamp(u, 0, 1), 5 / 6.0);
    }

    /**
     * Ground density at wedge fraction u relative to its end: material lofted by this phase fraction ({@link DustModel#lifted}) in a
     * layer with top {@link #top}; column above ground grows rearward with lofted material. Densest at u ≈ 0.1 (2.6 times); behind the wedge,
     * 1.
     */
    static double shape(double u) {
        if (u <= 0) return 0;
        double x = Math.min(u, 1);
        return DustModel.lifted(x) / Math.pow(Math.max(x, 1e-4), 5 / 6.0);
    }

    /** Head share behind the wedge: from {@link #HANDOFF_FROM} to {@link #HANDOFF_TO} of its length, hand over to pall. */
    static double handoff(double u) {
        return 1 - smooth(HANDOFF_FROM, HANDOFF_TO, u);
    }

    /**
     * Head density share without noise (billow mean), relative to ground density at wedge end: {@code s} — behind the dust leading
     * edge (blocks; negative ahead), {@code z} — above terrain (blocks), {@code len} — wedge length, {@code top} — its
     * end top. Vertically, pall profile ({@link PallField#profile}) up to the local wedge top; below map terrain, down to
     * half the local top (map is coarser than the world; with the full top, a dense curb with a flat top stood on the leading
     * edge wherever real ground lies below the map).
     */
    static double mean(double s, double z, double len, double top) {
        double u = s / Math.max(len, 0.001);
        if (u <= 0) return 0;
        double h = Math.max(top * top(u), 0.001), k = shape(u) * handoff(u);
        if (z < 0) return k * smooth(-0.5 * h, -0.25 * h, z);
        return k * PallField.profile(z / h);
    }

    /**
     * Saltation development at wedge fraction u behind the leading edge, 0..1: share {@code prompt} rises at once (suspension, debris),
     * the rest as 1 − e^(−age/{@link DustModel#SALTATION_S}) (Anderson &amp; Haff 1988: flux reaches steady state in about a second),
     * {@code rate} — e-folds over the wedge length. Total lofted mass stays the steady-state law ({@link DustModel#column}); only the
     * foot of the head is younger and thinner — the leading edge thickens over the first metres to tens of metres behind the front
     * instead of standing at full density on an exact circle.
     */
    static double develop(double u, double rate, double prompt) {
        return 1 - (1 - prompt) * Math.exp(-Math.max(u, 0) * rate);
    }

    /**
     * The mean head at one moment, blocks and 1/block: {@link #sigma} and {@link #tau} are what the camera asks of it.
     *
     * @param edge   dust leading edge from ground zero
     * @param length of the wedge, {@code top} at its end
     * @param dense  extinction where the head is densest; {@code atEdge} and {@code atEnd}: that of ground dust at wave phase end at the edge and the wedge's end, shares of it
     * @param grows  saltation e-folds over the wedge length (dust age at its end over {@link DustModel#SALTATION_S}), {@code prompt}: share of dust rising at once ({@link #develop})
     * @param pavedEdge dust over hard ground relative to soil ({@link #pavedShare}) at the edge, {@code pavedEnd} at the wedge's end
     * @param lag    of spray over water behind the dust's edge, {@code crest}: its top as a share of the wedge's, {@code spray}: its extinction
     */
    public record Head(double edge, double length, double top, double dense, double atEdge, double atEnd, double grows, double prompt, double pavedEdge, double pavedEnd,
                       double lag, double crest, double spray) {
        /**
         * Extinction at a point (the shape of {@link #mean}): {@code relX}, {@code relZ} — relative to ground zero; {@code up} — above its terrain;
         * {@code wet} — water fraction below it (over water the head is spray: lower and behind the dust edge); {@code hard} — hard share of the ground ({@link PallGround#hard}).
         */
        double sigma(double relX, double relZ, double up, double wet, double hard) {
            double s = edge - Math.hypot(relX, relZ);
            if (s < -1 || s > HANDOFF_TO * length + lag || up > top || up < -0.5 * top) return 0;
            double at = s - lag * wet;
            return density(at, wet, hard) * mean(at, up, length, top * (1 + (crest - 1) * wet));
        }

        /** Extinction scale {@code s} behind the edge (including spray lag): dust from edge to wedge end, developing and thinner over hard ground; spray has its own. */
        private double density(double s, double wet, double hard) {
            double v = s / Math.max(length, 0.001), u = Mth.clamp(v, 0, 1);
            double soil = 1 + hard * (paved(s) - 1);
            double dust = dense * (atEdge + (atEnd - atEdge) * u) * develop(v, grows, prompt) * soil;
            return dust + (spray - dust) * wet;
        }

        /** Debris dust over hard ground relative to soil at {@code s} behind the dust edge: from the leading edge's ratio to the wedge end's. */
        double paved(double s) {
            return pavedEdge + (pavedEnd - pavedEdge) * Mth.clamp(s / Math.max(length, 0.001), 0, 1);
        }

        /**
         * Vertical optical depth above a point from {@code from} to {@code to} (above local terrain; {@code to} may be
         * infinite): height integral of {@link #sigma}, using Simpson separately below and above terrain (a kink there), up to the
         * local wedge top. Head dust above and below the eye determines pall-ray reach ({@link NukePall}).
         */
        double tau(double relX, double relZ, double from, double to, double wet, double hard) {
            double s = edge - Math.hypot(relX, relZ), full = top * (1 + (crest - 1) * wet);
            double here = full * BlastWall.top((s - lag * wet) / Math.max(length, 0.001));
            return simpson(relX, relZ, Math.max(from, -0.5 * full), Math.min(to, 0), wet, hard)
                    + simpson(relX, relZ, Math.max(from, 0), Math.min(to, here), wet, hard);
        }

        private double simpson(double relX, double relZ, double a, double b, double wet, double hard) {
            if (!(b > a)) return 0;
            int n = 16;
            double h = (b - a) / n, sum = sigma(relX, relZ, a, wet, hard) + sigma(relX, relZ, b, wet, hard);
            for (int k = 1; k < n; k++) sum += (k % 2 == 1 ? 4 : 2) * sigma(relX, relZ, a + k * h, wet, hard);
            return sum * h / 3;
        }
    }

    static double smooth(double e0, double e1, double x) {
        double f = Mth.clamp((x - e0) / (e1 - e0), 0, 1);
        return f * f * (3 - 2 * f);
    }
}
