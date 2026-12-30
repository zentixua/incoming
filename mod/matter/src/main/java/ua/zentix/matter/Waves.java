package ua.zentix.matter;

import org.lwjgl.opengl.ARBClearTexture;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL42C;
import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Front;
import ua.zentix.matter.source.Unevenness;

import java.util.ArrayList;
import java.util.List;

/**
 * Dust the fronts lift. A wave gets a map of the ground it will meet: height of the first surface under open sky and the dust a
 * square metre of it gives, read piece by piece shortly before its front comes; and a table of the front's timing by distance.
 * A wave wider than {@link #WIDE} m gets one of the few large maps.
 */
final class Waves {
    static final int SIDE = 128, LARGE = 512, MOST = 16, FEW = 8, NODES = 64;
    private static final float WIDE = 600;
    /** Seconds before the front that the ground may be read, and the time a frame, however many steps it takes, gives to what no front has reached yet, ns. */
    private static final double AHEAD = 1.5;
    private static final long BUDGET = 1_000_000;

    /** A piece of a wave's map: its place in it, and when the front first touches it and leaves its last corner. */
    private record Piece(int i, int j, double from, double until) {}

    static final class Wave {
        final Front law; final float x, z, outer, cell, uneven;
        /** Age after which it drives the air nowhere. */
        final double quiet;
        /** Its age is {@code age} at engine time {@code since} and goes on {@code rate} s a second. */
        double age, since, rate = 1;
        /** Height of a burst that has a roof over it, m; NaN: it has none. */
        double from = Double.NaN;
        /** What it has taken of the dust that lies on its ground once; null: it asks nobody, as one that is only to come. */
        Swept.Share share;
        final long seed; final int layer, side, piece; final float[] map; final List<Piece> pieces = new ArrayList<>();
        /** Pieces read so far: they are in the front's order. */
        int read;
        /** What a piece's cells have whatever the ground is, by its place among the pieces: another thread works it out ahead. */
        final java.util.concurrent.atomic.AtomicReferenceArray<float[]> ahead; volatile boolean over;

        /** Of each cell of a piece: how uneven its dust lies, and how high. */
        float[] shape(Piece p) {
            float[] s = new float[piece * piece * 2]; double patch = Math.min(WIDE / 2 / outer, 1);       // patches grow with the wave, or its cells would even them out
            for (int j = 0; j < piece; j++) for (int i = 0; i < piece; i++) {
                float dx = (p.i + i + .5f) * cell - outer, dz = (p.j + j + .5f) * cell - outer; double r = Math.hypot(dx, dz); if (r >= outer) continue;
                int k = (j * piece + i) * 2; s[k] = (float) Unevenness.ground(uneven, seed, dx * patch, dz * patch);
                s[k + 1] = (float) (law.topAt(r) * (.5 + .5 * Unevenness.ground(uneven, seed + 1, dx * patch, dz * patch)));
            }
            return s;
        }

        private void shapes() { for (int i = 0; i < pieces.size() && !over; i++) if (i >= read) ahead.set(i, shape(pieces.get(i))); }

        Wave(Front law, float x, float z, double since, double age, float uneven, long seed, int layer, int side) {
            this.law = law; this.x = x; this.z = z; this.since = since; this.age = age; this.uneven = uneven; this.seed = seed; this.layer = layer; this.side = side;
            double q = 0; for (int i = 0; i < law.r().length; i++) if (law.up()[i] > 0) q = Math.max(q, law.arrival()[i] + SPENT * law.top()[i] / Math.max(law.up()[i], 1)); quiet = q;
            piece = side == LARGE ? 8 : 16;       // a large map's cells are asked at many points
            outer = (float) law.outer(); cell = 2 * outer / side; map = new float[side * side * 4];
            for (int j = 0; j < side; j += piece) for (int i = 0; i < side; i += piece) {
                double x0 = i * cell - outer, z0 = j * cell - outer, w = piece * cell;
                double near = Math.hypot(Math.max(Math.max(x0, -x0 - w), 0), Math.max(Math.max(z0, -z0 - w), 0)) - cell, far = Math.hypot(Math.max(Math.abs(x0), Math.abs(x0 + w)), Math.max(Math.abs(z0), Math.abs(z0 + w)));
                if (near < outer) pieces.add(new Piece(i, j, at(law, law.arrival(), near), at(law, law.arrival(), far) + at(law, law.duration(), far)));
            }
            pieces.sort(java.util.Comparator.comparingDouble(Piece::from));
            ahead = new java.util.concurrent.atomic.AtomicReferenceArray<>(pieces.size()); java.util.concurrent.ForkJoinPool.commonPool().execute(this::shapes);
        }

        /** Age at which the front meets the next piece not read yet. */
        double next() { return read < pieces.size() ? pieces.get(read).from : Double.POSITIVE_INFINITY; }

        double ageAt(double time) { return age + (time - since) * rate; }
    }

    /** A wide wave's map laid out for nobody: Java compiles the way of it before the first such event, whose frame it would take 10 ms ({@link MatterWarm#run}). */
    static int rehearse(int seed) {
        double[] r = new double[NODES], t = new double[NODES], some = new double[NODES]; for (int i = 0; i < NODES; i++) { r[i] = 60 * i + 1; t[i] = i * .2; some[i] = 1; }
        Wave w = new Wave(new Front(r, t, some, some, List.of(Dust.EARTH), new double[][]{some}, new double[][]{some}, new double[][]{some}, some, 1), 0, 0, 0, 0, .6f, seed, 0, LARGE); w.over = true; return w.pieces.size();
    }

    private final List<Wave> waves = new ArrayList<>(), coming = new ArrayList<>();
    private final boolean[] taken = new boolean[MOST + FEW];
    private final int map, large, course;
    private final float[] place = new float[4 * MOST], age = new float[4 * MOST], kinds = new float[4 * KINDS];

    private final MatterStream stream;

    Waves(MatterStream stream) {
        this.stream = stream;
        map = texture(SIDE, SIDE, MOST); large = texture(LARGE, LARGE, FEW); course = texture(NODES, 2, MOST + FEW);
    }

    private static int texture(int w, int h, int d) {
        int target = GL30C.GL_TEXTURE_2D_ARRAY, t = MatterGl.texture(GL11C.glGenTextures(), GL30C.GL_RGBA32F, (long) w * h * d); GL11C.glBindTexture(target, t); GL42C.glTexStorage3D(target, 1, GL30C.GL_RGBA32F, w, h, d);
        GL11C.glTexParameteri(target, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_NEAREST); GL11C.glTexParameteri(target, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_NEAREST);
        return t;
    }

    void close() { for (Wave w : waves) w.over = true; for (Wave w : coming) w.over = true; MatterGl.free(map, large, course); }

    /** A wave of a burst over ({@code x}, {@code z}), {@code age} s old at engine time {@code now}. The newest wins where too many run at once. */
    Wave add(Front law, float x, float z, double now, double age, float uneven, long seed) { return add(law, x, z, now, age, uneven, seed, Double.NaN); }

    /** The same of a burst under ground or a roof, {@code under} m high; NaN: in the open, where the wind goes round what stands in its way. */
    Wave add(Front law, float x, float z, double now, double age, float uneven, long seed, double under) {
        boolean wide = law.outer() > WIDE; int from = wide ? MOST : 0, to = wide ? MOST + FEW : MOST, layer = from;
        while (layer < to && taken[layer]) layer++;
        if (layer == to && coming.stream().anyMatch(w -> w.layer >= from && w.layer < to)) { forget(); lost = true; layer = from; while (taken[layer]) layer++; }       // what runs goes before what is to come
        if (layer == to || waves.size() == MOST) {
            Wave old = null; for (Wave w : waves) if (layer < to ? old == null || old.layer >= MOST && w.layer < MOST : old == null && w.layer >= from && w.layer < to) old = w;       // a wide one runs for minutes: it goes last
            waves.remove(old); old.over = true; taken[old.layer] = false; if (layer == to) layer = old.layer;
        }
        taken[layer] = true;
        float[] c = new float[NODES * 8]; double outer = law.outer();
        for (int i = 0, k = 4 * NODES; i < NODES; i++, k += 4) {
            double r = outer * (i + .5) / NODES; c[4 * i] = (float) at(law, law.arrival(), r); c[4 * i + 1] = (float) Math.max(at(law, law.duration(), r), .01); c[4 * i + 2] = (float) at(law, law.heat(), r); c[4 * i + 3] = (float) law.warm();
            c[k] = (float) at(law, law.ahead(), r); c[k + 1] = (float) at(law, law.up(), r); c[k + 2] = (float) Math.max(at(law, law.top(), r), 1);
        }
        upload(course, 0, 0, NODES, 2, layer, c);
        Wave w = new Wave(law, x, z, now, age, uneven, seed, layer, wide ? LARGE : SIDE); w.from = under; waves.add(w); return w;
    }

    /** One that is to come: its map is read and its bricks are asked for ({@link #ahead}), and no step knows of it; null: none of those that run gives its place for it. */
    Wave expect(Front law, float x, float z, long seed) {
        boolean wide = law.outer() > WIDE; int layer = wide ? MOST : 0; while (layer < (wide ? MOST + FEW : MOST) && taken[layer]) layer++;
        if (layer == (wide ? MOST + FEW : MOST) || waves.size() + coming.size() >= MOST) return null;
        Wave w = add(law, x, z, 0, 0, .6f, seed); waves.remove(w); coming.add(w); return w;
    }

    /** Those to come had to give their places since they were told ({@link #expect}). */
    boolean lost;

    /** None is to come. */
    void forget() { lost = false; for (Wave w : coming) { w.over = true; taken[w.layer] = false; } coming.clear(); }

    /** Bricks for what the waves to come lift from their age {@code from} to {@code until}, s, as {@link #room} goes on with them; {@code anew}: from the first of them. */
    boolean ahead(MatterEngine e, double from, double until, MatterBlocks ground, java.util.function.BooleanSupplier enough, boolean anew) { if (anew) roomed = celled = 0; for (Wave w : coming) { w.since = 0; w.age = 0; w.rate = 1; } return room(coming, e, from, until, ground, enough); }

    /** The next step asks for its own from the first. */
    void anew() { roomed = celled = 0; }

    /** Tells {@code of} how far each has lifted dust by engine time {@code until}. */
    void tell(Givers of, double until, MatterBlocks ground) {
        for (Wave w : waves) {
            double age = w.ageAt(until), reach = 0, top = 0; double[] r = w.law.r(), when = w.law.arrival();
            for (int i = 0; i < r.length; i++) {
                if (when[i] <= age) { reach = r[i]; top = Math.max(top, w.law.top()[i]); continue; }
                if (i > 0) { reach = r[i - 1] + (r[i] - r[i - 1]) * Math.clamp((age - when[i - 1]) / (when[i] - when[i - 1]), 0, 1); top = Math.max(top, w.law.top()[i]); }
                break;
            }
            of.front(w, w.x, ground.height(w.x, w.z), w.z, (float) reach, (float) top);
        }
    }

    /** Sets the pace at which the wave reaches age {@code until} over the {@code dt} s from engine time {@code from}. */
    void steer(Object wave, double from, float dt, double until) { Wave w = (Wave) wave; w.age = w.ageAt(from); w.since = from; w.rate = Math.max((until - w.age) / dt, 0); }

    private long left = BUDGET;

    /** A new frame. */
    void frame() { left = BUDGET; }

    /**
     * Reads the pieces of ground the fronts reach until {@code until}, engine time, and in what is left of the frame's time those they reach next.
     * False: {@code enough} ended it before all the fronts reach was read.
     */
    private boolean read(List<Wave> waves, double until, MatterBlocks ground, java.util.function.BooleanSupplier enough) {
        long began = System.nanoTime(); boolean one = false;
        for (Wave w : waves) while (w.next() < w.ageAt(until)) { if (one && enough.getAsBoolean()) return false; read(w, ground); one = true; }
        while (left > 0 && !enough.getAsBoolean()) {
            Wave first = null; double least = AHEAD;
            for (Wave w : waves) { double wait = (w.next() - w.ageAt(until)) / Math.max(w.rate, 1); if (wait < least) { least = wait; first = w; } }
            if (first == null) return true;
            read(first, ground); long now = System.nanoTime(); left -= now - began; began = now;
        }
        return true;
    }

    /** Reads the wave's next piece. */
    private void read(Wave w, MatterBlocks ground) {
        if (w.read == 0) blank(w, ground.height(w.x, w.z));
        int at = w.read++; Piece p = w.pieces.get(at); int side = w.piece; float[] m = new float[side * side * 4], s = w.ahead.getAndSet(at, null); if (s == null) s = w.shape(p);
        for (int j = 0; j < side; j++) for (int i = 0; i < side; i++) {
            float dx = (p.i + i + .5f) * w.cell - w.outer, dz = (p.j + j + .5f) * w.cell - w.outer; int k = (j * side + i) * 4; double r = Math.hypot(dx, dz);
            if (r >= w.outer) m[k] = ground.height(w.x + dx, w.z + dz);
            else {
                Patch g = patch(ground, w.law, w.x, w.from, w.z, w.share, w.x + dx, w.z + dz, w.cell, r); m[k] = g.height + UNDER * Math.round(g.height - g.low); float u = s[k / 2];
                m[k + 1] = g.fine * u; m[k + 2] = g.coarse * u; m[k + 3] = Math.min(s[k / 2 + 1], 999) + 1000 * kind(g.kind);
            }
            System.arraycopy(m, k, w.map, ((p.j + j) * w.side + p.i + i) * 4, 4);
        }
        upload(w.side == LARGE ? large : map, p.i, p.j, side, side, w.side == LARGE ? w.layer - MOST : w.layer, m);
    }

    /**
     * A wave's map before its first piece: bare ground as high as under the burst. Pieces come as the front does, but a cell astride the front asks for the ground at its far corners too ({@code swept}, wake.csh), and found there
     * what an earlier wave had left in the layer, or what the card's memory held before the engine was made.
     */
    private void blank(Wave w, float height) {
        int t = w.side == LARGE ? large : map, layer = w.side == LARGE ? w.layer - MOST : w.layer;
        if (org.lwjgl.opengl.GL.getCapabilities().glClearTexSubImage != 0) { ARBClearTexture.glClearTexSubImage(t, 0, 0, 0, layer, w.side, w.side, 1, GL11C.GL_RGBA, GL11C.GL_FLOAT, new float[]{height, 0, 0, 0}); return; }
        float[] row = new float[w.side * w.piece * 4]; for (int i = 0; i < row.length; i += 4) row[i] = height;
        for (int j = 0; j < w.side; j += w.piece) upload(t, 0, j, w.side, w.piece, layer, row);
    }

    /** Blocks between the points a cell of the map is asked at, a house's half (est.), and the most of them along its side. */
    private static final float HALF_HOUSE = 7;
    private static final int POINTS = 5;

    /** Of a cell's lowest ground, m under its height, in the map's first number ({@code waves.glsl}). */
    private static final float UNDER = 4096;

    /** What stands higher over half of its cell than a house does not raise the cell's height, m; ground less far under it has no layer of its own. */
    private static final float HOUSE = 12;

    /** The ground of one cell of a wave's map: its mean height without its towers, its lowest where that is far down, the dust a square metre of it gives, and the dust of the kind that gives most of it. */
    record Patch(float height, float low, float fine, float coarse, Dust kind) {}

    /** A cell is wider than a house: asked at one point, a lone house would give the dust of its cell's whole width, or none. Far off one point must do. */
    static Patch patch(MatterBlocks ground, Front law, float x, float z, float cell, double r) { return patch(ground, law, 0, Double.NaN, 0, null, x, z, cell, r); }

    /**
     * The same for the wave of a burst at ({@code x0}, {@code z0}), of height {@code from} where it has a roof over it, else NaN: ground its air does not reach gives nothing, and of what lies on the ground
     * once it finds what others left ({@code share}, null: all of it).
     */
    static Patch patch(MatterBlocks ground, Front law, float x0, double from, float z0, Swept.@org.jetbrains.annotations.Nullable Share share, float x, float z, float cell, double r) {
        int n = ground.near(x, z) ? Math.clamp((int) Math.ceil(cell / HALF_HOUSE), 1, POINTS) : 1; Dust[] kinds = new Dust[n * n]; int[] times = new int[n * n]; int met = 0; float[] heights = new float[n * n];
        for (int j = 0; j < n; j++) for (int i = 0; i < n; i++) {
            float px = x + ((i + .5f) / n - .5f) * cell, pz = z + ((j + .5f) / n - .5f) * cell; Dust d = ground.kind(px, pz); int k = 0;
            heights[j * n + i] = ground.height(px, pz); while (k < met && kinds[k] != d) k++;
            if (k == met) kinds[met++] = d;
            times[k]++;
        }
        java.util.Arrays.sort(heights); double height = 0; for (float h : heights) height += Math.min(h, heights[n * n / 2] + HOUSE) / (n * n);
        double fine = 0, coarse = 0, most = -1; Dust kind = kinds[0]; Boolean blown = Double.isNaN(from) ? Boolean.TRUE : null;
        for (int k = 0; k < met; k++) {
            Amounts a = law.lifted(kinds[k], r, 0, 1e9); double part = (double) times[k] / (n * n), f = (a.fine() + a.mist()) * part, c = a.coarse() * part, once = law.once(kinds[k]);
            if (blown == null && f + c > 0) blown = ground.blown(x0, from, z0, x, (float) height, z);
            if (blown == Boolean.FALSE) f = c = 0;
            else if (share != null && once > 0 && a.fine() > 0) { double finds = share.take(ground, kinds[k], x, (float) height, z, cell, a.fine(), once) / a.fine(); if (finds < 1) { f *= finds; c *= finds; } }
            fine += f; coarse += c; if (f + c > most) { most = f + c; kind = kinds[k]; }
        }
        return new Patch((float) height, height - heights[0] > HOUSE ? heights[0] : (float) height, (float) fine, (float) coarse, law.dust(kind));
    }

    private static double at(Front law, double[] v, double at) {
        double[] r = law.r();
        if (at <= r[0]) return v[0];
        for (int i = 1; i < r.length; i++) if (at < r[i]) return v[i - 1] + (v[i] - v[i - 1]) * (at - r[i - 1]) / (r[i] - r[i - 1]);
        return v[v.length - 1];
    }

    private void upload(int t, int x, int y, int w, int h, int layer, float[] data) {
        stream.room(4 * data.length).asFloatBuffer().put(data); GL11C.glBindTexture(GL30C.GL_TEXTURE_2D_ARRAY, t);
        stream.image(GL30C.GL_TEXTURE_2D_ARRAY, 0, x, y, layer, w, h, 1, GL11C.GL_RGBA, GL11C.GL_FLOAT);
    }

    /** Kinds of ground met so far, by their place in the shader's table. */
    private final List<Dust> met = new ArrayList<>();
    private static final int KINDS = 16;

    /** The kind's place in the table. Where it is full, that of the kind nearest in colour among those that behave the same. */
    private int kind(Dust d) {
        for (int k = 0; k < met.size(); k++) if (met.get(k) == d) return k;
        int at = met.indexOf(d);
        if (at < 0) at = place(met, d);
        if (at < met.size()) return at;
        met.add(d); kinds[4 * at] = d.red(); kinds[4 * at + 1] = d.blue(); kinds[4 * at + 2] = d.white() ? 1 : 0; kinds[4 * at + 3] = d.warms() ? 1 : 0;
        return at;
    }

    /** The place of a kind not met yet: a new one while there is room. */
    static int place(List<Dust> met, Dust d) {
        if (met.size() < KINDS) return met.size();
        int best = 0; double least = Double.MAX_VALUE;
        for (int k = 0; k < met.size(); k++) {
            Dust o = met.get(k); double far = Math.hypot(o.red() - d.red(), o.blue() - d.blue()) + (o.white() == d.white() ? 0 : 4) + (o.warms() == d.warms() ? 0 : 2);
            if (far < least) { least = far; best = k; }
        }
        return best;
    }

    boolean running() { return !waves.isEmpty(); }

    /** The dust of a front that throws is born in its face, within this part of the time its wind blows ({@code late} and {@code risen} in the shaders); what comes after, by the ground, needs no bricks of its own. Asked for all that time, the
     *  roll's bricks stood for two seconds after it, and there were none for anything else. */
    private static final double BORN = .45;
    /** Throws, the time a throw takes a crest up, after which nothing stirs the air behind it any more ({@code hurl.csh}, {@code SPENT}). Its dust weighs on for some seconds, at the outermost edge no longer than this. */
    private static final double SPENT = 12;

    /** Whether at engine time {@code from} a front still throws the air somewhere ({@link Front#up}). */
    boolean throwing(double from) { for (Wave w : waves) if (w.ageAt(from) < w.quiet) return true; return false; }

    /** The roll that runs with each front that throws, for the step under way: middle, how far its last and its first dust are, the height of its top over sea level and its crest; six numbers each. */
    private final float[] roll = new float[6 * MOST]; private int rolling;
    /** So many throws behind the edge the roll's dust goes over the crest and comes to rest: there it has cells of its own. */
    private static final double TURNS = 1;
    /** The crest is so many cells high in it: by three it was a row of steps, and its face and its top were one light. By the eye, where its lumps fill the view, up to {@code NEAR}. */
    private static final float CELLS = 5, NEAR = 8;
    /** Nearer than so many crests the mass behind it keeps such cells as many times longer: who stands under the wave sees nothing else. */
    private static final float ROUND = 5, LONGER = 1.6f;
    /** The part of the roll, from its edge back, that has its face and its crest. */
    private static final float FACE = .4f;
    /** The mass behind it may be in cells so many times as wide. */
    private static final float MASS = 2;
    /** Ground so much higher than the burst's still has the roll on it, m. */
    private static final double HILLS = 120;

    /** Where the rolls are by engine time {@code from} to {@code until}; their cells are so wide that all of them together need no more than {@code may} bricks, for an eye at {@code eyeX}, {@code eyeZ} and cells of {@code angle}. */
    void rolls(double from, double until, MatterBlocks ground, float angle, float eyeX, float eyeZ, double may) {
        rolling = 0;
        for (Wave w : waves) if (w.law.throwing()) {
            double[] when = w.law.arrival(), r = w.law.r(); double out = reach(when, r, w.ageAt(until)), top = at(w.law, w.law.top(), out), up = at(w.law, w.law.up(), out);
            if (out <= 0 || out >= w.outer || up < THROWN) continue;
            int k = 6 * rolling++; roll[k] = w.x; roll[k + 1] = w.z; roll[k + 2] = (float) reach(when, r, w.ageAt(from) - TURNS * top / up); roll[k + 3] = (float) out; roll[k + 4] = (float) (ground.height(w.x, w.z) + MatterEngine.TALL * top + Math.min(.1 * out, HILLS)); roll[k + 5] = (float) top;
            swift[rolling - 1] = (float) ((out - reach(when, r, w.ageAt(from))) / Math.max(until - from, 1e-6));
        }
        // worked out before, by where they are, and not by the bricks they have: those last half a second a level after the roll has passed, and by them the cells came too late, and then far too wide
        double all = may * passed(roll, rolling, eyeX, eyeZ), near = CLOSE * all; close = wider(roll, swift, rolling, angle, eyeX, eyeZ, near, true, MOST_CLOSE);
        double left = all; for (int k = 0; k < rolling; k++) left -= needs(roll, swift, k, close, angle, eyeX, eyeZ, true); wider = wider(roll, swift, rolling, angle, eyeX, eyeZ, Math.max(left, (1 - CLOSE) * all), false, 16);
    }

    /** What stands by the eye is served first, but with no more than this share of what the rolls may have, else the roll along the horizon lost its cells for the moment in which it came near; and its cells grow no more than so many times. */
    private static final double CLOSE = .6; private static final float MOST_CLOSE = 3;

    /** How much wider the cells of these rolls have to be, by the eye ({@code by}) or everywhere else, so that all of them together need no more than {@code may} bricks. */
    static float wider(float[] roll, float[] swift, int rolling, float angle, float eyeX, float eyeZ, double may, boolean by, float most) {
        java.util.function.DoublePredicate fits = w -> { double n = 0; for (int k = 0; k < rolling; k++) n += needs(roll, swift, k, (float) w, angle, eyeX, eyeZ, by); return n <= may; };
        if (rolling == 0 || fits.test(1)) return 1; double low = 0, high = Math.log(most); if (!fits.test(most)) return most;
        for (int i = 0; i < 6; i++) { double at = (low + high) / 2; if (fits.test(Math.exp(at))) high = at; else low = at; }      // each question goes round every roll once: halving asks eight times, a step of a tenth thirty
        return (float) Math.exp(high);
    }

    private final float[] swift = new float[MOST];
    /** How much wider the rolls' cells are than they would be with bricks for all of them. */
    private float wider = 1, close = 1;
    float wider() { return wider; }
    /** Seconds in which a brick that is no longer asked for goes, for each level (est., {@link Brick#leaves}). */
    private static final float GOES = .5f;

    /** So many times as many are there as the dust fills: beside it, over it and at the ground, for matter that is about to enter (15 kt, counted in the lab). */
    private static final double SPILLS = 1.7;

    /** Bricks a roll needs, by the eye ({@code by}) or everywhere else, with cells {@link #wider}: along its ring, face and mass behind it, and what it has just left. */
    static double needs(float[] roll, float[] swift, int k, float wider, float angle, float eyeX, float eyeZ, boolean by) {
        int parts = 64; double n = 0; float out = roll[6 * k + 3], deep = out - roll[6 * k + 2], top = roll[6 * k + 5], arc = (float) (2 * Math.PI * out / parts);
        for (int i = 0; i < parts; i++) {
            double turn = 2 * Math.PI * i / parts, at = Math.clamp((eyeX - roll[6 * k]) * Math.cos(turn) + (eyeZ - roll[6 * k + 1]) * Math.sin(turn), out - LONGER * deep, out);      // its nearest place: the front may have passed the eye while the mass is round it
            float away = (float) Math.hypot(roll[6 * k] + at * Math.cos(turn) - eyeX, roll[6 * k + 1] + at * Math.sin(turn) - eyeZ), one = one(wider, wider, top, away, angle * away); boolean near = away < ROUND * top; if (near != by) continue;
            // the face in its cells, the mass behind it in its own; each level stands in the one above it, which has that much longer to go
            float cell = near ? one : MASS * one, tail = (near ? LONGER : 1) * deep; int l = level(one), m = level(cell); if (l < m) n += bricks(l, FACE * deep + swift[k] * GOES, arc, top);
            for (int j = m; MatterGrid.ACROSS[j] < top; j++) n += bricks(j, tail + (j - m + 1) * swift[k] * GOES, arc, top);
        }
        return n;
    }

    private static int level(float cell) { int l = 0; while (l < MatterGrid.ACROSS.length - 1 && MatterGrid.ACROSS[l + 1] <= cell) l++; return l; }

    private static double bricks(int l, float deep, float arc, float top) { float s = 16 * MatterGrid.ACROSS[l]; return SPILLS * arc / s * (deep / s + 1) * Math.ceil(MatterEngine.TALL * top / (16 * MatterGrid.UP[l])); }

    /** Cells of a roll so high {@code away} m from the eye, where the setting gives {@code seen} m. By the eye they do not grow with the others: there the mass fills the view, and in cells of four metres lumps of three to ten were gone within a third of a second. */
    private static float one(float close, float wider, float top, float away, float seen) {
        float near = Math.clamp(2 - away / (ROUND * top), 0, 1); return (float) (Math.pow(wider, 1 - near) * Math.pow(close, near)) * Math.max(top / NEAR, Math.min(1.5f * seen, Math.max(top / CELLS, seen)));
    }

    /** What is left of the share of bricks for rolls that have passed the eye long since: its own dust hides them, and the cloud over it needs them more. */
    static float passed(float[] roll, int rolling, float eyeX, float eyeZ) {
        float most = 0; for (int k = 0; k < 6 * rolling; k += 6) most = Math.max(most, 1 - .5f * Math.clamp((roll[k + 3] - (float) Math.hypot(eyeX - roll[k], eyeZ - roll[k + 1])) / roll[k + 5] / 4 - 1, 0, 1)); return most;
    }

    double @org.jetbrains.annotations.Nullable [] running(double now) {
        for (Wave w : waves) if (w.law.throwing()) { double a = w.ageAt(now), out = reach(w.law.arrival(), w.law.r(), a); return new double[]{out, (out - reach(w.law.arrival(), w.law.r(), a - .1)) / .1}; }
        return null;
    }

    private static double reach(double[] when, double[] r, double age) {
        if (age <= when[0]) return 0;
        for (int i = 1; i < r.length; i++) if (when[i] > age) return r[i - 1] + (r[i] - r[i - 1]) * (age - when[i - 1]) / Math.max(when[i] - when[i - 1], 1e-9);
        return r[r.length - 1];
    }

    /** The widest cells for a box from x, z on, {@code s} wide, as far as a roll is in it, m, {@code away} m from the eye, where the setting gives cells of {@code seen} m; behind the crest twice as wide ones do. */
    float widest(float x, float y, float z, float s, float away, float seen) {
        float cell = Float.MAX_VALUE;
        for (int k = 0; k < 6 * rolling; k += 6) {
            double x0 = x - roll[k], z0 = z - roll[k + 1], near = Math.hypot(Math.max(Math.max(x0, -x0 - s), 0), Math.max(Math.max(z0, -z0 - s), 0)), far = Math.hypot(Math.max(Math.abs(x0), Math.abs(x0 + s)), Math.max(Math.abs(z0), Math.abs(z0 + s)));
            float top = roll[k + 5], deep = roll[k + 3] - roll[k + 2]; if (y >= roll[k + 4] || near > roll[k + 3] || far < roll[k + 3] - (away < ROUND * top ? LONGER : 1) * deep) continue;
            float one = one(close, wider, top, away, seen); cell = Math.min(cell, far >= roll[k + 3] - FACE * deep || away < ROUND * top ? one : MASS * one);
        }
        return cell;
    }

    /** Slower than this, m/s, a throw makes no lobes to see, and its dust gets the bricks of a layer. */
    private static final double THROWN = 8;

    /** Pieces of this step that have their bricks, and cells of the one after them: a frame's time was up, the rest comes in the next. */
    private int roomed, celled;

    /** Bricks for the dust lifted from {@code from} to {@code until}, engine time; false: {@code enough} ended it, and it is to be asked again. */
    boolean room(MatterEngine e, double from, double until, MatterBlocks ground, java.util.function.BooleanSupplier enough) {
        waves.removeIf(w -> { boolean over = w.ageAt(from) > Math.max(w.law.end(), w.quiet); if (over) { taken[w.layer] = false; w.over = true; } return over; });
        return room(waves, e, from, until, ground, enough);
    }

    private boolean room(List<Wave> waves, MatterEngine e, double from, double until, MatterBlocks ground, java.util.function.BooleanSupplier enough) {
        if (roomed == 0 && celled == 0 && !read(waves, until, ground, enough)) return false;
        int n = 0; boolean one = false;
        for (Wave w : waves) for (Piece p : w.pieces) {
            if (p.from >= w.ageAt(until)) break;
            if (p.until < w.ageAt(from) || n++ < roomed) continue;
            int first = n - 1 == roomed ? celled : 0, half = w.piece / 2;
            for (int c = first; c < half * half; c++) {
                int i = p.i + 2 * (c % half), j = p.j + 2 * (c / half), k = (j * w.side + i) * 4;
                if (w.map[k + 1] + w.map[k + 2] < Front.SEEN) continue;
                float dx = (i + .5f) * w.cell - w.outer, dz = (j + .5f) * w.cell - w.outer; double r = Math.hypot(dx, dz), a = at(w.law, w.law.arrival(), r); boolean thrown = at(w.law, w.law.up(), r) > THROWN;
                if (a > w.ageAt(until) || a + (thrown ? BORN : 1) * at(w.law, w.law.duration(), r) < w.ageAt(from)) continue;
                // one patch may ask for many bricks, and each of them for the blocks where it is
                if (one && enough.getAsBoolean()) { roomed = n - 1; celled = c; return false; }
                one = true; float under = (float) Math.floor(w.map[k] / UNDER + .5f), y = w.map[k] - UNDER * under, top = w.map[k + 3] % 1000, depth = w.map[k + 1] + w.map[k + 2];
                e.roomAt(w.x + dx, y, w.z + dz, w.cell, top, depth, thrown); if (under > .5f * top) e.roomAt(w.x + dx, y - under, w.z + dz, w.cell, top, depth, thrown);
                if (e.cramped()) { roomed = celled = 0; return true; }
            }
        }
        roomed = celled = 0; return true;
    }

    /** The highest crest of the rolls that reach within {@code reach} m of a place in the step under way, m; 0: none does. */
    float crest(float x, float z, float reach) {
        float most = 0; for (int k = 0; k < rolling; k++) { double off = Math.hypot(x - roll[6 * k], z - roll[6 * k + 1]); if (roll[6 * k + 3] > off - reach && roll[6 * k + 2] < off + reach) most = Math.max(most, roll[6 * k + 5]); }
        return most;
    }

    void use(MatterGl.Program q, double from, double until) {
        int n = 0;
        for (Wave w : waves) {
            place[4 * n] = w.x; place[4 * n + 1] = w.z; place[4 * n + 2] = w.outer; place[4 * n + 3] = w.layer;
            age[4 * n] = (float) (w.ageAt(from)); age[4 * n + 1] = (float) (w.ageAt(until)); n++;
        }
        GL20C.glUniform4fv(q.at("KIND"), kinds);
        GL20C.glUniform4fv(q.at("WAT"), place); GL20C.glUniform4fv(q.at("WAGE"), age); q.i("WAVES", n);
        int unit = 5; for (int t : new int[]{map, course, large}) { GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + unit++); GL11C.glBindTexture(GL30C.GL_TEXTURE_2D_ARRAY, t); }
    }
}
