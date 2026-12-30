package ua.zentix.lab;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import ua.zentix.base.Base;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.WorldRules;
import ua.zentix.destruction.DestructionMod;
import ua.zentix.destruction.api.Destruction;
import ua.zentix.fire.Fires;
import ua.zentix.fire.inside.Field;

/**
 * What the furniture of a town costs the laws of falls while it burns: {@code LAB_BURNT=<pieces alight> ./gradlew runPartsServer}. Lived-in houses of brick and concrete ({@link Heavy#house})
 * stand on one slab over one cellar, shelves, stairs and chests in them burn; after twenty seconds the town leaves the memory and comes back, and then the posts of
 * eight slabs beside it are shot away, one every two seconds. The log has a line for each fall with its looks, seconds and ticks behind; {@code BURNT} lines tell how long each slab hung and how the ticks went.
 */
@Mod(Base.ID)
public final class BurntTown {
    private static final int LIT = Integer.getInteger("lab.burnt", 0);
    private static final int SIDE = 5, WIDE = 25, STEP = 30, STOREYS = 7, ALL = SIDE * STEP, START = 200, LEAVES = START + 400, LONGEST = 2400, SLABS = 8;
    private static final Cause BLAST = Cause.of(Base.id("lab_burnt_blast"), null, null, WorldRules.ALL);

    private BlockPos o;
    private final int[] struck = new int[SLABS], gave = new int[SLABS];
    private int tick, back, over, quiet;
    private long began;
    private double worst, sum;

    public BurntTown() {
        if (LIT == 0) return;
        org.apache.logging.log4j.core.config.Configurator.setLevel(DestructionMod.LOG.getName(), org.apache.logging.log4j.Level.DEBUG);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (ServerTickEvent.Pre e) -> began = System.nanoTime());
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ServerTickEvent.Post e) -> after(e.getServer().overworld()));
    }

    private void force(ServerLevel l, boolean on) {
        for (int x = -48 >> 4; x <= ALL + 48 >> 4; x++) for (int z = -48 >> 4; z <= ALL + 48 >> 4; z++) l.setChunkForced((o.getX() >> 4) + x, (o.getZ() >> 4) + z, on);
    }

    private void build(ServerLevel l) {
        int keep = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        for (int x = -3; x < ALL; x++) for (int z = -3; z < ALL; z++) {
            l.setBlock(o.offset(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState(), keep);
            for (int y = -5; y < -1; y++) l.setBlock(o.offset(x, y, z), (Math.floorMod(x, 6) == 0 && Math.floorMod(z, 6) == 0 ? Blocks.SMOOTH_STONE : Blocks.AIR).defaultBlockState(), keep);
        }
        for (int i = 0; i < SIDE * SIDE; i++) for (int s = 0; s < STOREYS; s++) Heavy.house(l, house(i), WIDE, WIDE, s);
        for (int i = 0; i < SLABS; i++) {
            for (int y = 0; y < 5; y++) l.setBlock(slab(i).above(y), Blocks.BRICKS.defaultBlockState(), keep);
            for (BlockPos p : BlockPos.betweenClosed(slab(i).offset(-2, 5, -2), slab(i).offset(2, 5, 2))) l.setBlock(p, Blocks.BRICKS.defaultBlockState(), keep);
        }
    }

    private BlockPos house(int i) {
        return o.offset(i % SIDE * STEP, 0, i / SIDE * STEP);
    }

    private void light(ServerLevel l) {
        List<BlockPos> all = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(o, o.offset(ALL, STOREYS * 4, ALL))) {
            BlockState s = l.getBlockState(p);
            if (s.is(Blocks.BOOKSHELF) || s.is(Blocks.OAK_STAIRS) || s.is(Blocks.CHEST)) all.add(p.immutable());
        }
        int n = Math.min(LIT, all.size());
        for (int i = 0; i < n; i++) Fires.light(l, all.get((int) ((long) i * all.size() / n)), FireScene.cause());
        System.out.println("BURNT " + n + " of " + all.size() + " pieces of furniture are lit");
    }

    /** The post of a slab outside the town, on the open ground. */
    private BlockPos slab(int i) {
        return o.offset(-30, -5, i * 16);
    }

    private void strike(ServerLevel l, int i) {
        Destruction.Event e = Destruction.open(l, slab(i), BLAST);
        for (int y = 0; y < 5; y++) e.remove(slab(i).above(y), Vec3.ZERO, true);
        e.close();
    }

    private void after(ServerLevel l) {
        double ms = (System.nanoTime() - began) / 1e6;
        tick++;
        if (tick == 20) {
            o = new BlockPos(1600, l.getMinBuildHeight() + 9, 1600);
            force(l, true);
            build(l);
        }
        if (tick == START) light(l);
        if (tick < START) return;
        sum += ms;
        worst = Math.max(worst, ms);
        if (ms > 50) over++;
        if (tick == LEAVES) force(l, false);
        if (tick > LEAVES && back == 0 && l.getChunkSource().getChunkNow(o.getX() + ALL / 2 >> 4, o.getZ() + ALL / 2 >> 4) == null) {
            System.out.println("BURNT the town has left the memory");
            force(l, true);
            back = tick;
        }
        if (back == 0) return;
        for (int i = 0; i < SLABS; i++) {
            if (tick == back + 100 + 40 * i) {
                strike(l, i);
                struck[i] = tick;
            }
            if (struck[i] > 0 && gave[i] == 0 && l.getBlockState(slab(i).above(5)).isAir()) {
                gave[i] = tick;
                System.out.println("BURNT slab " + i + " hung for " + (tick - struck[i]) + " ticks");
            }
        }
        quiet = Field.of(l).burning() > 0 || Destruction.falls(l, o.offset(ALL / 2, 0, ALL / 2), 300) ? 0 : quiet + 1;
        if (gave[SLABS - 1] == 0 || quiet < 60 && tick < back + LONGEST) return;
        DestructionMod.falls().finish(l);
        System.out.printf("BURNT over after %d ticks: tick %.1f ms on average, worst %.0f, %d over 50; %d still burn%n", tick - START, sum / (tick - START), worst, over, Field.of(l).burning());
        System.out.flush();
        Runtime.getRuntime().halt(0);
    }
}
