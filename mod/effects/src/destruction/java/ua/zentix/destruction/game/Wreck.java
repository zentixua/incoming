package ua.zentix.destruction.game;

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import ua.zentix.base.api.BlockWriter;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Consequences;
import ua.zentix.base.api.Running;
import ua.zentix.base.api.WorkBudget;
import ua.zentix.destruction.DestructionMod;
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
public final class Wreck {
    /** How far a building is looked at, how far its place is copied, and from where players are told of it, blocks. */
    static final int REACH = 48, SEEN = 96, TOLD = 256;
    private static final int PIECES = 3000, STEPS = 3;
    /** Ticks an event that has come to rest waits for another one in the same place. */
    private static final int LINGERS = 40;
    /** Share of the blocks ground to bits that leave an item: ore always does. */
    private static final float DROPS = .25f;
    private static final byte[] NOTHING = {0};
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    /** A change of the world: {@code block} left the cell or came to lie in it. */
    private record Change(long at, BlockState is, BlockState becomes) {}

    final int id;
    final ServerLevel level;
    final BlockPos centre;
    final Cause cause;
    private final Consequences to;
    private final BlockWriter writer;
    private final Running.Event<FallPackets.Whole> shown;
    private final Seen shot;
    /** Null: no physics on this machine, falls end at once by {@link Fall}. */
    @Nullable private final Collapse run;
    @Nullable private final Track track;
    /** What each block of the event looks like, by its number. */
    private BlockState[] looks = new BlockState[256];
    private int known;
    private List<Runnable> orders = new ArrayList<>();
    private CompletableFuture<byte[]> job;
    /** What the last job had to tell went out already, for a player who came up while it ran. */
    private boolean ahead;
    private final ArrayDeque<Change> changes = new ArrayDeque<>();
    private final List<BlockPos> edge = new ArrayList<>();
    private final Map<Object, ItemEntity> items = new Object2ObjectLinkedOpenHashMap<>();
    private int idle, opens;
    private Removals still = new Removals();
    /** For the log and the bench: ns on the server thread and in the laws, ticks the laws were late, blocks moved. */
    long nsServer, nsLaws, worstServer, bytes;
    int late, ticks, moved, most;

    Wreck(int id, ServerLevel level, BlockPos centre, Cause cause) {
        this.id = id;
        this.level = level;
        this.centre = centre;
        this.cause = cause;
        to = Consequences.of(cause);
        writer = BlockWriter.of(level, cause);
        shot = new Seen(level, centre, SEEN, writer);
        if (Physics.ready()) {
            run = new Collapse(shot, centre.getX(), centre.getY(), centre.getZ(), REACH, PIECES, id * 31L + centre.asLong());
            run.falls = cause.may().falls();
            track = new Track(run, b -> Block.getId(look(b)));
        } else {
            run = null;
            track = null;
        }
        shown = Running.start(level, FallPackets.FALL, cause, Vec3.atCenterOf(centre), TOLD, new FallPackets.Whole(centre, track == null ? NOTHING : track.whole()));
        if (track != null) shown.newcomers(this::whole);
    }

    /** Everything in the air as the players who follow the fall have it. */
    private FallPackets.Whole whole() {
        if (job != null && !ahead) {
            shown.send(new FallPackets.Tick(shown.id(), job.join()));
            ahead = true;
        }
        return new FallPackets.Whole(centre, track.whole());
    }

    /** Whether an event of {@code c} at the place belongs to this fall: the same player's, for claims answer by player. */
    boolean takes(ServerLevel l, BlockPos p, Cause c) {
        return l == level && java.util.Objects.equals(c.player(), cause.player()) && c.origin().equals(cause.origin()) && c.may().equals(cause.may()) && shot.holds(p, REACH / 2);
    }

    // ---- calls, server thread ----

    public void open() {
        opens++;
        idle = 0;
        if (run != null) orders.add(run::open);
    }

    public void close() {
        opens = Math.max(0, opens - 1);
        if (run != null) orders.add(run::close);
    }

    public void remove(int x, int y, int z, float vx, float vy, float vz, boolean crushed) {
        if (run != null) orders.add(() -> run.remove(x, y, z, vx, vy, vz, crushed));
        else still.add(x, y, z, vx, vy, vz, crushed, false);
    }

    public void weakened(int x, int y, int z, float share) {
        idle = 0;
        if (run != null) orders.add(() -> run.weakened(x, y, z, share));
        else if (share <= 0) still.add(x, y, z, 0, 0, 0, true, false);
    }

    // ---- a tick, server thread ----

    /** Takes up what the laws found out since the last tick. False: over. */
    boolean collect() {
        long t = System.nanoTime();
        ticks++;
        if (job != null && !job.isDone()) {
            late++;
            return true;
        }
        if (job != null) {
            byte[] news = job.join();
            job = null;
            if (run != null) take(news);
        }
        if (ticks % 20 == 0) items.clear();
        boolean busy = !orders.isEmpty() || !changes.isEmpty() || !edge.isEmpty() || (run == null ? still.size > 0 || opens > 0 : run.active());
        idle = busy ? 0 : idle + 1;
        count(t);
        return idle <= LINGERS;
    }

    private void count(long since) {
        long t = System.nanoTime() - since;
        nsServer += t;
        worstServer = Math.max(worstServer, t);
    }

    /** Sets the laws to work on the next tick of the fall; after the players have been told of this one. */
    void order() {
        if (job != null || idle > 0) return;
        if (run == null) {
            if (opens == 0 && still.size > 0) {
                Removals r = still;
                still = new Removals();
                ends(cause.may().falls() ? Fall.after(shot, r, REACH) : null, r);
            }
            return;
        }
        List<Runnable> now = orders;
        orders = new ArrayList<>();
        ahead = false;
        job = WorkBudget.background(() -> {
            long t = System.nanoTime();
            for (Runnable r : now) r.run();
            for (int i = 0; i < STEPS; i++) run.step();
            for (; known < run.count; known++) look(known, shot.state(run.fromX[known], run.fromY[known], run.fromZ[known]));
            byte[] news = track.tick(STEPS * Collapse.DT);
            nsLaws += System.nanoTime() - t;
            return news;
        });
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
            DestructionMod.LOG.warn("Destruction: an event at {} was never closed by its caller; closed after a second", centre.toShortString());
        }
        most = Math.max(most, run.pieces.size());
        if (!ahead) shown.send(new FallPackets.Tick(shown.id(), news));
        ahead = false;
        bytes += news.length;
        blows();
        carried();
        for (int b : run.left) changes.add(new Change(BlockPos.asLong(run.cellX(b), run.cellY(b), run.cellZ(b)), look(b), AIR));
        for (Collapse.Rest r : run.rests) {
            BlockState s = look(r.block()), lies = Materials.lies(s, r.turn(), r.block());
            look(r.block(), lies);
            if (cause.may().rubbleStays()) changes.add(new Change(BlockPos.asLong(r.x(), r.y(), r.z()), AIR, lies));
        }
        for (Collapse.Crumb c : run.crumbs) drop(look(c.block()), new Vec3(run.x0 + c.x(), run.y0 + c.y(), run.z0 + c.z()));
        run.taken();
    }

    /** Tells whoever follows this mod's events which block went where: fire goes along. */
    private void carried() {
        if (to == Consequences.NONE) return;
        Int2IntOpenHashMap by = new Int2IntOpenHashMap();
        for (Piece p : run.born) if (p.parent == 0) for (int b : p.block) by.put(b, p.id);
        for (int b : run.left) if (by.containsKey(b)) to.moved(level, from(b), null, by.get(b), cause);
        for (Collapse.Crumb c : run.crumbs) to.moved(level, from(c.block()), null, -1, cause);
        for (Collapse.Rest r : run.rests) to.moved(level, from(r.block()), new BlockPos(r.x(), r.y(), r.z()), 0, cause);
    }

    private BlockPos from(int block) {
        return new BlockPos(run.fromX[block], run.fromY[block], run.fromZ[block]);
    }

    /** The end of a fall without motion. */
    private void ends(@Nullable Fall f, Removals r) {
        for (int i = 0; i < r.size; i++) gone(r.x[i], r.y[i], r.z[i], r.crushed[i]);
        if (f == null) return;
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

    /** Writes a few changes; false: nothing waits. */
    boolean write() {
        if (changes.isEmpty()) {
            if (edge.isEmpty()) return false;
            // what stood by a block that is gone hears of it once all are gone: torches drop, water and sand run
            int n = Math.min(64, edge.size());
            List<BlockPos> some = edge.subList(edge.size() - n, edge.size());
            writer.wake(some);
            some.clear();
            return !edge.isEmpty();
        }
        long t = System.nanoTime();
        var portion = new BlockWriter.Portion();
        for (int i = 0; i < 64 && !changes.isEmpty(); i++) {
            Change c = changes.poll();
            BlockPos p = BlockPos.of(c.at);
            // the ticket holds the chunks of a running fall; one that is gone all the same keeps what it had
            if (!writer.ready(p)) continue;
            BlockState there = level.getBlockState(p);
            if (c.becomes.isAir()) {
                // somebody changed the place since: it is theirs now
                if (there.getBlock() != c.is.getBlock()) continue;
                if (there.hasBlockEntity()) spill(there, p);
                portion.add(p, there, there.getFluidState().createLegacyBlock());
            } else if (there.canBeReplaced()) portion.add(p, there, c.becomes);
            else drop(c.becomes, Vec3.atCenterOf(p));
        }
        if (portion.size() > 0) {
            List<BlockPos> done = writer.set(portion);
            moved += done.size();
            edge.addAll(done);
        }
        count(t);
        return !changes.isEmpty() || !edge.isEmpty();
    }

    /** A thing with something inside falls out as an item with what it keeps; the rest of its contents spill as it goes. */
    private void spill(BlockState s, BlockPos p) {
        if (level.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS) && writer.may(p)) Block.dropResources(s, level, p, level.getBlockEntity(p), cause.player(level), ItemStack.EMPTY);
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

    /** Pieces hit whoever is in their way: by speed and weight. Game numbers. */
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
        DamageSource harms = cause.damage(level, DamageTypes.FALLING_BLOCK);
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
                if (e.hurt(harms, harm))
                    e.push(p.speed.x * .02, Math.max(0, p.speed.y) * .02, p.speed.z * .02);
                break;
            }
        }
    }

    // ---- the end ----

    /** The server stops or the world closes: what is in the air comes down now. */
    void finish() {
        if (job != null) {
            if (run != null) take(job.join());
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
            take(NOTHING);
        } else if (still.size > 0) ends(cause.may().falls() ? Fall.after(shot, still, REACH) : null, still);
        while (write()) {}
        free();
    }

    void free() {
        if (run != null) run.free();
        shown.end();
    }
}
