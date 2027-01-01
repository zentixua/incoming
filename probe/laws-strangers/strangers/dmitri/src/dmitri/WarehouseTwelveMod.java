package dmitri;

import java.util.ArrayList;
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

public final class WarehouseTwelveMod {
    /** What the warehouse needs from Minecraft. */
    public interface WarehouseTwelveGame {
        List<UUID> stocks();
        /** Bag blocks still standing; each is 1 t (1 m3 of stacked 50 kg bags is about 1000 kg). */
        List<Place> bags(UUID stock);
        /** Share of the directions around the stock that are closed by blocks, 0..1. */
        double enclosure(UUID stock);
        /** Ears and eyes of the players in the world of {@code near}. */
        Map<UUID, Place> heads(Place near);
        void pop(Place at);
        void flash(Place at);
        void mistDome(Place middle, double radius);
        void boom(UUID player, double pascal);
        /** The block state becomes "spoiled bag". */
        void spoil(Place bag);
        void save(UUID stock, double runawaySeconds, boolean everMelted);
        double savedRunaway(UUID stock);
        boolean savedMelted(UUID stock);
    }

    private static final String MOD = "warehouse_twelve";
    // Substance names are guesses: the library lists none.
    private static final String SMOKE = "smoke";
    private static final String BROWN = "nitrogen_dioxide";

    private static final double BAG_KG = 1000;
    private static final double MELTS_K = 443;        // ammonium nitrate melts at 170 C
    private static final double DECOMPOSES_K = 483;   // fast decomposition from about 210 C
    private static final double DETONABLE_K = 533;    // about 260 C, runaway under confinement
    private static final double CRITICAL_KG = 10_000; // game rule: a small heap only melts and smokes
    private static final double RUNAWAY_S = 240;      // game rule: the "minutes to leave"
    private static final double SELF_HEAT_W = 20_000; // game rule, per decomposing tonne; water can beat it
    private static final double J_PER_KG = 1.5e6;     // TNT equivalent about 0.35 of 4.184 MJ/kg

    private static final class Stock {
        final UUID id;
        final Cause cause;
        Deed grey, brown, self;
        double runaway;
        boolean melted, spoiled;

        Stock(UUID id, UUID player) {
            this.id = id;
            this.cause = Cause.of(MOD, id, player);
        }
    }

    private static final class Blast {
        final Place middle;
        final long start;
        final Map<UUID, Boolean> heard = new HashMap<>();

        Blast(Place middle, long start) {
            this.middle = middle;
            this.start = start;
        }
    }

    private final Laws laws;
    private final WarehouseTwelveGame game;
    private final Map<UUID, Stock> stocks = new HashMap<>();
    private final List<Blast> blasts = new ArrayList<>();
    private long ticks;
    private UUID arsonist;

    public WarehouseTwelveMod(Laws laws, WarehouseTwelveGame game) {
        this.laws = laws;
        this.game = game;
        // Endless gifts sleep after a start; these are remade from the warmth of the bags, so the old ones go.
        for (Deed old : laws.deeds(MOD)) {
            old.end();
        }
    }

    /** The fire next door: 25 MW for two minutes, a fully burning shed. */
    public void fire(Place neighbour, UUID player) {
        arsonist = player;
        Cause cause = Cause.of(MOD, UUID.randomUUID(), player);
        laws.give(Gift.at(neighbour, 3, cause).heat(3e9).over(120), 0);
    }

    /** A bucket (10 L is 10 kg) or one second of a fire hose (about 8 L/s). */
    public void water(Place at, double kg, UUID player) {
        Cause cause = Cause.of(MOD, UUID.randomUUID(), player);
        laws.give(Gift.at(at, 1.5, cause).put("water", kg), 0);
    }

    public void tick() {
        ticks++;
        if (ticks % 20 == 0) {
            for (UUID id : game.stocks()) {
                stock(id);
            }
        }
        blasts.removeIf(this::watch);
    }

    private void stock(UUID id) {
        Stock s = stocks.computeIfAbsent(id, k -> {
            Stock made = new Stock(k, arsonist);
            made.runaway = game.savedRunaway(k);
            made.melted = game.savedMelted(k);
            return made;
        });
        if (s.spoiled) {
            return;
        }
        List<Place> bags = game.bags(id);
        if (bags.isEmpty()) {
            silence(s);
            return;
        }
        int melting = 0, decomposing = 0, known = 0;
        double hottest = 0;
        double x = 0, y = 0, z = 0;
        for (Place bag : bags) {
            x += bag.x();
            y += bag.y();
            z += bag.z();
            Reading r = laws.read(bag);
            if (!r.known()) {
                continue;
            }
            known++;
            double k = r.get("warmth");
            hottest = Math.max(hottest, k);
            if (k >= MELTS_K) {
                melting++;
            }
            if (k >= DECOMPOSES_K) {
                decomposing++;
            }
        }
        if (known == 0) {
            return;
        }
        Place first = bags.get(0);
        Place middle = Place.of(first.world(), first.frame(), x / bags.size(), y / bags.size(), z / bags.size());
        double radius = Math.max(1, Math.cbrt(bags.size() * 3 / (4 * Math.PI)) + 0.5);

        s.melted |= melting > 0;
        s.grey = steady(s.grey, melting > 0, Gift.at(middle, radius, s.cause).put(SMOKE, 0.02 * melting).steady());
        s.brown = steady(s.brown, decomposing > 0,
                Gift.at(middle, radius, s.cause).put(BROWN, Math.min(2, 0.01 * decomposing + 0.002 * s.runaway)).steady());
        s.self = steady(s.self, decomposing > 0,
                Gift.at(middle, radius, s.cause).heat(SELF_HEAT_W * decomposing).steady());

        boolean ripe = hottest >= DETONABLE_K && decomposing * BAG_KG >= CRITICAL_KG && game.enclosure(id) >= 0.6;
        s.runaway = ripe ? s.runaway + 1 : Math.max(0, s.runaway - 2);
        if (s.runaway > 0 && Math.random() < s.runaway / RUNAWAY_S) {
            Place bag = bags.get((int) (Math.random() * bags.size()));
            game.pop(bag);
            Cause cause = Cause.of(MOD, UUID.randomUUID(), null);
            laws.give(Gift.at(bag, 0.5, cause).heat(5_000).light(500), 0); // a pop: about 1 g of explosive
        }
        if (s.runaway >= RUNAWAY_S) {
            detonate(s, middle, radius, bags.size() * BAG_KG);
            return;
        }
        if (s.melted && !s.spoiled && hottest < 350) {
            s.spoiled = true;
            bags.forEach(game::spoil);
            silence(s);
        }
        game.save(id, s.runaway, s.melted);
    }

    private void detonate(Stock s, Place middle, double radius, double kg) {
        silence(s);
        double joules = kg * J_PER_KG;
        // One gift at once is a blast (Gift.heat). Crater, windows, shelter, thrown ships and harm are the library's.
        laws.give(Gift.at(middle, radius, s.cause).heat(joules).light(joules * 0.05), 0);
        // About 1 % of the mass leaves as brown gas, rising over 5 s.
        laws.give(Gift.at(middle, radius + 8, s.cause).put(BROWN, kg * 0.01).heat(joules * 0.02).over(5), 0.5);
        game.flash(middle);
        blasts.add(new Blast(middle, ticks));
        s.runaway = 0;
        game.save(s.id, 0, true);
    }

    /** Follows the pressure the library moves outwards, for the dome and the boom. True: finished. */
    private boolean watch(Blast b) {
        double front = 0;
        for (double d = 8; d <= 600; d += 4) {
            Place p = Place.of(b.middle.world(), b.middle.frame(), b.middle.x() + d, b.middle.y() + 3, b.middle.z());
            if (laws.read(p).get("pressure") > 3_000) {
                front = d;
            }
        }
        if (front > 0) {
            game.mistDome(b.middle, front);
        }
        game.heads(b.middle).forEach((player, head) -> {
            double pa = laws.read(head).get("pressure");
            if (pa > 100 && b.heard.putIfAbsent(player, true) == null) {
                game.boom(player, pa);
            }
        });
        return ticks - b.start > 200;
    }

    private Deed steady(Deed deed, boolean wanted, Gift gift) {
        if (!wanted) {
            if (deed != null) {
                deed.end();
            }
            return null;
        }
        if (deed == null) {
            return laws.give(gift, 0);
        }
        deed.change(gift);
        return deed;
    }

    private void silence(Stock s) {
        s.grey = steady(s.grey, false, null);
        s.brown = steady(s.brown, false, null);
        s.self = steady(s.self, false, null);
    }
}
