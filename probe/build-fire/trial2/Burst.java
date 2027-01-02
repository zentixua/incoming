package ua.zentix.destruction.law;
import java.util.*;
/** F8: 9.5 % of methane in a room of 60 m³ (5 x 4 x 3), lit in its middle, on the blast's own air; a hole of so many blocks in one wall. args: metres a second a flame goes through gas that stands. */
final class Burst { public static void main(String[] a) { double su = a.length > 0 ? Double.parseDouble(a[0]) : .38, wrinkles = a.length > 1 ? Double.parseDouble(a[1]) : 2; double[] most = new double[3]; int[] holes = {6, 5, 3}; 
  for (int h = 0; h < 3; h++) { final int m = holes[h]; Gas.Land l = (x, y, z) -> { if (y < 0) return true; boolean in = x >= 0 && x < 5 && y < 3 && z >= 0 && z < 4, box = x >= -1 && x <= 5 && y <= 3 && z >= -1 && z <= 4; if (!box || in) return false; return !(x == 5 && y >= 1 && y < 3 && z >= 0 && (y - 1) * 3 + z < m && z < 3); };
    Air air = new Air(l, -6, -1, -6, 20, 9, 10);
    float[] mass = held(air);
    // a block takes fire when the flame has come through the one beside it: it grows by what burns, seven and a half times as wide, so the front goes so much faster than the flame through still gas
    double goes = su * wrinkles * 7.5, joules = .095 * .657 * 50e6 * .57, dt = .002; double[][][] at = new double[5][3][4]; 
    for (int x = 0; x < 5; x++) for (int y = 0; y < 3; y++) for (int z = 0; z < 4; z++) at[x][y][z] = Math.sqrt((x - 2) * (x - 2) + (y - 1) * (y - 1) + (z - 1.5) * (z - 1.5)) / goes;
    double top = 0, when = 0, given = 0, mean = 0, least = 0; 
    for (double t = 0; t < 1.5; t += dt) { double p = 0; for (int x = 0; x < 5; x++) for (int y = 0; y < 3; y++) for (int z = 0; z < 4; z++) { // a round flame comes into a block by its corner and leaves by another: most of it burns in the middle of that time
          double u = (t + dt / 2 - at[x][y][z]) * goes; if (u > -.5 && u < 1.5) { 
          // what the flame has pushed out before it came burns outside: of a block no more is left than its air
          double e = joules * dt * goes * (1 - Math.abs(u - .5)) * Math.min(1, mass[air.at(x, y, z)] / 1.2); air.give(air.at(x, y, z), e, 0); given += e; } p += air.over(air.at(x, y, z)) / 60; }
      air.on(dt); mean = mean * .8 + p * .2; if (mean > top) { top = mean; when = t; } least = Math.min(least, mean); if (a.length > 2 && Math.round(t / dt) % 10 == 0 && t < .6) System.out.printf("%.2f:%.1f/%.0f ", t, mean / 1e3, given / 1e6); }
    most[h] = top; System.out.printf("hole %d m2: %.2f kPa over after %.2f s, %.2f under; %.0f MJ of %.0f burnt inside%n", m, top / 1e3, when, -least / 1e3, given / 1e6, joules * 60 / 1e6); }
  System.out.printf("3 m2 over 5 m2: %.2f times%n", most[2] / most[1]); }
  static float[] held(Air a) { try { var f = Air.class.getDeclaredField("mass"); f.setAccessible(true); return (float[]) f.get(a); } catch (ReflectiveOperationException e) { throw new AssertionError(e); } } }
