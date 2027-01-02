package ua.zentix.base.api;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import ua.zentix.base.Base;

/**
 * Create's trains and contraptions as bodies of blocks that move: the one place that talks with Create about them. Their blocks lie in no world, only in the entity, so they are asked and taken here and not by {@link BlockWriter}; whom the land belongs to
 * is asked of it all the same. Without Create, or with one that has changed where this reads it, there are none, and they move on as before.
 */
public final class Contraptions {
    private static volatile boolean broken;

    private Contraptions() {}

    /** As it is now. {@code window} and {@code box}: its blocks, in its own frame, which {@link #pose} lays into the world. */
    public record Moving(Entity entity, BlockWindow window, BoundingBox box) {
        public UUID id() {
            return entity.getUUID();
        }

        /** Whether it is still there, in one piece or another. */
        public boolean there() {
            return !entity.isRemoved();
        }
    }

    /** Whose bounds come within {@code radius}. Server thread. */
    public static List<Moving> near(ServerLevel level, Vec3 at, double radius) {
        if (broken || !ModList.get().isLoaded("create")) return List.of();
        try {
            return Parts.near(level, AABB.ofSize(at, 2 * radius, 2 * radius, 2 * radius));
        } catch (RuntimeException | LinkageError e) {
            fail(e);
            return List.of();
        }
    }

    /** {@code point}: in its frame. */
    public static Craft.Pose pose(Moving m, Vec3 point) {
        try {
            return Parts.pose(m, point);
        } catch (RuntimeException | LinkageError e) {
            fail(e);
            return new Craft.Pose(point, point, new double[]{1, 0, 0, 0, 1, 0, 0, 0, 1}, Vec3.ZERO, Vec3.ZERO);
        }
    }

    /** Whether that block is still in its place on it. Server thread. */
    public static boolean has(Moving m, BlockPos at, Block of) {
        try {
            return !broken && m.there() && Parts.has(m, at, of);
        } catch (RuntimeException | LinkageError e) {
            fail(e);
            return false;
        }
    }

    /**
     * These go, and with them what then hangs on nothing. What lies in them falls out. A train that has lost one of its bogeys leaves the rails.
     *
     * @param at in its frame; one that is no more what {@code m} shows is left
     */
    public static void explode(ServerLevel level, BlockWriter writer, Moving m, List<BlockPos> at, Explosion explosion) {
        if (broken) return;
        try {
            Parts.explode(level, writer, m, at, explosion);
        } catch (RuntimeException | LinkageError e) {
            fail(e);
        }
    }

    private static void fail(Throwable e) {
        // one that could not answer once is asked again; one whose parts are gone is not
        if (e instanceof LinkageError) broken = true;
        Base.LOG.error("Create's contraptions did not answer{}", broken ? ": they are left out until restart" : "", e);
    }

    /** Create itself: loaded only when it is there. */
    private static final class Parts {
        static List<Moving> near(ServerLevel level, AABB in) {
            List<Moving> l = new ArrayList<>();
            for (var e : level.getEntitiesOfClass(com.simibubi.create.content.contraptions.AbstractContraptionEntity.class, in)) {
                var c = e.getContraption();
                if (c == null || e.isRemoved()) continue;
                Map<BlockPos, BlockState> is = new HashMap<>();
                BoundingBox box = null;
                for (var b : c.getBlocks().entrySet()) {
                    if (b.getValue().state().isAir()) continue;
                    BlockPos p = b.getKey().immutable();
                    is.put(p, b.getValue().state());
                    box = box == null ? new BoundingBox(p) : new BoundingBox(Math.min(box.minX(), p.getX()), Math.min(box.minY(), p.getY()), Math.min(box.minZ(), p.getZ()), Math.max(box.maxX(), p.getX()), Math.max(box.maxY(), p.getY()), Math.max(box.maxZ(), p.getZ()));
                }
                if (box != null) l.add(new Moving(e, new BlockWindow() {
                    @Override
                    public BlockState at(int x, int y, int z) {
                        return is.getOrDefault(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
                    }

                    @Override
                    public boolean known(int x, int y, int z) {
                        return true;
                    }
                }, box));
            }
            return l;
        }

        static boolean has(Moving m, BlockPos at, Block of) {
            var c = ((com.simibubi.create.content.contraptions.AbstractContraptionEntity) m.entity).getContraption();
            var b = c == null ? null : c.getBlocks().get(at);
            return b != null && b.state().is(of);
        }

        static Craft.Pose pose(Moving m, Vec3 point) {
            var e = (com.simibubi.create.content.contraptions.AbstractContraptionEntity) m.entity;
            Vec3 at = e.toGlobalVector(point, 1), v = e.getContactPointMotion(at).scale(20), spin = Vec3.ZERO;
            double[] r = new double[9];
            for (int k = 0; k < 3; k++) {
                Vec3 to = e.toGlobalVector(point.add(k == 0 ? 1 : 0, k == 1 ? 1 : 0, k == 2 ? 1 : 0), 1), axis = to.subtract(at);
                r[k] = axis.x;
                r[3 + k] = axis.y;
                r[6 + k] = axis.z;
                spin = spin.add(axis.cross(e.getContactPointMotion(to).scale(20).subtract(v)).scale(.5));
            }
            return new Craft.Pose(point, at, r, v, spin);
        }

        static void explode(ServerLevel level, BlockWriter writer, Moving m, List<BlockPos> at, Explosion x) {
            var e = (com.simibubi.create.content.contraptions.AbstractContraptionEntity) m.entity;
            var c = e.getContraption();
            if (c == null || e.isRemoved()) return;
            List<BlockPos> go = new ArrayList<>(), where = new ArrayList<>();
            for (BlockPos p : at) {
                var b = c.getBlocks().get(p);
                if (b == null || b.state().isAir() || !b.state().is(m.window.at(p.getX(), p.getY(), p.getZ()).getBlock())) continue;
                go.add(p);
                where.add(BlockPos.containing(e.toGlobalVector(Vec3.atCenterOf(p), 1)));
            }
            // the land it is over may be somebody's
            Set<BlockPos> open = new HashSet<>(where);
            List<BlockPos> asked = new ArrayList<>(open);
            writer.filter(asked);
            open.retainAll(new HashSet<>(asked));
            boolean any = false, rolls = true;
            for (int i = 0; i < go.size(); i++) if (open.contains(where.get(i))) {
                any = true;
                rolls &= takes(level, e, c, go.get(i), x);
            }
            if (!any) return;
            for (BlockPos p : loose(c)) rolls &= takes(level, e, c, p, x);
            c.invalidateColliders();
            if (c.getBlocks().values().stream().allMatch(b -> b.state().isAir())) {
                if (!(e instanceof com.simibubi.create.content.trains.entity.CarriageContraptionEntity)) e.discard();
            }
            if (!rolls && e instanceof com.simibubi.create.content.trains.entity.CarriageContraptionEntity car && car.getCarriage() != null && !car.getCarriage().train.derailed) car.getCarriage().train.crash();
        }

        /** False: the train stood on it. */
        private static boolean takes(ServerLevel level, com.simibubi.create.content.contraptions.AbstractContraptionEntity e, com.simibubi.create.content.contraptions.Contraption c, BlockPos p, Explosion x) {
            BlockState was = c.getBlocks().get(p).state();
            Vec3 in = e.toGlobalVector(Vec3.atCenterOf(p), 1);
            BlockPos there = BlockPos.containing(in);
            var holds = c.getStorage().getAllItemStorages().get(p);
            if (holds != null) for (int i = 0; i < holds.getSlots(); i++) {
                ItemStack s = holds.getStackInSlot(i);
                if (s.isEmpty()) continue;
                Block.popResource(level, there, s.copy());
                holds.setStackInSlot(i, ItemStack.EMPTY);
            }
            // as the game has it for its own: all, or one in as many as the blast is wide
            boolean some = x.getBlockInteraction() != Explosion.BlockInteraction.DESTROY_WITH_DECAY || level.random.nextFloat() * Math.max(1, x.radius()) <= 1;
            if (some && level.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS)) for (ItemStack s : Block.getDrops(was, level, there, null)) Block.popResource(level, there, s);
            level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, was), in.x, in.y, in.z, 8, .3, .3, .3, .1);
            e.setBlock(p, new net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo(p, Blocks.AIR.defaultBlockState(), null));
            return !(was.getBlock() instanceof com.simibubi.create.content.trains.bogey.AbstractBogeyBlock<?>);
        }

        /** What no way of faces and edges joins to the block it is carried by, which is its 0, 0, 0, or else to the largest part. */
        private static List<BlockPos> loose(com.simibubi.create.content.contraptions.Contraption c) {
            Set<BlockPos> left = new HashSet<>();
            c.getBlocks().forEach((p, b) -> {
                if (!b.state().isAir()) left.add(p);
            });
            List<List<BlockPos>> parts = new ArrayList<>();
            while (!left.isEmpty()) {
                List<BlockPos> one = new ArrayList<>(List.of(left.iterator().next()));
                left.remove(one.getFirst());
                for (int i = 0; i < one.size(); i++) for (BlockPos n : BlockPos.betweenClosed(one.get(i).offset(-1, -1, -1), one.get(i).offset(1, 1, 1))) if (n.distManhattan(one.get(i)) < 3 && left.remove(n)) one.add(n.immutable());
                parts.add(one);
            }
            if (parts.size() < 2) return List.of();
            List<BlockPos> stays = parts.stream().filter(l -> l.contains(BlockPos.ZERO)).findFirst().orElseGet(() -> parts.stream().max(java.util.Comparator.comparingInt(List::size)).orElseThrow());
            List<BlockPos> loose = new ArrayList<>();
            for (List<BlockPos> l : parts) if (l != stays) loose.addAll(l);
            return loose;
        }
    }
}
