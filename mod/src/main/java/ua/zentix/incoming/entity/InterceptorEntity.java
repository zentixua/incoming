package ua.zentix.incoming.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.IEntityWithComplexSpawn;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import ua.zentix.incoming.defense.DefenseWorld;
import ua.zentix.incoming.defense.Interceptor;
import ua.zentix.incoming.net.ClientHooks;
import ua.zentix.incoming.registry.ModEntities;

/**
 * Interceptor missile in the world: what players see and hear. Does not fly itself: {@link DefenseWorld} runs
 * flight ({@link Interceptor}) inside and outside the world; this entity is its visual over ticking chunks. The
 * server places it at the flight position each tick; the client draws model, plume, and smoke and plays the
 * engine. Not saved (flight lasts seconds), cannot be shot down, and collides with nothing: flight decides the
 * burst.
 */
public class InterceptorEntity extends Entity implements IEntityWithComplexSpawn {
    @Nullable
    private Interceptor flight;
    /** Ticks since launch (sent to client with spawn packet: launch plume and sound only for a young missile). */
    private int age;
    /** Client: server positions one per tick ({@link ArrivalQueue}); server tick packets arrive unevenly. */
    private final ArrivalQueue arrivals = new ArrivalQueue();
    /**
     * The tip-over jet firing at the server's tick ({@link Interceptor#jet}): sent as it changes, with the position of the same
     * tick (the server sends the move before the entity's data).
     */
    private static final EntityDataAccessor<Vector3f> JET = SynchedEntityData.defineId(InterceptorEntity.class, EntityDataSerializers.VECTOR3);
    /** Client: jet changes by the server tick they arrived with ({@link ArrivalQueue#newest}), played out on the queue's clock. */
    private final java.util.ArrayDeque<Jet> jets = new java.util.ArrayDeque<>();
    /** Client: the jet at the server tick shown this client tick. */
    private Vec3 jet = Vec3.ZERO;

    private record Jet(long tick, Vec3 jet) {}

    public InterceptorEntity(EntityType<? extends InterceptorEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    /** Visual of {@code flight} at its position. */
    public static InterceptorEntity of(ServerLevel level, Interceptor flight) {
        InterceptorEntity e = new InterceptorEntity(ModEntities.INTERCEPTOR.get(), level);
        e.flight = flight;
        e.setUUID(flight.id());
        e.follow(flight);
        e.xo = e.getX();
        e.yo = e.getY();
        e.zo = e.getZ();
        e.yRotO = e.getYRot();
        e.xRotO = e.getXRot();
        return e;
    }

    /** Server: move to the current flight position, model along the nose. */
    public void follow(Interceptor f) {
        Vec3 p = f.position();
        float[] a = f.viewAngles();
        setPos(p.x, p.y, p.z);
        setYRot(a[0]);
        setXRot(a[1]);
        setDeltaMovement(f.direction().scale(f.speed()));
        age = f.age();
        Vec3 j = f.jet();
        entityData.set(JET, new Vector3f((float) j.x, (float) j.y, (float) j.z));
    }

    /**
     * Client: the tip-over jet firing at the moment shown ({@link Interceptor#jet}: products' direction times share of full
     * thrust), zero when none.
     */
    public Vec3 jet() {
        return jet;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key.equals(JET) && level().isClientSide) {
            Vector3f j = entityData.get(JET);
            jets.add(new Jet(arrivals.newest(), new Vec3(j.x, j.y, j.z)));
        }
    }

    public int age() {
        return age;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            ArrivalQueue.Sample s = arrivals.next(getX(), getY(), getZ(), getYRot(), getXRot());
            if (s != null) {
                Vec3 off = arrivals.cameOff();
                lerpPositionAndRotationStep(1, s.x() + off.x, s.y() + off.y, s.z() + off.z, s.yRot(), s.xRot());
            }
            // a jet shows when the drawn missile reaches the server tick it fired at (before any position: at once)
            double shown = arrivals.shown();
            while (!jets.isEmpty() && (Double.isNaN(shown) || jets.peek().tick() <= shown)) jet = jets.poll().jet();
            age++;
            return;
        }
        // Flight ended or continues without this visual (outside ticking chunks, new visual).
        if (flight == null || flight.done() || flight.view() != this) discard();
    }

    /**
     * Client: also over a chunk it does not hold. It is shown some ticks behind the server, at the edge of view still outside, and an entity the client does not tick would stand
     * there for good. On the server as any other.
     */
    @Override
    public boolean isAlwaysTicking() {
        return level().isClientSide;
    }

    /** Client: server positions played out ({@link ArrivalQueue}). */
    public ArrivalQueue arrivals() {
        return arrivals;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distanceSq) {
        // Visible from afar: limited only by server entity tracking range.
        return distanceSq < 512 * 512;
    }

    @Override
    public ItemStack getPickResult() {
        return ItemStack.EMPTY;
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        // Position arrives every server tick: one position per client tick, rather than vanilla's three (the missile would lag behind flight).
        arrivals.add(new ArrivalQueue.Sample(x, y, z, yRot, xRot));
    }

    @Override
    public double lerpTargetX() {
        ArrivalQueue.Sample s = arrivals.latest();
        return s != null ? s.x() : getX();
    }

    @Override
    public double lerpTargetY() {
        ArrivalQueue.Sample s = arrivals.latest();
        return s != null ? s.y() : getY();
    }

    @Override
    public double lerpTargetZ() {
        ArrivalQueue.Sample s = arrivals.latest();
        return s != null ? s.z() : getZ();
    }

    @Override
    public void writeSpawnData(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(age);
        // the game's own packet cuts a speed at 3.9 blocks a tick
        buf.writeVector3f(getDeltaMovement().toVector3f());
    }

    @Override
    public void recreateFromPacket(ClientboundAddEntityPacket packet) {
        super.recreateFromPacket(packet);
        // Vanilla stores the position with the previous (zero) rotation as “previous”, then applies packet rotation: in the first frames the model
        // would turn from south.
        yRotO = getYRot();
        xRotO = getXRot();
    }

    @Override
    public void readSpawnData(RegistryFriendlyByteBuf buf) {
        age = buf.readVarInt();
        // a recording made before has none
        if (buf.isReadable(12)) comeInFlight(new Vec3(buf.readVector3f()));
    }

    /**
     * Client: it was a far flight till now, and goes on from where that was drawn ({@link ArrivalQueue#comeInFlight}). One that leaves its rail beside the player was
     * drawn nowhere and starts where it is.
     */
    private void comeInFlight(Vec3 step) {
        ArrivalQueue.Way way = step.lengthSqr() < 1e-6 ? null : ClientHooks.get().drawnFlight(getUUID(), position(), getYRot(), getXRot(), step);
        if (way == null) return;
        Vec3 is = arrivals.comeInFlight(position(), getYRot(), getXRot(), step, way);
        setPos(is);
        xo = xOld = is.x;
        yo = yOld = is.y;
        zo = zOld = is.z;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(JET, new Vector3f());
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
