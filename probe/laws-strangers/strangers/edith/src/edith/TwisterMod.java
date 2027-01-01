package edith;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import ua.zentix.laws.v1.Cause;
import ua.zentix.laws.v1.Deed;
import ua.zentix.laws.v1.Gift;
import ua.zentix.laws.v1.Laws;
import ua.zentix.laws.v1.News;
import ua.zentix.laws.v1.Place;
import ua.zentix.laws.v1.Reading;
import ua.zentix.laws.v1.Rule;

/** 6. A tornado: a whirl of "wind" rules that walks over the land. What breaks, flies and lands is the library's. */
public final class TwisterMod {

    public interface TwisterGame {
        String world();
        /** Chance for this tick that a storm is born: above 0 only on hot, heavy days. */
        double stormChance();
        /** Where the next storm is to be born: x and z, some 200 to 400 m from a player. */
        double[] birthplace();
        /** Height of the topmost solid or water surface. Must answer for land not in memory too (from the map or the terrain generator). */
        double ground(double x, double z);
        boolean water(double x, double z);
        /** 0xRRGGBB of the top block, as on the game's map. */
        int mapColour(double x, double z);
        /** Green of the sky round this point, 0 to 1. */
        void sky(double x, double z, double green);
        /** Rotating cloud base: 0 at its usual height, 1 touching the ground. */
        void cloudBase(double x, double z, double lowered);
        void unsettleAnimals(double x, double z, double radius, double howMuch);
        void drawFunnel(double x, double y, double z, int colour, double strength, boolean spout);
        /** The engine's flying piece that our storm tore off: whirling sound, camera hints. */
        void pieceFlies(UUID piece, double metresPerSecond);
        /** Turns grass, farmland or snow on top to bare earth. Null: nothing changed there; else the changed block's x, y, z. */
        double[] bareEarth(double x, double z);
        /** The scar for the map, kept with the save. */
        void drawScar(UUID storm, List<double[]> line);
        /** The running storm kept with the save, as {@link Storm#save()} wrote it; null or empty: none. */
        double[] loadStorm();
        void saveStorm(double[] storm);
    }

    private static final String MOD = "twister";
    private static final double DT = 1 / 20.0;
    /** Radius of the strongest wind, m. Real ones 20 to 100; 8 so that a Minecraft street survives on both sides. */
    private static final double CORE = 8;
    /** Balls of half that, in a hexagonal packing: they touch and do not overlap, because rules add up where they do. */
    private static final double BALL = CORE / 2;
    private static final int LEVELS = 4;
    /** m/s: the middle of EF3 (61 to 74 m/s), which takes roofs and wooden walls and leaves masonry. */
    private static final double STRONGEST = 70;
    /** m/s over the ground; real ones 10 to 20, slower so that a player can keep up on a horse. */
    private static final double PACE = 8;
    private static final int WARNING = 60 * 20, TOUCHDOWN = 10 * 20, FADE = 10 * 20;
    /** Ticks between two moves of the whirl: 4 ticks are 1.6 m, under half a ball. */
    private static final int STEP = 4;
    /** s; each change of a rule starts its time anew, so a whirl that nobody moves any more dies by itself. */
    private static final double LEASE = 3;

    private final Laws laws;
    private final TwisterGame game;
    private final Queue<News> heard = new ConcurrentLinkedQueue<>();
    private final Map<UUID, Long> flying = new HashMap<>();
    private final Random chance = new Random();
    private Storm storm;
    private long now;

    public TwisterMod(Laws laws, TwisterGame game) {
        this.laws = laws;
        this.game = game;
        for (Deed old : laws.deeds(MOD)) old.end(); // the whirl is laid anew below; what an earlier run left must not blow on
        laws.hear("broken", heard::add);
        laws.hear("laid", heard::add);
        double[] kept = game.loadStorm();
        if (kept != null && kept.length == Storm.SAVED) storm = new Storm(kept);
    }

    /** A storm by a command or an item; also what {@link #tick} calls by itself on a heavy day. */
    public void summon(double x, double z, double heading, double lifeSeconds) {
        if (storm == null) storm = new Storm(UUID.randomUUID(), x, z, heading, (int) (lifeSeconds * 20));
    }

    public void tick() {
        now++;
        if (storm == null && chance.nextDouble() < game.stormChance()) {
            double[] at = game.birthplace();
            summon(at[0], at[1], chance.nextDouble() * 2 * Math.PI, 150 + chance.nextInt(150));
        }
        for (News n; (n = heard.poll()) != null; ) news(n);
        // A piece that left our sight (unloaded, or "laid" never came) is forgotten after two minutes.
        flying.values().removeIf(since -> now - since > 2400);
        if (storm != null && !storm.tick()) {
            game.saveStorm(new double[0]);
            storm = null;
        } else if (storm != null && now % 100 == 0) {
            game.saveStorm(storm.save());
        }
    }

    private void news(News n) {
        if (storm == null || !storm.cause.id().equals(n.cause().id())) return;
        String piece = n.text("piece");
        if (piece.isEmpty()) return;
        UUID id;
        try {
            id = UUID.fromString(piece);
        } catch (IllegalArgumentException notAnId) {
            return;
        }
        if (n.what().equals("broken")) flying.put(id, now);
        else flying.remove(id);
    }

    private final class Storm {
        static final int SAVED = 11;
        final UUID id;
        final Cause cause;
        final int life;
        final Random whim;
        final List<double[]> line = new ArrayList<>();
        final Deque<Integer> colours = new ArrayDeque<>();
        final Deed[] whirl = new Deed[LEVELS * 19];
        Deed calm, hollow, lift, spout;
        double x, z, heading, turning;
        double lastScarX = -1e9, lastScarZ;
        int age;

        Storm(UUID id, double x, double z, double heading, int life) {
            this.id = id;
            this.x = x;
            this.z = z;
            this.heading = heading;
            this.life = life;
            this.whim = new Random(id.getLeastSignificantBits());
            this.cause = Cause.of(MOD, id, null);
        }

        Storm(double[] s) {
            this(new UUID((long) s[0] << 32 | (long) s[1], (long) s[2] << 32 | (long) s[3]), s[4], s[5], s[6], (int) s[7]);
            age = (int) s[8];
            lastScarX = s[9];
            lastScarZ = s[10];
        }

        double[] save() {
            long a = id.getMostSignificantBits(), b = id.getLeastSignificantBits(); // in halves: a double holds 53 bits
            return new double[] {a >>> 32, a & 0xffffffffL, b >>> 32, b & 0xffffffffL, x, z, heading, life, age, lastScarX, lastScarZ};
        }

        /** False: over. */
        boolean tick() {
            age++;
            if (age <= WARNING) {
                warn(age / (double) WARNING);
                return true;
            }
            int down = age - WARNING;
            if (calm != null) {
                calm.end();
                calm = null;
            }
            double strength = Math.min(1, Math.min(down / (double) TOUCHDOWN, (life + FADE - down) / (double) FADE));
            if (strength <= 0) {
                stop();
                return false;
            }
            turning = turning * 0.98 + (whim.nextDouble() - 0.5) * 0.004; // wanders: about 20 degrees in 10 s
            heading += turning;
            x += Math.cos(heading) * PACE * DT;
            z += Math.sin(heading) * PACE * DT;
            double ground = game.ground(x, z);
            if (age % STEP == 0) blow(ground, strength);
            scar(ground, strength);
            picture(ground, strength);
            return true;
        }

        void warn(double soon) {
            double ground = game.ground(x, z);
            game.sky(x, z, soon);
            game.cloudBase(x, z, 0.5 * soon);
            if (age % 20 == 0) game.unsettleAnimals(x, z, 120, soon);
            // "The wind dies": a rule can only add to the wind, so add its opposite, taken from a reading before ours is there.
            if (calm == null) {
                Place middle = world(x, ground + 10, z);
                double[] wind = laws.read(middle).way("wind");
                if (!Double.isNaN(wind[0])) {
                    calm = laws.hold(Rule.at(middle, 120, cause).plus("wind", -wind[0], -wind[1], -wind[2]).over(WARNING * DT));
                }
            }
        }

        void blow(double ground, double strength) {
            int n = 0;
            for (int level = 0; level < LEVELS; level++) {
                for (int i = 0; i < 19; i++, n++) {
                    double dx = 0, dz = 0; // 1 ball in the middle, 6 round it, 12 round those
                    if (i >= 1 && i <= 6) {
                        double a = (i - 1) * Math.PI / 3;
                        dx = CORE * Math.cos(a);
                        dz = CORE * Math.sin(a);
                    } else if (i >= 7) {
                        double a = (i - 7) * Math.PI / 6;
                        double r = (i - 7) % 2 == 0 ? 2 * CORE : Math.sqrt(3) * CORE;
                        dx = r * Math.cos(a);
                        dz = r * Math.sin(a);
                    }
                    double r = Math.hypot(dx, dz);
                    // Rankine's whirl: rises with the distance inside the core, falls with it outside.
                    double round = STRONGEST * strength * (r <= CORE ? r / CORE : CORE / r);
                    // In at the foot, out at the top: this is what gathers things and throws them along the path.
                    double in = round * (level == 0 ? 0.4 : level == LEVELS - 1 ? -0.3 : 0.1);
                    double up = strength * (i == 0 ? 45 : i <= 6 ? 30 : 4);
                    double ox = r == 0 ? 0 : dx / r, oz = r == 0 ? 0 : dz / r;
                    double wx = -oz * round - ox * in + Math.cos(heading) * PACE;
                    double wz = ox * round - oz * in + Math.sin(heading) * PACE;
                    // The lowest balls stand ON the ground of their own column: a rule knows no walls, so a ball that
                    // reached into a cellar would blow there through a shut hatch.
                    double foot = game.ground(x + dx, z + dz);
                    Rule wind = Rule.at(world(x + dx, foot + BALL + 0.5 + level * 2 * BALL, z + dz), BALL, cause)
                            .plus("wind", wx, up, wz).over(LEASE);
                    if (whirl[n] == null) whirl[n] = laws.hold(wind);
                    else whirl[n].change(wind);
                }
            }
            // 7 % less pressure in the middle: about 7 kPa, measured in strong ones (10 kPa at Manchester, 2003).
            Rule thin = Rule.at(world(x, ground + BALL + 0.5, z), BALL, cause).times("air", 1 - 0.07 * strength).over(LEASE);
            hollow = hollow == null ? laws.hold(thin) : changed(hollow, thin);
            // Not physical: a whole block of planks (600 kg) is no board; 70 m/s press it with about 3 kN, its weight is 6 kN.
            // A third of the weight inside the funnel lets wood circle and stone (2600 kg) not. Clear of the ground, for the same reason as above.
            Rule light = Rule.at(world(x, ground + 2 * CORE, z), 1.5 * CORE, cause).times("weight", 1 - 0.67 * strength).over(LEASE);
            lift = lift == null ? laws.hold(light) : changed(lift, light);

            // Land not in memory is not judged by a rule that has passed when it comes back, but it IS owed gifts.
            // So there the same gust is said as a push: 0.5 * 1.2 kg/m3 * v^2 on the face of the core, for the time it takes to pass.
            if (age % (STEP * 5) == 0 && !laws.read(world(x, ground, z)).known()) {
                double force = 0.5 * 1.2 * STRONGEST * STRONGEST * strength * Math.PI * CORE * CORE / 2;
                double passing = 2 * CORE / PACE;
                laws.give(Gift.at(world(x, ground + BALL, z), CORE, cause)
                        .push(Math.cos(heading) * force * passing, 0.4 * force * passing, Math.sin(heading) * force * passing)
                        .over(passing), 0);
            }

            if (game.water(x, z)) {
                // 200 kg of water a second thrown up at 25 m/s; the lake's own blocks are not taken by a gift, and a lake does not miss them.
                Gift spray = Gift.at(world(x, ground + 1.5, z), 2, cause).put("water", 200 * strength).push(0, 200 * strength * 25, 0).steady();
                if (spout == null) spout = laws.give(spray, 0);
                else spout.change(spray);
            } else if (spout != null) {
                spout.end();
                spout = null;
            }
        }

        private Deed changed(Deed deed, Rule rule) {
            deed.change(rule);
            return deed;
        }

        /** Bare earth is a change of the game's own blocks: ours, said by touched. Trees and houses are broken by the wind itself. */
        void scar(double ground, double strength) {
            if (Math.hypot(x - lastScarX, z - lastScarZ) < 1) return;
            lastScarX = x;
            lastScarZ = z;
            line.add(new double[] {x, ground, z});
            double half = CORE * 0.75 * strength;
            for (double side = -half; side <= half; side++) {
                if (whim.nextDouble() > 0.85) continue; // tufts stay
                double[] b = game.bareEarth(x - Math.sin(heading) * side, z + Math.cos(heading) * side);
                if (b != null) {
                    Place at = world(Math.floor(b[0]) + 0.5, Math.floor(b[1]) + 0.5, Math.floor(b[2]) + 0.5);
                    laws.touched(at, at, cause);
                }
            }
            if (line.size() % 20 == 0) game.drawScar(id, List.copyOf(line));
        }

        void picture(double ground, double strength) {
            colours.add(game.mapColour(x, z));
            if (colours.size() > 60) colours.poll(); // 3 s of ground: it takes that long to carry dust up
            long r = 0, g = 0, b = 0;
            for (int c : colours) {
                r += c >> 16 & 255;
                g += c >> 8 & 255;
                b += c & 255;
            }
            int n = colours.size();
            game.drawFunnel(x, ground, z, (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n), strength, spout != null);
            game.sky(x, z, strength);
            game.cloudBase(x, z, 0.5 + 0.5 * strength);
            if (age % 5 == 0) {
                for (UUID piece : flying.keySet()) {
                    Reading there = laws.read(Place.of(game.world(), piece, 0, 0, 0));
                    double[] v = there.way("speed"); // the word is a guess: Laws.hear promises the speed, Reading lists no word for it
                    double speed = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
                    if (there.known()) game.pieceFlies(piece, Double.isNaN(speed) ? STRONGEST / 2 : speed);
                }
            }
        }

        void stop() {
            for (Deed d : whirl) if (d != null) d.end();
            for (Deed d : new Deed[] {calm, hollow, lift, spout}) if (d != null) d.end();
            game.drawScar(id, List.copyOf(line));
            game.sky(x, z, 0);
            game.cloudBase(x, z, 0);
        }
    }

    private Place world(double x, double y, double z) {
        return Place.of(game.world(), null, x, y, z);
    }
}
