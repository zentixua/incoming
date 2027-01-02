package ua.zentix.matter;

import net.minecraft.world.phys.Vec3;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.system.MemoryUtil;
import ua.zentix.blast.client.LandBlast;
import ua.zentix.blast.client.Shot;
import ua.zentix.blast.client.Soil;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.MatterSource;
import ua.zentix.scene.Scene;

import java.io.File;
import java.util.Locale;
import java.util.Map;

/**
 * What of an explosion's smoke and dust gets out of a cave, a house or a tunnel, kg by the engine's own sums: with all shut nothing may, with an opening what goes through it.
 * {@code place=cave|house|tunnel|stairs|caves|tower} ({@code caves}: in a hollow hill, {@code hollow=} share of it, {@code seed=}; {@code tower}: {@code size=} wide, {@code floors=} of rooms of {@code room=} m, a door of {@code hole=} in each wall, a stair well through all of them, windows broken from floor {@code glass=} up), {@code rock=} blocks over or round it, {@code size=} of the room, {@code hole=} its opening (0: shut), {@code tnt=} blocks of it, {@code coarse=} how many times wider
 * the cells are than the setting's, as in crowded air, {@code eye=} m off, {@code shift=} where it stands among the bricks, {@code deep=} how far the ground stands off whole coarse cells, {@code end=}, {@code fire=} W of a fire {@code radius=} wide ({@code soot=} kg a J) in place of the blast, {@code gas=} m³/s a steady blow in place of it, {@code full=1} as few parts a step as in a store without a free brick, {@code crowd=} old clouds in the air before it; {@code limit=} share of all matter that may be outside, {@code keeps=} of its soot that must be inside; {@code opens=s:blocks} a hole in its roof and {@code blown=s:m} the blast's own round it at that second, {@code last=} steps later each coarser level hears of it, every other brick of one as much later again; {@code tell=1} the account, the air and the hottest cell of every step, {@code balance=n} what each pass and the n worst bricks made; {@code slabs=n} rubble on its floor, up to n blocks high with a slab on top, but round the charge; {@code calm=s:m/s} the fastest its air may be from that second on; {@code most=} m/s and {@code miss=} share of the soot that no reading knows of: fails past them, and always where a cell holds no number.
 */
final class LabWalls {
    private LabWalls() {}

    private static final Map<Dust, Scene.Lies> GROUNDS = Map.of(Dust.EARTH, Scene.Lies.LOOSE, Dust.GREY, Scene.Lies.SETTLED);

    private static final boolean WHERE = Boolean.getBoolean("walls.where");

    private static int i(Map<String, String> s, String k, int or) { return Math.round(LabScenes.f(s, k, or)); }

    static void run(File out, Map<String, String> set) throws Exception {
        String place = set.getOrDefault("place", "cave"); int rock = i(set, "rock", 4), size = i(set, "size", 5), hole = i(set, "hole", 0), tnt = i(set, "tnt", 1), high = Math.min(size, 12), g = i(set, "deep", 0);
        float coarse = LabScenes.f(set, "coarse", 1), eye = LabScenes.f(set, "eye", 30), end = LabScenes.f(set, "end", 6), limit = LabScenes.f(set, "limit", -1);
        int half = 96; LabWorld w = new LabWorld(-half, -half, 2 * half, 2 * half, -64, 32); w.ground = Dust.EARTH; w.walls = Dust.GREY; w.box(-half, -64, -half, half, 32, half, 0); w.box(-half, -64, -half, half, g, half, 1);
        // the room's low corner and floor; its opening
        int shift = i(set, "shift", 0), x0 = shift - size / 2, z0 = shift - size / 2, floor, hx = x0 + (size - hole) / 2, hz = z0 + (size - hole) / 2;
        if (place.equals("tower")) floor = g; else if (place.equals("house")) { floor = g; w.box(x0 - rock, g, z0 - rock, x0 + size + rock, g + high + rock, z0 + size + rock, 2); if (hole > 0) w.box(x0 + size, g + 1, hz, x0 + size + rock, g + 1 + hole, hz + hole, 0); }
        else {
            floor = g - rock - high;
            if (hole > 0 && place.equals("cave")) w.box(hx, g - rock, hz, hx + hole, g, hz + hole, 0);
            // a level passage, then a shaft to the sky
            if (hole > 0 && place.equals("tunnel")) { w.box(x0 + size, floor, hz, x0 + size + 24, floor + hole, hz + hole, 0); w.box(x0 + size + 24 - hole, floor, hz, x0 + size + 24, g, hz + hole, 0); }
            if (hole > 0 && place.equals("stairs")) for (int s = 0; floor + s < g; s++) w.box(x0 + size + s, floor + s, hz, x0 + size + s + 1, floor + s + hole + 1, hz + hole, 0);
        }
        if (place.equals("caves")) { double many = LabScenes.f(set, "hollow", .35f); long seed = i(set, "seed", 1); for (int y = -62; y < g - 6; y++) for (int z = -half; z < half; z++) for (int x = -half; x < half; x++) {
            double v = 0; for (int o = 0; o < 6; o++) { double a = 2.4 * o + seed, f = .09 + .035 * o; v += Math.sin(f * (x * Math.cos(a) + z * Math.sin(a)) + 1.3 * o + seed) * Math.cos(1.7 * f * y + 2.1 * o + .05 * x * Math.sin(a)); }
            if (v / 3 > 1 - 2 * many) w.box(x, y, z, x + 1, y + 1, z + 1, 0); } }
        int storey = 5, floors = i(set, "floors", 6), on = floor + storey * (floors / 2);
        if (place.equals("tower")) tower(w, x0, g, z0, size, floors, storey, i(set, "room", 7), hole, i(set, "glass", 0));
        else w.box(x0, floor, z0, x0 + size, floor + high, z0 + size, 0);
        if (i(set, "slabs", 0) > 0) { java.util.Random lies = new java.util.Random(7); for (int z = z0; z < z0 + size; z++) for (int x = x0; x < x0 + size; x++) { int up = lies.nextInt(i(set, "slabs", 0) + 1); if ((x - x0 - size / 2) * (x - x0 - size / 2) + (z - z0 - size / 2) * (z - z0 - size / 2) < 2) continue; w.box(x, floor, z, x + 1, floor + up, z + 1, 2); w.box(x, floor + up, z, x + 1, floor + up + 1, z + 1, LabWorld.SLAB); } }
        if (hole > 0 && place.equals("cave")) w.box(hx, g - rock, hz, hx + hole, g, hz + hole, 0);
        MatterLab lab = new MatterLab(w, i(set, "slots", MatterSettings.MEDIUM.bricks()), out); MatterEngine e = lab.engine; e.full = i(set, "full", 0) > 0; LabPlay play = new LabPlay(lab, new Vec3(shift, g + 3, shift - eye)); play.air.windX = 2; play.air.windZ = 1; MatterSettings m = play.air.settings;
        play.air.settings = new MatterSettings(m.bricks(), coarse > 1 ? 1 : m.few(), m.angle() * coarse, m.budget());
        double kg = Math.min(19.2 * tnt, 1e6), h = .5, dug = .325 * Math.cbrt(kg); Vec3 at = new Vec3(x0 + size / 2. + .1, (place.equals("tower") ? on + 1 : floor) + h, z0 + size / 2. + .1);
        MatterSource whole = LandBlast.of(Shot.bare(kg, Shot.TNT), new LandBlast.Place(new Soil(Dust.GREY, 2300, Soil.CRUSHED, 1, 0, 2650, false), h, dug, Math.PI / 2 * dug * dug * dug, Double.POSITIVE_INFINITY, false, GROUNDS), 5);
        MatterSource source = i(set, "wave", 1) == 0 ? new MatterSource(whole.emitters(), null) : whole;
        // old thin smoke and dust all over the land first, as after a long game: crowd= clouds, given in the first second; the burst comes with their cells
        int crowd = i(set, "crowd", 0); double first = crowd > 0 ? 3 : 0; java.util.Random random = new java.util.Random(4);
        for (int c = 0; c < crowd; c++) {
            double r = 80 + 2400 * Math.sqrt(random.nextDouble()), turn = random.nextDouble() * 2 * Math.PI, born = c % 20 * .05; Vec3 there = new Vec3(r * Math.cos(turn), g + 30 + 60 * random.nextDouble(), r * Math.sin(turn));
            MatterSource old = MatterSource.of(java.util.List.of(ua.zentix.matter.source.Emitter.of(new ua.zentix.matter.source.Amounts(3000, 6000, 0, 0, 0, 0, 0, 0, 0, 0, 0), 0, .05, 1, new ua.zentix.matter.source.Emitter.Course() {
                @Override public double share(double f) { return f; }
                @Override public ua.zentix.matter.source.Shape shape(double f) { return ua.zentix.matter.source.Shape.ball(0, 0, 0, 25); }
            }, Dust.EARTH, .5, c)));
            play.at(born, () -> play.matter.add(old, there, g, born, 7).steady());
        }
        // fire=watts: the house burns instead, a breath of smoke a second from its floor
        double gas = LabScenes.f(set, "gas", 0), watts = LabScenes.f(set, "fire", 0), wide = LabScenes.f(set, "radius", 1.5f), sooty = LabScenes.f(set, "soot", 2e-6f);
        if (watts > 0) for (int c = 0; c < end; c++) { double born = first + c; play.at(born, () -> play.matter.add(ua.zentix.incoming.client.matter.source.Fires.burning(watts, sooty, wide, 1, 7), at, floor, born, 7).piece()); }
        else if (gas > 0) play.at(first, () -> play.matter.add(MatterSource.of(java.util.List.of(ua.zentix.matter.source.Emitter.of(ua.zentix.matter.source.Amounts.gas(gas * end).plus(ua.zentix.matter.source.Amounts.matter(10 * end, 0, 0, 0)), 0, end, 2, new ua.zentix.matter.source.Emitter.Course() {
            @Override public double share(double f) { return f; }
            @Override public ua.zentix.matter.source.Shape shape(double f) { return ua.zentix.matter.source.Shape.ball(0, 1.5, 0, 3); }
        }, Dust.GREY, 0, 5))), at, floor, first, 5).steady());
        else play.at(first, () -> play.matter.add(source, at, floor, first, 5).sudden()); int walls = w.walls(at.x, at.y, at.z);
        // later the cells grow (grow=s:times), the player walks off (away=s:m) or an opening comes (opens=s:blocks); the blocks of a brick are known so many steps after it is made (late=)
        if (set.containsKey("grow")) for (String one : set.get("grow").split("/")) { String[] p = one.split(":"); play.at(Double.parseDouble(p[0]), () -> play.air.settings = new MatterSettings(m.bricks(), 1, m.angle() * Float.parseFloat(p[1]), m.budget())); }
        if (set.containsKey("away")) { String[] p = set.get("away").split(":"); play.at(Double.parseDouble(p[0]), () -> play.eye = new Vec3(shift, g + 3, shift - Double.parseDouble(p[1]))); }
        if (set.containsKey("back")) play.at(Double.parseDouble(set.get("back")), () -> play.eye = new Vec3(shift, g + 3, shift - eye));
        if (set.containsKey("opens")) { String[] p = set.get("opens").split(":"); int n = Integer.parseInt(p[1]); play.at(Double.parseDouble(p[0]), () -> { w.box(x0 + (size - n) / 2, floor + high, z0 + (size - n) / 2, x0 + (size + n) / 2, floor + high + rock, z0 + (size + n) / 2, 0); w.changed(2); lab.upload(); }); }
        // blown=s:radius: the blast's own hole, round the charge, all at once
        if (set.containsKey("blown")) { String[] p = set.get("blown").split(":"); int n = Integer.parseInt(p[1]); play.at(Double.parseDouble(p[0]), () -> {
            for (int a = -n; a <= n; a++) for (int c = -n; c <= n; c++) { int up = (int) Math.sqrt(Math.max(n * n - a * a - c * c, -1)); if (a * a + c * c <= n * n) w.box((int) at.x + a, Math.max((int) at.y - up, -60), (int) at.z + c, (int) at.x + a + 1, Math.min((int) at.y + up + 1, 32), (int) at.z + c + 1, 0); }
            w.changed(2); lab.upload(); }); }
        boolean tell = i(set, "tell", 0) > 0; Balance balance = set.containsKey("balance") ? new Balance(e) : null;
        w.late = i(set, "late", 0); int after = i(set, "last", 0); if (after > 0) w.hears = b -> after * (b.get(0) + (b.get(1) + b.get(2) + b.get(3) & 1));
        play.begin(0, 0, 0); double worst = 0, all = 0, soot = 0; float next = 0; long broken = 0; double fast = 0, later = 0; String[] calm = set.getOrDefault("calm", "1e9:1e9").split(":"); String[] shots = set.getOrDefault("shots", "").isEmpty() ? new String[0] : set.get("shots").split(","); int shot = 0;
        System.out.printf(Locale.ROOT, "walls %s rock=%d size=%d hole=%d tnt=%d coarse=%.0f eye=%.0f deep=%d: %d of %d ways end at a wall%n", place, rock, size, hole, tnt, coarse, eye, g, walls, MatterBlocks.WAYS);
        int sky = place.equals("house") || place.equals("tower") ? Integer.MIN_VALUE : g; int[] in = {x0 - rock, z0 - rock, x0 + size + rock, z0 + size + rock, g + high + rock};
        while (play.time() < first + end - 1e-3) {
            if (play.step() == 0) break; float t = (float) (play.time() - first); broken = Math.max(broken, e.broken); fast = Math.max(fast, e.topSpeed); if (t >= Float.parseFloat(calm[0])) later = Math.max(later, e.topSpeed);
            if (balance != null) balance.print(String.format(Locale.ROOT, "  t=%.2f", t), i(set, "balance", 3));
            if (e.fault != null) { System.out.println(e.fault + "; " + e.where(0, 0, true)); e.fault = null; }
            if (i(set, "tell", 0) > 1) System.out.println("  " + e.where(0, 0, true));
            if (tell) System.out.printf(Locale.ROOT, "  tell t=%.3f born %.0f missing %.0f (%.2f %%) dust %.2f %%, air %.0f m/s, divergence %.1f, parts %d, tight %.2f, bricks %s%n", t, e.given, e.missing(0) * e.given, 100 * e.missing(0), 100 * e.missing(1), e.topSpeed, e.worstDivergence, e.inParts, e.tight(), java.util.Arrays.toString(e.bricksByLevel()));
            if (tell) System.out.println("  " + hottest(e, g));
            boolean log = WHERE || t >= next - 1e-3; if (log) {
                next = t < 0 ? 0 : t + (t < 1 ? .1f : .5f); double[] s = held(e, w, sky, in); soot = s[3]; all = Math.max(all, s[0] + s[1] + s[3] + s[4]); worst = Math.max(worst, s[0] + s[1]);
                System.out.printf(Locale.ROOT, "  t=%.2f outside soot %.3g dust %.3g, in the rock %.3g, inside soot %.3g dust %.3g; given soot %.4g dust %.4g raised %.4g; outside cells to level %.0f, inside %.0f; bricks %s tight %.2f%n", t, s[0], s[1], s[2], s[3], s[4], e.given, e.dust, e.raised, s[5], s[6], java.util.Arrays.toString(e.bricksByLevel()), e.tight());
            }
            if (shot < shots.length && t >= Float.parseFloat(shots[shot]) - 1e-3) { shot++; play.lit(1); float mid = floor + high / 2f; lab.shoot(shift + 18, g + 12, shift - 26, shift, g + 3, shift, 60); lab.shoot(x0 + .7f, floor + 1.7f, z0 + .7f, x0 + size / 2f, mid, z0 + size / 2f, 90); }
        }
        double[] last = held(e, w, sky, in); worst = Math.max(worst, last[0] + last[1]); soot = last[3];
        if (shots.length > 0) lab.save(String.format("walls-%s-%d-%d-%d-%d-%.0f", place, rock, size, hole, tnt, coarse), 2);
        System.out.printf(Locale.ROOT, "RESULT %s rock=%d size=%d hole=%d tnt=%d coarse=%.0f eye=%.0f deep=%d outside at most %.4g of %.4g (%.2f %%); inside %.1f %% of its soot; bricks %d%n", place, rock, size, hole, tnt, coarse, eye, g, worst, all, 100 * worst / Math.max(all, 1e-9), 100 * soot / Math.max(e.given - 3000. * crowd, 1e-9), e.bricksInUse());
        if (tell) System.out.println("at the end " + e.where(0, 0, true));
        System.out.printf(Locale.ROOT, "the fastest air %.0f m/s, at most %d cells without a number, %.2f %% of the soot is not in the account%n", fast, broken, 100 * e.missing(0));
        if (later > Float.parseFloat(calm[1])) { System.out.printf(Locale.ROOT, "walls: FAILS, air that was calm by %s s is at %.0f m/s%n", calm[0], later); System.exit(1); }
        if (broken > 0 || fast > LabScenes.f(set, "most", Float.POSITIVE_INFINITY) || Math.abs(e.missing(0)) > LabScenes.f(set, "miss", Float.POSITIVE_INFINITY)) { System.out.println("walls: FAILS, the air runs away or matter is lost"); System.exit(1); }
        // what waits for bricks is inside too
        double kept = (soot + e.waiting(true)) / Math.max(e.given - 3000. * crowd, 1e-9), keeps = LabScenes.f(set, "keeps", -1); if (e.waiting(true) > 0) System.out.printf(Locale.ROOT, "waiting for bricks: soot %.4g%n", e.waiting(true));
        if (kept < keeps || keeps > 0 && kept > 1.05) { System.out.printf(Locale.ROOT, "walls: FAILS, %.3f of the soot is inside%n", kept); System.exit(1); }
        if (limit >= 0 && worst > limit * all) { System.out.println("walls: FAILS"); System.exit(1); }
    }

    /** The hottest cell that no finer one holds and all the heat of the air under and over the ground. */
    static String hottest(MatterEngine e, int ground) {
        int PAD = MatterEngine.PAD, sx = e.ax * PAD, sy = e.ay * PAD; java.nio.FloatBuffer all = MemoryUtil.memAllocFloat(sx * sy * e.az * PAD * 4); double most = 0, under = 0, over = 0; String at = "none"; int fiery = 0;
        GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, e.m); GL11C.glGetTexImage(GL12C.GL_TEXTURE_3D, 0, GL11C.GL_RGBA, GL11C.GL_FLOAT, all);
        for (Brick b : e.grid.at) {
            if (b == null) continue; float s = MatterGrid.ACROSS[b.level], t = MatterGrid.UP[b.level]; int up = b.level == 0 ? 1 : MatterGrid.ratioUp(b.level - 1);
            for (int z = 0; z < 16; z++) for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
                if (b.child[(x >> 3) + 2 * (y * up >> 4) + 4 * (z >> 3)] != null) continue;
                double q = all.get(4 * (b.slot % e.ax * PAD + 1 + x + sx * (b.slot / e.ax % e.ay * PAD + 1 + y + sy * (b.slot / (e.ax * e.ay) * PAD + 1 + z))) + 3), h = (b.y * 16 + y + .5) * t; if (h < ground) under += q * s * s * t; else over += q * s * s * t; if (q > 400) fiery++;
                if (q > most) { most = q; at = String.format(Locale.ROOT, "%.2f %.2f %.2f of %.1f m", (b.x * 16 + x + .5) * s, h, (b.z * 16 + z + .5) * s, s); }
            }
        }
        MemoryUtil.memFree(all); return String.format(Locale.ROOT, "hottest %.0f m/s2 at %s, %d cells over 400; heat under the ground %.4g, over it %.4g m4/s2", most, at, fiery, under, over);
    }

    /** Storeys of rooms with a door in each wall between them, a stair well of 3 m, and windows, shut up to floor {@code glass}. */
    private static void tower(LabWorld w, int x, int g, int z, int size, int floors, int storey, int room, int door, int glass) {
        w.box(x, g, z, x + size, g + floors * storey + 1, z + size, 2);
        for (int f = 0; f < floors; f++) {
            int y = g + f * storey + 1;
            for (int a = 1; a < size - 1; a += room + 1) for (int b = 1; b < size - 1; b += room + 1) {
                int a1 = Math.min(a + room, size - 1), b1 = Math.min(b + room, size - 1); w.box(x + a, y, z + b, x + a1, y + storey - 1, z + b1, 0);
                if (door > 0 && a1 < size - 2) w.box(x + a1, y, z + b + 1, x + a1 + 1, y + 2, z + b + 1 + door, 0);
                if (door > 0 && b1 < size - 2) w.box(x + a + 1, y, z + b1, x + a + 1 + door, y + 2, z + b1 + 1, 0);
                if (f < glass) continue;
                if (a == 1) w.box(x, y + 1, z + b + 2, x + 1, y + 3, z + b + 4, 0);
                if (a1 == size - 1) w.box(x + size - 1, y + 1, z + b + 2, x + size, y + 3, z + b + 4, 0);
            }
            if (f < floors - 1) w.box(x + 2, y + storey - 1, z + 2, x + 5, y + storey, z + 5, 0);
        }
    }

    /**
     * Matter by where the air of its cell is, m² of soot and fine dust: outside, no air there at all, inside; then the coarsest cells of the first and the last that hold any. A cell's air is that of its larger part.
     */
    private static double[] held(MatterEngine e, LabWorld w, int sky, int[] in) {
        int PAD = MatterEngine.PAD, sx = e.ax * PAD, sy = e.ay * PAD; java.nio.FloatBuffer all = MemoryUtil.memAllocFloat(sx * sy * e.az * PAD * 4); double[] r = new double[7]; r[5] = r[6] = -1;
        GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, e.m); GL11C.glGetTexImage(GL12C.GL_TEXTURE_3D, 0, GL11C.GL_RGBA, GL11C.GL_FLOAT, all);
        for (Brick b : e.grid.at) {
            if (b == null) continue;
            float s = MatterGrid.ACROSS[b.level], t = MatterGrid.UP[b.level]; double v = (double) s * s * t; int up = b.level == 0 ? 1 : MatterGrid.ratioUp(b.level - 1);
            for (int z = 0; z < 16; z++) for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
                if (b.child[(x >> 3) + 2 * (y * up >> 4) + 4 * (z >> 3)] != null) continue;
                int k = 4 * (b.slot % e.ax * PAD + 1 + x + sx * (b.slot / e.ax % e.ay * PAD + 1 + y + sy * (b.slot / (e.ax * e.ay) * PAD + 1 + z))); double soot = all.get(k) * v, dust = all.get(k + 1) * v; if (soot + dust <= 0) continue;
                int[] n = new int[2]; float ax = (b.x * 16 + x) * s, ay = (b.y * 16 + y) * t, az = (b.z * 16 + z) * s;
                for (int c = (int) Math.floor(ay); c < ay + t; c++) for (int d = (int) Math.floor(az); d < az + s; d++) for (int a = (int) Math.floor(ax); a < ax + s; a++)
                    if (!w.full(a, c, d)) n[c >= sky && !(sky == Integer.MIN_VALUE && a >= in[0] && d >= in[1] && a < in[2] && d < in[3] && c < in[4]) ? 0 : 1]++;
                if (n[0] + n[1] == 0) r[2] += soot + dust; else if (n[0] >= n[1]) { if (WHERE && soot + dust > 0) System.out.printf(Locale.ROOT, "    outside %.3g at %.2f %.2f %.2f, cells of %.1f m, air %d of the sky, %d inside%n", soot + dust, ax, ay, az, s, n[0], n[1]); r[0] += soot; r[1] += dust; if (soot + dust > 1e-3) r[5] = Math.max(r[5], b.level); } else { r[3] += soot; r[4] += dust; if (soot + dust > 1e-3) r[6] = Math.max(r[6], b.level); }
            }
        }
        MemoryUtil.memFree(all); return r;
    }
}
