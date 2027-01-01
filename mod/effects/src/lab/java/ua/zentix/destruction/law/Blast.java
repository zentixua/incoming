package ua.zentix.destruction.law;

import java.util.Arrays;
import ua.zentix.base.api.Shock;

/**
 * A STAND-IN for the front and the gas, which are others' work: enough to give the solid a push on each block that hangs on nothing but the building and the charge, turns with it and grows with the charge.
 * The front goes round corners by the shortest way through the air, 26 ways a block; where a block breaks it goes on with the share {@link EvenBreak} lets by. The gas fills the room, a space between doorways under a
 * roof, as {@code blast/law/Room.pressure} has it, and leaves by what was open and by the panes; the next rooms get their doorway's share of it. A plate is judged once, as it was built, by the greater of the two.
 */
final class Blast {
    private static final int M = 6, FAR = Integer.MAX_VALUE / 2;
    final boolean[] broken;
    final Stand.Push px, pz;
    private final int x0, y0, z0, w, h, d;
    private final Cells c;
    private final boolean[] solid, roofed;
    private final int[] dist;
    private final double[] share;

    Blast(Stand b, Cells c, double kg, int cx, int cy, int cz) {
        this.c = c;
        broken = new boolean[b.n];
        px = new Stand.Push(b.n, true, true);
        pz = new Stand.Push(b.n, false, true);
        int ax = cx, ay = cy, az = cz, bx = cx, by = cy, bz = cz;
        for (int i = 0; i < b.n; i++) {
            ax = Math.min(ax, b.x[i]); bx = Math.max(bx, b.x[i]);
            ay = Math.min(ay, b.y[i]); by = Math.max(by, b.y[i]);
            az = Math.min(az, b.z[i]); bz = Math.max(bz, b.z[i]);
        }
        x0 = ax - M; y0 = ay - 1; z0 = az - M;
        w = bx - ax + 2 * M + 1; h = by - ay + M + 2; d = bz - az + 2 * M + 1;
        int all = w * h * d;
        solid = new boolean[all];
        roofed = new boolean[all];
        for (int z = 0; z < d; z++) for (int x = 0; x < w; x++) {
            boolean under = false;
            for (int y = h - 1; y >= 0; y--) {
                int q = x + w * (z + d * y);
                solid[q] = c.at(x + x0, y + y0, z + z0).solid();
                roofed[q] = under;
                under |= solid[q];
            }
        }
        dist = new int[all];
        share = new double[all];
        front(b, kg, cx, cy, cz);
        gas(b, kg, cx, cy, cz);
    }

    private static final int[] DX = {1, -1, 0, 0, 0, 0}, DY = {0, 0, 1, -1, 0, 0}, DZ = {0, 0, 0, 0, 1, -1};

    private int q(int x, int y, int z) { return x + w * (z + d * y); }

    private boolean in(int x, int y, int z) { return x >= 0 && y >= 0 && z >= 0 && x < w && y < h && z < d; }

    private void front(Stand b, double kg, int cx, int cy, int cz) {
        Arrays.fill(dist, FAR);
        int ox = cx - x0, oy = cy - y0, oz = cz - z0;
        java.util.PriorityQueue<long[]> line = new java.util.PriorityQueue<>((p, r) -> Long.compare(p[0], r[0]));
        // the same for everybody who is as far: first all of one length are known, then they go on
        dist[q(ox, oy, oz)] = 0;
        share[q(ox, oy, oz)] = 1;
        line.add(new long[]{0, ox, oy, oz});
        boolean[] through = new boolean[solid.length];
        // gone out when it would break no pane
        double reach = 30 * Math.cbrt(kg) * 1000;
        while (!line.isEmpty()) {
            long[] e = line.poll();
            int x = (int) e[1], y = (int) e[2], z = (int) e[3], at = q(x, y, z);
            if (e[0] != dist[at] || e[0] > reach || through[at]) continue;
            through[at] = true;
            double vx = x - ox, vy = y - oy, vz = z - oz;
            for (int k = 0; k < 6; k++) {
                int nx = x + DX[k], ny = y + DY[k], nz = z + DZ[k];
                if (!in(nx, ny, nz) || !solid[q(nx, ny, nz)]) continue;
                int i = b.at(nx + x0, ny + y0, nz + z0);
                if (i < 0) continue;
                double tx = vx + DX[k] * .5, ty = vy + DY[k] * .5, tz = vz + DZ[k] * .5, straight = Math.sqrt(tx * tx + ty * ty + tz * tz), way = dist[at] / 1000. + .5;
                // as near as by steps through empty air: nothing stands between; else it has come round a corner and goes along the face
                int la = Math.abs(x - ox), lb = Math.abs(y - oy), lc = Math.abs(z - oz), long3 = Math.min(la, Math.min(lb, lc)), long1 = Math.max(la, Math.max(lb, lc)), long2 = la + lb + lc - long1 - long3;
                boolean sees = dist[at] == 1732 * long3 + 1414 * (long2 - long3) + 1000 * (long1 - long2);
                double r = sees ? straight : way, p = Shock.peak(r, kg) * share[at], im = Shock.impulse(r, kg) * share[at];
                double cos = sees ? Math.max(0, tx * DX[k] + ty * DY[k] + tz * DZ[k]) / straight : 0, on = EvenBreak.onFace(p, cos);
                long a = EvenBreak.press(c, nx + x0, ny + y0, nz + z0, on, im * on / p, k);
                if (!hit(b, i, k, on, im * on / p, a)) continue;
                int to = q(nx, ny, nz);
                double goes = share[at] * EvenBreak.impulseShare(a);
                if (goes > .02) relax(line, to, nx, ny, nz, dist[at] + 1000, goes);
            }
            for (int mx = -1; mx <= 1; mx++) for (int my = -1; my <= 1; my++) for (int mz = -1; mz <= 1; mz++) {
                int nx = x + mx, ny = y + my, nz = z + mz, l = Math.abs(mx) + Math.abs(my) + Math.abs(mz);
                if (l == 0 || !in(nx, ny, nz) || solid[q(nx, ny, nz)]) continue;
                if (l > 1 && (solid[q(nx, y, z)] || solid[q(x, ny, z)] || solid[q(x, y, nz)])) continue;
                relax(line, q(nx, ny, nz), nx, ny, nz, dist[at] + (l == 1 ? 1000 : l == 2 ? 1414 : 1732), share[at]);
            }
        }
    }

    private void relax(java.util.PriorityQueue<long[]> line, int to, int x, int y, int z, int l, double s) {
        if (l < dist[to]) {
            dist[to] = l;
            share[to] = s;
            line.add(new long[]{l, x, y, z});
        } else if (l == dist[to]) share[to] = Math.max(share[to], s);
    }

    /** Writes down what presses a block, the greatest each way, and whether its plate breaks. */
    private boolean hit(Stand b, int i, int k, double p, double im, long a) {
        if (EvenBreak.breaks(a)) {
            broken[i] = true;
            double passes = bore(c, b.x[i], b.y[i], b.z[i], p, im, k);
            p *= passes;
            im *= passes;
        }
        if (k < 2) add(px, i, k == 0 ? 1 : -1, p, im);
        if (k > 3) add(pz, i, k == 4 ? 1 : -1, p, im);
        return EvenBreak.breaks(a);
    }

    /** Share of a push that a plate would have borne: what it passes on to what holds it before it breaks, however great the push. */
    static double bore(Cells c, int x, int y, int z, double p, double im, int way) {
        double lo = 0, hi = 1;
        for (int k = 0; k < 20; k++) {
            double mid = (lo + hi) / 2;
            if (EvenBreak.breaks(EvenBreak.press(c, x, y, z, p * mid, im * mid, way))) hi = mid;
            else lo = mid;
        }
        return lo;
    }

    private static void add(Stand.Push to, int i, int s, double p, double im) {
        // both sides of a wall are pressed on: what is left of it
        to.force[i] += s * Math.round(p);
        to.blow[i] += s * Math.round(im);
    }

    private void gas(Stand b, double kg, int cx, int cy, int cz) {
        int start = q(cx - x0, cy - y0, cz - z0);
        if (!roofed[start]) return;
        int[] room = new int[solid.length];
        double[] has = new double[]{0, kg};
        int rooms = 1;
        int[] seeds = {start};
        room[start] = 1;
        for (int hop = 0; hop < 4 && seeds.length > 0; hop++) {
            java.util.ArrayList<Integer> next = new java.util.ArrayList<>();
            java.util.ArrayList<double[]> gets = new java.util.ArrayList<>();
            int before = rooms;
            for (int seed : seeds) {
                int id = room[seed];
                if (has[id] <= 0) continue;
                java.util.ArrayList<Integer> cells = new java.util.ArrayList<>(), doors = new java.util.ArrayList<>();
                cells.add(seed);
                double out = 0, panes = 0;
                for (int k = 0; k < cells.size(); k++) {
                    int at = cells.get(k), x = at % w, z = at / w % d, y = at / w / d;
                    for (int s = 0; s < 6; s++) {
                        int nx = x + DX[s], ny = y + DY[s], nz = z + DZ[s];
                        if (!in(nx, ny, nz)) { out++; continue; }
                        int to = q(nx, ny, nz);
                        if (solid[to]) {
                            if (c.at(nx + x0, ny + y0, nz + z0).form() == Stuff.Form.PANE) panes++;
                            continue;
                        }
                        if (!roofed[to]) { out++; continue; }
                        if (room[to] == id || room[to] > 0 && room[to] <= before && !doorway(nx, ny, nz)) continue;
                        if (doorway(nx, ny, nz) && at != seed) { doors.add(to * 8 + s); continue; }
                        room[to] = id;
                        cells.add(to);
                    }
                }
                double volume = cells.size(), vents = out + doors.size() + panes, p = Math.min(2.25e6 * Math.pow(has[id] / volume, .72), .4 * 15e6 * has[id] / volume);
                double lasts = Math.min(.3, volume / (.6 * 340 * Math.max(.5, vents))), im = p * lasts;
                java.util.TreeSet<Integer> went = new java.util.TreeSet<>();
                for (int at : cells) {
                    int x = at % w, z = at / w % d, y = at / w / d;
                    for (int s = 0; s < 6; s++) {
                        int i = b.at(x + DX[s] + x0, y + DY[s] + y0, z + DZ[s] + z0);
                        if (i < 0 || !solid[q(x + DX[s], y + DY[s], z + DZ[s])]) continue;
                        if (hit(b, i, s, p, im, EvenBreak.press(c, x + DX[s] + x0, y + DY[s] + y0, z + DZ[s] + z0, p, im, s))) went.add(q(x + DX[s], y + DY[s], z + DZ[s]));
                    }
                }
                // what the plates that went have laid bare, a post in a corner, is pressed on for as long as the gas takes to leave by all that is open now
                double then = p * Math.min(lasts, volume / (.6 * 340 * Math.max(.5, vents + went.size())));
                // and by itself, without them
                Cells bare = (ux, uy, uz) -> in(ux - x0, uy - y0, uz - z0) && went.contains(q(ux - x0, uy - y0, uz - z0)) ? Stuff.AIR : c.at(ux, uy, uz);
                for (int at : went) {
                    int x = at % w, z = at / w % d, y = at / w / d;
                    for (int s = 0; s < 6; s++) {
                        int nx = x + DX[s], ny = y + DY[s], nz = z + DZ[s];
                        if (!in(nx, ny, nz) || !solid[q(nx, ny, nz)] || went.contains(q(nx, ny, nz))) continue;
                        int i = b.at(nx + x0, ny + y0, nz + z0);
                        if (i >= 0) hit(b, i, s, p, then, EvenBreak.press(bare, nx + x0, ny + y0, nz + z0, p, then, s));
                    }
                }
                for (int e : doors) {
                    int s = e & 7, at = e >> 3, x = at % w, z = at / w % d, y = at / w / d;
                    while (in(x, y, z) && !solid[q(x, y, z)] && doorway(x, y, z)) { x += DX[s]; y += DY[s]; z += DZ[s]; }
                    if (!in(x, y, z) || solid[q(x, y, z)] || !roofed[q(x, y, z)]) continue;
                    next.add(q(x, y, z));
                    gets.add(new double[]{has[id] / vents});
                }
            }
            // rooms this hop leads to, each with the sum of what comes in
            java.util.ArrayList<Integer> fresh = new java.util.ArrayList<>();
            for (int k = 0; k < next.size(); k++) {
                int to = next.get(k);
                if (room[to] > 0 && room[to] <= before) continue;
                if (room[to] == 0) {
                    rooms++;
                    has = Arrays.copyOf(has, rooms + 1);
                    room[to] = rooms;
                    fresh.add(to);
                    java.util.ArrayDeque<Integer> f = new java.util.ArrayDeque<>();
                    java.util.HashSet<Integer> seen = new java.util.HashSet<>();
                    f.add(to);
                    seen.add(to);
                    // which of the other ways in lead to the same room
                    while (!f.isEmpty()) {
                        int at = f.poll(), x = at % w, z = at / w % d, y = at / w / d;
                        for (int s = 0; s < 6; s++) {
                            int nx = x + DX[s], ny = y + DY[s], nz = z + DZ[s];
                            if (!in(nx, ny, nz)) continue;
                            int o = q(nx, ny, nz);
                            if (solid[o] || !roofed[o] || doorway(nx, ny, nz) || !seen.add(o)) continue;
                            f.add(o);
                        }
                    }
                    for (int j = k; j < next.size(); j++) if (seen.contains(next.get(j))) {
                        has[rooms] += gets.get(j)[0];
                        if (next.get(j) != to) next.set(j, to);
                        gets.get(j)[0] = 0;
                    }
                }
            }
            seeds = fresh.stream().mapToInt(v -> v).toArray();
        }
    }

    /** Air between two blocks to its sides: a door, a narrow way. */
    private boolean doorway(int x, int y, int z) {
        return x > 0 && x < w - 1 && solid[q(x - 1, y, z)] && solid[q(x + 1, y, z)] || z > 0 && z < d - 1 && solid[q(x, y, z - 1)] && solid[q(x, y, z + 1)];
    }
}
