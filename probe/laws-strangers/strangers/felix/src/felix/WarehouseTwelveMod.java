package felix;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.UUID;
import ua.zentix.laws.v1.Cause;
import ua.zentix.laws.v1.Gift;
import ua.zentix.laws.v1.Laws;
import ua.zentix.laws.v1.Place;

/**
 * A store of ammonium nitrate. The bag block is the mod's; the library does not know what it is made of, so the mod watches
 * the warmth the library gives it and says the fumes, the self-heating and the explosion.
 */
public final class WarehouseTwelveMod {
    public interface WarehouseTwelveGame {
        List<Place> stacks();                        // every bag block (1000 kg) that is not spoiled
        double enclosed(Place at);                   // 0 open ground .. 1 shut in on all sides
        void spoil(Place at);                        // the block becomes spoiled bags
        void remove(List<Place> blocks);
        void smoke(Place at, int rgb);               // coloured puff for the eye
        void pop(Place at);                          // pops and sparks, seen and heard
        List<UUID> players();
        Place at(UUID body);
        void flash(UUID player, Place from);
        void mist(Place centre, double radius);      // the white dome
        void sound(UUID player, String id, Place from, double volume);
    }

    private static final String MOD = "warehousetwelve";
    private static final double KG = 1000;
    private static final double TNT = 4.184e6;       // J/kg
    private static final double MELT = 443, DECOMPOSE = 503, RUNAWAY = 540;   // K; AN melts at 443, gives off gas above about 500
    private static final int STOCK = 200;            // fewer blocks than this only melt and burn off

    private static final class Stack {
        boolean melted; int decomposing;             // seconds spent above DECOMPOSE
    }
    private record Later(long at, Runnable run) {}

    private final Laws laws;
    private final WarehouseTwelveGame game;
    private final Map<String, Stack> state = new HashMap<>();
    private final PriorityQueue<Later> later = new PriorityQueue<>((a, b) -> Long.compare(a.at, b.at));
    private final UUID event = UUID.randomUUID();
    private Place blast;
    private double front;
    private long now, blewAt = -1;

    public WarehouseTwelveMod(Laws laws, WarehouseTwelveGame game) {
        this.laws = laws;
        this.game = game;
    }

    /** A bucket or a hose: kg of water on a block. Taking 1 kg of water from 288 K to steam takes 2.6 MJ. */
    public void water(Place at, double kg, UUID player) {
        Cause cause = Cause.of(MOD, event, player);
        laws.give(Gift.at(at, 0, cause).put("water", kg).heat(-kg * 2.6e6).over(1), 0);
        Stack s = state.get(key(at));
        if (s != null) s.decomposing = Math.max(0, s.decomposing - 30);
    }

    public void tick() {
        now++;
        while (!later.isEmpty() && later.peek().at <= now) later.poll().run.run();
        if (blewAt >= 0) dome();
        if (now % 20 == 0) watch();
    }

    /** Once a second: each stack by its warmth. */
    private void watch() {
        List<Place> stacks = game.stacks();
        Cause cause = Cause.of(MOD, event, null);
        Place trigger = null;
        for (Place at : stacks) {
            double t = laws.read(at).get("warmth");
            if (Double.isNaN(t)) continue;
            Stack s = state.computeIfAbsent(key(at), k -> new Stack());
            Place above = Place.of(at.world(), at.frame(), at.x(), at.y() + 1, at.z());
            if (t < MELT) {
                s.decomposing = 0;
                if (s.melted && t < MELT - 40) {
                    game.spoil(at);
                    laws.touched(at, at, cause);
                    state.remove(key(at));
                }
                continue;
            }
            s.melted = true;
            laws.give(Gift.at(above, 0, cause).put("smoke", 0.5).over(1), 0);
            if (t < DECOMPOSE) {
                game.smoke(above, 0x9a9a9a);
                continue;
            }
            s.decomposing++;
            game.smoke(above, 0xa04a28);
            if (Math.random() < 0.1) game.pop(at);
            // Self-heating doubles every 10 K; 20 kW a tonne at the start (est.), only as far as the heat cannot get out.
            double watts = 2e4 * Math.pow(2, Math.min(8, (t - DECOMPOSE) / 10)) * game.enclosed(at);
            laws.give(Gift.at(at, 0, cause).heat(watts).over(1), 0);
            // Brown fumes: about 0.1 kg a second from a tonne (est.).
            laws.give(Gift.at(above, 0, cause).put(MOD + ":nitrogen_dioxide", 0.1).over(1), 0);
            // Three minutes of warnings at the least.
            if (t > RUNAWAY && s.decomposing >= 180 && game.enclosed(at) > 0.7) trigger = at;
        }
        if (trigger != null && stacks.size() >= STOCK) explode(trigger.world(), new ArrayList<>(stacks), cause);
    }

    private void explode(String world, List<Place> stacks, Cause cause) {
        double x = 0, y = 0, z = 0;
        int n = 0;
        for (Place p : stacks) {
            if (!p.world().equals(world)) continue;
            x += p.x();
            y += p.y();
            z += p.z();
            n++;
        }
        Place centre = Place.of(world, null, x / n, y / n, z / n);
        game.remove(stacks);
        for (Place p : stacks) {
            laws.touched(p, p, cause);
            state.remove(key(p));
        }
        // AN is worth about 0.35 of its weight in TNT. Radius: a ball as large as the stock.
        double energy = n * KG * 0.35 * TNT;
        double radius = Math.cbrt(3.0 * n / (4 * Math.PI));
        laws.give(Gift.at(centre, radius, cause).heat(energy), 0);
        // The reddish cloud: hot smoke that rises, a second later, drawn red by the game.
        Place over = Place.of(world, null, centre.x(), centre.y() + radius + 2, centre.z());
        laws.give(Gift.at(over, radius, cause).put("smoke", n * 20).heat(energy * 0.05).over(20), 1);
        laws.give(Gift.at(over, radius, cause).put(MOD + ":nitrogen_dioxide", n * 5).over(20), 1);
        blast = centre;
        blewAt = now;
        front = radius;
        for (UUID player : game.players()) {
            Place at = game.at(player);
            if (!at.world().equals(world)) continue;
            double d = Math.sqrt(Math.pow(at.x() - centre.x(), 2) + Math.pow(at.y() - centre.y(), 2)
                    + Math.pow(at.z() - centre.z(), 2));
            game.flash(player, centre);
            later.add(new Later(now + Math.round(d / 343 * 20),
                    () -> game.sound(player, "warehousetwelve:blast", centre, Math.min(1, 500 / d))));
        }
        for (int s = 1; s <= 120; s += 2) {
            later.add(new Later(now + s * 20L, () -> game.smoke(over, 0xa04a28)));
        }
    }

    /** The mist follows the library's front as read on four bearings, while it is strong enough to condense (over 20 kPa). */
    private void dome() {
        if (now - blewAt > 60) {
            blewAt = -1;
            return;
        }
        double found = -1;
        for (int i = 0; i < 4; i++) {
            double a = Math.PI / 2 * i;
            for (double r = front + 4; r <= front + 40; r += 4) {
                Place p = Place.of(blast.world(), null, blast.x() + Math.cos(a) * r, blast.y() + 8, blast.z() + Math.sin(a) * r);
                if (laws.read(p).get("pressure") > 2e4) found = Math.max(found, r);
            }
        }
        if (found < 0) return;
        front = found;
        game.mist(blast, front);
    }

    private static String key(Place p) {
        return p.world() + " " + (long) Math.floor(p.x()) + " " + (long) Math.floor(p.y()) + " " + (long) Math.floor(p.z());
    }
}
