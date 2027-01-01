"""Makes Rough.java out of the lead's rough Core.java: what the language says and that core does not do yet, and nothing for a scene. Fails loudly if Core.java has changed under it.

1. a place in a frame: a creature's or a flying thing's, looked up every tick; a frame that is gone ends the deed.
2. matter that is put with a push flies as one thing, meets what is in its way with its energy, and what it loses becomes heat there at once (foundation, section 6: "a blow becomes heat and a front by itself").
3. wind presses on what stands in it (the law Press), and a rule on density or weight holds for creatures too.
4. readings "lies/<substance>", of a frame as of a place; "speed", "peak" and "load" are not there, and answer NaN.
"""
import sys
t = open(sys.argv[1]).read()
def sub(a, b, n=1):
    global t
    if t.count(a) != n: sys.exit(f"Core.java has changed: {t.count(a)} of {n}: {a[:90]}")
    t = t.replace(a, b)
t = t.replace("Core(", "Rough(").replace("final class Core ", "final class Rough ").replace("final Core core", "final Rough core").replace("Running(Core c", "Running(Rough c")
# 1
sub("final UUID id; Object what; boolean ended;", "final UUID id; Object what, said; boolean ended;")
sub("core = c; what = w;", "core = c; what = said = w;")
sub("core.rule(this, (R) what, false); what = o;", "core.rule(this, (R) what, false); what = said = o; core.find(this);")
sub("for (Running r : fresh) { running.add(r);", "for (Running r : running) find(r);\n        for (Running r : fresh) find(r);\n        for (Running r : fresh) { if (r.ended) continue; running.add(r);")
sub("    interface Each {", """    /** Where its frame is now. */
    void find(Running r) {
        Place p = r.said instanceof G g ? g.at() : ((R) r.said).at();
        if (p.frame() == null) return;
        double[] o = origin(p.frame());
        if (o == null) { r.ended = true; return; }
        Place q = Place.of(world, null, p.x() + o[0], p.y() + o[1], p.z() + o[2]);
        r.what = r.said instanceof G g ? new G(q, g.radius(), g.by(), g.put(), g.heat(), g.light(), g.push(), g.over()) : new R(q, ((R) r.said).radius(), ((R) r.said).by(), ((R) r.said).times(), ((R) r.said).plus(), ((R) r.said).stick(), ((R) r.said).over());
    }
    /** Bodies without a body: what a mod hangs its places on and moves itself. */
    final List<Body> eyes = new ArrayList<>();
    double[] origin(UUID f) {
        for (Body b : eyes) if (b.id.equals(f)) return new double[]{b.x, b.y, b.z};
        for (Body b : bodies) if (b.id.equals(f)) return new double[]{b.x, b.y, b.z};
        for (Piece p : pieces) if (p.id.equals(f)) return new double[]{p.x, p.y, p.z};
        for (Shot s : shots) if (s.id.equals(f)) return new double[]{s.x, s.y, s.z};
        return null;
    }
    /** Matter put with a push: one thing in flight. */
    static final class Shot { UUID id; String of; double kg, x, y, z, vx, vy, vz; Cause by; Set<UUID> met = new HashSet<>(); }
    final List<Shot> shots = new ArrayList<>();
    private final Map<Integer, Map<String, Double>> lain = new HashMap<>();
    private void flights() {
        for (Shot s : new ArrayList<>(shots)) {
            Fact f = FACTS.get(s.of);
            double size = Math.cbrt(s.kg / f.density), area = size * size;
            double[] w = place("weight", s.x, s.y, s.z), v = wind(s.x, s.y, s.z);
            double rx = v[0] - s.vx, ry = v[1] - s.vy, rz = v[2] - s.vz, r = Math.sqrt(rx * rx + ry * ry + rz * rz), c = Math.min(.9 / DT, .5 * .3 * Flow.RHO0 * area * r / s.kg);
            s.vx += (w[0] + c * rx) * DT; s.vy += (w[1] + c * ry) * DT; s.vz += (w[2] + c * rz) * DT;
            int n = (int) Math.ceil(Math.sqrt(s.vx * s.vx + s.vy * s.vy + s.vz * s.vz) * DT / .25) + 1;
            for (int k = 0; k < n; k++) {
                s.x += s.vx * DT / n; s.y += s.vy * DT / n; s.z += s.vz * DT / n;
                for (Body b : bodies) if (b != null && !s.met.contains(b.id) && s.by.may(b.id.toString()) && Math.hypot(b.x - s.x, b.z - s.z) < .35 && Math.abs(b.y + .5 - s.y) < .9) {
                    s.met.add(b.id);
                    double p = s.kg * Math.sqrt(s.vx * s.vx + s.vy * s.vy + s.vz * s.vz);
                    shove(b, s.kg * s.vx * .5, s.kg * s.vy * .5, s.kg * s.vz * .5, s.by); s.vx *= .5; s.vy *= .5; s.vz *= .5;
                    tell("struck", place(b), s.by, Map.of("push", p * .5), Map.of("body", b.id.toString()));
                }
                int bx = (int) Math.floor(s.x), by = (int) Math.floor(s.y), bz = (int) Math.floor(s.z), i = at(bx, by, bz);
                if (i < 0) { if (by < -5 || Math.abs(s.x) > 2000 || Math.abs(s.z) > 2000 || by > 5000) { outKg += s.kg; shots.remove(s); break; } continue; }
                if (block[i] == null) continue;
                double e = .5 * s.kg * (s.vx * s.vx + s.vy * s.vy + s.vz * s.vz), need = of(i, "bears") * .2;
                if (e > need && by > 0 && s.by.may("blocks") && !kept("broken", i, s.by)) {
                    lose(i, "struck", e, need, s.by, new double[]{0, 0, s.vx, s.vy, s.vz, s.kg * Math.sqrt(2 * e / s.kg) * .1});
                    spentJ += need; double k2 = Math.sqrt((e - need) / e); s.vx *= k2; s.vy *= k2; s.vz *= k2;
                    if (e < 1e7) continue;
                }
                // it is stopped: what it had is heat there, at once; itself it lies there
                shots.remove(s);
                int up = i; while (at(bx, y(up) + 1, bz) >= 0 && block[at(bx, y(up) + 1, bz)] != null) up = at(bx, y(up) + 1, bz);
                lies[i] += s.kg; inKg += s.kg; lain.computeIfAbsent(i, q -> new TreeMap<>()).merge(s.of, s.kg, Double::sum);
                if (e > 1) give(Gift.at(Place.of(world, null, s.x, s.y, s.z), Math.max(.5, size), s.by).heat(e), 0);
                tell("struck", spot(i), s.by, Map.of("push", Math.sqrt(2 * e * s.kg)), Map.of("was", block[i] == null ? "" : block[i]));
                break;
            }
        }
    }
    /** What wind a rule makes presses on a face that is open to it. */
    private void gusts() {
        for (Running r : new ArrayList<>(running)) if (r.what instanceof R u && u.plus().containsKey("wind")) ball(u.at(), u.radius(), (i, d) -> {
            if (block[i] == null || y(i) == 0) return;
            double[] v = place("wind", x(i) + .5, y(i) + .5, z(i) + .5);
            double most = 0;
            for (int[] s : SIDE) { int j = at(x(i) + s[0], y(i) + s[1], z(i) + s[2]); if (j >= 0 && block[j] != null) continue; double a = s[0] * v[0] + s[1] * v[1] + s[2] * v[2]; most = Math.max(most, .5 * Flow.RHO0 * a * a); }
            if (most > of(i, "bears")) lose(i, "wind", most, of(i, "bears"), u.by(), new double[]{0, 0, v[0], v[1], v[2], most * DT * 4});
        });
    }
    double heavy(Body b) { double k = 1; for (Running r : running) if (r.what instanceof R u && u.times().containsKey("density") && u.by().may("creatures") && u.by().may(b.id.toString()) && in(u.at(), Math.max(.9, u.radius()), b.x, b.y, b.z)) k *= u.times().get("density"); return b.kg * k; }

    interface Each {""")
# a ball may be larger than the grid
sub("for (int x = (int) Math.floor(p.x() - r); x <= p.x() + r; x++) for (int y = (int) Math.floor(p.y() - r); y <= p.y() + r; y++) for (int z = (int) Math.floor(p.z() - r); z <= p.z() + r; z++) {\n            int i = at(x, y, z);\n            boolean mid", "for (int x = Math.max(0, (int) Math.floor(p.x() - r)); x <= Math.min(nx - 1, p.x() + r); x++) for (int y = Math.max(0, (int) Math.floor(p.y() - r)); y <= Math.min(ny - 1, p.y() + r); y++) for (int z = Math.max(0, (int) Math.floor(p.z() - r)); z <= Math.min(nz - 1, p.z() + r); z++) {\n            int i = at(x, y, z);\n            boolean mid")
# 2
sub("if (f.kind == 's' || f.kind == 'd' || f.kind == 'l') { if (kg > 0) {", "double[] to = g.push();\n            if ((f.kind == 's' || f.kind == 'd' || f.kind == 'l') && kg > 0 && (to[0] != 0 || to[1] != 0 || to[2] != 0)) { double whole = g.put().values().stream().mapToDouble(q -> Math.max(0, q)).sum() * share; Shot s = new Shot(); s.id = new UUID(g.by().id().getLeastSignificantBits(), tick << 20 | many++); s.of = p.getKey(); s.kg = kg; s.x = g.at().x(); s.y = g.at().y(); s.z = g.at().z(); s.vx = to[0] * share / whole; s.vy = to[1] * share / whole; s.vz = to[2] * share / whole; s.by = g.by(); shots.add(s); r.move(p.getKey(), kg); continue; }\n            if (f.kind == 's' || f.kind == 'd' || f.kind == 'l') { if (kg > 0) {")
sub("        fall();\n", "        gusts();\n        fall();\n        flights();\n")
sub("lies[i] += kg / top.size(); inKg", "lain.computeIfAbsent(i, k -> new TreeMap<>()).merge(of, kg / top.size(), Double::sum); lies[i] += kg / top.size(); inKg")
# 3
sub("private void shove(Body b, double x, double y, double z, Cause by) { b.vx += x / b.kg; b.vy += y / b.kg; b.vz += z / b.kg; }", "private void shove(Body b, double x, double y, double z, Cause by) { double k = heavy(b); b.vx += x / k; b.vy += y / k; b.vz += z / k; }")
sub("double f = .5 * Flow.RHO0 * 1.1 * b.area * l * DT;\n        if (l > 3) shove(b, f * v[0], f * v[1], f * v[2], last);", """double ux = v[0] - b.vx, uy = v[1] - b.vy, uz = v[2] - b.vz, u = Math.sqrt(ux * ux + uy * uy + uz * uz), f = Math.min(.9 * heavy(b), .5 * Flow.RHO0 * 1.1 * b.area * u * DT);
        if (l > 3) shove(b, f * ux, f * uy, f * uz, last);""")
# the rough core has one strength where the language has three: the weakest of them decides
sub("double of(int i, String q) {", "double of(int i, String q) { return q.equals(\"bears\") ? one(i, q) * Math.min(part(i, \"pull\"), Math.min(part(i, \"crush\"), part(i, \"shear\"))) : one(i, q); }\n    private double part(int i, String q) { double v = both(stuck.getOrDefault(i, Map.of()), q, block[i]); for (Running r : running) if (r.what instanceof R u && !u.stick() && u.times().containsKey(q) && in(u.at(), u.radius(), x(i) + .5, y(i) + .5, z(i) + .5)) v *= u.times().get(q); return v; }\n    private double one(int i, String q) {")
# who stands in the one block that a small ball names is in it
sub("for (Body b : bodies) if (in(g.at(), g.radius(), b.x, b.y, b.z) && g.by()", "for (Body b : bodies) if ((in(g.at(), g.radius(), b.x, b.y, b.z) || Math.floor(g.at().x()) == Math.floor(b.x) && Math.floor(g.at().z()) == Math.floor(b.z) && g.at().y() >= b.y - .1 && g.at().y() <= b.y + 1.8) && g.by()")
# 4
sub('if (w.equals("lies")) return lies[i];', 'if (w.equals("lies")) return lies[i];\n                if (w.startsWith("lies/")) return lies[i] <= 0 ? 0 : Math.min(lies[i], lain.getOrDefault(i, Map.of()).getOrDefault(w.substring(5), 0.));')
sub("public Reading read(Place p) {", """public Reading read(Place said) {
        double[] o = said.frame() == null ? new double[3] : origin(said.frame());
        if (o == null) return new Reading() { public boolean known() { return false; } public double get(String w) { return Double.NaN; } public double[] way(String w) { return new double[]{Double.NaN, Double.NaN, Double.NaN}; } public String text(String w) { return w.equals("why") ? "gone" : ""; } };
        Place p = Place.of(world, null, said.x() + o[0], said.y() + o[1], said.z() + o[2]);""")
sub("return !known ? null : w", "return !known ? new double[]{Double.NaN, Double.NaN, Double.NaN} : w")
open(sys.argv[2], "w").write(t)
