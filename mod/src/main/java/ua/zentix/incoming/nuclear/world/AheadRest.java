package ua.zentix.incoming.nuclear.world;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.server.level.ServerPlayer;
import ua.zentix.destruction.api.Distances;
import ua.zentix.incoming.net.S2C;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * How much of a strike's ruins a player is still to be sent, by the distance from their eye: with it the client shares the room it has for pieces among all of them from the first chunk on. Told
 * anew with every chunk, as the plans become known; some seconds old at most. Server thread.
 */
final class AheadRest {
    private final Map<UUID, int[]> near = new HashMap<>(), far = new HashMap<>();

    /** Chunks a player held, was sent, and holds no more: their far picture is to get them. */
    final LongOpenHashSet left = new LongOpenHashSet();

    /** What a chunk counts: the height it loses, and that it changes at all. */
    static int high(RuinPlan plan) {
        return 1 + plan.lowered();
    }

    static void add(int[] rest, double away, int high) {
        rest[Distances.of(away)] += high;
    }

    /** Of the chunks the player holds. */
    void near(UUID player, int[] rest) {
        near.put(player, rest);
    }

    /** Of those only their far picture shows. */
    void far(UUID player, int[] rest) {
        far.put(player, rest);
    }

    /** What was still to come is counted anew: only chunks the wave has not reached are sent from now on. */
    void burst() {
        far.clear();
    }

    /** {@code packet} with what comes after it for this player. */
    S2C.RuinAhead tell(ServerPlayer p, S2C.RuinAhead packet, int high) {
        int[] a = near.get(p.getUUID()), b = far.get(p.getUUID());
        List<Integer> rest = new ArrayList<>(Distances.CLASSES);
        if (a != null || b != null) for (int i = 0; i < Distances.CLASSES; i++) rest.add((a == null ? 0 : a[i]) + (b == null ? 0 : b[i]));
        return packet.with(new S2C.RuinAhead.Coming(high, rest));
    }
}
