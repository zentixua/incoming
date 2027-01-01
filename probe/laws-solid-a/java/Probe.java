package ua.zentix.destruction.law;
import java.util.*;
final class Probe { public static void main(String[] a) {
  Town t = Scenes.mast(); double kg = Double.parseDouble(a[0]);
  Charge c = new Charge(t, Look.blocks(t), new int[]{2, 1, 0}, kg, Bear.STEP);
  for (int y = 0; y < 5; y++) { int i = c.who.get(Town.key(0, y, 0)); StringBuilder s = new StringBuilder("y " + y); for (int k = 0; k < 6; k++) s.append(String.format(Locale.ROOT, "  %s: %.3g kPa %.3g ms %.0f Ns@%.2f", "+x -x +y -y +z -z".split(" ")[k], c.peak[6*i+k]/1e3, c.lasts[6*i+k]*1e3, c.peak[6*i+k]*c.lasts[6*i+k], c.comes[6*i+k]*1e3)); System.out.println(s); }
  c.run(20, 1); double w = 0; for (double x : c.d.spent) w = Math.max(w, x); System.out.println("lost " + c.d.fell.size() + " spent " + w + " t " + c.end); } }
