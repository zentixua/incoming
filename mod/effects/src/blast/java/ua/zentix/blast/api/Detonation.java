package ua.zentix.blast.api;

import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.Cause;
import ua.zentix.blast.law.Charge;
import ua.zentix.blast.run.Blasts;
import ua.zentix.blast.run.Ordered;

/**
 * A charge known by its kilograms, not an explosion of the game: {@link #of} it, add what is known of how it came there, {@link #go}. Wave, gases, harm,
 * crater, look and sound follow from the laws; heat goes to {@link ua.zentix.base.api.Consequences} of the cause's origin. Other mods hear of it as of any
 * explosion ({@code ExplosionEvent}); {@link ua.zentix.base.api.OwnExplosions} tells them its cause and kilograms.
 *
 * @param at      its middle, blocks
 * @param kg      TNT; more than {@link Charge#MOST} counts as that
 * @param way     unit way the body came; {@link Vec3#ZERO}: it lay or hung there
 * @param into    way into the face it lies on or stands in; null: it hangs in the air, or lies on the ground if that is right below
 * @param deep    under that face, m; the point {@code at} is on the face then. The deeper, the less comes out as wave and fire, the more is thrown out, down to a cube root of kg; in a craft it goes off in the open that far on
 * @param pierced what the body went through on its way: no more in the way of the wave, and gone with it
 * @param fuel    burning liquid it strews, kg
 * @param body    the entity that carried it, and is not hurt by it; null: none
 * @param source  how those it kills die; null: as by any explosion of the cause's player
 * @param shown   players see and hear it as a blast of ours; false: whoever asked shows it
 * @param stays   share of its gases that is shown where it goes off; the rest leaves through openings whoever asked tells of ({@link ua.zentix.base.api.Vents})
 */
public record Detonation(Vec3 at, double kg, Cause cause, Vec3 way, @Nullable Direction into, double deep, List<BlockPos> pierced, double fuel, @Nullable Entity body, @Nullable DamageSource source, boolean shown, double stays) {
    public enum Answer {
        WENT_OFF,
        /** Another mod, such as a claim, cancelled the explosion, or its laws have failed (see the log): nothing has happened. */
        REFUSED,
        /** The chunk of its place is not in memory. */
        NOT_READY
    }

    public Detonation {
        if (!(kg > 0)) throw new IllegalArgumentException("kg: " + kg);
        kg = Charge.held(kg);
        pierced = List.copyOf(pierced);
    }

    /** @param cause of this event alone: land that a listener keeps from the charge is closed to it for good ({@link ua.zentix.base.api.BlockWriter#close}) */
    public static Detonation of(Vec3 at, double kg, Cause cause) {
        return new Detonation(at, kg, cause, Vec3.ZERO, null, 0, List.of(), 0, null, null, true, 1);
    }

    public Detonation flying(Vec3 way, List<BlockPos> pierced) {
        return new Detonation(at, kg, cause, way.normalize(), into, deep, pierced, fuel, body, source, shown, stays);
    }

    public Detonation on(Direction into, double deep) {
        return new Detonation(at, kg, cause, way, into, deep, pierced, fuel, body, source, shown, stays);
    }

    public Detonation fuel(double kg) {
        return new Detonation(at, this.kg, cause, way, into, deep, pierced, kg, body, source, shown, stays);
    }

    public Detonation by(@Nullable Entity body, @Nullable DamageSource source) {
        return new Detonation(at, kg, cause, way, into, deep, pierced, fuel, body, source, shown, stays);
    }

    /** Laws, harm, events and heat as ever, but no picture and no sound: whoever asks for it shows it. */
    public Detonation unseen() {
        return new Detonation(at, kg, cause, way, into, deep, pierced, fuel, body, source, false, stays);
    }

    /** The asker tells by {@link ua.zentix.base.api.Vents} where all but this share of its gases goes, so its smoke is not shown twice. */
    public Detonation stays(double share) {
        return new Detonation(at, kg, cause, way, into, deep, pierced, fuel, body, source, shown, Math.clamp(share, 0, 1));
    }

    /**
     * Goes off some ticks later: all charges of one tick are counted over the world as it stands at its end, and only then break it, so a salvo does not
     * depend on its order. Server thread.
     *
     * @param then told once, on the server thread: at once if it does not go off, else when it does; never if the world closes before
     */
    public void go(ServerLevel level, Consumer<Answer> then) {
        go(level, then, () -> {});
    }

    /**
     * @param gone called once after it went off, when the last block it took has left the world, some ticks later: what is put there now, a fire or a crack,
     *             does not get in the way of its front. Never if the world closes before
     */
    public void go(ServerLevel level, Consumer<Answer> then, Runnable gone) {
        Ordered.go(level, this, then, gone);
    }

    public void go(ServerLevel level) {
        go(level, a -> {});
    }

    /** Whether a word said {@link #ahead} is of any use: else nobody need work out where a round will burst. */
    public static boolean foresees() {
        return ua.zentix.blast.run.Bursts.on;
    }

    /**
     * Says that this charge will go off in so many ticks, if all goes on as it does: what it will break is worked out meanwhile. Nobody sees or hears anything of it, and nothing has to come of it: it may be said anew when the place
     * moves, and a charge that goes off otherwise is counted as if nothing had been said. Server thread.
     *
     * @param who whoever brings it, by {@code equals}: what it has said before is forgotten
     */
    public void ahead(ServerLevel level, Object who, int ticks) {
        Blasts.ALL.ahead(level, who, this, ticks);
    }

    /** What {@code who} has said by {@link #ahead} will not come: nobody works at it any longer. Server thread. */
    public static void off(ServerLevel level, Object who) {
        Blasts.ALL.off(level, who);
    }
}
