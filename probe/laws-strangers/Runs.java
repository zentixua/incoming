import java.lang.reflect.Proxy;
import java.util.*;
import java.util.function.Function;
import ua.zentix.laws.v1.*;

/**
 * The strangers' mods, unedited, in a world of the rough core. Each scene is one of their own expectations (EXPECT.md), made smaller where the setting is too large for a grid in memory; said where it is.
 * Everything a mod wants of the game that a scene does not name answers nothing: 0, false, null, an empty list.
 */
public final class Runs {
    static final String W = "overworld";
    static int good, bad;
    static final Random R = new Random(1);
    static String f(String s, Object... a) { return String.format(Locale.ROOT, s, a); }
    static void head(String s) { System.out.println(s); }
    static void ask(String what, boolean ok, String got) { if (ok) good++; else bad++; System.out.printf("   %s %s: %s%n", ok ? "yes" : "NO ", what, got); }
    static Place p(double x, double y, double z) { return Place.of(W, null, x, y, z); }
    static UUID id(int i) { return new UUID(42, i); }

    @SuppressWarnings("unchecked") static <T> T game(Class<T> c, Map<String, Function<Object[], Object>> of) {
        return (T) Proxy.newProxyInstance(c.getClassLoader(), new Class<?>[]{c}, (o, m, a) -> {
            Function<Object[], Object> g = of.get(m.getName());
            if (g != null) return g.apply(a);
            Class<?> r = m.getReturnType();
            if (m.getName().equals("world")) return W;
            if (m.getName().equals("equals")) return o == a[0];
            if (m.getName().equals("hashCode")) return 1;
            return r == boolean.class ? false : r == double.class ? (Object) 0. : r == long.class ? (Object) 0L : r == int.class ? (Object) 0 : r == float.class ? (Object) 0f
                : List.class.isAssignableFrom(r) || r == Collection.class ? List.of() : r == String.class ? "" : Map.class.isAssignableFrom(r) ? Map.of() : null;
        });
    }
    static void run(Rough c, double s, Runnable... mods) { for (int i = 0; i < Math.round(s * 20); i++) { for (Runnable m : mods) m.run(); c.step(); } }
    static Rough.Body body(Rough c, int n, double x, double y, double z, double kg) { Rough.Body b = new Rough.Body(); b.id = id(n); b.name = b.id.toString(); b.x = x; b.y = y; b.z = z; b.kg = kg; c.bodies.add(b); return b; }
    static int count(Rough c, String of, int x0, int y0, int z0, int x1, int y1, int z1) { int n = 0; for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) if (of.equals(c.block[c.at(x, y, z)])) n++; return n; }
    static Rough land(int x, int y, int z, String of) { Rough c = new Rough(W, x, y, z); c.box(0, 0, 0, x - 1, 0, z - 1, of); return c; }
    static void hollow(Rough c, int x0, int y0, int z0, int x1, int y1, int z1, String of) { c.box(x0, y0, z0, x1, y1, z1, of); c.box(x0 + 1, y0 + 1, z0 + 1, x1 - 1, y1 - 1, z1 - 1, null); }

    /** Blocks of a kind told broken: what is broken may lie down again where it stood. */
    static int[] broken(Rough c, String of) { int[] n = new int[1]; Set<String> once = new HashSet<>(); c.hear("broken", w -> { if (w.text("was").equals(of) && once.add(w.at().x() + " " + w.at().y() + " " + w.at().z())) n[0]++; }); return n; }

    static void firedamp() {
        head("Firedamp, Anna: a shut room 6x3x6 of stone with one wall of planks, a torch in the middle");
        for (double kg : new double[]{7, 2}) {
            Rough c = new Rough(W, 24, 16, 24);
            c.box(0, 0, 0, 23, 0, 23, "stone"); hollow(c, 7, 0, 7, 14, 4, 14, "stone"); c.box(7, 1, 8, 7, 3, 13, "planks");
            for (int q = 0; q < 4; q++) c.give(Gift.at(p(9.5 + q % 2 * 3, 2.5, 9.5 + q / 2 * 3), 1.45, Cause.of("x", id(1), null)).put("methane", kg / 4)); // four balls that stay within the walls: one that fills the room reaches out of it
            var fl = new anna.FiredampMod.FiredampGame.Flame(id(2), p(10.5, 2.5, 10.5), 2000, id(3));
            anna.FiredampMod m = new anna.FiredampMod(c, game(anna.FiredampMod.FiredampGame.class, Map.of("flames", a -> List.of(fl))));
            int[] gone = broken(c, "planks");
            run(c, 6, m::tick);
            int left = 18 - Math.min(18, gone[0]);
            ask(f("%.0f kg: %s", kg, kg == 7 ? "at least half of 18 planks broken, stone stands" : "fewer than 5 planks broken"), kg == 7 ? left <= 9 : left > 13, f("%d of 18 planks told broken, stone lost %d", 18 - left, 8 * 8 * 5 - 6 * 6 * 3 - 18 - count(c, "stone", 7, 0, 7, 14, 4, 14)));
        }
        head("Firedamp, Dmitri: the same room, 7 kg; his torch is 200 W, steady, as he read \"a flame that moves\"");
        Rough c = new Rough(W, 24, 16, 24);
        c.box(0, 0, 0, 23, 0, 23, "stone"); hollow(c, 7, 0, 7, 14, 4, 14, "stone"); c.box(7, 1, 8, 7, 3, 13, "planks");
        double[] blue = new double[1];
        dmitri.FiredampMod m = new dmitri.FiredampMod(c, game(dmitri.FiredampMod.FiredampGame.class, Map.of("flames", a -> List.of(new dmitri.FiredampMod.Flame(id(2), p(10.5, 2.5, 10.5), id(3))), "blueCap", a -> { blue[0] = Math.max(blue[0], (Double) a[1]); return null; })));
        for (int q = 0; q < 4; q++) m.pocket(p(9.5 + q % 2 * 3, 2.5, 9.5 + q / 2 * 3), 12, .225); // his ball for 108 m3 reaches out of the room: four smaller ones, as much gas
        run(c, 30, m::tick);
        ask("the gas catches", count(c, "planks", 7, 1, 8, 7, 3, 13) < 18 || c.read(p(10.5, 2.5, 10.5)).get("kg/methane") < .01, f("after 30 s %.3f kg/m3 at the torch, %.0f K, %d of 18 planks stand", c.read(p(10.5, 2.5, 10.5)).get("kg/methane"), c.read(p(10.5, 2.5, 10.5)).get("warmth"), count(c, "planks", 7, 1, 8, 7, 3, 13)));
    }

    static Rough room(boolean shaft, int door) {
        Rough c = new Rough(W, 32, 28, 16);
        c.box(0, 0, 0, 31, 0, 15, "stone"); hollow(c, 1, 0, 3, 8, 4, 10, "stone");
        if (shaft) { c.box(4, 5, 5, 6, 24, 7, "stone"); c.box(5, 4, 6, 5, 24, 6, null); }
        if (door > 0) { hollow(c, 8, 0, 3, 15, 4, 10, "stone"); if (door == 2) c.box(8, 1, 6, 8, 2, 6, null); }
        for (int q = 0; q < 4; q++) c.give(Gift.at(p(3.5 + q % 2 * 3, 2.5, 5.5 + q / 2 * 3), 1.45, Cause.of("x", id(1), null)).put("methane", 7 / 4.));
        return c;
    }
    static double[] gas(Rough c, int x0, int x1) { double kg = 0, most = 0; for (int x = x0; x <= x1; x++) for (int y = 1; y < 4; y++) for (int z = 4; z < 10; z++) if (c.block[c.at(x, y, z)] == null) { double g = c.read(p(x + .5, y + .5, z + .5)).get("kg/methane"); kg += g; most = Math.max(most, g); } return new double[]{kg, most}; }
    static void gasway() {
        head("Firedamp, Anna: 7 kg in a shut room of stone 6x3x6, a shaft of 1x1, 20 m up to the open; the shaft shut by a stone; a second room behind a shut door, and an open one");
        Rough c = room(true, 0); run(c, 600);
        ask("by the shaft it is gone after 10 min", gas(c, 2, 7)[1] < .033, f("%.3f kg/m3 at most, %.1f kg left", gas(c, 2, 7)[1], gas(c, 2, 7)[0]));
        c = room(true, 0); c.box(5, 24, 6, 5, 24, 6, "stone"); run(c, 600);
        ask("shut, more than 6 kg are still there", gas(c, 2, 7)[0] > 6, f("%.1f kg in the room", gas(c, 2, 7)[0]));
        c = room(false, 1); run(c, 300);
        ask("behind a shut door under 0.1 kg after 5 min", gas(c, 9, 14)[0] < .1, f("%.2f kg", gas(c, 9, 14)[0]));
        c = room(false, 2); run(c, 300);
        ask("behind an open one over 1.5 kg", gas(c, 9, 14)[0] > 1.5, f("%.2f kg", gas(c, 9, 14)[0]));
    }

    /** A tornado over a hut in its way, one beside it, a cellar: for both who wrote one. */
    static Rough storm(boolean huts) {
        Rough c = land(72, 52, 72, "rock");
        c.box(0, 0, 0, 71, 5, 71, "rock");
        c.box(0, 5, 0, 71, 5, 71, "dirt");
        if (huts) {
            hollow(c, 32, 5, 32, 38, 9, 38, "planks"); c.box(32, 10, 32, 38, 10, 38, "leaves");
            hollow(c, 32, 5, 4, 38, 9, 10, "planks");
            hollow(c, 48, 5, 32, 54, 9, 38, "stone");
            c.box(20, 2, 34, 22, 3, 36, null);
        }
        return c;
    }
    static void tornado() {
        head("Twister, Anna: its eye goes 36 m through a hut of planks; a second hut 28 m beside the way, a hut of stone in the way, a cellar under it (her oak fence and the widths of her houses left out)");
        Rough c = storm(true);
        Rough.Body cellar = body(c, 11, 21.5, 2, 35.5, 70), cow = body(c, 12, 26.5, 6, 38.5, 400), far = body(c, 13, 36.5, 6, 66.5, 400);
        double cx = cellar.x, cz = cellar.z, high = 0;
        // her eye is a body that the game moves and no wind carries: kept beside the bodies, known by its id
        List<Rough.Body> eye = new ArrayList<>();
        int planks = count(c, "planks", 32, 6, 32, 38, 9, 38), leaves = count(c, "leaves", 32, 10, 32, 38, 10, 38), beside = count(c, "planks", 32, 6, 4, 38, 9, 10), stone = count(c, "stone", 48, 6, 32, 54, 9, 38);
        anna.TwisterMod m = eyes(c, eye, 35.5);
        for (int i = 0; i < 20 * 104; i++) { m.tick(); if (i > 20 * 88) { c.step(); high = Math.max(high, cow.y); } }
        ask("over 80 % of the leaves", count(c, "leaves", 32, 10, 32, 38, 10, 38) < .2 * leaves, f("%d of %d left", count(c, "leaves", 32, 10, 32, 38, 10, 38), leaves));
        int p2 = count(c, "planks", 32, 6, 32, 38, 9, 38);
        ask("at least a quarter of the planks", p2 <= .75 * planks, f("%d of %d left", p2, planks));
        ask("over 90 % of the stone stands", count(c, "stone", 48, 6, 32, 54, 9, 38) > .9 * stone, f("%d of %d", count(c, "stone", 48, 6, 32, 54, 9, 38), stone));
        ask("the hut beside the way loses no more than 2", beside - count(c, "planks", 32, 6, 4, 38, 9, 10) <= 2, f("%d lost", beside - count(c, "planks", 32, 6, 4, 38, 9, 10)));
        ask("who sits in the cellar moves less than 0.5 m", Math.hypot(cellar.x - cx, cellar.z - cz) < .5, f("%.2f m", Math.hypot(cellar.x - cx, cellar.z - cz)));
        ask("a cow in the way is lifted, one 31 m beside is not moved", high > 8 && Math.hypot(far.x - 36.5, far.z - 66.5) < 1, f("the one up to y = %.0f, the other moved %.1f m", high, Math.hypot(far.x - 36.5, far.z - 66.5)));
    }
    static anna.TwisterMod eyes(Rough c, List<Rough.Body> eye, double z) {
        anna.TwisterMod m = new anna.TwisterMod(c, game(anna.TwisterMod.TwisterGame.class, Map.of("random", a -> eye.isEmpty() ? 0. : .5,
            "spawnEye", a -> { Rough.Body b = new Rough.Body(); b.id = id(900); Place q = (Place) a[0]; b.x = q.x(); b.y = q.y(); b.z = q.z(); eye.add(b); c.eyes.add(b); return b.id; },
            "moveEye", a -> { Place q = (Place) a[1]; Rough.Body b = eye.getFirst(); b.x = q.x(); b.y = q.y(); b.z = q.z(); return null; },
            "ground", a -> new anna.TwisterMod.TwisterGame.Ground(6, 0, false, false))));
        if (c.mesh == null) c.step(); // the world has been there before the storm
        m.call(p(6, 6, z), 60);
        return m;
    }

    static void guns() {
        head("Ironsights, Felix: one rifle shot (9.5 g, 820 m/s) at a cow behind a door of planks, leaves and glass; behind two blocks of stone");
        for (boolean stone : new boolean[]{false, true}) {
            Rough c = land(40, 8, 9, "rock");
            if (stone) c.box(10, 1, 3, 11, 3, 5, "stone"); else { c.box(10, 1, 4, 10, 2, 4, "planks"); c.box(12, 1, 4, 12, 2, 4, "leaves"); c.box(14, 1, 4, 14, 2, 4, "glass"); }
            Rough.Body cow = body(c, 21, 17.5, 1, 4.5, 400);
            List<String> hit = new ArrayList<>();
            c.hear("struck", n -> hit.add(n.text("body")));
            felix.IronsightsMod m = new felix.IronsightsMod(c, game(felix.IronsightsMod.IronsightsGame.class, Map.of("eye", a -> p(3, 1.5, 4.5), "look", a -> new double[]{1, 0, 0}, "takeRound", a -> true)));
            m.fire(id(22), felix.IronsightsMod.Gun.RIFLE);
            run(c, 1, m::tick);
            boolean met = hit.contains(cow.id.toString());
            ask(stone ? "two blocks of stone: the cow is not hurt and the line not open" : "door, leaves, pane: the cow is hurt", stone != met && (!stone || count(c, "stone", 10, 1, 4, 11, 1, 4) > 0), f("cow %s; left of what stood in the line: %d planks, %d leaves, %d glass, %d stone", met ? "hit" : "not hit", count(c, "planks", 10, 1, 4, 10, 1, 4), count(c, "leaves", 12, 1, 4, 12, 1, 4), count(c, "glass", 14, 1, 4, 14, 1, 4), count(c, "stone", 10, 1, 4, 11, 1, 4)));
        }
    }

    static edith.SpellweatherMod edith(Rough c, Place at, boolean[] shoveable) {
        return new edith.SpellweatherMod(c, game(edith.SpellweatherMod.SpellweatherGame.class, Map.of("online", a -> true, "eyes", a -> new double[]{at.x() - 4, at.y(), at.z()}, "look", a -> new double[]{1, 0, 0},
            "aim", a -> new edith.SpellweatherMod.Aim(at, null, 4, false), "boulder", a -> { List<Place> l = new ArrayList<>(); for (int x = 0; x < 2; x++) for (int y = 0; y < 2; y++) for (int z = 0; z < 2; z++) l.add(p(Math.floor(at.x()) + x + .5, Math.floor(at.y()) + y + .5, Math.floor(at.z()) + z + .5)); return l; })));
    }
    static void magic() {
        head("Spellweather, Boris: lightness on a crate, then the same shove as on a crate without it (his want 7.2; he wrote no expectations)");
        double[] went = new double[2];
        for (int k = 0; k < 2; k++) {
            Rough c = land(40, 10, 9, "rock");
            c.box(10, 1, 4, 10, 1, 4, "crate");
            boris.SpellweatherMod m = new boris.SpellweatherMod(c, game(boris.SpellweatherMod.SpellweatherGame.class, Map.of("target", a -> p(10.5, 1.5, 4.5), "look", a -> new double[]{1, 0, 0}, "eye", a -> p(5, 1.5, 4.5))));
            if (k == 1) m.cast(id(31), boris.SpellweatherMod.Spell.LIGHTNESS);
            run(c, .5, m::tick);
            c.give(Gift.at(p(10.5, 1.5, 4.5), 0, Cause.of("x", id(5), null)).push(150, 60, 0));
            run(c, 3, m::tick);
            for (int x = 0; x < 40; x++) for (int y = 1; y < 10; y++) for (int z = 0; z < 9; z++) if ("crate".equals(c.block[c.at(x, y, z)])) went[k] = x - 10;
        }
        ask("the light one goes, the heavy one does not", went[0] == 0 && went[1] >= 1, f("%.0f and %.0f m", went[0], went[1]));
        head("Spellweather, Boris: cold for 3 s on a wall of stone, then a blow; the same blow alone (his wind spell is not used)");
        StringBuilder row = new StringBuilder(); int less = 0, more = 0;
        for (double kg : new double[]{2, 4, 6, 8, 12, 16}) {
            int[] lost = new int[2];
            for (int k = 0; k < 2; k++) {
                Rough c = land(24, 10, 15, "rock");
                c.box(10, 1, 3, 10, 4, 11, "stone");
                boris.SpellweatherMod m = new boris.SpellweatherMod(c, game(boris.SpellweatherMod.SpellweatherGame.class, Map.of("target", a -> p(10.5, 2.5, 7.5), "look", a -> new double[]{0, 0, 1}, "eye", a -> p(5, 2.5, 7.5))));
                m.tick();
                if (k == 1) m.cast(id(31), boris.SpellweatherMod.Spell.COLD);
                run(c, 4, m::tick);
                c.give(Gift.at(p(5.5, 2.5, 7.5), 0, Cause.of("x", id(6), null)).put("tnt", kg));
                run(c, .1, m::tick);
                lost[k] = 36 - count(c, "stone", 10, 1, 3, 10, 4, 11);
            }
            row.append(f(" %.0f kg %d and %d;", kg, lost[0], lost[1]));
            if (lost[1] > lost[0]) more++; if (lost[1] < lost[0]) less++;
        }
        ask("the cold wall loses more at some charge and less at none", more > 0 && less == 0, "of 36, warm and cold:" + row);
    }

    static void quench() {
        head("Spellweather, Edith: the same cold for 3 s on a stone of 300 K and on one of 1000 K");
        for (int k : new int[]{300, 1000}) {
            Rough c = land(16, 8, 9, "rock"); c.box(9, 1, 4, 9, 3, 4, "stone");
            int i = c.at(9, 2, 4); c.heat[i] = (k - Flow.T0) * Rough.CP * Rough.SKIN * 2400;
            edith.SpellweatherMod m = edith(c, p(9.5, 2.5, 4.5), null);
            m.cast(id(35), edith.SpellweatherMod.Spell.COLD, 1);
            run(c, 3, m::tick); m.release(id(35)); run(c, 1, m::tick);
            ask(k == 300 ? "the first is whole" : "the second is broken", (c.block[i] != null) == (k == 300), c.block[i] == null ? "broken" : f("whole, %.0f K", c.warm(i)));
        }
    }

    static void stars() {
        head("Falling Star, Clara: the iron at 1200 K set on a floor of planks, and the same at 300 K");
        for (double k : new double[]{1200, 300}) {
            Rough c = land(13, 10, 13, "rock"); c.box(4, 1, 4, 8, 1, 8, "planks");
            clara.FallingStarMod m = new clara.FallingStarMod(c, game(clara.FallingStarMod.FallingStarGame.class, Map.of("setCore", a -> { c.box(6, 2, 6, 6, 2, 6, "iron"); return null; })));
            try { var core = clara.FallingStarMod.class.getDeclaredMethod("core", String.class, double.class, double.class, double.class, double.class, Cause.class); core.setAccessible(true); core.invoke(m, W, 6.5, 2.5, 6.5, k, Cause.of("fallingstar", id(36), null)); } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
            double most = 0; for (int i = 0; i < 20 * 60; i++) { m.tick(); c.step(); most = Math.max(most, c.warm(c.at(6, 1, 6))); if (i == 199 && k > 1000) ask("a plank under it burns within 10 s", most > 570, f("%.0f K at most, the iron %.0f K", most, c.warm(c.at(6, 2, 6)))); }
            if (k < 1000) ask("none burns in a minute", most < 570, f("%.0f K at most", most));
        }
        head("Falling Star, Felix: 1000 kg of iron at 3000 m/s on 2 m of dirt over rock: a bowl 6 to 14 m across, 1.5 to 5 m deep");
        Rough c = land(56, 40, 56, "rock"); c.box(0, 0, 0, 55, 9, 55, "rock"); c.box(0, 10, 0, 55, 11, 55, "dirt");
        int[] fell = new int[1], booms = new int[1];
        felix.FallingStarMod m = new felix.FallingStarMod(c, game(felix.FallingStarMod.FallingStarGame.class, Map.of("groundY", a -> 12., "sound", a -> { if ("fallingstar:impact".equals(a[1])) fell[0]++; if ("fallingstar:boom".equals(a[1])) booms[0]++; return null; })));
        m.summon(p(28.5, 12, 28.5), 1000, 3000, 0, 90, null);
        for (int i = 0, after = 0; i < 20 * 90 && after < 20 * 5; i++) { m.tick(); if (fell[0] > 0) { c.step(); after++; } }
        int deep = 0, wide = 0; for (int x = 0; x < 56; x++) { boolean any = false; for (int z = 0; z < 56; z++) for (int y = 11; y > 0 && c.block[c.at(x, y, z)] == null; y--) { deep = Math.max(deep, 12 - y); any = true; } if (any) wide++; }
        ask("the bowl", wide >= 6 && wide <= 14 && deep >= 2 && deep <= 5, f("%d m across, %d deep, from %d pieces that came down after %d break-ups", wide, deep, fell[0], booms[0]));
    }
    static void boulder() {
        head("Spellweather, Edith: a shove of 150 N s by hand at a loose boulder of 8 crates, heavy and lightened");
        for (boolean light : new boolean[]{false, true}) {
            Rough c = land(40, 10, 9, "rock"); c.box(10, 1, 4, 11, 2, 5, "crate");
            edith.SpellweatherMod m = edith(c, p(10.5, 1.5, 4.5), null);
            if (light) { m.cast(id(37), edith.SpellweatherMod.Spell.LIGHTNESS, 1); run(c, .5, m::tick); }
            m.shove(id(37)); run(c, 2, m::tick);
            int still = count(c, "crate", 10, 1, 4, 11, 2, 5);
            ask(light ? "light, it moves" : "heavy, it stays", light ? still < 8 : still == 8, still + " of 8 where they were");
        }
    }

    static clara.OldHandsMod old(Rough c, Map<String, Function<Object[], Object>> more) {
        Map<String, Function<Object[], Object>> g = new HashMap<>(more);
        g.put("shape", a -> { int i = c.at((Integer) a[1], (Integer) a[2], (Integer) a[3]); return i < 0 || c.block[i] == null ? clara.OldHandsMod.OldHandsGame.Shape.AIR : clara.OldHandsMod.OldHandsGame.Shape.FULL; });
        g.put("openSky", a -> { int x = (Integer) a[1], y = (Integer) a[2], z = (Integer) a[3]; for (; y < c.ny; y++) if (c.at(x, y, z) >= 0 && y >= 0 && c.block[c.at(x, y, z)] != null) return false; return true; });
        g.put("snapshot", a -> { int i = c.at((Integer) a[1], (Integer) a[2], (Integer) a[3]); return i < 0 || c.block[i] == null ? "" : c.block[i]; });
        g.put("restore", a -> { int i = c.at((Integer) a[1], (Integer) a[2], (Integer) a[3]); if (i >= 0) { c.block[i] = "".equals(a[4]) ? null : (String) a[4]; c.changed = true; } return null; });
        return new clara.OldHandsMod(c, game(clara.OldHandsMod.OldHandsGame.class, g));
    }
    static void ages() {
        head("Old Hands, Clara: a hall of stone 9x5x9 under the sky, three beams and a floor of planks on them, aged to 300 years; a corner that is cared for; one undo");
        Rough c = land(20, 12, 20, "rock");
        hollow(c, 4, 0, 4, 12, 5, 12, "stone"); c.box(4, 5, 4, 12, 5, 12, null); c.box(4, 0, 4, 12, 0, 12, "rock");
        for (int x : new int[]{6, 8, 10}) c.box(x, 4, 5, x, 4, 11, "wood");
        c.box(5, 5, 5, 11, 5, 11, "planks");
        String[] was = c.block.clone();
        int stone = count(c, "stone", 4, 1, 4, 12, 5, 12), wood = count(c, "wood", 4, 4, 4, 12, 4, 12);
        clara.OldHandsMod m = old(c, Map.of());
        m.care(id(41), W, 9, 1, 9, 13, 6, 13);
        m.paint(id(41), W, 8, 3, 8, 8);
        m.dial(id(41), 300);
        run(c, 120, m::tick);
        int beams = count(c, "wood", 4, 4, 4, 12, 4, 12);
        ask("a beam has come down, over 90 % of the stone stands", beams < wood && count(c, "stone", 4, 1, 4, 12, 5, 12) > .9 * stone, f("%d of %d beam blocks up, %d of %d stone", beams, wood, count(c, "stone", 4, 1, 4, 12, 5, 12), stone));
        int diff = 0; for (int x = 9; x <= 13; x++) for (int y = 1; y <= 6; y++) for (int z = 9; z <= 13; z++) if (!Objects.equals(was[c.at(x, y, z)], c.block[c.at(x, y, z)])) diff++;
        ask("in the corner that is cared for nothing differs", diff == 0, diff + " blocks");
        m.undo(id(41));
        run(c, 12, m::tick);
        diff = 0; for (int i = 0; i < was.length; i++) if (!Objects.equals(was[i], c.block[i])) diff++;
        ask("after the undo all is as before, and nothing falls for 10 s", diff == 0 && c.pieces.isEmpty(), diff + " blocks differ" + differs(c, was));
    }

    static String differs(Rough c, String[] was) { Map<String, Integer> m = new TreeMap<>(); for (int i = 0; i < was.length; i++) if (!Objects.equals(was[i], c.block[i])) m.merge((was[i] == null ? "nothing" : was[i]) + " is " + (c.block[i] == null ? "nothing" : c.block[i]), 1, Integer::sum); return m.isEmpty() ? "" : " " + m; }

    static void clock() {
        head("Inside the Clock, Dmitri: the drive leans on what jams the door, a plank or obsidian");
        for (String of : new String[]{"planks", "obsidian"}) {
            Rough c = land(16, 10, 16, "rock");
            hollow(c, 4, 1, 4, 10, 6, 10, "stone"); c.box(4, 2, 7, 4, 3, 7, null); c.box(4, 2, 7, 4, 2, 7, of);
            var room = new dmitri.InsideTheClockMod.Room(id(51), p(4.5, 1.5, 4.5), p(10.5, 6.5, 10.5), p(7.5, 1.5, 7.5), 0);
            int[] told = broken(c, of);
            double[] share = new double[1]; long[] day = {0};
            dmitri.InsideTheClockMod m = new dmitri.InsideTheClockMod(c, game(dmitri.InsideTheClockMod.InsideTheClockGame.class, Map.of("rooms", a -> List.of(room), "savedHeight", a -> 20., "dayTicks", a -> day[0]++, "pose", a -> { share[0] = (Double) a[1]; return null; },
                "obstruction", a -> (Double) a[1] > .1 && told[0] == 0 ? p(4.5, 2.5, 7.5) : null, "driveDirection", a -> new double[]{0, 0, 1}, "savedTurns", a -> Map.of())));
            int[] gone = broken(c, of);
            run(c, 70, m::tick);
            boolean holds = gone[0] == 0;
            ask(of + (of.equals("planks") ? " breaks and the turn ends" : " stays whole and stops it"), of.equals("planks") ? !holds && share[0] >= 1 : holds && share[0] < .2, f("%s, turned %.0f %%", holds ? "whole" : "broken", 100 * share[0]));
        }
    }

    static void weather() {
        head("Proper Weather, Dmitri: a storm of rain over a hut of planks with a flat roof");
        Rough c = land(40, 60, 40, "dirt");
        hollow(c, 16, 0, 16, 22, 4, 22, "planks"); c.box(16, 0, 16, 22, 0, 22, "dirt");
        dmitri.ProperWeatherMod m = new dmitri.ProperWeatherMod(c, game(dmitri.ProperWeatherMod.ProperWeatherGame.class, Map.of("players", a -> Map.of(id(61), p(19.5, 1, 19.5)))));
        m.storm(19, 19, .5, 0, 400, false);
        run(c, 300, m::tick);
        double in = 0, out = 0, roof = 0, least = 1e9; int n = 0, dry = 0;
        for (int x = 17; x < 22; x++) for (int z = 17; z < 22; z++) { in += c.read(p(x + .5, .5, z + .5)).get("lies/water"); roof += c.read(p(x + .5, 4.5, z + .5)).get("lies/water"); }
        for (int x = 2; x < 38; x++) for (int z = 2; z < 12; z++) { double w = c.read(p(x + .5, .5, z + .5)).get("lies/water"); out += w; least = Math.min(least, w); if (w == 0) dry++; n++; }
        ask("nothing on the floor inside", in == 0 && roof > 0, f("%.1f kg inside, %.1f on the roof", in, roof));
        ask("more than 3 kg on every square metre of open ground after 5 minutes", least > 3, f("%.2f in the mean, %d of %d squares have none", out / n, dry, n));
    }

    static void fences() {
        head("Good Soil, Clara: five cows push (2.5 kN) on one oak fence between two others; one cow");
        for (int cows : new int[]{5, 1}) {
            Rough c = land(16, 6, 9, "rock"); c.box(7, 1, 3, 7, 1, 5, "fence");
            clara.GoodSoilMod m = new clara.GoodSoilMod(c, game(clara.GoodSoilMod.GoodSoilGame.class, Map.of("crowdsAtFences", a -> List.of(new clara.GoodSoilMod.GoodSoilGame.Crowd(7.5, 1.5, 4.5, 1, 0, cows)))));
            run(c, 3, m::tick);
            boolean gone = c.block[c.at(7, 1, 4)] == null;
            ask(cows + (cows == 5 ? " break it within 3 s" : " does not"), gone == (cows == 5), gone ? "broken" : "whole");
        }
    }

    /** Found by the undo of Old Hands: a mod, or a player, sets blocks in a shut room. What is in it must go somewhere. */
    static void filled() {
        head("Blocks set into a shut room of stone with one pane, and told by touched: 1 into 3, 1 into 27");
        for (int k : new int[]{1, 3}) {
            Rough c = land(12, 12, 12, "rock");
            c.box(2, 1, 2, 3 + k, k == 1 ? 5 : 5, 3 + k, "stone"); c.box(3, 2, 3, 2 + k, 4, 2 + k, null); c.box(2, 3, 3, 2, 3, 3, "glass");
            int[] gone = broken(c, "glass");
            run(c, 1);
            c.box(3, 2, 3, 3, 2, 3, "stone"); c.touched(p(3, 2, 3), p(3, 2, 3), Cause.of("x", id(7), null));
            c.step(); double pa = c.read(p(3.5, 4.5, 3.5)).get("pressure");
            run(c, 1);
            ask(f("%d m3: the pane stands", 3 * k * k), gone[0] == 0, f("%.0f kPa, the pane %s", pa / 1000, gone[0] > 0 ? "is gone" : "stands"));
        }
    }

    /** What a cause that spares a body's id does to a push on that body: the comment leaves it open, Clara and Edith both asked. */
    static void spared() {
        head("A steady push on a body: by a cause that spares that body, and by one that does not");
        for (boolean spare : new boolean[]{true, false}) {
            Rough c = land(40, 8, 9, "rock"); Rough.Body jet = body(c, 101, 5.5, 1, 4.5, 1000);
            Cause by = Cause.of("x", id(8), null);
            c.give(Gift.at(Place.of(W, jet.id, 0, 0, 0), 0, spare ? by.spares(jet.id.toString()) : by).push(20000, 0, 0).steady(), 0);
            run(c, 2);
            ask(spare ? "spared, it stays" : "else it goes", spare ? jet.x < 6 : jet.x > 8, f("%.1f m in 2 s", jet.x - 5.5));
        }
    }

    static void rail() {
        head("Heavy Rail, Anna: an engine of 80 t at 15 m/s meets a wall of planks on the line, and a cow");
        for (boolean wall : new boolean[]{true, false}) {
            Rough c = land(120, 8, 11, "rock");
            if (wall) c.box(60, 1, 3, 60, 3, 7, "planks");
            Rough.Body cow = wall ? null : body(c, 71, 60.5, 1, 5.5, 100);
            double[] s = new double[2];
            anna.HeavyRailMod m = new anna.HeavyRailMod(c, game(anna.HeavyRailMod.HeavyRailGame.class, Map.of("rail", a -> p((Double) a[1], 1.5, 5.5), "move", a -> { s[0] = ((Place) a[1]).x(); s[1] = (Double) a[3]; return null; },
                "touching", a -> wall ? s[0] + 5.5 >= 60 && c.block[c.at(60, 1, 5)] != null ? new anna.HeavyRailMod.HeavyRailGame.Obstacle(p(60.5, 1.5, 5.5), Double.POSITIVE_INFINITY, new double[3]) : null
                    : Math.abs(s[0] + 5.5 - cow.x) < 1 ? new anna.HeavyRailMod.HeavyRailGame.Obstacle(p(cow.x, cow.y + .1, cow.z), 100, new double[]{cow.vx, cow.vy, cow.vz}) : null)));
            m.form(id(72), id(73), 10, List.of(new anna.HeavyRailMod.Wagon(id(74), 10, 80000, null, 0, true)), id(75));
            m.drive(id(72), 1);
            double top = 0;
            for (int i = 0; i < 20 * 40 && s[0] < 90; i++) { m.tick(); c.step(); if (s[0] + 5.5 < 60) top = s[1]; }
            if (wall) ask("the planks on the line break and the train goes on", c.block[c.at(60, 1, 5)] == null && s[0] >= 60, f("at %.0f m/s into it, now at x = %.0f with %.0f m/s", top, s[0], s[1]));
            else ask("the cow is thrown more than 3 m", cow.x > 63.5, f("%.0f m, at %.0f m/s", cow.x - 60.5, top));
        }
    }

    static void warehouse() {
        head("Warehouse Twelve, Dmitri: two tonnes of bags in a shed beside a fire; and 30 t in a hall of stone (his 150 t do not fit in this grid)");
        for (int n : new int[]{2, 30}) {
            Rough c = land(48, 20, 48, "rock");
            hollow(c, 18, 0, 18, 28, 7, 28, n == 2 ? "planks" : "stone"); c.box(18, 0, 18, 28, 0, 28, "rock");
            List<Place> bags = new ArrayList<>();
            for (int k = 0; k < n; k++) { int x = 20 + k % 5, y = 1 + k / 15, z = 20 + k / 5 % 3; c.box(x, y, z, x, y, z, "bags"); bags.add(p(x + .5, y + .5, z + .5)); }
            int[] flash = {-1}, t = {0};
            dmitri.WarehouseTwelveMod m = new dmitri.WarehouseTwelveMod(c, game(dmitri.WarehouseTwelveMod.WarehouseTwelveGame.class, Map.of("stocks", a -> List.of(id(81)), "bags", a -> bags, "enclosure", a -> 1., "flash", a -> { flash[0] = t[0]; bags.clear(); return null; })));
            m.fire(p(22.5, 4.5, 22.5), id(82));
            double brown = -1;
            for (; t[0] < 20 * 600 && flash[0] < 0; t[0]++) { m.tick(); c.step(); if (brown < 0 && c.read(p(23.5, 5.5, 23.5)).get("kg/nitrogen_dioxide") > 1e-4) brown = t[0] / 20.; }
            run(c, 2, m::tick);
            int walls = count(c, n == 2 ? "planks" : "stone", 18, 1, 18, 28, 7, 28);
            ask(n == 2 ? "two tonnes: no blast in 10 minutes" : "30 t: brown smoke at least 180 s before the blast, the hall is gone", n == 2 ? flash[0] < 0 : flash[0] > 0 && flash[0] / 20. - brown >= 180 && walls < 100, f("blast after %.0f s, brown smoke from %.0f s, hall blocks left %d, hottest bag %.0f K", flash[0] / 20., brown, walls, bags.isEmpty() ? Double.NaN : bags.stream().mapToDouble(b -> c.read(b).get("warmth")).max().orElse(0)));
        }
    }

    static void pairs() {
        head("Two strangers in one world. Anna's tornado over a shed in which Dmitri's pocket of gas lies, then Anna's burner lit in it; the same without the tornado");
        int[] left = new int[2]; double[] gas = new double[2];
        for (int k = 0; k < 2; k++) {
            Rough c = storm(false);
            hollow(c, 32, 5, 32, 38, 10, 38, "planks"); c.box(32, 6, 32, 38, 9, 38, "stone"); c.box(33, 6, 33, 37, 9, 37, null); c.box(32, 10, 32, 38, 10, 38, "leaves");
            dmitri.FiredampMod g = new dmitri.FiredampMod(c, game(dmitri.FiredampMod.FiredampGame.class, Map.of()));
            c.box(32, 7, 35, 32, 7, 35, null);
            for (int q = 0; q < 10; q++) { g.pocket(p(35.5, 8, 35.5), 100, .01); run(c, .3); }
// the hole in the wall stays: his pocket put at once, 7 kg, lifts this roof by itself (2.3 kPa), and so does shutting the hole with a block (1 kPa, scene "filled")
            List<Rough.Body> eye = new ArrayList<>();
            anna.TwisterMod m = eyes(c, eye, 35.5);
            for (int i = 0; i < 20 * 104; i++) { if (k == 1) m.tick(); g.tick(); if (i > 20 * 88) c.step(); }
            gas[k] = c.read(p(35.5, 8.5, 35.5)).get("kg/methane");
            int[] gone = {0}; c.hear("broken", n -> gone[0]++);
            anna.FiredampMod lamp = new anna.FiredampMod(c, game(anna.FiredampMod.FiredampGame.class, Map.of()));
            lamp.tick(); // her first tick ends every deed of her mod, one just given too: a slip of hers
            lamp.strikeLight(p(35.5, 8.5, 35.5), id(91));
            run(c, 4, lamp::tick, g::tick);
            left[k] = gone[0];
        }
        ask("shut, the gas waits and bursts the shed; the storm has taken the roof and the gas with it, the same flame does nothing", gas[0] > .03 && left[0] > 10 && gas[1] < .01 && left[1] == 0, f("gas %.3f and %.3f kg/m3, blocks broken by the flame %d and %d", gas[0], gas[1], left[0], left[1]));

        head("Boris makes a cow light, Anna's tornado passes 24 m off; the same cow unspelled");
        double[] up = new double[2], far = new double[2];
        for (int k = 0; k < 2; k++) {
            Rough c = storm(false);
            Rough.Body cow = body(c, 92, 36.5, 6, 57.5, 400);
            boris.SpellweatherMod b = new boris.SpellweatherMod(c, game(boris.SpellweatherMod.SpellweatherGame.class, Map.of("target", a -> Place.of(W, cow.id, 0, 0, 0), "look", a -> new double[]{1, 0, 0}, "eye", a -> p(5, 7, 5))));
            List<Rough.Body> eye = new ArrayList<>();
            anna.TwisterMod m = eyes(c, eye, 35.5);
            for (int i = 0; i < 20 * 104; i++) { m.tick(); if (i == 20 * 89 && k == 1) b.cast(id(93), boris.SpellweatherMod.Spell.LIGHTNESS); b.tick(); if (i > 20 * 88) { c.step(); up[k] = Math.max(up[k], cow.y - 6); far[k] = Math.max(far[k], Math.hypot(cow.x - 36.5, cow.z - 57.5)); } }
        }
        ask("only the light one is carried off", far[1] > 3 * Math.max(1, far[0]), f("went %.1f and %.1f m, up %.1f and %.1f", far[0], far[1], up[0], up[1]));

        head("Boris' cold on a wall of iron across Anna's line, and her engine of 20 t; the same wall warm");
        StringBuilder row = new StringBuilder(); int more = 0, less = 0;
        for (double from : new double[]{34, 33, 31, 28, 24, 18}) {
            boolean[] through = new boolean[2]; double[] top = new double[1];
            for (int k = 0; k < 2; k++) {
                Rough c = land(80, 8, 11, "rock");
                c.box(40, 1, 3, 40, 3, 7, "iron");
                int[] gone = broken(c, "iron");
                boris.SpellweatherMod b = new boris.SpellweatherMod(c, game(boris.SpellweatherMod.SpellweatherGame.class, Map.of("target", a -> p(40.5, 1.5, 5.5), "look", a -> new double[]{0, 0, 1}, "eye", a -> p(30, 1.5, 5.5))));
                double[] s = new double[2];
                anna.HeavyRailMod m = new anna.HeavyRailMod(c, game(anna.HeavyRailMod.HeavyRailGame.class, Map.of("rail", a -> p((Double) a[1], 1.5, 5.5), "move", a -> { s[0] = ((Place) a[1]).x(); s[1] = (Double) a[3]; if (s[0] + 5.5 < 40) top[0] = s[1]; return null; },
                    "touching", a -> s[0] + 5.5 >= 40 && gone[0] == 0 ? new anna.HeavyRailMod.HeavyRailGame.Obstacle(p(40.5, 1.5, 5.5), Double.POSITIVE_INFINITY, new double[3]) : null)));
                m.form(id(94), id(95), from, List.of(new anna.HeavyRailMod.Wagon(id(96), 10, 20000, null, 0, true)), id(97));
                b.tick(); // his path of cold begins one block further on when cast in every fourth tick: a slip of his
                if (k == 1) b.cast(id(98), boris.SpellweatherMod.Spell.COLD);
                run(c, 3, b::tick);
                m.drive(id(94), .2);
                run(c, 12, b::tick, m::tick);
                through[k] = gone[0] > 0;
            }
            row.append(f(" %.1f m/s %s and %s;", top[0], through[0] ? "broken" : "whole", through[1] ? "broken" : "whole"));
            if (through[1] && !through[0]) more++; if (through[0] && !through[1]) less++;
        }
        ask("at some speed only the cold wall gives way, at none only the warm one", more > 0 && less == 0, "warm and cold:" + row);
    }

    public static void main(String[] a) {
        Facts.add();
        Map<String, Runnable> all = new LinkedHashMap<>();
        all.put("firedamp", Runs::firedamp); all.put("gasway", Runs::gasway); all.put("guns", Runs::guns); all.put("magic", Runs::magic); all.put("quench", Runs::quench); all.put("stars", Runs::stars); all.put("boulder", Runs::boulder); all.put("ages", Runs::ages); all.put("clock", Runs::clock); all.put("weather", Runs::weather);
        all.put("fences", Runs::fences); all.put("filled", Runs::filled); all.put("spared", Runs::spared); all.put("rail", Runs::rail); all.put("warehouse", Runs::warehouse); all.put("tornado", Runs::tornado); all.put("pairs", Runs::pairs);
        for (var e : all.entrySet()) if (a.length == 0 || List.of(a).contains(e.getKey())) try { e.getValue().run(); } catch (RuntimeException x) { ask(e.getKey() + " ran", false, x.toString()); x.printStackTrace(System.out); }
        System.out.println(good + " as asked, " + bad + " not");
    }
}
