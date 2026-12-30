package ua.zentix.incoming.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import ua.zentix.incoming.entity.flight.FlightAhead;
import ua.zentix.incoming.guidance.MissileForecast;
import ua.zentix.incoming.guidance.Pilot;
import ua.zentix.incoming.guidance.Route;
import ua.zentix.incoming.strike.WeaponSpec;

/**
 * A projectile flown by a {@link Pilot} (Shahed, cruise missile): its time to impact is that pilot's flight worked out ahead
 * where straight legs misjudge it ({@link WeaponSpec.Airframe#flownAhead}), and the pilot's decisions are saved with it.
 */
abstract class PilotedEntity extends StrikeProjectile {
    /** The rest of the flight, flown ahead by the pilot itself ({@link MissileForecast}). */
    private final FlightAhead ahead = new FlightAhead();

    PilotedEntity(EntityType<? extends PilotedEntity> type, Level level) {
        super(type, level);
    }

    protected abstract Pilot autopilot();

    /** The warhead bursts above the target: it ends the flight on the first pass over it. */
    protected boolean airBurst() {
        return false;
    }

    private void forecast() {
        Vec3 aim = tracker.point();
        boolean waiting = flightPhase().onLauncher();
        ahead.at(age, waiting, airBurst(), aim, route, () -> MissileForecast.of(airframe(), autopilot(), flight, position(), waiting ? releaseSpeed() : speed,
                flightPhase(), phaseAge(), route, aim, airBurst()));
    }

    /** Path to the target as the autopilot will fly it, launch climb and a pass over a target too near included. */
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
        // the forecast flies the boost itself: what is left on the launcher comes before it
        return ahead.ticksLeft(age) + (flightPhase().onLauncher() ? launchTicksLeft() - airframe().launchProfile().boostTicks() : 0);
    }

    /** Its autopilot flies past a target inside the turn circle and comes back. */
    @Override
    protected Route.Turning turning(Vec3 aim) {
        return Route.Turning.of(airframe(), cruiseSpeed(), flyingPast(), flightPhase(), flight.pitch(), getY() - aim.y);
    }

    @Override
    protected boolean flyingPast() {
        return autopilot().extending();
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        // an old save of a Shahed keeps the decisions beside the rest
        autopilot().load(tag.contains("autopilot") ? tag.getCompound("autopilot") : tag);
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        CompoundTag a = new CompoundTag();
        autopilot().save(a);
        tag.put("autopilot", a);
    }
}
