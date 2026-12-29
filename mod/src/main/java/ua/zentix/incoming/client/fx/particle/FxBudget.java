package ua.zentix.incoming.client.fx.particle;

/**
 * Effects particle pool slots ({@link FxPool}). Each particle belongs to a group; a full group rejects new particles:
 * important effects (fire, flashes) do not share slots with long-lived details (spray, ash, sparks, litter), and a
 * long-lived first impact's particles are not evicted by later ones. The pool counts particles denied slots
 * per group ({@link FxPool#refused}).
 */
public enum FxBudget {
    /** Fire: flames, fireball bursts — visible from behind structures too. */
    CLOUD(5120),
    /** Shock rings on the ground. */
    GROUND(3584),
    /** Litter scraps torn by a nuclear wave ({@code NukeDust}). */
    DEBRIS(2560),
    /**
     * Spray behind the nuclear front over water: crest droplets and fallback mist billows. Separate group: the front arc
     * near a camera over a lake spawns hundreds of spray particles per tick and would take nearby land ground-dust slots.
     */
    SPRAY(2048),
    /** Flashes. */
    FLASH(512),
    /** Sparks. */
    SPARK(15360),
    /** Ash, paper and small debris falling around the camera after a nuclear wave (like weather). */
    ASH(3072),
    /** Wisps of dust from cracks and eaves before a nuclear wave ({@code GroundTremble}). */
    VEIL(256);

    final int limit;

    FxBudget(int limit) {
        this.limit = limit;
    }

    /** Maximum simultaneous particles per group. */
    public int limit() {
        return limit;
    }

    /** Total slots across all groups — pool size. */
    static int total() {
        int sum = 0;
        for (FxBudget b : values()) sum += b.limit;
        return sum;
    }
}
