import java.util.*;
import ua.zentix.laws.v1.*;
class Sum { public static void main(String[] a) {
  for (String m : a) { Core c = Scenes.room("planks", true); c.step(); double m0 = c.matter() + c.outKg + c.air.total(c.air.mass) + c.air.outMass - c.air.newAir * Flow.RHO0; Gift g = Gift.at(Scenes.p(12.5, 2, 12.5), 1, Cause.of("a")); g = m.equals("heat") ? g.heat(6e7) : g.put(m, 6); c.give(g);
  for (int i = 0; i < 100; i++) { c.step(); double t = c.matter() + c.outKg + c.air.total(c.air.mass) + c.air.outMass - c.air.newAir * Flow.RHO0 - c.inKg; if (i < 12 || i % 20 == 0) System.out.printf("%s %d off %.2e pieces %d%n", m, i, t - m0, c.pieces.size()); } } } }
