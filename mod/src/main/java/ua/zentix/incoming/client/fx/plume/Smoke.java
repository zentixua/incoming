package ua.zentix.incoming.client.fx.plume;

/**
 * Condensed exhaust products make the jet luminous and trail visible: gas (CO₂, H₂O, N₂) barely emits or scatters visible
 * light. Values at 550 nm.
 * <ul>
 * <li>Mass extinction σ_m, m²/kg: τ = σ_m·∫ρ dl (Bouguer–Lambert–Beer). For a sphere of diameter d and density ρ_p,
 * σ_m = 3·Q/(2·ρ_p·d), Q — Mie extinction efficiency (~2 for particles larger than the wavelength).</li>
 * <li>Single-scattering albedo ω: fraction of extinguished light scattered rather than absorbed; smoke colour —
 * {@link #reflectance}.</li>
 * <li>Hot jet particle absorption (1 − ω for incandescent particles): determines flame emissivity ({@code FlameModel}).</li>
 * </ul>
 */
public enum Smoke {
    /**
     * Al₂O₃ from aluminized solid propellant: ω ≈ 0.99 (white); particles ~1.5 μm (est.) (solid-motor nozzle exit mean
     * size 1–4 μm), ρ 3 950, Q ≈ 2.2 → σ_m ≈ 550 m²/kg (range 300–1 000). Incandescent liquid alumina
     * absorbs more than cold alumina: (est.) 0.1.
     */
    ALUMINA(550, 0.99, 0.1),
    /**
     * Double-base (ballistite) propellant salts — stabilizers and flash suppressants (potassium and lead salts), submicron:
     * (est.) d ≈ 0.3 μm, ρ ~2 700, Q ~1 → σ_m ≈ 2 000 m²/kg; ω ≈ 0.95 (grey-white); hot — (est.) 0.1.
     */
    SALTS(2_000, 0.95, 0.1),
    /**
     * Soot: mass absorption 7.5 m²/g (Bond, Bergstrom 2006, at 550 nm) at ω ≈ 0.25 — extinction 10 000 m²/kg; hot soot
     * absorbs equally.
     */
    SOOT(10_000, 0.25, 0.75),
    /**
     * Contrail ice: young crystals ~2 μm (est.) (1–3 μm), ρ 917, Q ≈ 2 → σ_m ≈ 1 600 m²/kg; ω ≈ 0.999.
     */
    ICE(1_600, 0.999, 0);

    /** Forward-scattering asymmetry (Henyey–Greenstein): smoke and clouds 0.6–0.8, (est.) 0.7. */
    public static final double ASYMMETRY = 0.7;

    /** Mass extinction, m²/kg. */
    public final double extinction;
    /** Single-scattering albedo. */
    public final double albedo;
    /** Incandescent jet particle absorption fraction. */
    public final double hotAbsorption;

    Smoke(double extinction, double albedo, double hotAbsorption) {
        this.extinction = extinction;
        this.albedo = albedo;
        this.hotAbsorption = hotAbsorption;
    }

    /**
     * Thick layer reflectance with albedo ω (two-stream, forward scattering with asymmetry g): R = (1 − s)/(1 + s),
     * s = √((1 − ω)/(1 − ω·g)) — dense smoke brightness relative to a white wall under the same light (linear).
     * White Al₂O₃ smoke — ~0.69, salts — ~0.44, soot — ~0.02, ice — ~0.89.
     */
    public static double reflectance(double albedo) {
        double s = Math.sqrt((1 - albedo) / (1 - albedo * ASYMMETRY));
        return (1 - s) / (1 + s);
    }

    /**
     * Light a smoke layer of single-scattering albedo ω and optical depth τ across sends back per unit of its opacity, in sky
     * light (linear, a white wall under the same light — 1): {@link #perOpacity(double, double, double)} after delta-Eddington
     * scaling with {@link #ASYMMETRY} (f = g², ω' = (1 − f)ω/(1 − fω), g' = g/(1 + g), τ' = (1 − ωf)τ).
     */
    public static double perOpacity(double albedo, double tau) {
        double f = ASYMMETRY * ASYMMETRY;
        return perOpacity((1 - f) * albedo / (1 - f * albedo), ASYMMETRY / (1 + ASYMMETRY), (1 - albedo * f) * tau);
    }

    /**
     * The same for a layer already in delta-Eddington terms (ω', g', τ'): a finite slab in two streams with the hemispheric-mean
     * closure (γ₁ = 2 − ω'(1 + g'), γ₂ = ω'(1 − g'), k = √(γ₁² − γ₂²), R∞ = (γ₁ − k)/γ₂ — the thick layer of
     * {@link #reflectance}) lit by diffuse light on its side: reflected R = R∞(1 − e^(−2kτ'))/(1 − R∞²e^(−2kτ')) and transmitted
     * T = (1 − R∞²)e^(−kτ')/(1 − R∞²e^(−2kτ')); what it scatters, R + T less the unscattered e^(−2τ'), over its hemispheric opacity
     * 1 − e^(−2τ'). A thin layer gives ω' (each extinguished photon is scattered with probability ω'), a thick one R∞: a thin trail
     * of white salts is near white where a thick column of the same smoke is grey, as real trails against the sky are.
     */
    public static double perOpacity(double w, double g, double tau) {
        double a = Math.max(0, 1 - w), b = 1 - w * g;
        if (!(tau > 1e-6)) return w;
        double clear = Math.exp(-2 * tau);
        // conservative scattering: R + T = 1, all extinguished light comes back out
        if (a < 1e-12) return 1;
        double k = 2 * Math.sqrt(a * b), rInf = (Math.sqrt(b) - Math.sqrt(a)) / (Math.sqrt(b) + Math.sqrt(a));
        double e1 = Math.exp(-k * tau), e2 = e1 * e1, den = 1 - rInf * rInf * e2;
        double r = rInf * (1 - e2) / den, t = (1 - rInf * rInf) * e1 / den;
        return Math.clamp((r + t - clear) / (1 - clear), 0, 1);
    }
}
