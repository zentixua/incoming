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
    /** Ways out from a burst by which its front's way over water is known, and those the picture is told of. */
    private static final int WAYS = 128; static final int SHOWN = 128;
    record Piece(int i, int j, double from, double until, boolean near) {}

    static final class Wave {
        final Front law; final float x, z, outer, cell, uneven;
        /** Its age is {@code age} at engine time {@code since} and goes on {@code rate} s a second. */
        double age, since, rate = 1;
        /** Height of a burst that has a roof over it, m; NaN: it has none. */
        double from = Double.NaN;
        /** What it has taken of the dust that lies on its ground once; null: it asks nobody, as one that is only to come. */
        Swept.Share share;
        final long seed; final int layer, side, piece; final float[] map;
        /** The ground its dust takes, and by cell the level it rests on there, m. */
        final Country country; final float[] level;
        /** By piece: 0, not read; 1, read; 2, its level is whole; -1: the front never comes there. */
        final byte[] done; final List<Piece> pieces = new ArrayList<>();
        /** Pieces read so far: they are in the front's order. */
        int read;
        /** Height of the ground at the burst, m: that of what is not read yet. */
        private float bare;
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
            piece = side == LARGE ? 8 : 16;       // a large map's cells are asked at many points
            outer = (float) law.outer(); cell = 2 * outer / side; map = new float[side * side * 4]; level = new float[side * side]; country = new Country(side, cell, at(law, law.top(), outer / 4), r -> at(law, law.top(), r)); done = new byte[side / piece * (side / piece)]; java.util.Arrays.fill(done, (byte) -1); double early = 1.42 * (country.reach() + piece);
            for (int j = 0; j < side; j += piece) for (int i = 0; i < side; i += piece) {
                double x0 = i * cell - outer, z0 = j * cell - outer, w = piece * cell;
                double near = Math.hypot(Math.max(Math.max(x0, -x0 - w), 0), Math.max(Math.max(z0, -z0 - w), 0)) - cell, far = Math.hypot(Math.max(Math.abs(x0), Math.abs(x0 + w)), Math.max(Math.abs(z0), Math.abs(z0 + w)));
                double comes = at(law, law.arrival(), near);
                // its level needs the ground far ahead of the front. Close round the burst that would be a thousand places at once: there it is read as fast as may be, and a level mended while the ball still hides it
                double begins = at(law, law.arrival(), 0), full = at(law, law.arrival(), near - early * cell), soon = begins + .4 * (comes - begins); boolean close = near < 1.5 * early * cell; comes = Math.min(comes, Math.max(full, soon));
                if (near < outer) { done[j / piece * (side / piece) + i / piece] = 0; pieces.add(new Piece(i, j, comes, at(law, law.arrival(), far) + at(law, law.duration(), far), close)); }
            }
            pieces.sort(java.util.Comparator.comparingDouble(Piece::from));
            ahead = new java.util.concurrent.atomic.AtomicReferenceArray<>(pieces.size()); java.util.concurrent.ForkJoinPool.commonPool().execute(this::shapes);
        }

        /** By rings about the burst, a fifteenth of {@link Front.Water#keeps} apart, and by {@link #WAYS}: how many metres of water the front has crossed there since the last land. */
        private final List<float[]> crossed = new ArrayList<>();

        /** Reads the rings out to {@code r}. */
        void cross(MatterBlocks ground, double r) {
            var water = law.water(); if (water == null) return; float ring = (float) water.keeps() / 15;
            while (crossed.size() * ring < Math.min(r, outer) + ring) {
                float[] last = crossed.isEmpty() ? null : crossed.getLast(), now = new float[WAYS]; float at = crossed.size() * ring;
                for (int i = 0; i < WAYS; i++) {
                    double a = 2 * Math.PI * i / WAYS; float was = last == null ? water.begins() ? 30 * ring : 0 : last[i];
                    // on land it takes up dust at once: after one ring its wall is of earth again
                    // ground nobody knows, far from the player with no map of it, is neither: the wall goes on as it was. Taken for land, a wave over the open sea was of earth a kilometre from the coast
                    float px = x + at * (float) Math.cos(a), pz = z + at * (float) Math.sin(a); now[i] = last == null || !ground.known(px, pz) ? was : ground.kind(px, pz) == water.kind() ? was + ring : .3f * Math.min(was, 30 * ring);
                }
                crossed.add(now);
            }
        }

        /** How far the wall of the front is spray at a place, 0 to 1, by its way over water. */
        float open(float dx, float dz) {
            var water = law.water(); if (water == null || crossed.isEmpty()) return 0; double u = (Math.atan2(dz, dx) / (2 * Math.PI) + 1) * WAYS, v = Math.min(Math.hypot(dx, dz) / water.keeps() * 15, crossed.size() - 1.001); int i = (int) u, k = (int) Math.max(v, 0), n = Math.min(k + 1, crossed.size() - 1);
            float f = (float) (u - i), g = (float) Math.clamp(v - k, 0, 1), near = mix(crossed.get(k)[i % WAYS], crossed.get(k)[(i + 1) % WAYS], f), far = mix(crossed.get(n)[i % WAYS], crossed.get(n)[(i + 1) % WAYS], f);
            float s = (float) Math.clamp(mix(near, far, g) / water.keeps() - 1, 0, 1); return s * s * (3 - 2 * s);
        }
        private static float mix(float a, float b, float f) { return a + (b - a) * f; }

        /** So many pieces on each side a piece's level waits for. */
        int waits() { return (country.reach() + piece - 1) / piece; }
        boolean whole(int i, int j) { int n = side / piece, far = waits(); for (int b = Math.max(j - far, 0); b <= Math.min(j + far, n - 1); b++) for (int a = Math.max(i - far, 0); a <= Math.min(i + far, n - 1); a++) if (done[b * n + a] == 0) return false; return true; }

        /** The level its dust rests on in a cell of its map, m, as the card has it ({@code land} in {@code waves.glsl}); before its piece is read, the ground at the burst. */
        float land(int i, int j) { return level[j * side + i]; }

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
    private final int map, large, course, land, lands;
    private final float[] place = new float[4 * MOST], age = new float[4 * MOST], kinds = new float[4 * KINDS];

    private final MatterStream stream;

    Waves(MatterStream stream) {
        this.stream = stream;
        map = texture(SIDE, SIDE, MOST); large = texture(LARGE, LARGE, FEW); course = texture(NODES, 2, MOST + FEW); land = heights(SIDE, MOST); lands = heights(LARGE, FEW);
    }

    private static int texture(int w, int h, int d) {
        int target = GL30C.GL_TEXTURE_2D_ARRAY, t = MatterGl.texture(GL11C.glGenTextures(), GL30C.GL_RGBA32F, (long) w * h * d); GL11C.glBindTexture(target, t); GL42C.glTexStorage3D(target, 1, GL30C.GL_RGBA32F, w, h, d);
        GL11C.glTexParameteri(target, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_NEAREST); GL11C.glTexParameteri(target, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_NEAREST);
        return t;
    }

    /** The ground of the banks ({@link Country}), that the card itself mixes between its places: halves are fine for that, a height is told from the burst's. */
    private static int heights(int side, int d) {
        int target = GL30C.GL_TEXTURE_2D_ARRAY, t = MatterGl.texture(GL11C.glGenTextures(), GL30C.GL_RG16F, (long) side * side * d); GL11C.glBindTexture(target, t); GL42C.glTexStorage3D(target, 1, GL30C.GL_RG16F, side, side, d);
        GL11C.glTexParameteri(target, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_LINEAR); GL11C.glTexParameteri(target, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_LINEAR);
        GL11C.glTexParameteri(target, GL11C.GL_TEXTURE_WRAP_S, org.lwjgl.opengl.GL12C.GL_CLAMP_TO_EDGE); GL11C.glTexParameteri(target, GL11C.GL_TEXTURE_WRAP_T, org.lwjgl.opengl.GL12C.GL_CLAMP_TO_EDGE); return t;
    }

    void close() { for (Wave w : waves) w.over = true; for (Wave w : coming) w.over = true; MatterGl.free(map, large, course, land, lands); }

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
        for (int i = 0; i < 4; i++) w.cross(ground, Math.hypot((p.i + (i & 1) * side) * w.cell - w.outer, (p.j + (i >> 1) * side) * w.cell - w.outer));
        for (int j = 0; j < side; j++) for (int i = 0; i < side; i++) {
            float dx = (p.i + i + .5f) * w.cell - w.outer, dz = (p.j + j + .5f) * w.cell - w.outer; int k = (j * side + i) * 4; double r = Math.hypot(dx, dz);
            int c = (p.j + j) * w.side + p.i + i; if (r >= w.outer) m[k] = w.country.floor[c] = ground.height(w.x + dx, w.z + dz);
            else {
                Patch g = patch(ground, w.law, w.x, w.from, w.z, w.share, w.x + dx, w.z + dz, w.cell, r, w.open(dx, dz)); w.country.floor[c] = g.floor; m[k] = g.height + UNDER * Math.round(g.height - g.low); float u = s[k / 2];
                m[k + 1] = g.fine * u; m[k + 2] = g.coarse * u; m[k + 3] = Math.min(s[k / 2 + 1], 999) + 1000 * kind(g.kind);
            }
            System.arraycopy(m, k, w.map, ((p.j + j) * w.side + p.i + i) * 4, 4);
        }
        upload(w.side == LARGE ? large : map, p.i, p.j, side, side, w.side == LARGE ? w.layer - MOST : w.layer, m); settle(w, p);
    }

    /** The ground under the banks, of a piece read, when all is that its level goes by: before the front comes. Close round the burst that may be too late, and it has one by what is read by then. */
    private void settle(Wave w, Piece p) {
        w.done[p.j / w.piece * (w.side / w.piece) + p.i / w.piece] = 1; if (p.near) lay(w, p.i, p.j); int n = w.side / w.piece, far = w.waits(), pi = p.i / w.piece, pj = p.j / w.piece;
        for (int j = Math.max(pj - far, 0); j <= Math.min(pj + far, n - 1); j++) for (int i = Math.max(pi - far, 0); i <= Math.min(pi + far, n - 1); i++) if (w.done[j * n + i] == 1 && w.whole(i, j)) { w.done[j * n + i] = 2; lay(w, i * w.piece, j * w.piece); }
    }
    private void lay(Wave w, int x, int z) {
        int n = w.piece; float[] of = w.country.of(x, z, n, w.bare), h = new float[4 * n * n]; for (int k = 0; k < n * n; k++) { h[4 * k] = of[2 * k] - w.bare; h[4 * k + 1] = of[2 * k + 1] - w.bare; w.level[(z + k / n) * w.side + x + k % n] = of[2 * k]; }
        upload(w.side == LARGE ? lands : land, x, z, n, n, w.side == LARGE ? w.layer - MOST : w.layer, h);
    }

    /** Whose ground the picture is told of: the front {@link #roll} told of last, and when it draws none, long after it, the one whose dust stands highest by the eye ({@link #tops}). */
    private @org.jetbrains.annotations.Nullable Wave ground;
    /** Where that lies ({@code land.glsl}): the burst, across, m; 1 / its map's width, 1/m; its layer in {@link #landOf}; the height it is told from, m. */
    float[] landAt(double at, float x, float z) {
        ground = shown; if (ground == null) { double most = 0; for (Wave w : waves) if (w.law.throwing()) { double t = tops(w.law, w.ageAt(at), Math.hypot(x - w.x, z - w.z)); if (t > most) { most = t; ground = w; } } }
        return ground == null ? new float[5] : new float[]{ground.x, ground.z, 1 / (2 * ground.outer), ground.side == LARGE ? ground.layer - MOST : ground.layer, ground.bare};
    }
    int landOf() { return ground == null || ground.side == LARGE ? lands : land; }

    /**
     * A wave's map before its first piece: bare ground as high as under the burst. Pieces come as the front does, but a cell astride the front asks for the ground at its far corners too ({@code swept}, wake.csh), and found there
     * what an earlier wave had left in the layer, or what the card's memory held before the engine was made.
     */
    private void blank(Wave w, float height) {
        w.bare = height; java.util.Arrays.fill(w.level, height); int ground = w.side == LARGE ? lands : land, at = w.side == LARGE ? w.layer - MOST : w.layer;
        if (org.lwjgl.opengl.GL.getCapabilities().glClearTexSubImage != 0) ARBClearTexture.glClearTexSubImage(ground, 0, 0, 0, at, w.side, w.side, 1, GL11C.GL_RGBA, GL11C.GL_FLOAT, new float[4]);
        else for (int j = 0; j < w.side; j += w.piece) upload(ground, 0, j, w.side, w.piece, at, new float[w.side * w.piece * 4]);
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

    /** The ground of one cell of a wave's map: its mean height without its towers, its lowest where that is far down, the height half of it lies under (of a street's cell the street, on a slope the middle), the dust a square metre of it gives, and the dust of the kind that gives most of it. */
    record Patch(float height, float low, float floor, float fine, float coarse, Dust kind) {}

    /** A cell is wider than a house: asked at one point, a lone house would give the dust of its cell's whole width, or none. Far off one point must do. */
    static Patch patch(MatterBlocks ground, Front law, float x, float z, float cell, double r) { return patch(ground, law, 0, Double.NaN, 0, null, x, z, cell, r, 0); }

    /**
     * The same for the wave of a burst at ({@code x0}, {@code z0}), of height {@code from} where it has a roof over it, else NaN: ground its air does not reach gives nothing, and of what lies on the ground
     * once it finds what others left ({@code share}, null: all of it). {@code open}: how far the wall there is spray over open water ({@link Wave#open}).
     */
    static Patch patch(MatterBlocks ground, Front law, float x0, double from, float z0, Swept.@org.jetbrains.annotations.Nullable Share share, float x, float z, float cell, double r, float open) {
        int n = ground.near(x, z) ? Math.clamp((int) Math.ceil(cell / HALF_HOUSE), 1, POINTS) : 1; Dust[] kinds = new Dust[n * n]; int[] times = new int[n * n]; boolean known = open <= 0 || ground.known(x, z); int met = 0; float[] heights = new float[n * n];
        for (int j = 0; j < n; j++) for (int i = 0; i < n; i++) {
            float px = x + ((i + .5f) / n - .5f) * cell, pz = z + ((j + .5f) / n - .5f) * cell; Dust d = ground.kind(px, pz); int k = 0;
            heights[j * n + i] = ground.height(px, pz); while (k < met && kinds[k] != d) k++;
            if (k == met) kinds[met++] = d;
            times[k]++;
        }
        java.util.Arrays.sort(heights); double height = 0; for (float h : heights) height += Math.min(h, heights[n * n / 2] + HOUSE) / (n * n);
        double fine = 0, coarse = 0, most = -1; Dust kind = kinds[0]; Boolean blown = Double.isNaN(from) ? Boolean.TRUE : null;
        for (int k = 0; k < met; k++) {
            Amounts a = law.lifted(kinds[k], r, 0, 1e9); double part = (double) times[k] / (n * n), f = (a.fine() + a.mist()) * part, c = a.coarse() * part, once = law.once(kinds[k]); boolean wet = law.water() != null && (kinds[k] == law.water().kind() || !known); if (wet) { f = f * (1 - open) + law.sprayed(r) * open * part; c *= 1 - open; }
            if (blown == null && f + c > 0) blown = ground.blown(x0, from, z0, x, (float) height, z);
            if (blown == Boolean.FALSE) f = c = 0;
            else if (share != null && once > 0 && a.fine() > 0) { double finds = share.take(ground, kinds[k], x, (float) height, z, cell, a.fine(), once) / a.fine(); if (finds < 1) { f *= finds; c *= finds; } }
            fine += f; coarse += c; if (f + c > most) { most = f + c; kind = kinds[k]; }
        }
        return new Patch((float) height, height - heights[0] > HOUSE ? heights[0] : (float) height, heights[(n * n - 1) / 2], (float) fine, (float) coarse, open > .5 && law.water() != null && (kind == law.water().kind() || !known) ? law.water().spray() : law.dust(kind));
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

    /** The dust of a front that throws comes after its wind and is filled up to its height by at most this part of the time the wind blows ({@code thrown.glsl}, {@code comes}, {@code filled}; est., with room). */
    private static final double LATE = .8;
    /** How long the wind behind it carries and whirls the air, in parts of that time ({@code hurl.csh}). */
    private static final double BLOWS = 3.2;

    /** Of the time its wind blows: so much after the front its dust is there all along it, for it comes in tongues and over a while (late, LASTS in thrown.glsl). Drawn before that the roll was cut out of cells that held nothing yet. */
    private static final double DUSTY = .17;

    /** The front that throws and whose edge is nearest to the eye in time, coming or gone by, at engine time {@code at}: its middle, how far the edge of its dust has run, m, its speed, m/s, its crest there, m, the ground there on the way to {@code x}, {@code z}, and 1 where another front has gone over that place before it and left its dust; null: none runs. */
    float @org.jetbrains.annotations.Nullable [] roll(double at, MatterBlocks ground, float x, float y, float z) {
        float[] of = null; double soonest = 0; Wave drawn = null; shown = null;
        for (Wave w : waves) { float[] one = w.law.throwing() ? roll(w, at, ground, x, y, z) : null; if (one == null) continue; double off = away(w.law, Math.hypot(x - w.x, z - w.z), w.ageAt(at)) / pace(w.rate); if (of == null || off < soonest) { of = one; soonest = off; drawn = w; } }
        shown = drawn; if (of != null) for (Wave w : waves) if (w != drawn && w.law.throwing() && trod(w.law, Math.hypot(x - w.x, z - w.z), w.ageAt(at))) of[6] = 1;
        return of;
    }

    /** How fast a front's clock goes for the eye. One that is held, for the game's time was set back, still shows a front as it ran: at a speed of nothing its face is not drawn, and the pale cells stood there till the clock went on. */
    static double pace(double rate) { return rate < .2 ? 1 : rate; }

    private @org.jetbrains.annotations.Nullable Wave shown;

    /**
     * How far the wall that {@link #roll} told of last, whose edge is {@code out} m from its burst, is spray: by {@link #SHOWN} ways out from it four numbers, at the edge and half of {@link Front.Water#keeps} and more behind it. Then those metres; 0: it is all of earth.
     */
    float[] sprays(float out) {
        float[] s = new float[4 * SHOWN + 1]; if (shown == null || shown.law.water() == null) return s; float apart = (float) shown.law.water().keeps() / 2, most = 0;
        for (int i = 0; i < SHOWN; i++) for (int k = 0; k < 4; k++) { double a = 2 * Math.PI * i / SHOWN, r = Math.max(out - k * apart, 0); most = Math.max(most, s[4 * i + k] = shown.open((float) (r * Math.cos(a)), (float) (r * Math.sin(a)))); }
        if (most > 0) s[4 * SHOWN] = apart; return s;
    }

    /** Whether a front of that age has gone over a place {@code off} m from its middle. */
    static boolean trod(Front law, double off, double age) { return off < law.outer() && age > law.passes(off); }

    /** Seconds of its own clock between a front of that age and its passing a place {@code off} m from its middle, coming or gone by. By its arrival, not by its speed of now: a front just born runs many times as fast. */
    static double away(Front law, double off, double age) { return Math.abs(law.passes(Math.min(off, law.outer())) - age); }

    /** Crest of 15 kt a quarter of the way out, m: the lumps of a burst up to that are of one size ({@code rolling.glsl}). */
    private static final double USUAL = 19;

    /** What the law of the bank asks the same for a whole picture ({@code SCALE}, {@code GREATER_}, {@code FROM_} in {@code rolling.glsl}): of a front {@link #roll} told of, for an eye at {@code x}, {@code z}. */
    static float[] scales(float[] roll, float x, float z) {
        double k = roll[4] / 25., root = Math.sqrt(roll[8]), g = Math.max(roll[8] / USUAL, 1), dx = x - roll[0], dz = z - roll[1], far = Math.hypot(dx, dz), by = Math.max(far, 1);
        return new float[]{(float) k, (float) (1 / k), (float) root, (float) g, (float) (1 / (root * Math.pow(g, .25))), (float) (root * Math.sqrt(g)), (float) (dx / by), (float) (dz / by), (float) far, 1 / roll[3]};
    }

    /**
     * How far the law still draws the bank for an eye {@code off} m from the burst, 0 to 1. While the front comes and goes by it does. Then the eye stands in dust the matter holds by the same law, and of the drawn bank it saw nothing more
     * than a ruled pale strip along the horizon, at twice the price of the picture. By the time its wind blows there: the dust of a greater burst takes longer to come to rest. {@code aloft}: how far the eye looks down on the dust from over it, 0 to 1 (as in {@code rolling.glsl}): it
     * sees the bank go, and in a second and a half the bright land before it turned dark; from there it goes four times as slowly.
     */
    static float holds(Front law, double off, double age, double aloft) {
        if (off >= law.outer()) return 1; double by = law.passes(off), rest = 1 + by - law.arrivalAt(off), x = Math.clamp((age - by - rest) / (1.5 * rest * (1 + 3 * aloft)), 0, 1); return (float) (1 - x * x * (3 - 2 * x));
    }

    static float holds(Front law, double off, double age) { return holds(law, off, age, 0); }

    /**
     * How far an eye at {@code y} is over the thin dust of a front, 0 to 1: from where it comes out of the dust on, {@link #OUT} crests over the land, whole from {@link #WHOLE}, and only where the {@code crest} at the eye's own place is low. Under a higher one the matter's own dust covers the land, and
     * the drawn bank beside it was a black hollow with pale flaps.
     */
    static double aloft(double y, double land, double crest) { return Double.isNaN(y) || crest <= 0 ? 0 : Math.clamp(((y - land) / crest - OUT) / (WHOLE - OUT), 0, 1) * Math.clamp((HIGH - crest) / (HIGH - LOW), 0, 1); }
    /** Crests, m, from which down such an eye keeps the drawn bank under it, whole at the lower (est., by how much dust a wall leaves: ten metres high about one optical depth). */
    private static final double HIGH = 15, LOW = 11, OUT = 1.1, WHOLE = 1.8;
    /** By so many metres it then counts as farther off ({@code FARTHER} in {@code rolling.glsl}): past the last of what the bank does otherwise by the eye. */
    private static final float FARTHER = 500;
    /** That of the front {@link #roll} told of last, for an eye there. */
    float away(float x, float y, float z) { return shown == null ? 0 : FARTHER * (float) aloft(shown, x, y, z); }
    /** The same of the front whose land {@link #landAt} told of last, for as long as its dust lies there: the drawn bank lets go long before. */
    float over(float x, float y, float z) { return ground == null || !ground.law.throwing() ? 0 : (float) aloft(ground, x, y, z); }
    private static double aloft(Wave of, float x, float y, float z) {
        double from = Math.hypot(x - of.x, z - of.z); if (from >= of.outer) return 0; int i = Math.clamp((int) ((x - of.x + of.outer) / of.cell), 0, of.side - 1), j = Math.clamp((int) ((z - of.z + of.outer) / of.cell), 0, of.side - 1); double crest = at(of.law, of.law.top(), from), aloft = aloft(y, of.land(i, j), crest);
        return aloft <= 0 ? 0 : aloft * gentle(of.country.floor, of.level, of.side, of.cell, (x - of.x + of.outer) / of.cell, (z - of.z + of.outer) / of.cell, crest);
    }

    /**
     * How far the land about a place of the map, in cells, is gentle to a layer {@code crest} m high, 0 to 1: by the share of it, the nearer the more, that stands out of that layer. Between hills the matter's own dust lies soft against the slopes; there the drawn bank
     * under a raised eye was a pale lake with a cut edge.
     */
    static double gentle(float[] floor, float[] level, int side, float cell, double x, double z, double crest) {
        double sum = 0, all = 0, far = ROUND / cell;
        for (int j = Math.max((int) (z - far), 0); j <= Math.min((int) (z + far), side - 1); j++) for (int i = Math.max((int) (x - far), 0); i <= Math.min((int) (x + far), side - 1); i++) {
            double u = 1 - (Math.pow(i + .5 - x, 2) + Math.pow(j + .5 - z, 2)) / (far * far); float h = floor[j * side + i]; if (u <= 0 || Float.isNaN(h)) continue;
            all += u; sum += u * Math.clamp((h - level[j * side + i]) / crest - .5, 0, 1);
        }
        double hills = all > 0 ? Math.clamp((sum / all - FEWEST) / (HILLY - FEWEST), 0, 1) : 0; return 1 - hills * hills * (3 - 2 * hills);
    }
    /** So far round, m, and from which share of hills on it is less gentle, and not at all (est.: low land with single ridges has up to .05 of them, hills of 50 m and more all over from .25 on). */
    private static final double ROUND = 300, FEWEST = .06, HILLY = .22;

    private static float @org.jetbrains.annotations.Nullable [] roll(Wave of, double at, MatterBlocks ground, float x, float y, float z) {
        float holds = holds(of.law, Math.hypot(x - of.x, z - of.z), of.ageAt(at), aloft(of, x, y, z)); if (holds <= 0) return null;
        if (of.ageAt(at) <= 0 || of.ageAt(at) >= of.law.arrival()[of.law.arrival().length - 1]) return null;
        double[] when = of.law.arrival(), r = of.law.r(); double age = of.ageAt(at); int i = 1; while (when[i] < age) i++; double v = (r[i] - r[i - 1]) / Math.max(when[i] - when[i - 1], 1e-6), out = r[i] - v * (when[i] - age); if (out <= r[0] || at(of.law, of.law.up(), out) <= 0) return null;
        double dx = x - of.x, dz = z - of.z, off = Math.max(Math.hypot(dx, dz), 1), f = Math.min(out / off, 1); return new float[]{of.x, of.z, (float) (out - DUSTY * v * at(of.law, of.law.duration(), out)), (float) (v * pace(of.rate)), (float) at(of.law, of.law.top(), out), ground.height((float) (of.x + dx * f), (float) (of.z + dz * f)), 0, (float) (.25 * of.law.outer()), (float) at(of.law, of.law.top(), .25 * of.law.outer()), holds};
    }

    /** Whether the ring of a front that throws is within {@code reach} m of a place between two engine times: it is there from the front's coming on for a part of its wind ({@code thrown.glsl}, {@code comes}). */
    boolean over(double from, double to, float x, float z, double reach) {
        for (Wave w : waves) if (w.law.throwing() && over(w.law, w.ageAt(from), w.ageAt(to), Math.hypot(x - w.x, z - w.z), reach)) return true; return false;
    }
    static boolean over(Front law, double from, double to, double off, double reach) {
        double near = Math.max(off - reach, 0), far = Math.min(off + reach, law.outer());
        return near < law.outer() && to >= at(law, law.arrival(), near) && from <= at(law, law.arrival(), far) + .3 * at(law, law.duration(), far);
    }

    /** Whether any front told of throws the air, now or later. */
    boolean throwing() { for (Wave w : waves) if (w.law.throwing()) return true; return false; }

    /** The level the dust of the front that comes to a place first, or came last, rests on there, m; NaN: none throws, or its level is not final there yet. */
    double level(double at, float x, float z) {
        double soonest = 0, level = Double.NaN;
        for (Wave w : waves) {
            int i = (int) Math.floor((x - w.x + w.outer) / w.cell), j = (int) Math.floor((z - w.z + w.outer) / w.cell);
            if (!w.law.throwing() || i < 0 || j < 0 || i >= w.side || j >= w.side || w.done[j / w.piece * (w.side / w.piece) + i / w.piece] != 2) continue;
            double off = away(w.law, Math.hypot(x - w.x, z - w.z), w.ageAt(at)); if (Double.isNaN(level) || off < soonest) { soonest = off; level = w.land(i, j); }
        }
        return level;
    }

    /** How high the dust of the fronts round a place ends, m over the ground, at engine time {@code at} ({@link #tops}); 0: none has come near. */
    float tops(double at, float x, float z) {
        double most = 0; for (Wave w : waves) if (w.law.throwing()) most = Math.max(most, tops(w.law, w.ageAt(at), Math.hypot(x - w.x, z - w.z)));
        return (float) most;
    }

    /** Within {@code NEAR} m of the edge that end begins to count; {@code LETS} s after it has passed the dust is let go, slowly. */
    private static final double NEAR = 900, LETS = 8;

    /** The crest a front has {@code off} m from its middle, once it is near: that of the place and not of where the front runs now, or it sank into the dust it had left behind; of two the higher, or the lower one cut the other's. */
    static double tops(Front law, double age, double off) {
        double[] r = law.r(); double there = Math.min(off, r[r.length - 2]); if (age < law.passes(Math.max(there - NEAR, 0))) return 0;
        return at(law, law.top(), there) * Math.exp(Math.clamp(age - law.passes(there) - LETS, 0, 60) / 4);
    }

    /** The highest crest of the fronts that throw and whose wind blows within {@code reach} m of a place at engine time {@code at}, m; 0: none is. */
    float crest(double at, float x, float z, float reach) {
        double most = 0; for (Wave w : waves) if (w.law.throwing()) most = Math.max(most, crest(w.law, w.ageAt(at), Math.hypot(x - w.x, z - w.z), reach));
        return (float) most;
    }
    static double crest(Front law, double age, double off, double reach) {
        return off - reach < law.outer() && age >= at(law, law.arrival(), Math.max(off - reach, 0)) && age <= law.passes(Math.min(off + reach, law.outer())) ? at(law, law.top(), off) : 0;
    }

    /** Whether at engine time {@code from} a front still throws the air somewhere ({@link Front#up}). */
    boolean throwing(double from) { for (Wave w : waves) if (w.law.throwing() && w.ageAt(from) < w.law.passes(w.law.outer()) + (BLOWS + LATE - 1) * w.law.duration()[w.law.duration().length - 1]) return true; return false; }

    /** Slower than this, m/s, a throw makes no lobes to see, and its dust gets the bricks of a layer. */
    private static final double THROWN = 8;

    /** Pieces of this step that have their bricks, and cells of the one after them: a frame's time was up, the rest comes in the next. */
    private int roomed, celled;

    /** How far the first front that throws the air has run by engine time {@code now}, m, and how fast it goes there, m/s; null: none. */
    double @org.jetbrains.annotations.Nullable [] running(double now) {
        for (Wave w : waves) if (w.law.throwing()) { double a = w.ageAt(now), out = reach(w.law, a); return new double[]{out, (out - reach(w.law, a - .1)) / .1}; }
        return null;
    }

    private static double reach(ua.zentix.matter.source.Front law, double age) {
        double[] when = law.arrival(), r = law.r(); if (age <= when[0]) return 0;
        for (int i = 1; i < r.length; i++) if (when[i] > age) return r[i - 1] + (r[i] - r[i - 1]) * (age - when[i - 1]) / Math.max(when[i] - when[i - 1], 1e-9);
        return r[r.length - 1];
    }

    /** Bricks for the dust lifted from {@code from} to {@code until}, engine time; false: {@code enough} ended it, and it is to be asked again. */
    boolean room(MatterEngine e, double from, double until, MatterBlocks ground, java.util.function.BooleanSupplier enough) {
        waves.removeIf(w -> { boolean over = w.ageAt(from) > w.law.end(); if (over) { taken[w.layer] = false; w.over = true; } return over; });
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
                if (a > w.ageAt(until) || a + (thrown ? 1 + LATE : 1) * at(w.law, w.law.duration(), r) < w.ageAt(from)) continue;
                // one patch may ask for many bricks, and each of them for the blocks where it is
                if (one && enough.getAsBoolean()) { roomed = n - 1; celled = c; return false; }
                one = true; float under = (float) Math.floor(w.map[k] / UNDER + .5f), y = w.map[k] - UNDER * under, top = w.map[k + 3] % 1000, depth = w.map[k + 1] + w.map[k + 2], over = thrown ? Math.max(w.land(i, j) - y, 0) : 0;
                e.roomAt(w.x + dx, y, w.z + dz, w.cell, top, depth, thrown, over); if (under > .5f * top) e.roomAt(w.x + dx, y - under, w.z + dz, w.cell, top, depth, thrown, over + (thrown ? under : 0));
                if (e.cramped()) { roomed = celled = 0; return true; }
            }
        }
        roomed = celled = 0; return true;
    }

    /** The noise the bank of a front has its heaps from. */
    int noise;

    void use(MatterGl.Program q, double from, double until) {
        MatterGl.read(9, noise); int n = 0;
        for (Wave w : waves) {
            place[4 * n] = w.x; place[4 * n + 1] = w.z; place[4 * n + 2] = w.outer; place[4 * n + 3] = w.layer;
            age[4 * n] = (float) (w.ageAt(from)); age[4 * n + 1] = (float) (w.ageAt(until)); age[4 * n + 2] = w.bare; n++;
        }
        GL20C.glUniform4fv(q.at("KIND"), kinds);
        GL20C.glUniform4fv(q.at("WAT"), place); GL20C.glUniform4fv(q.at("WAGE"), age); q.i("WAVES", n);
        int unit = 5; for (int t : new int[]{map, course, large}) MatterGl.reads(unit++, t); MatterGl.reads(13, land); MatterGl.reads(14, lands);
    }
}
