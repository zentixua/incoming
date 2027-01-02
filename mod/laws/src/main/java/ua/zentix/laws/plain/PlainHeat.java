package ua.zentix.laws.plain;

import ua.zentix.laws.seam.Facts;
import ua.zentix.laws.seam.Heat;

import java.io.*;
import java.util.*;

/** A block burns for a minute and a half, lights the one over it after twenty seconds and turns; no air, no warmth, no water. */
public final class PlainHeat implements Heat {
    private static final int WHOLE = 90, UP = 20;
    private record At(int y, int x, int z) implements Comparable<At> { @Override public int compareTo(At o) { return Comparator.comparingInt(At::y).thenComparingInt(At::x).thenComparingInt(At::z).compare(this, o); } }
    private record Burns(double since, long deed) {}

    @Override public Hearth hearth(Place place, Facts facts, long seed) { return new One(place, facts); }
    @Override public Hearth again(Place place, Facts facts, long seed, byte[] saved) {
        One o = new One(place, facts);
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(saved))) {
            o.rest = in.readDouble();
            for (int n = in.readInt(); n > 0; n--) o.all.put(new At(in.readInt(), in.readInt(), in.readInt()), new Burns(in.readDouble(), in.readLong()));
            return o;
        } catch (IOException e) { return null; }
    }

    private static final class One implements Hearth {
        private final Place place;
        private final Facts facts;
        private final SortedMap<At, Burns> all = new TreeMap<>();
        private double rest;
        One(Place place, Facts facts) { this.place = place; this.facts = facts; }

        private double wood(int code) { return code <= 0 ? 0 : facts.holds(code).getOrDefault("wood", 0.); }
        @Override public void light(int x, int y, int z, long deed) { if (wood(place.code(x, y, z)) > 0) all.putIfAbsent(new At(y, x, z), new Burns(0, deed)); }
        @Override public void heat(int x, int y, int z, double joules, long deed) { if (joules > 1e6) light(x, y, z, deed); }
        @Override public void gas(int x, int y, int z, double joules, SortedMap<String, Double> kg, long deed) {}
        @Override public void front(int x, int y, int z, double peak) {}
        @Override public void water(int x, int y, int z, double kg) { all.remove(new At(y, x, z)); }
        @Override public void changed(int x, int y, int z) { if (wood(place.code(x, y, z)) <= 0) all.remove(new At(y, x, z)); }
        @Override public double looks() { return all.isEmpty() ? Double.POSITIVE_INFINITY : 1 - rest; }
        @Override public boolean burns(int x, int y, int z) { return all.containsKey(new At(y, x, z)); }
        @Override public double left(int x, int y, int z) { Burns b = all.get(new At(y, x, z)); return b == null ? 1 : 1 - b.since / WHOLE; }
        @Override public double warmth(int x, int y, int z) { return 293; }
        @Override public double holds(int x, int y, int z, String substance) { return substance.equals("oxygen") ? .28 : 0; }

        @Override public Did on(double seconds) {
            List<Turned> turned = new ArrayList<>();
            List<Weaker> weaker = new ArrayList<>();
            double burnt = 0;
            for (rest += seconds; rest >= 1 - 1e-9; rest = Math.max(0, rest - 1)) for (At a : List.copyOf(all.keySet())) {
                Burns b = all.get(a), now = new Burns(b.since + 1, b.deed);
                int code = place.code(a.x, a.y, a.z);
                if (code < 0) continue;
                burnt += wood(code) * facts.substance("wood").get("burns") / WHOLE;
                if (now.since == UP) light(a.x, a.y + 1, a.z, b.deed);
                if (now.since < WHOLE) { all.put(a, now); weaker.add(new Weaker(a.x, a.y, a.z, 1 - now.since / WHOLE, b.deed)); continue; }
                all.remove(a);
                turned.add(new Turned(a.x, a.y, a.z, code, facts.turned(code, "burnt"), b.deed));
            }
            return new Did(turned, weaker, burnt);
        }

        @Override public byte[] save() {
            ByteArrayOutputStream to = new ByteArrayOutputStream();
            try (DataOutputStream o = new DataOutputStream(to)) {
                o.writeDouble(rest);
                o.writeInt(all.size());
                for (var e : all.entrySet()) { o.writeInt(e.getKey().y); o.writeInt(e.getKey().x); o.writeInt(e.getKey().z); o.writeDouble(e.getValue().since); o.writeLong(e.getValue().deed); }
            } catch (IOException e) { throw new UncheckedIOException(e); }
            return to.toByteArray();
        }
    }
}
