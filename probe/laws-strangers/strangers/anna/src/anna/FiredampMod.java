package anna;

import java.nio.charset.StandardCharsets;
import java.util.*;
import ua.zentix.laws.v1.*;

/**
 * Firedamp. The mod says where coal breathes gas out and where a flame is; rising, spreading, leaking, catching and blasting are the library's.
 * The mod's own: the signs (flame cap, hiss), the animals' and the player's breath, the picture of the running fire.
 */
public final class FiredampMod {
    /** What the mod needs from Minecraft. */
    public interface FiredampGame {
        /** A cluster of coal ore: its middle, its radius and how many blocks it has; the id is made from its position and never changes. */
        record Seam(UUID id, Place middle, double radius, int blocks) {}
        /** Anything that burns or sparks, other than a flame the mod itself drew. {@code place} may stand in the frame of a blaze or of the player who holds the torch. */
        record Flame(UUID id, Place place, double watts, UUID owner) {}
        /** A breathing creature: {@code head} is where it breathes, in the world itself. */
        record Breather(UUID id, Place head, boolean player, boolean small) {}

        /** Seams within 48 blocks of a player that were never reported with {@link #seamOpened}; saved with the world. */
        List<Seam> newSeams();
        void seamOpened(UUID seam);
        /** Where the seam with this id lies; null: no seam has it. */
        Place seamPlace(UUID id);
        /** Torches in hand or placed, lit furnaces, sparking lamps, blazes: within 16 blocks of a player. */
        List<Flame> flames();
        List<Breather> breathers();
        /** Flame drawn at the torch: 0 an ordinary one, 1 tall and blue. */
        void flameCap(UUID flame, double blue);
        void drawFire(Place at, double kelvin);
        void hiss(Place at, double loudness);
        void slump(UUID creature, boolean down);
        void choke(UUID player, double damage);
    }

    private static final String MOD = "firedamp";
    private static final String GAS = "methane";
    // Methane at 20 C and 1 bar: 0.657 kg/m3. It burns from 5 to 15 % by volume (any handbook of mine gas).
    private static final double PURE = 0.657, LEAN = 0.05 * PURE, RICH = 0.15 * PURE;
    // A miner's lamp shows a cap from about 1.25 % on.
    private static final double CAP = 0.0125 * PURE;
    // Coal: 1350 kg a block, about 10 m3 of gas a tonne (a gassy seam) -> 13.5 m3 -> 8.9 kg.
    private static final double GAS_PER_BLOCK = 8.9;
    // The cave is old: a third of it has come out before anyone arrives (est.). The rest takes six hours of play.
    private static final double OLD_SHARE = 0.33, SEEP_SECONDS = 6 * 3600;
    // To bring one cubic metre of air (1.2 kg, 1005 J/kg/K) from 290 K past methane's 810 K: 0.63 MJ; with some over, 0.8 MJ.
    private static final double KINDLE = 0.8e6;
    private static final double BURNING = 900; // K; the coolest flame still seen
    private static final int FIRE_CELLS = 4000;

    private record Cell(String world, int x, int y, int z) {
        Place place() { return Place.of(world, null, x + 0.5, y + 0.5, z + 0.5); }
    }

    private final Laws laws;
    private final FiredampGame game;
    private final Map<UUID, Deed> seeps = new HashMap<>();
    private final Map<UUID, Place> seepPlaces = new HashMap<>();
    private final Map<UUID, Deed> burning = new HashMap<>();
    private final Map<UUID, Place> burningAt = new HashMap<>();
    private final Map<UUID, Integer> ripe = new HashMap<>();
    private final Map<UUID, Double> air = new HashMap<>();
    private final Map<Cell, Integer> watched = new LinkedHashMap<>();
    private final Set<Cell> burnt = new HashSet<>();
    private long now;

    public FiredampMod(Laws laws, FiredampGame game) {
        this.laws = laws;
        this.game = game;
    }

    /** A player strikes flint and steel. */
    public void strikeLight(Place at, UUID player) { kindle(at, player, 0); }

    /** A fuse: the pocket is lit from a safe distance, so many seconds from now. The returned deed can be ended: the fuse is cut. */
    public Deed burnOff(Place at, UUID player, double seconds) { return kindle(at, player, seconds); }

    /** The player has mined the seam away: what it had not yet breathed out goes with the coal. */
    public void seamMined(UUID seam) {
        Deed seep = seeps.remove(seam);
        seepPlaces.remove(seam);
        if (seep != null) seep.end();
    }

    public void tick() {
        if (now++ == 0) wake();
        openSeams();
        tendFlames();
        if (now % 10 == 0) breathe();
        if (now % 40 == 0) hiss();
        watchFire();
    }

    /** Seeps have an end, so they should have gone on by themselves; flames are steady ones, asleep, and belong to a player who may be elsewhere now. */
    private void wake() {
        for (Deed deed : laws.deeds(MOD)) {
            UUID id = deed.cause().id();
            Place seam = game.seamPlace(id);
            if (seam == null) { deed.end(); continue; }
            seeps.put(id, deed);
            seepPlaces.put(id, seam);
        }
    }

    private void openSeams() {
        for (FiredampGame.Seam seam : game.newSeams()) {
            Cause by = Cause.of(MOD, seam.id(), null);
            double kg = seam.blocks() * GAS_PER_BLOCK;
            Gift place = Gift.at(seam.middle(), seam.radius(), by);
            laws.give(place.put(GAS, kg * OLD_SHARE), 0);
            seeps.put(seam.id(), laws.give(place.put(GAS, kg * (1 - OLD_SHARE)).over(SEEP_SECONDS), 0));
            seepPlaces.put(seam.id(), seam.middle());
            game.seamOpened(seam.id());
        }
    }

    /** A flame is heat where it is. Only flames that stand in gas are told: elsewhere a torch is the game's own affair. */
    private void tendFlames() {
        Set<UUID> here = new HashSet<>();
        for (FiredampGame.Flame flame : game.flames()) {
            double gas = gasAt(flame.place());
            game.flameCap(flame.id(), clamp((gas - CAP) / (LEAN - CAP)));
            if (gas <= 0) continue;
            here.add(flame.id());
            Cause by = Cause.of(MOD, flame.id(), flame.owner());
            Gift heat = Gift.at(flame.place(), 0, by).heat(flame.watts()).steady(); // a wooden torch: about 2 kW, a furnace 20 kW
            Deed deed = burning.get(flame.id());
            if (deed == null) burning.put(flame.id(), laws.give(heat, 0));
            else if (!same(burningAt.get(flame.id()), flame.place())) deed.change(heat);
            burningAt.put(flame.id(), flame.place());

            // 2 kW spread over a whole cubic metre never reaches 810 K, though a real flame does in its own small volume. If the library does not see
            // a flame in that, the gas is helped: half a second inside the limits without catching (and every five seconds again), and the metre of air around the torch is kindled.
            boolean mixture = gas >= LEAN && gas <= RICH;
            int ticks = mixture ? ripe.merge(flame.id(), 1, Integer::sum) : 0;
            if (!mixture) ripe.remove(flame.id());
            watch(flame.place());
            if (ticks % 100 == 10 && !(laws.read(flame.place()).get("warmth") > BURNING)) kindle(flame.place(), flame.owner(), 0);
        }
        burning.entrySet().removeIf(e -> {
            if (here.contains(e.getKey())) return false;
            e.getValue().end();
            burningAt.remove(e.getKey());
            ripe.remove(e.getKey());
            return true;
        });
    }

    private Deed kindle(Place at, UUID player, double in) {
        watch(at);
        // Over a quarter of a second: "at once it is a blast".
        return laws.give(Gift.at(at, 0, Cause.of(MOD, UUID.randomUUID(), player)).heat(KINDLE).over(0.25), in);
    }

    private void breathe() {
        Set<UUID> seen = new HashSet<>();
        for (FiredampGame.Breather b : game.breathers()) {
            Reading there = laws.read(b.head());
            if (!there.known()) continue;
            seen.add(b.id());
            double oxygen = there.get("kg/oxygen") / 1.33; // share by volume: pure oxygen has 1.33 kg/m3 at 20 C
            if (Double.isNaN(oxygen)) oxygen = 0.2095 * (1 - clamp(nan0(there.get("kg/" + GAS)) / PURE));
            // Birds fail first, which is why miners carried them: 17 % for them, 14 % for people (people faint near 10 %).
            double limit = b.player() ? 0.14 : b.small() ? 0.17 : 0.15;
            // Half a second of bad air counts by how bad it is; good air gives the breath back three times as fast.
            double debt = Math.max(0, air.getOrDefault(b.id(), 0.0) + (oxygen < limit ? 0.5 * (1 + (limit - oxygen) / 0.05) : -1.5));
            debt = Math.min(debt, 30);
            air.put(b.id(), debt);
            if (b.player()) { if (debt > 10) game.choke(b.id(), 1); }
            else game.slump(b.id(), debt > (b.small() ? 2 : 8));
        }
        air.keySet().retainAll(seen);
    }

    private void hiss() {
        for (Map.Entry<UUID, Place> e : seepPlaces.entrySet()) {
            double gas = gasAt(e.getValue());
            if (gas > 0) game.hiss(e.getValue(), clamp(gas / RICH));
        }
    }

    /** No news tells of burning gas, so the fire is followed by its warmth from block to block, starting at every flame in gas. */
    private void watchFire() {
        List<Cell> hot = new ArrayList<>();
        Iterator<Map.Entry<Cell, Integer>> it = watched.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Cell, Integer> e = it.next();
            Reading there = laws.read(e.getKey().place());
            double warmth = there.get("warmth");
            if (warmth > BURNING) {
                game.drawFire(e.getKey().place(), warmth);
                if (burnt.add(e.getKey())) hot.add(e.getKey());
                e.setValue(40);
            } else if (e.setValue(e.getValue() - 1) <= 0) {
                it.remove();
                burnt.remove(e.getKey());
            }
        }
        for (Cell c : hot)
            for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++)
                if (watched.size() < FIRE_CELLS) watched.putIfAbsent(new Cell(c.world, c.x + dx, c.y + dy, c.z + dz), 40);
    }

    private void watch(Place at) {
        if (at.frame() != null) {
            // A frame's own position in the world cannot be asked for: the breather with that id tells it.
            for (FiredampGame.Breather b : game.breathers()) if (b.id().equals(at.frame())) { at = b.head(); break; }
            if (at.frame() != null) return;
        }
        watched.put(new Cell(at.world(), (int) Math.floor(at.x()), (int) Math.floor(at.y()), (int) Math.floor(at.z())), 40);
    }

    private double gasAt(Place at) { return nan0(laws.read(at).get("kg/" + GAS)); }
    private static double nan0(double v) { return Double.isNaN(v) ? 0 : v; }
    private static double clamp(double v) { return Math.max(0, Math.min(1, v)); }
    private static boolean same(Place a, Place b) {
        return a != null && a.world().equals(b.world()) && Objects.equals(a.frame(), b.frame()) && a.x() == b.x() && a.y() == b.y() && a.z() == b.z();
    }
    /** For the game: the id of a seam from where it is. */
    public static UUID seamId(String world, int x, int y, int z) {
        return UUID.nameUUIDFromBytes((world + "/" + x + "/" + y + "/" + z).getBytes(StandardCharsets.UTF_8));
    }
}
