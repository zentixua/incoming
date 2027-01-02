package ua.zentix.destruction.law;
import java.util.*;
/** Examiner: warehouse, real front and air, 6 1 4: kg ... at the step and half of it. */
final class Ware { public static void main(String[] a) { Town t = Mine.ware(); for (String w : a) { double kg = Double.parseDouble(w); System.out.println(kg + " kg: " + new Charge(t, Look.blocks(t), new int[]{6,1,4}, kg, Bear.STEP).run(20, 1).d.fell.size() + " half step " + new Charge(t, Look.blocks(t), new int[]{6,1,4}, kg, Bear.STEP / 2).run(20, .5).d.fell.size()); } } }
