package ua.zentix.destruction.law;

import swift.Sweep;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/**
 * Many charges of one tick in different places of the town, every other one in a house: one building is worked once, under all fronts that reach it, with the gas of those that are in it. A front is worked as far as it can still
 * break a pane. Order of work and measure of lateness as in {@link Burst}.
 */
final class Salvo {
    /** kg each, how many, player's x and z, threads, orders (doubt, near)... */
    public static void main(String[] a) throws Exception {
        Solid.strength = Double.parseDouble(System.getProperty("strength", ".4"));
        double kg = Double.parseDouble(a[0]), px = Double.parseDouble(a[2]), pz = Double.parseDouble(a[3]);
        int many = Integer.parseInt(a[1]), threads = Integer.parseInt(a[4]);
        Ward w = new Ward(Integer.getInteger("half", 200), 24, 0, 1, 319);
        for (Ward.House h : w.houses) Rest.know(h);
        run(w, kg, Math.min(many, 24), px, pz, 4, "doubt", 9);
        run(w, kg, Math.min(many, 24), px, pz, 4, "doubt", 8);
        for (int k = 5; k < a.length; k++) System.out.println(run(w, kg, many, px, pz, threads, a[k], Integer.getInteger("salvo", 7)));
    }

    static List<int[]> places(Ward w, int many, long seed) {
        Random r = new Random(seed);
        List<int[]> l = new ArrayList<>();
        while (l.size() < many) {
            Ward.House h = w.houses.get(r.nextInt(w.houses.size()));
            int x, y = 1 + (r.nextInt(3) == 0 ? 5 : 0), z;
            if (l.size() % 2 == 0) { x = h.x() + 1 + r.nextInt(h.wide() - 2); z = h.z() + 1 + r.nextInt(h.deep() - 2); } else { y = 1; x = h.x() - 3 + r.nextInt(h.wide() + 6); z = h.z() - 1 - r.nextInt(4); }
            if (!w.at(x, y, z).solid()) l.add(new int[]{x, y, z});
        }
        return l;
    }

    static String run(Ward w, double kg, int many, double px, double pz, int threads, String order, long seed) throws Exception {
        List<int[]> at = places(w, many, seed);
        Sweep.Wave wave = Sweep.Wave.tnt(kg);
        int reach = Math.max(Integer.getInteger("reach", 0), Sweep.reach(wave, true));
        long start = System.nanoTime();
        int[] faint = Sweep.faint(wave);
        float[] arrives = Plot.arrivals(wave, reach + 64);
        ConcurrentLinkedQueue<float[]> lost = new ConcurrentLinkedQueue<>();
        AtomicLong fronts = new AtomicLong(), opening = new AtomicLong(), solid = new AtomicLong(), airs = new AtomicLong();
        Plot.Charge[] charges = new Plot.Charge[many];
        class House implements Comparable<House> { Ward.House h; double far, key; Plot p; final List<Integer> by = new ArrayList<>(); final AtomicInteger wait = new AtomicInteger(); int charge = -1; public int compareTo(House o) { return Double.compare(key, o.key); } }
        List<House> houses = new ArrayList<>();
        for (Ward.House h : w.houses) { House j = new House(); j.h = h; j.far = Math.hypot(Math.max(0, Math.max(h.x() - px, px - h.x() - h.wide())), Math.max(0, Math.max(h.z() - pz, pz - h.z() - h.deep()))); j.key = j.far < 64 ? 0 : 20 + (j.far - 64) / 32; houses.add(j); }
        PriorityBlockingQueue<House> queue = new PriorityBlockingQueue<>();
        AtomicInteger open = new AtomicInteger(houses.size());
        for (int k = 0; k < many; k++) { int[] c = at.get(k); double key = 99; for (House j : houses) if (touches(j.h, c, reach)) { j.by.add(k); j.wait.incrementAndGet(); key = Math.min(key, j.key); } House f = new House(); f.charge = k; f.key = key - 1; queue.add(f); }
        for (House j : houses) if (j.by.isEmpty()) open.decrementAndGet();
        AtomicInteger touched = new AtomicInteger();
        double[] done = new double[2];
        AtomicInteger near = new AtomicInteger((int) houses.stream().filter(j -> j.far < 64 && !j.by.isEmpty()).count());
        Map<Integer, Plot> plots = new ConcurrentHashMap<>();
        Thread[] t = new Thread[threads];
        for (int k = 0; k < threads; k++) (t[k] = new Thread(() -> {
            while (open.get() > 0) {
                House j = queue.poll();
                if (j == null) { Thread.onSpinWait(); continue; }
                if (j.charge >= 0) {
                    long z = System.nanoTime();
                    int[] c = at.get(j.charge);
                    Sweep f = new Sweep(w, c[0], c[1], c[2], wave, Math.min(reach, 64));
                    if (!Boolean.getBoolean("whole")) f.faint = faint;
                    Map<Long, Float> panes = new HashMap<>();
                    f.field((x, y, v, r) -> { Stuff q = w.at(x, y, v); if (q == Stuffs.GLASS || !q.solid()) panes.merge(Town.key(x, y, v), r, Math::min); });
                    charges[j.charge] = new Plot.Charge(kg, c[0], c[1], c[2], f, wave, arrives, Boolean.getBoolean("boxes") ? null : panes);
                    fronts.addAndGet(System.nanoTime() - z);
                    for (House h : houses) if (h.by.contains(j.charge) && h.wait.decrementAndGet() == 0) queue.add(h);
                    continue;
                }
                if (j.p == null) {
                    long z = System.nanoTime();
                    List<Plot.Charge> l = new ArrayList<>();
                    for (int c : j.by) if (touches(j.h, at.get(c), Math.min(reach, charges[c].f().ended))) l.add(charges[c]);
                    if (l.isEmpty()) { open.decrementAndGet(); if (j.far < 64 && near.decrementAndGet() == 0) done[0] = (System.nanoTime() - start) / 1e9; continue; }
                    touched.incrementAndGet();
                    j.p = new Plot(j.h, l, true);
                    plots.put(j.h.id(), j.p);
                    opening.addAndGet(System.nanoTime() - z);
                } else {
                    Plot p = j.p;
                    int was = p.many;
                    double to = p.t + .01;
                    while (!p.done && (p.t < to || order.equals("near"))) p.step();
                    float now = (float) ((System.nanoTime() - start) / 1e9);
                    for (int i = was; i < p.many; i++) { int b = p.lost[i]; lost.add(new float[]{p.when[i], now, (float) Math.hypot(j.h.x() + p.s.x[b] - px, j.h.z() + p.s.z[b] - pz)}); }
                }
                Plot p = j.p;
                if (p.done) { open.decrementAndGet(); solid.addAndGet(p.ns - p.nsAir); airs.addAndGet(p.nsAir); if (j.far < 64 && near.decrementAndGet() == 0) done[0] = (System.nanoTime() - start) / 1e9; continue; }
                if (order.equals("doubt")) j.key = p.begins + p.t + (j.far < 64 ? 0 : 20 + (j.far - 64) / 32) + Math.min(2, 6 * Math.max(0, p.t - p.last - .02));
                queue.add(j);
            }
        })).start();
        for (Thread x : t) x.join();
        done[1] = (System.nanoTime() - start) / 1e9;
        List<Double> n = new ArrayList<>(), f = new ArrayList<>();
        for (float[] b : lost) (b[2] < 64 ? n : f).add(b[1] - (double) b[0]);
        Collections.sort(n); Collections.sort(f);
        List<Double> wr = Burst.written(new ArrayList<>(lost), 64);
        long sum = 0;
        for (int id : new TreeSet<>(plots.keySet())) { Plot p = plots.get(id); for (int i = 0; i < p.many; i++) sum = sum * 1000003 + p.lost[i] * 31L + Float.floatToIntBits(p.when[i]); }
        return String.format(Locale.ROOT, "%d x %.0f kg, %-5s %d threads: %d houses touched; within 64 m of the player %d blocks: late by %.2f s in the middle, %.2f for nine in ten, %.2f for 99 in 100, %.2f at most (written at ticks: %.2f, %.2f, %.2f); farther off %d: %.1f, %.1f, %.1f; near ones at rest %.1f s, all %.1f; threads: fronts %.1f s, opening %.1f, air %.1f, solid %.1f; ruin %016x",
            many, kg, order, threads, touched.get(), n.size(), Burst.of(n, .5), Burst.of(n, .9), Burst.of(n, .99), Burst.of(n, 1), Burst.of(wr, .5), Burst.of(wr, .9), Burst.of(wr, 1), f.size(), Burst.of(f, .5), Burst.of(f, .9), Burst.of(f, 1), done[0], done[1], fronts.get() / 1e9, opening.get() / 1e9, airs.get() / 1e9, solid.get() / 1e9, sum);
    }

    private static boolean touches(Ward.House h, int[] c, int reach) {
        return Math.hypot(Math.max(0, Math.max(h.x() - c[0], c[0] - h.x() - h.wide() + 1)), Math.max(0, Math.max(h.z() - c[2], c[2] - h.z() - h.deep() + 1))) <= reach;
    }
}
