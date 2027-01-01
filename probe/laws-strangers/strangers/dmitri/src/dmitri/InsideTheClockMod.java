package dmitri;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import ua.zentix.laws.v1.Cause;
import ua.zentix.laws.v1.Deed;
import ua.zentix.laws.v1.Gift;
import ua.zentix.laws.v1.Laws;
import ua.zentix.laws.v1.Place;
import ua.zentix.laws.v1.Reading;
import ua.zentix.laws.v1.Rule;

public final class InsideTheClockMod {
    public interface InsideTheClockGame {
        List<Room> rooms();
        /** The world's day time, ticks. */
        long dayTicks();
        /** Rooms caught in mid turn, with their share done. */
        Map<UUID, Double> savedTurns();
        void saveTurn(UUID room, double share);
        /** Lifts the room's blocks into a moving craft (as a contraption mod does) with everything in it. */
        void lift(Room room);
        /** Moves the craft to this share of its turn, carrying players, cats, chests and builds. */
        void pose(Room room, double share);
        /** Sets the blocks down where they now are. */
        void settle(Room room);
        /** A block in the way of the room's path at this share, or null. */
        Place obstruction(Room room, double share);
        /** Unit direction in which the mechanism bears on that block, in the axes of its frame. */
        double[] driveDirection(Room room, Place block);
        List<Place> looseBalls(Room room);
        void accelerate(Place ball, double x, double y, double z);
        void sound(Place at, String what, double loudness, double pitch);
        double savedHeight();
        void saveHeight(double metres);
    }

    /** {@code low} and {@code high}: the box of the room as it stands; {@code gear}: where its gear block sits. */
    public record Room(UUID id, Place low, Place high, Place gear, int turnsAtHour) { }

    private static final String MOD = "clock";
    private static final long HOUR_TICKS = 1000;      // an hour of the game's day
    private static final double TURN_S = 30;
    private static final double FULL_DROP = 20;       // m the weights can fall
    private static final double DROP_PER_DAY = 2;     // game rule: ten days to run down
    private static final double SLOWS_UNDER = 14;    // game rule: under half speed a week after winding
    private static final double DRIVE_N = 2e7;        // crushes planks (about 5 MPa on 1 m2), not obsidian

    private static final class Turning {
        final Room room;
        double share;
        Deed jam;
        Place jammedAt;

        Turning(Room room) {
            this.room = room;
        }
    }

    private final Laws laws;
    private final InsideTheClockGame game;
    private final Map<UUID, Turning> turning = new HashMap<>();
    private double height;
    private long ticks;

    public InsideTheClockMod(Laws laws, InsideTheClockGame game) {
        this.laws = laws;
        this.game = game;
        this.height = game.savedHeight();
        // A jam left from before the start is found again by the turn itself.
        for (Deed deed : laws.deeds(MOD)) {
            deed.end();
        }
        // Rooms caught in mid turn are still crafts: carry on from where they were.
        Map<UUID, Double> saved = game.savedTurns();
        for (Room room : game.rooms()) {
            Double share = saved.get(room.id());
            if (share != null && share < 1) {
                Turning t = new Turning(room);
                t.share = share;
                turning.put(room.id(), t);
            }
        }
    }

    public void wind(double metres) {
        height = Math.min(FULL_DROP, height + metres);
        game.saveHeight(height);
    }

    /** 1: on time; falls once the weights have under 14 m left; 0: stands. */
    private double pace() {
        return Math.min(1, height / SLOWS_UNDER);
    }

    public void tick() {
        ticks++;
        height = Math.max(0, height - DROP_PER_DAY / (24 * HOUR_TICKS));
        if (ticks % 1200 == 0) {
            game.saveHeight(height);
        }
        long time = game.dayTicks();
        long hour = time / HOUR_TICKS;
        if (time % HOUR_TICKS == 0 && pace() > 0) {
            for (Room room : game.rooms()) {
                if (hour % 24 == room.turnsAtHour() && !turning.containsKey(room.id())) {
                    // "falls": what is lifted out lets nothing come down.
                    Cause cause = Cause.of(MOD, UUID.randomUUID(), null).spares("falls");
                    game.lift(room);
                    laws.touched(room.low(), room.high(), cause);
                    turning.put(room.id(), new Turning(room));
                }
            }
        }
        turning.values().removeIf(t -> turn(t.room, t));
    }

    /** True: the room is down again. */
    private boolean turn(Room room, Turning t) {
        Gear gear = gear(room);
        double step = pace() * gear.speed() / (TURN_S * 20);
        double next = Math.min(1, t.share + step);
        Place block = game.obstruction(room, next);
        if (block != null) {
            strain(room, t, block);
            return false;
        }
        if (t.jam != null) {
            t.jam.end();
            t.jam = null;
        }
        if (step == 0) {
            return false; // run down in the middle of a turn: it stands there
        }
        t.share = next;
        game.pose(room, next);
        game.saveTurn(room.id(), next);
        for (Place ball : game.looseBalls(room)) {
            double[] g = laws.read(ball).way("weight");
            if (!Double.isNaN(g[0])) {
                game.accelerate(ball, g[0], g[1], g[2]);
            }
        }
        if (ticks % 10 == 0) {
            game.sound(room.gear(), "gears", gear.loudness(), 0.5 + 0.5 * pace());
            // The gears through the ground: a faint shake, 0.2 m/s2, for half a second.
            laws.hold(Rule.at(room.gear(), 16, Cause.of(MOD, UUID.randomUUID(), null))
                    .plus("ground", 0, 0.2 * gear.loudness(), 0).over(0.5));
        }
        if (t.share < 1) {
            return false;
        }
        game.settle(room);
        laws.touched(room.low(), room.high(), Cause.of(MOD, UUID.randomUUID(), null));
        return true;
    }

    /** The drive leans on what is in the way; whether it holds is the library's business. */
    private void strain(Room room, Turning t, Place block) {
        double[] d = game.driveDirection(room, block);
        if (t.jam == null || block.x() != t.jammedAt.x() || block.y() != t.jammedAt.y() || block.z() != t.jammedAt.z()) {
            if (t.jam != null) {
                t.jam.end();
            }
            double force = DRIVE_N * pace();
            t.jam = laws.give(Gift.at(block, 0.4, Cause.of(MOD, UUID.randomUUID(), null))
                    .push(force * d[0], force * d[1], force * d[2]).steady(), 0);
            t.jammedAt = block;
        }
        if (ticks % 20 == 0) {
            Reading r = laws.read(block);
            double load = r.get("load");
            game.sound(room.gear(), "strain", 1, Double.isNaN(load) ? 1 : 0.6 + Math.min(1, load));
        }
    }

    private record Gear(double speed, double loudness) { }

    /** What the gear is made of decides how its wing runs. */
    private Gear gear(Room room) {
        Reading r = laws.read(room.gear());
        String matter = r.known() ? r.text("matter") : "";
        if (matter.contains("steel")) {
            return new Gear(1.05, 0.6);
        }
        if (matter.contains("copper")) {
            return new Gear(1, 0.4);
        }
        if (matter.contains("wood") || matter.contains("oak")) {
            return new Gear(0.8, 0.3); // wooden teeth slip
        }
        double bears = r.get("bears");
        return new Gear(bears > 1e8 ? 1 : 0.7, 0.8);
    }
}
