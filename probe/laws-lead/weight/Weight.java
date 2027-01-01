import ua.zentix.base.api.Shock;
import ua.zentix.blast.law.Harm;
import java.util.Locale;
/** How near a player dies by the weight given to a block of TNT: the mod's own harm in the open on the ground, against the game's formula (20 health, no armour, normal). */
public final class Weight {
    static double reach(double kg, double luck) { double r = 20; while (r > .3 && Harm.share(Shock.peak(r, kg * Shock.GROUND), Shock.impulse(r, kg * Shock.GROUND), .6, luck) < 1) r -= .01; return r; }
    /** Where half of 20 health is gone. */
    static double half(double kg, double luck) { double r = 40; while (r > .3 && Harm.share(Shock.peak(r, kg * Shock.GROUND), Shock.impulse(r, kg * Shock.GROUND), .6, luck) < .5) r -= .01; return r; }
    static double game(double power, double harm) { for (double d = 2 * power; d > 0; d -= .01) { double e = 1 - d / (2 * power); if (Math.floor((e * e + e) / 2 * 7 * 2 * power + 1) >= harm) return d; } return 0; }
    public static void main(String[] a) {
        System.out.printf(Locale.ROOT, "the game: TNT (power 4) kills within %.1f m, takes half within %.1f; a creeper (3) %.1f and %.1f%n", game(4, 20), game(4, 10), game(3, 20), game(3, 10));
        for (double kg : new double[]{.42, 1, 2, 4, 8.1, 19.2}) System.out.printf(Locale.ROOT, "%5.2f kg: an ordinary body dies within %.1f m, the unluckiest of ten within %.1f; half its health within %.1f m%n", kg, reach(kg, .5), reach(kg, .1), half(kg, .5));
    }
}
