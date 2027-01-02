package ua.zentix.destruction.client;

import it.unimi.dsi.fastutil.longs.Long2IntLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.destruction.game.Cracks;

/** What bent and held near the eye wears the game's own cracks. The server tells once what is cracked in a chunk; which of it is near enough to be seen is found here. Main thread. */
final class CracksShown {
    /** How near they are seen, blocks; how many at once; ticks between two looks, of the 400 after which the game forgets a crack. */
    private static final int NEAR = 40, MOST = 512, EVERY = 10;

    private record One(int stage, BlockState of) {}

    private record Seen(long at, int stage, double far) {}

    /** By chunk, by place. */
    private final Long2ObjectOpenHashMap<Long2ObjectOpenHashMap<One>> chunks = new Long2ObjectOpenHashMap<>();
    /** Places that wear one now. */
    private LongOpenHashSet worn = new LongOpenHashSet();
    private @Nullable Level of;
    private int ticks;
    private boolean fresh;

    /** On the thread that reads the packets. */
    Consumer<Level> heard(long chunk, byte[] what) {
        Long2IntLinkedOpenHashMap all = Cracks.read(chunk, what);
        return level -> {
            in(level);
            Long2ObjectOpenHashMap<One> here = chunks.computeIfAbsent(chunk, k -> new Long2ObjectOpenHashMap<>());
            all.forEach((at, stage) -> {
                if (stage == 0) here.remove((long) at);
                else here.put((long) at, new One(stage - 1, level.getBlockState(BlockPos.of(at))));
            });
            if (here.isEmpty()) chunks.remove(chunk);
            fresh = true;
        };
    }

    void gone(Level level, long chunk) {
        if (level == of) chunks.remove(chunk);
    }

    private void in(@Nullable Level level) {
        if (level == of) return;
        // the game keeps the cracks of a place through a change of worlds
        for (long at : worn) wears(at, -1);
        worn.clear();
        chunks.clear();
        of = level;
    }

    void tick() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        in(level);
        if (level == null || chunks.isEmpty() && worn.isEmpty() || !fresh && ++ticks % EVERY != 0) return;
        fresh = false;
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        int x = (int) Math.floor(eye.x) >> 4, z = (int) Math.floor(eye.z) >> 4, r = (NEAR >> 4) + 1;
        List<Seen> near = new ArrayList<>();
        for (int a = x - r; a <= x + r; a++) for (int b = z - r; b <= z + r; b++) {
            var here = chunks.get(ChunkPos.asLong(a, b));
            if (here == null) continue;
            here.long2ObjectEntrySet().removeIf(e -> level.getBlockState(BlockPos.of(e.getLongKey())) != e.getValue().of);
            for (var e : here.long2ObjectEntrySet()) {
                double far = BlockPos.of(e.getLongKey()).distToCenterSqr(eye);
                if (far < NEAR * NEAR) near.add(new Seen(e.getLongKey(), e.getValue().stage, far));
            }
        }
        if (near.size() > MOST) near.sort(Comparator.comparingDouble(Seen::far));
        LongOpenHashSet now = new LongOpenHashSet();
        for (Seen s : near.subList(0, Math.min(MOST, near.size()))) {
            wears(s.at, s.stage);
            now.add(s.at);
        }
        for (long at : worn) if (!now.contains(at)) wears(at, -1);
        worn = now;
    }

    private static void wears(long at, int stage) {
        // the game keeps one crack for each breaker, and breakers are entities, whose numbers are positive
        Minecraft.getInstance().levelRenderer.destroyBlockProgress(Long.hashCode(at * 0x9E3779B97F4A7C15L) | Integer.MIN_VALUE, BlockPos.of(at), stage);
    }
}
