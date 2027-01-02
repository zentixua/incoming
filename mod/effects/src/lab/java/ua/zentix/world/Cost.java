package ua.zentix.world;

import java.util.function.IntConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import ua.zentix.base.Base;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.WorldRules;
import ua.zentix.laws.core.At;

/**
 * What the engine takes of the world's thread on land of the game's own making, 25 x 25 chunks (LAB_COST=100 ./gradlew :effects:runPartsCut; the world folder run/cost goes first): at rest while two thousand blocks change in a tick, and with something under way
 * while all that land is handed over, so many blocks change in a tick and the game saves. Ends by itself.
 */
@Mod(Base.ID)
public final class Cost {
    /** Blocks that change in a tick while something is under way. */
    private static final int CHANGES = Integer.getInteger("lab.cost", 0);
    private static final int OUT = 12, TICKS = 200, WARM = 600;
    private int tick = -1, waited;
    private long[] before;
    private long spent, longest;

    public Cost() {
        if (CHANGES > 0) NeoForge.EVENT_BUS.addListener(this::tick);
    }

    private static void chunks(IntConsumer each) {
        for (int i = 0; i < (2 * OUT + 1) * (2 * OUT + 1); i++) each.accept(i);
    }

    private static int x(int i) {
        return i % (2 * OUT + 1) - OUT;
    }

    private static int z(int i) {
        return i / (2 * OUT + 1) - OUT;
    }

    private void tick(ServerTickEvent.Post e) {
        ServerLevel level = e.getServer().overworld();
        LevelLaws laws = WorldLaws.of(level);
        if (waited++ == 0) chunks(i -> level.setChunkForced(x(i), z(i), true));
        if (waited < 20) return;
        boolean[] there = {true};
        if (tick < 0) chunks(i -> there[0] &= level.getChunkSource().getChunkNow(x(i), z(i)) != null);
        if (!there[0]) return;
        tick++;
        if (tick < TICKS) rests(level, laws);
        else if (tick < 2 * TICKS + WARM) goes(level, laws);
        else e.getServer().halt(false);
    }

    private void rests(ServerLevel level, LevelLaws laws) {
        // each change is told to whoever listens for changes, the engine among them: nothing but that is measured
        BlockPos at = new BlockPos(0, 100, 0);
        long z = System.nanoTime();
        for (int i = 0; i < 2000; i++) laws.became(at, Blocks.STONE.defaultBlockState());
        laws.tick();
        spent += System.nanoTime() - z;
        if (tick == TICKS - 1) Base.LOG.info("COST at rest, 2000 changes a tick: {} ms a tick", spent / 1e6 / TICKS);
    }

    private void goes(ServerLevel level, LevelLaws laws) {
        int t = tick - TICKS - WARM;
        if (t == -WARM) WorldLaws.burst(level, new BlockPos(0, 300, 0), "tnt", 1, Cause.of(Base.id("cost"), null, null, WorldRules.ALL), 2 * TICKS + WARM);
        if (t == -WARM / 2) chunks(i -> laws.hand(At.chunk(x(i), z(i))));
        if (t % 100 == 50 && t < 0) level.save(null, false, false);
        if (t == 0) {
            before = laws.took.clone();
            told = laws.told;
        }
        if (t == 20) {
            long z = System.nanoTime();
            chunks(i -> laws.hand(At.chunk(x(i), z(i))));
            long all = System.nanoTime() - z;
            laws.took[LevelLaws.Took.LAND.ordinal()] += all;
            Base.LOG.info("COST all 625 chunks handed over in one tick: {} ms", all / 1e6);
        }
        for (int i = 0; i < CHANGES; i++) {
            int x = Math.floorMod(i * 37 + t * 11, 380) - 190, z = Math.floorMod(i * 91 + t * 7, 380) - 190;
            BlockPos at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, new BlockPos(x, 0, z));
            level.setBlock(at, Blocks.OAK_PLANKS.defaultBlockState(), 2);
        }
        if (t == 100) level.save(null, false, false);
        if (t < 0) return;
        long[] now = laws.took.clone();
        long one = 0;
        for (int i = 0; i < now.length; i++) one += now[i] - before[i];
        longest = Math.max(longest, one - spentBefore);
        spentBefore = one;
        if (t == TICKS - 1) {
            StringBuilder s = new StringBuilder();
            for (LevelLaws.Took k : LevelLaws.Took.values()) s.append(' ').append(k).append(' ').append(String.format(java.util.Locale.ROOT, "%.2f", (now[k.ordinal()] - before[k.ordinal()]) / 1e6));
            Base.LOG.info("COST under way, {} ticks: {} ms a tick, longest {}; {} changes; ms in all:{}", TICKS, one / 1e6 / TICKS, longest / 1e6, laws.told - told, s);
        }
    }

    private long spentBefore, told;
}
