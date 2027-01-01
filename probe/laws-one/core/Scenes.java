import java.util.*;
import ua.zentix.laws.v1.*;

/** Scenes put together out of causes only. Each says what it asks of the laws and what came. Nothing in Core knows any of them. */
public final class Scenes {
    static final String W = "overworld";
    static int good, bad;
    static void ask(String what, boolean ok, String got) { if (ok) good++; else bad++; System.out.printf("   %s %s: %s%n", ok ? "yes" : "NO ", what, got); }
    static Place p(double x, double y, double z) { return Place.of(W, null, x, y, z); }
    static int event;
    static Cause by(String m) { return Cause.of(m, new UUID(7, ++event), null); }
    static void run(Core c, double s) { for (int i = 0; i < Math.round(s * 20); i++) c.step(); }
    static String f(String s, Object... a) { return String.format(Locale.ROOT, s, a); }
    static Core.Body body(Core c, String n, double x, double y, double z) { Core.Body b = new Core.Body(); b.name = n; b.x = x; b.y = y; b.z = z; c.bodies.add(b); return b; }
    static int[] total = new int[1];

    /** A floor of stone, walls of a stuff, a roof; a door of 1 x 2 at x = x0 if asked. */
    static Core room(String of, boolean door) {
        Core c = new Core(W, 32, 24, 32);
        c.box(0, 0, 0, 31, 0, 31, "stone");
        c.box(8, 1, 8, 17, 6, 17, of);
        c.box(9, 1, 9, 16, 5, 16, null);
        if (door) c.box(8, 1, 12, 8, 2, 12, null);
        return c;
    }

    public static void main(String[] a) {
        System.out.println("A cave with one mouth and a side pocket, 19 kg of TNT");
        {
            Core c = new Core(W, 48, 20, 32);
            c.box(0, 0, 0, 39, 15, 31, "rock");
            c.box(4, 2, 8, 15, 7, 19, null);        // hall
            c.box(16, 2, 12, 39, 4, 14, null);      // way out
            c.box(22, 2, 15, 24, 3, 22, null);      // pocket off the way
            c.box(40, 0, 0, 47, 1, 31, "rock");
            Core.Body in = body(c, "in the mouth", 38.5, 2, 13.5), side = body(c, "in the pocket", 23.5, 2, 21.5);
            c.give(Gift.at(p(9.5, 4, 13.5), 1, by("a")).put("tnt", 19));
            double[] seen = new double[2];
            double sx = side.x, sz = side.z;
            for (int i = 0; i < 80; i++) { c.step(); seen[0] = Math.max(seen[0], Math.hypot(in.vx, in.vz)); seen[1] = Math.max(seen[1], Math.hypot(side.vx, side.vz)); }
            ask("who stands in the mouth is thrown out, who is in the pocket much less", in.x > 41 && seen[0] > 2 * seen[1], f("%.1f and %.1f m/s, the first now at x = %.0f", seen[0], seen[1], in.x));
            ask("smoke came out by the mouth", c.air.outSmoke > .5, f("%.1f of 19 kg", c.air.outSmoke));
        }
        System.out.println("Methane under the roof of a stone room with a glass window; a lamp is switched, or not; or there is too little");
        for (double[] v : new double[][]{{14, 1}, {14, 0}, {3, 1}, {160, 1}}) {
            Core c = room("stone", false);
            c.box(17, 2, 11, 17, 3, 14, "glass");
            c.give(Gift.at(p(12, 4, 12), 4, by("pipe")).put("methane", v[0]).over(20));
            run(c, 25);
            String[] was = c.block.clone();
            if (v[1] > 0) c.give(Gift.at(p(12.5, 4.5, 12.5), .03, by("lamp")).heat(200));
            double most = 0;
            for (int i = 0; i < 80; i++) { c.step(); most = Math.max(most, c.read(p(12, 3, 12)).get("pressure")); }
            int glass = 8 - lost(c, was, "glass"), stone = lost(c, was, "stone");
            boolean boom = v[0] == 14 && v[1] > 0; // too much of it takes all the air and cannot burn
            ask(f("%.0f kg, %s", v[0], v[1] > 0 ? "spark" : "no spark"), boom == (glass < 8 || stone > 0), f("most pressure %.1f kPa, panes left %d of 8, stone gone %d", most / 1000, glass, stone));
        }
        System.out.println("The same laws, another fuel: a mist of 150 kg let go outside an open door, then lit");
        {
            Core c = room("planks", true);
            c.box(17, 2, 11, 17, 3, 13, null);
            String[] was = c.block.clone();
            c.give(Gift.at(p(6, 2, 12.5), 2.5, by("m")).put("mist", 150).over(1.5));
            c.hold(Rule.at(p(6, 2, 12.5), 4, by("m")).plus("wind", 6, 0, 0).over(3));
            run(c, 3);
            System.out.printf(Locale.ROOT, "      mist kg/m3: at the place %.3f, before the door %.3f, behind it %.3f; wind in the door %s%n", c.read(p(6, 2, 12)).get("kg/mist"), c.read(p(7.5, 1.5, 12.5)).get("kg/mist"), c.read(p(9.5, 2, 12)).get("kg/mist"), Arrays.toString(c.read(p(8.5, 1.5, 12.5)).way("wind")));
            double inside = c.read(p(12, 2, 12)).get("kg/mist") * 320;
            c.give(Gift.at(p(6, 2, 12.5), .2, by("m")).heat(20000));
            double most = 0, least = 0;
            for (int i = 0; i < 60; i++) { c.step(); double q = c.read(p(12, 3, 12)).get("pressure"); if (!Double.isNaN(q)) { most = Math.max(most, q); least = Math.min(least, q); } }
            int gone = lost(c, was, "planks");
            ask("it went in by the door before it was lit", inside > .5, f("%.1f kg inside", inside));
            ask("the house is burst from within", gone > 50, f("%d boards gone, most %.0f kPa, then %.1f kPa", gone, most / 1000, least / 1000));
        }
        System.out.println("A fire in a shut stone room; the door is opened later");
        {
            Core c = room("rock", false);
            c.box(10, 1, 10, 12, 3, 12, "planks");
            c.give(Gift.at(p(11.5, 3.5, 11.5), .3, by("fire")).heat(4e7).over(10));
            for (int k = 0; k < 6; k++) { run(c, 10); System.out.printf(Locale.ROOT, "      %d s: oxygen %.0f %%, wood %.0f kg, %.0f K, %.1f kPa%n", 10 * k + 10, 100 * c.read(p(14, 3, 14)).get("kg/oxygen") / Core.OXYGEN, left(c), c.read(p(14, 3, 14)).get("warmth"), c.read(p(14, 3, 14)).get("pressure") / 1000); }
            double o = c.read(p(14, 3, 14)).get("kg/oxygen") / Core.OXYGEN, before = left(c);
            run(c, 20);
            double shut = left(c), rate1 = (before - shut) / 20;
            c.box(8, 1, 11, 8, 3, 13, null);
            c.touched(p(8, 1, 11), p(8, 3, 13), by("door"));
            run(c, 60);
            double rate2 = (shut - left(c)) / 60;
            ask("shut in, it uses up its air and nearly dies; the open door wakes it", o < .8 && rate2 > 2 * rate1, f("oxygen %.0f %%, burns %.2f kg/s shut, %.2f open", 100 * o, rate1, rate2));
        }
        System.out.println("Dust that makes a wall weigh a tenth, for a time; the same push on both");
        {
            double[] x = new double[2];
            for (int k = 0; k < 2; k++) {
                Core c = new Core(W, 48, 24, 24);
                c.box(0, 0, 0, 47, 0, 23, "rock");
                c.box(10, 1, 10, 10, 3, 12, "planks");
                if (k == 1) c.hold(Rule.at(p(10.5, 2, 11.5), 2.5, by("witch")).times("density", .1).sticks().over(60));
                c.step();
                c.give(Gift.at(p(6.5, 2, 11.5), 1, by("tnt")).put("tnt", 5));
                double far = 0;
                for (int i = 0; i < 100; i++) { c.step(); for (Core.Piece q : c.pieces) far = Math.max(far, q.x - 10); for (int b = 0; b < c.block.length; b++) if ("planks".equals(c.block[b])) far = Math.max(far, c.x(b) - 10); }
                x[k] = far;
            }
            ask("dusted boards fly further", x[1] > 1.5 * x[0], f("%.0f and %.0f m", x[0], x[1]));
        }
        System.out.println("Weight turned round in the middle of a house; nothing is told to look");
        {
            Core c = room("rock", false);
            c.box(12, 1, 12, 12, 1, 12, "crate");
            run(c, .5);
            c.hold(Rule.at(p(12.5, 3, 12.5), 2.6, by("m")).plus("weight", 0, 19.62, 0).over(5));
            run(c, 3); System.out.println("      crates in flight " + c.pieces.size());
            int y = where(c, "crate");
            run(c, 5);
            ask("the crate falls up and, when it ends, down", y > 2 && where(c, "crate") == 1, f("up at y = %d, after it at y = %d", y, where(c, "crate")));
        }
        System.out.println("Cold first, then the blow; the same blow alone");
        {
            int[] gone = new int[2];
            for (int k = 0; k < 2; k++) {
                Core c = new Core(W, 24, 16, 24);
                c.box(0, 0, 0, 23, 0, 23, "rock");
                c.box(8, 1, 6, 8, 5, 16, "stone");
                int was = c.count("stone");
                if (k == 1) { c.give(Gift.at(p(8.5, 3, 11.5), 6, by("frost")).heat(-3e9).over(2)); run(c, 3); }
                c.give(Gift.at(p(4.5, 2, 11.5), 1, by("tnt")).put("tnt", 2.5));
                run(c, .1);
                int n = 0;  for (Core.Piece q : c.pieces) n += q.at.size();
                gone[k] = Math.max(n, was - c.count("stone"));
            }
            ask("the cold wall breaks more", gone[1] > gone[0], f("%d and %d blocks", gone[0], gone[1]));
        }
        System.out.println("A bridge on one latch: pushed, or made to bear nothing");
        for (int k = 0; k < 3; k++) {
            Core c = new Core(W, 32, 24, 16);
            c.box(0, 0, 0, 31, 0, 15, "rock"); c.box(4, 1, 7, 4, 10, 7, "rock"); c.box(5, 10, 7, 5, 10, 7, "glass"); c.box(6, 10, 7, 14, 10, 7, "planks");
            String[] was = c.block.clone();
            if (k == 0) c.give(Gift.at(p(5.5, 10.5, 7.5), .4, by("m")).push(0, 0, 400));
            if (k == 1) c.hold(Rule.at(p(5.5, 10.5, 7.5), .4, by("m")).times("bears/glass", 0));
            if (k == 2) c.give(Gift.at(p(5.5, 10.5, 7.5), .4, by("m")).push(0, 0, 40));
            run(c, 3);
            ask(new String[]{"400 N s on the latch at once: it goes, the bridge falls", "the latch bears nothing any more: the same", "40 N s: nothing"}[k], (lost(c, was, "planks") == 9) == (k < 2), lost(c, was, "planks") + " of 9 boards down");
        }
        System.out.println("Lead that burns: one line of data");
        {
            Core.fact("magic_lead s 11300 20000 500 2e6 .3 3 char .1");
            Core c = room("stone", true);
            c.box(12, 1, 12, 13, 1, 13, "magic_lead");
            c.give(Gift.at(p(13, 2, 13), 1.2, by("m")).heat(2e9).over(5));
            double k0 = left(c);
            run(c, 30);
            ask("it burns", left(c) < k0 - 20, f("%.0f kg gone", k0 - left(c)));
        }
        System.out.println("A guarded house beside the charge, and who is to blame for a fall");
        {
            Core c = new Core(W, 32, 24, 32);
            c.box(0, 0, 0, 31, 0, 31, "rock");
            c.box(8, 1, 8, 12, 5, 12, "planks"); c.box(18, 1, 8, 22, 5, 12, "planks");
            c.guard(n -> n.at().x() < 15, "broken", "laid");
            int was = left(c, 0, 15);
            UUID me = UUID.randomUUID();
            List<News> all = new ArrayList<>();
            c.hear("broken", all::add);
            c.give(Gift.at(p(15.5, 2, 10.5), 1, Cause.of("tnt", new UUID(7, 7), me)).put("tnt", 40));
            run(c, 6);
            ask("no block on the guarded side is lost", left(c, 0, 15) >= was, f("%d of %d there, %d gone on the other side", left(c, 0, 15), was, 125 - left(c, 16, 32)));
            ask("every break has the player as its author", !all.isEmpty() && all.stream().allMatch(n -> me.equals(n.cause().player())), all.size() + " breaks");
        }
        System.out.println("An island in the air as found; a torch beside it; then it is cut in two");
        {
            Core c = new Core(W, 32, 24, 16);
            c.box(0, 0, 0, 31, 0, 15, "rock");
            c.box(6, 12, 5, 24, 13, 9, "stone");
            int was = c.count("stone");
            run(c, 2);
            ask("nobody touched it: it stands", c.count("stone") == was && c.pieces.isEmpty(), c.count("stone") + " blocks");
            c.give(Gift.at(p(7, 14.5, 7), 1, by("torch")).heat(500).steady());
            run(c, 5);
            ask("a torch burns on it: it stands", c.count("stone") == was && c.pieces.isEmpty(), c.count("stone") + " blocks");
            // six rows of nineteen lose their neighbour
            c.box(12, 12, 5, 12, 13, 9, null);
            c.touched(p(12, 12, 5), p(12, 13, 9), by("saw"));
            run(c, 6);
            int small = 0, large = 0;
            for (int x = 6; x < 25; x++) for (int y = 12; y < 14; y++) for (int z = 5; z < 10; z++) if ("stone".equals(c.block[c.at(x, y, z)])) { if (x < 12) small++; else large++; }
            ask("cut in two, both halves hang", small == 60 && large == 120, small + " of 60 and " + large + " of 120 still up");
            c.box(7, 12, 5, 7, 13, 9, null);
            c.touched(p(7, 12, 5), p(7, 13, 9), by("saw"));
            run(c, 6);
            int end = 0, rest = 0;
            for (int x = 6; x < 25; x++) for (int y = 12; y < 14; y++) for (int z = 5; z < 10; z++) if ("stone".equals(c.block[c.at(x, y, z)])) { if (x < 7) end++; else rest++; }
            ask("a small end cut off it falls, no more", end == 0 && rest == 160, end + " of 10 and " + rest + " of 160 still up");
        }
        System.out.println("Ash on a roof: weight that nobody made a blow");
        {
            Core c = room("planks", true);
            c.give(Gift.at(p(12.5, 20, 12.5), 4, by("volcano")).put("ash", 90000).over(10));
            run(c, 14);
            int gone = 0; for (int x = 9; x < 17; x++) for (int z = 9; z < 17; z++) if (c.block[c.at(x, 6, z)] == null) gone++;
            ask("the roof gives way under enough of it", gone > 0 && c.why(p(12.5, 6.5, 12.5)).size() > 0, c.why(p(12.5, 6.5, 12.5)).size() > 0 ? c.why(p(12.5, 6.5, 12.5)).getFirst().text("how") + f(", bore %.0f Pa, bears %.0f", c.why(p(12.5, 6.5, 12.5)).getFirst().get("bore"), c.why(p(12.5, 6.5, 12.5)).getFirst().get("bears")) : gone + " gone");
        }
        System.out.println("A charge announced two seconds ahead, moved, while a wall is changed; one that is called off; and one said at the last moment");
        {
            String[] end = new String[3];
            for (int k = 0; k < 3; k++) {
                Core c = room("planks", true);
                run(c, 1);
                Cause who = new Values.C(new UUID(7, 7), "shell", null, Set.of());
                Gift there = Gift.at(p(12.5, 2, 12.5), 1, who).put("tnt", 6);
                Deed d = k == 0 ? c.give(Gift.at(p(20.5, 2, 12.5), 1, who).put("tnt", 6), 2) : k == 2 ? c.give(there, 2) : null;
                for (int t = 0; t < 39; t++) { if (t == 10 && k == 0) d.change(there); if (t == 20) c.box(10, 2, 8, 11, 3, 8, null); if (t == 30 && k == 2) d.end(); c.step(); }
                if (k == 1) c.give(there, 0);
                String before = c.picture();
                run(c, 6);
                end[k] = c.picture() + (k == 2 ? before.equals(c.picture()) ? " nothing" : " something" : "");
            }
            ask("announced and moved, it ends as if said at the last moment", end[0].equals(end[1]), end[0] + " | " + end[1]);
            ask("called off, nothing has happened", end[2].endsWith("nothing"), end[2]);
        }
        System.out.println("The account, and the same again");
        {
            String[] pic = new String[3];
            double off = 0, offAir = 0;
            for (int k = 0; k < 3; k++) {
                Core c = room("planks", true);
                double m0 = c.matter();
                c.step();
                double air0 = c.air.total(c.air.mass) + c.air.outMass, new0 = c.air.newAir;
                List<Gift> g = new ArrayList<>(List.of(Gift.at(p(12.5, 2, 12.5), 1, new Values.C(new UUID(1, 1), "a", null, Set.of())).put("tnt", 6), Gift.at(p(20.5, 2, 12.5), 1, new Values.C(new UUID(1, 2), "b", null, Set.of())).put("tnt", 9), Gift.at(p(10.5, 2, 10.5), 1, new Values.C(new UUID(1, 3), "c", null, Set.of())).put("methane", 3)));
                if (k == 1) Collections.reverse(g);
                if (k == 2) Collections.swap(g, 0, 1);
                double was = c.inKg;
                for (Gift q : g) c.give(q);
                run(c, 10);
                pic[k] = c.picture() + f(" %.9f", c.air.outSmoke);
                double solid = c.matter() + c.outKg - m0, air = c.air.total(c.air.mass) + c.air.outMass - air0 - (c.air.newAir - new0) * Flow.RHO0;
                off = solid + air - (c.inKg - was);
                offAir = c.inKg - was;
            }
            ask("three gifts given in three orders end alike to the last digit", pic[0].equals(pic[1]) && pic[0].equals(pic[2]), String.join(" | ", pic));
            ask("kilograms given are found again", Math.abs(off) < 1e-3, f("%.3f kg given, %.1e off", offAir, off));
        }
        System.out.printf("%d as asked, %d not%n", good, bad);
    }
    static double left(Core c) { double s = 0; for (int i = 0; i < c.block.length; i++) if (c.block[i] != null && Core.FACTS.get(c.block[i]).burns() > 0) s += c.left[i] * Core.FACTS.get(c.block[i]).density(); return s; }
    static int lost(Core c, String[] was, String of) { int n = 0; for (int i = 0; i < was.length; i++) if (of.equals(was[i]) && !of.equals(c.block[i])) n++; return n; }
    static int left(Core c, int x0, int x1) { int n = 0; for (int i = 0; i < c.block.length; i++) if ("planks".equals(c.block[i]) && c.x(i) >= x0 && c.x(i) < x1) n++; return n; }
    static int where(Core c, String of) { for (int i = 0; i < c.block.length; i++) if (of.equals(c.block[i])) return c.y(i); return -1; }
}
