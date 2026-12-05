package ua.zentix.incoming.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.guidance.MissileAutopilot;
import ua.zentix.incoming.guidance.Route;
import ua.zentix.incoming.nuclear.NuclearStrikes;
import ua.zentix.incoming.util.Terrain;
import ua.zentix.incoming.strike.WeaponSpec;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.target.Target;

import java.util.UUID;

/**
 * Cruise missile: 160 m/s (8 blocks/tick, ≈580 km/h). Launch from an inclined canister: a launch booster carries
 * it upward (~2 s), separates, and the turbojet starts, accelerating to cruise, descending to terrain-hugging
 * flight 12 blocks above terrain, and following a detour route. On the final leg, 160 blocks from the target, it
 * pops up and dives in an arc, accelerating to 10 blocks/tick. With a nuclear warhead in airburst mode, it
 * detonates above the target.
 *
 * <p>Speed is slower than real (Tomahawk ~250 m/s) so the approach stays visible: witnesses see a real missile
 * kilometers away, whereas in game it appears within render distance (12 chunks, 192 blocks). At 12.5 blocks/tick
 * it would cross that in under a second; at 8 blocks/tick it crosses the view in ~1.3 s and its in-world leg in
 * ~3 s, three times the Shahed's speed (game, not physical).
 * The {@code missile_flight_time} setting determines time to impact: route length is speed × time. The last
 * {@link WeaponSpec.Airframe#visibleLeg} blocks fly in the world (approach strip) when a player is at the target,
 * rather than outside it; otherwise it would appear only within server simulation distance of the player.
 * Post-launch flight law: {@link MissileAutopilot}.
 */
public class CruiseMissileEntity extends StrikeProjectile {
    /** Spec: cruise and dive speeds, turn limits, terrain-hugging height, launch, approach strip. */
    private static final WeaponSpec.Airframe AIR = WeaponSpec.MISSILE.airframe();
    /** Cruise speed for a missile saved in flight without the {@code cruise_speed} key (2.3.0 and earlier). */
    private static final double LEGACY_CRUISE_SPEED = 11.5;

    private final MissileAutopilot autopilot = new MissileAutopilot(AIR);

    /** Its autopilot flies past a target inside the turn circle and comes back ({@code MissileAutopilot}). */
    @Override
    protected Route.Turning turning() {
        return Route.Turning.of(airframe(), cruiseSpeed(), autopilot.extending());
    }

    public CruiseMissileEntity(EntityType<? extends CruiseMissileEntity> type, Level level) {
        super(type, level);
    }

    @Override
    public WeaponType weapon() {
        return WeaponType.MISSILE;
    }

    /**
     * Already airborne (approach from afar, tests): terrain-hugging flight, 12 blocks above terrain and no lower
     * than target+12, raised over terrain just ahead ({@link MissileAutopilot#clearAhead}).
     */
    @Override
    public void launch(Vec3 pos, Target target, Vec3 targetPoint, @Nullable UUID owner) {
        double y = autopilot.airborneAltitude(targetPoint, surfaceY(level(), pos.x, pos.z));
        Vec3 start = new Vec3(pos.x, y, pos.z);
        super.launch(start, target, targetPoint, owner);
        double clear = autopilot.clearAhead(craft, targetPoint);
        if (clear > y) {
            start = new Vec3(pos.x, clear, pos.z);
            super.launch(start, target, targetPoint, owner);
        }
        speed = AIR.cruiseSpeed();
        autopilot.approach(Math.sqrt(targetPoint.subtract(start).horizontalDistanceSqr()));
        setPhase(FlightPhase.CRUISE);
    }

    @Override
    protected void onRetarget() {
        autopilot.retarget(craft, tracker.point());
    }

    /** Route complete: popup only if the final leg to target has room (operator waypoints can leave a short leg). */
    @Override
    protected void onRouteDone(Vec3 aim) {
        autopilot.approach(bearingTo(aim).horizontal());
    }

    @Override
    protected void serverTick(ServerLevel level) {
        Vec3 aim = updateTarget(level);
        if (launchTick(level)) return;
        Vec3 nav = navPoint(aim);
        // Nuclear warhead, airburst: above the target before reaching ground (the warhead sets burst height).
        if (nuclear != null && nuclear.airBurst() && onFinalLeg() && armed() && bearingTo(aim).horizontal() <= speed * 2 + 12
                && (!isVirtual() || Terrain.ready(level, BlockPos.containing(aim)))) {
            impact(level, aim, null);
            return;
        }
        autopilot.fly(craft, aim, nav, onFinalLeg());
        advance(level, aim, AIR.reachPad());
    }

    @Override
    protected void impact(ServerLevel level, Vec3 point, @Nullable Entity hitEntity) {
        if (nuclear == null) {
            super.impact(level, point, hitEntity);
            return;
        }
        detonateNuclear(level, NuclearStrikes.ground(level, point), nuclear.airBurst());
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        autopilot.setPopUp(!tag.contains("pop_up") || tag.getBoolean("pop_up"));
        // Saved at a higher cruise speed (2.3.0 and earlier): now flies at the new one; route speed drops automatically
        // to cruise, but popup would retain the old speed. Remaining path in blocks is speed-independent (range).
        if (savedCruiseSpeed(tag) > AIR.cruiseSpeed()) speed = Math.min(speed, AIR.cruiseSpeed());
    }

    /** Saved cruise speed; without {@code cruise_speed}, 2.3.0 and earlier. */
    @Override
    protected double savedCruiseSpeed(CompoundTag tag) {
        return tag.contains("cruise_speed") ? tag.getDouble("cruise_speed") : LEGACY_CRUISE_SPEED;
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("pop_up", autopilot.popUp());
        tag.putDouble("cruise_speed", AIR.cruiseSpeed());
    }
}
