package ua.zentix.destruction.law;
import java.util.*;
/** Examiner: mast of 48 logs, wind grown over 576 s, by stiffness of the solver. */
final class Mast { public static void main(String[] a) { Town t = new Town().box(0,0,0,0,47,0,Stuffs.LOG); double m = Bear.strength(Stuffs.LOG) / 2; for (double k : new double[]{.5, 1, 2, 4}) { Bear.STIFF = 4e5 * k; Bear.STEP = k > 1 ? .00025 : .0005; System.out.printf(Locale.ROOT, "stiff x %.1f: %.0f Pa (by hand 36 to 67)%n", k, Sides.bears(t, 8 * m / 48 / 48, Sides.wind(1, 0), 300)); } } }
