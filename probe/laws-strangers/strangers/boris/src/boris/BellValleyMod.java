package boris;

import java.util.*;
import ua.zentix.laws.v1.*;

/** Bells, and sound as a thing that travels. */
public final class BellValleyMod {
    public interface BellValleyGame {
        List<Place> listeners();
        /** First solid surface from a point along a unit direction within reach, or null. */
        Place surface(Place from, double dx, double dy, double dz, double reach);
        /** Air volume and wall area of the closed room around a point; null outdoors. */
        Room room(Place at);
        /** The focus of the other dish if both stone dishes are well shaped and face each other, or null. */
        Place otherDish(Place whisperer);
        List<Place> glasses(Place near, double radius);
        double glassPitch(Place glass);
        void swing(Place bell);
        void sound(Place listener, Place from, double hertz, double volume, double seconds, boolean rattle);
        /** Birds, villagers and bears react to a strike of this loudness. */
        void disturb(Place bell, double reach, boolean evening);
        boolean evening();
    }

    public record Room(double volume, double area) {}
    public record Metal(double young, double density) {}
    public record Bell(UUID id, Place at, double diameter, double wall, Metal metal, boolean cracked) {
        /** Strike note of a thick ring: t/D2 times the speed of sound in the metal; 1.62 fits a 1 m, 8 cm bronze bell to A4. */
        public double hertz() {
            return 1.62 * Math.sqrt(metal.young() / metal.density()) * wall / (diameter * diameter);
        }
    }

    public static final Metal BRONZE = new Metal(100e9, 8700), IRON = new Metal(200e9, 7870), GOLD = new Metal(79e9, 19300);

    private record Arrival(long tick, Place listener, Place from, double hertz, double volume, double seconds, boolean rattle) {}

    private final Laws laws;
    private final BellValleyGame game;
    private final Map<UUID, Bell> bells = new HashMap<>();
    private final PriorityQueue<Arrival> coming = new PriorityQueue<>(Comparator.comparingLong(Arrival::tick));
    private long ticks;

    public BellValleyMod(Laws laws, BellValleyGame game) {
        this.laws = laws;
        this.game = game;
    }

    public void hang(Bell bell) { bells.put(bell.id(), bell); }

    public void strike(UUID id) {
        Bell bell = bells.get(id);
        if (bell == null) return;
        game.swing(bell.at());
        double reach = 400 * bell.diameter();        // m in calm mild air: a 1 m bell, 400 m
        Reading air = laws.read(bell.at());
        double warmth = known(air.get("warmth"), 288);
        double speed = 331.3 * Math.sqrt(warmth / 273.15);
        double[] wind = air.way("wind");
        // Colder at the ground than 30 m up bends sound down and carries it about twice as far.
        double above = known(laws.read(up(bell.at(), 30)).get("warmth"), warmth);
        if (above > warmth + 0.5 && !(Math.hypot(wind[0], wind[2]) > 2)) reach *= 2;
        for (Place listener : game.listeners()) hearAt(bell, listener, speed, reach, wind);
        resonate(bell);
        game.disturb(bell.at(), reach / 4, game.evening());
    }

    private void hearAt(Bell bell, Place listener, double speed, double reach, double[] wind) {
        Place from = bell.at();
        if (!listener.world().equals(from.world())) return;
        double d = Math.max(1, distance(from, listener));
        double along = (wind[0] * (listener.x() - from.x()) + wind[2] * (listener.z() - from.z())) / d;
        if (Double.isNaN(along)) along = 0;
        double carried = reach * Math.clamp(1 + along / 10, 0.2, 2);
        double soak = soak(listener);
        double volume = Math.min(1, 10 / d) + 0.05;
        Room room = game.room(listener);
        // Sabine: stone absorbs about 0.02 of what hits it.
        double ring = room == null ? 4 * bell.diameter() : 0.161 * room.volume() / (room.area() * 0.02);
        if (d <= carried * (1 - 0.4 * soak)) {
            queue(d / (speed + along), listener, from, bell.hertz(), volume * (1 - 0.5 * soak), ring * (1 - 0.6 * soak), bell.cracked());
        }
        // One echo: from what stands behind the listener, seen from the bell.
        double dx = (listener.x() - from.x()) / d, dz = (listener.z() - from.z()) / d;
        Place cliff = game.surface(listener, dx, 0, dz, 300);
        if (cliff == null) return;
        double back = distance(listener, cliff);
        if (back > 17 && d + 2 * back <= carried) {
            queue((d + 2 * back) / speed, listener, cliff, bell.hertz(), volume * 0.4 * (1 - soak), ring, bell.cracked());
        }
    }

    /** 0 for bare hard ground, 1 for deep snow or a forest. */
    private double soak(Place listener) {
        Reading under = laws.read(up(listener, -2));
        if (!under.known()) return 0;
        if (under.get("lies/snow") > 10) return 0.8;
        String matter = under.text("matter");
        return matter.equals("snow") ? 0.8 : matter.contains("leaves") ? 0.6 : 0;
    }

    private void queue(double seconds, Place listener, Place from, double hertz, double volume, double ring, boolean rattle) {
        coming.add(new Arrival(ticks + Math.round(seconds * 20), listener, from, hertz, volume, ring, rattle));
    }

    /** What is tuned within 1 % of the strike and stands close begins to hum. */
    private void resonate(Bell struck) {
        for (Bell other : bells.values()) {
            if (other == struck || !other.at().world().equals(struck.at().world())) continue;
            double d = distance(struck.at(), other.at());
            if (d < 20 && Math.abs(other.hertz() / struck.hertz() - 1) < 0.01) hum(other.at(), other.hertz(), d);
        }
        for (Place glass : game.glasses(struck.at(), 8)) {
            if (Math.abs(game.glassPitch(glass) / struck.hertz() - 1) < 0.01) hum(glass, struck.hertz(), distance(struck.at(), glass));
        }
    }

    private void hum(Place source, double hertz, double d) {
        for (Place listener : game.listeners()) {
            double far = distance(source, listener);
            if (far < 16) queue(d / 343 + far / 343, listener, source, hertz, 0.2, 3, false);
        }
    }

    /** A whisper at one dish is heard only at the other. */
    public void whisper(Place whisperer) {
        Place other = game.otherDish(whisperer);
        if (other == null) return;
        for (Place listener : game.listeners()) {
            if (listener.world().equals(other.world()) && distance(listener, other) < 1.5) {
                queue(distance(whisperer, other) / 343, listener, whisperer, 0, 0.6, 1, false);
            }
        }
    }

    public void tick() {
        ticks++;
        while (!coming.isEmpty() && coming.peek().tick() <= ticks) {
            Arrival a = coming.poll();
            game.sound(a.listener(), a.from(), a.hertz(), a.volume(), a.seconds(), a.rattle());
        }
    }

    private static double known(double v, double otherwise) { return Double.isNaN(v) ? otherwise : v; }

    private static Place up(Place p, double dy) { return Place.of(p.world(), p.frame(), p.x(), p.y() + dy, p.z()); }

    private static double distance(Place a, Place b) {
        return Math.sqrt(Math.pow(a.x() - b.x(), 2) + Math.pow(a.y() - b.y(), 2) + Math.pow(a.z() - b.z(), 2));
    }
}
