package ua.zentix.destruction.game;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jetbrains.annotations.Nullable;
import ua.zentix.destruction.Destruction;
import ua.zentix.destruction.law.Fall;
import ua.zentix.destruction.law.Removals;
import ua.zentix.destruction.run.Collapse;
import ua.zentix.destruction.run.Physics;
import ua.zentix.destruction.run.Piece;
import ua.zentix.destruction.run.Track;

/**
 * One running fall in the world. The laws run off the server thread, a tick of theirs at a time; between two of them the server thread
 * reads what changed and writes it to the world, as much as fits in the tick. When the laws need longer than a tick the fall goes slower
 * and the game does not.
 */
final class Wreck {
    /** How far a building is looked at, how far its place is copied, and from where players are told of it, blocks. */
    static final int REACH = 48, SEEN = 96, TOLD = 256;
    private static final int PIECES = 3000, STEPS = 3;
    /** Ticks an event that has come to rest waits for another one in the same place. */
    private static final int LINGERS = 40;
    /** Share of the blocks ground to bits that leave an item: ore always does. */
    private static final float DROPS = .25f;
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    /** A change of the world: {@code block} left the cell or came to lie in it. */
    private record Change(long at, BlockState is, BlockState becomes) {}

    final int id;
    final ServerLevel level;
    final BlockPos centre;
    @Nullable final Entity by;
    private final Shot shot;
    /** Null: no physics on this machine, falls end at once by {@link Fall}. */
    @Nullable private final Collapse run;
    @Nullable private final Track track;
    /** What each block of the event looks like, by its number. */
    private BlockState[] looks = new BlockState[256];
    private int known;
    private List<Runnable> orders = new ArrayList<>();
    private CompletableFuture<byte[]> job;
    private final ArrayDeque<Change> changes = new ArrayDeque<>();
    private final LongArrayList edge = new LongArrayList();
    private final Set<UUID> told = new HashSet<>();
    private final Map<Object, ItemEntity> items = new Object2ObjectLinkedOpenHashMap<>();
    private int idle, opens;
    private Removals still = new Removals();
    /** For the log and the bench: ns on the server thread and in the laws, ticks the laws were late, blocks moved. */
    long nsServer, nsLaws, worstServer, bytes;
    int late, ticks, moved, most;

    Wreck(int id, ServerLevel level, BlockPos centre, @Nullable Entity by) {
        this.id = id;
        this.level = level;
        this.centre = centre;
        this.by = by;
        shot = new Shot(level, centre.getX(), centre.getZ(), SEEN);
        if (Physics.ready()) {
            run = new Collapse(shot, centre.getX(), centre.getY(), centre.getZ(), REACH, PIECES, id * 31L + centre.asLong());
            track = new Track(run, b -> Block.getId(look(b)));
        } else {
            run = null;
            track = null;
        }
    }

    boolean holds(BlockPos p) {
        return shot.holds(p.getX(), p.getZ(), REACH / 2);
    }

    // ---- calls, server thread ----

    void open() {
        opens++;
        idle = 0;
        if (run != null) orders.add(run::open);
    }

    void close() {
        opens = Math.max(0, opens - 1);
        if (run != null) orders.add(run::close);
    }

    void remove(int x, int y, int z, float vx, float vy, float vz, boolean crushed) {
        if (run != null) orders.add(() -> run.remove(x, y, z, vx, vy, vz, crushed));
        else still.add(x, y, z, vx, vy, vz, crushed, false);
    }

    void weakened(int x, int y, int z, float share) {
        idle = 0;
        if (run != null) orders.add(() -> run.weakened(x, y, z, share));
        else if (share <= 0) still.add(x, y, z, 0, 0, 0, true, false);
    }

    // ---- a tick, server thread ----

    /** False: over. {@code until}: when the tick's time for writing blocks is up, ns. */
    boolean tick(Executor laws, long until) {
        long t = System.nanoTime();
        ticks++;
        if (job != null && !job.isDone()) {
            late++;
            write(until);
            return true;
        }
        if (job != null) {
            byte[] news = job.join();
            job = null;
            if (run != null) take(news);
        }
        write(until);
        if (ticks % 20 == 0) items.clear();
        boolean busy = !orders.isEmpty() || !changes.isEmpty() || (run == null ? still.size > 0 || opens > 0 : run.active());
        idle = busy ? 0 : idle + 1;
        if (idle > LINGERS) return false;
        if (busy) order(laws);
        t = System.nanoTime() - t;
        nsServer += t;
        worstServer = Math.max(worstServer, t);
        return true;
    }

    private void order(Executor laws) {
        if (run == null) {
            if (opens == 0 && still.size > 0) {
                Removals r = still;
                still = new Removals();
                ends(Fall.after(shot, r, REACH), r);
            }
            return;
        }
        List<Runnable> now = orders;
        orders = new ArrayList<>();
        job = CompletableFuture.supplyAsync(() -> {
            long t = System.nanoTime();
            for (Runnable r : now) r.run();
            for (int i = 0; i < STEPS; i++) run.step();
            for (; known < run.count; known++) look(known, shot.state(run.fromX[known], run.fromY[known], run.fromZ[known]));
            byte[] news = track.tick(STEPS * Collapse.DT);
            nsLaws += System.nanoTime() - t;
            return news;
        }, laws);
    }

    private void look(int block, BlockState s) {
        if (block >= looks.length) looks = java.util.Arrays.copyOf(looks, Math.max(block + 1, looks.length * 2));
        looks[block] = s;
    }

    private BlockState look(int block) {
        return looks[block];
    }

    /** Reads what the laws changed, tells the players, queues the world's part of it. */
    private void take(byte[] news) {
        if (run.late) {
            run.late = false;
            opens = 0;
            Destruction.LOG.warn("Destruction: an event at {} was never closed by its caller; closed after a second", centre.toShortString());
        }
        most = Math.max(most, run.pieces.size());
        tell(news);
        blows();
        for (int b : run.left) changes.add(new Change(BlockPos.asLong(run.cellX(b), run.cellY(b), run.cellZ(b)), look(b), AIR));
        for (Collapse.Rest r : run.rests) {
            BlockState s = look(r.block()), lies = Materials.lies(s, r.turn(), r.block());
            look(r.block(), lies);
            changes.add(new Change(BlockPos.asLong(r.x(), r.y(), r.z()), AIR, lies));
        }
        for (Collapse.Crumb c : run.crumbs) drop(look(c.block()), new Vec3(run.x0 + c.x(), run.y0 + c.y(), run.z0 + c.z()));
        run.taken();
    }

    /** The end of a fall without motion. */
    private void ends(Fall f, Removals r) {
        for (int i = 0; i < r.size; i++) gone(r.x[i], r.y[i], r.z[i], r.crushed[i]);
        Map<Long, BlockState> was = new java.util.HashMap<>();
        Set<Long> stays = new HashSet<>();
        for (int[] c : f.lies) stays.add(BlockPos.asLong(c[3], c[4], c[5]));
        for (int[] c : f.fell) {
            long k = BlockPos.asLong(c[0], c[1], c[2]);
            was.put(k, shot.state(c[0], c[1], c[2]));
            gone(c[0], c[1], c[2], !stays.contains(k));
        }
        int n = 0;
        for (int[] c : f.lies) changes.add(new Change(BlockPos.asLong(c[0], c[1], c[2]), AIR, Materials.lies(was.getOrDefault(BlockPos.asLong(c[3], c[4], c[5]), AIR), new Quaternionf(), n++)));
    }

    private void gone(int x, int y, int z, boolean bits) {
        BlockState s = shot.state(x, y, z);
        if (s.isAir()) return;
        changes.add(new Change(BlockPos.asLong(x, y, z), s, AIR));
        if (bits) drop(s, new Vec3(x + .5, y + .5, z + .5));
    }

    // ---- the world ----

    private void write(long until) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int n = 0;
        while (!changes.isEmpty()) {
            if ((++n & 15) == 0 && System.nanoTime() > until) return;
            Change c = changes.poll();
            p.set(c.at);
            var chunk = level.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4);
            // the ticket holds the chunks of a running fall; one that is gone all the same keeps what it had
            if (chunk == null) continue;
            BlockState there = chunk.getBlockState(p);
            if (c.becomes.isAir()) {
                // somebody changed the place since the shot was taken: it is theirs now
                if (there.getBlock() != c.is.getBlock()) continue;
                if (there.hasBlockEntity()) spill(there, p.immutable());
                level.setBlock(p, there.getFluidState().createLegacyBlock(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            } else {
                if (!there.canBeReplaced()) {
                    drop(c.becomes, Vec3.atCenterOf(p));
                    continue;
                }
                level.setBlock(p, c.becomes, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
            moved++;
            edge.add(c.at);
        }
        // what stood by a block that is gone hears of it once all are gone: torches drop, water and sand run
        for (int i = 0; i < edge.size(); i++) {
            p.set(edge.getLong(i));
            BlockState s = level.getBlockState(p);
            s.updateNeighbourShapes(level, p, Block.UPDATE_CLIENTS);
            level.updateNeighborsAt(p, s.getBlock());
            if (!s.isAir() && s.getFluidState().isEmpty()) {
                BlockState fits = Block.updateFromNeighbourShapes(s, level, p);
                if (fits != s) Block.updateOrDestroy(s, fits, level, p, Block.UPDATE_CLIENTS);
            }
        }
        edge.clear();
    }

    /** Contents fall out where the thing stood, and it falls as an item with what it keeps inside. */
    private void spill(BlockState s, BlockPos p) {
        BlockEntity e = level.getBlockEntity(p);
        if (level.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS)) Block.dropResources(s, level, p, e, by, ItemStack.EMPTY);
    }

    /** Bits of a block: some leave an item, those of one place in one heap. */
    private void drop(BlockState s, Vec3 at) {
        if (s.isAir() || s.hasBlockEntity() || !level.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS)) return;
        if (!s.is(Tags.Blocks.ORES) && level.random.nextFloat() > DROPS) return;
        LootParams.Builder b = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, at).withParameter(LootContextParams.TOOL, ItemStack.EMPTY);
        for (ItemStack i : s.getDrops(b)) {
            record Heap(net.minecraft.world.item.Item item, int x, int y, int z) {}
            Heap k = new Heap(i.getItem(), (int) at.x >> 3, (int) at.y >> 3, (int) at.z >> 3);
            ItemEntity e = items.get(k);
            if (e != null && e.isAlive() && ItemStack.isSameItemSameComponents(e.getItem(), i) && e.getItem().getCount() + i.getCount() <= i.getMaxStackSize()) {
                ItemStack more = e.getItem().copy();
                more.grow(i.getCount());
                e.setItem(more);
                continue;
            }
            e = new ItemEntity(level, at.x, at.y, at.z, i);
            e.setDefaultPickUpDelay();
            level.addFreshEntity(e);
            items.put(k, e);
        }
    }

    /** Pieces strike whoever is in their way: by speed and weight. Game numbers. */
    private void blows() {
        if (run.pieces.isEmpty()) return;
        float x0 = 1e9f, y0 = 1e9f, z0 = 1e9f, x1 = -1e9f, y1 = -1e9f, z1 = -1e9f;
        for (Piece p : run.pieces) {
            x0 = Math.min(x0, p.at.x - p.radius);
            y0 = Math.min(y0, p.at.y - p.radius);
            z0 = Math.min(z0, p.at.z - p.radius);
            x1 = Math.max(x1, p.at.x + p.radius);
            y1 = Math.max(y1, p.at.y + p.radius);
            z1 = Math.max(z1, p.at.z + p.radius);
        }
        AABB box = new AABB(x0, y0, z0, x1, y1, z1).inflate(1).move(run.x0, run.y0, run.z0);
        Vector3f c = new Vector3f();
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box, v -> v.isAlive() && !v.isSpectator())) {
            AABB b = e.getBoundingBox().move(-run.x0, -run.y0, -run.z0).inflate(.45);
            Vec3 m = b.getCenter();
            for (Piece p : run.pieces) {
                float far = p.radius + 2.5f, speed = p.speed.length();
                if (speed < 4 || p.at.distanceSquared((float) m.x, (float) m.y, (float) m.z) > far * far) continue;
                boolean hit = false;
                for (int k = 0; k < p.size() && !hit; k++) {
                    p.centre(k, c);
                    hit = b.contains(c.x, c.y, c.z);
                }
                if (!hit) continue;
                float harm = Math.min(40, (speed - 3) * Math.min(3, .8f + (float) Math.sqrt(p.mass) * .3f));
                if (e.hurt(level.damageSources().source(net.minecraft.world.damagesource.DamageTypes.FALLING_BLOCK, null, by), harm))
                    e.push(p.speed.x * .02, Math.max(0, p.speed.y) * .02, p.speed.z * .02);
                break;
            }
        }
    }

    // ---- players ----

    private void tell(byte[] news) {
        List<ServerPlayer> old = new ArrayList<>(), fresh = new ArrayList<>();
        for (ServerPlayer p : level.players()) {
            boolean near = p.blockPosition().distSqr(centre) < TOLD * TOLD, knows = told.contains(p.getUUID());
            if (near && knows) old.add(p);
            else if (near) fresh.add(p);
            else if (knows) {
                told.remove(p.getUUID());
                PacketDistributor.sendToPlayer(p, packet(2, new byte[0]));
            }
        }
        // a look that has no change is told as nothing at all
        if (!old.isEmpty()) for (ServerPlayer p : old) PacketDistributor.sendToPlayer(p, packet(1, news));
        bytes += news.length;
        if (fresh.isEmpty()) return;
        byte[] whole = ticks <= 2 ? news : track.whole();
        for (ServerPlayer p : fresh) {
            told.add(p.getUUID());
            PacketDistributor.sendToPlayer(p, packet(0, new byte[0]), packet(1, whole));
        }
    }

    private FallPackets.Fall packet(int kind, byte[] bytes) {
        return new FallPackets.Fall(id, (byte) kind, centre.getX(), centre.getY(), centre.getZ(), bytes);
    }

    /** A player who left the game or the world is told anew when back. */
    void forget(UUID player) {
        told.remove(player);
    }

    // ---- the end ----

    /** The server stops or the world closes: what is in the air comes down now. */
    void finish() {
        if (job != null) {
            job.join();
            if (run != null) take(new byte[]{0});
            job = null;
        }
        if (run != null) {
            for (Runnable r : orders) r.run();
            orders.clear();
            run.finish();
            for (; known < run.count; known++) look(known, shot.state(run.fromX[known], run.fromY[known], run.fromZ[known]));
            // these moved once more in the same breath: their first cell is where they stood
            for (int b : run.left) changes.add(new Change(BlockPos.asLong(run.fromX[b], run.fromY[b], run.fromZ[b]), look(b), AIR));
            run.left.clear();
            take(new byte[]{0});
        } else if (still.size > 0) ends(Fall.after(shot, still, REACH), still);
        write(Long.MAX_VALUE);
        free();
    }

    void free() {
        if (run != null) run.free();
        for (ServerPlayer p : level.players()) if (told.contains(p.getUUID())) PacketDistributor.sendToPlayer(p, packet(2, new byte[0]));
    }
}
