package ua.zentix.incoming.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.entity.flight.FlightAhead;
import ua.zentix.incoming.guidance.DroneAutopilot;
import ua.zentix.incoming.guidance.MissileForecast;
import ua.zentix.incoming.guidance.Route;
import ua.zentix.incoming.registry.ModEntities;
import ua.zentix.incoming.strike.WeaponSpec;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.target.Target;

import java.util.UUID;

/**
 * Shahed-136 kamikaze drone: ≈180 km/h (2.5 blocks/tick). Launcher start: a solid booster under the tail
 * burns ~2 s and is dropped; a pusher propeller then drives the climb and turn onto the route. Cruises above
 * terrain and no lower than target+30; on the final leg dives in an arc when the target is 18° below the horizon
 * and the line to it is clear of blocks; accelerates to 3.5 blocks/tick in the dive. Post-launch flight law: {@link
 * DroneAutopilot}. The jet Shahed-238 ({@link ModEntities#SHAHED_238}) flies the same law with its own spec.
 */
public class DroneEntity extends StrikeProjectile {
    private final DroneAutopilot autopilot = new DroneAutopilot(airframe());

    /** A fast wide-turning one's flight ahead ({@link WeaponSpec.Airframe#flownAhead}): straight legs misjudge its loops. */
    private final FlightAhead ahead = new FlightAhead();

    private void forecast() {
        Vec3 aim = tracker.point();
        boolean waiting = flightPhase().onLauncher();
        ahead.at(age, waiting, false, aim, route, () -> MissileForecast.of(airframe(), autopilot, flight, position(), waiting ? releaseSpeed() : speed,
                flightPhase(), phaseAge(), route, aim, false));
    }

    @Override
    protected double pathToAim() {
        if (tracker == null || !airframe().flownAhead()) return super.pathToAim();
        forecast();
        return Math.max(position().distanceTo(tracker.point()), ahead.blocksLeft(age));
    }

    @Override
    public int etaTicks() {
        if (tracker == null || !airframe().flownAhead()) return super.etaTicks();
        forecast();
        return ahead.ticksLeft(age) + (flightPhase().onLauncher() ? launchTicksLeft() - airframe().launchProfile().boostTicks() : 0);
    }

    /** Its autopilot flies past a target inside the turn circle and comes back ({@code DroneAutopilot}). */
    @Override
    protected Route.Turning turning(Vec3 aim) {
        return Route.Turning.of(airframe(), cruiseSpeed(), autopilot.extending(), flightPhase(), flight.pitch(), getY() - aim.y);
    }

    @Override
    protected boolean flyingPast() {
        return autopilot.extending();
    }

    public DroneEntity(EntityType<? extends DroneEntity> type, Level level) {
        super(type, level);
    }

    @Override
    public WeaponType weapon() {
        return getType() == ModEntities.SHAHED_238.get() ? WeaponType.SHAHED_238 : WeaponType.DRONE;
    }

    /** Already airborne (approach from afar, tests): flight height = max(launch, target+30, terrain+20). */
    @Override
    public void launch(Vec3 pos, Target target, Vec3 targetPoint, @Nullable UUID owner) {
        double y = autopilot.airborneAltitude(pos, targetPoint, surfaceY(level(), pos.x, pos.z));
        Vec3 start = new Vec3(pos.x, y, pos.z);
        super.launch(start, target, targetPoint, owner);
        speed = airframe().cruiseSpeed();
        setPhase(FlightPhase.CRUISE);
    }

    @Override
    public void placeOnLauncher(Vec3 rail, float yaw, float elevation, int readyTicks, int hiddenTicks, Target target, Vec3 targetPoint,
                                @Nullable UUID owner) {
        super.placeOnLauncher(rail, yaw, elevation, readyTicks, hiddenTicks, target, targetPoint, owner);
        autopilot.fromLauncher(rail, targetPoint);
    }

    @Override
    protected void onRetarget() {
        autopilot.retarget(craft);
    }

    @Override
    protected void serverTick(ServerLevel level) {
        Vec3 aim = updateTarget(level);
        if (launchTick(level)) return;
        Vec3 nav = navPoint(aim);
        autopilot.fly(craft, aim, nav, onFinalLeg());
        advance(level, aim, airframe().reachPad());
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        autopilot.load(tag.contains("autopilot") ? tag.getCompound("autopilot") : tag);
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        CompoundTag a = new CompoundTag();
        autopilot.save(a);
        tag.put("autopilot", a);
    }
}
