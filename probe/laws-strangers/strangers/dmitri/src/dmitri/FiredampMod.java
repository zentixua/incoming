package dmitri;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import ua.zentix.laws.v1.Cause;
import ua.zentix.laws.v1.Deed;
import ua.zentix.laws.v1.Gift;
import ua.zentix.laws.v1.Laws;
import ua.zentix.laws.v1.Place;
import ua.zentix.laws.v1.Reading;

public final class FiredampMod {
    public interface FiredampGame {
        /** Every open flame now: carried and placed torches, lit furnaces, sparking lamps of tech mods, blazes. */
        List<Flame> flames();
        /** Birds a player brought along, with where they breathe. */
        Map<UUID, Place> birds();
        Map<UUID, Place> miners();
        /** Draw this flame tall and blue; 0 is an ordinary flame. */
        void blueCap(UUID flame, double metres);
        void slump(UUID bird);
        void choke(UUID player);
        Map<UUID, Seam> savedSeams();
        void saveSeam(UUID deed, Seam seam);
    }

    /** {@code player}: who holds or lit it, or null. */
    public record Flame(UUID id, Place tip, UUID player) { }

    public record Seam(Place face, double kgPerSecond) { }

    private static final String MOD = "firedamp";
    private static final String METHANE = "methane"; // guess: the library lists no substance names

    private static final double KG_PER_M3 = 0.668;   // methane at 20 C
    private static final double FLAME_W = 200;       // a hand torch burns about this
    private static final double CAP_FROM = 0.0085;   // safety lamp shows a cap from about 1.25 % by volume
    private static final double LOWER_LIMIT = 0.033; // 5 % by volume
    private static final double BIRD_KG_M3 = 0.10;   // game rule: about 15 %, the bird goes first
    private static final double MAN_KG_M3 = 0.20;    // about 30 %, oxygen down to about 14 %

    private record Burning(Deed deed, Place at) { }

    private final Laws laws;
    private final FiredampGame game;
    private final Map<UUID, Burning> flames = new HashMap<>();
    private final Set<UUID> slumped = new HashSet<>();
    private long ticks;

    public FiredampMod(Laws laws, FiredampGame game) {
        this.laws = laws;
        this.game = game;
        Map<UUID, Seam> seams = game.savedSeams();
        for (Deed deed : laws.deeds(MOD)) {
            Seam seam = seams.get(deed.id());
            if (seam != null) {
                deed.change(seep(seam, deed.cause()));
            } else {
                deed.end();
            }
        }
    }

    /** World generation or a freshly opened pocket: {@code airBlocks} of room, {@code fraction} methane by volume. */
    public void pocket(Place middle, int airBlocks, double fraction) {
        Cause cause = Cause.of(MOD, UUID.randomUUID(), null);
        double radius = Math.max(0.5, Math.cbrt(airBlocks * 3 / (4 * Math.PI)));
        laws.give(Gift.at(middle, radius, cause).put(METHANE, airBlocks * fraction * KG_PER_M3), 0);
    }

    /** A coal face that keeps giving gas; 0.002 kg/s is 3 litres a second, a gassy face. */
    public void seam(Place face, double kgPerSecond) {
        Seam seam = new Seam(face, kgPerSecond);
        Deed deed = laws.give(seep(seam, Cause.of(MOD, UUID.randomUUID(), null)), 0);
        game.saveSeam(deed.id(), seam);
    }

    /** Flint and steel: a spark of a few joules, far over the 0.3 mJ methane needs. */
    public void strike(Place at, UUID player) {
        laws.give(Gift.at(at, 0.5, Cause.of(MOD, UUID.randomUUID(), player)).heat(5).light(0.1), 0);
    }

    public void tick() {
        ticks++;
        Set<UUID> seen = new HashSet<>();
        for (Flame flame : game.flames()) {
            seen.add(flame.id());
            burn(flame);
        }
        flames.entrySet().removeIf(e -> {
            if (seen.contains(e.getKey())) {
                return false;
            }
            e.getValue().deed().end();
            return true;
        });
        if (ticks % 10 == 0) {
            breathe();
        }
    }

    private void burn(Flame flame) {
        Burning now = flames.get(flame.id());
        Gift gift = Gift.at(flame.tip(), 0.3, Cause.of(MOD, flame.id(), flame.player())).heat(FLAME_W).steady();
        if (now == null) {
            flames.put(flame.id(), new Burning(laws.give(gift, 0), flame.tip()));
        } else if (moved(now.at(), flame.tip())) {
            now.deed().change(gift);
            flames.put(flame.id(), new Burning(now.deed(), flame.tip()));
        }
        Reading r = laws.read(flame.tip());
        double gas = r.get("kg/" + METHANE);
        double cap = gas >= CAP_FROM && gas < LOWER_LIMIT ? 0.1 + 0.9 * (gas - CAP_FROM) / (LOWER_LIMIT - CAP_FROM) : 0;
        game.blueCap(flame.id(), cap);
    }

    private static boolean moved(Place a, Place b) {
        double dx = a.x() - b.x(), dy = a.y() - b.y(), dz = a.z() - b.z();
        return !a.world().equals(b.world()) || dx * dx + dy * dy + dz * dz > 0.04;
    }

    private void breathe() {
        game.birds().forEach((bird, at) -> {
            if (laws.read(at).get("kg/" + METHANE) > BIRD_KG_M3 && slumped.add(bird)) {
                game.slump(bird);
            }
        });
        game.miners().forEach((player, head) -> {
            if (laws.read(head).get("kg/" + METHANE) > MAN_KG_M3) {
                game.choke(player);
            }
        });
    }

    private static Gift seep(Seam seam, Cause cause) {
        return Gift.at(seam.face(), 0.5, cause).put(METHANE, seam.kgPerSecond()).steady();
    }
}
