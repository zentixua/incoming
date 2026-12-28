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
import ua.zentix.incoming.guidance.MissileForecast;
import ua.zentix.incoming.guidance.Route;
import ua.zentix.incoming.nuclear.NuclearStrikes;
import ua.zentix.incoming.registry.ModEntities;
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
 * Post-launch flight law: {@link MissileAutopilot}. The air-launched Kh-101 ({@link ModEntities#KH_101}) flies the same law with its own
 * spec: released high beyond the loaded world ({@link #RELEASE_ABOVE}), it unfolds, starts its engine and sinks to its cruise height; near
 * the target it drops decoy flares ({@link WeaponSpec.Decoys}).
 */
public class CruiseMissileEntity extends StrikeProjectile {
    /** Cruise speed for a missile saved in flight without the {@code cruise_speed} key (2.3.0 and earlier). */
    private static final double LEGACY_CRUISE_SPEED = 11.5;

    /** An air-launched missile leaves its carrier this far above its cruise height, blocks (game, not physical), … */
    public static final double RELEASE_ABOVE = 150;
    /** … at this share of its cruise speed (est.: a carrier slower than the missile). */
    public static final double RELEASE_SPEED = 0.75;
    /** Room it needs to sink from there before its attack begins, blocks: nearer the target it starts already cruising. */
    private static final double RELEASE_ROOM = 1500;

    private final MissileAutopilot autopilot = new MissileAutopilot(airframe());

    /** Interceptors its flares have fooled ({@link WeaponSpec.Decoys#fooled}). */
    private int fooled;

    /** Its autopilot flies past a target inside the turn circle and comes back ({@code MissileAutopilot}). */
    @Override
    protected Route.Turning turning(Vec3 aim) {
        return Route.Turning.of(airframe(), cruiseSpeed(), autopilot.extending(), flightPhase(), flight.pitch(), getY() - aim.y);
    }

    @Override
    protected boolean flyingPast() {
        return autopilot.extending();
    }

    /** Flight ahead as last computed ({@link #forecast}); unsaved: computed again after load. */
    @Nullable
    private MissileForecast forecast;
    /** What {@link #forecast} was computed for: {@link #age}, on the launcher or not, airburst or not, target point, route and its passed points. */
    private int forecastAge, forecastPoint;
    private boolean forecastWaiting, forecastAirBurst;
    private Vec3 forecastAim = Vec3.ZERO;
    @Nullable
    private Route forecastRoute;

    /** Nuclear warhead set to burst above the target: it ends the flight on the first pass over it. */
    private boolean airBurst() {
        return nuclear != null && nuclear.airBurst();
    }

    /** Ticks flown since {@link #forecast} was computed. */
    private int forecastFlown() {
        return forecastWaiting ? 0 : age - forecastAge;
    }

    /**
     * The rest of the flight, flown ahead by the autopilot itself ({@link MissileForecast}). Computed again once a
     * twentieth of it has passed, at every turn point and when the target moves by as much: some twenty simulated ticks
     * per tick of flight at any range.
     */
    private MissileForecast forecast() {
        Vec3 aim = tracker.point();
        int point = route == null ? 0 : route.index();
        boolean waiting = flightPhase().onLauncher();
        boolean fresh = forecast != null && age >= forecastAge && age - forecastAge <= forecast.ticks() / 20 && forecastWaiting == waiting
                && forecastRoute == route && forecastAirBurst == airBurst() && forecastPoint == point && aim.distanceTo(forecastAim) <= forecast.blocks() / 20;
        if (!fresh) {
            forecast = MissileForecast.of(airframe(), autopilot, flight, position(), waiting ? releaseSpeed() : speed, flightPhase(), phaseAge(), route, aim, airBurst());
            forecastAirBurst = airBurst();
            forecastAge = age;
            forecastWaiting = waiting;
            forecastRoute = route;
            forecastPoint = point;
            forecastAim = aim;
        }
        return forecast;
    }

    /** Path to the target as the autopilot will fly it, launch climb and a pass over a target too near included. */
    @Override
    protected double pathToAim() {
        if (tracker == null) return super.pathToAim();
        MissileForecast f = forecast();
        return Math.max(position().distanceTo(tracker.point()), f.blocks() * (1 - (double) forecastFlown() / Math.max(1, f.ticks())));
    }

    @Override
    public int etaTicks() {
        if (tracker == null) return 0;
        int flight = Math.max(0, forecast().ticks() - forecastFlown());
        // the forecast flies the boost itself: what is left on the launcher comes before it
        return flightPhase().onLauncher() ? flight + launchTicksLeft() - airframe().launchProfile().boostTicks() : flight;
    }

    public CruiseMissileEntity(EntityType<? extends CruiseMissileEntity> type, Level level) {
        super(type, level);
    }

    @Override
    public WeaponType weapon() {
        return getType() == ModEntities.KH_101.get() ? WeaponType.KH_101 : WeaponType.MISSILE;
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
        speed = airframe().cruiseSpeed();
        setPhase(FlightPhase.CRUISE);
        if (weapon().spec().rack() == null && dropped(airframe(), start, targetPoint)) {
            super.launch(start.add(0, RELEASE_ABOVE, 0), target, targetPoint, owner);
            speed = RELEASE_SPEED * airframe().cruiseSpeed();
            setPhase(FlightPhase.CLIMB);
        }
    }

    /** Far enough from {@code aim} for an air launch at {@code start} to be flown: sinking, then the pop-up attack. */
    public static boolean dropped(WeaponSpec.Airframe air, Vec3 start, Vec3 aim) {
        return Math.hypot(aim.x - start.x, aim.z - start.z) >= air.attack().terminalRange() + RELEASE_ROOM;
    }

    /** Its flares draw away an interceptor at {@code from} ({@link WeaponSpec.Decoys}: while it drops them, near it, until spent). */
    @Override
    public boolean lures(Vec3 from) {
        WeaponSpec.Decoys d = weapon().spec().decoys();
        if (d == null || tracker == null || fooled >= d.fooled() || from.distanceTo(position()) > d.lure()
                || !d.dropping(bearingTo(tracker.point()).horizontal())) return false;
        fooled++;
        return true;
    }

    @Override
    protected void onRetarget() {
        autopilot.retarget(craft, tracker.point());
    }

    @Override
    protected void serverTick(ServerLevel level) {
        Vec3 aim = updateTarget(level);
        if (launchTick(level)) return;
        Vec3 nav = navPoint(aim);
        // Nuclear warhead, airburst: above the target before reaching ground (the warhead sets burst height).
        if (airBurst() && onFinalLeg() && armed() && bearingTo(aim).horizontal() <= MissileForecast.burstRange(speed)
                && (!isVirtual() || Terrain.ready(level, BlockPos.containing(aim)))) {
            impact(level, aim, null);
            return;
        }
        autopilot.fly(craft, aim, nav, onFinalLeg());
        advance(level, aim, airframe().reachPad());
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
        // Saved at a higher cruise speed (2.3.0 and earlier): now flies at the new one; route speed drops automatically
        // to cruise, but popup would retain the old speed. Remaining path in blocks is speed-independent (range).
        if (savedCruiseSpeed(tag) > airframe().cruiseSpeed()) speed = Math.min(speed, airframe().cruiseSpeed());
        autopilot.load(tag.getCompound("autopilot"));
        fooled = tag.getInt("fooled");
    }

    /** Saved cruise speed; without {@code cruise_speed}, 2.3.0 and earlier. */
    @Override
    protected double savedCruiseSpeed(CompoundTag tag) {
        return tag.contains("cruise_speed") ? tag.getDouble("cruise_speed") : LEGACY_CRUISE_SPEED;
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putDouble("cruise_speed", airframe().cruiseSpeed());
        if (fooled > 0) tag.putInt("fooled", fooled);
        CompoundTag a = new CompoundTag();
        autopilot.save(a);
        tag.put("autopilot", a);
    }
}
