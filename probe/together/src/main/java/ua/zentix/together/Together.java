package ua.zentix.together;

import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import ua.zentix.collapseprobe.Sim;
import ua.zentix.together.blast.Burst;

/** All parts at once: TNT in a wooden house. Client: {@link Film}. Dedicated server: what N such houses cost. */
@Mod("together") public final class Together {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("together", "scene");
    static final int COPIES = Integer.getInteger("probe.copies", 1);
    static void model() { Sim.load(Path.of(System.getProperty("probe.jolt"))); }

    public Together() { if (FMLEnvironment.dist == Dist.DEDICATED_SERVER) NeoForge.EVENT_BUS.register(new Bench()); }

    /** As in play: falling is counted on two threads beside the server's, which asks, burns and writes blocks. */
    static final class Bench {
        private static final int BOOM = 300, SECONDS = 30;
        private final List<Site> sites = new ArrayList<>(); private int tick, late, pieces, burning; private Future<Long> job; private final ExecutorService pool = Executors.newFixedThreadPool(2);
        private final List<Double> server = new ArrayList<>(), model = new ArrayList<>(), fire = new ArrayList<>(), whole = new ArrayList<>(); private double burst; private long began;

        @SubscribeEvent public void end(ServerTickEvent.Post e) { if (tick > BOOM) whole.add((System.nanoTime() - began) / 1e6); }
        @SubscribeEvent public void tick(ServerTickEvent.Pre e) throws Exception {
            began = System.nanoTime(); var l = e.getServer().overworld(); tick++;
            if (tick == 20) { model(); for (int c = 0; c < COPIES; c++) for (int x = -3; x <= 4; x++) for (int z = -3; z <= 4; z++) l.setChunkForced((at(c).getX() >> 4) + x, (at(c).getZ() >> 4) + z, true); }
            if (tick == 100) for (int c = 0; c < COPIES; c++) House.build(l, at(c));
            if (tick == 200) for (int c = 0; c < COPIES; c++) sites.add(new Site(l, House.box(at(c)), 7 + c, 1));
            if (tick == BOOM) { long a = System.nanoTime(); for (int c = 0; c < COPIES; c++) sites.get(c).detonate(House.TNT.add(net.minecraft.world.phys.Vec3.atLowerCornerOf(at(c))), Burst.kg(4)); burst = (System.nanoTime() - a) / 1e6; }
            if (tick < BOOM) return;
            long a = System.nanoTime();
            if (job != null && !job.isDone()) { late++; return; }
            if (job != null) { model.add(job.get() / 1e6); int n = 0; for (Site s : sites) { n += s.wreck.sim.bodies.size(); s.apply(); s.wreck.sim.crumbs.clear(); s.wreck.sim.dust.clear(); } pieces = Math.max(pieces, n); }
            long b = System.nanoTime(); int f = 0; for (Site s : sites) { s.running.tick(); f += s.blaze.burning(); } burning = Math.max(burning, f); fire.add((System.nanoTime() - b) / 1e6); server.add((System.nanoTime() - a) / 1e6);
            job = pool.submit(() -> { long t = System.nanoTime(); var half = pool.submit(() -> run(0)); run(1); half.get(); return System.nanoTime() - t; });
            if (tick < BOOM + 20 * SECONDS) return;
            int changes = sites.stream().mapToInt(s -> s.writer.changes).sum(), broken = sites.stream().mapToInt(s -> s.burst.broken).sum();
            System.out.printf(Locale.ROOT, "BENCH %d houses, %d s: blast %.1f ms once (%d blocks broken); parts on the server thread ms/tick avg %.2f p95 %.2f max %.2f (fire avg %.2f); whole server tick avg %.2f p95 %.2f max %.2f; falling beside it ms/tick avg %.1f p95 %.1f max %.1f; late ticks %d; block changes %d; most pieces %d; most burning blocks %d%n",
                    COPIES, SECONDS, burst, broken, avg(server), p95(server), max(server), avg(fire), avg(whole), p95(whole), max(whole), avg(model), p95(model), max(model), late, changes, pieces, burning);
            System.out.flush(); Runtime.getRuntime().halt(0);
        }
        private static BlockPos at(int c) { return new BlockPos((c % 4) * 96, -60, (c / 4) * 96); }
        private Void run(int half) { for (int i = half; i < sites.size(); i += 2) for (int k = 0; k < 3; k++) sites.get(i).model(); return null; }
        private static double avg(List<Double> l) { return l.stream().mapToDouble(d -> d).average().orElse(0); }
        private static double max(List<Double> l) { return l.stream().mapToDouble(d -> d).max().orElse(0); }
        private static double p95(List<Double> l) { var s = l.stream().sorted().toList(); return s.isEmpty() ? 0 : s.get((int) (s.size() * .95)); }
    }
}
