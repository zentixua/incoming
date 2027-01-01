import sys
p=sys.argv[1]; s=open(p).read()
def r(a,b):
    global s
    assert s.count(a)==1,(s.count(a),a[:80]); s=s.replace(a,b)
# colour
r('SLATE = {.66f, .72f, .78f}','SLATE = {.52f, .52f, .53f}')
r('TURNS = 1.3, PALE = 2.8, CLEARS = 8;','TURNS = 1.3, PALE = 2.8, CLEARS = 1.5, CLEAR_AT = 4;')
r('MushroomModel.smooth(PALE, CLEARS, rolled))}','MushroomModel.smooth(CLEARS, CLEAR_AT, s.t() / CloudModel.stabilizationSeconds(kt)))}')
# flatter cap, its top where it was
r('return new Shape(Shape.Kind.BALL, x * across + east[i], high(i) * scale, z * across + south[i], 0, 0, 0, r * across, 0, high * scale);',
  'double less = FLATTER * MushroomModel.smooth(FLATTENS, FLAT_AT, age[i] * pace / MushroomModel.rollUpSeconds(kt, surface));\n            return new Shape(Shape.Kind.BALL, x * across + east[i], (high(i) + less * .5 * (at[i].top() - at[i].capBottom())) * scale, z * across + south[i], 0, 0, 0, r * across, 0, high * (1 - less) * scale);')
r('static final double LEAN = .9,','static final double FLATTER = .28, FLATTENS = 1.2, FLAT_AT = 4;\n        static final double LEAN = .9,')
# stem
r('STRANDS = 6; private static final double SWAYS = .5, THICKENS = 1.4;','STRANDS = 6; private static final double SWAYS = .5;')
r('        double grown = cap.apply(THICKENS * MushroomModel.rollUpSeconds(r.kt, r.surface) / r.pace).radius();\n','''        double roll = MushroomModel.rollUpSeconds(r.kt, r.surface) / r.pace, end = Math.max(until * 1.01, CloudModel.stabilizationSeconds(r.kt) / r.pace); int m = 40; double[] given = new double[m + 1]; Shape first = cap.apply(until);
        for (int i = 1; i <= m; i++) { Shape a = cap.apply(until + (end - until) * (i - 1) / m), b = cap.apply(until + (end - until) * i / m); given[i] = given[i - 1] + (Math.max(0, b.radius() * b.y() - a.radius() * a.y()) + CARRIED * .5 * (a.radius() + b.radius()) * Math.max(0, b.y() - a.y())) / (first.radius() * first.y()) + 1e-9; }
        Amounts later = earth.dust(kg * Grains.MIX_FINE, kg * Grains.MIX_COARSE).times(given[m]);
''')
r('''            for (int i = 0; i <= n; i++) {
                Shape c = cap.apply(until * i / n); double wide = slim(near) * Math.min(c.radius(), grown)''','''            List<Emitter.Key> after = new ArrayList<>();
            for (int i = 0; i <= n + 1 + m; i++) {
                boolean young = i <= n; double t = young ? until * i / n : until + (end - until) * (i - n - 1) / m;
                Shape c = cap.apply(t); double wide = slim(near) * (1 + GROWS_OUT * MushroomModel.smooth(1.5, 4, t / roll)) * c.radius()''')
r('MushroomModel.smooth(.7, 1.5, until * i / n * r.pace / MushroomModel.rollUpSeconds(r.kt, r.surface))','MushroomModel.smooth(.7, 1.5, t / roll)')
r('keys.add(new Emitter.Key(until * i / n, Math.sqrt((double) i / n), Shape.column(','(young ? keys : after).add(new Emitter.Key(t, young ? Math.sqrt((double) i / n) : given[i - n - 1] / given[m], Shape.column(')
r('keys, earth.dust, .2, 6 + 70 * j));\n        }\n        if (near < 1) knobs','keys, earth.dust, .2, 6 + 70 * j));\n            strands.add(new Emitter(later.times((core ? HEART * HEART : STRAND * STRAND) / whole), after, earth.dust, .2, 7 + 70 * j));\n        }\n        if (near < 1) knobs')
r('private static final double FEEDS = 4;','private static final double FEEDS = 4, CARRIED = 2.5, GROWS_OUT = .25;')
open(p,'w').write(s)
