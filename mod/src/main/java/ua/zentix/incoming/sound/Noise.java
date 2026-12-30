package ua.zentix.incoming.sound;

import ua.zentix.base.api.Curves;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.sound.Air;
import ua.zentix.base.api.sound.Propagation;
import ua.zentix.base.api.sound.Spectrum;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.strike.ThrustCurve;

/**
 * What makes a projectile noisy — its airframe sound spec ({@code WeaponSpec.Airframe#noise}): cruise engine, launch
 * booster (or rocket motor), body airflow, drilling and launch transients. Each part's level is sound power
 * L<sub>W</sub> (dB re 1 pW), from its class law using article data and actual entity speed
 * ({@code StrikeProjectile#velocity}); spectrum is the recording's octaves ({@link Spectra}). Server audibility and
 * client volume use this same spec ({@link Propagation}).
 *
 * @param engine     cruise engine; {@code null} — none
 * @param motor      solid booster or rocket motor, burns while {@link FlightPhase#boosterLit}; {@code null} — none
 * @param body       body: airflow noise and supersonic N-wave; {@code null} — ignored
 * @param drill      bomb drilling into soil, A-weighted sound power, dBA; {@code NaN} — not drilling
 * @param catapult   catapult impulse, A-weighted sound power, dBA; {@code NaN} — none
 * @param separation booster separation (pyrotechnic cartridges, lock clank), A-weighted sound power, dBA; {@code NaN} — none
 */
public record Noise(@Nullable Engine engine, @Nullable Rocket motor, @Nullable Body body, double drill, double catapult, double separation) {
    /** Sound speed, m/s. */
    public static final double SOUND = ua.zentix.incoming.nuclear.model.BlastModel.SOUND_SPEED;
    /** Zero-dB power, W. */
    static final double PW = 1e-12;
    /** Silence — absent level. */
    public static final double SILENT = Double.NEGATIVE_INFINITY;

    /**
     * Finite-coherence term of the modified Doppler factor, α ({@link #convective}): keeps the factor finite where the
     * source moves straight at the ear at Mach 1. Ffowcs Williams (1963), “The noise from turbulence convected at high
     * speed”, Phil. Trans. R. Soc. A 255: α ≈ 0.3 (est.: their jet-eddy value, used here for every part).
     */
    static final double COHERENCE = 0.3;

    /**
     * Convective amplification of a moving source, dB: mean-square pressure × C<sup>−2</sup>, C the modified Doppler
     * factor √((1 − M<sub>r</sub>)² + (αM)²), relative to the same source heard square to its path (where flyover
     * levels are certified, so a measured source keeps its measurement). A moving source radiates more power forward:
     * the moving point monopole's (1 − M<sub>r</sub>)<sup>−2</sup> (Dowling &amp; Ffowcs Williams, “Sound and Sources of
     * Sound”, 1983, ch. 9); Dowling (1976, J. Fluid Mech. 74) finds real bodies at least as strong, so this is the
     * conservative end. At the cruise missile's game speed head-on +5.2 dB, receding −3.3 dB; the approach builds up.
     *
     * @param toward speed toward the ear at emission, blocks/tick (negative — receding)
     * @param speed  speed, blocks/tick
     */
    public static double convective(double toward, double speed) {
        double m = speed * 20 / SOUND, mr = toward * 20 / SOUND, a = COHERENCE * m;
        return 10 * Math.log10((1 + a * a) / ((1 - mr) * (1 - mr) + a * a));
    }

    /** Noise sources: each part has its own law and recording. */
    public enum Part { ENGINE, MOTOR, BODY, DRILL }

    /** Cruise engine. */
    public sealed interface Engine permits Propeller, Jet {
        /** Current sound power, dB (unweighted). */
        double power(FlightPhase ph, double age, double speed);

        /** RPM relative to nominal (recorded pitch at nominal) the flight state asks for. */
        double revs(FlightPhase ph, double age, double speed);

        /** Sound power at relative RPM {@code n} and airspeed {@code speed}, dB (unweighted). */
        double powerAt(double n, double speed);

        /**
         * Rotor time constant, ticks: RPM follows {@link #revs} with this first-order lag (rotor inertia); 0 — at
         * once. A demand step (pop-up to full power, back to cruise) then swells over seconds instead of one tick.
         */
        default double lag() {
            return 0;
        }

        Spectrum spectrum();
    }

    /**
     * Piston or electric motor with fixed-pitch propeller. RPM follows airspeed at constant advance ratio (J = V/nD):
     * n = n<sub>nom</sub>·V/V<sub>nom</sub>, no lower than stationary RPM or higher than limit; shaft power ∝ n³
     * (C<sub>P</sub>·ρ·n³·D⁵ at equal advance ratio); sound is a constant power share:
     * L<sub>WA</sub> = L<sub>WA,ref</sub> + 10·lg(P/P<sub>ref</sub>), calibrated from a same-class craft recording at known
     * distance. Tones: blade passage B·n/60 and cylinder firing, in the nominal-RPM loop ({@code tools/build_sounds.py}).
     *
     * @param power  nominal power, W
     * @param rpm    nominal RPM, rev/min
     * @param blades propeller blade count
     * @param speed  nominal airspeed, m/s
     * @param idle   stationary RPM (on launcher, full throttle) relative to nominal
     * @param limit  RPM limit (dive overspeed) relative to nominal
     * @param refA   same-class craft A-weighted sound power, dBA, at {@code refPower}, W
     */
    public record Propeller(double power, double rpm, int blades, double speed, double idle, double limit, double refA, double refPower,
                            Spectrum spectrum) implements Engine {
        @Override
        public double revs(FlightPhase ph, double age, double v) {
            if (ph.onLauncher()) return idle;
            return Math.max(idle, Math.min(limit, v * 20 / speed));
        }

        @Override
        public double power(FlightPhase ph, double age, double v) {
            return powerAt(revs(ph, age, v), v);
        }

        @Override
        public double powerAt(double n, double v) {
            return refA + 10 * Math.log10(power * n * n * n / refPower) - spectrum.aWeighting();
        }

    }

    /**
     * Jet engine: jet noise by Lighthill's law — mechanical jet power share η = K·M⁵ (M — jet Mach relative to air),
     * K = 10⁻⁴ (est.; model normalization, not a measured universal constant). Lighthill, “On sound generated
     * aerodynamically I. General theory”, Proc. R. Soc. A 211 (1952), 564–587, doi:10.1098/rspa.1952.0060,
     * derives the low-Mach eighth-power velocity scaling (M⁵ efficiency at fixed jet area/density).
     * Jet speed relative to
     * air subtracts flight speed (simplest flight correction, (V<sub>j</sub> − V)⁷: measured flight reduces noise less —
     * underestimated here, B-2 by ~5 dB), thrust is static (lower at altitude — overestimated here). Mass flow is static
     * thrust / jet speed. Starts after booster separation; rotor RPM rises from idle to full over {@code spool} ticks
     * while the craft climbs and accelerates; jet speed and mass flow proportional to RPM.
     * <p>
     * In level flight the engine holds the speed actually flown, as the {@link Propeller} does: thrust equals drag
     * (∝ V²) and thrust ∝ RPM² (flow and jet speed both ∝ RPM), so RPM = V/V<sub>full</sub>, where full static thrust
     * holds {@code full} (Tomahawk: its CdA is set so that 3.1 kN holds 250 m/s), no lower than idle. A craft flying
     * slower than its article (game speed, not physical) thus runs its engine throttled back, never louder than at its
     * real speed.
     *
     * @param thrust one engine's static thrust, N
     * @param jet    static jet speed, m/s
     * @param count  engine count
     * @param idle   idle RPM relative to full
     * @param spool  spool-up ticks
     * @param full   airspeed held by full static thrust in level flight, m/s
     * @param refA   measured A-weighted sound power at full RPM, dBA; NaN — Lighthill jet noise above. A small turbofan
     *               is heard mostly by its fan and turbomachinery, which forward flight does not quiet: with a
     *               measurement its sound is a fixed share of mechanical power, ∝ thrust × jet speed ∝ RPM³, as for
     *               the {@link Propeller}
     */
    public record Jet(double thrust, double jet, int count, double idle, double spool, double full, double refA, Spectrum spectrum) implements Engine {
        /** Estimated normalization of the Lighthill scaling; see {@link Jet}. */
        static final double LIGHTHILL = 1e-4;

        @Override
        public double revs(FlightPhase ph, double age, double v) {
            if (ph.launching()) return 0;
            if (ph == FlightPhase.CLIMB) return idle + (1 - idle) * Curves.smooth(0, spool, age);
            if (ph == FlightPhase.POP_UP) return 1;
            return Math.max(idle, Math.min(1, v * 20 / full));
        }

        /** Rotor time constant: a quarter of the idle-to-full spool-up (est.). */
        @Override
        public double lag() {
            return spool / 4;
        }

        @Override
        public double power(FlightPhase ph, double age, double v) {
            return powerAt(revs(ph, age, v), v);
        }

        @Override
        public double powerAt(double n, double v) {
            if (!Double.isNaN(refA)) return n <= 0 ? SILENT : refA + 30 * Math.log10(n) - spectrum.aWeighting();
            double rel = jet * n - v * 20;
            if (n <= 0 || rel <= 0) return SILENT;
            double mass = thrust / jet;
            double w = count * LIGHTHILL * Math.pow(rel / SOUND, 5) * 0.5 * mass * rel * rel;
            return 10 * Math.log10(w / PW);
        }
    }

    /**
     * Solid motor: sound is mechanical jet power share η·½·F·v<sub>e</sub>, η = 0.005 ± 0.0022
     * (NASA SP-8072, “Acoustic loads generated by the propulsion system”, 1971; value via Oliynik, Batutina, 2024).
     * Time-varying thrust uses the booster curve ({@link ThrustCurve}: ignition ramp, plateau, tail-off to separation);
     * exhaust velocity remains constant during tail-off, so jet power ∝ thrust share; without a curve, only the ignition
     * ramp ({@link ThrustCurve#ignition}), then plateau.
     *
     * @param thrust  thrust, N
     * @param exhaust exhaust velocity, m/s
     * @param curve   launch booster thrust over time; null — motor at full thrust throughout boost phase
     */
    public record Rocket(double thrust, double exhaust, Spectrum spectrum, @Nullable ThrustCurve curve) {
        static final double EFFICIENCY = 0.005;

        public Rocket(double thrust, double exhaust, Spectrum spectrum) {
            this(thrust, exhaust, spectrum, null);
        }

        public double power(FlightPhase ph, double age) {
            if (!ph.boosterLit()) return SILENT;
            double share = curve != null ? curve.share(ph, age) : ph == FlightPhase.IGNITION ? ThrustCurve.ignition(age) : 1;
            return share <= 0 ? SILENT : 10 * Math.log10(EFFICIENCY * 0.5 * thrust * share * exhaust / PW);
        }
    }

    /**
     * Body in airflow: Curle dipole noise (N. Curle, 1955), W = K·ρ·U⁶·A/c³ (A — frontal area), with
     * K = C′²·St²·π²/48 from vortex-shedding force on the body at frequency St·U/D: C′ = 0.1, St = 0.2 — estimate,
     * shared by all bodies (≈ 8·10⁻⁵). Pitch follows Strouhal number: ∝ U, recording at {@code reference}.
     * <p>
     * A winged streamlined body ({@code span} > 0) sheds no bluff-body vortices: its airflow noise is the clean
     * airframe, wing trailing-edge noise by Fink's method (M. R. Fink, “Airframe noise prediction method”,
     * FAA-RD-77-29, 1977; as implemented in NASA ANOPP and MIT pyNA): Π = K·M⁵·δ*·ρ·c³·b², K = 7.075·10⁻⁶ for a
     * clean wing, δ* = 0.37·(S/b²)·(ρ·M·c·S/(μ·b))<sup>−0.2</sup> (S wing area, b span).
     *
     * @param diameter  caliber (body diameter), m
     * @param length    length, m
     * @param reference recording speed, m/s (estimated from recording)
     * @param span      wingspan, m; 0 — bluff body (Curle)
     * @param wingArea  wing area, m²
     */
    public record Body(double diameter, double length, double reference, Spectrum spectrum, double span, double wingArea) {
        static final double CURLE = 0.1 * 0.1 * 0.2 * 0.2 * Math.PI * Math.PI / 48;
        /** Fink's clean-wing trailing-edge constant. */
        static final double FINK_CLEAN = 7.075e-6;
        /** Air dynamic viscosity at 15 °C, Pa·s. */
        static final double VISCOSITY = 1.79e-5;

        public Body(double diameter, double length, double reference, Spectrum spectrum) {
            this(diameter, length, reference, spectrum, 0, 0);
        }

        public double area() {
            return Math.PI * diameter * diameter / 4;
        }

        public double power(double v) {
            double u = v * 20;
            if (u <= 0) return SILENT;
            if (span > 0) {
                double m = u / SOUND, delta = 0.37 * wingArea / (span * span) * Math.pow(Air.DENSITY * u * wingArea / (VISCOSITY * span), -0.2);
                return 10 * Math.log10(FINK_CLEAN * Math.pow(m, 5) * delta * Air.DENSITY * SOUND * SOUND * SOUND * span * span / PW);
            }
            double w = CURLE * Air.DENSITY * Math.pow(u, 6) * area() / (SOUND * SOUND * SOUND);
            return 10 * Math.log10(w / PW);
        }

        /** Airflow pitch relative to recording. */
        public double pitch(double v) {
            return v * 20 / reference;
        }
    }

    /**
     * A-weighted sound power of a source with spectrum {@code shape}, dBA, whose {@code path} produces measured A-level
     * {@code measured} under the mod's propagation law ({@link Propagation#level}). Inverse of the same law, not spreading
     * with its own ground correction: otherwise a measurement-derived source would not reproduce its measurement there
     * (Shahed 4.9 dB quieter than its reference ultralight over a meadow, F4).
     */
    public static double fromMeasured(double measured, Spectrum shape, Propagation.Path path) {
        return measured - Propagation.level(0, shape, path, null) + shape.aWeighting();
    }

    /** Current part sound power, dB (unweighted); not emitting — {@link #SILENT}. */
    public double power(Part part, FlightPhase ph, double age, double speed, boolean drilling) {
        return switch (part) {
            case ENGINE -> engine == null || drilling ? SILENT : engine.power(ph, age, speed);
            case MOTOR -> motor == null || drilling ? SILENT : motor.power(ph, age);
            case BODY -> body == null || drilling ? SILENT : body.power(speed);
            case DRILL -> drilling && !Double.isNaN(drill) ? drill - Spectra.BOMB_DRILL.aWeighting() : SILENT;
        };
    }

    /** Part spectrum. */
    public Spectrum spectrum(Part part) {
        return switch (part) {
            case ENGINE -> engine == null ? Spectra.DRONE_ENGINE : engine.spectrum();
            case MOTOR -> motor == null ? Spectra.BOOSTER_ENGINE : motor.spectrum();
            case BODY -> body == null ? Spectra.BOMB_FALL : body.spectrum();
            case DRILL -> Spectra.BOMB_DRILL;
        };
    }

    /**
     * What reaches the ear from all currently emitting parts over {@code path} (without obstacles), heard square to the
     * path: A-weighted octaves in {@code bands}.
     *
     * @param speed speed, blocks/tick
     * @return total A-weighted level, dBA ({@link #SILENT} — no sound)
     */
    public double hear(FlightPhase ph, double age, double speed, boolean drilling, Propagation.Path path, double[] bands) {
        return hear(ph, age, speed, 0, drilling, path, bands);
    }

    /** Same, moving {@code toward} blocks/tick toward the ear at emission ({@link #convective}). */
    public double hear(FlightPhase ph, double age, double speed, double toward, boolean drilling, Propagation.Path path, double[] bands) {
        double moving = convective(toward, speed);
        double[] sum = new double[Propagation.BANDS], part = new double[Propagation.BANDS];
        boolean any = false;
        for (Part p : Part.values()) {
            double lw = power(p, ph, age, speed, drilling);
            if (lw == SILENT) continue;
            lw += moving;
            any = true;
            Propagation.level(lw, spectrum(p), path, part);
            for (int b = 0; b < sum.length; b++) sum[b] += Math.pow(10, part[b] / 10);
        }
        double total = 0;
        for (int b = 0; b < sum.length; b++) {
            bands[b] = sum[b] > 0 ? 10 * Math.log10(sum[b]) : SILENT;
            total += sum[b];
        }
        return any ? 10 * Math.log10(total) : SILENT;
    }

    /** How far current combined noise, heard square to the path, exceeds the ear's background in the most favorable octave, dB (negative — inaudible). */
    public double margin(FlightPhase ph, double age, double speed, boolean drilling, Propagation.Path path) {
        return margin(ph, age, speed, 0, drilling, path);
    }

    /** Same, moving {@code toward} blocks/tick toward the ear ({@link #convective}). */
    public double margin(FlightPhase ph, double age, double speed, double toward, boolean drilling, Propagation.Path path) {
        // upper bound: all power in one octave, no air, maximum ground and A boost — still inaudible
        double sum = 0;
        for (Part p : Part.values()) {
            double lw = power(p, ph, age, speed, drilling);
            if (lw != SILENT) sum += Math.pow(10, lw / 10);
        }
        if (sum <= 0) return Double.NEGATIVE_INFINITY;
        double bound = 10 * Math.log10(sum) + convective(toward, speed) - Propagation.divergence(path.d()) + Propagation.MAX_GAIN - Propagation.quietest(path.weather());
        if (bound <= 0) return bound;
        double[] bands = new double[Propagation.BANDS];
        return hear(ph, age, speed, toward, drilling, path, bands) == SILENT ? Double.NEGATIVE_INFINITY : Propagation.margin(bands, path.weather());
    }
}
