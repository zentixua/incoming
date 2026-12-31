package ua.zentix.incoming.nuclear.world;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What a player looks at and sees over the hills goes first into the far picture. */
class FarOrderTest {
    private static double knot(int i, int j, int salt) {
        return (Mth.murmurHash3Mixer(i * 73471 + j * 9176 + salt * 131) & 0xFFFF) / 65535.0;
    }

    private static double wave(double x, double z, double length, int salt) {
        double u = x / length, v = z / length;
        int i = Mth.floor(u), j = Mth.floor(v);
        double fx = Mth.smoothstep(u - i), fz = Mth.smoothstep(v - j);
        return Mth.lerp2(fx, fz, knot(i, j, salt), knot(i + 1, j, salt), knot(i, j + 1, salt), knot(i + 1, j + 1, salt));
    }

    /** Hills of 60 to 156 blocks. */
    private static int ground(int x, int z) {
        double h = .6 * wave(x, z, 90, 1) + .3 * wave(x, z, 34, 2) + .1 * wave(x, z, 11, 3);
        return 60 + 3 * Mth.clamp((int) ((h - .15) / .7 * 32), 0, 31);
    }

    private static boolean seen(FarOrder.Eye e, int x, int z) {
        double ex = e.x() / 16, ez = e.z() / 16, dx = x + .5 - ex, dz = z + .5 - ez, far = Math.hypot(dx, dz), slope = (ground(x, z) + 1 - e.y()) / far;
        for (double s = 2; s < far - 1; s++) if ((ground(Mth.floor(ex + dx * s / far), Mth.floor(ez + dz * s / far)) - e.y()) / s > slope) return false;
        return true;
    }

    /** 20 kt, seen from a hill 268 chunks away: how many chunks go before 90 % of what a screen shows have gone. */
    @Test
    void landInSightGoesFirst() {
        int eyeX = -268, eyeZ = 0;
        for (int x = -286; x <= -250; x++) for (int z = -18; z <= 18; z++) if (ground(x, z) > ground(eyeX, eyeZ)) {
            eyeX = x;
            eyeZ = z;
        }
        double length = Math.hypot(eyeX, eyeZ);
        double y = ground(eyeX, eyeZ) + 2.6;
        FarOrder.Eye eye = new FarOrder.Eye(eyeX * 16 + 8, y, eyeZ * 16 + 8, -eyeX / length, -eyeZ / length, false, FarOrder.near(eyeX * 16 + 8, y, eyeZ * 16 + 8, 160, (x, z) -> ground(x >> 4, z >> 4)));
        FarOrder order = new FarOrder();
        LongOpenHashSet view = new LongOpenHashSet();
        order.look(List.of(eye));
        for (int x = eyeX - 256; x <= eyeX + 256; x++) for (int z = eyeZ - 256; z <= eyeZ + 256; z++) {
            if (Math.hypot(x, z) > 366) continue;
            order.add(ChunkPos.asLong(x, z));
            double dx = x - eyeX, dz = z - eyeZ;
            if (dx * eye.lookX() + dz * eye.lookZ() > Math.cos(Math.toRadians(51)) * Math.hypot(dx, dz) && seen(eye, x, z)) view.add(ChunkPos.asLong(x, z));
        }
        int all = order.size(), want = view.size() / 10, n = 0;
        for (int tick = 0; view.size() > want; tick++) {
            order.look(List.of(eye));
            for (int i = 0; i < 20; i++, n++) {
                long c = order.take();
                view.remove(c);
                int x = ChunkPos.getX(c), z = ChunkPos.getZ(c);
                order.ground(c, ground(x, z), ground(x, z));
            }
        }
        assertTrue(n < 2.5 * want * 10, n + " of " + all + " went before 90 % of the " + want * 10 + " in sight");
    }

    private static final FarOrder.Eye EAST = new FarOrder.Eye(8, 80, 8, 1, 0, false, null), WEST = new FarOrder.Eye(8, 80, 8, -1, 0, false, null);

    /** Every chunk goes, once, whatever is known of its land. */
    @Test
    void nothingIsLostOrGoesTwice() {
        FarOrder order = new FarOrder();
        LongOpenHashSet left = new LongOpenHashSet();
        for (int x = -40; x < 40; x++) for (int z = -40; z < 40; z++) {
            order.add(ChunkPos.asLong(x, z));
            order.add(ChunkPos.asLong(x, z));
            left.add(ChunkPos.asLong(x, z));
        }
        assertEquals(6400, order.size());
        for (int n = 0; !left.isEmpty(); n++) {
            order.look(List.of(n % 700 < 350 ? EAST : WEST));
            long c = order.take();
            assertTrue(left.remove(c), () -> new ChunkPos(c) + " went twice");
            if (n % 3 == 0) order.ground(c, 60 + n % 50, 60 + n % 50);
        }
        assertEquals(0, order.size());
        assertEquals(FarOrder.NONE, order.take());
    }

    /** A player turns round: what he looks at now goes before what he looked at. */
    @Test
    void aTurnOfTheHeadTurnsTheOrder() {
        FarOrder order = new FarOrder();
        order.look(List.of(EAST));
        for (int x = -64; x < 64; x++) for (int z = -8; z < 8; z++) order.add(ChunkPos.asLong(x, z));
        for (int i = 0; i < 200; i++) assertTrue(ground(order, order.take()) >= -8, "behind him");
        order.look(List.of(WEST));
        for (int i = 0; i < 200; i++) assertTrue(ground(order, order.take()) < 8, "behind him after the turn");
        assertTrue(order.seen());
    }

    private static int ground(FarOrder order, long c) {
        order.ground(c, 60, 60);
        return ChunkPos.getX(c);
    }

    /** With nobody to see it the land still goes, and is not hurried. */
    @Test
    void withoutPlayersItGoesUnhurried() {
        FarOrder order = new FarOrder();
        order.look(List.of());
        order.add(ChunkPos.asLong(5, 5));
        assertTrue(!order.seen());
        assertEquals(ChunkPos.asLong(5, 5), order.take());
    }

    /** The pace grows only for land in sight and while the disk keeps up, and comes back to what it always was. */
    @Test
    void paceGrowsWhileTheDiskIsIdle() {
        FarPace pace = new FarPace();
        for (int i = 0; i < 20; i++) pace.tick(true, false);
        assertEquals(FarPace.AT_MOST, pace.now());
        for (int i = 0; i < 20; i++) pace.tick(true, true);
        assertEquals(FarPace.AT_LEAST, pace.now());
        for (int i = 0; i < 20; i++) pace.tick(false, false);
        assertEquals(FarPace.AT_LEAST, pace.now());
    }

    /** A player's own chunk finds no more of our reads before it than {@link FarReads#AT_ONCE}, and none is lost when the world ends. */
    @Test
    void readsStandOneBehindAnother() {
        FarReads reads = new FarReads();
        java.util.ArrayDeque<java.util.concurrent.CompletableFuture<java.util.Optional<net.minecraft.nbt.CompoundTag>>> disk = new java.util.ArrayDeque<>();
        int[] answered = {0};
        for (int i = 0; i < 10; i++) reads.read(() -> {
            var f = new java.util.concurrent.CompletableFuture<java.util.Optional<net.minecraft.nbt.CompoundTag>>();
            disk.add(f);
            return f;
        }).handle((t, e) -> answered[0]++);
        for (int i = 0; i < 5; i++) {
            assertEquals(FarReads.AT_ONCE, disk.size());
            if (i % 2 == 0) disk.poll().complete(java.util.Optional.empty());
            else disk.poll().completeExceptionally(new java.io.IOException("bad sector"));
        }
        assertEquals(5, answered[0]);
        reads.drop();
        assertEquals(8, answered[0]);
        while (!disk.isEmpty()) disk.poll().complete(java.util.Optional.empty());
        assertEquals(10, answered[0]);
        assertEquals(0, reads.waiting());
    }
}
