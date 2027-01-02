package ua.zentix.incoming.exam;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.DoubleSupplier;
import java.util.function.Predicate;

/** The place a scene plays on: {@code o} is the first block of air over the grass in its middle. What a scene asks to be counted is named here. */
final class Stage {
    static final int KEEP = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    record Zone(String name, List<BlockPos> blocks) {}

    record Body(String name, LivingEntity who, float health) {}

    final ServerLevel l;
    final BlockPos o;
    final Way way;
    final List<Zone> zones = new ArrayList<>();
    final List<Body> bodies = new ArrayList<>();
    final Map<String, DoubleSupplier> asked = new LinkedHashMap<>();
    final Map<String, Item> counted = new LinkedHashMap<>();
    final Set<BlockPos> taken = new HashSet<>();
    final Map<Integer, Runnable> later = new LinkedHashMap<>();
    /** Land an explosion may not touch, as a claim mod says it. */
    final List<Predicate<BlockPos>> claims = new ArrayList<>();
    /** What has to be over before the scene is. */
    final List<Runnable> after = new ArrayList<>();

    /** Chunks the exam keeps in memory for the scene. */
    final Set<Long> held = new HashSet<>();

    Stage(ServerLevel l, BlockPos o, Way way) {
        this.l = l;
        this.o = o;
        this.way = way;
    }

    BlockPos at(int x, int y, int z) {
        return o.offset(x, y, z);
    }

    void set(BlockPos p, BlockState s) {
        l.setBlock(p, s, KEEP);
    }

    void set(int x, int y, int z, Block b) {
        set(at(x, y, z), b.defaultBlockState());
    }

    Stage box(int x0, int y0, int z0, int x1, int y1, int z1, Block b) {
        BlockState s = b.defaultBlockState();
        for (BlockPos p : BlockPos.betweenClosed(at(x0, y0, z0), at(x1, y1, z1))) set(p, s);
        return this;
    }

    /** Walls, floor and roof of a box, air within. */
    Stage shell(int x0, int y0, int z0, int x1, int y1, int z1, Block b) {
        return box(x0, y0, z0, x1, y1, z1, b).box(x0 + 1, y0 + 1, z0 + 1, x1 - 1, y1 - 1, z1 - 1, Blocks.AIR);
    }

    Stage plan(String plan, int x, int y, int z) {
        zone(plan, Plans.build(this, plan, x, y, z));
        return this;
    }

    void zone(String name, List<BlockPos> blocks) {
        zones.add(new Zone(name, List.copyOf(blocks)));
    }

    /** All matter of a box as it stands now. */
    Stage zone(String name, int x0, int y0, int z0, int x1, int y1, int z1) {
        List<BlockPos> in = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(at(x0, y0, z0), at(x1, y1, z1))) if (Land.matter(Block.getId(l.getBlockState(p)))) in.add(p.immutable());
        zone(name, in);
        return this;
    }

    /** Somebody who stands still, for what is done to him. */
    void body(String name, EntityType<? extends Mob> type, double x, double y, double z) {
        Mob m = type.create(l);
        if (m == null) throw new IllegalStateException("no " + type);
        m.moveTo(o.getX() + x, o.getY() + y, o.getZ() + z, 0, 0);
        m.setNoAi(true);
        m.setPersistenceRequired();
        l.addFreshEntity(m);
        bodies.add(new Body(name, m, m.getHealth()));
    }

    void tnt(double x, double y, double z) {
        tnt(x, y, z, 10);
    }

    void tnt(double x, double y, double z, int fuse) {
        PrimedTnt t = new PrimedTnt(l, o.getX() + x, o.getY() + y, o.getZ() + z, null);
        t.setDeltaMovement(0, 0, 0);
        t.setFuse(fuse);
        l.addFreshEntity(t);
    }

    void creeper(double x, double y, double z) {
        Creeper c = EntityType.CREEPER.create(l);
        if (c == null) throw new IllegalStateException();
        c.moveTo(o.getX() + x, o.getY() + y, o.getZ() + z, 0, 0);
        c.setPersistenceRequired();
        l.addFreshEntity(c);
        c.ignite();
    }

    /** So many of an item in a container, a slot each of at most 64; they are looked for again in containers, on the ground and in the air. */
    void fill(BlockPos at, Item item, int count) {
        if (!(l.getBlockEntity(at) instanceof Container c)) throw new IllegalStateException("no container at " + at);
        for (int slot = 0; count > 0; slot++, count -= 64) c.setItem(slot, new ItemStack(item, Math.min(64, count)));
    }

    /** Lets go of all ground but that from {@code x0} to {@code x1} (and two chunks round it, as the game has it), and of everybody who keeps it. */
    void away(int x0, int x1) {
        for (var p : l.players()) p.teleportTo(o.getX() - 600, 140, o.getZ());
        for (long c : held) if (net.minecraft.world.level.ChunkPos.getX(c) < o.getX() + x0 >> 4 || net.minecraft.world.level.ChunkPos.getX(c) > o.getX() + x1 >> 4) l.setChunkForced(net.minecraft.world.level.ChunkPos.getX(c), net.minecraft.world.level.ChunkPos.getZ(c), false);
    }

    /** How many of its chunks are out of memory now: with none it proves nothing. */
    void tellAway() {
        int n = (int) held.stream().filter(c -> l.getChunkSource().getChunkNow(net.minecraft.world.level.ChunkPos.getX(c), net.minecraft.world.level.ChunkPos.getZ(c)) == null).count();
        asked.put("was away", () -> n);
    }

    void back() {
        for (long c : held) l.setChunkForced(net.minecraft.world.level.ChunkPos.getX(c), net.minecraft.world.level.ChunkPos.getZ(c), true);
    }

    /** So many of it there are: in containers of the place, on the ground, in the air. */
    void count(String name, Item item) {
        counted.put(name, item);
    }

    int count(Item item, net.minecraft.world.phys.AABB box) {
        int n = 0;
        for (var e : l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, box)) if (e.getItem().is(item)) n += e.getItem().getCount();
        for (int x = (int) box.minX >> 4; x <= (int) box.maxX >> 4; x++) for (int z = (int) box.minZ >> 4; z <= (int) box.maxZ >> 4; z++) for (var b : l.getChunk(x, z).getBlockEntities().values())
            if (b instanceof Container c) for (int i = 0; i < c.getContainerSize(); i++) if (c.getItem(i).is(item)) n += c.getItem(i).getCount();
        return n;
    }

    void command(String c) {
        List<String> said = new ArrayList<>();
        CommandSourceStack by = l.getServer().createCommandSourceStack().withLevel(l).withPosition(o.getBottomCenter()).withSuppressedOutput().withCallback((ok, n) -> {
            if (!ok) said.add("failed");
        });
        l.getServer().getCommands().performPrefixedCommand(by, c);
        if (!said.isEmpty()) throw new IllegalStateException("command failed: " + c);
    }
}
