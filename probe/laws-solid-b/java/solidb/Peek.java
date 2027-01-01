package solidb;
/** What a charge asks of a plate, kPa, by distance; and the room's gas. */
final class Peek {
    public static void main(String[] a) {
        for (ua.zentix.base.api.Material m : new ua.zentix.base.api.Material[]{ua.zentix.base.api.Material.BOARDS, ua.zentix.base.api.Material.BRICK, ua.zentix.base.api.Material.CONCRETE})
            for (double kg : new double[]{1, 5, 19}) {
                StringBuilder b = new StringBuilder(m.name() + " " + kg + " kg:");
                for (double r : new double[]{1, 2, 3, 5, 8}) {
                    double p = ua.zentix.base.api.Shock.peak(r, kg), i = ua.zentix.base.api.Shock.impulse(r, kg), f = ua.zentix.base.api.Shock.reflected(p);
                    b.append(String.format("  %.0f m %.1f", r, Site.needs(f, i * f / p, m.mass(), Math.max(m.thickness() / 2, 2 * m.turn())) / 1000));
                }
                System.out.println(b + "   bears over 4 m held both ways " + String.format("%.1f", 32 * Site.turnsAt(m) / 16));
            }
    }
}
