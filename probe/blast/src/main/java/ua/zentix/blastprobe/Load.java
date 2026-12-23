package ua.zentix.blastprobe;

import java.util.*;
import org.joml.Vector3f;
import ua.zentix.incoming.nuclear.model.*;

/**
 * What a charge on the ground does to blocks and bodies, knowing only its kilograms and place: the wave along sight lines (Kinney-Graham
 * pressure and impulse, Jarrett's curves), then the gases of a closed room (UFC 3-340-02). The laws are the mod's own classes.
 */
final class Load {
    /** A block the explosion broke: when, its speed in m/s, share of it that crumbles. */
    record Broken(int block, float at, float vx, float vy, float vz, float crushed) {}
    /** What reaches a body: seconds, share of its health, speed in m/s. */
    record Harm(double at, double share, Vector3f speed) {}

    /** Charge of an explosion of the game's {@code power}: TNT 19 kg, a creeper 8 kg. */
    static double kg(double power) { return .3 * power * power * power; }

    private static final Mat[] M = Mat.values();
    private static final int[][] N6 = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    private static final int ROOM = 1500;
    /** pressure a wall of it gives way at, psi */
    private static double psi(Mat m) { return switch (m) { case GLASS -> .8; case PLANKS -> 5; case LOG, ROOF -> 7; case STONE, CONCRETE -> 15; default -> 12; }; }
    /** kilograms on a square metre of it (est.) */
    private static double area(Mat m) { return switch (m) { case GLASS -> 15; case PLANKS -> 60; case ROOF -> 110; case LOG -> 150; default -> 450; }; }
    private static final float FASTEST = 28;

    final Sim s; final double w; final Vector3f c; final List<Broken> broken = new ArrayList<>(); double gasKpa; int room;
    private final double[] share; // of the wave left behind each broken block; -1 it stands

    Load(Sim s, double w, Vector3f at) {
        this.s = s; this.w = w; c = new Vector3f(at.x, Math.max(at.y, .4f), at.z); share = new double[s.n]; Arrays.fill(share, -1);
        Map<Integer, Broken> out = new HashMap<>(); Integer[] near = new Integer[s.n]; for (int i = 0; i < s.n; i++) near[i] = i;
        Arrays.sort(near, Comparator.comparingDouble(i -> mid(i).distanceSquared(c)));
        for (int i : near) {
            if (s.st[i] != Sim.STANDING && s.st[i] != Sim.RUBBLE) continue;
            Vector3f d = mid(i).sub(c); double r = Math.max(.6, d.length() - .5), left = clear(face(i), i); if (left <= 0) continue;
            Mat m = M[s.mat[i]]; double p = BlastModel.surfaceOverpressureKpa(r, w) * left / s.str(i), im = BlastModel.chemicalImpulse(r, w, true) * left / s.str(i), pc = BlastModel.kpa(psi(m));
            if (!BlastDamage.breaks(p, im, pc)) continue;
            share[i] = BlastDamage.passes(p, im, pc, true); d.normalize().mul((float) Math.min(FASTEST, reflected(p) * im / area(m)));
            out.put(i, new Broken(i, (float) BlastModel.chemicalArrivalSeconds(r, w, true), d.x, d.y + 1, d.z, r < BlastDamage.breakRange(pc, w) * .35 ? .85f : .3f));
        }
        gases(out); broken.addAll(out.values()); broken.sort(Comparator.comparingDouble(Broken::at));
    }
    private Vector3f mid(int i) { return new Vector3f(s.px[i] + .5f, s.py[i] + .5f, s.pz[i] + .5f); }
    /** The point of the block the wave meets first: seen past its neighbours in the same wall. */
    private Vector3f face(int i) { return new Vector3f(Math.clamp(c.x, s.px[i] + .02f, s.px[i] + .98f), Math.clamp(c.y, s.py[i] + .02f, s.py[i] + .98f), Math.clamp(c.z, s.pz[i] + .02f, s.pz[i] + .98f)); }
    private static double reflected(double kpa) { return 2 * (7 * BlastModel.P0 + 4 * kpa) / (7 * BlastModel.P0 + kpa); }

    /** Share of the wave that reaches the point past the blocks in the way ({@code but}: the block asked about). */
    private double clear(Vector3f to, int but) {
        Vector3f d = new Vector3f(to).sub(c); int n = Math.max(1, (int) Math.ceil(d.length() * 6)), last = -1; double left = 1;
        for (int k = 1; k < n; k++) {
            float f = k / (float) n; int g = s.at((int) Math.floor(c.x + d.x * f), (int) Math.floor(c.y + d.y * f), (int) Math.floor(c.z + d.z * f));
            if (g < 0 || g == but || g == last) continue; last = g; if (share[g] < 0) return 0; left *= share[g];
        }
        return left;
    }
    /**
     * The gases of a room press on every wall until they leave through its openings and glass; where they break into the next closed space
     * (an attic) they press there too, thinner, as long as before (est.).
     */
    private void gases(Map<Integer, Broken> out) {
        double sec = 0; Set<Integer> gone = new HashSet<>();
        for (int turn = 0; turn < 2; turn++) {
            Set<Integer> in = new HashSet<>(); ArrayDeque<int[]> q = new ArrayDeque<>(); Map<Integer, float[]> walls = new HashMap<>(); int[] o = {(int) c.x, (int) c.y, (int) c.z}; if (!inside(o)) return; q.add(o); in.add(key(o)); int open = 0;
            while (!q.isEmpty()) {
                int[] p = q.poll(); if (in.size() > ROOM) return;
                for (int[] d : N6) {
                    int[] x = {p[0] + d[0], p[1] + d[1], p[2] + d[2]}; if (x[1] < 0 || !s.in(x[0], x[1], x[2])) continue; int g = s.at(x[0], x[1], x[2]);
                    if (g < 0 || gone.contains(g)) { if (in.contains(key(x))) continue; if (inside(x)) { in.add(key(x)); q.add(x); } else open++; continue; }
                    float[] v = walls.computeIfAbsent(g, k -> new float[3]); for (int a = 0; a < 3; a++) v[a] += d[a];
                }
            }
            for (int g : walls.keySet()) if (M[s.mat[g]] == Mat.GLASS) open++;
            if (turn == 0) { sec = BlastDamage.ventSeconds(in.size(), open); if (!BlastDamage.holdsGas(in.size(), open)) return; }
            double kpa = BlastDamage.quasiStaticKpa(w, in.size()), late = (1 + turn) * 2 * Math.cbrt(in.size()) / BlastModel.SOUND_SPEED; if (turn == 0) { room = in.size(); gasKpa = kpa; }
            for (var e : walls.entrySet()) {
                int i = e.getKey(); Mat m = M[s.mat[i]]; Vector3f d = new Vector3f(e.getValue()); if (d.length() == 0) continue; d.normalize();
                if (!BlastDamage.breaks(kpa / s.str(i), kpa * 1000 * sec / s.str(i), BlastModel.kpa(psi(m)))) continue; gone.add(i);
                float v = (float) Math.min(FASTEST, Math.min(Math.sqrt(2 * kpa * 1000 / 1500), kpa * 1000 * sec / area(m))); Broken b = out.get(i);
                if (b == null) out.put(i, new Broken(i, (float) late, d.x * v, d.y * v, d.z * v, .15f));
                else { Vector3f u = new Vector3f(b.vx(), b.vy(), b.vz()).add(d.mul(v)); if (u.length() > FASTEST) u.normalize(FASTEST); out.put(i, new Broken(i, b.at(), u.x, u.y, u.z, b.crushed())); }
            }
        }
    }
    /** Under a roof and with a wall on three sides at least. */
    private boolean inside(int[] p) {
        int sides = 0; boolean roof = false;
        for (int[] d : N6) for (int k = 1; k < 24; k++) { int x = p[0] + d[0] * k, y = p[1] + d[1] * k, z = p[2] + d[2] * k; if (!s.in(x, y, z)) break; if (s.at(x, y, z) >= 0) { if (d[1] > 0) roof = true; else if (d[1] == 0) sides++; break; } }
        return roof && sides > 2;
    }
    private int key(int[] p) { return p[0] + s.nx * (p[2] + s.nz * p[1]); }

    /** Knockback over the law's: a small charge's wave lasts milliseconds and hardly moves a body (presentation). */
    private static final double KNOCK = 4;
    /** A body {@code width} wide standing with its middle at {@code at}; {@code fate} 0 to 1: its luck. */
    Harm harm(Vector3f at, double width, double fate) {
        Vector3f d = new Vector3f(at).sub(c); double r = Math.max(.6, d.length()), left = clear(at, -1); if (left <= 0) return null;
        double p = BlastModel.surfaceOverpressureKpa(r, w) * left, q = BlastModel.dynamicPressureKpa(p), e = BlastInjury.effectiveKpa(p, q, false, .5), phase = BlastModel.chemicalPhaseSeconds(r, w, true);
        var t = BlastInjury.thrown(p, BlastModel.windSpeed(p), phase, BlastInjury.HUMAN_DRAG_PER_KG * BlastInjury.HUMAN_WIDTH / width);
        double share = BlastInjury.lostShare(BlastInjury.any(BlastInjury.lungDeath(e), BlastInjury.impactDeath(t.peak())), BlastInjury.any(BlastInjury.lungInjury(e), BlastInjury.impactInjury(t.peak())), fate);
        d.y = Math.max(d.y, 0); d.normalize().mul((float) Math.min(16, KNOCK * t.peak())); d.y += (float) Math.min(5, KNOCK * t.peak() * .4);
        return new Harm(BlastModel.chemicalArrivalSeconds(r, w, true), share, d);
    }
}
