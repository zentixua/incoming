package ua.zentix.collapseprobe;

import java.util.*;
import java.util.concurrent.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Probe of building collapse in the game. Dedicated server: cost of N simultaneous collapses. Client: {@link Film}. */
@Mod("collapseprobe") public class P {
    static final String SCENE = System.getProperty("probe.scene", "tower"), MODE = System.getProperty("probe.mode", "film");
    static final int COPIES = Integer.getInteger("probe.copies", 1);
    static BlockState state(Mat m) {
        return (switch (m) {
            case BRICK -> Blocks.BRICKS; case CONCRETE -> Blocks.SMOOTH_STONE; case PLANKS -> Blocks.OAK_PLANKS; case LOG -> Blocks.OAK_LOG;
            case GLASS -> Blocks.GLASS; case STONE -> Blocks.STONE_BRICKS; case ROOF -> Blocks.DEEPSLATE_TILES;
        }).defaultBlockState();
    }
    /** what a rested piece becomes: mostly itself, some halves, so a pile is not a staircase of cubes */
    static BlockState rubble(Mat m, int v) {
        int h = (v * 0x9E3779B9) >>> 24;
        if (h < 80) switch (m) {
            case BRICK: return Blocks.BRICK_SLAB.defaultBlockState(); case CONCRETE: return Blocks.SMOOTH_STONE_SLAB.defaultBlockState();
            case STONE: return Blocks.STONE_BRICK_SLAB.defaultBlockState(); case PLANKS: return Blocks.OAK_SLAB.defaultBlockState();
            case ROOF: return Blocks.DEEPSLATE_TILE_SLAB.defaultBlockState(); default:
        }
        return h < 130 && m == Mat.STONE ? Blocks.COBBLESTONE.defaultBlockState() : state(m);
    }

    public P() { if (MODE.equals("bench")) NeoForge.EVENT_BUS.register(new Bench()); }

    /** The game loop of a real use: the model runs on its own threads, the server thread only applies the block changes. */
    static final class Bench {
        record Copy(Sim s, BlockPos o, Scenes.Scene sc, ArrayDeque<List<int[]>> out) {}
        final List<Copy> cs = new ArrayList<>(); int tick, late, changes; long start; double serverMax, simMax; Future<Long> job;
        final ExecutorService pool = Executors.newFixedThreadPool(2); final List<Double> server = new ArrayList<>(), sim = new ArrayList<>(); int bodiesMax;
        @SubscribeEvent public void tick(ServerTickEvent.Pre e) throws Exception {
            var l = e.getServer().overworld(); tick++;
            if (tick == 20) {
                Sim.load(SimTest.lib()); var sc = Scenes.get(SCENE);
                for (int c = 0; c < COPIES; c++) {
                    BlockPos o = new BlockPos((c % 4) * 96, -60, (c / 4) * 96);
                    for (int x = -1; x <= sc.nx() / 16 + 1; x++) for (int z = -1; z <= sc.nz() / 16 + 1; z++) l.setChunkForced((o.getX() >> 4) + x, (o.getZ() >> 4) + z, true);
                    cs.add(new Copy(new Sim(sc.nx(), sc.ny(), sc.nz(), sc.vox(), 7 + c, 1), o, sc, new ArrayDeque<>()));
                }
            }
            if (tick == 100) for (var c : cs) for (int i = 0; i < c.s.n; i++) l.setBlock(c.o.offset(c.s.px[i], c.s.py[i], c.s.pz[i]), state(Mat.values()[c.s.mat[i]]), 2 | 16);
            if (tick == 300) for (var c : cs) c.s.blast(c.sc.hits()[0]);
            if (tick < 300) return;
            long a = System.nanoTime();
            if (job != null && !job.isDone()) { late++; return; }
            if (job != null) {
                sim.add(job.get() / 1e6); int b = 0;
                for (var c : cs) {
                    b += c.s.bodies.size(); var s = c.s; changes += s.removed.size() + s.placed.size();
                    for (int[] r : s.removed) l.setBlock(c.o.offset(r[1], r[2], r[3]), Blocks.AIR.defaultBlockState(), 2 | 16);
                    for (int[] r : s.placed) if (s.at(r[1], r[2], r[3]) == r[0]) l.setBlock(c.o.offset(r[1], r[2], r[3]), rubble(Mat.values()[s.mat[r[0]]], r[0]), 2 | 16);
                    s.removed.clear(); s.placed.clear(); s.crumbs.clear(); s.dust.clear(); s.gone.clear();
                }
                bodiesMax = Math.max(bodiesMax, b); server.add((System.nanoTime() - a) / 1e6);
            }
            job = pool.submit(() -> {
                long t = System.nanoTime(); var half = pool.submit(() -> run(0)); run(1); half.get(); return System.nanoTime() - t;
            });
            if (tick >= 300 + 20 * 12) {
                System.out.printf("BENCH %s x%d: server thread ms/tick avg %.2f max %.2f; model ms/tick avg %.1f p95 %.1f max %.1f; late ticks %d; changes %d; most pieces %d%n",
                        SCENE, COPIES, avg(server), max(server), avg(sim), p95(sim), max(sim), late, changes, bodiesMax);
                System.out.flush(); Runtime.getRuntime().halt(0);
            }
        }
        private Void run(int half) { for (int i = half; i < cs.size(); i += 2) for (int k = 0; k < 3; k++) cs.get(i).s.step(); return null; }
        static double avg(List<Double> l) { return l.stream().mapToDouble(d -> d).average().orElse(0); }
        static double max(List<Double> l) { return l.stream().mapToDouble(d -> d).max().orElse(0); }
        static double p95(List<Double> l) { var s = l.stream().sorted().toList(); return s.isEmpty() ? 0 : s.get((int) (s.size() * .95)); }
    }
}
