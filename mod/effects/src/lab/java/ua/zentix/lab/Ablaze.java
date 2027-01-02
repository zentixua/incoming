package ua.zentix.lab;

import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadInfo;
import java.lang.management.ThreadMXBean;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPOutputStream;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import ua.zentix.base.Base;
import ua.zentix.base.api.BlockWindow;
import ua.zentix.destruction.DestructionMod;
import ua.zentix.destruction.api.Destruction;
import ua.zentix.destruction.game.Materials;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.fire.Fires;
import ua.zentix.fire.inside.Field;

/**
 * What fire asks of the laws of falls, where it asks most; the log has a line for each fall, {@code ABLAZE} lines tell where it burns and how the ticks went.
 * <p>
 * {@code LAB_MINE=<mines> ./gradlew runPartsServer}: old mines deep under the ground, as lava beside their timber lights them all over a world of the game's own. Next to nothing falls there, and every block that burns
 * through asks whether something does, among caves. {@code LAB_KEPT=<folder>}: nothing is lit, the land round each mine and where it would be is written there, for {@code MineBench}, which plays the same fires without a
 * server, and the world is saved; {@code LAB_WORLD=<folder>}: such a world is taken, for to make it takes minutes.
 * <p>
 * {@code LAB_AFTER=<seconds>}: no longer than that, 300 if not told.
 * <p>
 * {@code LAB_VILLAGE=<houses>}: so many wooden houses ({@link FireScene}) in rows of five, each lit in a corner at once.
 * <p>
 * {@code LAB_BLAZE=<storeys>}: a tower with floors, partitions and posts of wood between brick fronts, 37 blocks wide, its third storey lit all over: of 20 storeys some 60,000 blocks, which come down bit by bit for minutes.
 */
@Mod(Base.ID)
public final class Ablaze {
    private static final int MINES = Integer.getInteger("lab.mine", 0), STOREYS = Integer.getInteger("lab.blaze", 0), HOUSES = Integer.getInteger("lab.village", 0), WIDE = 37, ROUND = 5, FIRES = 5, APART = 24, EACH = 20, LONGEST = 20 * Integer.getInteger("lab.after", 300);
    private static final String KEPT = System.getProperty("lab.kept", "");

    private final List<BlockPos> lit = new ArrayList<>();
    private int tick, start, over, quiet;
    private long began;
    private double worst, sum, before;

    public Ablaze() {
        if (MINES + STOREYS + HOUSES == 0) return;
        org.apache.logging.log4j.core.config.Configurator.setLevel(DestructionMod.LOG.getName(), org.apache.logging.log4j.Level.DEBUG);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (ServerTickEvent.Pre e) -> began = System.nanoTime());
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ServerTickEvent.Post e) -> after(e.getServer().overworld()));
    }

    private void tower(ServerLevel l) {
        BlockPos o = new BlockPos(1600, l.getMinBuildHeight() + 4, 1600);
        for (int x = -4; x <= WIDE / 16 + 4; x++) for (int z = -4; z <= WIDE / 16 + 4; z++) l.setChunkForced((o.getX() >> 4) + x, (o.getZ() >> 4) + z, true);
        House.timber(l, o, WIDE, STOREYS);
        for (int x = 3; x < WIDE; x += 6) for (int z = 3; z < WIDE; z += 6) lit.add(o.offset(x, 11, z));
        System.out.println("ABLAZE a tower of " + STOREYS + " storeys at " + o.toShortString());
    }

    private void village(ServerLevel l) {
        BlockPos o = new BlockPos(1600, l.getMinBuildHeight() + 4, 1600);
        for (int x = -4; x <= 9; x++) for (int z = -4; z <= HOUSES / 5 + 4; z++) l.setChunkForced((o.getX() >> 4) + x, (o.getZ() >> 4) + z, true);
        for (int i = 0; i < HOUSES; i++) {
            BlockPos at = o.offset(i % 5 * 16, 0, i / 5 * 16);
            new FireScene().build(l, at);
            lit.add(at.offset(1, 0, FireScene.WIDE - 2));
        }
        System.out.println("ABLAZE a village of " + HOUSES + " houses at " + o.toShortString());
    }

    private void find(ServerLevel l) {
        List<BlockPos> mines = new ArrayList<>();
        for (int i = 0; mines.size() < MINES && i < 64; i++) {
            BlockPos at = l.findNearestMapStructure(StructureTags.MINESHAFT, new BlockPos(i % 8 * 800, 0, i / 8 * 800), 20, false);
            if (at == null || mines.stream().anyMatch(m -> m.distManhattan(at) < 400)) continue;
            for (int x = -ROUND; x <= ROUND; x++) for (int z = -ROUND; z <= ROUND; z++) l.setChunkForced((at.getX() >> 4) + x, (at.getZ() >> 4) + z, true);
            List<BlockPos> wood = new ArrayList<>();
            for (BlockPos p : BlockPos.betweenClosed(at.getX() - 48, l.getMinBuildHeight(), at.getZ() - 48, at.getX() + 48, -1, at.getZ() + 48)) {
                BlockState s = l.getBlockState(p);
                if ((s.is(BlockTags.PLANKS) || s.is(BlockTags.WOODEN_FENCES)) && wood.stream().allMatch(w -> w.distManhattan(p) > APART)) wood.add(p.immutable());
            }
            if (wood.size() < 2) continue;
            mines.add(at);
            List<BlockPos> some = new ArrayList<>();
            for (int k = 0; k < FIRES && k < wood.size(); k++) some.add(wood.get(k * wood.size() / Math.min(FIRES, wood.size())));
            lit.addAll(some);
            System.out.println("ABLAZE at " + at.toShortString() + ": " + wood.size() + " places of timber, lit at " + some);
            if (!KEPT.isEmpty()) try {
                keep(l, at, some, Path.of(KEPT, "mine-" + mines.size() + ".land"));
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    private static void keep(ServerLevel l, BlockPos at, List<BlockPos> fires, Path to) throws IOException {
        int r = ROUND * 16, y0 = l.getMinBuildHeight(), h = 128, w = 2 * r + 1, x0 = at.getX() - r, z0 = at.getZ() - r;
        BlockWindow.Shot shot = BlockWindow.shot(l, new BoundingBox(x0, y0, z0, x0 + w - 1, y0 + h - 1, z0 + w - 1));
        Map<Stuff, Integer> kinds = new LinkedHashMap<>();
        byte[] all = new byte[w * w * h];
        for (int x = 0, i = 0; x < w; x++) for (int z = 0; z < w; z++) for (int y = 0; y < h; y++) all[i++] = (byte) (int) kinds.computeIfAbsent(Materials.of(shot, x0 + x, y0 + y, z0 + z), k -> kinds.size());
        Files.createDirectories(to.getParent());
        try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(Files.newOutputStream(to)))) {
            for (int v : new int[]{x0, y0, z0, w, h, w, kinds.size()}) out.writeInt(v);
            for (Stuff s : kinds.keySet()) {
                out.writeUTF(s.name() + " " + s.form() + " " + s.cut() + " " + s.natural());
                Stuff.Hold o = s.hold();
                for (double v : new double[]{s.density(), s.thickness(), s.bend(), s.turn(), s.opens(), s.cover(), s.rubble(), o.weight(), o.shear(), o.pull(), o.crush(), o.stiffUp(), o.stiffSide()}) out.writeDouble(v);
            }
            out.write(all);
            out.writeInt(fires.size());
            for (BlockPos p : fires) for (int v : new int[]{p.getX(), p.getY(), p.getZ()}) out.writeInt(v);
        }
    }

    /** Processor time of the threads the laws of falls and fires and the engine work on, s. They warm up at a start, for longer than a whole fire costs: only what comes after the first flame is told. */
    private static double beside() {
        ThreadMXBean threads = ManagementFactory.getThreadMXBean();
        long ns = 0;
        for (long id : threads.getAllThreadIds()) {
            ThreadInfo i = threads.getThreadInfo(id);
            // a fall's loops borrow the game's own threads for a moment
            if (i != null && (i.getThreadName().startsWith("Zentix effects") && !i.getThreadName().contains("warm-up") || i.getThreadName().startsWith("Zentix laws"))) ns += Math.max(0, threads.getThreadCpuTime(id));
        }
        return ns / 1e9;
    }

    private void after(ServerLevel l) {
        double ms = (System.nanoTime() - began) / 1e6;
        tick++;
        if (tick == 20) {
            if (MINES > 0) find(l);
            else if (HOUSES > 0) village(l);
            else tower(l);
            start = tick + 600;
        }
        if (!KEPT.isEmpty()) {
            if (tick == 60) l.getServer().halt(false);
            return;
        }
        if (tick < 20 || tick <= start) return;
        int since = tick - start - 1;
        if (since == 0) before = beside();
        if (STOREYS + HOUSES > 0 && since == 0) for (BlockPos p : lit) Fires.light(l, p, FireScene.cause());
        if (MINES > 0 && since % EACH == 0 && since / EACH < lit.size()) Fires.light(l, lit.get(since / EACH), FireScene.cause());
        if (since % 400 == 0) System.out.printf("ABLAZE after %d ticks %d blocks burn; %.2f ms a tick, worst %.0f%n", since, Field.of(l).burning(), sum / Math.max(1, since), worst);
        sum += ms;
        worst = Math.max(worst, ms);
        if (ms > 50) over++;
        // not in each tick: to count what burns is a seventh of the tick that is measured here
        if (since % EACH == 0) quiet = lit.stream().noneMatch(p -> Destruction.falls(l, p, 64)) && Field.of(l).burning() == 0 ? quiet + EACH : 0;
        if (since <= EACH * lit.size() || quiet < 60 && since < LONGEST) return;
        DestructionMod.falls().finish(l);
        if (HOUSES > 0) {
            StringBuilder s = new StringBuilder();
            for (BlockPos p : lit) {
                int stands = 0;
                for (BlockPos q : BlockPos.betweenClosed(p.offset(-1, 0, 2 - FireScene.WIDE), p.offset(FireScene.LONG - 2, 2 * FireScene.HIGH, 1))) if (!l.getBlockState(q).isAir()) stands++;
                s.append(' ').append(stands);
            }
            System.out.println("ABLAZE blocks left of each house:" + s);
        }
        if (STOREYS > 0) {
            int stands = 0;
            for (BlockPos p : BlockPos.betweenClosed(lit.getFirst().offset(-3, -11, -3), lit.getFirst().offset(WIDE - 4, 4 * STOREYS - 12, WIDE - 4))) if (!l.getBlockState(p).isAir()) stands++;
            System.out.println("ABLAZE " + stands + " blocks are left where the tower stood");
        }
        System.out.printf("ABLAZE over after %d ticks: tick %.2f ms on average, worst %.0f, %d over 50; the threads beside it worked %.1f s; %d still burn%n", since, sum / since, worst, over, beside() - before, Field.of(l).burning());
        System.out.flush();
        Runtime.getRuntime().halt(0);
    }
}
