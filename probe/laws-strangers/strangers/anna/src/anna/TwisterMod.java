package anna;

import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;
import ua.zentix.laws.v1.*;

/**
 * Twister. The mod says where the wind is and how it turns; what that wind tears off, lifts, carries and drops is the library's.
 * The mod's own: the warning, the path, the funnel's picture and the bared ground.
 */
public final class TwisterMod {
    /** What the mod needs from Minecraft. */
    public interface TwisterGame {
        /** What the ground under the funnel is, for its colour. */
        record Ground(double height, int rgb, boolean water, boolean grass) {}
        enum Omen { GREEN_SKY, CLOUD_BASE, RESTLESS_ANIMALS }

        /** A place where a storm is ripe now (hot biome, thunder, afternoon, near a player), or null. */
        Place ripe();
        double random();
        /** An invisible entity that the storm hangs on; kept loaded by a ticket. */
        UUID spawnEye(Place at);
        void moveEye(UUID eye, Place to);
        void removeEye(UUID eye);
        /** Null: that column is not in memory. */
        Ground ground(String world, double x, double z);
        /** 0 nothing, 1 in full. */
        void omen(Omen what, Place around, double strength);
        void funnel(UUID eye, Place foot, double radius, double height, double strength, int rgb, boolean spout);
        void roar(Place at, double loudness);
        /** Puffs of splinters where the wind has taken something. */
        void splinters(Place at, String block);
        /** Grass in this disc becomes bare dirt; returns the lowest and the highest place changed, or null. */
        Place[] bareEarth(Place middle, double radius);
    }

    private static final String MOD = "twister";
    // A strong tornado, EF3 (about 62 to 74 m/s), between the ring where the wind is greatest and the axis.
    private static final double PEAK = 70;
    private static final double INFLOW = 20, RISE = 45, FAR = 30;
    // The ring of greatest wind; the scar is about twice as wide as it: 2 x (9 + 5) = 28 m, a narrow track.
    private static final double RING = 9, BALL = 5, FAR_RING = 19, FAR_BALL = 5;
    private static final double[] FLOORS = {3.5, 12, 21, 30};
    private static final double HEIGHT = 48;
    private static final double SPEED = 6;      // m/s over land: real ones 10 to 20, slower here so that a player on a horse can chase it
    private static final double WARNING = 90;   // s
    private static final double CALM_RADIUS = 96;

    private final class Storm {
        final UUID id = UUID.randomUUID();
        final Cause by = Cause.of(MOD, id, null);
        final String world;
        final double life;
        double x, z, y, heading, age = -WARNING, strength;
        UUID eye;
        Deed calm;
        final List<Deed> wind = new ArrayList<>();
        Storm(Place at, double life) { world = at.world(); x = at.x(); y = at.y(); z = at.z(); this.life = life; heading = game.random() * 2 * Math.PI; }
    }

    private final Laws laws;
    private final TwisterGame game;
    private final List<Storm> storms = new ArrayList<>();
    private final Queue<News> torn = new ConcurrentLinkedQueue<>(); // told on whatever thread owns the place
    private long now;

    public TwisterMod(Laws laws, TwisterGame game) {
        this.laws = laws;
        this.game = game;
        laws.hear("broken", news -> { if (news.cause().mod().equals(MOD) && torn.size() < 500) torn.add(news); });
    }

    /** A tornado comes here after its warning and lives so many seconds on the ground. */
    public void call(Place at, double seconds) { storms.add(new Storm(at, seconds)); }

    public void tick() {
        // The funnel does not outlive a restart: its eye is gone, and winds without one must not stay.
        if (now++ == 0) laws.deeds(MOD).forEach(Deed::end);
        if (storms.isEmpty() && now % 1200 == 0 && game.random() < 0.1) { // one ripe minute in ten
            Place at = game.ripe();
            if (at != null) call(at, 180 + 240 * game.random());
        }
        for (Iterator<Storm> it = storms.iterator(); it.hasNext(); ) {
            Storm s = it.next();
            s.age += 0.05;
            if (s.age < 0) warn(s);
            else if (s.age < s.life) blow(s);
            else { end(s); it.remove(); }
        }
        for (News news; (news = torn.poll()) != null; ) game.splinters(news.at(), news.text("was"));
    }

    private void warn(Storm s) {
        Place at = Place.of(s.world, null, s.x, s.y, s.z);
        double near = 1 + s.age / WARNING;
        game.omen(TwisterGame.Omen.GREEN_SKY, at, near);
        game.omen(TwisterGame.Omen.CLOUD_BASE, at, Math.max(0, near * 2 - 1));
        if (now % 40 == 0) game.omen(TwisterGame.Omen.RESTLESS_ANIMALS, at, near);
        // "The wind dies": a wind cannot be multiplied, only added to, so the wind that blows now is read once and taken away again.
        if (s.calm == null && near > 0.5) {
            double[] w = laws.read(Place.of(s.world, null, s.x, s.y + 10, s.z)).way("wind");
            if (!Double.isNaN(w[0]))
                s.calm = laws.hold(Rule.at(at, CALM_RADIUS, s.by).plus("wind", -w[0], -w[1], -w[2]).over(WARNING / 2));
        }
    }

    private void blow(Storm s) {
        s.heading += (game.random() - 0.5) * 0.06;
        s.x += Math.cos(s.heading) * SPEED * 0.05;
        s.z += Math.sin(s.heading) * SPEED * 0.05;
        TwisterGame.Ground ground = game.ground(s.world, s.x, s.z);
        if (ground != null) s.y += Math.max(-0.5, Math.min(0.5, ground.height() - s.y)); // it glides over a cliff, half a block a tick
        Place foot = Place.of(s.world, null, s.x, s.y, s.z);

        if (s.eye == null) {
            s.eye = game.spawnEye(foot);
            if (s.calm != null) s.calm.end();
        } else game.moveEye(s.eye, foot);

        // Ten seconds to touch down, twenty to rope out. A change is a touch for everything in the ball, so only steps of a tenth are said;
        // the way over land costs no change at all, the balls hang on the eye.
        double strength = Math.min(1, Math.min(s.age / 10, (s.life - s.age) / 20));
        double step = Math.ceil(strength * 10) / 10;
        if (step != s.strength) {
            s.strength = step;
            List<Rule> field = field(s, step);
            for (int i = 0; i < field.size(); i++) {
                if (i < s.wind.size()) s.wind.get(i).change(field.get(i));
                else s.wind.add(laws.hold(field.get(i)));
            }
        }

        int rgb = ground == null ? 0x8a8a8a : ground.rgb();
        game.funnel(s.eye, foot, RING, HEIGHT, step, rgb, ground != null && ground.water());
        if (now % 20 == 0) game.roar(foot, step);
        // Turf is not a block that comes off but a block that becomes another; that part of the scar is ours, and is told.
        if (now % 10 == 0 && ground != null && ground.grass() && step > 0.5) {
            Place[] box = game.bareEarth(foot, RING);
            if (box != null) laws.touched(box[0], box[1], s.by);
        }
    }

    /**
     * A turning wind out of balls that each have one wind: eight round the ring and one in the middle on each of four floors, twelve weak ones further
     * out on the ground. The lowest balls reach 1.5 m below the ground, so a cellar under two metres of earth has none of it.
     */
    private List<Rule> field(Storm s, double strength) {
        List<Rule> all = new ArrayList<>();
        double end = s.life - s.age + 5; // if the mod is taken out, its winds end by themselves
        for (double floor : FLOORS) {
            double high = 1 - floor / 90; // slower towards the cloud
            for (int i = 0; i < 8; i++)
                all.add(ball(s, i * Math.PI / 4, RING, floor, BALL, PEAK * high * strength, INFLOW * strength, RISE * 0.5 * strength, end));
            all.add(Rule.at(Place.of(s.world, s.eye, 0, floor, 0), RING - BALL, s.by).plus("wind", 0, RISE * strength, 0).over(end));
        }
        for (int i = 0; i < 12; i++)
            all.add(ball(s, i * Math.PI / 6, FAR_RING, FLOORS[0], FAR_BALL, FAR * strength, FAR * 0.5 * strength, 0, end));
        return all;
    }

    private Rule ball(Storm s, double angle, double ring, double up, double radius, double round, double in, double rise, double seconds) {
        double c = Math.cos(angle), d = Math.sin(angle);
        return Rule.at(Place.of(s.world, s.eye, c * ring, up, d * ring), radius, s.by)
                .plus("wind", d * round - c * in, rise, -c * round - d * in).over(seconds);
    }

    private void end(Storm s) {
        if (s.calm != null) s.calm.end();
        s.wind.forEach(Deed::end);
        if (s.eye != null) game.removeEye(s.eye);
        Place at = Place.of(s.world, null, s.x, s.y, s.z);
        for (TwisterGame.Omen o : TwisterGame.Omen.values()) game.omen(o, at, 0);
    }
}
