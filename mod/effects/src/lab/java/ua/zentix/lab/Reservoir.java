package ua.zentix.lab;

import net.minecraft.world.phys.Vec3;
import ua.zentix.base.api.Vent;

/**
 * For scenes alone, where no law of air works yet: a hollow with one way out, its gas at one pressure, and the air in the way out, which has weight and so goes on when nothing drives it any more:
 * out, a breath back in, still. SI.
 */
final class Reservoir {
    private static final double G = 1.4, R = 287, CV = 717.5, P0 = 101_325, T0 = 288.15;
    /** Share of its heat over the open air's that the walls take a second, and what an edge lets by of a hole (est.). */
    private static final double COOLS = .5, EDGE = .7;

    private final Vec3 at, way;
    private final double volume, area, wide, neck;
    private double mass, heat, speed, soot, dust;

    /** @param kg TNT; {@code dusty}: kg of dust it raised inside */
    Reservoir(Vec3 at, Vec3 way, double volume, double area, double wide, double kg, double dusty) {
        this.at = at;
        this.way = way;
        this.volume = volume;
        this.area = area;
        this.wide = wide;
        neck = 2 + .8 * Math.sqrt(area);
        mass = P0 / (R * T0) * volume + kg;
        heat = P0 / (G - 1) * volume + kg * 4.52e6;
        soot = kg * .185 * .03;
        dust = dusty;
    }

    /** What goes through the way out, on average over the next {@code dt} s. */
    Vent on(double dt) {
        int n = 200;
        double h = dt / n, out = 0, v = 0, t = 0;
        for (int i = 0; i < n; i++) {
            double p = heat * (G - 1) / volume, kelvin = heat / (mass * CV), inside = mass / volume, dense = speed >= 0 ? inside : P0 / (R * T0), fast = Math.sqrt(G * R * kelvin);
            speed += h * ((p - P0) / (dense * neck) - speed * Math.abs(speed) / (2 * neck));
            speed = Math.clamp(speed, -fast, fast);
            double kg = Math.min(dense * speed * area * EDGE * h, .2 * mass);
            heat = Math.max(heat - kg * G * CV * (kg > 0 ? kelvin : T0), 1);
            if (kg > 0) {
                soot -= soot * kg / mass;
                dust -= dust * kg / mass;
            }
            mass -= kg;
            double cold = mass * CV * T0;
            heat += (cold - heat) * Math.min(1, COOLS * h);
            out += kg;
            v += Math.abs(speed) / n;
            t += (kg > 0 ? kelvin : T0) / n;
        }
        return new Vent(at, way, area, wide, out / dt, v, t, out > 0 ? soot / mass : 0, out > 0 ? dust / mass : 0);
    }
}
