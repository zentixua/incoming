package ua.zentix.destruction.law;
import java.util.*;
/** Examiner: L house of stone with concrete floors, 3 1 10, Puff: 6.7, 9.5, 11.3 kg at 1, 1/2, 1/4, 1/8 step; argument: kg */
final class One { public static void main(String[] a) { Town t = Mine.ell(Stuffs.MASONRY, Stuffs.CONCRETE); for (String w : a) { double kg = .5 * Math.pow(2, Integer.parseInt(w) / 4.); StringBuilder s = new StringBuilder(String.format(Locale.ROOT, "%.3f kg:", kg)); for (double f : new double[]{1, .5, .25, .125}) s.append(" step/").append((int) (1 / f)).append(" ").append(new Puff(t, Look.blocks(t), new int[]{3,1,10}, kg, Bear.STEP * f).run(20).d.fell.size()); System.out.println(s); } } }
