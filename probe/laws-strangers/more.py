"""The language with what the strangers had no word for, made from the language as it stands: lines are added, none is changed (the last line says so). more.py <v1 folder> <Rough.java> <out folder>"""
import sys, os
src, rough, out = sys.argv[1:4]
L = {f: open(f"{src}/{f}.java").read() for f in "Cause Deed Gift Guard Handle Laws News Place Reading Rule Values".split()}
old = dict(L)
def add(f, after, text):
    assert L[f].count(after) == 1, (f, after); L[f] = L[f].replace(after, after + "\n" + text)
add("Gift", "    Gift heat(double joules);", """    /** What is put is as warm as this, K, and what gives the heat is: unsaid, as the air there. However little it is, it lights what lights at that and lies in the ball: a flame, a spark, a hot bearing. */
    Gift warm(double kelvin);
    /** What its deed was said with; for a mod that finds it after a start. */
    Place place();""")
add("Gift", "    Gift push(double x, double y, double z);", """    /** As push, but round the y axis through the middle of the ball, along it, and out from it (below 0: in). */
    Gift round(double around, double up, double out);""")
add("Rule", "    Rule plus(String quantity, double x, double y, double z);", """    /** As plus, but round the y axis through the middle of the ball, along it, and out from it (below 0: in): a whirl, a pull to an axis. */
    Rule round(String quantity, double around, double up, double out);
    Place place();""")
add("Deed", "    Cause cause();", """    /** What it was last said with; null: it is a rule. To wake it after a start: change(gift()). */
    Gift gift();
    /** null: it is a gift. */
    Rule rule();""")
add("Laws", "    Deed hold(Rule rule);", """    /** So many seconds from now, as {@link #give}. */
    Deed hold(Rule rule, double in);
    /** Whether a word is known here: a substance, a quantity, a news. */
    boolean knows(String word);""")
def sub(f, a, b, n=1):
    assert L[f].count(a) == n, (f, a, L[f].count(a)); L[f] = L[f].replace(a, b)
# what they are made of: two fields more, the old constructors kept
sub("Values", "double[] push, double over) implements Gift {", "double[] push, double over, double kelvin, double[] turn) implements Gift {\n        public G(Place at, double radius, Cause by, Map<String, Double> put, double heat, double light, double[] push, double over) { this(at, radius, by, put, heat, light, push, over, Double.NaN, new double[3]); }\n        public Gift warm(double k) { return new G(at, radius, by, put, heat, light, push, over, num(k), turn); }\n        public Gift round(double a, double u, double o) { return new G(at, radius, by, put, heat, light, push, over, kelvin, new double[]{turn[0] + num(a), turn[1] + num(u), turn[2] + num(o)}); }\n        public Place place() { return at; }")
import re
i = L["Values"].index("public Gift put("); j = L["Values"].index("public record R(")
L["Values"] = L["Values"][:i] + re.sub(r"(new G\(at, radius, by, .*?, )(over|s|Double\.POSITIVE_INFINITY)\); \}", r"\1\2, kelvin, turn); }", L["Values"][i:j]) + L["Values"][j:]
sub("Values", "boolean stick, double over) implements Rule {", "boolean stick, double over, Map<String, double[]> turn) implements Rule {\n        public R(Place at, double radius, Cause by, Map<String, Double> times, Map<String, double[]> plus, boolean stick, double over) { this(at, radius, by, times, plus, stick, over, Map.of()); }\n        public Rule round(String q, double a, double u, double o) { Map<String, double[]> m = new TreeMap<>(turn); m.merge(q, new double[]{num(a), num(u), num(o)}, (x, y) -> new double[]{x[0] + y[0], x[1] + y[1], x[2] + y[2]}); return new R(at, radius, by, times, plus, stick, over, m); }\n        public Place place() { return at; }")
i = L["Values"].index("public Rule times("); j = L["Values"].index("    static double num(")
L["Values"] = L["Values"][:i] + re.sub(r"(return new R\(at, radius, by, .*?, )(over|s)\); \}", r"\1\2, turn); }", L["Values"][i:j]) + L["Values"][j:]
os.makedirs(out + "/ua/zentix/laws/v1", exist_ok=True)
for f, t in L.items(): open(f"{out}/ua/zentix/laws/v1/{f}.java", "w").write(t)
# the same rough core, acting on the new words
t = open(rough).read()
def core(a, b, n=1):
    global t
    assert t.count(a) == n, (a[:80], t.count(a)); t = t.replace(a, b)
core("public Cause cause() {", "public Gift gift() { return said instanceof G g ? g : null; } public Rule rule() { return said instanceof R r ? r : null; }\n        public Cause cause() {")
core("public Deed hold(Rule r) { return take(r, 0); }", "public Deed hold(Rule r) { return take(r, 0); }\n    public Deed hold(Rule r, double in) { return take(r, Math.round(in / DT)); }\n    public boolean knows(String w) { return FACTS.containsKey(w) || QUANTITIES.contains(w) || Set.of(\"broken\", \"laid\", \"turned\", \"struck\", \"done\").contains(w); }")
core("g.heat(), g.light(), g.push(), g.over())", "g.heat(), g.light(), g.push(), g.over(), g.kelvin(), g.turn())")
core("((R) r.said).stick(), ((R) r.said).over())", "((R) r.said).stick(), ((R) r.said).over(), ((R) r.said).turn())")
core("for (int k = 0; k < 3; k++) v[k] += u.plus().get(q)[k];", "for (int k = 0; k < 3; k++) v[k] += u.plus().get(q)[k];\n        for (Running r : running) if (r.what instanceof R u && !u.stick() && u.turn().containsKey(q) && in(u.at(), u.radius(), x, y, z)) { double[] t = u.turn().get(q); double a = x - u.at().x(), b = z - u.at().z(), l = Math.max(.5, Math.hypot(a, b)); v[0] += (t[2] * a - t[0] * b) / l; v[1] += t[1]; v[2] += (t[2] * b + t[0] * a) / l; }")
core('u.plus().containsKey("wind")) ball(', '(u.plus().containsKey("wind") || u.turn().containsKey("wind"))) ball(')
core("hot = Flow.T0 + j / (v * Flow.RHO0 * CP);", "hot = Double.isNaN(g.kelvin()) ? Flow.T0 + j / (v * Flow.RHO0 * CP) : g.kelvin();")
open(f"{out}/Rough.java", "w").write(t)
# the promise: what was there is there, line by line, in the same order
for f in old:
    if f == "Values": continue
    it = iter(L[f].split("\n")); assert all(any(l == m for m in it) for l in old[f].split("\n")), f
print("lines of the language changed: 0, methods added:", sum(len(re.findall(r"(?m)^    [A-Za-z]+ [a-z]+\(", L[f])) - len(re.findall(r"(?m)^    [A-Za-z]+ [a-z]+\(", old[f])) for f in old if f != "Values"))
