package ua.zentix.incoming.client.fx;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.Sea;
import ua.zentix.incoming.client.ClientWeaponSpec;
import ua.zentix.incoming.client.far.FarBlasts;
import ua.zentix.incoming.client.far.FarView;
import ua.zentix.base.api.Air;
import ua.zentix.incoming.client.fx.plume.Flame;
import ua.zentix.incoming.client.fx.plume.FlameModel;
import ua.zentix.incoming.client.fx.plume.NozzleGlow;
import ua.zentix.incoming.client.fx.plume.TrailModel;
import ua.zentix.incoming.client.fx.plume.TrailModel.Trail;
import ua.zentix.incoming.client.fx.particle.Fx;
import ua.zentix.incoming.client.fx.layer.FxAtlas;
import ua.zentix.incoming.client.fx.layer.FxLights;
import ua.zentix.incoming.client.fx.smoke.Wisps;
import ua.zentix.incoming.client.matter.MatterGame;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.FirePlume;
import ua.zentix.incoming.client.fx.smoke.Puffs;
import ua.zentix.incoming.client.fx.smoke.SmokeClock;
import ua.zentix.incoming.client.fx.smoke.ThinSmoke;
import ua.zentix.incoming.defense.InterceptorSpec;
import ua.zentix.incoming.entity.BomberEntity;
import ua.zentix.incoming.guidance.Ballistics;
import ua.zentix.incoming.entity.BunkerBusterEntity;
import ua.zentix.incoming.entity.CruiseMissileEntity;
import ua.zentix.incoming.entity.DebrisEntity;
import ua.zentix.incoming.entity.DroneEntity;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.entity.IcbmEntity;
import ua.zentix.incoming.entity.InterceptorEntity;
import ua.zentix.incoming.entity.LauncherEntity;
import ua.zentix.incoming.entity.LoiterEntity;
import ua.zentix.incoming.entity.RocketEntity;
import ua.zentix.incoming.entity.SpentBoosterEntity;
import ua.zentix.incoming.entity.StrikeProjectile;
import ua.zentix.incoming.util.Local;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Engines in flight: plume (drawn by {@link ua.zentix.incoming.client.render.StrikeProjectileRenderer} from
 * {@link #plume}), fire and flashes on ignition and launch rail exit, sparks. Engine smoke is not drawn as particles: the trail is a ribbon along path
 * points at every width ({@code client.far.FarFlightView}, law — {@link TrailModel}); the launch cloud is the
 * matter engine's ({@code MatterGame.jet}: products while the jet strikes the ground, and dust it lifts).
 */
public final class Exhaust {
    /**
     * Plume in projectile coordinates: nozzle exit at (0, {@code y}, {@code z}) (nose along +Z), plume at projectile altitude, jet fraction
     * {@code near} (from 0.8 render distance, distant light from the same plume replaces the jet). Eye adaptation belongs to the effects layer
     * that draws it ({@code PlumeRenderer}): the same as for distant plume light.
     */
    public record Plume(float y, float z, Flame flame, float near) {
        /** Same jet, dimmed by factor k (distant plume light replaces it at the render boundary). */
        public Plume dimmed(float k) {
            return new Plume(y, z, flame, near * k);
        }
    }

    private static final class State {
        /** Player camera is on this projectile (on-board video). */
        boolean onboard;
        Vec3 pad;
        /** Front end of the MLRS tube the rocket exited. */
        Vec3 muzzle;
        /** The motor's start burst ({@link #burst}) and the rail-exit burst were shown (once each, on the first tick the client sees). */
        boolean started, exited;
    }

    private static final Map<StrikeProjectile, State> STATES = new WeakHashMap<>();

    private Exhaust() {}

    /** Once per client tick for each flying projectile. */
    public static void tick(StrikeProjectile e) {
        if (!(e.level() instanceof ClientLevel level)) return;
        State s = STATES.computeIfAbsent(e, k -> new State());
        s.onboard = Minecraft.getInstance().getCameraEntity() == e;
        switch (e) {
            case IcbmEntity icbm -> icbm(level, icbm, s);
            case CruiseMissileEntity m -> missile(level, m, s);
            case DroneEntity d -> drone(level, d, s);
            case RocketEntity rk -> rocket(level, rk, s);
            case BunkerBusterEntity b -> bomb(level, b, s);
            case LoiterEntity l -> loiter(level, l, s);
            default -> {}
        }
    }

    /**
     * Current engine plume, or null — unlit: spec phase plume by the laws ({@link FlameModel}: same as distant plume
     * light) at projectile altitude. No pulsation: jet turbulence is thousands of hertz and averages over a frame.
     */
    @Nullable
    public static Plume plume(StrikeProjectile e, float partial) {
        if (!e.isActive() || !(e.level() instanceof ClientLevel level)) return null;
        ClientWeaponSpec.ClientAirframe a = nozzles(e);
        // booster thrust share follows the curve (rise, decay toward separation), with fractional ticks: plume fades without steps
        ClientWeaponSpec.Stage stage = a.far().stage(e.flightPhase(), e.phaseAge() + partial, e.airframe().thrust());
        Flame f = stage.flame(e.getY(), Sea.of(level));
        if (f == null) return null;
        ClientWeaponSpec.At n = a.nozzle(stage);
        return new Plume((float) n.y(), (float) n.z(), f, 1);
    }

    /** Hot booster nozzle on the projectile: appearance at this instant and exit in projectile coordinates (nose along +Z). */
    public record Hot(NozzleGlow.Shine shine, ClientWeaponSpec.At at) {}

    /**
     * Hot launch-booster nozzle while attached to the projectile ({@link NozzleGlow}: real time, the in-game acceleration plateau
     * compressed into the real one); null — no booster, separated, or nozzle not yet computed.
     */
    @Nullable
    public static Hot hot(StrikeProjectile e, float partial) {
        if (!e.isActive() || !e.flightPhase().boosterLit()) return null;
        ClientWeaponSpec.At at = nozzles(e).boosterNozzle();
        NozzleGlow g = at == null ? null : ClientWeaponSpec.nozzleGlow(e.weapon());
        if (g == null) return null;
        return new Hot(g.at(g.seconds(e.flightPhase(), e.phaseAge() + partial)), at);
    }

    /** Entity nozzles from the client spec (B-2 and its bomb have their own). */
    private static ClientWeaponSpec.ClientAirframe nozzles(StrikeProjectile e) {
        return ClientWeaponSpec.of(e.weapon()).airframe(!(e instanceof BomberEntity));
    }

    /** Point in projectile axes to world coordinates. */
    private static Vec3 at(StrikeProjectile e, ClientWeaponSpec.At p) {
        return Local.at(e.position(), e.getYRot(), e.getXRot(), p.x(), p.y(), p.z());
    }

    // ---------------------------------------------------------------- Shahed

    /** Booster launch; afterwards, thin bluish piston-engine exhaust as a ribbon only. */
    private static void drone(ClientLevel level, DroneEntity e, State s) {
        booster(level, e, s);
    }

    /** The loitering munition's catapult: one small white billow behind it as it is thrown off the rail (4 m² of mist at 4 m/s, est.). */
    private static void loiter(ClientLevel level, LoiterEntity e, State s) {
        if (s.started || e.flightPhase() != FlightPhase.IGNITION) return;
        s.started = true;
        if (e.phaseAge() >= BURST_TICKS) return;
        Vec3 back = Local.offset(e.getYRot(), e.getXRot(), 0, 0, -1);
        MatterGame.puff(e.position().add(back.scale(2)), 4, 0.5, back.scale(4), e.getId());
    }

    // ---------------------------------------------------------------- MLRS

    /**
     * Grad rocket. Tube ignition (3 ticks): the jet exits the rear of the tube — the motor's start burst ({@link #burst}; smoke and dust
     * from its ground impingement below the pack form the launch cloud). Launch rail exit: a smaller burst and sparks at the front end.
     * Trail — ribbon ({@code FarFlightView}).
     */
    private static void rocket(ClientLevel level, RocketEntity e, State s) {
        FlightPhase ph = e.flightPhase();
        if (!e.isActive() || !ph.boosterLit()) return;
        RandomSource r = level.random;
        float yaw = e.getYRot(), pitch = e.getXRot();
        Vec3 back = Local.offset(yaw, pitch, 0, 0, -1);
        if (s.pad == null) {
            // first ignition tick: rocket still in the tube, its centre at the tube midpoint
            s.pad = e.position().add(back.scale(LauncherEntity.TUBE_LENGTH / 2));
            s.muzzle = e.position().subtract(back.scale(LauncherEntity.TUBE_LENGTH / 2));
        }
        if (ph == FlightPhase.IGNITION) {
            // jet from the tube's rear end: the motor's start burst, blown back along the tube axis
            if (!s.started && e.phaseAge() < BURST_TICKS) burst(level, boostFlame(e, level), s.pad, back, 1);
            s.started = true;
            return;
        }
        int age = e.phaseAge();
        if (!s.exited && age < 2) {
            s.exited = true;
            // launch rail exit: the jet leaves the front end behind the rocket (half the start burst, est.), sparks (est.)
            burst(level, boostFlame(e, level), s.muzzle, back, 0.5);
            for (int i = 0; i < 6; i++) {
                Fx.spark().vel(back.scale(-0.3 - r.nextDouble() * 0.5).add(r.nextGaussian() * 0.2, r.nextGaussian() * 0.2, r.nextGaussian() * 0.2))
                        .life(6 + r.nextInt(8)).size(0.05f, 0.02f).spawn(level, s.muzzle);
            }
        }
    }

    // ---------------------------------------------------------------- cruise missile

    /**
     * Turbofan produces no fire or smoke (its trail follows the law, {@code TrailModel}); a vapour collar only where the air
     * condenses around the body near the speed of sound ({@link #collar}: never at the game's flight speed, at the real scale in
     * a fast humid dive). Visible only externally: on board it is right at the lens.
     */
    private static void missile(ClientLevel level, CruiseMissileEntity e, State s) {
        if (!e.isActive() || booster(level, e, s)) return;
        if (!s.onboard) collar(level, e, MISSILE_COLLAR_R, 0.8);
    }

    /** Tomahawk body radius, m (0.52 m diameter, Wikipedia "Tomahawk (missile)"). */
    static final double MISSILE_COLLAR_R = 0.26;

    // ---------------------------------------------------------------- launcher launch

    /**
     * Shahed and missile on the launcher and booster: nothing on the rail; ignition — the motor's start burst at the booster nozzle
     * ({@link #burst}; launcher cloud and white booster trail: {@code FarFlightView}). After separation — normal exhaust (returns
     * false).
     */
    private static boolean booster(ClientLevel level, StrikeProjectile e, State s) {
        FlightPhase ph = e.flightPhase();
        if (ph == FlightPhase.READY) return true;
        if (!ph.boosterLit()) return false;
        if (ph == FlightPhase.IGNITION && !s.started) {
            s.started = true;
            Vec3 back = Local.offset(e.getYRot(), e.getXRot(), 0, 0, -1);
            if (e.phaseAge() < BURST_TICKS) burst(level, boostFlame(e, level), at(e, nozzles(e).boosterNozzle()), back, 1);
        }
        return true;
    }

    // ---------------------------------------------------------------- ICBM

    /**
     * Solid-fuel first stage: on launch from the silo — fire at the silo head and flashes (launch cloud and white trail:
     * {@code FarFlightView}).
     */
    private static void icbm(ClientLevel level, IcbmEntity e, State s) {
        RandomSource r = level.random;
        if (s.pad == null) s.pad = e.position().add(0, -9, 0);
        int age = e.age();
        if (age < 50) {
            Vec3 pad = s.pad;
            for (int i = 0; i < 4; i++) {
                // flames 2–5 m tall at the silo head (est.), their base on the pad
                float size = Fx.flameSize(2 + 3 * r.nextDouble());
                Vec3 at = Fx.flameCentre(new Vec3(pad.x + r.nextGaussian(), pad.y + 1, pad.z + r.nextGaussian()), size);
                Fx.fire().vel(r.nextGaussian() * 0.15, 0.3 + r.nextDouble() * 0.5, r.nextGaussian() * 0.15).size(size, size)
                        .life(10 + r.nextInt(8)).spawn(level, at);
            }
            if (age % 2 == 0) Fx.flash().size(10, 12).life(3).alpha(0.5f).spawn(level, pad.add(0, 3, 0));
        }
    }

    // ---------------------------------------------------------------- bomb (B-2 contrails as ribbons)

    /**
     * Bomb: flow separation at the tail (ribbon); near sound speed in humid air — vapour collar ({@link VapourCollar});
     * ground entry dust — model cloud ({@link BlastEffects#bunkerImpact}).
     */
    private static void bomb(ClientLevel level, BunkerBusterEntity e, State s) {
        // underground — nothing: entry ejecta dust is the model cloud (BlastEffects.bunkerImpact)
        if (e.isDrilling()) return;
        collar(level, e, 1.1, 2);
    }

    /**
     * Vapour collar around a body of radius {@code radius} m near the speed of sound in humid air ({@link VapourCollar#forms}: the
     * same gate for the bomb and the cruise missile), puffs on a ring {@code ahead} m forward of the centre.
     */
    private static void collar(ClientLevel level, StrikeProjectile e, double radius, double ahead) {
        RandomSource r = level.random;
        // humidity from the world atmosphere (weather), as for trails and clouds
        ua.zentix.base.api.Air air = ua.zentix.base.api.Air.of(level);
        double mach = VapourCollar.mach(e.speed() * 20, e.getY() - air.sea());
        if (!VapourCollar.forms(mach, air.humidity())) return;
        collarWisps = Wisps.shared(collarWisps, 0xC011A2L);
        for (int i = 0; i < 4; i++) {
            double a = r.nextDouble() * Mth.TWO_PI;
            Vec3 p = Local.at(e.position(), e.getYRot(), e.getXRot(), Math.cos(a) * radius, Math.sin(a) * radius, ahead - r.nextDouble());
            collarWisps.add(p.x, p.y, p.z, 0.45 * radius, 1.45 * radius, 7, 0.5, 1, 0.15);
        }
    }

    /** Vapour collars ({@link Wisps}). */
    private static Wisps collarWisps;

    /** White gas blown out at {@code at} with {@code v} blocks a tick: a billow of opacity {@code alpha} once grown to half-size {@code r1}, leaving a mouth of {@code r0}. */
    private static void gas(Vec3 at, Vec3 v, double r0, double r1, double alpha, RandomSource r) {
        // a Gaussian billow's edge is seen at two sigma; its matter is the optical depth of its centre over its section
        double sigma = (r0 + r1) / 4;
        MatterGame.puff(at, -Math.log(1 - alpha) * 2 * Math.PI * sigma * sigma, r0, v.scale(20), r.nextLong());
    }

    // ---------------------------------------------------------------- anti-aircraft missile

    /** Interceptors whose motor start burst was shown (once each, on the first client tick of the ignition window). */
    private static final Map<InterceptorEntity, Boolean> IGNITED = new WeakHashMap<>();
    /** Interceptors whose canister puff was shown (once each, seen at the launch). */
    private static final Map<InterceptorEntity, Boolean> EJECTED = new WeakHashMap<>();

    /**
     * Anti-aircraft missile: the gas generator's puff at the canister mouth ({@link #canisterPuff}); unpowered it rises ~30 m and the
     * motor lights there ({@code InterceptorSpec.ejectTicks}) with its start burst ({@link #burst}); on the way up the side jets near the
     * nose that tip it over blow their puffs ({@link #jetPuff}, the server's {@code Interceptor.jet}); its flame in flight is the physical
     * plume alone ({@code InterceptorRenderer}). Smoke follows the law, as for projectiles: launch cloud while the jet strikes the ground,
     * and ribbon trail ({@code FarFlightView} along the missile path, {@code ClientWeaponSpec.INTERCEPTOR}).
     */
    public static void interceptor(InterceptorEntity e) {
        if (!(e.level() instanceof ClientLevel level)) return;
        int age = e.age(), lit = InterceptorSpec.SAM.litAge(e.age());
        Vec3 back = Local.offset(e.getYRot(), e.getXRot(), 0, 0, -1);
        if (age <= PUFF_TICKS && EJECTED.putIfAbsent(e, Boolean.TRUE) == null) canisterPuff(level, e, back, age);
        // the jet is the server's at the drawn moment (InterceptorEntity.jet): zero under power, so no motor clock gates it (the
        // client's age runs ahead of the drawn missile by up to three ticks and cut the stop pulse at the end of the coast)
        Vec3 jet = e.jet();
        if (puffs(jet)) jetPuff(level, e, back, jet);
        if (!igniting(lit) || IGNITED.putIfAbsent(e, Boolean.TRUE) != null) return;
        Vec3 nozzle = e.position().add(back.scale(InterceptorSpec.SAM.noseLength()));
        burst(level, FlameModel.at(ClientWeaponSpec.SAM_BOOST, e.getY() - Sea.of(level)), nozzle, back, 1);
    }

    /** Ticks after launch within which a client seeing the missile shows the canister puff (later: met in flight, no puff). */
    static final int PUFF_TICKS = 2;

    /** The SAM motor's start burst window, ticks since ignition ({@code InterceptorSpec.litAge}): never in the canister or the unpowered rise. */
    static boolean igniting(int lit) {
        return lit >= 0 && lit < BURST_TICKS;
    }

    /**
     * presentation: the cold launch's gas puff, the gas generator's products blown out of the canister mouth behind the missile and
     * spreading over the launcher (white-grey, a few metres, ~2 s; est. from launch footage: the products are cool gas with no flame).
     * The mouth is where the missile was {@code age} ticks ago on its ejection path.
     */
    private static void canisterPuff(ClientLevel level, InterceptorEntity e, Vec3 back, int age) {
        InterceptorSpec spec = InterceptorSpec.SAM;
        double risen = spec.ejectSpeed() * age - 0.5 * Ballistics.GRAVITY * age * age;
        Vec3 mouth = e.position().add(back.scale(risen + spec.noseLength()));
        RandomSource r = level.random;
        for (int i = 0; i < 8; i++) {
            double a = r.nextDouble() * Mth.TWO_PI, out = 0.15 + r.nextDouble() * 0.2;
            gas(mouth, new Vec3(Math.cos(a) * out, 0.05 + r.nextDouble() * 0.25, Math.sin(a) * out), 0.6, 2.4 + r.nextFloat(), 0.55, r);
        }
    }

    /**
     * Least share of full jet thrust whose puff is drawn: the stop pulse's last tick and small course corrections fire the jet for a
     * fraction of a tick, a puff of a few dozen grams (est.: under a tenth of a full tick's ~0.18 kg reads as nothing at the nose).
     */
    static final double JET_SEEN = 0.1;

    /** Whether the tip-over jet {@code jet} ({@code InterceptorEntity.jet}) at the drawn moment shows a puff. */
    public static boolean puffs(Vec3 jet) {
        return jet.length() >= JET_SEEN;
    }

    /**
     * The gas-dynamic tip-over jet's puff, one tick of it: the gas generator's products ({@code InterceptorSpec.TipJets}: ~3.7 kg/s, a
     * full tick ~0.18 kg) leave the nozzle near the nose ({@code TipJets.station}) along {@code jet} (opposite the push on the nose),
     * carried up with the coasting body; air stops them within a few metres and the wind takes them. presentation: size, opacity and
     * life (est. from cold-launch footage: a dense white-grey puff a metre or two across that fades within ~2 s, the same products as the
     * canister puff); a partial-thrust tick gives a puff of its share of the mass, size by its cube root.
     */
    private static void jetPuff(ClientLevel level, InterceptorEntity e, Vec3 back, Vec3 jet) {
        InterceptorSpec spec = InterceptorSpec.SAM;
        InterceptorSpec.Passport p = spec.passport();
        double share = Math.min(1, jet.length()), k = Math.cbrt(share);
        Vec3 out = jet.normalize();
        Vec3 nozzle = e.position().subtract(back.scale(p.tipJets().station(p.length()) * spec.noseLength()));
        // the products keep the drawn body's coast velocity as they leave
        Vec3 carried = e.position().subtract(e.xo, e.yo, e.zo);
        RandomSource r = level.random;
        for (int i = 0; i < 4; i++) {
            // the jet blows the whole tick: its products lie along the nozzle's path since the last tick, one smear, not beads
            Vec3 at = nozzle.subtract(carried.scale((i + r.nextDouble()) / 4));
            double fast = 0.4 + 0.5 * r.nextDouble();
            gas(at, new Vec3(carried.x + out.x * fast + r.nextGaussian() * 0.05, carried.y + out.y * fast + r.nextGaussian() * 0.05,
                    carried.z + out.z * fast + r.nextGaussian() * 0.05), 0.3 * k, (1.3 + 0.4 * r.nextFloat()) * k, 0.85, r);
        }
    }

    /** Ticks of a motor's start burst ({@link #burst}): the ignition transient, igniter and chamber pressure overshoot (est.: 0.15 s). */
    static final int BURST_TICKS = 3;

    /**
     * A motor's start, presentation: a burst of the baked fireball's burning frames ({@code Fx.fireball}) at the nozzle exit, centred
     * a ball radius aft, ball radius {@code share} × half the motor's afterburning flame ({@link Flame#flame}: the reacting part of the jet,
     * est.) and {@link #BURST_TICKS} long; the plume itself is the physical flame ({@code PlumeRenderer}). Without a motor, nothing.
     */
    static void burst(ClientLevel level, @Nullable Flame f, Vec3 nozzle, Vec3 back, double share) {
        if (f == null) return;
        double r = burstRadius(f, share);
        float half = (float) (r * FxAtlas.fireballHalf(0));
        Fx.fireball().size(half, half * 1.1f).life(BURST_TICKS).spawn(level, nozzle.add(back.scale(r)));
    }

    /** Start-burst ball radius for a motor's visible jet ({@link #burst}), m. */
    static double burstRadius(Flame f, double share) {
        return share * 0.5 * f.flame();
    }

    /** The boost-stage plume of the projectile's motor at its altitude (start bursts), or null — no boost motor. */
    @Nullable
    private static Flame boostFlame(StrikeProjectile e, ClientLevel level) {
        return nozzles(e).far().stage(FlightPhase.BOOST).flame(e.getY(), Sea.of(level));
    }

    // ---------------------------------------------------------------- debris

    /** Burning debris smoke, a trail of its puffs per fragment ({@link Puffs#trail}). */
    private static final Map<DebrisEntity, Burning> BURNING = new WeakHashMap<>();
    /** A flying loose clod's dust, a trail per clod. */
    private static final Map<DebrisEntity, Shed> DUSTING = new WeakHashMap<>();

    /**
     * Burning fragment: wood burns with a face of ~1 m² ({@link FirePlume#BLOCK_WATTS}, like a fire block for fire smoke); every
     * {@link #PUFF_S} s of flight — wood heat and soot emission ({@link FirePlume#SOOT_PER_JOULE}) as a thermal from the fragment's position.
     * Gas above the flame — Heskestad axial excess at the flame tip ({@link FirePlume#excess}).
     */
    private static final class Burning {
        final Puffs smoke;
        double fed;
        Vec3 at = Vec3.ZERO;

        Burning(Puffs smoke, double seconds) {
            this.smoke = smoke;
            this.fed = seconds;
        }
    }

    private static final double[] BB = new double[4];

    /**
     * Burning debris flame lights surrounding smoke, particles and ribbons ({@link FxLights}): visible flame sphere
     * ({@link FirePlume#flameLight}) with radius half the Heskestad flame height, using frame eye adaptation.
     */
    public static void lights(FarView view, FxLights lights) {
        if (BURNING.isEmpty()) return;
        double now = SmokeClock.seconds(view.partial()), r = 0.5 * DEBRIS_FLAME.flameHeight();
        FirePlume.flameLight(BB);
        double m = Math.max(BB[0], Math.max(BB[1], BB[2]));
        Vec3 cam = view.camera();
        for (Burning b : BURNING.values()) {
            if (now - b.fed > 2 * PUFF_S + 0.1) continue;
            lights.add(b.at.x - cam.x, b.at.y + r - cam.y, b.at.z - cam.z, r, BB[3] * view.exposure(), FireSmoke.FLAME_ON_SCREEN,
                    (float) (BB[0] / m), (float) (BB[1] / m), (float) (BB[2] / m));
        }
    }

    /** Burning debris flame lights the frame world ({@code HeatPass}): the same flame sphere as {@link #lights}. */
    public static void heat(Vec3 eye, double seconds, ua.zentix.incoming.client.fx.layer.HeatPass.Frame f, double air) {
        if (BURNING.isEmpty()) return;
        double r = 0.5 * DEBRIS_FLAME.flameHeight();
        FirePlume.flameLight(BB);
        for (Burning b : BURNING.values()) {
            if (seconds - b.fed > 2 * PUFF_S + 0.1) continue;
            f.light(b.at.x - eye.x, b.at.y + r - eye.y, b.at.z - eye.z, r, BB[0], BB[1], BB[2], air, Math.max(r, 1));
        }
    }

    /** Burning fragment smoke emission every this many flight seconds (puff at the fragment ~0.5 m, at ~10 m/s — about every σ). */
    static final double PUFF_S = 0.1;
    /** A burning piece's flame particle: one every this many ticks, each living {@value #FLAME_LIFE}: the next appears as the last fades (est.). */
    static final int FLAME_EVERY = 8, FLAME_LIFE = 10;

    /** Fragment flame: wood face, source ~1 m² ({@link FirePlume}). */
    static final FirePlume DEBRIS_FLAME = new FirePlume(1);

    /**
     * A trail of smoke or dust some moving thing sheds at a steady rate per metre of its path or per second ({@link Puffs#trail}):
     * a puff every {@link #PUFF_S} s at its place, holding what it shed since the last one.
     */
    private static final class Shed {
        final Puffs smoke;
        double fed;
        Vec3 at;

        Shed(Puffs smoke, double seconds, Vec3 at) {
            this.smoke = smoke;
            this.fed = seconds;
            this.at = at;
        }
    }

    /**
     * A flying clod's dust: extinction shed per metre of its flight, m² (est.: the fines a loose clod sheds into the oncoming
     * flow; a thin tan line behind it, centre opacity ~0.3 at a metre wide).
     */
    static final double CLOD_DUST_PER_M = 0.35;
    /** Its colour on screen: dry loose soil (est.). */
    static final float[] CLOD_DUST = {0.54f, 0.51f, 0.47f};

    /**
     * Burning fragment: flame tongues as particles (luminous body) and smoke as a trail of its puffs ({@link Burning}), flame light —
     * on surrounding smoke and particles ({@link #lights}); cold clod of loose soil (shovel-diggable: dirt, sand, gravel) —
     * a dust trail while flying, shed by the oncoming flow ({@link #CLOD_DUST_PER_M}). A cold casing, concrete or stone fragment
     * leaves no trail: no detachable dust, and smoke comes only from combustion (BLASTSEQ D12).
     */
    public static void debris(DebrisEntity e) {
        if (!(e.level() instanceof ClientLevel level)) return;
        Vec3 p = e.position().add(0, 0.5, 0);
        boolean moving = e.getDeltaMovement().lengthSqr() > 0.01;
        if (e.isHot()) {
            // the flame of fuel burning on the piece: Heskestad height L ∝ Q^0.4 of its burning face, the part's face half² m² against the
            // 1 m² of DEBRIS_FLAME (a block piece: 1 m²); one flame at a time, the next born as the last fades (est.)
            if ((e.age() + e.getId()) % FLAME_EVERY == 0) {
                double half = e.part() == null ? 1 : e.part().half;
                float size = Fx.flameSize(DEBRIS_FLAME.flameHeight() * Math.pow(half * half, 0.4));
                Fx.fire().vel(0, 0.02, 0).size(size, size).life(FLAME_LIFE).spawn(level, Fx.flameCentre(p.add(0, -0.5, 0), size));
            }
            double now = SmokeClock.seconds(0);
            Burning b = BURNING.get(e);
            // a world change or replay seek cleared the grid: the piece's smoke starts a new source
            if (b == null || b.smoke.forgotten()) {
                b = new Burning(new Puffs(FarBlasts.air(level, p), 0.2f, 0.19f, 0.18f, e.getUUID().getLeastSignificantBits()), now);
                BURNING.put(e, b);
                ThinSmoke.add(b.smoke);
            }
            b.at = p;
            // debris may have left client tracking: emit at most two fire steps, rather than all missed emissions at once
            double dt = Math.min(now - b.fed, 2 * PUFF_S);
            if (dt >= PUFF_S) {
                double watts = FirePlume.BLOCK_WATTS * dt, top = DEBRIS_FLAME.flameHeight();
                b.smoke.add(p.x, p.y + top, p.z, now, FirePlume.CONVECTIVE * watts, CloudModel.T_AIR_K + DEBRIS_FLAME.excess(top), 0.5,
                        FirePlume.SOOT_PER_JOULE * watts, 0, 0, Double.NaN);
                b.fed = now;
            }
        } else if (moving && e.blockState().is(BlockTags.MINEABLE_WITH_SHOVEL)) {
            Shed s = shed(DUSTING, e, level, p, CLOD_DUST, e.getUUID().getLeastSignificantBits());
            double dt = SmokeClock.seconds(0) - s.fed;
            if (dt >= PUFF_S) {
                double metres = Math.min(p.distanceTo(s.at), 2 * PUFF_S * 60);
                feed(s, p, CLOD_DUST_PER_M * metres, 0.2);
            }
        }
    }

    /** A spent booster's smoke trail. */
    private static final Map<SpentBoosterEntity, Shed> SPENT = new WeakHashMap<>();
    /** Booster smokes for this many falling ticks (est.: the insulation's char glows out within seconds of separation). */
    static final int SPENT_SMOKE_TICKS = 70;
    /**
     * Smoke of the hot nozzle insulation smouldering on a falling spent booster, extinction per second, m²/s (est.: a light grey
     * line behind a ~25 m/s fall, centre opacity ~0.5 where it is narrowest), and its colour on screen. No fire: thrust decayed to
     * zero before separation ({@code ThrustCurve}).
     */
    static final double SPENT_SMOKE_PER_S = 12;
    static final float[] SPENT_SMOKE = {0.60f, 0.58f, 0.55f};

    /**
     * Falling spent booster: the smouldering nozzle's smoke as a trail ({@link #SPENT_SMOKE_PER_S}) for its first
     * {@link #SPENT_SMOKE_TICKS} falling ticks, in the effects layer: vanilla particles write depth, so the hot nozzle
     * ({@code NozzleGlow}) behind the smoke would vanish completely.
     */
    public static void spent(SpentBoosterEntity e) {
        if (!(e.level() instanceof ClientLevel level)) return;
        if (e.age() >= SPENT_SMOKE_TICKS || e.landed()) return;
        // where the frame of this moment draws it: the tick has moved it one ahead
        Vec3 p = new Vec3(e.xo, e.yo, e.zo);
        boolean first = !SPENT.containsKey(e);
        Shed s = shed(SPENT, e, level, p, SPENT_SMOKE, e.getUUID().getLeastSignificantBits());
        if (first) {
            var booster = new java.lang.ref.WeakReference<>(e);
            s.smoke.from(() -> {
                SpentBoosterEntity b = booster.get();
                if (b == null || b.isRemoved() || b.age() >= SPENT_SMOKE_TICKS || b.landed()) return null;
                Vec3 at = b.getPosition(net.minecraft.client.Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
                return new double[]{at.x, at.y, at.z};
            });
        }
        double dt = SmokeClock.seconds(0) - s.fed;
        if (dt >= PUFF_S) feed(s, p, SPENT_SMOKE_PER_S * smoulder(e.age() / (double) SPENT_SMOKE_TICKS) * Math.min(dt, 2 * PUFF_S), 0.3);
    }

    /** Smoke of a spent booster at share {@code x} of its smoking: it comes on over the first fifth, as the gas in the case stops blowing it away, and dies out over the last half (est.). */
    static double smoulder(double x) {
        double in = Math.clamp(5 * x, 0, 1), out = Math.clamp(2 - 2 * x, 0, 1);
        return in * in * (3 - 2 * in) * out * out * (3 - 2 * out);
    }

    // ---------------------------------------------------------------- shared

    /** A shed trail's smoke or dust comes in over this many seconds ({@link Puffs#rising}; est.: between two puffs and the thing's own gap). */
    static final double SHED_RISE = 2.5 * PUFF_S;

    /** The trail of {@code key} (made at its first call, at p, in colour {@code rgb}). */
    private static <K> Shed shed(Map<K, Shed> trails, K key, ClientLevel level, Vec3 p, float[] rgb, long seed) {
        Shed s = trails.get(key);
        if (s == null || s.smoke.forgotten()) {
            double now = SmokeClock.seconds(0);
            s = new Shed(new Puffs(FarBlasts.air(level, p), rgb[0], rgb[1], rgb[2], seed).rising(SHED_RISE), now, p);
            trails.put(key, s);
            ThinSmoke.add(s.smoke);
        }
        return s;
    }

    /** A puff of cold smoke or dust at p holding {@code extinction} m² ({@link Puffs#add}: aerosol at unit extinction), starting r0 m wide. */
    private static void feed(Shed s, Vec3 p, double extinction, double r0) {
        double now = SmokeClock.seconds(0);
        if (extinction > 0) s.smoke.add(p.x, p.y, p.z, now, 0, CloudModel.T_AIR_K, r0, 0, extinction, 1, Double.NaN);
        s.fed = now;
        s.at = p;
    }
}
