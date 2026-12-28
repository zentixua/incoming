package ua.zentix.incoming.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.util.Nbt;

/**
 * What leaves a carrier in flight (the B-2's bomb, a spent booster), as the client shows it. The client shows a projectile some
 * ticks behind the server ({@link ArrivalQueue}), but learns of a new entity at once: shown where the server put it, it would
 * stand tens of blocks ahead of its carrier's nose. So it is shown on its carrier's clock: it rides at its place on the carrier
 * until the carrier as shown comes to the point of release, goes on at the same rate from there, and passes over
 * {@link #HANDOVER} ticks to its own clock. The server's flight knows nothing of it.
 *
 * @param carrier  entity id of the carrier
 * @param at       where the server put the released entity
 * @param from     where the carrier was then
 * @param velocity the carrier's, blocks/tick
 * @param seat     from {@code at} to the entity's place on the carrier (a bomb in its bay): presentation, gone over {@link #SEAT_TICKS}
 */
record Release(int carrier, Vec3 at, Vec3 from, Vec3 velocity, Vec3 seat) {
    /** Ticks of flight after release over which the entity passes from its carrier's clock to its own: within the bomb's shortest usual fall (some 20 ticks). */
    static final double HANDOVER = 16;
    /** Ticks of flight after release over which it leaves its place on the carrier for its own path (presentation). */
    static final double SEAT_TICKS = 10;
    /** Farther than this from {@link #at}, blocks, a client that got the entity got it later in its flight. */
    private static final double SAME_PLACE = 0.1;

    /** Share of its own clock, 0 to 1, {@code ticks} after release. */
    static double own(double ticks) {
        return smooth(ticks / HANDOVER);
    }

    /** Offset from its path {@code ticks} after release (negative: still on the carrier). */
    Vec3 offset(double ticks) {
        return offset(seat, ticks);
    }

    static Vec3 offset(Vec3 seat, double ticks) {
        return seat.scale(1 - smooth(ticks / SEAT_TICKS));
    }

    /** Ticks of flight since the release as shown, for a carrier shown at {@code shown}: negative while it has yet to come there. */
    double clock(Vec3 shown) {
        return shown.subtract(from).dot(velocity) / velocity.lengthSqr();
    }

    /** Its place {@code ticks} after release while it flies as its carrier did: on the carrier and in the first moment. */
    Vec3 beside(double ticks) {
        return at.add(velocity.scale(ticks)).add(offset(ticks));
    }

    /** Whether an entity a client got at {@code spawned} was released just now, from a carrier that moved. */
    boolean fresh(Vec3 spawned) {
        return velocity.lengthSqr() > 1e-6 && spawned.distanceToSqr(at) < SAME_PLACE * SAME_PLACE;
    }

    private static double smooth(double x) {
        double k = Math.clamp(x, 0, 1);
        return k * k * (3 - 2 * k);
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("carrier", carrier);
        Nbt.putVec(tag, "at", at);
        Nbt.putVec(tag, "from", from);
        Nbt.putVec(tag, "velocity", velocity);
        Nbt.putVec(tag, "seat", seat);
        return tag;
    }

    /** Null: not released from a carrier (an empty tag). */
    @Nullable
    static Release load(CompoundTag tag) {
        Vec3 at = Nbt.getVec(tag, "at"), from = Nbt.getVec(tag, "from"), velocity = Nbt.getVec(tag, "velocity"), seat = Nbt.getVec(tag, "seat");
        return at == null || from == null || velocity == null || seat == null ? null : new Release(tag.getInt("carrier"), at, from, velocity, seat);
    }

    /**
     * Client: the entity just came; puts it, for the frames before its first tick too, where its carrier is shown and starts
     * {@code arrivals} on the carrier's clock. False: not just released, or the client does not have the carrier.
     */
    boolean begin(Entity e, ArrivalQueue arrivals) {
        if (e.tickCount > 0 || !fresh(e.position()) || !(e.level().getEntity(carrier) instanceof StrikeProjectile c)) return false;
        double now = clock(c.position()), before = clock(new Vec3(c.xo, c.yo, c.zo));
        if (!arrivals.release(new ArrivalQueue.Sample(at.x, at.y, at.z, e.getYRot(), e.getXRot()), velocity, c.arrivals(), now)) return false;
        Vec3 was = beside(before), is = beside(now);
        e.setPos(is);
        e.xo = e.xOld = was.x;
        e.yo = e.yOld = was.y;
        e.zo = e.zOld = was.z;
        return true;
    }
}
